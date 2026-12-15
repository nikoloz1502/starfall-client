using System.Diagnostics;
using System.Net.Sockets;
using System.Text;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>
/// Popular servers tab: live status (Server List Ping, like the multiplayer screen does), adding a server to a build's
/// servers.dat, and the address used by "Play" (the game joins it directly, without touching the server list).
/// </summary>
public static class Servers
{
    // ================================================================ status

    /// <summary>Status of host[:port]: online, max, motd, favicon (data URI), version, ping (ms). Throws if offline.</summary>
    public static async Task<JsonObject> Ping(string address)
    {
        var (host, port) = Split(address);
        Exception? last = null;
        foreach (var (h, p) in await Targets(host, port))
        {
            try { return await PingOnce(h, p, host, port); }
            catch (Exception e) { last = e; }
        }
        throw last ?? new Exception("Сервер не отвечает");
    }

    public static (string host, int port) Split(string address)
    {
        address = (address ?? "").Trim();
        int colon = address.LastIndexOf(':');
        if (colon > 0 && int.TryParse(address[(colon + 1)..], out int port)) return (address[..colon], port);
        return (address, 25565);
    }

    /// <summary>Where to connect: the SRV record (_minecraft._tcp) first if the address has no port, then the host itself.</summary>
    private static async Task<List<(string, int)>> Targets(string host, int port)
    {
        var list = new List<(string, int)>();
        if (port == 25565)
        {
            try
            {
                var srv = await Http.GetJson("https://dns.google/resolve?type=SRV&name=_minecraft._tcp." + Uri.EscapeDataString(host));
                foreach (var a in srv["Answer"]?.AsArray() ?? new JsonArray())
                {
                    // data: "priority weight port target."
                    var parts = a?["data"]?.ToString().Split(' ', StringSplitOptions.RemoveEmptyEntries);
                    if (parts is { Length: 4 } && int.TryParse(parts[2], out int p)) list.Add((parts[3].TrimEnd('.'), p));
                }
            }
            catch { }
        }
        list.Add((host, port));
        return list;
    }

    private static async Task<JsonObject> PingOnce(string host, int port, string shownHost, int shownPort)
    {
        using var cts = new CancellationTokenSource(TimeSpan.FromSeconds(5));
        using var tcp = new TcpClient { NoDelay = true };
        await tcp.ConnectAsync(host, port, cts.Token);
        var s = tcp.GetStream();

        // handshake (protocol -1 = "any"), next state 1 = status; then status request
        var hs = new List<byte>();
        VarInt(hs, 0x00);
        VarInt(hs, -1);
        Str(hs, shownHost);
        hs.Add((byte)(shownPort >> 8));
        hs.Add((byte)shownPort);
        VarInt(hs, 1);
        await Packet(s, hs, cts.Token);
        await Packet(s, new List<byte> { 0x00 }, cts.Token);

        await ReadVarInt(s, cts.Token); // packet length
        if (await ReadVarInt(s, cts.Token) != 0x00) throw new Exception("Неверный ответ сервера");
        int len = await ReadVarInt(s, cts.Token);
        var buf = new byte[len];
        await ReadFully(s, buf, cts.Token);
        var json = JsonNode.Parse(Encoding.UTF8.GetString(buf))!.AsObject();

        // ping: 0x01 with a long, the server echoes it back
        var sw = Stopwatch.StartNew();
        long ms = -1;
        try
        {
            var pp = new List<byte> { 0x01 };
            pp.AddRange(BitConverter.GetBytes(0L));
            await Packet(s, pp, cts.Token);
            await ReadVarInt(s, cts.Token);
            await ReadVarInt(s, cts.Token);
            await ReadFully(s, new byte[8], cts.Token);
            ms = sw.ElapsedMilliseconds;
        }
        catch { }

        return new JsonObject
        {
            ["online"] = json["players"]?["online"]?.GetValue<int>() ?? 0,
            ["max"] = json["players"]?["max"]?.GetValue<int>() ?? 0,
            ["motd"] = Motd(json["description"]),
            ["favicon"] = json["favicon"]?.ToString(),
            ["version"] = json["version"]?["name"]?.ToString(),
            ["ping"] = ms,
        };
    }

    /// <summary>MOTD as legacy §-formatted text (the UI colours it); chat components are flattened.</summary>
    private static string Motd(JsonNode? d)
    {
        if (d == null) return "";
        if (d is JsonValue v) return v.ToString();
        var sb = new StringBuilder();
        void Walk(JsonNode? n)
        {
            if (n == null) return;
            if (n is JsonValue jv) { sb.Append(jv.ToString()); return; }
            if (n is JsonArray arr) { foreach (var x in arr) Walk(x); return; }
            string? color = n["color"]?.ToString();
            if (color != null && Colors.TryGetValue(color, out char c)) sb.Append('§').Append(c);
            else if (color != null && color.StartsWith('#')) sb.Append("§#").Append(color[1..]);
            if (n["bold"]?.ToString() == "true") sb.Append("§l");
            sb.Append(n["text"]?.ToString() ?? "");
            foreach (var x in n["extra"]?.AsArray() ?? new JsonArray()) Walk(x);
        }
        Walk(d);
        return sb.ToString();
    }

    private static readonly Dictionary<string, char> Colors = new()
    {
        ["black"] = '0', ["dark_blue"] = '1', ["dark_green"] = '2', ["dark_aqua"] = '3', ["dark_red"] = '4', ["dark_purple"] = '5',
        ["gold"] = '6', ["gray"] = '7', ["dark_gray"] = '8', ["blue"] = '9', ["green"] = 'a', ["aqua"] = 'b', ["red"] = 'c',
        ["light_purple"] = 'd', ["yellow"] = 'e', ["white"] = 'f',
    };

    private static async Task Packet(Stream s, List<byte> body, CancellationToken ct)
    {
        var all = new List<byte>();
        VarInt(all, body.Count);
        all.AddRange(body);
        await s.WriteAsync(all.ToArray(), ct);
    }

    private static void VarInt(List<byte> b, int v)
    {
        uint u = (uint)v;
        do
        {
            byte x = (byte)(u & 0x7F);
            u >>= 7;
            if (u != 0) x |= 0x80;
            b.Add(x);
        } while (u != 0);
    }

    private static void Str(List<byte> b, string s)
    {
        var bytes = Encoding.UTF8.GetBytes(s);
        VarInt(b, bytes.Length);
        b.AddRange(bytes);
    }

    private static async Task ReadFully(Stream s, byte[] buf, CancellationToken ct)
    {
        int got = 0;
        while (got < buf.Length)
        {
            int n = await s.ReadAsync(buf.AsMemory(got), ct);
            if (n <= 0) throw new EndOfStreamException();
            got += n;
        }
    }

    private static async Task<int> ReadVarInt(Stream s, CancellationToken ct)
    {
        int value = 0, shift = 0;
        var one = new byte[1];
        while (true)
        {
            await ReadFully(s, one, ct);
            value |= (one[0] & 0x7F) << shift;
            if ((one[0] & 0x80) == 0) return value;
            shift += 7;
            if (shift > 35) throw new Exception("Неверный ответ сервера");
        }
    }

    // ================================================================ servers.dat

    /// <summary>Addresses saved in the build's server list (hidden quick-join entries are skipped).</summary>
    public static JsonArray Saved(string gameDir)
    {
        var res = new JsonArray();
        foreach (var srv in ReadList(gameDir))
            if (!(srv.TryGetValue("hidden", out var h) && h is sbyte hb && hb != 0) && srv.TryGetValue("ip", out var ip))
                res.Add(ip?.ToString());
        return res;
    }

    /// <summary>Adds a server to the build's server list (or un-hides it). False if it was already there.</summary>
    public static bool Add(string gameDir, string name, string address, string? faviconDataUri)
    {
        string file = Path.Combine(gameDir, "servers.dat");
        var root = File.Exists(file) ? Nbt.Read(File.ReadAllBytes(file)) : new Dictionary<string, object?>();
        if (root.GetValueOrDefault("servers") is not Nbt.TagList list)
        {
            list = new Nbt.TagList(10, new List<object?>());
            root["servers"] = list;
        }
        foreach (var item in list.Items)
        {
            if (item is not Dictionary<string, object?> c || !string.Equals(c.GetValueOrDefault("ip")?.ToString(), address, StringComparison.OrdinalIgnoreCase)) continue;
            bool hidden = c.GetValueOrDefault("hidden") is sbyte hb && hb != 0;
            if (!hidden) return false;
            c.Remove("hidden");
            c["name"] = name;
            Save(file, root);
            return true;
        }
        var entry = new Dictionary<string, object?> { ["name"] = name, ["ip"] = address };
        const string prefix = "data:image/png;base64,";
        if (faviconDataUri != null && faviconDataUri.StartsWith(prefix)) entry["icon"] = faviconDataUri[prefix.Length..].Replace("\n", "");
        list.Items.Add(entry);
        Save(file, root);
        return true;
    }

    private static void Save(string file, Dictionary<string, object?> root)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(file)!);
        if (File.Exists(file)) File.Copy(file, file + "_old", true); // the game keeps the same backup name
        File.WriteAllBytes(file, Nbt.Write(root));
    }

    private static IEnumerable<Dictionary<string, object?>> ReadList(string gameDir)
    {
        string file = Path.Combine(gameDir, "servers.dat");
        if (!File.Exists(file)) yield break;
        Dictionary<string, object?> root;
        try { root = Nbt.Read(File.ReadAllBytes(file)); }
        catch { yield break; }
        if (root.GetValueOrDefault("servers") is Nbt.TagList list)
            foreach (var item in list.Items)
                if (item is Dictionary<string, object?> c) yield return c;
    }
}

/// <summary>Minimal uncompressed NBT (what servers.dat uses): read and write any tag, keeping types.</summary>
public static class Nbt
{
    public sealed record TagList(byte Type, List<object?> Items);

    public static Dictionary<string, object?> Read(byte[] data)
    {
        int pos = 0;
        if (data.Length == 0 || data[pos++] != 10) throw new Exception("not NBT");
        ReadString(data, ref pos);
        return (Dictionary<string, object?>)ReadPayload(data, ref pos, 10)!;
    }

    public static byte[] Write(Dictionary<string, object?> root)
    {
        var ms = new MemoryStream();
        ms.WriteByte(10);
        WriteString(ms, "");
        WritePayload(ms, root, 10);
        return ms.ToArray();
    }

    private static object? ReadPayload(byte[] d, ref int p, byte type)
    {
        switch (type)
        {
            case 1: return (sbyte)d[p++];
            case 2: { short v = (short)(d[p] << 8 | d[p + 1]); p += 2; return v; }
            case 3: { int v = I32(d, p); p += 4; return v; }
            case 4: { long v = (long)I32(d, p) << 32 | (uint)I32(d, p + 4); p += 8; return v; }
            case 5: { float v = BitConverter.Int32BitsToSingle(I32(d, p)); p += 4; return v; }
            case 6: { double v = BitConverter.Int64BitsToDouble((long)I32(d, p) << 32 | (uint)I32(d, p + 4)); p += 8; return v; }
            case 7: { int n = I32(d, p); p += 4; var a = d[p..(p + n)]; p += n; return a; }
            case 8: return ReadString(d, ref p);
            case 9:
            {
                byte t = d[p++];
                int n = I32(d, p);
                p += 4;
                var items = new List<object?>();
                for (int i = 0; i < n; i++) items.Add(ReadPayload(d, ref p, t));
                return new TagList(t, items);
            }
            case 10:
            {
                var c = new Dictionary<string, object?>();
                while (true)
                {
                    byte t = d[p++];
                    if (t == 0) return c;
                    string name = ReadString(d, ref p);
                    c[name] = ReadPayload(d, ref p, t);
                }
            }
            case 11: { int n = I32(d, p); p += 4; var a = new int[n]; for (int i = 0; i < n; i++, p += 4) a[i] = I32(d, p); return a; }
            case 12:
            {
                int n = I32(d, p);
                p += 4;
                var a = new long[n];
                for (int i = 0; i < n; i++, p += 8) a[i] = (long)I32(d, p) << 32 | (uint)I32(d, p + 4);
                return a;
            }
            default: throw new Exception("bad NBT tag " + type);
        }
    }

    private static byte TypeOf(object? v) => v switch
    {
        sbyte or byte or bool => 1, short => 2, int => 3, long => 4, float => 5, double => 6, byte[] => 7, string => 8,
        TagList => 9, Dictionary<string, object?> => 10, int[] => 11, long[] => 12, _ => 8,
    };

    private static void WritePayload(Stream s, object? v, byte type)
    {
        switch (type)
        {
            case 1: s.WriteByte(v switch { bool b => (byte)(b ? 1 : 0), byte b => b, _ => (byte)(sbyte)v! }); break;
            case 2: { short x = (short)v!; s.WriteByte((byte)(x >> 8)); s.WriteByte((byte)x); break; }
            case 3: W32(s, (int)v!); break;
            case 4: { long x = (long)v!; W32(s, (int)(x >> 32)); W32(s, (int)x); break; }
            case 5: W32(s, BitConverter.SingleToInt32Bits((float)v!)); break;
            case 6: { long x = BitConverter.DoubleToInt64Bits((double)v!); W32(s, (int)(x >> 32)); W32(s, (int)x); break; }
            case 7: { var a = (byte[])v!; W32(s, a.Length); s.Write(a); break; }
            case 8: WriteString(s, v?.ToString() ?? ""); break;
            case 9:
            {
                var l = (TagList)v!;
                byte t = l.Items.Count == 0 ? l.Type : TypeOf(l.Items[0]);
                s.WriteByte(t);
                W32(s, l.Items.Count);
                foreach (var item in l.Items) WritePayload(s, item, t);
                break;
            }
            case 10:
            {
                foreach (var (k, x) in (Dictionary<string, object?>)v!)
                {
                    byte t = TypeOf(x);
                    s.WriteByte(t);
                    WriteString(s, k);
                    WritePayload(s, x, t);
                }
                s.WriteByte(0);
                break;
            }
            case 11: { var a = (int[])v!; W32(s, a.Length); foreach (int x in a) W32(s, x); break; }
            case 12: { var a = (long[])v!; W32(s, a.Length); foreach (long x in a) { W32(s, (int)(x >> 32)); W32(s, (int)x); } break; }
        }
    }

    private static int I32(byte[] d, int p) => d[p] << 24 | d[p + 1] << 16 | d[p + 2] << 8 | d[p + 3];

    private static void W32(Stream s, int x)
    {
        s.WriteByte((byte)(x >> 24));
        s.WriteByte((byte)(x >> 16));
        s.WriteByte((byte)(x >> 8));
        s.WriteByte((byte)x);
    }

    private static string ReadString(byte[] d, ref int p)
    {
        int n = d[p] << 8 | d[p + 1];
        p += 2;
        string s = Encoding.UTF8.GetString(d, p, n); // modified UTF-8 equals UTF-8 for normal text
        p += n;
        return s;
    }

    private static void WriteString(Stream s, string v)
    {
        var b = Encoding.UTF8.GetBytes(v);
        s.WriteByte((byte)(b.Length >> 8));
        s.WriteByte((byte)b.Length);
        s.Write(b);
    }
}
