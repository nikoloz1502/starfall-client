using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace StarfallLauncher.Backend;

/// <summary>
/// Shared Friends & Group Chats store synced between the Launcher and Starfall Client (config/starfall.json).
/// Backed by always-on free MQTT servers via GlobalChatClient so you can chat anywhere — even from the Launcher!
/// </summary>
public sealed class FriendsStore
{
    private readonly Settings settings;
    private readonly Builds builds;
    private readonly object fileLock = new();
    private readonly List<string> incomingRequests = new();
    private readonly List<(string Code, string Name, string From)> groupInvites = new();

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
        catch { }
        return new JsonObject();
    }

    private static JsonObject FriendsNode(JsonObject root)
    {
        var node = root["friends"];
        if (node is JsonObject o) return o;
        var obj = new JsonObject
        {
            ["friends"] = new JsonArray(),
            ["outgoing"] = new JsonArray(),
            ["chats"] = new JsonObject(),
            ["groups"] = new JsonArray()
        };
        if (node is JsonArray old) foreach (var n in old) ((JsonArray)obj["friends"]!).Add(n?.ToString());
        root["friends"] = obj;
        return obj;
    }

    private static JsonNode? Clone(JsonNode? n) => n == null ? null : JsonNode.Parse(n.ToJsonString());

    private void Save(JsonObject root)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(ConfigFile)!);
        File.WriteAllText(ConfigFile, root.ToJsonString(new JsonSerializerOptions { WriteIndented = true }));
    }

    public List<string> FriendNames()
    {
        lock (fileLock)
        {
            var list = new List<string>();
            if (FriendsNode(Root())["friends"] is JsonArray arr)
                foreach (var n in arr) if (n?.ToString() is { Length: > 0 } s) list.Add(s);
            return list;
        }
    }

    public List<string> GroupCodes()
    {
        lock (fileLock)
        {
            var list = new List<string>();
            if (FriendsNode(Root())["groups"] is JsonArray arr)
                foreach (var g in arr) if (g?["code"]?.ToString() is { Length: > 0 } c) list.Add(c);
            return list;
        }
    }

    public JsonObject Get(GlobalChatClient? chat = null)
    {
        lock (fileLock)
        {
            var f = FriendsNode(Root());
            var inc = new JsonArray();
            foreach (var n in incomingRequests) inc.Add(n);
            var ginv = new JsonArray();
            foreach (var gi in groupInvites)
                ginv.Add(new JsonObject { ["code"] = gi.Code, ["name"] = gi.Name, ["from"] = gi.From });
            var onlineMap = new JsonObject();
            var whereMap = new JsonObject();
            if (chat != null && f["friends"] is JsonArray fa)
            {
                foreach (var n in fa)
                    if (n?.ToString() is { Length: > 0 } fn)
                    {
                        onlineMap[fn] = chat.IsOnline(fn);
                        if (chat.Where(fn) is { } w) whereMap[fn] = w;
                    }
            }
            return new JsonObject
            {
                ["friends"] = Clone(f["friends"]) ?? new JsonArray(),
                ["outgoing"] = Clone(f["outgoing"]) ?? new JsonArray(),
                ["incoming"] = inc,
                ["chats"] = Clone(f["chats"]) ?? new JsonObject(),
                ["groups"] = Clone(f["groups"]) ?? new JsonArray(),
                ["groupInvites"] = ginv,
                ["online"] = onlineMap,
                ["where"] = whereMap,
                ["connected"] = chat?.IsConnected ?? false,
                ["configFound"] = File.Exists(ConfigFile),
            };
        }
    }

    public string Request(string name, GlobalChatClient? chat = null)
    {
        name = name.Trim();
        if (!Regex.IsMatch(name, "^[A-Za-z0-9_]{3,16}$")) throw new Exception("Ник: 3–16 символов, латиница, цифры и _");
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var friends = (JsonArray)(f["friends"] ??= new JsonArray());
            var outgoing = (JsonArray)(f["outgoing"] ??= new JsonArray());
            if (friends.Any(n => string.Equals(n?.ToString(), name, StringComparison.OrdinalIgnoreCase))) throw new Exception(name + " уже в друзьях");
            if (incomingRequests.Any(n => string.Equals(n, name, StringComparison.OrdinalIgnoreCase)))
            {
                incomingRequests.RemoveAll(n => string.Equals(n, name, StringComparison.OrdinalIgnoreCase));
                friends.Add(name);
                Save(root);
                chat?.SendUser(name, "ACC", "");
                chat?.SyncSubscriptions();
                return name;
            }
            if (!outgoing.Any(n => string.Equals(n?.ToString(), name, StringComparison.OrdinalIgnoreCase))) outgoing.Add(name);
            Save(root);
        }
        chat?.SendUser(name, "REQ", "");
        return name;
    }

    public void Accept(string name, GlobalChatClient? chat = null)
    {
        lock (fileLock)
        {
            incomingRequests.RemoveAll(n => string.Equals(n, name, StringComparison.OrdinalIgnoreCase));
            var root = Root();
            var f = FriendsNode(root);
            var friends = (JsonArray)(f["friends"] ??= new JsonArray());
            RemoveFromArray(f["outgoing"] as JsonArray, name);
            if (!friends.Any(n => string.Equals(n?.ToString(), name, StringComparison.OrdinalIgnoreCase))) friends.Add(name);
            Save(root);
        }
        chat?.SendUser(name, "ACC", "");
        chat?.SyncSubscriptions();
    }

    public void Decline(string name, GlobalChatClient? chat = null)
    {
        lock (fileLock) incomingRequests.RemoveAll(n => string.Equals(n, name, StringComparison.OrdinalIgnoreCase));
        chat?.SendUser(name, "DEC", "");
    }

    public void Remove(string name, GlobalChatClient? chat = null)
    {
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            RemoveFromArray(f["friends"] as JsonArray, name);
            RemoveFromArray(f["outgoing"] as JsonArray, name);
            Save(root);
        }
        chat?.SendUser(name, "DEL", "");
    }

    public void SendDirect(string name, string text, GlobalChatClient? chat = null)
    {
        text = text.Trim();
        if (text.Length == 0) return;
        if (System.Text.Encoding.UTF8.GetByteCount(text) > 240) throw new Exception("Слишком длинное сообщение");
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var chats = (JsonObject)(f["chats"] ??= new JsonObject());
            string key = FindChatKey(chats, name);
            var arr = (JsonArray)(chats[key] ??= new JsonArray());
            arr.Add(new JsonObject { ["m"] = true, ["t"] = text, ["at"] = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() });
            while (arr.Count > 80) arr.RemoveAt(0);
            Save(root);
        }
        chat?.SendUser(name, "DM", GlobalChatClient.B64(text));
    }

    public JsonObject CreateGroup(string rawName, string me, GlobalChatClient? chat = null)
    {
        string name = string.IsNullOrWhiteSpace(rawName) ? "Чат друзей" : rawName.Trim();
        if (name.Length > 26) name = name[..26];
        const string alpha = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        var rnd = Random.Shared;
        string code = "SF-" + new string(Enumerable.Range(0, 4).Select(_ => alpha[rnd.Next(alpha.Length)]).ToArray());
        var g = new JsonObject
        {
            ["code"] = code,
            ["name"] = name,
            ["members"] = new JsonArray { me },
            ["messages"] = new JsonArray()
        };
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var groups = (JsonArray)(f["groups"] ??= new JsonArray());
            groups.Add(g);
            Save(root);
        }
        chat?.SyncSubscriptions();
        return (JsonObject)Clone(g)!;
    }

    public JsonObject JoinGroup(string rawCode, string? optionalName, string me, GlobalChatClient? chat = null)
    {
        string code = rawCode.Trim().ToUpperInvariant();
        if (!code.StartsWith("SF-") && Regex.IsMatch(code, "^[A-Z0-9]{4,8}$")) code = "SF-" + code;
        if (!Regex.IsMatch(code, "^SF-[A-Z0-9]{3,10}$")) throw new Exception("Введите код вида SF-XXXX");
        lock (fileLock)
        {
            groupInvites.RemoveAll(x => string.Equals(x.Code, code, StringComparison.OrdinalIgnoreCase));
            var root = Root();
            var f = FriendsNode(root);
            var groups = (JsonArray)(f["groups"] ??= new JsonArray());
            var existing = groups.OfType<JsonObject>().FirstOrDefault(x => string.Equals(x["code"]?.ToString(), code, StringComparison.OrdinalIgnoreCase));
            if (existing == null)
            {
                existing = new JsonObject
                {
                    ["code"] = code,
                    ["name"] = string.IsNullOrWhiteSpace(optionalName) ? ("Группа " + code) : optionalName.Trim(),
                    ["members"] = new JsonArray { me },
                    ["messages"] = new JsonArray()
                };
                groups.Add(existing);
            }
            Save(root);
            chat?.SyncSubscriptions();
            return (JsonObject)Clone(existing)!;
        }
    }

    public void LeaveGroup(string code)
    {
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            if (f["groups"] is JsonArray groups)
            {
                for (int i = groups.Count - 1; i >= 0; i--)
                    if (string.Equals(groups[i]?["code"]?.ToString(), code, StringComparison.OrdinalIgnoreCase)) groups.RemoveAt(i);
                Save(root);
            }
        }
    }

    public void SendGroup(string code, string text, string me, GlobalChatClient? chat = null)
    {
        text = text.Trim();
        if (text.Length == 0) return;
        string gName = code;
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var groups = f["groups"] as JsonArray;
            var g = groups?.OfType<JsonObject>().FirstOrDefault(x => string.Equals(x["code"]?.ToString(), code, StringComparison.OrdinalIgnoreCase));
            if (g == null) throw new Exception("Группа не найдена");
            gName = g["name"]?.ToString() ?? code;
            var msgs = (JsonArray)(g["messages"] ??= new JsonArray());
            msgs.Add(new JsonObject { ["s"] = me, ["m"] = true, ["t"] = text, ["at"] = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() });
            while (msgs.Count > 100) msgs.RemoveAt(0);
            Save(root);
        }
        chat?.SendGroupMessage(code, gName, text);
    }

    public void InviteToGroup(string friend, string code, GlobalChatClient? chat = null)
    {
        string gName = code;
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var g = (f["groups"] as JsonArray)?.OfType<JsonObject>().FirstOrDefault(x => string.Equals(x["code"]?.ToString(), code, StringComparison.OrdinalIgnoreCase));
            if (g == null) return;
            gName = g["name"]?.ToString() ?? code;
            var mems = (JsonArray)(g["members"] ??= new JsonArray());
            if (!mems.Any(x => string.Equals(x?.ToString(), friend, StringComparison.OrdinalIgnoreCase))) mems.Add(friend);
            Save(root);
        }
        chat?.SendGroupInvite(friend, code, gName);
    }

    // ---- Incoming MQTT events ----

    public bool OnIncomingRequest(string from)
    {
        lock (fileLock)
        {
            var f = FriendsNode(Root());
            if ((f["friends"] as JsonArray)?.Any(n => string.Equals(n?.ToString(), from, StringComparison.OrdinalIgnoreCase)) == true) return false;
            if (incomingRequests.Any(n => string.Equals(n, from, StringComparison.OrdinalIgnoreCase))) return false;
            incomingRequests.Add(from);
            return true;
        }
    }

    public bool OnIncomingAccept(string from)
    {
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var friends = (JsonArray)(f["friends"] ??= new JsonArray());
            RemoveFromArray(f["outgoing"] as JsonArray, from);
            if (friends.Any(n => string.Equals(n?.ToString(), from, StringComparison.OrdinalIgnoreCase))) return false;
            friends.Add(from);
            Save(root);
            return true;
        }
    }

    public bool OnIncomingDecline(string from)
    {
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            bool removed = RemoveFromArray(f["outgoing"] as JsonArray, from);
            if (removed) Save(root);
            return removed;
        }
    }

    public bool OnIncomingRemoved(string from)
    {
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            bool removed = RemoveFromArray(f["friends"] as JsonArray, from);
            if (removed) Save(root);
            return removed;
        }
    }

    public bool OnIncomingDirect(string from, string text, long ts)
    {
        if (string.IsNullOrWhiteSpace(text)) return false;
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var friends = (JsonArray)(f["friends"] ??= new JsonArray());
            if (!friends.Any(n => string.Equals(n?.ToString(), from, StringComparison.OrdinalIgnoreCase)))
            {
                if (RemoveFromArray(f["outgoing"] as JsonArray, from)) friends.Add(from);
                else return false;
            }
            var chats = (JsonObject)(f["chats"] ??= new JsonObject());
            string key = FindChatKey(chats, from);
            var arr = (JsonArray)(chats[key] ??= new JsonArray());
            // Deduplicate retained mailbox delivery
            if (arr.Count > 0 && arr[^1] is JsonObject last && last["m"]?.GetValue<bool>() == false && last["t"]?.ToString() == text && Math.Abs((last["at"]?.GetValue<long>() ?? 0) - ts) < 60000)
                return false;
            arr.Add(new JsonObject { ["m"] = false, ["t"] = text, ["at"] = ts > 0 ? ts : DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() });
            while (arr.Count > 80) arr.RemoveAt(0);
            Save(root);
            return true;
        }
    }

    public bool OnIncomingGroupMessage(string code, string gName, string from, string text)
    {
        if (string.IsNullOrWhiteSpace(text)) return false;
        lock (fileLock)
        {
            var root = Root();
            var f = FriendsNode(root);
            var g = (f["groups"] as JsonArray)?.OfType<JsonObject>().FirstOrDefault(x => string.Equals(x["code"]?.ToString(), code, StringComparison.OrdinalIgnoreCase));
            if (g == null) return false;
            if (!string.IsNullOrWhiteSpace(gName) && (g["name"]?.ToString() ?? "").StartsWith("Группа ")) g["name"] = gName;
            var mems = (JsonArray)(g["members"] ??= new JsonArray());
            if (!mems.Any(x => string.Equals(x?.ToString(), from, StringComparison.OrdinalIgnoreCase))) mems.Add(from);
            var msgs = (JsonArray)(g["messages"] ??= new JsonArray());
            msgs.Add(new JsonObject { ["s"] = from, ["m"] = false, ["t"] = text, ["at"] = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() });
            while (msgs.Count > 100) msgs.RemoveAt(0);
            Save(root);
            return true;
        }
    }

    public bool OnIncomingGroupInvite(string from, string code, string name)
    {
        lock (fileLock)
        {
            if (GroupCodes().Any(c => string.Equals(c, code, StringComparison.OrdinalIgnoreCase))) return false;
            if (groupInvites.Any(x => string.Equals(x.Code, code, StringComparison.OrdinalIgnoreCase))) return false;
            groupInvites.Add((code, name, from));
            return true;
        }
    }

    private static string FindChatKey(JsonObject chats, string name)
    {
        foreach (var kv in chats)
            if (string.Equals(kv.Key, name, StringComparison.OrdinalIgnoreCase)) return kv.Key;
        return name.ToLowerInvariant();
    }

    private static bool RemoveFromArray(JsonArray? arr, string name)
    {
        if (arr == null) return false;
        bool any = false;
        for (int i = arr.Count - 1; i >= 0; i--)
        {
            if (string.Equals(arr[i]?.ToString(), name, StringComparison.OrdinalIgnoreCase)) { arr.RemoveAt(i); any = true; }
        }
        return any;
    }
}
