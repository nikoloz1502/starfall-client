using System.Diagnostics;
using System.Text.Json.Nodes;
using StarfallLauncher.Backend;

namespace StarfallLauncher;

/// <summary>Methods the HTML interface can call (window.api.call(name, args)).</summary>
public sealed class Api
{
    private readonly MainForm form;
    private Settings settings;
    private Builds builds;
    private Catalog catalog;
    private FriendsStore friends;
    private GlobalChatClient globalChat;
    private readonly AdminCenter admin;
    private GameEngine engine;
    private Updater updater;
    private readonly Accounts accounts = Accounts.Load();
    private (Version version, string url)? pendingLauncher;

    public Api(MainForm form)
    {
        this.form = form;
        settings = Settings.Load();
        builds = new Builds(settings);
        builds.ImportOldBuilds();
        try { builds.SyncStarfall(); } catch { /* never blocks the launcher */ }
        catalog = new Catalog(settings, builds, (text, value) => form.Emit("progress", new JsonObject { ["text"] = text, ["value"] = value }));
        friends = new FriendsStore(settings, builds);
        admin = new AdminCenter(accounts, () => settings.CountMe, (name, data) =>
        {
            globalChat?.NotifyNickOrListsChanged(); // a new ban closes the chat at once, a lifted one opens it
            form.Emit(name, data);
        });
        globalChat = new GlobalChatClient(friends, () => admin.IsBanned ? "" : accounts.Current?.Name ?? "", form.Emit);
        admin.Start();
        engine = NewEngine();
        updater = new Updater(settings, Progress);
    }

    private void Progress(string text, double value) => form.Emit("progress", new JsonObject { ["text"] = text, ["value"] = value });

    private GameEngine NewEngine() => new(settings, (text, value) => form.Emit("progress", new JsonObject { ["text"] = text, ["value"] = value }), form.Emit);

    public const string SupportEmail = "starfallsupport@gmail.com";

    private static string S(JsonNode? args, string key, string def = "") => args?[key]?.ToString() ?? def;
    private static int I(JsonNode? args, string key, int def = 0) => int.TryParse(args?[key]?.ToString(), out int v) ? v : def;

    public async Task<JsonNode?> Call(string method, JsonNode? a)
    {
        // a banned account keeps its friends list, but cannot write to anyone
        if (method.StartsWith("friends.") && method is not ("friends.get" or "friends.remove" or "friends.leaveGroup")) admin.ThrowIfBanned();
        // client update, per-account profiles (offline skin + cosmetics kit) — StarfallLauncher.Extensions.LauncherBridge
        var bridged = StarfallLauncher.Extensions.LauncherBridge.TryCall(this, method, a ?? new JsonObject());
        if (bridged != null) return await bridged;
        switch (method)
        {
            // ---- window
            case "window.minimize": form.Invoke(() => form.WindowState = FormWindowState.Minimized); return null;
            case "window.maximize":
                form.Invoke(() => form.WindowState = form.WindowState == FormWindowState.Maximized ? FormWindowState.Normal : FormWindowState.Maximized);
                return null;
            case "window.close": form.Invoke(form.Close); return null;
            case "window.drag": form.Invoke(form.BeginDrag); return null;
            case "open.url":
                string url = S(a, "url");
                if (url.StartsWith("https://")) Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
                return null;

            // ---- support
            case "support.mail":
                // opens the default mail app with the address, a subject and the launcher/Windows versions filled in
                string subject = Uri.EscapeDataString("Starfall Launcher " + Updater.Shown + " — ");
                string body = Uri.EscapeDataString("\n\n\n---\nStarfall Launcher " + Updater.Shown + "\n" + Environment.OSVersion.VersionString);
                try
                {
                    Process.Start(new ProcessStartInfo($"mailto:{SupportEmail}?subject={subject}&body={body}") { UseShellExecute = true });
                }
                catch
                {
                    throw new Exception("NO_MAIL_APP");
                }
                return null;
            case "support.copy":
                form.Invoke(() => Clipboard.SetText(SupportEmail));
                return null;
            case "support.logs":
                builds.OpenLogs(S(a, "id", settings.MainBuild));
                return null;

            // ---- settings
            case "settings.get":
                var o = JsonNode.Parse(System.Text.Json.JsonSerializer.Serialize(settings))!.AsObject();
                o["instancesResolved"] = builds.InstancesDir;
                o["gameDir"] = GameEngine.Root;
                o["launcherVersion"] = Updater.Shown;
                o["defaultRepo"] = Updater.DefaultRepo;
                return o;
            case "settings.set":
                var updated = System.Text.Json.JsonSerializer.Deserialize<Settings>(a!.ToJsonString());
                if (updated != null)
                {
                    if (!string.IsNullOrWhiteSpace(updated.UpdateRepo)) updated.UpdateRepo = Updater.NormalizeRepo(updated.UpdateRepo);
                    settings = updated;
                    settings.Save();
                    builds = new Builds(settings);
                    catalog = new Catalog(settings, builds, (text, value) => form.Emit("progress", new JsonObject { ["text"] = text, ["value"] = value }));
                    friends = new FriendsStore(settings, builds);
                    engine = NewEngine();
                    updater = new Updater(settings, Progress);
                }
                return null;
            case "settings.pickFolder":
                return form.Invoke(() =>
                {
                    using var dlg = new FolderBrowserDialog { SelectedPath = S(a, "start") };
                    return dlg.ShowDialog(form) == DialogResult.OK ? (JsonNode?)JsonValue.Create(dlg.SelectedPath) : null;
                });
            case "settings.pickFile":
                return form.Invoke(() =>
                {
                    using var dlg = new OpenFileDialog { Filter = S(a, "filter", "Все файлы|*.*") };
                    return dlg.ShowDialog(form) == DialogResult.OK ? (JsonNode?)JsonValue.Create(dlg.FileName) : null;
                });
            case "settings.resetJava":
                settings.JavaPath = "";
                settings.Save();
                return null;
            case "settings.openDataFolder":
                Directory.CreateDirectory(Settings.Dir);
                Process.Start(new ProcessStartInfo("explorer.exe", "\"" + Settings.Dir + "\"") { UseShellExecute = true });
                return null;
            case "settings.pickFont":
            {
                string? file = form.Invoke(() =>
                {
                    using var dlg = new OpenFileDialog
                    {
                        Title = "Выберите шрифт (.ttf, .otf, .woff2, .woff)",
                        Filter = "Шрифты (*.ttf;*.otf;*.woff2;*.woff)|*.ttf;*.otf;*.woff2;*.woff"
                    };
                    return dlg.ShowDialog(form) == DialogResult.OK ? dlg.FileName : null;
                });
                if (file == null || !File.Exists(file)) return null;
                string ext = Path.GetExtension(file).ToLowerInvariant();
                if (ext is not (".ttf" or ".otf" or ".woff2" or ".woff")) throw new Exception("Выберите файл шрифта (.ttf, .otf, .woff2 или .woff)");
                Directory.CreateDirectory(Settings.Dir);
                foreach (var old in Directory.GetFiles(Settings.Dir, "custom-font.*"))
                    try { File.Delete(old); } catch { }
                string dst = Path.Combine(Settings.Dir, "custom-font" + ext);
                File.Copy(file, dst, true);
                settings.SmoothFont = "custom";
                settings.CustomFontName = Path.GetFileName(file);
                settings.Save();
                return ReadCustomFontJson(dst, settings.CustomFontName);
            }
            case "settings.customFontData":
            {
                if (!Directory.Exists(Settings.Dir)) return null;
                string? found = Directory.GetFiles(Settings.Dir, "custom-font.*").FirstOrDefault();
                return found == null ? null : ReadCustomFontJson(found, string.IsNullOrWhiteSpace(settings.CustomFontName) ? Path.GetFileName(found) : settings.CustomFontName);
            }

            // ---- builds
            case "builds.list": return builds.List();
            case "builds.create": return JsonValue.Create(await CreateBuild(a));
            case "builds.delete": builds.Delete(S(a, "id")); return null;
            case "builds.open": builds.OpenFolder(S(a, "id")); return null;
            case "builds.content": return builds.Content(S(a, "id"), S(a, "kind", "mod"));
            case "builds.toggle": builds.Toggle(S(a, "id"), S(a, "kind", "mod"), S(a, "file")); return null;
            case "builds.remove": builds.Remove(S(a, "id"), S(a, "kind", "mod"), S(a, "file")); return null;
            case "builds.addFiles":
            {
                var paths = new List<string>();
                if (a?["paths"] is JsonArray pa)
                    foreach (var n in pa) if (n?.ToString() is { Length: > 0 } p) paths.Add(p);
                return builds.AddFiles(S(a, "id"), S(a, "kind", "mod"), paths);
            }
            case "builds.pickFiles":
            {
                string k = S(a, "kind", "mod");
                string filter = k == "mod"
                    ? "Моды Minecraft (*.jar)|*.jar;*.jar.disabled"
                    : (k == "shader" ? "Шейдерпаки (*.zip)|*.zip" : "Ресурспаки (*.zip)|*.zip");
                string[]? files = form.Invoke(() =>
                {
                    using var dlg = new OpenFileDialog { Filter = filter, Multiselect = true };
                    return dlg.ShowDialog(form) == DialogResult.OK ? dlg.FileNames : null;
                });
                return files == null || files.Length == 0
                    ? new JsonObject { ["added"] = new JsonArray(), ["skipped"] = new JsonArray() }
                    : builds.AddFiles(S(a, "id"), k, files);
            }
            case "builds.setMain":
                settings.MainBuild = S(a, "id");
                settings.Save();
                return null;
            case "builds.importDropped":
            {
                var paths = new List<string>();
                if (a?["paths"] is JsonArray pa)
                    foreach (var n in pa) if (n?.ToString() is { Length: > 0 } p) paths.Add(p);
                var imported = new JsonArray();
                var blockedAll = new JsonArray();
                foreach (var p in paths)
                {
                    if (File.Exists(p))
                    {
                        if (p.EndsWith(".mrpack", StringComparison.OrdinalIgnoreCase))
                        {
                            string nid = await catalog.InstallMrpack(p, Path.GetFileNameWithoutExtension(p));
                            imported.Add(nid);
                        }
                        else if (p.EndsWith(".zip", StringComparison.OrdinalIgnoreCase))
                        {
                            try
                            {
                                var res = await catalog.InstallCurseForgeZip(p, Path.GetFileNameWithoutExtension(p));
                                if (res["id"]?.ToString() is { Length: > 0 } cid) imported.Add(cid);
                                if (res["blocked"] is JsonArray ba) foreach (var b in ba) if (b != null) blockedAll.Add(JsonNode.Parse(b.ToJsonString()));
                            }
                            catch
                            {
                                // Plain zip archive containing mods/ or .minecraft/ -> import directly as a build!
                                string nid = await builds.ImportFolderOrZip(p);
                                imported.Add(nid);
                            }
                        }
                    }
                    else if (Directory.Exists(p))
                    {
                        string nid = await builds.ImportFolderOrZip(p);
                        imported.Add(nid);
                    }
                }
                return new JsonObject { ["imported"] = imported, ["blocked"] = blockedAll };
            }
            case "mc.versions": return await Builds.MinecraftVersions();

            // ---- play / updates
            case "play.info":
                var rel = builds.StarfallReleases();
                var versions = new JsonArray();
                foreach (var r in rel) versions.Add(new JsonObject { ["version"] = r.version.ToString(), ["minecraft"] = r.mc });
                var supported = new JsonArray();
                foreach (string v in Builds.StarfallVersions) supported.Add(v);
                return new JsonObject { ["releases"] = versions, ["supported"] = supported, ["main"] = settings.MainBuild, ["running"] = GameEngine.IsRunning(settings.MainBuild) };
            case "play.checkUpdates":
            case "update.check":
                var (added, launcherVer, launcherUrl) = await updater.Check();
                pendingLauncher = launcherVer == null ? null : (launcherVer, launcherUrl!);
                return new JsonObject { ["clients"] = added, ["launcher"] = launcherVer?.ToString(), ["configured"] = (settings.UpdateRepo + Updater.DefaultRepo).Trim().Length > 0 };
            case "update.applyLauncher":
                if (pendingLauncher == null) return null;
                if (GameEngine.AnyRunning()) throw new Exception("Сначала закройте игру — лаунчер перезапустится для обновления");
                await updater.StageLauncher(pendingLauncher.Value.url, pendingLauncher.Value.version);
                form.BeginInvoke(() => Application.Exit());
                return null;
            case "play.launch":
                string id = S(a, "id", settings.MainBuild);
                var account = accounts.Current ?? throw new Exception("NO_ACCOUNT");
                admin.ThrowIfBanned();
                account = await accounts.Ready(account);
                string installed = builds.PrepareLaunch(id);
                await EnsureReplayMod(id);
                await FixVoxy(id);
                await engine.Launch(id, builds.Describe(id), builds.GameDir(id), account, a?["server"]?.ToString());
                if (settings.CloseOnLaunch) form.Invoke(() => form.WindowState = FormWindowState.Minimized);
                return JsonValue.Create(installed);
            case "builds.logs": builds.OpenLogs(S(a, "id")); return null;

            // ---- servers tab
            case "servers.ping": return await Servers.Ping(S(a, "address"));
            case "servers.saved": return Servers.Saved(builds.GameDir(S(a, "build", settings.MainBuild)));
            case "servers.add":
                return JsonValue.Create(Servers.Add(builds.GameDir(S(a, "build", settings.MainBuild)), S(a, "name"), S(a, "address"), a?["favicon"]?.ToString()));

            // ---- accounts
            case "accounts.list": return accounts.Describe();
            case "accounts.skinInfo":
            {
                var acc = accounts.Current ?? throw new Exception("Сначала войдите в аккаунт");
                return await Skins.Info(await accounts.Ready(acc));
            }
            case "accounts.pickSkin":
            {
                string? file = form.Invoke(() =>
                {
                    using var dlg = new OpenFileDialog { Filter = "Скин Minecraft (*.png)|*.png" };
                    return dlg.ShowDialog(form) == DialogResult.OK ? dlg.FileName : null;
                });
                return file == null ? null : Skins.Read(file);
            }
            case "accounts.setSkin":
            {
                var acc = accounts.Current ?? throw new Exception("Сначала войдите в аккаунт");
                acc = await accounts.Ready(acc);
                await Skins.Upload(acc, S(a, "path"), S(a, "variant", "classic"));
                return await Skins.Info(acc);
            }
            case "accounts.setCape":
            {
                var acc = accounts.Current ?? throw new Exception("Сначала войдите в аккаунт");
                acc = await accounts.Ready(acc);
                await Skins.SetCape(acc, S(a, "id"));
                return await Skins.Info(acc);
            }
            case "starfall.cosmetics": return builds.GetCosmetics();
            case "starfall.setCosmetics":
                if (GameEngine.AnyRunning()) throw new Exception("Закройте игру — Starfall перезапишет настройки при выходе");
                return JsonValue.Create(builds.SetCosmetics(I(a, "hat"), I(a, "wings"), I(a, "aura")));
            case "accounts.resetSkin":
            {
                var acc = accounts.Current ?? throw new Exception("Сначала войдите в аккаунт");
                acc = await accounts.Ready(acc);
                await Skins.Reset(acc);
                return await Skins.Info(acc);
            }
            case "accounts.addOffline": accounts.AddOffline(S(a, "name")); globalChat.NotifyNickOrListsChanged(); return accounts.Describe();
            case "accounts.select": accounts.Active = S(a, "uuid"); accounts.Save(); globalChat.NotifyNickOrListsChanged(); return accounts.Describe();
            case "accounts.remove": accounts.Remove(S(a, "uuid")); globalChat.NotifyNickOrListsChanged(); return accounts.Describe();
            case "accounts.loginMicrosoft":
                var (code, error) = form.Invoke(() =>
                {
                    using var login = new LoginForm();
                    login.ShowDialog(form);
                    return (login.Code, login.Error);
                });
                if (code == null) throw new Exception(error ?? "вход отменён");
                await accounts.LoginWithCode(code);
                return accounts.Describe();

            // ---- catalog
            case "catalog.search":
                string src = S(a, "source", "modrinth");
                return src == "curseforge"
                    ? await catalog.SearchCurseForge(S(a, "query"), S(a, "kind", "mod"), S(a, "mc"), S(a, "loader"), I(a, "offset"))
                    : await catalog.SearchModrinth(S(a, "query"), S(a, "kind", "mod"), S(a, "mc"), S(a, "loader"), I(a, "offset"));
            case "catalog.install":
                string kind = S(a, "kind", "mod");
                bool cf = S(a, "source") == "curseforge";
                if (kind == "modpack")
                    return cf ? await catalog.InstallCurseForgePack(S(a, "project"), S(a, "title"))
                              : new JsonObject { ["id"] = await catalog.InstallModrinthPack(S(a, "project"), S(a, "title")), ["blocked"] = new JsonArray() };
            {
                var got = cf ? await catalog.InstallCurseForge(S(a, "build"), S(a, "project"), kind)
                             : await catalog.InstallModrinth(S(a, "build"), S(a, "project"), kind);
                if (kind == "mod") foreach (string c in await FixVoxy(S(a, "build"))) got.Add("фикс Voxy: " + c);
                return got;
            }
            case "catalog.importPack":
                string? path = form.Invoke(() =>
                {
                    using var dlg = new OpenFileDialog { Filter = "Сборка Modrinth или CurseForge (*.mrpack;*.zip)|*.mrpack;*.zip" };
                    return dlg.ShowDialog(form) == DialogResult.OK ? dlg.FileName : null;
                });
                if (path == null) return null;
                if (path.EndsWith(".zip", StringComparison.OrdinalIgnoreCase))
                    return await catalog.InstallCurseForgeZip(path, Path.GetFileNameWithoutExtension(path));
                return new JsonObject { ["id"] = await catalog.InstallMrpack(path, Path.GetFileNameWithoutExtension(path)), ["blocked"] = new JsonArray() };
            case "builds.optimize":
                return await catalog.OptimizeBuild(S(a, "id"));
            case "builds.hdr":
                return await Hdr.Set(catalog, builds, S(a, "id"), a?["on"]?.GetValue<bool>() == true, Progress);
            case "hdr.windows":
            {
                var st = Hdr.WindowsState();
                return new JsonObject { ["supported"] = st.Supported, ["enabled"] = st.Enabled };
            }
            case "catalog.pickUp":
                // files the user downloaded by hand from curseforge.com → moved from Downloads into the build
                return catalog.PickUpDownloads(S(a, "build"), a?["files"] as JsonArray ?? new JsonArray());
            case "catalog.cfReady":
                return JsonValue.Create(catalog.HasCurseForgeKey);

            // ---- admins and bans of Starfall (signed with the Minecraft account, see AdminCenter)
            case "admin.me": return admin.Me();
            case "admin.panel":
                if (a?["fresh"]?.GetValue<bool>() == true) await admin.Sync(true);
                return admin.Panel();
            case "admin.op": return await admin.Op(S(a, "name"), a?["canOp"]?.GetValue<bool>() == true);
            case "admin.deop": return await admin.Deop(S(a, "uuid"));
            case "admin.ban": return await admin.BanPlayer(S(a, "name"), S(a, "reason"), I(a, "hours"));
            case "admin.unban": return await admin.Unban(S(a, "key"));
            case "admin.addOwner": return await admin.AddOwner(S(a, "name"));
            case "admin.retire": return await admin.Retire();

            // ---- friends & global chat + groups (free public MQTT servers — works everywhere!)
            case "friends.get": globalChat.NotifyNickOrListsChanged(); return friends.Get(globalChat);
            case "friends.request": return JsonValue.Create(friends.Request(S(a, "name"), globalChat));
            case "friends.accept": friends.Accept(S(a, "name"), globalChat); return null;
            case "friends.decline": friends.Decline(S(a, "name"), globalChat); return null;
            case "friends.remove": friends.Remove(S(a, "name"), globalChat); return null;
            case "friends.send": friends.SendDirect(S(a, "name"), S(a, "text"), globalChat); return null;
            case "friends.createGroup": return friends.CreateGroup(S(a, "name"), accounts.Current?.Name ?? "Player", globalChat);
            case "friends.joinGroup": return friends.JoinGroup(S(a, "code"), a?["name"]?.ToString(), accounts.Current?.Name ?? "Player", globalChat);
            case "friends.leaveGroup": friends.LeaveGroup(S(a, "code")); return null;
            case "friends.sendGroup": friends.SendGroup(S(a, "code"), S(a, "text"), accounts.Current?.Name ?? "Player", globalChat); return null;
            case "friends.inviteGroup": friends.InviteToGroup(S(a, "friend"), S(a, "code"), globalChat); return null;
        }
        throw new Exception("Unknown method " + method);
    }

    /// <summary>
    /// Starfall's replays are the real Replay Mod (Modrinth project "replaymod", GPL-3.0). Starfall builds for versions
    /// it exists for (Fabric 1.21.11 and 1.16.x) get it once; if the player removes it later, it is not added again.
    /// A failed download never blocks the game.
    /// </summary>
    /// <summary>Voxy wants an older Sodium than the newest one: put the right Sodium (and Iris) in place.</summary>
    private async Task<List<string>> FixVoxy(string id)
    {
        try
        {
            var info = builds.Describe(id);
            return await VoxyFix.Apply(builds.GameDir(id), info["minecraft"]?.ToString() ?? "", info["loader"]?.ToString() ?? "",
                (text, value) => form.Emit("progress", new JsonObject { ["text"] = text, ["value"] = value }));
        }
        catch { return new List<string>(); }
    }

    private async Task EnsureReplayMod(string id)
    {
        try
        {
            var info = builds.Describe(id);
            string mc = info["minecraft"]?.ToString() ?? "";
            if (info["starfall"] == null || (mc != "1.21.11" && mc != "1.16.5") || builds.GetFlag(id, "replaymod")) return;
            string mods = Path.Combine(builds.GameDir(id), "mods");
            bool present = Directory.Exists(mods) && Directory.GetFiles(mods).Any(f => Path.GetFileName(f).StartsWith("replaymod", StringComparison.OrdinalIgnoreCase));
            if (!present) await catalog.InstallModrinth(id, "replaymod", "mod");
            builds.SetFlag(id, "replaymod", true);
        }
        catch
        {
            // offline or Modrinth unavailable: try again on the next launch
        }
    }

    /// <summary>
    /// Two kinds of builds: "vanilla" (any version and loader) and "starfall" (one of the supported versions, with the
    /// right loader and the Starfall jar for that version installed).
    /// </summary>
    private async Task<string> CreateBuild(JsonNode? a)
    {
        string mc = S(a, "minecraft", "1.21.11");
        bool starfall = S(a, "type") == "starfall";
        string loader = S(a, "loader", "vanilla");
        if (starfall)
        {
            if (!Builds.StarfallVersions.Contains(mc)) throw new Exception("Starfall пока есть только для " + string.Join(", ", Builds.StarfallVersions));
            loader = mc == "1.8.9" ? "legacyfabric" : "fabric";
        }
        string id = await builds.Create(S(a, "name", starfall ? "Starfall " + mc : "Minecraft " + mc), mc, loader);
        if (!starfall) return id;
        Builds.SetInitialGameOptions(builds.GameDir(id));

        // 1.21.11 is the full client and needs Fabric API; the 1.16.5 / 1.8.9 core ports only need the loader
        if (mc == "1.21.11") await catalog.InstallModrinth(id, "P7dR8mSH", "mod");
        if (builds.InstallStarfall(id, "latest") == null)
        {
            try { await updater.Check(); } catch { /* offline: the error below explains */ }
            if (builds.InstallStarfall(id, "latest") == null)
                throw new Exception($"Сборка создана, но файла Starfall для {mc} нет — положите starfall-client-*.jar в папку обновлений");
        }
        await EnsureReplayMod(id);
        return id;
    }

    private static JsonObject ReadCustomFontJson(string path, string displayName)
    {
        string ext = Path.GetExtension(path).ToLowerInvariant();
        string mime = ext switch
        {
            ".otf" => "font/otf",
            ".woff2" => "font/woff2",
            ".woff" => "font/woff",
            _ => "font/ttf"
        };
        string b64 = Convert.ToBase64String(File.ReadAllBytes(path));
        return new JsonObject
        {
            ["name"] = displayName,
            ["dataUrl"] = $"data:{mime};base64,{b64}"
        };
    }
}
