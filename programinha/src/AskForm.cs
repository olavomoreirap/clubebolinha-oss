namespace Programinha;

/// <summary>"Quem ganhou?" no canto da tela, sem tirar o foco de quem está jogando.</summary>
public sealed class AskForm : Form
{
    public string MatchId { get; }

    /// <summary>"Win", "Lose", "Discard" ou null se fechou sem escolher.</summary>
    public string? Choice { get; private set; }

    public AskForm(PendingMatch p)
    {
        MatchId = p.Match.Id;
        Text = "Clube do Bolinha";
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = MinimizeBox = false;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.Manual;
        AutoSize = true; AutoSizeMode = AutoSizeMode.GrowAndShrink;
        Padding = new Padding(14);

        var panel = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, WrapContents = false };
        panel.Controls.Add(new Label
        {
            Text = "Não vi o fim da partida. Quem ganhou?", AutoSize = true,
            Font = new Font(Font, FontStyle.Bold)
        });
        panel.Controls.Add(new Label { Text = "Partida das " + p.Describe(), AutoSize = true, Margin = new Padding(3, 6, 3, 0) });
        var buttons = new FlowLayoutPanel { AutoSize = true, WrapContents = false, Margin = new Padding(0, 10, 0, 0) };
        foreach (var (label, choice) in new[] { ("Ganhamos", "Win"), ("Perdemos", "Lose"), ("Descartar", "Discard") })
        {
            var b = new Button { Text = label, AutoSize = true };
            b.Click += (_, _) => { Choice = choice; Close(); };
            buttons.Controls.Add(b);
        }
        panel.Controls.Add(buttons);
        Controls.Add(panel);
    }

    protected override bool ShowWithoutActivation => true;

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ExStyle |= 0x00000008; // WS_EX_TOPMOST (a propriedade TopMost roubaria o foco)
            return cp;
        }
    }

    protected override void OnLoad(EventArgs e)
    {
        base.OnLoad(e);
        var area = Screen.PrimaryScreen!.WorkingArea;
        Location = new Point(area.Right - Width - 12, area.Bottom - Height - 12);
    }
}
