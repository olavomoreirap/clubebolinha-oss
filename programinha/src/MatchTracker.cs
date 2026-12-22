using System.Text.Json;

namespace Programinha;

/// <summary>Um placar pronto para enviar: o corpo exato que o /api/ingest/game espera.</summary>
public sealed record Submission(string SubmissionId, string Result, string AllGameData);

public enum TrackerState { NoGame, InMatch, Ended }

/// <summary>
/// Acompanha as leituras do allgamedata (uma a cada ~5 s). Só lê; não conhece rede nem tela.
/// Partida KIWI (Mayhem) = ícone verde; no evento GameEnd devolve o último snapshot para enviar.
/// </summary>
public sealed class MatchTracker
{
    private string? _matchId;
    private string? _lastSnapshot;
    private double _lastGameTime = -1;
    private bool _sent;

    public TrackerState State { get; private set; } = TrackerState.NoGame;

    /// <param name="snapshot">JSON do allgamedata, ou null quando a API do jogo não responde.</param>
    public Submission? Observe(string? snapshot)
    {
        if (snapshot is null)
        {
            // API sumiu (jogo fechou). Sem GameEnd visto, a partida foi abandonada: esquece.
            _matchId = null; _lastSnapshot = null; _lastGameTime = -1; _sent = false;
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
                State = TrackerState.NoGame;
                return null;
            }

            // Tempo de jogo voltou para trás: é outra partida.
            if (_matchId is null || gameTime + 1 < _lastGameTime)
            {
                _matchId = Guid.NewGuid().ToString();
                _sent = false;
            }
            _lastGameTime = gameTime;
            _lastSnapshot = snapshot;

            var result = FindGameEnd(root);
            if (result is null)
            {
                State = TrackerState.InMatch;
                return null;
            }

            State = TrackerState.Ended;
            if (_sent) return null; // GameEnd continua aparecendo nas leituras seguintes; manda uma vez só.
            _sent = true;
            return new Submission(_matchId, result, _lastSnapshot);
        }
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
