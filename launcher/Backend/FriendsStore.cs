using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace StarfallLauncher.Backend;

/// <summary>
/// Friends live in the Starfall client's config (config/starfall.json of the main build). The launcher shows them,
/// your sent requests and chat history, and can queue new requests; they are delivered by the game when you and the
/// friend are on the same server.
/// </summary>
public sealed class FriendsStore
{
    private readonly Settings settings;
    private readonly Builds builds;

    public FriendsStore(Settings settings, Builds builds)
    {
        this.settings = settings;
        this.builds = builds;
    }

    private string ConfigFile => Path.Combine(builds.GameDir(settings.MainBuild), "config", "starfall.json");

    private JsonObject Root()
    {
        try
        {
            if (File.Exists(ConfigFile)) return JsonNode.Parse(File.ReadAllText(ConfigFile))?.AsObject() ?? new JsonObject();
        }
        catch { /* unreadable: treat as empty */ }
        return new JsonObject();
    }

    private static JsonObject FriendsNode(JsonObject root)
    {
        var node = root["friends"];
        if (node is JsonObject o) return o;
        var obj = new JsonObject { ["friends"] = new JsonArray(), ["outgoing"] = new JsonArray(), ["chats"] = new JsonObject() };
        if (node is JsonArray old) foreach (var n in old) ((JsonArray)obj["friends"]!).Add(n?.ToString());
        root["friends"] = obj;
        return obj;
    }

    public JsonObject Get()
    {
        var f = FriendsNode(Root());
        return new JsonObject
        {
            ["friends"] = Clone(f["friends"]) ?? new JsonArray(),
            ["outgoing"] = Clone(f["outgoing"]) ?? new JsonArray(),
            ["chats"] = Clone(f["chats"]) ?? new JsonObject(),
            ["configFound"] = File.Exists(ConfigFile),
        };
    }

    private static JsonNode? Clone(JsonNode? n) => n == null ? null : JsonNode.Parse(n.ToJsonString());

    private void Save(JsonObject root)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(ConfigFile)!);
        File.WriteAllText(ConfigFile, root.ToJsonString(new JsonSerializerOptions { WriteIndented = true }));
    }

    /// <summary>Queues a friend request; the game sends it when the player is on the same server.</summary>
    public string Request(string name)
    {
        name = name.Trim();
        if (!Regex.IsMatch(name, "^[A-Za-z0-9_]{3,16}$")) throw new Exception("Ник: 3–16 символов, латиница, цифры и _");
        var root = Root();
        var f = FriendsNode(root);
        var friends = (JsonArray)(f["friends"] ??= new JsonArray());
        var outgoing = (JsonArray)(f["outgoing"] ??= new JsonArray());
        if (friends.Any(n => string.Equals(n?.ToString(), name, StringComparison.OrdinalIgnoreCase))) throw new Exception(name + " уже в друзьях");
        if (!outgoing.Any(n => string.Equals(n?.ToString(), name, StringComparison.OrdinalIgnoreCase))) outgoing.Add(name);
        Save(root);
        return name;
    }

    public void Remove(string name)
    {
        var root = Root();
        var f = FriendsNode(root);
        foreach (string key in new[] { "friends", "outgoing" })
        {
            if (f[key] is not JsonArray arr) continue;
            for (int i = arr.Count - 1; i >= 0; i--)
                if (string.Equals(arr[i]?.ToString(), name, StringComparison.OrdinalIgnoreCase)) arr.RemoveAt(i);
        }
        Save(root);
    }
}
