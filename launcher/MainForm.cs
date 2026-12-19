using System.Runtime.InteropServices;
using System.Text.Json.Nodes;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace StarfallLauncher;

/// <summary>Borderless window hosting the HTML interface in WebView2.</summary>
public sealed class MainForm : Form
{
    private readonly WebView2 web = new() { Dock = DockStyle.Fill, DefaultBackgroundColor = Color.FromArgb(255, 11, 13, 17) };
    private readonly Api api;

    [DllImport("user32.dll")] private static extern bool ReleaseCapture();
    [DllImport("user32.dll")] private static extern IntPtr SendMessage(IntPtr hWnd, int msg, int wParam, int lParam);
    [DllImport("dwmapi.dll")] private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int attrValue, int attrSize);

    public MainForm()
    {
        Text = "Starfall Launcher";
        Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); // starfall.ico is embedded into the exe
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        Size = new Size(1260, 780);
        MinimumSize = new Size(980, 640);
        BackColor = Color.FromArgb(9, 11, 16);
        Padding = new Padding(1);
        Controls.Add(web);
        api = new Api(this);
        HandleCreated += (_, _) => ApplyWindowChrome();
        Load += async (_, _) => await InitWeb();
    }

    private void ApplyWindowChrome()
    {
        try
        {
            int dark = 1;
            DwmSetWindowAttribute(Handle, 20, ref dark, sizeof(int)); // DWMWA_USE_IMMERSIVE_DARK_MODE
            int corner = 2; // DWMWCP_ROUND
            DwmSetWindowAttribute(Handle, 33, ref corner, sizeof(int)); // DWMWA_WINDOW_CORNER_PREFERENCE
            int border = 0x002C241E; // subtle dark cosmic hairline (BGR)
            DwmSetWindowAttribute(Handle, 34, ref border, sizeof(int)); // DWMWA_BORDER_COLOR
        }
        catch { /* Windows 10 or older DWM */ }
    }

    /// <summary>Lets the window be resized from its 1-px border even though it has no frame.</summary>
    protected override void WndProc(ref Message m)
    {
        const int WM_NCHITTEST = 0x84, HTLEFT = 10, HTRIGHT = 11, HTTOP = 12, HTBOTTOM = 15, HTBOTTOMRIGHT = 17, HTBOTTOMLEFT = 16, HTTOPRIGHT = 14, HTTOPLEFT = 13;
        base.WndProc(ref m);
        if (m.Msg != WM_NCHITTEST || WindowState == FormWindowState.Maximized) return;
        var p = PointToClient(new Point(m.LParam.ToInt32() & 0xFFFF, m.LParam.ToInt32() >> 16));
        const int g = 6;
        bool l = p.X < g, r = p.X > Width - g, t = p.Y < g, b = p.Y > Height - g;
        if (t && l) m.Result = (IntPtr)HTTOPLEFT;
        else if (t && r) m.Result = (IntPtr)HTTOPRIGHT;
        else if (b && l) m.Result = (IntPtr)HTBOTTOMLEFT;
        else if (b && r) m.Result = (IntPtr)HTBOTTOMRIGHT;
        else if (l) m.Result = (IntPtr)HTLEFT;
        else if (r) m.Result = (IntPtr)HTRIGHT;
        else if (t) m.Result = (IntPtr)HTTOP;
        else if (b) m.Result = (IntPtr)HTBOTTOM;
    }

    public void BeginDrag()
    {
        ReleaseCapture();
        SendMessage(Handle, 0xA1, 0x2, 0); // WM_NCLBUTTONDOWN on the caption
    }

    private async Task InitWeb()
    {
        string data = Path.Combine(Backend.Settings.Dir, "webview");
        var env = await CoreWebView2Environment.CreateAsync(null, data);
        await web.EnsureCoreWebView2Async(env);
        var core = web.CoreWebView2;
        core.Settings.AreDevToolsEnabled = false;
        core.Settings.IsStatusBarEnabled = false;
        core.Settings.AreDefaultContextMenusEnabled = false;
        core.Settings.IsZoomControlEnabled = false;
        core.SetVirtualHostNameToFolderMapping("starfall.launcher", Path.Combine(AppContext.BaseDirectory, "wwwroot"), CoreWebView2HostResourceAccessKind.Allow);
        core.WebMessageReceived += OnMessage;
        // links that try to open new windows go to the default browser instead
        core.NewWindowRequested += (_, e) =>
        {
            e.Handled = true;
            if (e.Uri.StartsWith("https://")) System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(e.Uri) { UseShellExecute = true });
        };
        web.Source = new Uri("https://starfall.launcher/index.html");
    }

    private async void OnMessage(object? sender, CoreWebView2WebMessageReceivedEventArgs e)
    {
        JsonNode? msg;
        try
        {
            msg = JsonNode.Parse(e.WebMessageAsJson);
        }
        catch
        {
            return;
        }
        string id = msg?["id"]?.ToString() ?? "";
        string method = msg?["method"]?.ToString() ?? "";
        var argsNode = msg?["args"];
        try
        {
            var extras = e.AdditionalObjects;
            if (extras != null && extras.Count > 0)
            {
                var objArgs = argsNode as JsonObject ?? new JsonObject();
                var paths = new JsonArray();
                foreach (var item in extras)
                {
                    if (item is CoreWebView2File wf && !string.IsNullOrWhiteSpace(wf.Path))
                        paths.Add(wf.Path);
                }
                if (paths.Count > 0) objArgs["paths"] = paths;
                argsNode = objArgs;
            }
        }
        catch { /* AdditionalObjects unsupported on very old runtimes */ }

        var reply = new JsonObject { ["id"] = id };
        try
        {
            var result = await Task.Run(() => api.Call(method, argsNode));
            reply["result"] = result;
        }
        catch (Exception ex)
        {
            reply["error"] = ex.Message;
        }
        Post(reply);
    }

    public void Emit(string type, JsonObject data)
    {
        if (type == "game" && data["state"]?.ToString() is { } state)
        {
            // while Minecraft runs, WebView2 trims its caches and memory (more RAM for the game); back to normal after
            void Level()
            {
                try
                {
                    if (web.CoreWebView2 != null)
                        web.CoreWebView2.MemoryUsageTargetLevel = state == "running" && StarfallLauncher.Backend.GameEngine.AnyRunning()
                            ? Microsoft.Web.WebView2.Core.CoreWebView2MemoryUsageTargetLevel.Low
                            : Microsoft.Web.WebView2.Core.CoreWebView2MemoryUsageTargetLevel.Normal;
                }
                catch { /* older WebView2 runtime */ }
            }
            if (InvokeRequired) BeginInvoke(Level); else Level();
        }
        data["event"] = type;
        Post(data);
    }

    private void Post(JsonObject obj)
    {
        string json = obj.ToJsonString();
        if (InvokeRequired) BeginInvoke(() => web.CoreWebView2?.PostWebMessageAsJson(json));
        else web.CoreWebView2?.PostWebMessageAsJson(json);
    }
}
