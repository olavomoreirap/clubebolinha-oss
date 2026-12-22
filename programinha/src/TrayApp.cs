using System.Drawing.Drawing2D;

namespace Programinha;

public sealed class TrayApp : ApplicationContext
{
    private readonly NotifyIcon _icon = new() { Visible = true };
    private readonly Icon _gray = MakeIcon(Color.Gray), _green = MakeIcon(Color.SeaGreen);
    private readonly HttpClient _live = Net.CreateLiveClient();
    private readonly HttpClient _site = new() { Timeout = TimeSpan.FromSeconds(20) };
    private readonly SubmissionQueue _queue = new(Settings.Dir);
    private readonly MatchTracker _tracker = new();
    private readonly CancellationTokenSource _stop = new();
    private readonly System.Windows.Forms.Timer _timer = new() { Interval = 5000 };
    private readonly ToolStripMenuItem _startup = new("Iniciar com o Windows") { CheckOnClick = true };
    private Settings _cfg = Settings.Load();
    private DateTime _lastRetry = DateTime.MinValue;
    private bool _busy;

    public TrayApp()
    {
        var menu = new ContextMenuStrip();
        var cfg = new ToolStripMenuItem("Configurar...");
        cfg.Click += (_, _) => OpenConfig();
        _startup.Checked = Settings.StartsWithWindows;
        _startup.Click += (_, _) => Settings.SetStartsWithWindows(_startup.Checked);
        var quit = new ToolStripMenuItem("Sair");
        quit.Click += (_, _) => { _stop.Cancel(); _icon.Visible = false; ExitThread(); };
        menu.Items.AddRange([cfg, _startup, new ToolStripSeparator(), quit]);
        _icon.ContextMenuStrip = menu;
        _icon.DoubleClick += (_, _) => OpenConfig();
        SetState(false);

        _timer.Tick += async (_, _) => await TickAsync();
        _timer.Start();
        if (!_cfg.IsConfigured) OpenConfig();
    }

    private void OpenConfig()
    {
        using var f = new ConfigForm(_cfg);
        if (f.ShowDialog() == DialogResult.OK)
        {
            _cfg = Settings.Load();
            Notify("Configuração salva.");
        }
    }

    private async Task TickAsync()
    {
        if (_busy) return;
        _busy = true;
        try
        {
            var snapshot = await Net.ReadLiveAsync(_live, _stop.Token);
            var sub = _tracker.Observe(snapshot);
            SetState(_tracker.State != TrackerState.NoGame);
            if (sub is not null) await HandleEndAsync(sub);
            if (DateTime.UtcNow - _lastRetry > TimeSpan.FromMinutes(1))
            {
                _lastRetry = DateTime.UtcNow;
                await DrainQueueAsync();
            }
        }
        catch (OperationCanceledException) { }
        finally { _busy = false; }
    }

    private async Task HandleEndAsync(Submission sub)
    {
        var body = MatchTracker.ToBody(sub);
        if (!_cfg.IsConfigured)
        {
            _queue.Add(sub.SubmissionId, body);
            Notify("Partida terminou, mas falta configurar. Guardei o placar para enviar depois.");
            return;
        }
        var (outcome, msg) = await Net.SendAsync(_site, _cfg, body, _stop.Token);
        switch (outcome)
        {
            case SendOutcome.Sent: Notify("Placar enviado"); break;
            case SendOutcome.Retry: _queue.Add(sub.SubmissionId, body); Notify(msg); break;
            default: Notify(msg); break;
        }
    }

    private async Task DrainQueueAsync()
    {
        if (!_cfg.IsConfigured) return;
        foreach (var path in _queue.Pending())
        {
            string body;
            try { body = File.ReadAllText(path); } catch (IOException) { continue; }
            var (outcome, msg) = await Net.SendAsync(_site, _cfg, body, _stop.Token);
            if (outcome == SendOutcome.Sent) { _queue.Remove(path); Notify("Placar enviado (da fila)"); }
            else if (outcome == SendOutcome.Rejected) { _queue.Reject(path); Notify(msg); }
            else break; // sem rede ou chave ruim: tenta tudo de novo no próximo minuto
        }
    }

    private void SetState(bool inMatch)
    {
        _icon.Icon = inMatch ? _green : _gray;
        _icon.Text = inMatch ? "Programinha: partida Mayhem em andamento" : "Programinha: sem partida Mayhem";
    }

    private void Notify(string text) => _icon.ShowBalloonTip(4000, "Clube do Bolinha", text, ToolTipIcon.Info);

    private static Icon MakeIcon(Color c)
    {
        using var bmp = new Bitmap(32, 32);
        using (var g = Graphics.FromImage(bmp))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            using var b = new SolidBrush(c);
            g.FillEllipse(b, 3, 3, 26, 26);
        }
        return Icon.FromHandle(bmp.GetHicon());
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing) { _timer.Dispose(); _icon.Dispose(); _live.Dispose(); _site.Dispose(); }
        base.Dispose(disposing);
    }
}
