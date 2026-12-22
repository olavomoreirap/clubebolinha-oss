using Xunit;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text.Json;
using Programinha;

namespace Programinha.Tests;

public class MatchTrackerTests
{
    // Captura anonimizada (nomes fictícios) de uma partida Mayhem (KIWI) já com o evento GameEnd.
    private static string Fixture() =>
        File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "fixtures", "ultimo-anonimo.json"));

    private static string WithoutGameEnd(string json)
    {
        var node = System.Text.Json.Nodes.JsonNode.Parse(json)!;
        var events = node["events"]!["Events"]!.AsArray();
        for (var i = events.Count - 1; i >= 0; i--)
            if ((string?)events[i]!["EventName"] == "GameEnd") events.RemoveAt(i);
        return node.ToJsonString();
    }

    [Fact]
    public void DetectaFimDeJogoNaCapturaEEnviaOUltimoSnapshotComResultado()
    {
        var t = new MatchTracker();
        var sub = t.Observe(Fixture());
        Assert.NotNull(sub);
        Assert.Equal("Lose", sub!.Result);
        Assert.Equal(TrackerState.Ended, t.State);
        Assert.True(Guid.TryParse(sub.SubmissionId, out _));

        // Corpo no formato do /api/ingest/game.
        using var body = JsonDocument.Parse(MatchTracker.ToBody(sub));
        Assert.Equal(sub.SubmissionId, body.RootElement.GetProperty("submissionId").GetString());
        Assert.Equal("Lose", body.RootElement.GetProperty("result").GetString());
        Assert.Equal("KIWI", body.RootElement.GetProperty("allgamedata").GetProperty("gameData").GetProperty("gameMode").GetString());
    }

    [Fact]
    public void PartidaEmAndamentoFicaVerdeENaoEnvia_FimSoUmaVez_ENovaPartidaTemOutroId()
    {
        var t = new MatchTracker();
        Assert.Null(t.Observe(null));
        Assert.Equal(TrackerState.NoGame, t.State);

        Assert.Null(t.Observe(WithoutGameEnd(Fixture())));
        Assert.Equal(TrackerState.InMatch, t.State);

        var first = t.Observe(Fixture());
        Assert.NotNull(first);
        Assert.Null(t.Observe(Fixture())); // GameEnd continua nas leituras seguintes: não duplica

        Assert.Null(t.Observe(null)); // API do jogo some depois do fim
        Assert.Equal(TrackerState.NoGame, t.State);

        t.Observe(WithoutGameEnd(Fixture()));
        var second = t.Observe(Fixture());
        Assert.NotNull(second);
        Assert.NotEqual(first!.SubmissionId, second!.SubmissionId);
    }

    [Fact]
    public void IgnoraPartidaQueNaoEMayhem()
    {
        var node = System.Text.Json.Nodes.JsonNode.Parse(Fixture())!;
        node["gameData"]!["gameMode"] = "CLASSIC";
        var t = new MatchTracker();
        Assert.Null(t.Observe(node.ToJsonString()));
        Assert.Equal(TrackerState.NoGame, t.State);
    }

    [Fact]
    public void CertificadoDaPortaDoJogoSoValeSeVierDaCadeiaDaRiot()
    {
        using var rsa = RSA.Create(2048);
        var rootReq = new CertificateRequest("CN=Riot teste", rsa, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1);
        rootReq.CertificateExtensions.Add(new X509BasicConstraintsExtension(true, false, 0, true));
        using var root = rootReq.CreateSelfSigned(DateTimeOffset.UtcNow.AddDays(-1), DateTimeOffset.UtcNow.AddDays(30));

        using var leafKey = RSA.Create(2048);
        var leafReq = new CertificateRequest("CN=127.0.0.1", leafKey, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1);
        using var leaf = leafReq.Create(root, DateTimeOffset.UtcNow.AddDays(-1), DateTimeOffset.UtcNow.AddDays(10), [1, 2, 3]);

        using var otherKey = RSA.Create(2048);
        using var other = new CertificateRequest("CN=Outra CA", otherKey, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1)
            .CreateSelfSigned(DateTimeOffset.UtcNow.AddDays(-1), DateTimeOffset.UtcNow.AddDays(30));

        var errs = System.Net.Security.SslPolicyErrors.RemoteCertificateChainErrors;
        Assert.True(Net.ValidateLive(root, leaf, errs));
        Assert.False(Net.ValidateLive(other, leaf, errs));
        Assert.False(Net.ValidateLive(root, null, errs));
    }

    [Theory]
    [InlineData("https://meusite.com.br/", true, "https://meusite.com.br")]
    [InlineData("http://localhost:8080", true, "http://localhost:8080")]
    [InlineData("http://meusite.com.br", false, "")]
    [InlineData("nao e url", false, "")]
    public void EnderecoDoSiteExigeHttpsForaDeLocalhost(string input, bool ok, string expected)
    {
        Assert.Equal(ok, Settings.TryNormalizeUrl(input, out var url));
        Assert.Equal(expected, url);
    }
}
