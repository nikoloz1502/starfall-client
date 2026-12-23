using System.Diagnostics;
using System.IO.Compression;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using Microsoft.VisualBasic.FileIO;

namespace StarfallLauncher.Backend;

/// <summary>
/// A build is a folder with starfall-build.json (name, Minecraft version, mod loader) and a minecraft/ game folder.
/// The launcher creates them, fills their mods / resourcepacks / shaderpacks and starts them with its own GameEngine;
/// it does not need or use any other launcher.
/// </summary>
public sealed class Builds
{
    private readonly Settings settings;

    public Builds(Settings settings)
    {
        this.settings = settings;
    }

    public string InstancesDir => Paths.Instances(settings);

    public string GameDir(string id)
    {
        string root = Path.Combine(InstancesDir, id);
        string dotMc = Path.Combine(root, ".minecraft");
        return Directory.Exists(dotMc) ? dotMc : Path.Combine(root, "minecraft");
    }

    public const string MetaFile = "starfall-build.json";
    private static readonly System.Text.Json.JsonSerializerOptions Pretty = new() { WriteIndented = true };

    private static Dictionary<string, string> ReadCfg(string file)
    {
        var map = new Dictionary<string, string>();
        if (!File.Exists(file)) return map;
        foreach (string line in File.ReadAllLines(file))
        {
            int i = line.IndexOf('=');
            if (i > 0) map[line[..i]] = line[(i + 1)..];
        }
        return map;
    }

    private static JsonObject? ReadMeta(string dir)
    {
        string file = Path.Combine(dir, MetaFile);
        try
        {
            return File.Exists(file) ? JsonNode.Parse(File.ReadAllText(file)) as JsonObject : null;
        }
        catch
        {
            return null;
        }
    }

    private static void WriteMeta(string dir, JsonObject meta) =>
        File.WriteAllText(Path.Combine(dir, MetaFile), meta.ToJsonString(Pretty));

    /// <summary>Builds made by launcher 1.2.7 and older stored their info as instance.cfg + mmc-pack.json; read that once.</summary>
    private static JsonObject ConvertOldFormat(string dir)
    {
        var cfg = ReadCfg(Path.Combine(dir, "instance.cfg"));
        string mc = "?", loader = "vanilla", loaderVersion = "";
        string pack = Path.Combine(dir, "mmc-pack.json");
        if (File.Exists(pack))
        {
            var comps = JsonNode.Parse(File.ReadAllText(pack))?["components"]?.AsArray();
            if (comps != null)
            {
                foreach (var c in comps)
                {
                    string uid = c?["uid"]?.ToString() ?? "";
                    string ver = c?["version"]?.ToString() ?? "";
                    switch (uid)
                    {
                        case "net.minecraft": mc = ver; break;
                        case "net.fabricmc.fabric-loader": loader = loader == "legacyfabric" ? "legacyfabric" : "fabric"; loaderVersion = ver; break;
                        case "net.legacyfabric.intermediary": loader = "legacyfabric"; break;
                        case "org.quiltmc.quilt-loader": loader = "quilt"; loaderVersion = ver; break;
                        case "net.minecraftforge": loader = "forge"; loaderVersion = ver; break;
                        case "net.neoforged": loader = "neoforge"; loaderVersion = ver; break;
                    }
                }
            }
        }
        long lastLaunch = cfg.TryGetValue("lastLaunchTime", out var ll) && long.TryParse(ll, out var l) ? l : 0;
        var meta = new JsonObject
        {
            ["name"] = cfg.TryGetValue("name", out var n) && n.Length > 0 ? n : Path.GetFileName(dir),
            ["minecraft"] = mc,
            ["loader"] = loader,
            ["loaderVersion"] = loaderVersion,
            ["lastLaunch"] = lastLaunch,
        };
        WriteMeta(dir, meta);
        return meta;
    }

    private static JsonObject Meta(string dir) => ReadMeta(dir) ?? ConvertOldFormat(dir);

    private static bool IsBuild(string dir) =>
        File.Exists(Path.Combine(dir, MetaFile)) || File.Exists(Path.Combine(dir, "instance.cfg"));

    /// <summary>
    /// Older launcher versions kept builds in another launcher's folder when it was installed. Once, copy the builds this
    /// launcher created there (and the main build) into its own folder; the originals are left untouched.
    /// </summary>
    public void ImportOldBuilds()
    {
        if (settings.OldBuildsImported) return;
        bool allDone = true;
        string old = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "PrismLauncher", "instances");
        if (Directory.Exists(old) && string.IsNullOrWhiteSpace(settings.InstancesDir))
        {
            foreach (string dir in Directory.GetDirectories(old))
            {
                string id = Path.GetFileName(dir);
                var cfg = ReadCfg(Path.Combine(dir, "instance.cfg"));
                bool ours = cfg.TryGetValue("notes", out var notes) && notes.Contains("Starfall Launcher");
                bool main = string.Equals(id, settings.MainBuild, StringComparison.OrdinalIgnoreCase);
                string target = Path.Combine(InstancesDir, id);
                if (!(ours || main) || Directory.Exists(target)) continue;
                // copy next to the target first, so a failed copy (files in use) never leaves a half build behind
                string temp = target + ".importing";
                try
                {
                    Directory.CreateDirectory(InstancesDir);
                    if (Directory.Exists(temp)) Directory.Delete(temp, true);
                    FileSystem.CopyDirectory(dir, temp);
                    ConvertOldFormat(temp);
                    var meta = ReadMeta(temp)!;
                    if (meta["name"]?.ToString() == Path.GetFileName(temp)) meta["name"] = id;
                    WriteMeta(temp, meta);
                    foreach (string f in new[] { "instance.cfg", "mmc-pack.json" })
                    {
                        string p = Path.Combine(temp, f);
                        if (File.Exists(p)) File.Delete(p);
                    }
                    Directory.Move(temp, target);
                }
                catch
                {
                    allDone = false; // tried again on the next start; the original build is untouched
                    try { if (Directory.Exists(temp)) Directory.Delete(temp, true); } catch { }
                }
            }
        }
        if (!allDone) return;
        settings.OldBuildsImported = true;
        settings.Save();
    }

    public JsonArray List()
    {
        var arr = new JsonArray();
        if (!Directory.Exists(InstancesDir)) return arr;
        foreach (string dir in Directory.GetDirectories(InstancesDir))
        {
            if (!IsBuild(dir)) continue;
            try
            {
                arr.Add(Describe(Path.GetFileName(dir)));
            }
            catch { /* skip broken instance */ }
        }
        return arr;
    }

    public JsonObject Describe(string id)
    {
        string dir = Path.Combine(InstancesDir, id);
        var meta = Meta(dir);
        string mc = meta["minecraft"]?.ToString() ?? "?";
        string loader = meta["loader"]?.ToString() ?? "vanilla";
        string loaderVersion = meta["loaderVersion"]?.ToString() ?? "";
        string game = GameDir(id);
        string mods = Path.Combine(game, "mods");
        string? starfall = Directory.Exists(mods)
            ? Directory.GetFiles(mods, "starfall-client-*.jar").Select(Path.GetFileName)
                .OrderByDescending(n => Version.TryParse(Regex.Match(n ?? "", @"(\d+\.\d+\.\d+(?:\.\d+)?)").Value, out var v) ? v : new Version(0, 0)).FirstOrDefault()
            : null;
        long lastLaunch = meta["lastLaunch"]?.GetValue<long>() ?? 0;
        return new JsonObject
        {
            ["id"] = id,
            ["name"] = meta["name"]?.ToString() ?? id,
            ["minecraft"] = mc,
            ["loader"] = loader,
            ["loaderVersion"] = loaderVersion,
            ["mods"] = Count(mods, ".jar"),
            ["resourcepacks"] = Count(Path.Combine(game, "resourcepacks"), ".zip"),
            ["shaders"] = Count(Path.Combine(game, "shaderpacks"), ".zip"),
            ["hdr"] = Hdr.IsOn(game),
            ["starfall"] = starfall == null ? null : Regex.Match(starfall, @"(\d+\.\d+\.\d+(?:\.\d+)?)").Value,
            ["lastLaunch"] = lastLaunch,
            ["isMain"] = string.Equals(id, settings.MainBuild, StringComparison.OrdinalIgnoreCase),
        };
    }

    private static int Count(string dir, string ext) =>
        Directory.Exists(dir) ? Directory.GetFiles(dir).Count(f => f.EndsWith(ext, StringComparison.OrdinalIgnoreCase) || f.EndsWith(ext + ".disabled", StringComparison.OrdinalIgnoreCase)) : 0;

    // ---------------------------------------------------------------- create / delete

    public static async Task<JsonArray> MinecraftVersions()
    {
        var manifest = await Http.GetJson("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
        var arr = new JsonArray();
        foreach (var v in manifest["versions"]!.AsArray())
        {
            if (v?["type"]?.ToString() == "release") arr.Add(v["id"]!.ToString());
            if (arr.Count >= 60) break;
        }
        return arr;
    }

    private static async Task<string> LatestFabricLoader(string mc, bool legacy = false)
    {
        var list = await Http.GetJson(legacy ? $"https://meta.legacyfabric.net/v2/versions/loader/{mc}" : $"https://meta.fabricmc.net/v2/versions/loader/{mc}");
        foreach (var e in list.AsArray())
        {
            var l = e?["loader"];
            if (l?["stable"]?.GetValue<bool>() == true) return l["version"]!.ToString();
        }
        return list.AsArray()[0]!["loader"]!["version"]!.ToString();
    }

    /// <summary>Recommended Forge for this Minecraft (else the latest), from Forge's promotions list.</summary>
    private static async Task<string> LatestForge(string mc)
    {
        var promos = (await Http.GetJson("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json"))["promos"];
        string? v = promos?[mc + "-recommended"]?.ToString() ?? promos?[mc + "-latest"]?.ToString();
        return v ?? throw new Exception("Forge для Minecraft " + mc + " нет");
    }

    /// <summary>Latest NeoForge for this Minecraft: 1.21.1 → 21.1.x, 1.20.4 → 20.4.x; 1.20.1 → the old 47.1.x line.</summary>
    private static async Task<string> LatestNeoForge(string mc)
    {
        bool old = mc == "1.20.1";
        var list = (await Http.GetJson(old
            ? "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/forge"
            : "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge"))["versions"]!.AsArray()
            .Select(x => x!.ToString()).ToList();
        var parts = mc.Split('.');
        // 1.x versions drop the "1.", the new yearly versions (26.1, 26.2…) keep the number as is: 26.1 → 26.1.x.y
        string prefix = old ? "1.20.1-" : parts[0] != "1" ? mc + "." : parts.Length >= 2 ? parts[1] + "." + (parts.Length > 2 ? parts[2] : "0") + "." : "";
        static Version Num(string v) => Version.TryParse(v.Split('-')[0], out var n) ? n : new Version(0, 0);
        var match = list.Where(v => v.StartsWith(prefix)).OrderBy(v => Num(old ? v[prefix.Length..] : v)).ToList();
        if (match.Count == 0) throw new Exception("NeoForge для Minecraft " + mc + " нет");
        string pick = match.LastOrDefault(v => !v.Contains("beta") && !v.Contains("alpha")) ?? match[^1];
        return old ? pick[prefix.Length..] : pick;
    }

    private static string SafeId(string name)
    {
        string s = Regex.Replace(name.Trim(), @"[<>:""/\\|?*]", "_");
        return s.Length == 0 ? "build" : s;
    }

    /// <summary>Creates a build; Minecraft, the loader and libraries are downloaded on first launch.</summary>
    public async Task<string> Create(string name, string mc, string loader, string? loaderVersion = null)
    {
        string id = SafeId(name);
        string dir = Path.Combine(InstancesDir, id);
        for (int i = 2; Directory.Exists(dir); i++)
        {
            id = SafeId(name) + " " + i;
            dir = Path.Combine(InstancesDir, id);
        }
        Directory.CreateDirectory(Path.Combine(dir, "minecraft", "mods"));
        string version = loaderVersion ?? "";
        switch (loader)
        {
            case "fabric": if (version.Length == 0) version = await LatestFabricLoader(mc); break;
            case "legacyfabric": if (version.Length == 0) version = await LatestFabricLoader(mc, true); break;
            case "quilt": if (version.Length == 0) version = "0.29.0"; break;
            case "forge": if (version.Length == 0) version = await LatestForge(mc); break;
            case "neoforge": if (version.Length == 0) version = await LatestNeoForge(mc); break;
        }
        WriteMeta(dir, new JsonObject
        {
            ["name"] = name.Trim(),
            ["minecraft"] = mc,
            ["loader"] = loader,
            ["loaderVersion"] = version,
            ["lastLaunch"] = 0L,
            ["created"] = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(),
        });
        return id;
    }

    /// <summary>Moves a build to the Recycle Bin (it can be restored from there).</summary>
    public void Delete(string id)
    {
        string dir = Path.Combine(InstancesDir, id);
        if (Directory.Exists(dir)) FileSystem.DeleteDirectory(dir, UIOption.OnlyErrorDialogs, RecycleOption.SendToRecycleBin);
    }

    /// <summary>Builds whose Starfall has cosmetics (the full 1.21.11 client).</summary>
    private IEnumerable<string> CosmeticBuilds()
    {
        foreach (var b in List())
        {
            if (b?["starfall"] != null && b["minecraft"]?.ToString() == "1.21.11") yield return b["id"]!.ToString();
        }
    }

    /// <summary>Hat, wings and aura as set in the main Starfall build (or the first one), from its config/starfall.json.</summary>
    public JsonObject GetCosmetics()
    {
        var ids = CosmeticBuilds().ToList();
        string? id = ids.FirstOrDefault(i => string.Equals(i, settings.MainBuild, StringComparison.OrdinalIgnoreCase)) ?? ids.FirstOrDefault();
        var result = new JsonObject { ["builds"] = ids.Count, ["hat"] = 0, ["wings"] = 0, ["aura"] = 0 };
        if (id == null) return result;
        try
        {
            string file = Path.Combine(GameDir(id), "config", "starfall.json");
            var s = File.Exists(file) ? JsonNode.Parse(File.ReadAllText(file))?["modules"]?["cosmetics"]?["settings"] : null;
            foreach (string k in new[] { "hat", "wings", "aura" }) result[k] = s?[k]?.GetValue<int>() ?? 0;
        }
        catch { /* unreadable config: show "none" */ }
        return result;
    }

    /// <summary>Writes hat / wings / aura into every Starfall 1.21.11 build; the game picks them up on its next start.</summary>
    public int SetCosmetics(int hat, int wings, int aura)
    {
        int n = 0;
        foreach (string id in CosmeticBuilds())
        {
            string dir = Path.Combine(GameDir(id), "config");
            string file = Path.Combine(dir, "starfall.json");
            JsonObject root;
            try
            {
                root = File.Exists(file) ? JsonNode.Parse(File.ReadAllText(file)) as JsonObject ?? new JsonObject() : new JsonObject();
            }
            catch
            {
                continue; // never overwrite a config we cannot read
            }
            var modules = root["modules"] as JsonObject ?? new JsonObject();
            root["modules"] = modules;
            var cos = modules["cosmetics"] as JsonObject ?? new JsonObject();
            modules["cosmetics"] = cos;
            cos["enabled"] = true;
            var st = cos["settings"] as JsonObject ?? new JsonObject();
            cos["settings"] = st;
            st["hat"] = hat;
            st["wings"] = wings;
            st["aura"] = aura;
            Directory.CreateDirectory(dir);
            File.WriteAllText(file, root.ToJsonString(Pretty));
            n++;
        }
        return n;
    }

    /// <summary>Small per-build flags kept in starfall-build.json (e.g. that Replay Mod was already added once).</summary>
    public bool GetFlag(string id, string key) => Meta(Path.Combine(InstancesDir, id))[key]?.GetValue<bool>() == true;

    public void SetFlag(string id, string key, bool value)
    {
        string dir = Path.Combine(InstancesDir, id);
        var meta = Meta(dir);
        meta[key] = value;
        WriteMeta(dir, meta);
    }

    public void OpenFolder(string id) => Process.Start(new ProcessStartInfo("explorer.exe", "\"" + GameDir(id) + "\"") { UseShellExecute = true });

    // ---------------------------------------------------------------- content (mods, packs, shaders)

    private static string FolderFor(string kind) => kind switch
    {
        "resourcepack" => "resourcepacks",
        "shader" => "shaderpacks",
        _ => "mods",
    };

    public JsonArray Content(string id, string kind)
    {
        var arr = new JsonArray();
        string dir = Path.Combine(GameDir(id), FolderFor(kind));
        if (!Directory.Exists(dir)) return arr;
        foreach (string f in Directory.GetFiles(dir).OrderBy(Path.GetFileName))
        {
            string name = Path.GetFileName(f);
            if (name.EndsWith(".part")) continue;
            bool disabled = name.EndsWith(".disabled");
            arr.Add(new JsonObject
            {
                ["file"] = name,
                ["name"] = disabled ? name[..^".disabled".Length] : name,
                ["enabled"] = !disabled,
                ["size"] = new FileInfo(f).Length,
            });
        }
        if (kind is "resourcepack" or "shader")
        {
            foreach (string sub in Directory.GetDirectories(dir).OrderBy(Path.GetFileName))
            {
                string name = Path.GetFileName(sub);
                bool disabled = name.EndsWith(".disabled");
                arr.Add(new JsonObject
                {
                    ["file"] = name,
                    ["name"] = (disabled ? name[..^".disabled".Length] : name) + " /",
                    ["enabled"] = !disabled,
                    ["size"] = 0L,
                });
            }
        }
        return arr;
    }

    public JsonObject AddFiles(string id, string kind, IEnumerable<string> paths)
    {
        string dir = Path.Combine(GameDir(id), FolderFor(kind));
        Directory.CreateDirectory(dir);
        var added = new JsonArray();
        var skipped = new JsonArray();
        foreach (string raw in paths)
        {
            if (string.IsNullOrWhiteSpace(raw)) continue;
            string src = raw.Trim();
            string name = Path.GetFileName(src.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar));
            if (string.IsNullOrWhiteSpace(name)) continue;

            if (File.Exists(src))
            {
                string low = name.ToLowerInvariant();
                bool ok = kind == "mod"
                    ? (low.EndsWith(".jar") || low.EndsWith(".jar.disabled"))
                    : (low.EndsWith(".zip") || low.EndsWith(".zip.disabled"));
                if (!ok) { skipped.Add(name); continue; }
                string dest = Path.Combine(dir, name);
                if (!string.Equals(Path.GetFullPath(src), Path.GetFullPath(dest), StringComparison.OrdinalIgnoreCase))
                    File.Copy(src, dest, true);
                added.Add(name);
            }
            else if (Directory.Exists(src) && kind is "resourcepack" or "shader")
            {
                string dest = Path.Combine(dir, name);
                if (!string.Equals(Path.GetFullPath(src), Path.GetFullPath(dest), StringComparison.OrdinalIgnoreCase))
                    CopyDirectory(src, dest);
                added.Add(name);
            }
            else
            {
                skipped.Add(name);
            }
        }
        return new JsonObject { ["added"] = added, ["skipped"] = skipped };
    }

    private static void CopyDirectory(string src, string dst)
    {
        Directory.CreateDirectory(dst);
        foreach (string f in Directory.GetFiles(src))
            File.Copy(f, Path.Combine(dst, Path.GetFileName(f)), true);
        foreach (string d in Directory.GetDirectories(src))
            CopyDirectory(d, Path.Combine(dst, Path.GetFileName(d)));
    }

    public void Toggle(string id, string kind, string file)
    {
        string dir = Path.Combine(GameDir(id), FolderFor(kind));
        string path = Path.Combine(dir, Path.GetFileName(file));
        if (File.Exists(path))
        {
            string target = file.EndsWith(".disabled") ? path[..^".disabled".Length] : path + ".disabled";
            File.Move(path, target);
        }
        else if (Directory.Exists(path))
        {
            string target = file.EndsWith(".disabled") ? path[..^".disabled".Length] : path + ".disabled";
            Directory.Move(path, target);
        }
    }

    public void Remove(string id, string kind, string file)
    {
        string path = Path.Combine(GameDir(id), FolderFor(kind), Path.GetFileName(file));
        if (File.Exists(path)) FileSystem.DeleteFile(path, UIOption.OnlyErrorDialogs, RecycleOption.SendToRecycleBin);
        else if (Directory.Exists(path)) FileSystem.DeleteDirectory(path, UIOption.OnlyErrorDialogs, RecycleOption.SendToRecycleBin);
    }

    // ---------------------------------------------------------------- Starfall updates + launch

    /// <summary>
    /// Where Starfall jars are looked for: the "starfall" folder shipped next to the launcher (filled by the installer),
    /// the launcher's data folder (auto-updates), and the update folder from settings (older installs used the desktop).
    /// </summary>
    public static IEnumerable<string> StarfallFolders(Settings s)
    {
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (string dir in new[] { Path.Combine(AppContext.BaseDirectory, "starfall"), Path.Combine(Settings.Dir, "starfall"), s.UpdateFolder })
        {
            if (string.IsNullOrWhiteSpace(dir)) continue;
            string full = Path.GetFullPath(dir);
            if (seen.Add(full) && Directory.Exists(full)) yield return full;
        }
    }

    /// <summary>Starfall jars from all Starfall folders: version → path, newest first (one entry per file name).</summary>
    public List<(Version version, string path, string mc)> StarfallReleases()
    {
        var list = new List<(Version, string, string)>();
        var names = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (string dir in StarfallFolders(settings))
        {
            foreach (string f in Directory.GetFiles(dir, "starfall-client-*.jar"))
            {
                var m = Regex.Match(Path.GetFileName(f), @"^starfall-client-(\d+\.\d+\.\d+(?:\.\d+)?)(-mc[\d.]+)?\.jar$");
                if (!m.Success || !names.Add(Path.GetFileName(f))) continue;
                list.Add((Version.Parse(m.Groups[1].Value), f, MinecraftOf(f)));
            }
        }
        return list.OrderByDescending(t => t.Item1).ToList();
    }

    public static string MinecraftOf(string jar)
    {
        try
        {
            using var zip = ZipFile.OpenRead(jar);
            var entry = zip.GetEntry("fabric.mod.json");
            if (entry == null) return "?";
            using var r = new StreamReader(entry.Open());
            string dep = JsonNode.Parse(r.ReadToEnd())?["depends"]?["minecraft"]?.ToString() ?? "?";
            dep = dep.TrimStart('~', '>', '=', '^');
            return dep.EndsWith(".x") ? dep[..^2] + ".5" : dep; // "1.16.x" style ranges: the build we target
        }
        catch
        {
            return "?";
        }
    }

    /// <summary>Starfall exists for these Minecraft versions (1.21.11 is the full client, older ones the core port).</summary>
    public static readonly string[] StarfallVersions = { "1.21.11", "1.16.5", "1.8.9" };

    /// <summary>Puts the chosen (or newest) Starfall jar for the build's Minecraft version into its mods folder, replacing other Starfall versions.</summary>
    public string? InstallStarfall(string id, string wanted)
    {
        string mc = Describe(id)["minecraft"]?.ToString() ?? "?";
        var releases = StarfallReleases().Where(r => r.mc == mc).ToList();
        if (releases.Count == 0) return null;
        var pick = wanted == "latest" ? releases[0] : releases.FirstOrDefault(r => r.version.ToString() == wanted);
        if (pick.path == null) pick = releases[0];
        string mods = Path.Combine(GameDir(id), "mods");
        Directory.CreateDirectory(mods);
        string targetName = Path.GetFileName(pick.path);
        foreach (string f in Directory.GetFiles(mods, "starfall-client-*.jar*"))
        {
            if (!Path.GetFileName(f).Equals(targetName, StringComparison.OrdinalIgnoreCase)) File.Delete(f);
        }
        string target = Path.Combine(mods, targetName);
        // a jar can be rebuilt under the same version name: compare the content, not just the file name
        if (!File.Exists(target) || !SameFile(target, pick.path)) File.Copy(pick.path, target, true);
        return pick.version.ToString();
    }

    private static bool SameFile(string a, string b)
    {
        var fa = new FileInfo(a);
        var fb = new FileInfo(b);
        if (fa.Length != fb.Length) return false;
        using var sha = System.Security.Cryptography.SHA256.Create();
        using var sa = File.OpenRead(a);
        using var sb = File.OpenRead(b);
        return sha.ComputeHash(sa).AsSpan().SequenceEqual(sha.ComputeHash(sb));
    }

    /// <summary>
    /// Brings Starfall up to date in every build that has it (on launcher start, e.g. right after a launcher update), so
    /// a new launcher always comes with the new mod. Builds whose game is running are skipped (their files are in use).
    /// </summary>
    public int SyncStarfall()
    {
        if (!settings.AutoUpdate) return 0;
        int n = 0;
        foreach (var b in List())
        {
            string id = b?["id"]?.ToString() ?? "";
            if (b?["starfall"] == null || id.Length == 0) continue;
            try
            {
                string? now = InstallStarfall(id, settings.StarfallVersion);
                if (now != null) n++;
            }
            catch { /* the game of this build is open: it is updated on its next launch */ }
        }
        return n;
    }

    /// <summary>Before launch: updates Starfall in the build if needed and records the launch time.</summary>
    public string PrepareLaunch(string id)
    {
        string? installed = null;
        string mods = Path.Combine(GameDir(id), "mods");
        bool hasStarfall = Directory.Exists(mods) && Directory.GetFiles(mods, "starfall-client-*.jar").Length > 0;
        if (hasStarfall && settings.AutoUpdate) installed = InstallStarfall(id, settings.StarfallVersion);

        string dir = Path.Combine(InstancesDir, id);
        var meta = Meta(dir);
        meta["lastLaunch"] = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        WriteMeta(dir, meta);
        return installed ?? "";
    }

    public void OpenLogs(string id)
    {
        string dir = Path.Combine(GameDir(id), "logs");
        Directory.CreateDirectory(dir);
        Process.Start(new ProcessStartInfo("explorer.exe", "\"" + dir + "\"") { UseShellExecute = true });
    }

    /// <summary>First start of a new Starfall build: GUI scale 2 and normal FOV instead of the game defaults.</summary>
    internal static void SetInitialGameOptions(string gameDirectory)
    {
        string path = Path.Combine(gameDirectory, "options.txt");
        if (!File.Exists(path)) File.WriteAllText(path, "guiScale:2\nfov:0.5\n");
    }

    /// <summary>
    /// Imports a modpack folder from another launcher (Prism, MultiMC, CurseForge, Modrinth App, TLauncher, etc.)
    /// OR a plain .zip archive containing mods/config/resourcepacks/shaderpacks directly into Starfall Builds!
    /// </summary>
    public async Task<string> ImportFolderOrZip(string sourcePath)
    {
        string? tempExtract = null;
        try
        {
            string rootDir = sourcePath;
            string name = Path.GetFileNameWithoutExtension(sourcePath.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar));
            if (File.Exists(sourcePath) && sourcePath.EndsWith(".zip", StringComparison.OrdinalIgnoreCase))
            {
                tempExtract = Path.Combine(Path.GetTempPath(), "starfall-import-" + Guid.NewGuid().ToString("N")[..8]);
                Directory.CreateDirectory(tempExtract);
                System.IO.Compression.ZipFile.ExtractToDirectory(sourcePath, tempExtract);
                var subDirs = Directory.GetDirectories(tempExtract);
                var subFiles = Directory.GetFiles(tempExtract);
                rootDir = (subDirs.Length == 1 && subFiles.Length == 0) ? subDirs[0] : tempExtract;
            }
            else if (Directory.Exists(sourcePath))
            {
                name = new DirectoryInfo(sourcePath).Name;
            }
            else
            {
                throw new Exception("Папка или архив модпака не найдены");
            }

            // Detect actual Minecraft content folder inside instance (Prism/MultiMC uses .minecraft or minecraft, CurseForge uses root)
            string gameSrc = rootDir;
            foreach (string sub in new[] { ".minecraft", "minecraft", "overrides" })
            {
                string cand = Path.Combine(rootDir, sub);
                if (Directory.Exists(cand)) { gameSrc = cand; break; }
            }

            // Auto-detect Minecraft version & modloader from popular launcher metadata files!
            string mc = "1.21.11";
            string loader = "fabric";
            string? loaderVer = null;

            // 1. Prism / MultiMC: mmc-pack.json
            string mmcPack = Path.Combine(rootDir, "mmc-pack.json");
            if (File.Exists(mmcPack))
            {
                try
                {
                    var doc = JsonNode.Parse(File.ReadAllText(mmcPack));
                    if (doc?["components"] is JsonArray comps)
                    {
                        foreach (var c in comps)
                        {
                            string uid = c?["uid"]?.ToString() ?? "";
                            string ver = c?["version"]?.ToString() ?? "";
                            if (uid == "net.minecraft" && ver.Length > 0) mc = ver;
                            else if (uid == "net.fabricmc.fabric-loader") { loader = "fabric"; if (ver.Length > 0) loaderVer = ver; }
                            else if (uid == "net.minecraftforge") { loader = "forge"; if (ver.Length > 0) loaderVer = ver; }
                            else if (uid == "net.neoforged") { loader = "neoforge"; if (ver.Length > 0) loaderVer = ver; }
                            else if (uid == "org.quiltmc.quilt-loader") { loader = "quilt"; if (ver.Length > 0) loaderVer = ver; }
                        }
                    }
                }
                catch { }
            }

            // 2. CurseForge App: minecraftinstance.json or manifest.json
            foreach (string cfFile in new[] { Path.Combine(rootDir, "minecraftinstance.json"), Path.Combine(rootDir, "manifest.json") })
            {
                if (!File.Exists(cfFile)) continue;
                try
                {
                    var doc = JsonNode.Parse(File.ReadAllText(cfFile));
                    string? cname = doc?["name"]?.ToString();
                    if (!string.IsNullOrWhiteSpace(cname)) name = cname;
                    string? gver = doc?["gameVersion"]?.ToString() ?? doc?["minecraft"]?["version"]?.ToString();
                    if (!string.IsNullOrWhiteSpace(gver)) mc = gver;
                    string ml = (doc?["baseModLoader"]?["name"]?.ToString() ?? doc?["minecraft"]?["modLoaders"]?[0]?["id"]?.ToString() ?? "").ToLowerInvariant();
                    if (ml.Contains("neoforge")) loader = "neoforge";
                    else if (ml.Contains("forge")) loader = "forge";
                    else if (ml.Contains("quilt")) loader = "quilt";
                    else if (ml.Contains("fabric")) loader = "fabric";
                }
                catch { }
            }

            // 3. Modrinth App: profile.json
            string mrProf = Path.Combine(rootDir, "profile.json");
            if (File.Exists(mrProf))
            {
                try
                {
                    var doc = JsonNode.Parse(File.ReadAllText(mrProf));
                    if (doc?["name"]?.ToString() is { Length: > 0 } pn) name = pn;
                    if (doc?["game_version"]?.ToString() is { Length: > 0 } gv) mc = gv;
                    if (doc?["loader"]?.ToString() is { Length: > 0 } ld) loader = ld.ToLowerInvariant();
                }
                catch { }
            }

            string id = await Create(name, mc, loader, loaderVer);
            string dstGame = GameDir(id);
            foreach (string folder in new[] { "mods", "config", "resourcepacks", "shaderpacks", "saves", "defaultconfigs" })
            {
                string sDir = Path.Combine(gameSrc, folder);
                if (Directory.Exists(sDir)) CopyDirectoryRecursive(sDir, Path.Combine(dstGame, folder));
            }
            // If user dropped a folder full of .jar files directly (e.g. a "mods" folder itself!)
            var rootJars = Directory.GetFiles(gameSrc, "*.jar");
            if (rootJars.Length > 0 && !Directory.Exists(Path.Combine(gameSrc, "mods")))
            {
                string dstMods = Path.Combine(dstGame, "mods");
                Directory.CreateDirectory(dstMods);
                foreach (var jar in rootJars) File.Copy(jar, Path.Combine(dstMods, Path.GetFileName(jar)), true);
            }
            foreach (string f in new[] { "options.txt", "servers.dat" })
            {
                string sf = Path.Combine(gameSrc, f);
                if (File.Exists(sf)) File.Copy(sf, Path.Combine(dstGame, f), true);
            }
            return id;
        }
        finally
        {
            if (tempExtract != null && Directory.Exists(tempExtract))
                try { Directory.Delete(tempExtract, true); } catch { }
        }
    }

    private static void CopyDirectoryRecursive(string src, string dst)
    {
        Directory.CreateDirectory(dst);
        foreach (var file in Directory.GetFiles(src))
            File.Copy(file, Path.Combine(dst, Path.GetFileName(file)), true);
        foreach (var dir in Directory.GetDirectories(src))
            CopyDirectoryRecursive(dir, Path.Combine(dst, Path.GetFileName(dir)));
    }
}
