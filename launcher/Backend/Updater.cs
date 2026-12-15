using System.Diagnostics;
using System.IO.Compression;
using System.Reflection;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace StarfallLauncher.Backend;

/// <summary>
/// Updates for everyone through GitHub Releases of one public repository. A release carries any of:
///   StarfallSetup-1.2.4.exe             — the installer: launcher + every Starfall jar (the normal form since 1.2.4)
///   StarfallLauncher-1.2.0.zip          — the launcher (contents of the publish folder; older releases)
///   starfall-client-1.0.8.jar           — Starfall for 1.21.11
///   starfall-client-1.0.8-mc1.16.5.jar  — Starfall for 1.16.5 (likewise -mc1.8.9)
/// The newest client jar per Minecraft version goes into the update folder (and into builds on launch);
/// a newer launcher zip is unpacked next to the running launcher by a small script after it exits.
/// </summary>
public sealed class Updater
{
    /// <summary>The repository every copy of the launcher checks unless the settings say otherwise.</summary>
    public const string DefaultRepo = "nikoloz1502/starfall-client";

    private readonly Settings settings;
    private readonly Action<string, double> progress;

    public Updater(Settings settings, Action<string, double> progress)
    {
        this.settings = settings;
        this.progress = progress;
    }

    static Version Full(Version v) => new(v.Major, v.Minor, Math.Max(0, v.Build), Math.Max(0, v.Revision));
    public static Version Current => Assembly.GetExecutingAssembly().GetName().Version ?? new Version(1, 0, 0);
    /// <summary>The version as people see it: 1.4.7 for a big update, 1.4.7.4 for a fix.</summary>
    public static string Shown => Current.Revision > 0 ? Current.ToString(4) : Current.ToString(3);

    private string Repo => string.IsNullOrWhiteSpace(settings.UpdateRepo) ? DefaultRepo : NormalizeRepo(settings.UpdateRepo);

    /// <summary>Accepts "owner/repo" as well as a pasted link like https://github.com/owner/repo(.git)(/releases).</summary>
    public static string NormalizeRepo(string value)
    {
        string v = value.Trim();
        var m = Regex.Match(v, @"github\.com[/:]([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?(?:[/?#].*)?$", RegexOptions.IgnoreCase);
        return m.Success ? m.Groups[1].Value + "/" + m.Groups[2].Value : v.Trim('/');
    }

    private sealed record Asset(string Name, string Url);

    private async Task<List<Asset>> Assets()
    {
        if (!Regex.IsMatch(Repo, @"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")) return new List<Asset>();
        var releases = await Http.GetJson($"https://api.github.com/repos/{Repo}/releases?per_page=20",
            new() { ["Accept"] = "application/vnd.github+json" });
        var list = new List<Asset>();
        foreach (var r in releases.AsArray())
        {
            if (r?["draft"]?.GetValue<bool>() == true || r?["prerelease"]?.GetValue<bool>() == true) continue;
            foreach (var a in r?["assets"]?.AsArray() ?? new JsonArray())
            {
                string? name = a?["name"]?.ToString(), url = a?["browser_download_url"]?.ToString();
                if (name != null && url != null && url.StartsWith("https://github.com/")) list.Add(new Asset(name, url));
            }
        }
        return list;
    }

    /// <summary>Downloads the newest Starfall jar for each Minecraft version that is missing locally. Returns how many.</summary>
    public async Task<(int clients, Version? launcher, string? launcherUrl)> Check()
    {
        var assets = await Assets();
        int added = 0;
        var newest = new Dictionary<string, (Version v, Asset a)>();
        Version? launcher = null;
        string? launcherUrl = null;
        foreach (var a in assets)
        {
            var m = Regex.Match(a.Name, @"^starfall-client-(\d+\.\d+\.\d+(?:\.\d+)?)(?:-mc([\d.]+))?\.jar$");
            if (m.Success)
            {
                var v = Version.Parse(m.Groups[1].Value);
                string mc = m.Groups[2].Success ? m.Groups[2].Value : "1.21.11";
                if (!newest.TryGetValue(mc, out var cur) || v > cur.v) newest[mc] = (v, a);
                continue;
            }
            // the installer (all mods inside) is the preferred update; a bare launcher zip is the older form
            var l = Regex.Match(a.Name, @"^(?:StarfallSetup-(\d+\.\d+\.\d+(?:\.\d+)?)\.exe|StarfallLauncher-(\d+\.\d+\.\d+(?:\.\d+)?)\.zip)$");
            if (l.Success)
            {
                bool setup = l.Groups[1].Success;
                var v = Version.Parse(setup ? l.Groups[1].Value : l.Groups[2].Value);
                // 1.4.5 < 1.4.5.1 (fourth number = small fix), so compare all four parts
                bool newer = Full(v) > Full(Current);
                bool better = launcher == null || v > launcher || (v == launcher && setup && launcherUrl?.EndsWith(".zip") == true);
                if (newer && better)
                {
                    launcher = v;
                    launcherUrl = a.Url;
                }
            }
        }
        Directory.CreateDirectory(settings.UpdateFolder);
        foreach (var (mc, (v, a)) in newest)
        {
            string target = Path.Combine(settings.UpdateFolder, a.Name);
            if (Builds.StarfallFolders(settings).Any(d => File.Exists(Path.Combine(d, a.Name)))) continue;
            progress("Starfall " + v + " (" + mc + ")…", 0.3);
            await Http.Download(a.Url, target);
            added++;
        }
        if (added > 0) progress("Starfall обновлён", 1);
        return (added, launcher, launcherUrl);
    }

    /// <summary>
    /// Downloads the new launcher. An installer is started with /update: it waits for this launcher to exit, installs
    /// itself (launcher + every Starfall jar) over this folder and starts the launcher again. A zip is unpacked by a small script.
    /// </summary>
    public async Task StageLauncher(string url, Version version)
    {
        string root = Path.Combine(Path.GetTempPath(), "StarfallLauncherUpdate");
        if (url.EndsWith(".exe", StringComparison.OrdinalIgnoreCase))
        {
            Directory.CreateDirectory(root);
            string setup = Path.Combine(root, $"StarfallSetup-{version}.exe");
            progress("Лаунчер " + version + "…", 0.2);
            await Http.Download(url, setup, p => progress("Лаунчер " + version + "…", 0.2 + p * 0.75));
            var psi = new ProcessStartInfo(setup) { UseShellExecute = false };
            psi.ArgumentList.Add("/update");
            psi.ArgumentList.Add(AppContext.BaseDirectory.TrimEnd('\\'));
            Process.Start(psi);
            progress("Перезапуск лаунчера…", 1);
            return;
        }
        string zip = Path.Combine(root, $"StarfallLauncher-{version}.zip");
        string staging = Path.Combine(root, version.ToString());
        if (Directory.Exists(staging)) Directory.Delete(staging, true);
        Directory.CreateDirectory(staging);
        progress("Лаунчер " + version + "…", 0.2);
        await Http.Download(url, zip, p => progress("Лаунчер " + version + "…", 0.2 + p * 0.7));
        using (var archive = ZipFile.OpenRead(zip))
        {
            string full = Path.GetFullPath(staging) + Path.DirectorySeparatorChar;
            foreach (var e in archive.Entries)
            {
                string target = Path.GetFullPath(Path.Combine(staging, e.FullName));
                if (!target.StartsWith(full)) continue; // no paths outside the staging folder
                if (e.FullName.EndsWith('/')) { Directory.CreateDirectory(target); continue; }
                Directory.CreateDirectory(Path.GetDirectoryName(target)!);
                e.ExtractToFile(target, true);
            }
        }
        if (!File.Exists(Path.Combine(staging, "StarfallLauncher.exe"))) throw new Exception("В архиве обновления нет StarfallLauncher.exe");

        string install = AppContext.BaseDirectory.TrimEnd('\\');
        int pid = Environment.ProcessId;
        string script = Path.Combine(root, "apply-update.cmd");
        File.WriteAllText(script, string.Join("\r\n",
            "@echo off",
            ":wait",
            $"tasklist /FI \"PID eq {pid}\" 2>nul | find \"{pid}\" >nul && (timeout /t 1 /nobreak >nul & goto wait)",
            $"robocopy \"{staging}\" \"{install}\" /E /NFL /NDL /NJH /NJS /NP >nul",
            $"start \"\" \"{Path.Combine(install, "StarfallLauncher.exe")}\"",
            "del \"%~f0\""));
        Process.Start(new ProcessStartInfo("cmd.exe", "/c \"" + script + "\"") { CreateNoWindow = true, UseShellExecute = false });
        progress("Перезапуск лаунчера…", 1);
    }
}
