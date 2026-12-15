using StarfallLauncher.Backend;

namespace StarfallLauncher;

internal static class Program
{
    [STAThread]
    private static void Main(string[] args)
    {
        // diagnostics: StarfallLauncher.exe --dry-run "<build id>" <out.txt>
        // resolves the build's versions and writes the java command line without downloading game files or starting it
        if (args.Length >= 3 && args[0] == "--dry-run")
        {
            File.WriteAllText(args[2], DryRun(args[1], args.Length > 3 ? args[3] : null).GetAwaiter().GetResult());
            return;
        }
        // diagnostics: StarfallLauncher.exe --prepare <loader> <minecraft> <out.txt> <empty instances dir>
        // creates a throw-away build there, installs everything it needs (loader, libraries, assets) and writes the
        // java command line — the game itself is not started
        if (args.Length >= 5 && args[0] == "--prepare")
        {
            File.WriteAllText(args[3], PrepareTest(args[1], args[2], args[4]).GetAwaiter().GetResult());
            return;
        }
        // diagnostics: StarfallLauncher.exe --optimize-test <minecraft> <loader> <out.txt> <empty instances dir>
        if (args.Length >= 5 && args[0] == "--optimize-test")
        {
            File.WriteAllText(args[3], OptimizeTest(args[1], args[2], args[4]).GetAwaiter().GetResult());
            return;
        }
        // diagnostics: StarfallLauncher.exe --ping-test <out.txt> <address>...
        if (args.Length >= 3 && args[0] == "--ping-test")
        {
            var lines = args.Skip(2).AsParallel().Select(addr =>
            {
                try
                {
                    var r = StarfallLauncher.Backend.Servers.Ping(addr).GetAwaiter().GetResult();
                    return addr + " OK " + r["online"] + "/" + r["max"] + " ping=" + r["ping"] + " ver=" + r["version"] + " icon=" + (r["favicon"] != null);
                }
                catch (Exception e) { return addr + " FAIL " + e.GetType().Name + ": " + e.Message; }
            }).ToList();
            File.WriteAllLines(args[1], lines);
            return;
        }
        // diagnostics: StarfallLauncher.exe --servers-dat-test <gameDir> <out.txt>
        if (args.Length >= 3 && args[0] == "--servers-dat-test")
        {
            bool added = StarfallLauncher.Backend.Servers.Add(args[1], "Test", "mc.hypixel.net", null);
            bool again = StarfallLauncher.Backend.Servers.Add(args[1], "Test", "mc.hypixel.net", null);
            File.WriteAllText(args[2], "added=" + added + " again=" + again + "\n" + StarfallLauncher.Backend.Servers.Saved(args[1]).ToJsonString());
            return;
        }
        // diagnostics: StarfallLauncher.exe --hdr-test <gameDir> <out.txt>  (Photon HDR download + Iris settings, Windows HDR state)
        if (args.Length >= 3 && args[0] == "--hdr-test")
        {
            var log = new System.Text.StringBuilder();
            var st = StarfallLauncher.Backend.Hdr.WindowsState();
            log.AppendLine("windows supported=" + st.Supported + " enabled=" + st.Enabled);
            StarfallLauncher.Backend.Hdr.TestShaderpack(args[1], (t, v) => { }).GetAwaiter().GetResult();
            log.AppendLine("after on: " + File.ReadAllText(Path.Combine(args[1], "config", "iris.properties")).Replace("\r\n", " | "));
            StarfallLauncher.Backend.Hdr.TestRestore(args[1]);
            log.AppendLine("after off: " + File.ReadAllText(Path.Combine(args[1], "config", "iris.properties")).Replace("\r\n", " | "));
            File.WriteAllText(args[2], log.ToString());
            return;
        }
        // diagnostics: StarfallLauncher.exe --sweep-test <gameDir> <out.txt>
        if (args.Length >= 3 && args[0] == "--sweep-test")
        {
            File.WriteAllText(args[2], string.Join("\n", StarfallLauncher.Backend.ForbiddenMods.Sweep(args[1])));
            return;
        }
        ApplicationConfiguration.Initialize();
        if (args.Length >= 1 && args[0] == "--uninstall")
        {
            Uninstaller.Run();
            return;
        }
        Application.Run(new MainForm());
    }

    private static async Task<string> OptimizeTest(string mc, string loader, string instancesDir)
    {
        try
        {
            var settings = Settings.Load();
            settings.InstancesDir = instancesDir;
            var builds = new Builds(settings);
            string id = await builds.Create("opt " + loader + " " + mc, mc, loader);
            var catalog = new Catalog(settings, builds, (_, _) => { });
            var first = await catalog.OptimizeBuild(id);
            var second = await catalog.OptimizeBuild(id);
            return "first: " + first.ToJsonString() + "\nsecond: " + second.ToJsonString() + "\nfiles: " +
                   string.Join(", ", Directory.GetFiles(Path.Combine(builds.GameDir(id), "mods")).Select(Path.GetFileName));
        }
        catch (Exception e) { return "ERROR: " + e; }
    }

    private static async Task<string> PrepareTest(string loader, string mc, string instancesDir)
    {
        var log = new System.Text.StringBuilder();
        try
        {
            var settings = Settings.Load();
            settings.InstancesDir = instancesDir;
            var builds = new Builds(settings);
            string id = await builds.Create("test " + loader + " " + mc, mc, loader);
            var engine = new GameEngine(settings, (t, p) => { lock (log) log.AppendLine($"{p:0.00} {t}"); }, (_, _) => { });
            var acc = new Account { Type = "offline", Name = "Test", Uuid = "00000000000000000000000000000000" };
            var plan = await engine.Prepare(builds.Describe(id), builds.GameDir(id), acc, download: true);
            var missing = plan.Args.SkipWhile(a => a != "-cp").Skip(1).FirstOrDefault()?.Split(';').Where(f => !File.Exists(f)).ToList() ?? new();
            return "OK " + builds.Describe(id)["loaderVersion"] + "\nmissing on classpath: " + missing.Count + "\n" + string.Join("\n", missing) +
                   "\njava: " + plan.Java + "\n\n" + string.Join("\n", plan.Args) + "\n\n" + log;
        }
        catch (Exception e)
        {
            return "ERROR: " + e + "\n\n" + log;
        }
    }

    private static async Task<string> DryRun(string id, string? instancesDir)
    {
        try
        {
            var settings = Settings.Load();
            if (instancesDir != null) settings.InstancesDir = instancesDir;
            var builds = new Builds(settings);
            var engine = new GameEngine(settings, (_, _) => { }, (_, _) => { });
            var acc = new Account { Type = "offline", Name = "DryRun", Uuid = "00000000000000000000000000000000" };
            var plan = await engine.Prepare(builds.Describe(id), builds.GameDir(id), acc, download: false);
            return "java: " + plan.Java + "\ngame dir: " + plan.GameDir + "\nnatives: " + string.Join(", ", plan.Natives.Select(n => n.Url)) +
                   "\n\n" + string.Join("\n", plan.Args);
        }
        catch (Exception e)
        {
            return "ERROR: " + e;
        }
    }
}
