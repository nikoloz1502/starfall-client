using System.IO.Compression;
using System.Security.Cryptography;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>Modrinth and CurseForge: search, and install mods / resource packs / shaders / modpacks into builds.</summary>
public sealed class Catalog
{
    private const string Modrinth = "https://api.modrinth.com/v2";
    private const string CurseForge = "https://api.curseforge.com/v1";
    private const int CfMinecraft = 432;

    private readonly Settings settings;
    private readonly Builds builds;
    private readonly Action<string, double> progress;

    public Catalog(Settings settings, Builds builds, Action<string, double> progress)
    {
        this.settings = settings;
        this.builds = builds;
        this.progress = progress;
    }

    private static string Folder(string kind) => kind switch
    {
        "resourcepack" => "resourcepacks",
        "shader" => "shaderpacks",
        _ => "mods",
    };

    // ================================================================ Modrinth

    public async Task<JsonObject> SearchModrinth(string query, string kind, string mc, string loader, int offset)
    {
        var facets = new JsonArray { new JsonArray { "project_type:" + kind } };
        if (!string.IsNullOrEmpty(mc) && mc != "?") facets.Add(new JsonArray { "versions:" + mc });
        if (kind == "mod" || kind == "modpack")
        {
            if (loader is "fabric" or "quilt" or "forge" or "neoforge") facets.Add(new JsonArray { "categories:" + loader });
            if (loader == "legacyfabric") facets.Add(new JsonArray { "categories:legacy-fabric" });
        }
        string url = $"{Modrinth}/search?limit=24&offset={offset}&index=relevance&query={Uri.EscapeDataString(query ?? "")}" +
                     $"&facets={Uri.EscapeDataString(facets.ToJsonString())}";
        var res = await Http.GetJson(url);
        var hits = new JsonArray();
        foreach (var h in res["hits"]!.AsArray())
        {
            if (ForbiddenMods.IsForbidden(h)) continue;
            hits.Add(new JsonObject
            {
                ["id"] = h!["project_id"]!.ToString(),
                ["title"] = h["title"]?.ToString(),
                ["description"] = h["description"]?.ToString(),
                ["icon"] = h["icon_url"]?.ToString(),
                ["author"] = h["author"]?.ToString(),
                ["downloads"] = h["downloads"]?.GetValue<long>() ?? 0,
                ["source"] = "modrinth",
            });
        }
        return new JsonObject { ["hits"] = hits, ["total"] = res["total_hits"]?.GetValue<int>() ?? hits.Count };
    }

    private async Task<JsonNode?> ModrinthVersion(string project, string kind, string mc, string loader)
    {
        string loaders = kind switch
        {
            "resourcepack" => "[\"minecraft\"]",
            "shader" => "[\"iris\",\"optifine\",\"canvas\"]",
            _ => loader == "legacyfabric" ? "[\"legacy-fabric\"]" : loader == "quilt" ? "[\"quilt\",\"fabric\"]" : $"[\"{loader}\"]",
        };
        string url = $"{Modrinth}/project/{project}/version?loaders={Uri.EscapeDataString(loaders)}";
        if (!string.IsNullOrEmpty(mc) && mc != "?") url += $"&game_versions={Uri.EscapeDataString($"[\"{mc}\"]")}";
        var versions = (await Http.GetJson(url)).AsArray();
        return versions.FirstOrDefault(v => v?["version_type"]?.ToString() == "release") ?? versions.FirstOrDefault();
    }

    /// <summary>True when a project has a build for this Minecraft version and loader.</summary>
    public async Task<bool> HasModrinthVersion(string project, string mc, string loader) =>
        await ModrinthVersion(project, "mod", mc, loader) != null;

    /// <summary>Installs a Modrinth project (and its required dependencies) into a build. Returns installed file names.</summary>
    public async Task<JsonArray> InstallModrinth(string buildId, string project, string kind, HashSet<string>? seen = null)
    {
        seen ??= new HashSet<string>();
        var installed = new JsonArray();
        if (!seen.Add(project)) return installed;
        var info = builds.Describe(buildId);
        string mc = info["minecraft"]!.ToString(), loader = info["loader"]!.ToString();
        var version = await ModrinthVersion(project, kind, mc, loader)
                      ?? throw new Exception("Нет подходящей версии для Minecraft " + mc + " (" + loader + ")");
        var files = version["files"]!.AsArray();
        var file = files.FirstOrDefault(f => f?["primary"]?.GetValue<bool>() == true) ?? files[0]!;
        if (kind == "mod" && (ForbiddenMods.IsForbidden(project) || ForbiddenMods.IsForbidden(file!["filename"]?.ToString())))
            throw new Exception(ForbiddenMods.Message);
        string dir = Path.Combine(builds.GameDir(buildId), Folder(kind));
        string target = Path.Combine(dir, Path.GetFileName(file!["filename"]!.ToString()));
        if (!File.Exists(target))
        {
            progress("Скачивание " + file["filename"], 0);
            await Http.Download(file["url"]!.ToString(), target, p => progress("Скачивание " + file["filename"], p));
            if (kind == "mod" && ForbiddenMods.JarForbidden(target))
            {
                File.Delete(target);
                throw new Exception(ForbiddenMods.Message);
            }
            string? sha1 = file["hashes"]?["sha1"]?.ToString();
            if (sha1 != null && !Sha1(target).Equals(sha1, StringComparison.OrdinalIgnoreCase))
            {
                File.Delete(target);
                throw new Exception("Файл повреждён при загрузке: " + file["filename"]);
            }
            installed.Add(Path.GetFileName(target));
        }
        if (kind == "mod")
        {
            foreach (var dep in version["dependencies"]?.AsArray() ?? new JsonArray())
            {
                if (dep?["dependency_type"]?.ToString() != "required") continue;
                string? depProject = dep["project_id"]?.ToString();
                if (depProject == null) continue;
                foreach (var f in await InstallModrinth(buildId, depProject, "mod", seen)) installed.Add(f?.ToString());
            }
        }
        if (kind == "shader" && loader == "fabric" && !HasMod(buildId, "iris"))
        {
            // shaders need Iris (which in turn needs Sodium) on Fabric
            foreach (var f in await InstallModrinth(buildId, "iris", "mod", seen)) installed.Add(f?.ToString());
            if (!HasMod(buildId, "sodium")) foreach (var f in await InstallModrinth(buildId, "sodium", "mod", seen)) installed.Add(f?.ToString());
        }
        return installed;
    }

    private bool HasMod(string buildId, string namePart)
    {
        string dir = Path.Combine(builds.GameDir(buildId), "mods");
        return Directory.Exists(dir) && Directory.GetFiles(dir).Any(f => Path.GetFileName(f).Contains(namePart, StringComparison.OrdinalIgnoreCase));
    }

    /// <summary>Installs a Modrinth modpack (.mrpack) as a new build.</summary>
    public async Task<string> InstallModrinthPack(string project, string title)
    {
        var versions = (await Http.GetJson($"{Modrinth}/project/{project}/version")).AsArray();
        var version = versions.FirstOrDefault(v => v?["version_type"]?.ToString() == "release") ?? versions.FirstOrDefault()
                      ?? throw new Exception("У сборки нет версий");
        var file = version["files"]!.AsArray().FirstOrDefault(f => f?["primary"]?.GetValue<bool>() == true) ?? version["files"]![0]!;
        string tmp = Path.Combine(Path.GetTempPath(), "starfall-" + Guid.NewGuid().ToString("N") + ".mrpack");
        progress("Скачивание сборки " + title, 0);
        await Http.Download(file!["url"]!.ToString(), tmp, p => progress("Скачивание сборки " + title, p));
        try
        {
            return await InstallMrpack(tmp, title);
        }
        finally
        {
            File.Delete(tmp);
        }
    }

    public async Task<string> InstallMrpack(string mrpack, string title)
    {
        using var zip = ZipFile.OpenRead(mrpack);
        var indexEntry = zip.GetEntry("modrinth.index.json") ?? throw new Exception("Это не сборка Modrinth (.mrpack)");
        JsonNode index;
        using (var r = new StreamReader(indexEntry.Open())) index = JsonNode.Parse(r.ReadToEnd())!;
        var deps = index["dependencies"]!;
        string mc = deps["minecraft"]!.ToString();
        string loader = "vanilla";
        string? loaderVersion = null;
        if (deps["fabric-loader"] != null) { loader = "fabric"; loaderVersion = deps["fabric-loader"]!.ToString(); }
        else if (deps["quilt-loader"] != null) { loader = "quilt"; loaderVersion = deps["quilt-loader"]!.ToString(); }
        else if (deps["neoforge"] != null) { loader = "neoforge"; loaderVersion = deps["neoforge"]!.ToString(); }
        else if (deps["forge"] != null) { loader = "forge"; loaderVersion = deps["forge"]!.ToString(); }

        string id = await builds.Create(index["name"]?.ToString() ?? title, mc, loader, loaderVersion);
        string game = builds.GameDir(id);
        var files = index["files"]!.AsArray();
        int i = 0;
        foreach (var f in files)
        {
            i++;
            if (f?["env"]?["client"]?.ToString() == "unsupported") continue;
            string rel = f!["path"]!.ToString().Replace('/', Path.DirectorySeparatorChar);
            string target = Path.GetFullPath(Path.Combine(game, rel));
            if (!target.StartsWith(Path.GetFullPath(game))) continue; // never write outside the build
            string url = f["downloads"]![0]!.ToString();
            if (!url.StartsWith("https://")) continue;
            progress($"Файлы сборки {i}/{files.Count}", (double)i / files.Count);
            await Http.Download(url, target);
        }
        foreach (string prefix in new[] { "overrides/", "client-overrides/" })
        {
            foreach (var entry in zip.Entries.Where(e => e.FullName.StartsWith(prefix) && e.Name.Length > 0))
            {
                string target = Path.GetFullPath(Path.Combine(game, entry.FullName[prefix.Length..]));
                if (!target.StartsWith(Path.GetFullPath(game))) continue;
                Directory.CreateDirectory(Path.GetDirectoryName(target)!);
                entry.ExtractToFile(target, true);
            }
        }
        progress("Готово", 1);
        return id;
    }

    // ================================================================ performance pack

    /// <summary>
    /// Proven client-side performance mods (Modrinth ids): rendering (Sodium, MoreCulling, Entity Culling,
    /// ImmediatelyFast), game logic (Lithium), memory (FerriteCore), network (Krypton, Fabric only).
    /// Each is installed only if Modrinth has it for the build's Minecraft and loader.
    /// </summary>
    public static readonly (string Id, string Name)[] PerformanceMods =
    {
        ("AANobbMI", "Sodium"), ("gvQqBUqZ", "Lithium"), ("uXXizFIs", "FerriteCore"), ("5ZwdcRci", "ImmediatelyFast"),
        ("NNAgCjsB", "Entity Culling"), ("51shyZVL", "MoreCulling"), ("fQEb0iXm", "Krypton"),
    };

    /// <summary>Modrinth projects already in the build's mods folder (by file hash), so nothing is installed twice.</summary>
    private async Task<HashSet<string>> ModrinthProjectsIn(string dir)
    {
        var found = new HashSet<string>();
        if (!Directory.Exists(dir)) return found;
        var hashes = new JsonArray();
        foreach (string f in Directory.GetFiles(dir, "*.jar")) hashes.Add(Sha1(f).ToLowerInvariant());
        if (hashes.Count == 0) return found;
        try
        {
            var res = await Http.PostJson($"{Modrinth}/version_files", new JsonObject { ["hashes"] = hashes, ["algorithm"] = "sha1" });
            foreach (var kv in res.AsObject()) if (kv.Value?["project_id"]?.ToString() is { } pid) found.Add(pid);
        }
        catch { /* offline: fall back to file names below */ }
        return found;
    }

    public async Task<JsonObject> OptimizeBuild(string buildId)
    {
        var info = builds.Describe(buildId);
        string loader = info["loader"]?.ToString() ?? "vanilla";
        if (loader is not ("fabric" or "quilt" or "forge" or "neoforge"))
            throw new Exception("Моды оптимизации ставятся в сборки на Fabric, Quilt, Forge или NeoForge");
        string mods = Path.Combine(builds.GameDir(buildId), "mods");
        Directory.CreateDirectory(mods);
        var present = await ModrinthProjectsIn(mods);
        var names = Directory.GetFiles(mods, "*.jar").Select(f => Path.GetFileName(f).ToLowerInvariant()).ToList();
        // Sodium does not mix with OptiFine or its Forge ports
        bool otherRenderer = names.Any(n => n.Contains("optifine") || n.Contains("embeddium") || n.Contains("rubidium") || n.Contains("magnesium") || n.Contains("xenon"));
        var added = new JsonArray();
        var unavailable = new JsonArray();
        var already = new JsonArray();
        int i = 0;
        foreach (var (id, name) in PerformanceMods)
        {
            i++;
            string key = name.ToLowerInvariant().Replace(" ", "");
            if (present.Contains(id) || names.Any(n => n.Replace("-", "").Replace("_", "").StartsWith(key))) { already.Add(name); continue; }
            if (id == "AANobbMI" && otherRenderer) { unavailable.Add(name); continue; }
            progress("Оптимизация: " + name + "…", (double)i / PerformanceMods.Length);
            try { await InstallModrinth(buildId, id, "mod"); added.Add(name); }
            catch { unavailable.Add(name); }
        }
        progress("Готово", 1);
        return new JsonObject { ["added"] = added, ["already"] = already, ["unavailable"] = unavailable };
    }

    // ================================================================ CurseForge

    /// <summary>
    /// API key: the user's own key from Settings, else the key built into this launcher (embedded resource
    /// "curseforge.key", added at release time if present) — so CurseForge works without setup.
    /// </summary>
    private static readonly string BuiltInCfKey = LoadBuiltInKey();

    private static string LoadBuiltInKey()
    {
        try
        {
            using var s = typeof(Catalog).Assembly.GetManifestResourceStream("curseforge.key");
            if (s == null) return "";
            using var r = new StreamReader(s);
            return r.ReadToEnd().Trim();
        }
        catch { return ""; }
    }

    public bool HasCurseForgeKey => !string.IsNullOrWhiteSpace(settings.CurseForgeKey) || BuiltInCfKey.Length > 0;

    private Dictionary<string, string> CfHeaders()
    {
        string key = !string.IsNullOrWhiteSpace(settings.CurseForgeKey) ? settings.CurseForgeKey.Trim() : BuiltInCfKey;
        if (key.Length == 0) throw new Exception("NO_CF_KEY");
        return new Dictionary<string, string> { ["x-api-key"] = key, ["Accept"] = "application/json" };
    }

    private static int CfClass(string kind) => kind switch
    {
        "resourcepack" => 12,
        "shader" => 6552,
        "modpack" => 4471,
        _ => 6,
    };

    private static string CfFolder(int classId, string fileName) => classId switch
    {
        12 => "resourcepacks",
        6552 => "shaderpacks",
        6 => "mods",
        _ => fileName.EndsWith(".jar", StringComparison.OrdinalIgnoreCase) ? "mods" : "resourcepacks",
    };

    private static int CfLoader(string loader) => loader switch
    {
        "forge" => 1,
        "fabric" => 4,
        "quilt" => 5,
        "neoforge" => 6,
        _ => 0,
    };

    public async Task<JsonObject> SearchCurseForge(string query, string kind, string mc, string loader, int offset)
    {
        string url = $"{CurseForge}/mods/search?gameId={CfMinecraft}&classId={CfClass(kind)}&pageSize=24&index={offset}" +
                     $"&sortField=2&sortOrder=desc&searchFilter={Uri.EscapeDataString(query ?? "")}";
        if (!string.IsNullOrEmpty(mc) && mc != "?") url += "&gameVersion=" + Uri.EscapeDataString(mc);
        if (kind == "mod" && CfLoader(loader) != 0) url += "&modLoaderType=" + CfLoader(loader);
        var res = await Http.GetJson(url, CfHeaders());
        var hits = new JsonArray();
        foreach (var m in res["data"]!.AsArray())
        {
            if (ForbiddenMods.IsForbidden(m?["name"]?.ToString()) || ForbiddenMods.IsForbidden(m?["slug"]?.ToString())) continue;
            hits.Add(new JsonObject
            {
                ["id"] = m!["id"]!.ToString(),
                ["title"] = m["name"]?.ToString(),
                ["description"] = m["summary"]?.ToString(),
                ["icon"] = m["logo"]?["thumbnailUrl"]?.ToString(),
                ["author"] = m["authors"]?.AsArray().FirstOrDefault()?["name"]?.ToString(),
                ["downloads"] = (long)(m["downloadCount"]?.GetValue<double>() ?? 0),
                ["url"] = m["links"]?["websiteUrl"]?.ToString(),
                ["source"] = "curseforge",
            });
        }
        return new JsonObject { ["hits"] = hits, ["total"] = Math.Min(10000, res["pagination"]?["totalCount"]?.GetValue<int>() ?? hits.Count) };
    }

    /// <summary>Page of a file on curseforge.com — where the user downloads files the author keeps off third-party launchers.</summary>
    private async Task<string> CfFilePage(string modId, string fileId)
    {
        try
        {
            string site = (await Http.GetJson($"{CurseForge}/mods/{modId}", CfHeaders()))["data"]?["links"]?["websiteUrl"]?.ToString() ?? "";
            if (site.StartsWith("https://")) return site.TrimEnd('/') + "/files/" + fileId;
        }
        catch { /* fall back to the search page */ }
        return "https://www.curseforge.com/minecraft/search?search=" + Uri.EscapeDataString(modId);
    }

    public async Task<JsonArray> InstallCurseForge(string buildId, string modId, string kind, HashSet<string>? seen = null)
    {
        seen ??= new HashSet<string>();
        var installed = new JsonArray();
        if (!seen.Add(modId)) return installed;
        var info = builds.Describe(buildId);
        string mc = info["minecraft"]!.ToString(), loader = info["loader"]!.ToString();
        string url = $"{CurseForge}/mods/{modId}/files?pageSize=30";
        if (mc != "?") url += "&gameVersion=" + Uri.EscapeDataString(mc);
        if (kind == "mod" && CfLoader(loader) != 0) url += "&modLoaderType=" + CfLoader(loader);
        var files = (await Http.GetJson(url, CfHeaders()))["data"]!.AsArray()
            .OrderByDescending(f => f?["fileDate"]?.ToString()).ToList();
        var file = files.FirstOrDefault(f => f?["releaseType"]?.GetValue<int>() == 1) ?? files.FirstOrDefault()
                   ?? throw new Exception("Нет подходящей версии для Minecraft " + mc + (loader != "vanilla" ? " " + loader : ""));
        string name = Path.GetFileName(file!["fileName"]!.ToString());
        if (kind == "mod" && ForbiddenMods.IsForbidden(name)) throw new Exception(ForbiddenMods.Message);
        string target = Path.Combine(builds.GameDir(buildId), Folder(kind), name);
        string? download = file["downloadUrl"]?.ToString();
        if (string.IsNullOrEmpty(download))
        {
            if (installed.Count == 0 && seen.Count == 1)
                throw new Exception("CF_BLOCKED|" + await CfFilePage(modId, file["id"]!.ToString()) + "|" + Folder(kind) + "|" + name);
        }
        else if (!File.Exists(target))
        {
            progress("Скачивание " + name, 0);
            await Http.Download(download, target, p => progress("Скачивание " + name, p));
            installed.Add(name);
        }
        foreach (var dep in file["dependencies"]?.AsArray() ?? new JsonArray())
        {
            if (dep?["relationType"]?.GetValue<int>() != 3) continue; // 3 = required dependency
            try { foreach (var f in await InstallCurseForge(buildId, dep["modId"]!.ToString(), "mod", seen)) installed.Add(f?.ToString()); }
            catch (Exception e) when (!e.Message.StartsWith("NO_CF_KEY")) { /* an optional-in-practice dependency for another loader: skip */ }
        }
        return installed;
    }

    /// <summary>Downloads a CurseForge modpack (newest release, not the server pack) and installs it as a new build.</summary>
    public async Task<JsonObject> InstallCurseForgePack(string modId, string title)
    {
        var files = (await Http.GetJson($"{CurseForge}/mods/{modId}/files?pageSize=20", CfHeaders()))["data"]!.AsArray()
            .Where(f => f?["isServerPack"]?.GetValue<bool>() != true)
            .OrderByDescending(f => f?["fileDate"]?.ToString()).ToList();
        var file = files.FirstOrDefault(f => f?["releaseType"]?.GetValue<int>() == 1) ?? files.FirstOrDefault() ?? throw new Exception("У сборки нет файлов");
        string? download = file!["downloadUrl"]?.ToString();
        if (string.IsNullOrEmpty(download))
            throw new Exception("CF_BLOCKED|" + await CfFilePage(modId, file["id"]!.ToString()) + "|pack|" + file["fileName"]);
        string tmp = Path.Combine(Path.GetTempPath(), "starfall-" + Guid.NewGuid().ToString("N") + ".zip");
        await Http.Download(download, tmp, p => progress("Скачивание сборки " + title, p * 0.2));
        try { return await InstallCurseForgeZip(tmp, title); }
        finally { try { File.Delete(tmp); } catch { } }
    }

    /// <summary>
    /// Installs a CurseForge modpack zip (manifest.json + overrides) as a new build: Forge / NeoForge / Fabric / Quilt,
    /// files downloaded in parallel into the right folders. Files whose authors forbid third-party downloads are
    /// returned in "blocked" with their pages, so the user can fetch them in the browser.
    /// </summary>
    public async Task<JsonObject> InstallCurseForgeZip(string zipPath, string title)
    {
        using var zip = ZipFile.OpenRead(zipPath);
        var mEntry = zip.GetEntry("manifest.json") ?? throw new Exception("В архиве нет manifest.json — это не сборка CurseForge");
        JsonNode manifest;
        using (var r = new StreamReader(mEntry.Open())) manifest = JsonNode.Parse(r.ReadToEnd())!;
        string mc = manifest["minecraft"]!["version"]!.ToString();
        var loaders = manifest["minecraft"]!["modLoaders"]?.AsArray() ?? new JsonArray();
        string loaderId = (loaders.FirstOrDefault(l => l?["primary"]?.GetValue<bool>() == true) ?? loaders.FirstOrDefault())?["id"]?.ToString() ?? "";
        string loader = "vanilla";
        string? loaderVersion = null;
        int dash = loaderId.IndexOf('-');
        if (dash > 0)
        {
            loader = loaderId[..dash].ToLowerInvariant();
            loaderVersion = loaderId[(dash + 1)..];
            if (loader == "fabric" || loader == "quilt") { } // versions as is
        }
        string id = await builds.Create(manifest["name"]?.ToString() ?? title, mc, loader, loaderVersion);
        string game = builds.GameDir(id);

        var entries = manifest["files"]?.AsArray() ?? new JsonArray();
        var ids = new JsonArray();
        var modIds = new JsonArray();
        foreach (var f in entries)
        {
            if (f?["required"]?.GetValue<bool>() == false) continue;
            ids.Add(f!["fileID"]!.GetValue<int>());
            modIds.Add(f["projectID"]!.GetValue<int>());
        }
        var blocked = new JsonArray();
        if (ids.Count > 0)
        {
            progress("Список файлов сборки…", 0.22);
            var resolved = (await Http.PostJson($"{CurseForge}/mods/files", new JsonObject { ["fileIds"] = ids }, CfHeaders()))["data"]!.AsArray();
            var classes = new Dictionary<int, (int cls, string site)>();
            try
            {
                foreach (var m in (await Http.PostJson($"{CurseForge}/mods", new JsonObject { ["modIds"] = modIds }, CfHeaders()))["data"]!.AsArray())
                    classes[m!["id"]!.GetValue<int>()] = (m["classId"]?.GetValue<int>() ?? 6, m["links"]?["websiteUrl"]?.ToString() ?? "");
            }
            catch { /* folders fall back to the file extension */ }

            var jobs = new List<(string url, string target)>();
            foreach (var f in resolved)
            {
                if (f == null) continue;
                string name = Path.GetFileName(f["fileName"]!.ToString());
                int mod = f["modId"]?.GetValue<int>() ?? 0;
                var (cls, site) = classes.TryGetValue(mod, out var c) ? c : (0, "");
                string folder = CfFolder(cls, name);
                string? url = f["downloadUrl"]?.ToString();
                if (string.IsNullOrEmpty(url))
                {
                    blocked.Add(new JsonObject
                    {
                        ["name"] = name,
                        ["folder"] = folder,
                        ["title"] = f["displayName"]?.ToString() ?? name,
                        ["url"] = site.StartsWith("https://") ? site.TrimEnd('/') + "/files/" + f["id"] : "https://www.curseforge.com/minecraft/search?search=" + Uri.EscapeDataString(name),
                    });
                    continue;
                }
                jobs.Add((url, Path.Combine(game, folder, name)));
            }
            int done = 0;
            await Parallel.ForEachAsync(jobs, new ParallelOptions { MaxDegreeOfParallelism = 8 }, async (j, ct) =>
            {
                for (int attempt = 0; ; attempt++)
                {
                    try { await Http.Download(j.url, j.target); break; }
                    catch when (attempt < 2) { await Task.Delay(700 * (attempt + 1), ct); }
                }
                int n = Interlocked.Increment(ref done);
                progress($"Файлы сборки {n}/{jobs.Count}", 0.25 + 0.7 * n / Math.Max(1, jobs.Count));
            });
        }

        string overrides = (manifest["overrides"]?.ToString() ?? "overrides").TrimEnd('/') + "/";
        string root = Path.GetFullPath(game) + Path.DirectorySeparatorChar;
        foreach (var entry in zip.Entries.Where(e => e.FullName.StartsWith(overrides) && e.Name.Length > 0))
        {
            string target = Path.GetFullPath(Path.Combine(game, entry.FullName[overrides.Length..]));
            if (!target.StartsWith(root)) continue;
            Directory.CreateDirectory(Path.GetDirectoryName(target)!);
            entry.ExtractToFile(target, true);
        }
        progress(blocked.Count > 0 ? $"Готово — {blocked.Count} файлов нужно скачать с сайта CurseForge" : "Готово", 1);
        return new JsonObject { ["id"] = id, ["blocked"] = blocked };
    }

    /// <summary>
    /// Files the user downloaded by hand from CurseForge: finds them in Downloads (or the given folder) by name and
    /// moves them into the build. Returns the names still missing.
    /// </summary>
    public JsonArray PickUpDownloads(string buildId, JsonArray wanted)
    {
        string downloads = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), "Downloads");
        string game = builds.GameDir(buildId);
        var missing = new JsonArray();
        foreach (var w in wanted)
        {
            string name = Path.GetFileName(w?["name"]?.ToString() ?? "");
            string folder = w?["folder"]?.ToString() is "mods" or "resourcepacks" or "shaderpacks" ? w!["folder"]!.ToString() : "mods";
            if (name.Length == 0) continue;
            string target = Path.Combine(game, folder, name);
            string source = Path.Combine(downloads, name);
            if (File.Exists(target)) continue;
            if (File.Exists(source))
            {
                Directory.CreateDirectory(Path.GetDirectoryName(target)!);
                File.Move(source, target);
            }
            else missing.Add(JsonNode.Parse(w!.ToJsonString()));
        }
        return missing;
    }

    private static string Sha1(string file)
    {
        using var s = File.OpenRead(file);
        using var sha = SHA1.Create();
        return Convert.ToHexString(sha.ComputeHash(s));
    }
}
