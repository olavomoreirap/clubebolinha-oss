using System.Text.Json;

namespace Programinha;

/// <summary>Partida que sumiu sem GameEnd, esperando o dono dizer quem ganhou.</summary>
public sealed record PendingMatch(MatchInfo Match)
{
    /// <summary>A janela já foi aberta e fechada sem resposta: fica só no menu.</summary>
    public bool Asked { get; init; }

    /// <summary>Começou outra partida: perguntar já, sem esperar os 2 minutos.</summary>
    public bool Due { get; init; }

    public string Describe() =>
        $"{Match.StartedUtc.ToLocalTime():HH:mm}, {(int)Match.GameTime / 60} min"
        + (Match.Champion.Length > 0 ? ", " + Match.Champion : "");
}

/// <summary>Um arquivo por partida em %LOCALAPPDATA%\...\pendentes.</summary>
public sealed class PendingStore
{
    private readonly string _dir;

    public PendingStore(string baseDir)
    {
        _dir = Path.Combine(baseDir, "pendentes");
        Directory.CreateDirectory(_dir);
    }

    private string FileOf(string id) => Path.Combine(_dir, id + ".json");

    public void Save(PendingMatch p) => AtomicFile.Write(FileOf(p.Match.Id), JsonSerializer.Serialize(p));

    public PendingMatch? Find(string id) => All().FirstOrDefault(p => p.Match.Id == id);

    public void Delete(string id) => File.Delete(FileOf(id));

    public IReadOnlyList<PendingMatch> All()
    {
        var list = new List<PendingMatch>();
        foreach (var path in Directory.GetFiles(_dir, "*.json"))
        {
            try
            {
                if (JsonSerializer.Deserialize<PendingMatch>(File.ReadAllText(path)) is { Match: not null } p) list.Add(p);
            }
            catch (Exception e) when (e is IOException or JsonException) { }
        }
        return list.OrderBy(p => p.Match.SeenAtUtc).ToList();
    }
}
