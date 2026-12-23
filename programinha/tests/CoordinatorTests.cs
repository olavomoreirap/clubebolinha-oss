using System.Net;
using System.Text.Json.Nodes;
using Xunit;

namespace Programinha.Tests;

/// <summary>Site falso em localhost e pasta temporária: nada sai da máquina nem toca na configuração real.</summary>
public sealed class CoordinatorTests : IDisposable
{
    private readonly string _dir = Directory.CreateTempSubdirectory("programinha-teste-").FullName;
    private readonly HttpListener _site = new();
    private readonly HttpClient _http = new();
    private readonly Settings _cfg;
    private readonly List<string> _notices = [];
    private readonly List<(string Path, string? Key, string Body)> _requests = [];
    private Func<string, (int, string)> _reply = _ => (201, "{}");
    private DateTime _now = new(2026, 1, 10, 21, 0, 0, DateTimeKind.Utc);

    public CoordinatorTests()
    {
        var port = FreePort();
        _site.Prefixes.Add($"http://localhost:{port}/");
        _site.Start();
        _ = ServeAsync();
        _cfg = new Settings { SiteUrl = $"http://localhost:{port}" };
        _cfg.SetKey("cbp_segredo_de_teste");
    }

    private static int FreePort()
    {
        using var l = new System.Net.Sockets.TcpListener(IPAddress.Loopback, 0);
        l.Start();
        return ((IPEndPoint)l.LocalEndpoint).Port;
    }

    public void Dispose()
    {
        _site.Close();
        _http.Dispose();
        Directory.Delete(_dir, true);
    }

    private async Task ServeAsync()
    {
        try
        {
            while (true)
            {
                var ctx = await _site.GetContextAsync();
                var body = await new StreamReader(ctx.Request.InputStream).ReadToEndAsync();
                _requests.Add((ctx.Request.Url!.AbsolutePath, ctx.Request.Headers["X-Programinha-Key"], body));
                var (status, answer) = _reply(body);
                ctx.Response.StatusCode = status;
                await ctx.Response.OutputStream.WriteAsync(System.Text.Encoding.UTF8.GetBytes(answer));
                ctx.Response.Close();
            }
        }
        catch (Exception e) when (e is HttpListenerException or ObjectDisposedException) { }
    }

    private Coordinator New() => new(_dir, _http, () => _cfg, _notices.Add, () => _now);

    private static string Game(double time, bool ended = false, string? firstPlayer = null)
    {
        var node = JsonNode.Parse(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "fixtures", "ultimo-anonimo.json")))!;
        node["gameData"]!["gameTime"] = time;
        var events = node["events"]!["Events"]!.AsArray();
        if (!ended)
            for (var i = events.Count - 1; i >= 0; i--)
                if ((string?)events[i]!["EventName"] == "GameEnd") events.RemoveAt(i);
        if (firstPlayer is not null)
        {
            var p = node["allPlayers"]![1]!;
            p["riotId"] = firstPlayer + "#BR1";
            p["riotIdGameName"] = firstPlayer;
        }
        return node.ToJsonString();
    }

    private void Pass(double seconds) => _now = _now.AddSeconds(seconds);

    private string[] Files(string folder) =>
        Directory.Exists(Path.Combine(_dir, folder)) ? Directory.GetFiles(Path.Combine(_dir, folder), "*.json") : [];

    [Fact]
    public async Task FimSemGameEndGuardaEPerguntaDepoisDeDoisMinutosMesmoReabrindo()
    {
        var c = New();
        await c.Observe(Game(600));
        Pass(1);
        await c.Observe(null);
        Assert.Single(Files("pendentes"));
        Assert.Null(c.NextToAsk());
        Assert.True(c.ReadFast);

        var reopened = New(); // fechou e abriu o programinha
        Pass(121);
        var p = reopened.NextToAsk()!;
        Assert.Equal(600, p.Match.GameTime);
        Assert.NotEmpty(p.Match.Champion);

        reopened.MarkAsked(p.Match.Id); // fechou a janela sem escolher
        Assert.Null(reopened.NextToAsk());
        Assert.Single(reopened.Unresolved);
        Assert.Empty(_requests);

        await reopened.Answer(p.Match.Id, "Win");
        var sent = JsonNode.Parse(Assert.Single(_requests).Body)!;
        Assert.Equal(p.Match.Id, (string?)sent["submissionId"]);
        Assert.Equal("Win", (string?)sent["result"]);
        Assert.Empty(Files("pendentes"));
        Assert.Empty(Files("fila"));
    }

    [Fact]
    public async Task ReconexaoSegueComOMesmoId()
    {
        var c = New();
        await c.Observe(Game(600));
        await c.Observe(null);
        var id = Assert.Single(c.Unresolved).Match.Id;

        Pass(90);
        await c.Observe(Game(690));
        Assert.Empty(c.Unresolved);
        await c.Observe(Game(700, ended: true));
        Assert.Equal(id, (string?)JsonNode.Parse(Assert.Single(_requests).Body)!["submissionId"]);
    }

    [Fact]
    public async Task FecharOProgramaNoMeioDaPartidaGuardaALeitura()
    {
        var c = New();
        await c.Observe(Game(300));
        c.Flush();
        Assert.Single(Files("pendentes"));
    }

    [Theory]
    [InlineData(20, null)]        // mesmos jogadores, tempo voltou: revanche
    [InlineData(900, "Outro")]    // outros jogadores
    public async Task PartidaNovaComPendenciaAbertaPerguntaNaHora(double time, string? player)
    {
        var c = New();
        await c.Observe(Game(600));
        await c.Observe(null);
        var old = Assert.Single(c.Unresolved).Match.Id;

        Pass(30);
        await c.Observe(Game(time, firstPlayer: player));
        Assert.Equal(old, c.NextToAsk()?.Match.Id);
    }

    [Fact]
    public async Task RecusaNoPrimeiroEnvioVaiParaRecusadosComOMotivo()
    {
        _reply = _ => (400, """{"detail":"O jogo precisa ter 10 jogadores."}""");
        await New().Observe(Game(700, ended: true));
        Assert.Single(Files("recusados"));
        Assert.Empty(Files("fila"));
        Assert.Equal("O jogo precisa ter 10 jogadores.", Assert.Single(_notices));
    }

    [Fact]
    public async Task ConflitoNaoSeguraOsOutrosEOAvisoNaoRepete()
    {
        var reason = "Nenhuma série aberta tem exatamente esses 10 jogadores.";
        _reply = body => body.Contains("Outro") ? (201, "{}") : (409, $$"""{"detail":"{{reason}}"}""");
        var c = New();
        await c.Observe(Game(700, ended: true));
        await c.Observe(null);
        await c.Observe(Game(500, ended: true, firstPlayer: "Outro"));

        Assert.Single(Files("fila"));
        Assert.Equal([reason, "Placar enviado"], _notices);
        Assert.Equal(reason, c.LastReason);

        Pass(61);
        await c.RetryIfDue();
        Assert.Equal(2, _notices.Count);

        reason = "Mais de uma série aberta tem esses 10 jogadores.";
        Pass(61);
        await c.RetryIfDue();
        Assert.Equal(reason, _notices[^1]);
    }

    [Theory]
    [InlineData(401)]
    [InlineData(503)]
    public async Task ErroGeralParaARodadaESemDetailUsaOTextoPadrao(int status)
    {
        _reply = _ => (status, "");
        var c = New();
        await c.Observe(Game(700, ended: true));
        await c.Observe(null);
        _requests.Clear();
        await c.Observe(Game(500, ended: true, firstPlayer: "Outro"));
        Assert.Single(_requests);
        Assert.Equal(2, Files("fila").Length);
        Assert.Contains(status == 401 ? "Chave recusada" : "HTTP 503", c.LastReason);
    }

    [Fact]
    public async Task PingaSemChaveDuranteAPartidaEPara()
    {
        var c = New();
        await c.Observe(Game(10));
        await c.PingIfDue();
        await c.PingIfDue();
        Pass(120);
        await c.PingIfDue();
        Assert.Equal(2, _requests.Count);
        Assert.All(_requests, r => { Assert.Equal("/api/health", r.Path); Assert.Null(r.Key); });

        _reply = _ => (503, "");
        await c.Observe(Game(700, ended: true)); // fica na fila: continua pingando até 10 min
        _requests.Clear();
        Pass(121);
        await c.PingIfDue();
        Assert.Single(_requests);
        Pass(600);
        await c.PingIfDue();
        Assert.Single(_requests);
    }

    [Fact]
    public async Task LogContaOQueHouveSemChaveNemPlacar()
    {
        var c = New();
        await c.Observe(Game(600));
        await c.Observe(null);
        Pass(121);
        await c.Answer(c.NextToAsk()!.Match.Id, "Lose");

        var log = File.ReadAllText(Path.Combine(_dir, "log.txt"));
        Assert.Contains("fim não visto", log);
        Assert.Contains("HTTP 201", log);
        Assert.DoesNotContain("segredo", log);
        Assert.DoesNotContain("allgamedata", log);
        Assert.DoesNotContain("Fulano", log);
    }

    [Fact]
    public void LogTemLimiteEGuardaSoUmAnterior()
    {
        var log = new Log(_dir, maxBytes: 100);
        for (var i = 0; i < 20; i++) log.Write("linha de teste numero " + i);
        Assert.Equal(2, Directory.GetFiles(_dir, "log*.txt").Length);
        Assert.True(new FileInfo(Path.Combine(_dir, "log.txt")).Length < 200);
    }
}
