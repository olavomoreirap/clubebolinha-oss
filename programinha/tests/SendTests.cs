using System.Net;
using Xunit;

namespace Programinha.Tests;

public class SendTests
{
    private static async Task<(SendOutcome, string?, string?, string?)> Run(int status)
    {
        var port = new Random().Next(20000, 40000);
        using var listener = new HttpListener();
        listener.Prefixes.Add($"http://localhost:{port}/");
        listener.Start();
        string? key = null, path = null, body = null;
        var serve = Task.Run(async () =>
        {
            var ctx = await listener.GetContextAsync();
            key = ctx.Request.Headers["X-Programinha-Key"];
            path = ctx.Request.Url!.AbsolutePath;
            body = await new StreamReader(ctx.Request.InputStream).ReadToEndAsync();
            ctx.Response.StatusCode = status;
            ctx.Response.Close();
        });
        var cfg = new Settings { SiteUrl = $"http://localhost:{port}" };
        cfg.SetKey("cbp_teste");
        using var http = new HttpClient();
        var (outcome, _) = await Net.SendAsync(http, cfg, "{\"x\":1}", CancellationToken.None);
        await serve;
        return (outcome, key, path, body);
    }

    [Theory]
    [InlineData(201, SendOutcome.Sent)]
    [InlineData(200, SendOutcome.Sent)]   // duplicado: o site já tinha, não reenviar
    [InlineData(400, SendOutcome.Rejected)]
    [InlineData(401, SendOutcome.Retry)]
    [InlineData(503, SendOutcome.Retry)]
    public async Task EnviaComAChaveNoHeaderEClassificaARespostaDoSite(int status, SendOutcome expected)
    {
        var (outcome, key, path, body) = await Run(status);
        Assert.Equal(expected, outcome);
        Assert.Equal("cbp_teste", key);
        Assert.Equal("/api/ingest/game", path);
        Assert.Equal("{\"x\":1}", body);
    }

    [Fact]
    public void ChaveFicaCifradaNoArquivoENaoEmTextoPuro()
    {
        var cfg = new Settings();
        cfg.SetKey("cbp_segredo123");
        Assert.DoesNotContain("segredo123", cfg.ProtectedKey);
        Assert.Equal("cbp_segredo123", cfg.GetKey());
    }
}
