using System.IO.Compression;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace StarfallLauncher.Backend;

/// <summary>
/// Mods that swap items in by themselves (auto refill, auto totem) count as cheats on servers, so Starfall does not
/// allow them: they are hidden from the catalog, refused on install and switched off before every launch.
/// </summary>
public static class ForbiddenMods
{
    /// <summary>Mod ids from fabric.mod.json / quilt.mod.json / mods.toml.</summary>
    private static readonly HashSet<string> Ids = new(StringComparer.OrdinalIgnoreCase)
    {
        "inventoryprofilesnext", "inventoryprofiles", "ipnext",
    };

    /// <summary>Names, slugs and ids: "auto totem", "autorefill", "Inventory Profiles"…</summary>
    private static readonly Regex Name = new(@"auto[\s_\-]*(totem|refill|replenish|restock)|inventory[\s_\-]*profiles",
        RegexOptions.IgnoreCase | RegexOptions.Compiled);

    public const string Message = "Этот мод запрещён в Starfall: он сам меняет предметы в руке (автозамена). На серверах это считается читом.";

    public static bool IsForbidden(string? text) => !string.IsNullOrEmpty(text) && (Ids.Contains(text) || Name.IsMatch(text));

    /// <summary>A catalog hit (title / slug / id).</summary>
    public static bool IsForbidden(JsonNode? hit) =>
        hit != null && (IsForbidden(hit["title"]?.ToString()) || IsForbidden(hit["slug"]?.ToString()) || IsForbidden(hit["id"]?.ToString()));

    /// <summary>Renames forbidden jars in &lt;gameDir&gt;/mods to *.jar.blocked; returns their file names.</summary>
    public static List<string> Sweep(string gameDir)
    {
        var blocked = new List<string>();
        string dir = Path.Combine(gameDir, "mods");
        if (!Directory.Exists(dir)) return blocked;
        foreach (string jar in Directory.GetFiles(dir, "*.jar"))
        {
            bool bad;
            try { bad = IsForbidden(Path.GetFileNameWithoutExtension(jar)) || ModIds(jar).Any(IsForbidden); }
            catch { continue; } // unreadable jar: leave it to the game
            if (!bad) continue;
            try
            {
                string target = jar + ".blocked";
                if (File.Exists(target)) File.Delete(target);
                File.Move(jar, target);
                blocked.Add(Path.GetFileName(jar));
            }
            catch { }
        }
        return blocked;
    }

    /// <summary>True if a downloaded jar is a forbidden mod.</summary>
    public static bool JarForbidden(string jar)
    {
        try { return IsForbidden(Path.GetFileNameWithoutExtension(jar)) || ModIds(jar).Any(IsForbidden); }
        catch { return false; }
    }

    private static IEnumerable<string> ModIds(string jar)
    {
        var ids = new List<string>();
        using var zip = ZipFile.OpenRead(jar);
        foreach (string meta in new[] { "fabric.mod.json", "quilt.mod.json" })
        {
            var e = zip.GetEntry(meta);
            if (e == null) continue;
            using var r = new StreamReader(e.Open());
            var json = JsonNode.Parse(r.ReadToEnd(), documentOptions: new System.Text.Json.JsonDocumentOptions { AllowTrailingCommas = true, CommentHandling = System.Text.Json.JsonCommentHandling.Skip });
            AddIf(ids, json?["id"]?.ToString());
            AddIf(ids, json?["name"]?.ToString());
            AddIf(ids, json?["quilt_loader"]?["id"]?.ToString());
        }
        foreach (string toml in new[] { "META-INF/mods.toml", "META-INF/neoforge.mods.toml" })
        {
            var e = zip.GetEntry(toml);
            if (e == null) continue;
            using var r = new StreamReader(e.Open());
            foreach (Match m in Regex.Matches(r.ReadToEnd(), @"^\s*(modId|displayName)\s*=\s*""([^""]+)""", RegexOptions.Multiline))
                ids.Add(m.Groups[2].Value);
        }
        return ids;
    }

    private static void AddIf(List<string> list, string? s)
    {
        if (!string.IsNullOrEmpty(s)) list.Add(s);
    }
}
