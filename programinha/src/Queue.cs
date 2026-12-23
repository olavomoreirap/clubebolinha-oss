namespace Programinha;

/// <summary>Grava num arquivo temporário e troca: ou o arquivo fica inteiro, ou não existe.</summary>
internal static class AtomicFile
{
    public static void Write(string path, string content)
    {
        File.WriteAllText(path + ".tmp", content);
        File.Move(path + ".tmp", path, true);
    }
}

/// <summary>Fila de envios pendentes em %LOCALAPPDATA%. Cada arquivo é o corpo do envio (sem a chave).</summary>
public sealed class SubmissionQueue
{
    private readonly string _dir;
    private readonly string _rejectedDir;

    public SubmissionQueue(string baseDir)
    {
        _dir = Path.Combine(baseDir, "fila");
        _rejectedDir = Path.Combine(baseDir, "recusados");
        Directory.CreateDirectory(_dir);
    }

    public void Add(string submissionId, string body) =>
        AtomicFile.Write(Path.Combine(_dir, submissionId + ".json"), body);

    public IReadOnlyList<string> Pending() =>
        Directory.GetFiles(_dir, "*.json").OrderBy(File.GetCreationTimeUtc).ToList();

    public void Remove(string path) => File.Delete(path);

    /// <summary>Servidor recusou de vez (corpo inválido): tira da fila para não tentar para sempre.</summary>
    public void Reject(string path)
    {
        Directory.CreateDirectory(_rejectedDir);
        File.Move(path, Path.Combine(_rejectedDir, Path.GetFileName(path)), true);
    }
}
