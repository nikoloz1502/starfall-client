using System.IO.Compression;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>
/// Built-in fix for Voxy + Sodium. Voxy only accepts a few exact Sodium versions (0.2.16 wants 0.8.4 to 0.8.12),
/// while a build normally gets the newest Sodium, so Fabric refuses to start. When a build has Voxy, this swaps
/// Sodium for the newest one Voxy accepts and, if that Sodium rejects the installed Iris, picks an Iris it accepts.
/// The replaced jars are kept as .disabled, so nothing is lost.
/// </summary>
public static class VoxyFix
{
    private const string Modrinth = "https://api.modrinth.com/v2";

    private sealed record Mod(string File, string Id, string Version, JsonObject? Depends, JsonObject? Breaks);

    /// <summary>Returns what was changed (empty when nothing was needed). Never throws.</summary>
    public static async Task<List<string>> Apply(string gameDir, string mc, string loader, Action<string, double> progress)
    {
        var changes = new List<string>();
        try
        {
            if (loader != "fabric" && loader != "quilt") return changes;
            string dir = Path.Combine(gameDir, "mods");
            if (!Directory.Exists(dir)) return changes;
            var mods = Read(dir);
            var voxy = mods.FirstOrDefault(m => m.Id == "voxy");
            if (voxy == null) return changes;
            var need = voxy.Depends?["sodium"];
            if (need == null) return changes;
            var sodium = mods.FirstOrDefault(m => m.Id == "sodium");
            if (sodium != null && Satisfies(sodium.Version, need)) return changes;

            // newest Sodium for this Minecraft version that Voxy accepts; releases before betas
            string url = $"{Modrinth}/project/sodium/version?loaders={Uri.EscapeDataString("[\"fabric\"]")}&game_versions={Uri.EscapeDataString($"[\"{mc}\"]")}";
            var list = (await Http.GetJson(url)).AsArray();
            JsonNode? pick = null;
            foreach (var pass in new[] { "release", null })
            {
                pick = list.FirstOrDefault(v => (pass == null || v?["version_type"]?.ToString() == pass) && Satisfies(SodiumNumber(v?["version_number"]?.ToString()), need));
                if (pick != null) break;
            }
            if (pick == null) return changes;
            string? got = await Download(pick, dir, progress);
            if (got == null) return changes;
            if (sodium != null) Disable(sodium.File);
            changes.Add("Sodium " + SodiumNumber(pick["version_number"]?.ToString()));

            // the chosen Sodium may refuse the installed Iris (e.g. Sodium 0.8.12 breaks Iris 1.10.6 and older)
            var fresh = ReadJar(got);
            var iris = mods.FirstOrDefault(m => m.Id == "iris");
            if (fresh?.Breaks?["iris"] is JsonNode irisBreak && iris != null && Satisfies(iris.Version, irisBreak))
            {
                string iurl = $"{Modrinth}/project/iris/version?loaders={Uri.EscapeDataString("[\"fabric\"]")}&game_versions={Uri.EscapeDataString($"[\"{mc}\"]")}";
                int tries = 0;
                foreach (var v in (await Http.GetJson(iurl)).AsArray())
                {
                    if (v?["version_type"]?.ToString() != "release" || tries++ >= 3) continue;
                    string? ifile = await Download(v, dir, progress);
                    if (ifile == null) continue;
                    var im = ReadJar(ifile);
                    bool fine = im != null && !Satisfies(im.Version, irisBreak) && (im.Depends?["sodium"] is not JsonNode d || Satisfies(fresh.Version, d));
                    if (!fine)
                    {
                        if (!Path.GetFileName(ifile).Equals(Path.GetFileName(iris.File), StringComparison.OrdinalIgnoreCase)) Disable(ifile);
                        continue;
                    }
                    Disable(iris.File);
                    changes.Add("Iris " + im!.Version.Split('+')[0]);
                    break;
                }
            }
        }
        catch
        {
            // offline or Modrinth is down: the game starts as before, the fix runs again next time
        }
        return changes;
    }

    private static async Task<string?> Download(JsonNode version, string dir, Action<string, double> progress)
    {
        var files = version["files"]?.AsArray();
        var file = files?.FirstOrDefault(f => f?["primary"]?.GetValue<bool>() == true) ?? files?.FirstOrDefault();
        string? name = file?["filename"]?.ToString(), link = file?["url"]?.ToString();
        if (name == null || link == null) return null;
        string target = Path.Combine(dir, Path.GetFileName(name));
        if (File.Exists(target)) return target;
        if (File.Exists(target + ".disabled")) { File.Move(target + ".disabled", target); return target; }
        progress("Фикс Voxy: " + name, 0);
        await Http.Download(link, target, p => progress("Фикс Voxy: " + name, p));
        return target;
    }

    private static void Disable(string file)
    {
        if (!File.Exists(file)) return;
        string to = file + ".disabled";
        if (File.Exists(to)) File.Delete(to);
        File.Move(file, to);
    }

    private static List<Mod> Read(string dir) =>
        Directory.GetFiles(dir, "*.jar").Select(ReadJar).Where(m => m != null).Select(m => m!).ToList();

    private static Mod? ReadJar(string file)
    {
        try
        {
            using var zip = ZipFile.OpenRead(file);
            var entry = zip.GetEntry("fabric.mod.json");
            if (entry == null) return null;
            using var r = new StreamReader(entry.Open());
            var j = JsonNode.Parse(r.ReadToEnd())?.AsObject();
            if (j?["id"] == null) return null;
            return new Mod(file, j["id"]!.ToString(), j["version"]?.ToString() ?? "", j["depends"] as JsonObject, j["breaks"] as JsonObject);
        }
        catch { return null; }
    }

    /// <summary>"mc1.21.11-0.8.12-fabric" → "0.8.12"; "mc1.21.11-0.8.15-beta.2-fabric" → "0.8.15-beta.2".</summary>
    private static string SodiumNumber(string? s)
    {
        if (string.IsNullOrEmpty(s)) return "";
        var m = System.Text.RegularExpressions.Regex.Match(s, @"(?:^|-)(\d+\.\d+\.\d+(?:-(?:alpha|beta|rc)[.\d]*)?)(?:-|\+|$)");
        return m.Success ? m.Groups[1].Value : s;
    }

    /// <summary>Fabric version predicate: a string or an array (any of). Within a string, space separated parts must all hold.</summary>
    public static bool Satisfies(string version, JsonNode need)
    {
        if (need is JsonArray arr) return arr.Any(n => n != null && Satisfies(version, n));
        string s = need.ToString().Trim();
        if (s.Length == 0 || s == "*") return true;
        return s.Split(' ', StringSplitOptions.RemoveEmptyEntries).All(p => One(version, p));
    }

    private static bool One(string version, string p)
    {
        string op = p.StartsWith(">=") || p.StartsWith("<=") ? p[..2] : p[0] is '>' or '<' or '=' or '~' or '^' ? p[..1] : "";
        string v = p[op.Length..];
        if (v.Contains('x') || v.Contains('X') || v.Contains('*'))
        {
            // 0.8.x: same leading numbers
            var head = v.Split('.').TakeWhile(x => x != "x" && x != "X" && x != "*").ToArray();
            var mine = Core(version).Split('.');
            return head.Select((h, i) => i < mine.Length && h == mine[i]).All(b => b);
        }
        int c = Compare(version, v);
        return op switch
        {
            ">=" => c >= 0, "<=" => c <= 0, ">" => c > 0, "<" => c < 0,
            "~" => c >= 0 && Same(version, v, 2), "^" => c >= 0 && Same(version, v, 1),
            _ => c == 0,
        };
    }

    private static string Core(string v) => v.Split('+')[0].Split('-')[0];

    private static bool Same(string a, string b, int parts)
    {
        var x = Core(a).Split('.'); var y = Core(b).Split('.');
        for (int i = 0; i < parts && i < y.Length; i++) if (i >= x.Length || x[i] != y[i]) return false;
        return true;
    }

    /// <summary>Semantic version compare; build metadata (+...) is ignored, a pre-release sorts before the release.</summary>
    public static int Compare(string a, string b)
    {
        string A = a.Split('+')[0], B = b.Split('+')[0];
        string[] an = A.Split('-', 2), bn = B.Split('-', 2);
        var x = an[0].Split('.'); var y = bn[0].Split('.');
        for (int i = 0; i < Math.Max(x.Length, y.Length); i++)
        {
            string p = i < x.Length ? x[i] : "0", q = i < y.Length ? y[i] : "0";
            int c = long.TryParse(p, out long pi) && long.TryParse(q, out long qi) ? pi.CompareTo(qi) : string.CompareOrdinal(p, q);
            if (c != 0) return Math.Sign(c);
        }
        bool ap = an.Length > 1, bp = bn.Length > 1;
        if (ap != bp) return ap ? -1 : 1;
        return ap ? Math.Sign(string.CompareOrdinal(an[1], bn[1])) : 0;
    }
}
