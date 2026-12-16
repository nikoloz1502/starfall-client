using System.Runtime.InteropServices;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace StarfallLauncher;

/// <summary>
/// Microsoft sign-in page in its own window. The user types their credentials on Microsoft's site; the launcher only
/// picks up the one-time code from the final redirect and never sees the password.
/// </summary>
public sealed class LoginForm : Form
{
    private readonly WebView2 web = new() { Dock = DockStyle.Fill, DefaultBackgroundColor = Color.FromArgb(255, 11, 14, 20) };
    public string? Code { get; private set; }
    public string? Error { get; private set; }

    [DllImport("dwmapi.dll")] private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int attrValue, int attrSize);

    public LoginForm()
    {
        Text = "Вход в Microsoft — Starfall Launcher";
        Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
        StartPosition = FormStartPosition.CenterParent;
        Size = new Size(520, 700);
        BackColor = Color.FromArgb(11, 14, 20);
        Controls.Add(web);
        HandleCreated += (_, _) =>
        {
            try
            {
                int dark = 1;
                DwmSetWindowAttribute(Handle, 20, ref dark, sizeof(int));
            }
            catch { }
        };
        Load += async (_, _) => await Init();
    }

    private async Task Init()
    {
        try
        {
            var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(Backend.Settings.Dir, "webview-login"));
            await web.EnsureCoreWebView2Async(env);
            web.CoreWebView2.Settings.AreDevToolsEnabled = false;
            web.CoreWebView2.NavigationStarting += (_, e) =>
            {
                if (!e.Uri.StartsWith(Backend.Accounts.Redirect, StringComparison.OrdinalIgnoreCase)) return;
                var q = System.Web.HttpUtility.ParseQueryString(new Uri(e.Uri).Query);
                if (q["code"] == null && q["error"] == null) return; // an intermediate page, not the final redirect
                e.Cancel = true;
                Code = q["code"];
                if (Code == null) Error = q["error_description"] ?? q["error"] ?? "вход отменён";
                DialogResult = Code != null ? DialogResult.OK : DialogResult.Cancel;
                Close();
            };
            web.CoreWebView2.Navigate(Backend.Accounts.AuthorizeUrl);
        }
        catch (Exception ex)
        {
            Error = ex.Message;
            Close();
        }
    }
}
