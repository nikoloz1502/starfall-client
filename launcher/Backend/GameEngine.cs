using System.Diagnostics;
using System.IO.Compression;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>
/// Starts Minecraft by itself, without Prism: downloads the version, the mod loader profile, libraries, assets and the
/// Java runtime Mojang ships for that version into %APPDATA%\StarfallLauncher\game, then runs java with the right
/// classpath and arguments in the build's game folder.
/// </summary>
public sealed class GameEngine
{
    private const string ManifestUrl = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private const string JavaRuntimesUrl = "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";
    private const string AssetsUrl = "https://resources.download.minecraft.net/";
    private const string LibrariesUrl = "https://libraries.minecraft.net/";

    public static string Root => Path.Combine(Settings.Dir, "game");
    private static string Libs => Path.Combine(Root, "libraries");
    private static string Assets => Path.Combine(Root, "assets");
    private static string Versions => Path.Combine(Root, "versions");
    private static string Runtimes => Path.Combine(Root, "runtime");

    private static readonly Dictionary<string, Process> Running = new(StringComparer.OrdinalIgnoreCase);

    private readonly Settings settings;
    private readonly Action<string, double> progress;
    private readonly Action<string, JsonObject> emit;

    public GameEngine(Settings settings, Action<string, double> progress, Action<string, JsonObject> emit)
    {
        this.settings = settings;
        this.progress = progress;
        this.emit = emit;
    }

    public static bool IsRunning(string id)
    {
        lock (Running) return Running.TryGetValue(id, out var p) && !p.HasExited;
    }

    public static bool AnyRunning()
    {
        lock (Running) return Running.Values.Any(p => !p.HasExited);
    }

    // ================================================================ version metadata

    private async Task<JsonObject> VanillaJson(string mc)
    {
        string file = Path.Combine(Versions, mc, mc + ".json");
        if (!File.Exists(file))
        {
            progress("Minecraft " + mc + "…", 0.02);
            var manifest = await Http.GetJson(ManifestUrl);
            var entry = manifest["versions"]!.AsArray().FirstOrDefault(v => v?["id"]?.ToString() == mc)
                        ?? throw new Exception("Версия Minecraft " + mc + " не найдена у Mojang");
            await Http.Download(entry["url"]!.ToString(), file);
        }
        return JsonNode.Parse(File.ReadAllText(file))!.AsObject();
    }

    private async Task<JsonObject?> LoaderJson(string mc, string loader, string loaderVersion, JsonObject vanilla, bool download)
    {
        if (loader == "vanilla") return null;
        if (string.IsNullOrEmpty(loaderVersion)) throw new Exception("У сборки не указана версия загрузчика " + loader);
        if (loader is "forge" or "neoforge") return await ForgeProfile(mc, loader, loaderVersion, vanilla, download);
        string url = loader switch
        {
            "fabric" => $"https://meta.fabricmc.net/v2/versions/loader/{Uri.EscapeDataString(mc)}/{Uri.EscapeDataString(loaderVersion)}/profile/json",
            "quilt" => $"https://meta.quiltmc.org/v3/versions/loader/{Uri.EscapeDataString(mc)}/{Uri.EscapeDataString(loaderVersion)}/profile/json",
            "legacyfabric" => $"https://meta.legacyfabric.net/v2/versions/loader/{Uri.EscapeDataString(mc)}/{Uri.EscapeDataString(loaderVersion)}/profile/json",
            _ => throw new Exception(loader + " не поддерживается встроенным запуском — используйте Fabric, Quilt, Forge, NeoForge или Vanilla"),
        };
        string id = $"{loader}-loader-{loaderVersion}-{mc}";
        string file = Path.Combine(Versions, id, id + ".json");
        if (!File.Exists(file))
        {
            progress(loader + " " + loaderVersion + "…", 0.04);
            await Http.Download(url, file);
        }
        return JsonNode.Parse(File.ReadAllText(file))!.AsObject();
    }

    // ================================================================ Forge / NeoForge

    /// <summary>Maven folders that may hold the installer: Forge uses "mc-version", very old builds "mc-version-mc".</summary>
    private static IEnumerable<string> ForgeInstallerUrls(string mc, string loader, string ver)
    {
        if (loader == "neoforge")
        {
            // NeoForge for 1.20.1 still used the old "forge" artifact (47.1.x); from 1.20.2 on it is "neoforge" 20.2.x, 21.1.x…
            if (mc == "1.20.1")
            {
                string v = ver.StartsWith(mc + "-") ? ver : mc + "-" + ver;
                yield return $"https://maven.neoforged.net/releases/net/neoforged/forge/{v}/forge-{v}-installer.jar";
            }
            yield return $"https://maven.neoforged.net/releases/net/neoforged/neoforge/{ver}/neoforge-{ver}-installer.jar";
            yield break;
        }
        var candidates = ver.StartsWith(mc + "-") ? new[] { ver } : new[] { mc + "-" + ver, mc + "-" + ver + "-" + mc };
        foreach (string v in candidates)
            yield return $"https://maven.minecraftforge.net/net/minecraftforge/forge/{v}/forge-{v}-installer.jar";
    }

    private static JsonObject? ZipJson(ZipArchive zip, string name)
    {
        var e = zip.GetEntry(name);
        if (e == null) return null;
        using var r = new StreamReader(e.Open());
        return JsonNode.Parse(r.ReadToEnd()) as JsonObject;
    }

    /// <summary>
    /// Installs Forge / NeoForge once into the shared game folder and returns its version profile.
    /// 1.13+: the official installer runs headless (--installClient) — it patches the client exactly like the vanilla launcher does.
    /// 1.12.2 and older: the profile and the universal jar are taken straight from the installer.
    /// </summary>
    private async Task<JsonObject> ForgeProfile(string mc, string loader, string ver, JsonObject vanilla, bool download)
    {
        string marker = Path.Combine(Versions, $".{loader}-{mc}-{ver}.id");
        if (File.Exists(marker))
        {
            string known = File.ReadAllText(marker).Trim();
            string f = Path.Combine(Versions, known, known + ".json");
            if (File.Exists(f)) return JsonNode.Parse(File.ReadAllText(f))!.AsObject();
        }
        if (!download) throw new Exception((loader == "forge" ? "Forge " : "NeoForge ") + ver + " ещё не установлен");

        string name = loader == "forge" ? "Forge " + ver : "NeoForge " + ver;
        progress(name + "…", 0.03);
        string installer = Path.Combine(Root, "installers", $"{loader}-{mc}-{ver}-installer.jar");
        if (!File.Exists(installer))
        {
            Exception? last = null;
            foreach (string url in ForgeInstallerUrls(mc, loader, ver))
            {
                try { await Http.Download(url, installer, p => progress("Скачивание " + name, 0.03 + p * 0.02)); last = null; break; }
                catch (Exception e) { last = e; try { File.Delete(installer); } catch { } }
            }
            if (last != null || !File.Exists(installer)) throw new Exception($"Не удалось скачать установщик {name} для Minecraft {mc}");
        }

        string id;
        using (var zip = ZipFile.OpenRead(installer))
        {
            var install = ZipJson(zip, "install_profile.json") ?? throw new Exception("Установщик " + name + " повреждён");
            if (install["versionInfo"] is JsonObject legacy)
            {
                // old format (≤ 1.12.2): the launcher profile is inside, the universal jar is shipped in the installer
                id = legacy["id"]!.ToString();
                string json = Path.Combine(Versions, id, id + ".json");
                Directory.CreateDirectory(Path.GetDirectoryName(json)!);
                File.WriteAllText(json, legacy.ToJsonString());
                string? path = install["install"]?["path"]?.ToString(), file = install["install"]?["filePath"]?.ToString();
                if (path != null && file != null && zip.GetEntry(file) is { } universal)
                {
                    string target = Path.Combine(Libs, MavenPath(path).Replace('/', Path.DirectorySeparatorChar));
                    Directory.CreateDirectory(Path.GetDirectoryName(target)!);
                    universal.ExtractToFile(target, true);
                }
                File.WriteAllText(marker, id);
                return legacy;
            }
            id = ZipJson(zip, "version.json")?["id"]?.ToString() ?? throw new Exception("Установщик " + name + " без version.json");
        }

        // new format: run the installer headless into our game folder (it needs a launcher_profiles.json there)
        Directory.CreateDirectory(Root);
        string profiles = Path.Combine(Root, "launcher_profiles.json");
        if (!File.Exists(profiles)) File.WriteAllText(profiles, "{\"profiles\":{},\"selectedProfile\":\"\",\"clientToken\":\"\"}");
        string javaw = await Java(vanilla, true);
        string java = Path.Combine(Path.GetDirectoryName(javaw)!, "java.exe");
        if (!File.Exists(java)) java = javaw;

        string log = Path.Combine(Root, "installers", $"{loader}-{mc}-{ver}-install.log");
        foreach (string flag in new[] { "--installClient", "--install-client" })
        {
            progress("Установка " + name + " (один раз, около минуты)…", 0.05);
            var psi = new ProcessStartInfo(java) { UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true, RedirectStandardError = true, WorkingDirectory = Root };
            psi.ArgumentList.Add("-Djava.awt.headless=true");
            psi.ArgumentList.Add("-jar");
            psi.ArgumentList.Add(installer);
            psi.ArgumentList.Add(flag);
            psi.ArgumentList.Add(Root);
            using var p = Process.Start(psi)!;
            var output = new System.Text.StringBuilder();
            p.OutputDataReceived += (_, e) => { if (e.Data != null) lock (output) output.AppendLine(e.Data); };
            p.ErrorDataReceived += (_, e) => { if (e.Data != null) lock (output) output.AppendLine(e.Data); };
            p.BeginOutputReadLine();
            p.BeginErrorReadLine();
            await p.WaitForExitAsync();
            lock (output) File.WriteAllText(log, output.ToString());
            string json = Path.Combine(Versions, id, id + ".json");
            if (p.ExitCode == 0 && File.Exists(json))
            {
                File.WriteAllText(marker, id);
                return JsonNode.Parse(File.ReadAllText(json))!.AsObject();
            }
            string text;
            lock (output) text = output.ToString();
            if (!text.Contains("not a recognized option") && !text.Contains("UnrecognizedOption")) break;
        }
        throw new Exception($"{name} не установился. Подробности: {log}");
    }

    // ================================================================ rules

    private static readonly string Arch = RuntimeInformation.OSArchitecture switch
    {
        Architecture.Arm64 => "arm64",
        Architecture.X86 => "x86",
        _ => "x64",
    };

    /// <summary>Mojang's library/argument rules: the last matching rule decides; no rules means allowed.</summary>
    private static bool Allowed(JsonNode? rules)
    {
        if (rules is not JsonArray arr || arr.Count == 0) return true;
        bool allowed = false;
        foreach (var r in arr)
        {
            if (r == null) continue;
            bool matches = true;
            if (r["os"] is JsonObject os)
            {
                string? name = os["name"]?.ToString();
                string? arch = os["arch"]?.ToString();
                if (name != null && name != "windows") matches = false;
                if (arch != null && !(arch == "x86" ? Arch == "x86" : arch == Arch)) matches = false;
            }
            if (r["features"] is JsonObject) matches = false; // demo mode, custom resolution, quick play: all off
            if (matches) allowed = r["action"]?.ToString() == "allow";
        }
        return allowed;
    }

    // ================================================================ libraries

    public sealed record Lib(string Key, string Path, string Url, string? Sha1, long Size, bool ExtractNatives);

    private static string MavenPath(string name)
    {
        // group:artifact:version[:classifier][@ext]
        string ext = "jar";
        int at = name.IndexOf('@');
        if (at >= 0)
        {
            ext = name[(at + 1)..];
            name = name[..at];
        }
        var p = name.Split(':');
        string file = p[1] + "-" + p[2] + (p.Length > 3 ? "-" + p[3] : "") + "." + ext;
        return string.Join('/', p[0].Replace('.', '/'), p[1], p[2], file);
    }

    private static string LibKey(string name)
    {
        var p = name.Split('@')[0].Split(':');
        return p[0] + ":" + p[1] + (p.Length > 3 ? ":" + p[3] : "");
    }

    private static IEnumerable<Lib> ParseLibraries(JsonNode? list)
    {
        foreach (var l in list?.AsArray() ?? new JsonArray())
        {
            if (l == null || !Allowed(l["rules"])) continue;
            string name = l["name"]?.ToString() ?? "";
            if (name.Length == 0) continue;
            var dl = l["downloads"];
            if (dl?["artifact"] is JsonObject art)
            {
                // Forge/NeoForge: artifacts produced by the installer have an empty url — they are already on disk
                string artUrl = art["url"]?.ToString() ?? "";
                yield return new Lib(LibKey(name), art["path"]?.ToString() ?? MavenPath(name), artUrl,
                                     artUrl.Length > 0 ? art["sha1"]?.ToString() : null, artUrl.Length > 0 ? art["size"]?.GetValue<long>() ?? -1 : -1, false);
            }
            else if (dl == null)
            {
                // Fabric / Quilt / Legacy Fabric style: maven coordinates + repository url
                string repo = l["url"]?.ToString() ?? LibrariesUrl;
                if (!repo.EndsWith('/')) repo += "/";
                if (l["natives"]?["windows"]?.ToString() is { } mavenCls)
                {
                    // natives-only artifact (e.g. Legacy Fabric's lwjgl-platform): the classifier jar is unpacked, the base jar doesn't exist
                    mavenCls = mavenCls.Replace("${arch}", Arch == "x86" ? "32" : "64");
                    string nPath = MavenPath(name + ":" + mavenCls);
                    yield return new Lib(LibKey(name) + ":" + mavenCls, nPath, repo + nPath, null, -1, true);
                    continue;
                }
                string path = MavenPath(name);
                yield return new Lib(LibKey(name), path, repo + path, l["sha1"]?.ToString(), l["size"]?.GetValue<long>() ?? -1, false);
            }
            // old-style natives (before 1.19): a classifier jar that is unpacked into the natives folder
            if (l["natives"]?["windows"]?.ToString() is { } cls && dl?["classifiers"] is JsonObject classifiers)
            {
                cls = cls.Replace("${arch}", Arch == "x86" ? "32" : "64");
                if (classifiers[cls] is JsonObject nat)
                    yield return new Lib(LibKey(name) + ":" + cls, nat["path"]!.ToString(), nat["url"]!.ToString(),
                                         nat["sha1"]?.ToString(), nat["size"]?.GetValue<long>() ?? -1, true);
            }
        }
    }

    private static string Sha1Of(string file)
    {
        using var sha = SHA1.Create();
        using var s = File.OpenRead(file);
        return Convert.ToHexString(sha.ComputeHash(s)).ToLowerInvariant();
    }

    /// <summary>A file is good when it exists with the expected size (hash is checked right after downloading).</summary>
    private static bool Good(string file, long size) => File.Exists(file) && (size < 0 || new FileInfo(file).Length == size);

    private sealed record Job(string Url, string Target, string? Sha1, long Size);

    private async Task DownloadAll(List<Job> jobs, string label, double from, double to)
    {
        var todo = jobs.Where(j => !Good(j.Target, j.Size)).ToList();
        if (todo.Count == 0) return;
        int done = 0;
        long lastReport = 0;
        await Parallel.ForEachAsync(todo, new ParallelOptions { MaxDegreeOfParallelism = 12 }, async (j, ct) =>
        {
            Exception? last = null;
            for (int attempt = 0; attempt < 3; attempt++)
            {
                try
                {
                    await Http.Download(j.Url, j.Target);
                    if (j.Sha1 != null && !Sha1Of(j.Target).Equals(j.Sha1, StringComparison.OrdinalIgnoreCase))
                    {
                        File.Delete(j.Target);
                        throw new Exception("контрольная сумма не совпала: " + Path.GetFileName(j.Target));
                    }
                    last = null;
                    break;
                }
                catch (Exception e)
                {
                    last = e;
                    await Task.Delay(800 * (attempt + 1), ct);
                }
            }
            if (last != null) throw new Exception("Не удалось скачать " + Path.GetFileName(j.Target) + ": " + last.Message);
            int n = Interlocked.Increment(ref done);
            long now = Environment.TickCount64;
            if (now - Interlocked.Read(ref lastReport) > 150 || n == todo.Count)
            {
                Interlocked.Exchange(ref lastReport, now);
                progress($"{label} {n}/{todo.Count}", from + (to - from) * n / todo.Count);
            }
        });
    }

    // ================================================================ assets

    private async Task<List<Job>> AssetJobs(JsonObject vanilla)
    {
        var idx = vanilla["assetIndex"]!;
        string id = idx["id"]!.ToString();
        string file = Path.Combine(Assets, "indexes", id + ".json");
        if (!Good(file, idx["size"]?.GetValue<long>() ?? -1)) await Http.Download(idx["url"]!.ToString(), file);
        var objects = JsonNode.Parse(File.ReadAllText(file))!["objects"]!.AsObject();
        var jobs = new List<Job>();
        var seen = new HashSet<string>();
        foreach (var kv in objects)
        {
            string hash = kv.Value!["hash"]!.ToString();
            if (!seen.Add(hash)) continue;
            string sub = hash[..2] + "/" + hash;
            jobs.Add(new Job(AssetsUrl + sub, Path.Combine(Assets, "objects", hash[..2], hash), hash, kv.Value["size"]?.GetValue<long>() ?? -1));
        }
        return jobs;
    }

    // ================================================================ java

    private async Task<string> Java(JsonObject vanilla, bool download)
    {
        if (!string.IsNullOrWhiteSpace(settings.JavaPath))
        {
            if (!File.Exists(settings.JavaPath)) throw new Exception("Java не найдена: " + settings.JavaPath);
            return settings.JavaPath;
        }
        string component = vanilla["javaVersion"]?["component"]?.ToString() ?? "jre-legacy";
        string dir = Path.Combine(Runtimes, component);
        string javaw = Path.Combine(dir, "bin", "javaw.exe");
        string stamp = Path.Combine(dir, ".starfall-complete");
        if (File.Exists(javaw) && File.Exists(stamp)) return javaw;
        if (!download) return javaw;

        progress("Java (" + component + ")…", 0.06);
        string platform = Arch switch { "arm64" => "windows-arm64", "x86" => "windows-x86", _ => "windows-x64" };
        var all = await Http.GetJson(JavaRuntimesUrl);
        var entry = all[platform]?[component]?.AsArray().FirstOrDefault()
                    ?? throw new Exception("Mojang не предоставляет Java " + component + " для " + platform);
        var manifest = await Http.GetJson(entry["manifest"]!["url"]!.ToString());
        var jobs = new List<Job>();
        var executables = new List<string>();
        foreach (var kv in manifest["files"]!.AsObject())
        {
            string target = Path.GetFullPath(Path.Combine(dir, kv.Key));
            if (!target.StartsWith(Path.GetFullPath(dir) + Path.DirectorySeparatorChar)) continue;
            string type = kv.Value!["type"]!.ToString();
            if (type == "directory") Directory.CreateDirectory(target);
            else if (type == "file")
            {
                var raw = kv.Value["downloads"]!["raw"]!;
                jobs.Add(new Job(raw["url"]!.ToString(), target, raw["sha1"]?.ToString(), raw["size"]?.GetValue<long>() ?? -1));
            }
        }
        await DownloadAll(jobs, "Java", 0.06, 0.25);
        if (!File.Exists(javaw)) throw new Exception("В скачанной Java нет javaw.exe");
        File.WriteAllText(stamp, entry["version"]?["name"]?.ToString() ?? component);
        return javaw;
    }

    // ================================================================ arguments

    private static void AddArgs(JsonNode? list, List<string> into)
    {
        foreach (var a in list?.AsArray() ?? new JsonArray())
        {
            if (a is JsonValue v) into.Add(v.ToString());
            else if (a is JsonObject o && Allowed(o["rules"]))
            {
                if (o["value"] is JsonArray arr) into.AddRange(arr.Select(x => x!.ToString()));
                else if (o["value"] != null) into.Add(o["value"]!.ToString());
            }
        }
    }

    private static string Fill(string s, Dictionary<string, string> vars)
    {
        foreach (var kv in vars) s = s.Replace("${" + kv.Key + "}", kv.Value);
        return s;
    }

    public sealed record Plan(string Java, List<string> Args, string GameDir, string NativesDir, List<Lib> Natives);

    /// <summary>Resolves everything the build needs; with download=false only metadata is fetched (used by --dry-run).</summary>
    public async Task<Plan> Prepare(JsonObject build, string gameDir, Account account, bool download = true, string? server = null)
    {
        string mc = build["minecraft"]!.ToString();
        string loader = build["loader"]?.ToString() ?? "vanilla";
        string loaderVersion = build["loaderVersion"]?.ToString() ?? "";
        if (mc == "?") throw new Exception("Не удалось определить версию Minecraft у сборки");

        var vanilla = await VanillaJson(mc);
        var profile = await LoaderJson(mc, loader, loaderVersion, vanilla, download);

        // libraries: loader entries override vanilla ones with the same group:artifact
        var libs = new Dictionary<string, Lib>();
        foreach (var l in ParseLibraries(vanilla["libraries"])) libs[l.Key] = l;
        if (profile != null) foreach (var l in ParseLibraries(profile["libraries"])) libs[l.Key] = l;
        var all = libs.Values.ToList();

        string clientJar = Path.Combine(Versions, mc, mc + ".jar");
        var client = vanilla["downloads"]!["client"]!;
        string java = await Java(vanilla, download);

        if (download)
        {
            var jobs = all.Where(l => l.Url.Length > 0).Select(l => new Job(l.Url, Path.Combine(Libs, l.Path.Replace('/', Path.DirectorySeparatorChar)), l.Sha1, l.Size)).ToList();
            jobs.Add(new Job(client["url"]!.ToString(), clientJar, client["sha1"]?.ToString(), client["size"]?.GetValue<long>() ?? -1));
            await DownloadAll(jobs, "Библиотеки", 0.25, 0.45);
            await DownloadAll(await AssetJobs(vanilla), "Ресурсы", 0.45, 0.95);
        }

        // natives folder (only old versions put anything here; LWJGL 3.3+ unpacks itself)
        string versionId = profile?["id"]?.ToString() ?? mc;
        string natives = Path.Combine(Versions, mc, "natives");
        var nativeLibs = all.Where(l => l.ExtractNatives).ToList();

        var cp = all.Where(l => !l.ExtractNatives).Select(l => Path.Combine(Libs, l.Path.Replace('/', Path.DirectorySeparatorChar))).ToList();
        bool forgeLike = loader is "forge" or "neoforge";
        if (forgeLike && profile != null && versionId != mc)
        {
            // like the vanilla launcher: the client jar sits under the Forge version's own name, so Forge's
            // -DignoreList=…${version_name}.jar keeps it out of the module layer on 1.17+
            string own = Path.Combine(Versions, versionId, versionId + ".jar");
            if (download && File.Exists(clientJar) && (!File.Exists(own) || new FileInfo(own).Length != new FileInfo(clientJar).Length))
            {
                Directory.CreateDirectory(Path.GetDirectoryName(own)!);
                File.Copy(clientJar, own, true);
            }
            cp.Add(File.Exists(own) ? own : clientJar);
        }
        else cp.Add(clientJar);

        var vars = new Dictionary<string, string>
        {
            ["auth_player_name"] = account.Name,
            ["version_name"] = versionId,
            ["game_directory"] = gameDir,
            ["assets_root"] = Assets,
            ["game_assets"] = Assets,
            ["assets_index_name"] = vanilla["assetIndex"]!["id"]!.ToString(),
            ["auth_uuid"] = account.Uuid,
            ["auth_access_token"] = account.Type == "msa" ? account.McToken ?? "0" : "0",
            ["auth_session"] = account.Type == "msa" ? $"token:{account.McToken}:{account.Uuid}" : "0",
            ["clientid"] = "0",
            ["auth_xuid"] = account.Xuid ?? "0",
            ["user_type"] = account.Type == "msa" ? "msa" : "legacy",
            ["user_properties"] = "{}",
            ["version_type"] = "Starfall",
            ["natives_directory"] = natives,
            ["launcher_name"] = "StarfallLauncher",
            ["launcher_version"] = "1.1",
            ["classpath"] = string.Join(';', cp.Distinct(StringComparer.OrdinalIgnoreCase)),
            ["classpath_separator"] = ";",
            ["library_directory"] = Libs,
        };

        // G1 tuned for a game client: short pauses, young generation sized for Minecraft's short-lived garbage,
        // bigger regions so chunk arrays are not "humongous", no System.gc() stalls from mods.
        // All flags exist from Java 8 (1.8.9 / 1.12.2) up to Java 21+.
        int xms = Math.Min(2048, settings.MaxRamMb);
        var jvm = new List<string>
        {
            $"-Xmx{settings.MaxRamMb}M", $"-Xms{xms}M",
            "-XX:+UnlockExperimentalVMOptions", "-XX:+UseG1GC", "-XX:+ParallelRefProcEnabled", "-XX:MaxGCPauseMillis=40",
            "-XX:+DisableExplicitGC", "-XX:G1NewSizePercent=30", "-XX:G1MaxNewSizePercent=40", "-XX:G1HeapRegionSize=8M",
            "-XX:G1ReservePercent=20", "-XX:G1HeapWastePercent=5", "-XX:G1MixedGCCountTarget=4",
            "-XX:InitiatingHeapOccupancyPercent=15", "-XX:G1MixedGCLiveThresholdPercent=90",
            "-XX:G1RSetUpdatingPauseTimePercent=5", "-XX:SurvivorRatio=32", "-XX:MaxTenuringThreshold=1",
            "-XX:+PerfDisableSharedMem", "-XX:+UseStringDeduplication",
        };
        var game = new List<string>();
        if (vanilla["arguments"] is JsonObject args)
        {
            AddArgs(args["jvm"], jvm);
            AddArgs(args["game"], game);
        }
        else
        {
            jvm.AddRange(new[] { "-Djava.library.path=${natives_directory}", "-cp", "${classpath}" });
            // old Forge (≤ 1.12.2) replaces the whole argument string (adds --tweakClass)
            string legacyArgs = profile?["minecraftArguments"]?.ToString() ?? vanilla["minecraftArguments"]?.ToString() ?? "";
            game.AddRange(legacyArgs.Split(' ', StringSplitOptions.RemoveEmptyEntries));
        }
        if (profile?["arguments"] is JsonObject pargs)
        {
            AddArgs(pargs["jvm"], jvm);
            AddArgs(pargs["game"], game);
        }
        string mainClass = profile?["mainClass"]?.ToString() ?? vanilla["mainClass"]!.ToString();
        if (!string.IsNullOrWhiteSpace(server))
        {
            // join a server right away; 1.20+ "quick play" does not put it in the visible server list
            if (vanilla.ToJsonString().Contains("quickPlayMultiplayer")) game.AddRange(new[] { "--quickPlayMultiplayer", server.Trim() });
            else
            {
                var (host, port) = Servers.Split(server);
                game.AddRange(new[] { "--server", host, "--port", port.ToString() });
            }
        }

        var final = jvm.Select(a => Fill(a, vars)).ToList();
        final.Add(mainClass);
        final.AddRange(game.Select(a => Fill(a, vars)));
        return new Plan(java, final, gameDir, natives, nativeLibs);
    }

    // ================================================================ launch

    public async Task Launch(string id, JsonObject build, string gameDir, Account account, string? server = null)
    {
        if (IsRunning(id)) throw new Exception("Эта сборка уже запущена");
        var plan = await Prepare(build, gameDir, account, server: server);

        Directory.CreateDirectory(plan.NativesDir);
        foreach (var n in plan.Natives)
        {
            string jar = Path.Combine(Libs, n.Path.Replace('/', Path.DirectorySeparatorChar));
            using var zip = ZipFile.OpenRead(jar);
            foreach (var e in zip.Entries)
            {
                if (e.FullName.StartsWith("META-INF") || e.FullName.EndsWith('/')) continue;
                string target = Path.GetFullPath(Path.Combine(plan.NativesDir, e.FullName));
                if (!target.StartsWith(Path.GetFullPath(plan.NativesDir))) continue;
                Directory.CreateDirectory(Path.GetDirectoryName(target)!);
                if (!File.Exists(target)) e.ExtractToFile(target);
            }
        }

        Directory.CreateDirectory(gameDir);
        string logDir = Path.Combine(gameDir, "logs");
        Directory.CreateDirectory(logDir);
        string logFile = Path.Combine(logDir, "starfall-launcher.log");
        var log = new StreamWriter(logFile, false) { AutoFlush = true };
        log.WriteLine("[Starfall Launcher] " + DateTime.Now + "  java: " + plan.Java);
        // auto refill / auto totem mods are cheats on servers: never start the game with them
        foreach (string f in ForbiddenMods.Sweep(gameDir)) log.WriteLine("[Starfall Launcher] blocked (auto refill): " + f);

        var psi = new ProcessStartInfo(plan.Java)
        {
            WorkingDirectory = gameDir,
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
        };
        foreach (string a in plan.Args) psi.ArgumentList.Add(a);
        var p = new Process { StartInfo = psi, EnableRaisingEvents = true };
        p.OutputDataReceived += (_, e) => { if (e.Data != null) lock (log) log.WriteLine(e.Data); };
        p.ErrorDataReceived += (_, e) => { if (e.Data != null) lock (log) log.WriteLine(e.Data); };
        var started = DateTime.Now;
        p.Exited += (_, _) =>
        {
            int code = 0;
            try { code = p.ExitCode; } catch { /* ignore */ }
            lock (log) log.Dispose();
            lock (Running) Running.Remove(id);
            emit("game", new JsonObject { ["state"] = "exited", ["id"] = id, ["code"] = code, ["log"] = logFile, ["seconds"] = (int)(DateTime.Now - started).TotalSeconds });
        };
        progress("Запуск Minecraft…", 1);
        p.Start();
        // the game gets the CPU first; the launcher and background apps wait
        try { p.PriorityClass = ProcessPriorityClass.AboveNormal; } catch { /* not allowed: keep normal */ }
        p.BeginOutputReadLine();
        p.BeginErrorReadLine();
        lock (Running) Running[id] = p;
        emit("game", new JsonObject { ["state"] = "running", ["id"] = id });
    }
}
