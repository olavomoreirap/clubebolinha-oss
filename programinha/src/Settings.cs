using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using Microsoft.Win32;

namespace Programinha;

/// <summary>Endereço do site em texto; a chave cbp_... só protegida com DPAPI (usuário atual). Nunca vai para log.</summary>
public sealed class Settings
{
    public static readonly string Dir = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "ClubeBolinhaPrograminha");
    private static string FilePath => Path.Combine(Dir, "config.json");

    public string SiteUrl { get; set; } = "";
    public string ProtectedKey { get; set; } = "";

    public bool IsConfigured => SiteUrl.Length > 0 && ProtectedKey.Length > 0;

    public string? GetKey()
    {
        if (ProtectedKey.Length == 0) return null;
        try
        {
            var raw = ProtectedData.Unprotect(Convert.FromBase64String(ProtectedKey), null, DataProtectionScope.CurrentUser);
            return Encoding.UTF8.GetString(raw);
        }
        catch (Exception e) when (e is CryptographicException or FormatException) { return null; }
    }

    public void SetKey(string key) =>
        ProtectedKey = Convert.ToBase64String(
            ProtectedData.Protect(Encoding.UTF8.GetBytes(key.Trim()), null, DataProtectionScope.CurrentUser));

    /// <summary>https obrigatório, exceto para localhost (testes locais).</summary>
    public static bool TryNormalizeUrl(string input, out string url)
    {
        url = "";
        if (!Uri.TryCreate(input.Trim(), UriKind.Absolute, out var u)) return false;
        var local = u.IsLoopback;
        if (u.Scheme != Uri.UriSchemeHttps && !(local && u.Scheme == Uri.UriSchemeHttp)) return false;
        url = u.GetLeftPart(UriPartial.Authority);
        return true;
    }

    public static Settings Load()
    {
        try
        {
            return JsonSerializer.Deserialize<Settings>(File.ReadAllText(FilePath)) ?? new Settings();
        }
        catch (Exception e) when (e is IOException or JsonException) { return new Settings(); }
    }

    public void Save()
    {
        Directory.CreateDirectory(Dir);
        File.WriteAllText(FilePath, JsonSerializer.Serialize(this));
    }

    private const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
    private const string RunName = "ClubeBolinhaPrograminha";

    public static bool StartsWithWindows
    {
        get
        {
            using var k = Registry.CurrentUser.OpenSubKey(RunKey);
            return k?.GetValue(RunName) is string;
        }
    }

    public static void SetStartsWithWindows(bool on)
    {
        using var k = Registry.CurrentUser.CreateSubKey(RunKey);
        if (on) k.SetValue(RunName, $"\"{Environment.ProcessPath}\"");
        else k.DeleteValue(RunName, false);
    }
}
