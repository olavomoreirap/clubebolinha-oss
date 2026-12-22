namespace Programinha;

internal static class Program
{
    [STAThread]
    private static void Main()
    {
        using var mutex = new Mutex(true, "ClubeBolinhaPrograminha.single", out var first);
        if (!first) return; // já está rodando perto do relógio
        ApplicationConfiguration.Initialize();
        Application.Run(new TrayApp());
    }
}
