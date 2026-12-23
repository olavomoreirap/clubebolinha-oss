using System.Drawing.Drawing2D;

namespace Programinha;

public sealed class TrayApp : ApplicationContext
{
    private readonly NotifyIcon _icon = new() { Visible = true };
    private readonly Icon _gray = MakeIcon(Color.Gray), _green = MakeIcon(Color.SeaGreen);
    private readonly HttpClient _live = Net.CreateLiveClient();
    private readonly HttpClient _site = new() { Timeout = TimeSpan.FromSeconds(20) };
    private readonly CancellationTokenSource _stop = new();
    private readonly System.Windows.Forms.Timer _timer = new() { Interval = 5000 };
    private readonly ToolStripMenuItem _startup = new("Iniciar com o Windows") { CheckOnClick = true };
    private readonly Coordinator _coord;
    private readonly ContextMenuStrip _menu = new();
    private readonly List<ToolStripItem> _status = [];
    private Settings _cfg = Settings.Load();
    private AskForm? _ask;
    private bool _reading;

    public TrayApp()
    {
        _coord = new Coordinator(Settings.Dir, _site, () => _cfg, Notify, stop: _stop.Token);
        _coord.Resumed += id => { if (_ask?.MatchId == id) _ask.Close(); };

        var cfg = new ToolStripMenuItem("Configurar...");
        cfg.Click += (_, _) => OpenConfig();
        _startup.Checked = Settings.StartsWithWindows;
        _startup.Click += (_, _) => Settings.SetStartsWithWindows(_startup.Checked);
        var quit = new ToolStripMenuItem("Sair");
        quit.Click += (_, _) => { _coord.Flush(); _stop.Cancel(); _icon.Visible = false; ExitThread(); };
        _menu.Items.AddRange([cfg, _startup, new ToolStripSeparator(), quit]);
        _menu.Opening += (_, _) => RefreshMenu();
        _icon.ContextMenuStrip = _menu;
        _icon.DoubleClick += (_, _) => OpenConfig();
        SetState(false);

        _timer.Tick += async (_, _) => await TickAsync();
        _timer.Start();
        if (!_cfg.IsConfigured) OpenConfig();
    }

    private void OpenConfig()
    {
        using var f = new ConfigForm(_cfg);
        if (f.ShowDialog() == DialogResult.OK)
        {
            _cfg = Settings.Load();
            Notify("Configuração salva.");
            _ = _coord.DrainAsync();
        }
    }

    /// <summary>Só a leitura do jogo é esperada aqui; envio e ping correm soltos para não atrasar a próxima.</summary>
    private async Task TickAsync()
    {
        if (_reading) return;
        _reading = true;
        try
        {
            var snapshot = await Net.ReadLiveAsync(_live, _stop.Token);
            if (_stop.IsCancellationRequested) return;
            _ = _coord.Observe(snapshot);
            _ = _coord.RetryIfDue();
            _ = _coord.PingIfDue();
            SetState(_coord.State != TrackerState.NoGame);
            _timer.Interval = _coord.ReadFast ? 1000 : 5000;
            if (_ask is null && _coord.NextToAsk() is { } next) Ask(next);
        }
        catch (OperationCanceledException) { }
        finally { _reading = false; }
    }

    private void Ask(PendingMatch p)
    {
        _ask?.Close();
        var form = new AskForm(p);
        form.FormClosed += (_, _) =>
        {
            if (_ask == form) _ask = null;
            switch (form.Choice)
            {
                case "Discard": _coord.Discard(form.MatchId); break;
                case { } result: _ = _coord.Answer(form.MatchId, result); break;
                default: _coord.MarkAsked(form.MatchId); break;
            }
            form.Dispose();
        };
        _ask = form;
        form.Show();
    }

    /// <summary>No topo do menu: quantos placares faltam, o último motivo e as partidas sem resultado.</summary>
    private void RefreshMenu()
    {
        foreach (var item in _status) { _menu.Items.Remove(item); item.Dispose(); }
        _status.Clear();

        var unresolved = _coord.Unresolved;
        var total = _coord.Queued + unresolved.Count;
        if (total == 0) return;
        _status.Add(new ToolStripMenuItem("Placares pendentes: " + total) { Enabled = false });
        if (_coord.LastReason is { } why)
            _status.Add(new ToolStripMenuItem(why.Length > 70 ? why[..70] + "..." : why) { Enabled = false, ToolTipText = why });
        foreach (var p in unresolved)
        {
            var item = new ToolStripMenuItem("Quem ganhou? Partida das " + p.Describe());
            item.Click += (_, _) => Ask(p);
            _status.Add(item);
        }
        _status.Add(new ToolStripSeparator());
        for (var i = 0; i < _status.Count; i++) _menu.Items.Insert(i, _status[i]);
    }

    private void SetState(bool inMatch)
    {
        _icon.Icon = inMatch ? _green : _gray;
        _icon.Text = inMatch ? "Programinha: partida Mayhem em andamento" : "Programinha: sem partida Mayhem";
    }

    private void Notify(string text) => _icon.ShowBalloonTip(4000, "Clube do Bolinha", text, ToolTipIcon.Info);

    private static Icon MakeIcon(Color c)
    {
        using var bmp = new Bitmap(32, 32);
        using (var g = Graphics.FromImage(bmp))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            using var b = new SolidBrush(c);
            g.FillEllipse(b, 3, 3, 26, 26);
        }
        return Icon.FromHandle(bmp.GetHicon());
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing) { _ask?.Dispose(); _timer.Dispose(); _icon.Dispose(); _live.Dispose(); _site.Dispose(); }
        base.Dispose(disposing);
    }
}
