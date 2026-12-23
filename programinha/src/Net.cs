using System.Net;
using System.Net.Http.Headers;
using System.Net.Security;
using System.Reflection;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Text.Json;

namespace Programinha;

public enum SendOutcome { Sent, Retry, Rejected }

/// <summary>Status é o código HTTP, ou null quando não houve resposta.</summary>
public sealed record SendResult(SendOutcome Outcome, string Message, int? Status = null)
{
    public void Deconstruct(out SendOutcome outcome, out string message) => (outcome, message) = (Outcome, Message);
}

public static class Net
{
    public const string LiveUrl = "https://127.0.0.1:2999/liveclientdata/allgamedata";

    /// <summary>Cliente da porta 2999: aceita só 127.0.0.1 e só com a cadeia da Riot (riotgames.crt embutido).</summary>
    public static HttpClient CreateLiveClient()
    {
        var riot = LoadRiotCert();
        var handler = new SocketsHttpHandler
        {
            SslOptions = new SslClientAuthenticationOptions
            {
                RemoteCertificateValidationCallback = (_, cert, _, errors) =>
                    ValidateLive(riot, cert, errors)
            }
        };
        return new HttpClient(handler) { Timeout = TimeSpan.FromSeconds(4) };
    }

    private static X509Certificate2 LoadRiotCert()
    {
        using var s = Assembly.GetExecutingAssembly().GetManifestResourceStream("riotgames.crt")
            ?? throw new InvalidOperationException("Certificado da Riot não está embutido.");
        using var ms = new MemoryStream();
        s.CopyTo(ms);
        return X509CertificateLoader.LoadCertificate(PemToDer(Encoding.ASCII.GetString(ms.ToArray())));
    }

    private static byte[] PemToDer(string pem)
    {
        var b64 = string.Concat(pem.Split('\n')
            .Select(l => l.Trim()).Where(l => l.Length > 0 && !l.StartsWith("-----")));
        return Convert.FromBase64String(b64);
    }

    public static bool ValidateLive(X509Certificate2 riotRoot, X509Certificate? cert, SslPolicyErrors errors)
    {
        if (cert is null) return false;
        // O nome não precisa bater (o endereço é sempre 127.0.0.1, fixo no código); a cadeia até a Riot precisa.
        using var chain = new X509Chain();
        chain.ChainPolicy.TrustMode = X509ChainTrustMode.CustomRootTrust;
        chain.ChainPolicy.CustomTrustStore.Add(riotRoot);
        chain.ChainPolicy.RevocationMode = X509RevocationMode.NoCheck;
        return chain.Build(new X509Certificate2(cert));
    }

    public static async Task<string?> ReadLiveAsync(HttpClient live, CancellationToken ct)
    {
        try
        {
            using var r = await live.GetAsync(LiveUrl, ct);
            return r.IsSuccessStatusCode ? await r.Content.ReadAsStringAsync(ct) : null;
        }
        catch (Exception e) when (e is HttpRequestException or TaskCanceledException or IOException) { return null; }
    }

    /// <summary>Validação normal de certificado (HttpClient padrão). A chave vai só no header, nunca em log.</summary>
    public static async Task<SendResult> SendAsync(HttpClient site, Settings cfg, string body, CancellationToken ct)
    {
        var key = cfg.GetKey();
        if (key is null || !Settings.TryNormalizeUrl(cfg.SiteUrl, out var baseUrl))
            return new(SendOutcome.Retry, "Programinha sem configuração.");
        using var req = new HttpRequestMessage(HttpMethod.Post, baseUrl + "/api/ingest/game")
        {
            Content = new StringContent(body, Encoding.UTF8, new MediaTypeHeaderValue("application/json"))
        };
        req.Headers.Add("X-Programinha-Key", key);
        try
        {
            using var r = await site.SendAsync(req, ct);
            var code = (int)r.StatusCode;
            if (code is 200 or 201) return new(SendOutcome.Sent, "Placar enviado.", code);
            var detail = Detail(await r.Content.ReadAsStringAsync(ct));
            if (code is 400 or 413 or 422)
                return new(SendOutcome.Rejected, detail ?? "O site recusou o placar (HTTP " + code + ").", code);
            if (code is 401 or 403)
                return new(SendOutcome.Retry, detail ?? "Chave recusada pelo site. Confira a chave no menu Configurar.", code);
            return new(SendOutcome.Retry, detail ?? "O site respondeu HTTP " + code + ". Tento de novo em 1 minuto.", code);
        }
        catch (Exception e) when (e is HttpRequestException or TaskCanceledException or IOException)
        {
            return new(SendOutcome.Retry, "Sem conexão com o site. Tento de novo em 1 minuto.");
        }
    }

    /// <summary>O "detail" do erro que o site devolve (ProblemDetail), se houver.</summary>
    private static string? Detail(string body)
    {
        try
        {
            using var d = JsonDocument.Parse(body);
            return d.RootElement.ValueKind == JsonValueKind.Object && d.RootElement.TryGetProperty("detail", out var v)
                && v.ValueKind == JsonValueKind.String && v.GetString() is { Length: > 0 } text ? text : null;
        }
        catch (JsonException) { return null; }
    }

    /// <summary>GET /api/health, sem a chave. Só para o back não dormir: qualquer falha é ignorada.</summary>
    public static async Task PingAsync(HttpClient site, string siteUrl, CancellationToken ct)
    {
        if (!Settings.TryNormalizeUrl(siteUrl, out var baseUrl)) return;
        try { using var r = await site.GetAsync(baseUrl + "/api/health", ct); }
        catch (Exception e) when (e is HttpRequestException or TaskCanceledException or IOException) { }
    }
}
