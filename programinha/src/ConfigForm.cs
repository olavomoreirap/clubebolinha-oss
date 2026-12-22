namespace Programinha;

public sealed class ConfigForm : Form
{
    private readonly TextBox _url = new() { Width = 340 };
    private readonly TextBox _key = new() { Width = 340, UseSystemPasswordChar = true };
    private readonly Label _msg = new() { AutoSize = true, ForeColor = Color.Firebrick };

    public ConfigForm(Settings cfg)
    {
        Text = "Programinha do Clube do Bolinha";
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = MinimizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        AutoSize = true; AutoSizeMode = AutoSizeMode.GrowAndShrink;
        Padding = new Padding(14);

        _url.Text = cfg.SiteUrl;
        _key.PlaceholderText = cfg.IsConfigured ? "(já guardada; cole outra só para trocar)" : "cbp_...";
        var ok = new Button { Text = "Salvar", AutoSize = true, DialogResult = DialogResult.None };
        var cancel = new Button { Text = "Cancelar", AutoSize = true, DialogResult = DialogResult.Cancel };
        var panel = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, WrapContents = false };
        panel.Controls.Add(new Label { Text = "Endereço do site (https://...)", AutoSize = true });
        panel.Controls.Add(_url);
        panel.Controls.Add(new Label { Text = "Chave do programinha (do seu perfil no site)", AutoSize = true, Margin = new Padding(3, 10, 3, 0) });
        panel.Controls.Add(_key);
        panel.Controls.Add(_msg);
        panel.Controls.Add(new FlowLayoutPanel { AutoSize = true, Controls = { ok, cancel }, Margin = new Padding(0, 8, 0, 0) });
        Controls.Add(panel);
        CancelButton = cancel; AcceptButton = ok;

        ok.Click += (_, _) =>
        {
            if (!Settings.TryNormalizeUrl(_url.Text, out var url))
            {
                _msg.Text = "Endereço inválido. Use https://... (http só para localhost).";
                return;
            }
            var key = _key.Text.Trim();
            if (key.Length == 0 && !cfg.IsConfigured) { _msg.Text = "Cole a chave cbp_..."; return; }
            if (key.Length > 0 && !key.StartsWith("cbp_")) { _msg.Text = "A chave começa com cbp_"; return; }
            cfg.SiteUrl = url;
            if (key.Length > 0) cfg.SetKey(key);
            cfg.Save();
            DialogResult = DialogResult.OK;
        };
    }
}
