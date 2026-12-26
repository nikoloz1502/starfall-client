using System.Net.Http.Headers;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>Launcher settings, stored in %APPDATA%\StarfallLauncher\settings.json.</summary>
public sealed class Settings
{
    public string Language { get; set; } = "auto";         // auto | ru | en
    public string Theme { get; set; } = "dark";            // dark | glass | midnight | oled
    public string Accent { get; set; } = "#5B8CFF";
    public int MaxRamMb { get; set; } = 4096;
    public bool CloseOnLaunch { get; set; } = false;
    public bool AutoUpdate { get; set; } = true;
    // where downloaded Starfall jars go; the launcher also reads the "starfall" folder next to itself (see Builds.StarfallFolders)
    public string UpdateFolder { get; set; } = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "StarfallLauncher", "starfall");
    public string UpdateRepo { get; set; } = "";           // GitHub owner/repo with releases; empty = Updater.DefaultRepo
    public string CurseForgeKey { get; set; } = "";
    public string JavaPath { get; set; } = "";             // empty = Java that Mojang ships for the version
    public string InstancesDir { get; set; } = "";         // empty = %APPDATA%\StarfallLauncher\instances
    public bool OldBuildsImported { get; set; } = false;   // one-time copy of builds made by older launcher versions
    public string MainBuild { get; set; } = "starfall client";
    public string StarfallVersion { get; set; } = "latest";
    public string Wallpaper { get; set; } = "space";       // space | sunset | aurora | stars | nebula
    public string Style { get; set; } = "smooth";          // smooth | pixel (like the client's two looks)
    public string SmoothFont { get; set; } = "inter";      // inter | segoe | calibri | trebuchet | verdana | georgia | consolas | custom
    public string CustomFontName { get; set; } = "";       // display filename of imported custom font
    public double AnimSpeed { get; set; } = 1.0;           // background animation speed
    public int Particles { get; set; } = 2;                // 0 few … 3 many stars and particles
    public int PanelOpacity { get; set; } = 85;            // % for panels over the background
    public int Radius { get; set; } = 12;                  // corner roundness in the smooth style
    public bool ReduceMotion { get; set; } = false;
    public bool ShowNews { get; set; } = true;
    public bool CountMe { get; set; } = true;              // include this installation in the anonymous number of players

    private static readonly JsonSerializerOptions Json = new() { WriteIndented = true };

    public static string Dir => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "StarfallLauncher");
    private static string FilePath => Path.Combine(Dir, "settings.json");

    public static Settings Load()
    {
        try
        {
            if (File.Exists(FilePath)) return JsonSerializer.Deserialize<Settings>(File.ReadAllText(FilePath)) ?? new Settings();
        }
        catch { /* corrupt file: start with defaults */ }
        return new Settings();
    }

    public void Save()
    {
        Directory.CreateDirectory(Dir);
        File.WriteAllText(FilePath, JsonSerializer.Serialize(this, Json));
    }
}

/// <summary>Where builds live: the launcher's own folder (or one picked in settings). No other launcher is used.</summary>
public static class Paths
{
    public static string OwnInstances => Path.Combine(Settings.Dir, "instances");

    public static string Instances(Settings s) =>
        string.IsNullOrWhiteSpace(s.InstancesDir) ? OwnInstances : s.InstancesDir;
}

/// <summary>Shared HTTP client with a launcher user agent (Modrinth asks clients to identify themselves).</summary>
public static class Http
{
    public static readonly HttpClient Client = Create();

    private static HttpClient Create()
    {
        var c = new HttpClient { Timeout = TimeSpan.FromMinutes(5) };
        c.DefaultRequestHeaders.UserAgent.Add(new ProductInfoHeaderValue("StarfallLauncher", "1.1"));
        return c;
    }

    public static async Task<JsonNode> GetJson(string url, Dictionary<string, string>? headers = null)
    {
        using var req = new HttpRequestMessage(HttpMethod.Get, url);
        if (headers != null) foreach (var h in headers) req.Headers.TryAddWithoutValidation(h.Key, h.Value);
        using var res = await Client.SendAsync(req);
        string body = await res.Content.ReadAsStringAsync();
        if (!res.IsSuccessStatusCode) throw new Exception($"HTTP {(int)res.StatusCode}: {Trim(body)}");
        return JsonNode.Parse(body)!;
    }

    public static async Task<JsonNode> PostJson(string url, JsonNode payload, Dictionary<string, string>? headers = null)
    {
        using var req = new HttpRequestMessage(HttpMethod.Post, url)
        {
            Content = new StringContent(payload.ToJsonString(), System.Text.Encoding.UTF8, "application/json")
        };
        if (headers != null) foreach (var h in headers) req.Headers.TryAddWithoutValidation(h.Key, h.Value);
        using var res = await Client.SendAsync(req);
        string body = await res.Content.ReadAsStringAsync();
        if (!res.IsSuccessStatusCode) throw new Exception($"HTTP {(int)res.StatusCode}: {Trim(body)}");
        return JsonNode.Parse(body)!;
    }

    public static async Task<JsonNode> PostForm(string url, Dictionary<string, string> form)
    {
        using var res = await Client.PostAsync(url, new FormUrlEncodedContent(form));
        string body = await res.Content.ReadAsStringAsync();
        if (!res.IsSuccessStatusCode) throw new Exception($"HTTP {(int)res.StatusCode}: {Trim(body)}");
        return JsonNode.Parse(body)!;
    }

    /// <summary>Downloads to a temp file first, then moves into place, so a failed download never leaves half a jar.</summary>
    public static async Task Download(string url, string target, Action<double>? progress = null)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(target)!);
        string tmp = target + ".part";
        using (var res = await Client.GetAsync(url, HttpCompletionOption.ResponseHeadersRead))
        {
            res.EnsureSuccessStatusCode();
            long total = res.Content.Headers.ContentLength ?? -1;
            await using var input = await res.Content.ReadAsStreamAsync();
            await using var output = File.Create(tmp);
            var buffer = new byte[81920];
            long done = 0;
            int n;
            while ((n = await input.ReadAsync(buffer)) > 0)
            {
                await output.WriteAsync(buffer.AsMemory(0, n));
                done += n;
                if (total > 0) progress?.Invoke((double)done / total);
            }
        }
        if (File.Exists(target)) File.Delete(target);
        File.Move(tmp, target);
    }

    private static string Trim(string s) => s.Length > 300 ? s[..300] : s;
}
