namespace Programinha;

/// <summary>log.txt com hora, para saber o que aconteceu. Nunca recebe a chave nem o corpo do placar.</summary>
public sealed class Log(string baseDir, long maxBytes = 1024 * 1024)
{
    private readonly string _path = Path.Combine(baseDir, "log.txt");
    private readonly string _old = Path.Combine(baseDir, "log.1.txt");

    public void Write(string line)
    {
        try
        {
            var file = new FileInfo(_path);
            if (file.Exists && file.Length >= maxBytes) File.Move(_path, _old, true);
            File.AppendAllText(_path, $"{DateTime.Now:yyyy-MM-dd HH:mm:ss} {line}{Environment.NewLine}");
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException) { } // log nunca derruba o app
    }
}
