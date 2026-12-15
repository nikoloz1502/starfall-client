using System.IO.Compression;
using System.Runtime.InteropServices;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>
/// HDR for a build: rrtt217's HDR Mod (Modrinth, MIT) draws the game into a 16-bit scRGB window, so Windows shows it
/// in HDR with no display mode switch. Real HDR highlights need an HDR shaderpack, so Photon's HDR fork is added too.
/// Turning HDR off only disables the mod jar (no download next time) and puts the old shaderpack back.
/// </summary>
public static class Hdr
{
    public const string ModProject = "tycXenOB";          // rrtt217's HDR Mod
    private const string IrisProject = "YL57xq9U";        // Fabric, Quilt, NeoForge
    private const string OculusProject = "oculus";         // Iris for Forge (1.20.1)
    private const string PhotonCommit = "93a4ee37d05b3e18fc26bcfccefde8242de39595"; // rrtt217/photon, branch hdr-clean
    public const string PhotonFile = "Photon-HDR.zip";

    public static string[] ModJars(string mods) =>
        Directory.Exists(mods) ? Directory.GetFiles(mods, "hdr_mod-*.jar") : Array.Empty<string>();

    public static bool IsOn(string gameDir) => ModJars(Path.Combine(gameDir, "mods")).Length > 0;

    public static async Task<JsonObject> Set(Catalog catalog, Builds builds, string buildId, bool on, Action<string, double> progress)
    {
        var info = builds.Describe(buildId);
        string loader = info["loader"]?.ToString() ?? "vanilla", mc = info["minecraft"]?.ToString() ?? "?";
        if (on) await CheckSupported(catalog, mc, loader);
        string game = builds.GameDir(buildId);
        string mods = Path.Combine(game, "mods");
        Directory.CreateDirectory(mods);
        if (on)
        {
            // a previously disabled copy comes back without a download
            var disabled = Directory.GetFiles(mods, "hdr_mod-*.jar.disabled");
            if (ModJars(mods).Length > 0) { /* already on */ }
            else if (disabled.Length > 0)
            {
                // the newest disabled copy comes back without a download; Cloth Config and Architectury stay installed
                var keep = disabled.OrderByDescending(File.GetLastWriteTimeUtc).First();
                File.Move(keep, keep[..^".disabled".Length], true);
                await catalog.InstallModrinth(buildId, "9s6osm5g", "mod");
                await catalog.InstallModrinth(buildId, "lhGA9TYQ", "mod");
            }
            else
            {
                progress("HDR мод…", 0.1);
                await catalog.InstallModrinth(buildId, ModProject, "mod");
            }
            bool shaders = true;
            try
            {
                progress(loader == "forge" ? "Oculus…" : "Iris…", 0.4);
                await catalog.InstallModrinth(buildId, loader == "forge" ? OculusProject : IrisProject, "mod");
            }
            catch when (loader == "forge")
            {
                shaders = false; // HDR still works, just without the HDR shaderpack
            }
            if (shaders)
            {
                progress("Шейдер Photon HDR…", 0.6);
                await InstallPhoton(Path.Combine(game, "shaderpacks"), progress);
                UseShaderpack(game, PhotonFile);
            }
        }
        else
        {
            foreach (var f in ModJars(mods)) File.Move(f, f + ".disabled", true);
            RestoreShaderpack(game);
        }
        progress("Готово", 1);
        var state = WindowsState();
        return new JsonObject { ["on"] = IsOn(game), ["windowsSupported"] = state.Supported, ["windowsEnabled"] = state.Enabled };
    }

    /// <summary>Throws a clear message when the HDR mod has no build for this Minecraft version and loader.</summary>
    private static async Task CheckSupported(Catalog catalog, string mc, string loader)
    {
        if (loader is "vanilla" or "")
            throw new Exception("Для HDR нужна сборка с модами: Fabric, NeoForge, Forge или Quilt. В обычном Minecraft без модов HDR не включить");
        if (loader is not ("fabric" or "quilt" or "neoforge" or "forge") || !await catalog.HasModrinthVersion(ModProject, mc, loader))
        {
            string name = loader switch { "fabric" => "Fabric", "quilt" => "Quilt", "neoforge" => "NeoForge", "forge" => "Forge", "legacyfabric" => "Legacy Fabric", _ => loader };
            throw new Exception($"HDR мод пока не вышел для Minecraft {mc} на {name}. Он есть для 1.20, 1.20.1, 1.21, 1.21.1, 1.21.9, 1.21.10, 1.21.11 и 26.x, на Fabric и NeoForge (для 1.20.1 ещё на Forge)");
        }
    }

    // diagnostics only (Program --hdr-test)
    internal static async Task TestShaderpack(string game, Action<string, double> progress)
    {
        await InstallPhoton(Path.Combine(game, "shaderpacks"), progress);
        UseShaderpack(game, PhotonFile);
    }
    internal static void TestRestore(string game) => RestoreShaderpack(game);

    /// <summary>Photon HDR from GitHub, repacked so the zip holds only shaders/ and the licence (no docs, ~10× smaller).</summary>
    private static async Task InstallPhoton(string dir, Action<string, double> progress)
    {
        string target = Path.Combine(dir, PhotonFile);
        if (File.Exists(target)) return;
        Directory.CreateDirectory(dir);
        string tmp = Path.Combine(Path.GetTempPath(), "starfall-photon-" + Guid.NewGuid().ToString("N") + ".zip");
        try
        {
            await Http.Download($"https://codeload.github.com/rrtt217/photon/zip/{PhotonCommit}", tmp,
                p => progress("Шейдер Photon HDR…", 0.6 + p * 0.35));
            string part = target + ".part";
            using (var src = ZipFile.OpenRead(tmp))
            using (var dst = ZipFile.Open(part, ZipArchiveMode.Create))
            {
                int copied = 0;
                foreach (var e in src.Entries)
                {
                    int slash = e.FullName.IndexOf('/');
                    if (slash < 0 || e.Name.Length == 0) continue;
                    string rel = e.FullName[(slash + 1)..];               // drop the "photon-<commit>/" folder
                    if (!(rel.StartsWith("shaders/") || rel == "LICENSE")) continue;
                    if (rel.Contains("..")) continue;
                    var n = dst.CreateEntry(rel, CompressionLevel.Optimal);
                    using var i = e.Open();
                    using var o = n.Open();
                    await i.CopyToAsync(o);
                    copied++;
                }
                if (copied < 10) throw new Exception("Архив шейдера Photon HDR пустой или повреждён");
            }
            File.Move(part, target, true);
        }
        finally
        {
            if (File.Exists(tmp)) File.Delete(tmp);
        }
    }

    // ---------------------------------------------------------------- Iris shaderpack choice

    /// <summary>Iris keeps its settings in iris.properties; Oculus (Forge) in oculus.properties with the same keys.</summary>
    private static string IrisFile(string game)
    {
        string mods = Path.Combine(game, "mods");
        bool oculus = File.Exists(Path.Combine(game, "config", "oculus.properties"))
                      || (Directory.Exists(mods) && Directory.GetFiles(mods, "oculus*.jar").Length > 0);
        return Path.Combine(game, "config", oculus ? "oculus.properties" : "iris.properties");
    }
    private static string BackupFile(string game) => Path.Combine(game, "config", "starfall-hdr-previous.properties");

    private static Dictionary<string, string> ReadProps(string file)
    {
        var d = new Dictionary<string, string>();
        if (!File.Exists(file)) return d;
        foreach (string line in File.ReadAllLines(file))
        {
            if (line.StartsWith('#')) continue;
            int eq = line.IndexOf('=');
            if (eq > 0) d[line[..eq].Trim()] = line[(eq + 1)..].Trim();
        }
        return d;
    }

    private static void WriteProps(string file, Dictionary<string, string> d)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(file)!);
        File.WriteAllLines(file, d.Select(kv => kv.Key + "=" + kv.Value));
    }

    private static void UseShaderpack(string game, string pack)
    {
        var iris = ReadProps(IrisFile(game));
        if (!File.Exists(BackupFile(game)))
        {
            WriteProps(BackupFile(game), new Dictionary<string, string>
            {
                ["shaderPack"] = iris.GetValueOrDefault("shaderPack", ""),
                ["enableShaders"] = iris.GetValueOrDefault("enableShaders", "false"),
            });
        }
        iris["shaderPack"] = pack;
        iris["enableShaders"] = "true";
        WriteProps(IrisFile(game), iris);
    }

    private static void RestoreShaderpack(string game)
    {
        var iris = ReadProps(IrisFile(game));
        var old = ReadProps(BackupFile(game));
        if (old.Count > 0)
        {
            iris["shaderPack"] = old.GetValueOrDefault("shaderPack", "");
            iris["enableShaders"] = old.GetValueOrDefault("enableShaders", "false");
            File.Delete(BackupFile(game));
        }
        else if (iris.GetValueOrDefault("shaderPack") == PhotonFile)
        {
            iris["enableShaders"] = "false"; // an SDR picture through an HDR pack would look wrong
        }
        else return;
        WriteProps(IrisFile(game), iris);
    }

    // ---------------------------------------------------------------- Windows HDR state (read only, never toggled:
    // switching HDR in Windows always blanks the screen for a moment, so the launcher only tells the user)

    public readonly record struct State(bool Supported, bool Enabled);

    public static State WindowsState()
    {
        try
        {
            if (GetDisplayConfigBufferSizes(QDC_ONLY_ACTIVE_PATHS, out uint np, out uint nm) != 0) return default;
            var paths = new PathInfo[np];
            var modes = new ModeInfo[nm];
            if (QueryDisplayConfig(QDC_ONLY_ACTIVE_PATHS, ref np, paths, ref nm, modes, IntPtr.Zero) != 0) return default;
            bool supported = false, enabled = false;
            for (int i = 0; i < np; i++)
            {
                var a = new AdvancedColor();
                a.header.type = 9; // DISPLAYCONFIG_DEVICE_INFO_GET_ADVANCED_COLOR_INFO
                a.header.size = (uint)Marshal.SizeOf<AdvancedColor>();
                a.header.adapterId = paths[i].targetInfo.adapterId;
                a.header.id = paths[i].targetInfo.id;
                if (DisplayConfigGetDeviceInfo(ref a) != 0) continue;
                supported |= (a.value & 1) != 0;
                enabled |= (a.value & 2) != 0;
            }
            return new State(supported, enabled);
        }
        catch
        {
            return default;
        }
    }

    private const uint QDC_ONLY_ACTIVE_PATHS = 2;

    [StructLayout(LayoutKind.Sequential)] private struct Luid { public uint Low; public int High; }
    [StructLayout(LayoutKind.Sequential)] private struct PathSource { public Luid adapterId; public uint id; public uint modeInfoIdx; public uint statusFlags; }
    [StructLayout(LayoutKind.Sequential)] private struct Rational { public uint n; public uint d; }
    [StructLayout(LayoutKind.Sequential)]
    private struct PathTarget
    {
        public Luid adapterId; public uint id; public uint modeInfoIdx; public uint outputTechnology; public uint rotation;
        public uint scaling; public Rational refreshRate; public uint scanLineOrdering; public int targetAvailable; public uint statusFlags;
    }
    [StructLayout(LayoutKind.Sequential)] private struct PathInfo { public PathSource sourceInfo; public PathTarget targetInfo; public uint flags; }
    [StructLayout(LayoutKind.Sequential)]
    private struct ModeInfo { public uint infoType; public uint id; public Luid adapterId; [MarshalAs(UnmanagedType.ByValArray, SizeConst = 48)] public byte[] data; }
    [StructLayout(LayoutKind.Sequential)] private struct Header { public uint type; public uint size; public Luid adapterId; public uint id; }
    [StructLayout(LayoutKind.Sequential)] private struct AdvancedColor { public Header header; public uint value; public uint colorEncoding; public uint bitsPerColorChannel; }

    [DllImport("user32.dll")] private static extern int GetDisplayConfigBufferSizes(uint flags, out uint numPaths, out uint numModes);
    [DllImport("user32.dll")] private static extern int QueryDisplayConfig(uint flags, ref uint numPaths, [Out] PathInfo[] paths, ref uint numModes, [Out] ModeInfo[] modes, IntPtr topology);
    [DllImport("user32.dll")] private static extern int DisplayConfigGetDeviceInfo(ref AdvancedColor info);
}
