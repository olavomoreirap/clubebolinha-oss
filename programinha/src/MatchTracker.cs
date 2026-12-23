using System.Text.Json;

namespace Programinha;

/// <summary>Um placar pronto para enviar: o corpo exato que o /api/ingest/game espera.</summary>
public sealed record Submission(string SubmissionId, string Result, string AllGameData);

/// <summary>A última leitura de uma partida. É o que se guarda quando o fim não foi visto.</summary>
public sealed record MatchInfo(string Id, string Snapshot, string[] Players, double GameTime, DateTime SeenAtUtc, string Champion)
{
    /// <summary>Hora em que a partida começou (leitura menos o tempo de jogo).</summary>
    public DateTime StartedUtc => SeenAtUtc - TimeSpan.FromSeconds(GameTime);

    /// <summary>Reconexão: mesmos jogadores e o tempo de jogo seguindo.</summary>
    public bool ContinuesAs(MatchInfo later) =>
        later.GameTime + 1 >= GameTime
        && (later.StartedUtc - StartedUtc).Duration() <= TimeSpan.FromMinutes(2)
        && Players.ToHashSet().SetEquals(later.Players);
}

public enum TrackerState { NoGame, InMatch, Ended }

/// <summary>
/// Acompanha as leituras do allgamedata. Só lê; não conhece rede, disco nem tela.
/// Partida KIWI (Mayhem) = ícone verde; no evento GameEnd devolve o último snapshot para enviar.
/// Se a partida some sem GameEnd, ela sai em <see cref="TakeLost"/>.
/// </summary>
public sealed class MatchTracker(Func<DateTime>? now = null)
{
    private readonly Func<DateTime> _now = now ?? (() => DateTime.UtcNow);
    private MatchInfo? _match;
    private MatchInfo? _lost;
    private bool _sent;

    public TrackerState State { get; private set; } = TrackerState.NoGame;

    /// <summary>Recebe a leitura de uma partida que apareceu e devolve o id antigo, se for reconexão.</summary>
    public Func<MatchInfo, string?>? Resume { get; set; }

    /// <summary>A última chamada de <see cref="Observe"/> viu uma partida nova (não uma que voltou).</summary>
    public bool StartedNew { get; private set; }

    /// <summary>A última chamada viu uma partida de outro modo.</summary>
    public bool OtherMode { get; private set; }

    /// <summary>Partida em andamento, ainda sem fim visto.</summary>
    public MatchInfo? Unfinished => _sent ? null : _match;

    public MatchInfo? TakeLost()
    {
        var lost = _lost;
        _lost = null;
        return lost;
    }

    /// <param name="snapshot">JSON do allgamedata, ou null quando a API do jogo não responde.</param>
    public Submission? Observe(string? snapshot)
    {
        StartedNew = OtherMode = false;
        if (snapshot is null)
        {
            Drop();
            State = TrackerState.NoGame;
            return null;
        }

        JsonDocument doc;
        try { doc = JsonDocument.Parse(snapshot); }
        catch (JsonException) { return null; }

        using (doc)
        {
            var root = doc.RootElement;
            if (!IsMayhem(root, out var gameTime))
            {
                Drop();
                OtherMode = root.ValueKind == JsonValueKind.Object && root.TryGetProperty("gameData", out var other)
                    && Text(other, "gameMode").Length > 0;
                State = TrackerState.NoGame;
                return null;
            }

            var players = Players(root);
            // Tela de carregamento, sem a lista de jogadores: não dá para saber que partida é.
            if (players.Length == 0)
            {
                State = TrackerState.InMatch;
                return null;
            }

            // Tempo de jogo voltou para trás ou mudaram os jogadores: é outra partida.
            if (_match is not null && (gameTime + 1 < _match.GameTime || !_match.Players.ToHashSet().SetEquals(players)))
                Drop();

            var info = new MatchInfo(_match?.Id ?? "", snapshot, players, gameTime, _now(), Champion(root));
            if (_match is null)
            {
                var old = Resume?.Invoke(info);
                StartedNew = old is null;
                info = info with { Id = old ?? Guid.NewGuid().ToString() };
                _sent = false;
            }
            _match = info;

            var result = FindGameEnd(root);
            if (result is null)
            {
                State = TrackerState.InMatch;
                return null;
            }

            State = TrackerState.Ended;
            if (_sent) return null; // GameEnd continua aparecendo nas leituras seguintes; manda uma vez só.
            _sent = true;
            return new Submission(info.Id, result, snapshot);
        }
    }

    private void Drop()
    {
        if (_match is not null && !_sent) _lost = _match;
        _match = null;
        _sent = false;
    }

    private static string Text(JsonElement e, string name) =>
        e.ValueKind == JsonValueKind.Object && e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String
            ? v.GetString() ?? "" : "";

    /// <summary>Mesma regra do site: riotIdGameName#riotIdTagLine, depois riotId, depois summonerName.</summary>
    private static string RiotId(JsonElement p)
    {
        var name = Text(p, "riotIdGameName");
        var tag = Text(p, "riotIdTagLine");
        if (name.Length > 0 && tag.Length > 0) return name + "#" + tag;
        var id = Text(p, "riotId");
        return id.Length > 0 ? id : Text(p, "summonerName");
    }

    private static string[] Players(JsonElement root) =>
        root.TryGetProperty("allPlayers", out var all) && all.ValueKind == JsonValueKind.Array
            ? all.EnumerateArray().Select(RiotId).ToArray() : [];

    private static string Champion(JsonElement root)
    {
        if (!root.TryGetProperty("activePlayer", out var me)) return "";
        var id = RiotId(me);
        foreach (var p in root.GetProperty("allPlayers").EnumerateArray())
            if (RiotId(p) == id) return Text(p, "championName");
        return "";
    }

    private static bool IsMayhem(JsonElement root, out double gameTime)
    {
        gameTime = 0;
        if (root.ValueKind != JsonValueKind.Object || !root.TryGetProperty("gameData", out var gd)
            || gd.ValueKind != JsonValueKind.Object) return false;
        if (!gd.TryGetProperty("gameMode", out var mode) || mode.ValueKind != JsonValueKind.String
            || mode.GetString() != "KIWI") return false;
        if (gd.TryGetProperty("gameTime", out var t) && t.ValueKind == JsonValueKind.Number) gameTime = t.GetDouble();
        return true;
    }

    /// <summary>Win/Lose do evento GameEnd em events.Events, ou null se ainda não terminou.</summary>
    public static string? FindGameEnd(JsonElement root)
    {
        if (!root.TryGetProperty("events", out var ev) || !ev.TryGetProperty("Events", out var list)
            || list.ValueKind != JsonValueKind.Array) return null;
        foreach (var e in list.EnumerateArray())
        {
            if (e.TryGetProperty("EventName", out var n) && n.ValueKind == JsonValueKind.String && n.GetString() == "GameEnd")
            {
                var r = e.TryGetProperty("Result", out var rr) && rr.ValueKind == JsonValueKind.String ? rr.GetString() : null;
                if (r is "Win" or "Lose") return r;
            }
        }
        return null;
    }

    public static string ToBody(Submission s)
    {
        using var ms = new MemoryStream();
        using (var w = new Utf8JsonWriter(ms))
        {
            w.WriteStartObject();
            w.WriteString("submissionId", s.SubmissionId);
            w.WriteString("result", s.Result);
            w.WritePropertyName("allgamedata");
            using var d = JsonDocument.Parse(s.AllGameData);
            d.RootElement.WriteTo(w);
            w.WriteEndObject();
        }
        return System.Text.Encoding.UTF8.GetString(ms.ToArray());
    }
}
