namespace Programinha;

/// <summary>
/// Junta leitura, pendências, fila, envio e o ping do site. Sem tela. Tudo roda na thread da interface;
/// envio e ping são assíncronos e não seguram a leitura.
/// </summary>
public sealed class Coordinator
{
    /// <summary>
    /// O container na Vercel desliga após 5 min sem tráfego em produção
    /// (https://vercel.com/docs/functions/container-images, "Scale in behavior").
    /// </summary>
    public static readonly TimeSpan PingEvery = TimeSpan.FromMinutes(2);
    public static readonly TimeSpan PingAfterEnd = TimeSpan.FromMinutes(10);
    public static readonly TimeSpan AskAfter = TimeSpan.FromMinutes(2);
    private static readonly TimeSpan RetryEvery = TimeSpan.FromMinutes(1);

    private readonly SubmissionQueue _queue;
    private readonly PendingStore _pending;
    private readonly Log _log;
    private readonly HttpClient _site;
    private readonly Func<Settings> _cfg;
    private readonly Action<string> _notify;
    private readonly Func<DateTime> _now;
    private readonly CancellationToken _stop;
    private readonly MatchTracker _tracker;
    private readonly Dictionary<string, string> _told = [];   // id do placar -> último motivo avisado
    private readonly HashSet<string> _tried = [];
    private Task _drain = Task.CompletedTask;
    private bool _drainAgain;
    private DateTime _lastDrain = DateTime.MinValue;
    private DateTime _lastPing = DateTime.MinValue;
    private DateTime? _matchEnded;
    private bool _playing;

    public Coordinator(string dir, HttpClient site, Func<Settings> cfg, Action<string> notify,
        Func<DateTime>? now = null, CancellationToken stop = default)
    {
        Directory.CreateDirectory(dir);
        _queue = new SubmissionQueue(dir);
        _pending = new PendingStore(dir);
        _log = new Log(dir);
        _site = site;
        _cfg = cfg;
        _notify = notify;
        _now = now ?? (() => DateTime.UtcNow);
        _stop = stop;
        _tracker = new MatchTracker(_now) { Resume = TryResume };
    }

    /// <summary>Uma partida guardada voltou (a janela dela deve fechar).</summary>
    public event Action<string>? Resumed;

    public TrackerState State => _tracker.State;
    public string? LastReason { get; private set; }
    public int Queued => _queue.Pending().Count;
    public IReadOnlyList<PendingMatch> Unresolved => _pending.All();

    /// <summary>Ler a cada 1 s: partida em andamento ou que acabou de sumir (pode voltar).</summary>
    public bool ReadFast => _tracker.State == TrackerState.InMatch
        || _pending.All().Any(p => _now() - p.Match.SeenAtUtc < AskAfter);

    /// <summary>Trata uma leitura. A tarefa devolvida é o envio disparado; quem lê não precisa esperar.</summary>
    public Task Observe(string? snapshot)
    {
        var sub = _tracker.Observe(snapshot);
        var lost = _tracker.TakeLost();
        if (lost is not null) Keep(lost);
        if (_tracker.StartedNew) _log.Write("partida Mayhem detectada");
        // Começou outra partida: pergunta já sobre as que ficaram sem fim.
        if (_tracker.StartedNew || _tracker.OtherMode)
            foreach (var p in _pending.All().Where(p => !p.Due)) _pending.Save(p with { Due = true });

        var playing = _tracker.State == TrackerState.InMatch;
        if (_playing && !playing) _matchEnded = _now();
        if (playing) _matchEnded = null;
        _playing = playing;

        if (sub is null) return Task.CompletedTask;
        _log.Write("fim visto (GameEnd " + sub.Result + ")");
        return Enqueue(sub);
    }

    /// <summary>Chamado a cada leitura: reenvia a fila de minuto em minuto.</summary>
    public Task RetryIfDue() => _now() - _lastDrain >= RetryEvery ? DrainAsync() : Task.CompletedTask;

    /// <summary>Ao fechar o programinha no meio de uma partida, guarda o que já leu.</summary>
    public void Flush()
    {
        if (_tracker.Unfinished is { } m) Keep(m);
    }

    private void Keep(MatchInfo m)
    {
        _pending.Save(new PendingMatch(m));
        _log.Write("fim não visto: guardei a última leitura");
    }

    private string? TryResume(MatchInfo now)
    {
        var old = _pending.All().LastOrDefault(p => p.Match.ContinuesAs(now));
        if (old is null) return null;
        _pending.Delete(old.Match.Id);
        _log.Write("a mesma partida voltou (reconexão)");
        Resumed?.Invoke(old.Match.Id);
        return old.Match.Id;
    }

    /// <summary>A próxima partida sobre a qual abrir a janela, se houver.</summary>
    public PendingMatch? NextToAsk() =>
        _pending.All().FirstOrDefault(p => !p.Asked && (p.Due || _now() - p.Match.SeenAtUtc >= AskAfter));

    /// <summary>Fechou a janela sem escolher: não pergunta de novo sozinho, mas continua no menu.</summary>
    public void MarkAsked(string id)
    {
        if (_pending.Find(id) is { } p) _pending.Save(p with { Asked = true });
    }

    public Task Answer(string id, string result)
    {
        if (_pending.Find(id) is not { } p) return Task.CompletedTask;
        _log.Write("resultado informado na janela: " + result);
        var task = Enqueue(new Submission(id, result, p.Match.Snapshot), () => _pending.Delete(id));
        return task;
    }

    public void Discard(string id)
    {
        _pending.Delete(id);
        _log.Write("partida sem fim descartada");
    }

    /// <summary>Grava na fila antes do primeiro envio; só sai de lá com 200/201 ou recusa definitiva.</summary>
    private Task Enqueue(Submission sub, Action? saved = null)
    {
        _queue.Add(sub.SubmissionId, MatchTracker.ToBody(sub));
        saved?.Invoke();
        _log.Write("placar guardado na fila (" + Queued + ")");
        return DrainAsync();
    }

    public Task DrainAsync()
    {
        if (!_drain.IsCompleted)
        {
            _drainAgain = true;
            return _drain;
        }
        return _drain = DrainLoopAsync();
    }

    private async Task DrainLoopAsync()
    {
        do
        {
            _drainAgain = false;
            _lastDrain = _now();
            await DrainOnceAsync();
        }
        while (_drainAgain);
    }

    private async Task DrainOnceAsync()
    {
        foreach (var path in _queue.Pending())
        {
            var id = Path.GetFileNameWithoutExtension(path);
            var cfg = _cfg();
            if (!cfg.IsConfigured)
            {
                Tell(id, "Falta configurar o programinha. Guardei o placar para enviar depois.");
                return;
            }
            string body;
            try { body = File.ReadAllText(path); } catch (IOException) { continue; }

            var again = !_tried.Add(id);
            var r = await Net.SendAsync(_site, cfg, body, _stop);
            _log.Write("envio: " + (r.Status is { } code ? "HTTP " + code : "sem resposta"));

            if (r.Outcome == SendOutcome.Sent)
            {
                _queue.Remove(path);
                _told.Remove(id);
                if (Queued == 0) LastReason = null;
                _notify(again ? "Placar enviado (da fila)" : "Placar enviado");
                continue;
            }
            Tell(id, r.Message);
            if (r.Outcome == SendOutcome.Rejected) _queue.Reject(path);
            // 409 e 403 são sobre este placar: os outros seguem. Sem rede, 401 e 5xx: tenta tudo no próximo minuto.
            else if (r.Status is not (403 or 409)) return;
        }
    }

    private void Tell(string id, string reason)
    {
        LastReason = reason;
        if (_told.TryGetValue(id, out var last) && last == reason) return;
        _told[id] = reason;
        _notify(reason);
    }

    /// <summary>Mantém o back acordado: durante a partida e, depois, até a fila esvaziar (no máximo 10 min).</summary>
    public Task PingIfDue()
    {
        if (_matchEnded is { } end && (Queued == 0 || _now() - end >= PingAfterEnd)) _matchEnded = null;
        if (!_playing && _matchEnded is null)
        {
            _lastPing = DateTime.MinValue;
            return Task.CompletedTask;
        }
        if (_now() - _lastPing < PingEvery) return Task.CompletedTask;
        _lastPing = _now();
        return Net.PingAsync(_site, _cfg().SiteUrl, _stop);
    }
}
