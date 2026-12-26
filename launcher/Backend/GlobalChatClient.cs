using System.Collections.Concurrent;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;

namespace StarfallLauncher.Backend;

/// <summary>
/// Always-on global MQTT 3.1.1 chat client for Starfall Launcher!
/// Uses the exact same free public MQTT brokers & starfall/c2/... protocol as the in-game GlobalChat,
/// so you can chat with friends & groups anywhere — even from the launcher without opening Minecraft!
/// </summary>
public sealed class GlobalChatClient : IDisposable
{
    private static readonly string[] Brokers = { "broker.hivemq.com", "broker.emqx.io", "test.mosquitto.org", "mqtt.eclipseprojects.io" };
    private readonly FriendsStore store;
    private readonly Func<string> getMyNick;
    private readonly Action<string, System.Text.Json.Nodes.JsonObject> emit;

    private readonly ConcurrentQueue<(string Topic, string Payload, bool Retain)> outbox = new();
    private readonly ConcurrentQueue<string> subQueue = new();
    private readonly ConcurrentDictionary<string, byte> subscribed = new();
    private readonly ConcurrentDictionary<string, long> onlineFriends = new(StringComparer.OrdinalIgnoreCase);
    // where a friend plays, published by the Starfall client in game (1.7.1.0+): topic → (kind, address)
    private readonly ConcurrentDictionary<string, (string Kind, string Address)> friendWhere = new();
    private readonly object writeLock = new();

    private volatile bool disposed;
    private volatile bool connected;
    private volatile string activeNick = "";
    private TcpClient? tcp;
    private NetworkStream? stream;
    private readonly Thread worker;

    public bool IsConnected => connected;

    public GlobalChatClient(FriendsStore store, Func<string> getMyNick, Action<string, System.Text.Json.Nodes.JsonObject> emit)
    {
        this.store = store;
        this.getMyNick = getMyNick;
        this.emit = emit;
        worker = new Thread(Run) { IsBackground = true, Name = "Starfall Launcher GlobalChat" };
        worker.Start();
    }

    public bool IsOnline(string nick)
    {
        if (string.IsNullOrWhiteSpace(nick)) return false;
        if (string.Equals(nick, activeNick, StringComparison.OrdinalIgnoreCase)) return true;
        return onlineFriends.TryGetValue(nick, out long ts) && DateTimeOffset.UtcNow.ToUnixTimeSeconds() - ts < 180;
    }

    /// <summary>Where an online friend plays: {kind: server|single|lan|menu, address}, or null.</summary>
    public System.Text.Json.Nodes.JsonObject? Where(string nick)
    {
        if (!IsOnline(nick) || !friendWhere.TryGetValue(WhereTopic(nick), out var w)) return null;
        return new System.Text.Json.Nodes.JsonObject { ["kind"] = w.Kind, ["address"] = w.Address };
    }

    public void NotifyNickOrListsChanged()
    {
        string nick = (getMyNick() ?? "").Trim();
        if (!string.Equals(nick, activeNick, StringComparison.OrdinalIgnoreCase))
        {
            activeNick = nick;
            subscribed.Clear();
            CloseTcp();
        }
        else if (connected)
        {
            SyncSubscriptions();
        }
    }

    public void SyncSubscriptions()
    {
        if (!connected) return;
        foreach (string f in store.FriendNames()) { EnsureSub(OnlineTopic(f)); EnsureSub(WhereTopic(f)); }
        foreach (string g in store.GroupCodes()) EnsureSub(GroupTopic(g));
    }

    public void SendUser(string targetNick, string type, string data)
    {
        string me = (getMyNick() ?? "").Trim();
        if (string.IsNullOrWhiteSpace(me) || string.IsNullOrWhiteSpace(targetNick)) return;
        string payload = $"{type}|{me}|{data}";
        Enqueue(UserTopic(targetNick), payload, false);
        // Also mirror latest DM/REQ into a retained mailbox so offline friends receive it when they log in!
        if (type is "DM" or "REQ" or "ACC" or "GINV")
        {
            long ts = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
            Enqueue(MailboxTopic(targetNick, me), $"{ts}|{payload}", true);
        }
    }

    public void SendGroupMessage(string groupCode, string groupName, string text)
    {
        string me = (getMyNick() ?? "").Trim();
        if (string.IsNullOrWhiteSpace(me) || string.IsNullOrWhiteSpace(groupCode)) return;
        string payload = $"GMSG|{groupCode.ToUpperInvariant()}|{me}|{B64(groupName)}|{B64(text)}";
        Enqueue(GroupTopic(groupCode), payload, false);
    }

    public void SendGroupInvite(string targetNick, string groupCode, string groupName)
    {
        SendUser(targetNick, "GINV", $"{groupCode.ToUpperInvariant()}:{B64(groupName)}");
    }

    private void EnsureSub(string topic)
    {
        if (subscribed.TryAdd(topic, 0)) subQueue.Enqueue(topic);
    }

    private void Enqueue(string topic, string payload, bool retain)
    {
        if (outbox.Count > 128) outbox.TryDequeue(out _);
        outbox.Enqueue((topic, payload, retain));
    }

    private static string UserTopic(string nick) => "starfall/c2/u/" + Hash("u:" + nick.Trim().ToLowerInvariant());
    private static string MailboxTopic(string to, string from) => $"starfall/c2/mb/{Hash("u:" + to.Trim().ToLowerInvariant())}/{Hash("u:" + from.Trim().ToLowerInvariant())}";
    private static string MailboxWildcard(string me) => $"starfall/c2/mb/{Hash("u:" + me.Trim().ToLowerInvariant())}/+";
    private static string OnlineTopic(string nick) => "starfall/c2/on/" + Hash("on:" + nick.Trim().ToLowerInvariant());
    private static string WhereTopic(string nick) => "starfall/c2/srv/" + Hash("srv:" + nick.Trim().ToLowerInvariant());
    private static string GroupTopic(string code) => "starfall/c2/g/" + Hash("g:" + code.Trim().ToUpperInvariant());

    private static string Hash(string s)
    {
        byte[] d = SHA256.HashData(Encoding.UTF8.GetBytes("starfall-chat:" + s));
        return Convert.ToHexString(d, 0, 12).ToLowerInvariant();
    }

    public static string B64(string s) => Convert.ToBase64String(Encoding.UTF8.GetBytes(s ?? "")).TrimEnd('=').Replace('+', '-').Replace('/', '_');

    public static string Unb64(string s)
    {
        try
        {
            string b = s.Replace('-', '+').Replace('_', '/');
            int pad = (4 - b.Length % 4) % 4;
            if (pad > 0) b += new string('=', pad);
            return Encoding.UTF8.GetString(Convert.FromBase64String(b));
        }
        catch { return ""; }
    }

    private void Run()
    {
        int brokerIdx = 0;
        int backoff = 1500;
        while (!disposed)
        {
            string nick = (getMyNick() ?? "").Trim();
            activeNick = nick;
            if (nick.Length == 0)
            {
                Thread.Sleep(1500);
                continue;
            }
            string host = Brokers[brokerIdx % Brokers.Length];
            try
            {
                Session(host, nick);
                backoff = 1500;
            }
            catch
            {
                brokerIdx++;
                Thread.Sleep(backoff);
                backoff = Math.Min(25000, backoff * 2);
            }
            finally
            {
                connected = false;
                CloseTcp();
            }
        }
    }

    private void Session(string host, string nick)
    {
        var c = new TcpClient();
        var ar = c.BeginConnect(host, 1883, null, null);
        if (!ar.AsyncWaitHandle.WaitOne(6500)) { c.Close(); throw new TimeoutException(); }
        c.EndConnect(ar);
        c.ReceiveTimeout = 350;
        c.SendTimeout = 5000;
        tcp = c;
        var ns = c.GetStream();
        stream = ns;

        string myOn = OnlineTopic(nick);
        string myInbox = UserTopic(nick);
        string myMb = MailboxWildcard(nick);

        using var body = new MemoryStream();
        WriteStr(body, "MQTT");
        body.WriteByte(4);
        body.WriteByte(0x26);
        body.WriteByte(0);
        body.WriteByte(45);
        WriteStr(body, "sflc2-" + Guid.NewGuid().ToString("N")[..10]);
        WriteStr(body, myOn);
        WriteStr(body, "");
        SendPacket(0x10, body.ToArray());

        int hdr = ReadByteStrict(ns);
        int len = ReadVarInt(ns);
        byte[] ack = ReadExact(ns, len);
        if (hdr != 0x20 || ack.Length < 2 || ack[1] != 0) throw new IOException("CONNACK failed");

        connected = true;
        subscribed.Clear();
        while (subQueue.TryDequeue(out _)) { }

        int pktId = 1;
        SubscribeNow(pktId++, myInbox); subscribed.TryAdd(myInbox, 0);
        SubscribeNow(pktId++, myMb); subscribed.TryAdd(myMb, 0);
        foreach (string f in store.FriendNames())
            foreach (string t in new[] { OnlineTopic(f), WhereTopic(f) }) { SubscribeNow(pktId++, t); subscribed.TryAdd(t, 0); }
        foreach (string g in store.GroupCodes()) { string t = GroupTopic(g); SubscribeNow(pktId++, t); subscribed.TryAdd(t, 0); }

        PublishNow(myOn, $"{nick}|{DateTimeOffset.UtcNow.ToUnixTimeSeconds()}", true);
        long lastPing = Environment.TickCount64;
        long lastBeat = Environment.TickCount64;

        while (!disposed && string.Equals(nick, activeNick, StringComparison.OrdinalIgnoreCase))
        {
            while (subQueue.TryDequeue(out string? subT)) SubscribeNow(pktId++, subT);
            while (outbox.TryDequeue(out var pkt)) PublishNow(pkt.Topic, pkt.Payload, pkt.Retain);

            long now = Environment.TickCount64;
            if (now - lastPing > 22000) { SendPacket(0xC0, Array.Empty<byte>()); lastPing = now; }
            if (now - lastBeat > 55000) { PublishNow(myOn, $"{nick}|{DateTimeOffset.UtcNow.ToUnixTimeSeconds()}", true); lastBeat = now; }

            int type;
            try
            {
                int b = ns.ReadByte();
                if (b < 0) throw new IOException("EOF");
                type = b;
            }
            catch (IOException io) when (io.InnerException is SocketException se && se.SocketErrorCode == SocketError.TimedOut)
            {
                continue;
            }
            int rlen = ReadVarInt(ns);
            byte[] data = ReadExact(ns, rlen);
            if ((type & 0xF0) == 0x30) HandlePublish(type, data);
        }
        try { PublishNow(myOn, "", true); } catch { }
    }

    private void HandlePublish(int flags, byte[] data)
    {
        if (data.Length < 2) return;
        int tlen = (data[0] << 8) | data[1];
        int pos = 2 + tlen;
        if (pos > data.Length) return;
        string topic = Encoding.UTF8.GetString(data, 2, tlen);
        if (((flags >> 1) & 3) > 0) pos += 2;
        if (pos > data.Length) return;
        string msg = Encoding.UTF8.GetString(data, pos, data.Length - pos);

        if (topic.StartsWith("starfall/c2/srv/", StringComparison.Ordinal))
        {
            string[] w = msg.Split('|', 4);
            if (w.Length == 4 && w[2] is "server" or "single" or "lan" or "menu" && (w[2] != "server" || System.Text.RegularExpressions.Regex.IsMatch(w[3], "^[a-z0-9._:-]{1,80}$")))
                friendWhere[topic] = (w[2], w[2] == "server" ? w[3] : "");
            else friendWhere.TryRemove(topic, out _);
            emit("chat", new System.Text.Json.Nodes.JsonObject { ["kind"] = "presence" });
            return;
        }

        if (topic.StartsWith("starfall/c2/on/", StringComparison.Ordinal))
        {
            int bar = msg.IndexOf('|');
            if (bar > 0 && long.TryParse(msg[(bar + 1)..], out long ts))
            {
                onlineFriends[msg[..bar]] = ts;
                emit("chat", new System.Text.Json.Nodes.JsonObject { ["kind"] = "presence" });
            }
            return;
        }

        if (topic.StartsWith("starfall/c2/mb/", StringComparison.Ordinal))
        {
            if (string.IsNullOrEmpty(msg)) return;
            int bar = msg.IndexOf('|');
            if (bar <= 0) return;
            long ts = long.TryParse(msg[..bar], out long parsed) ? parsed : 0;
            // Ignore stale mailbox items older than 7 days
            if (ts > 0 && DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() - ts > 7L * 86400_000L) return;
            HandleUserPayload(msg[(bar + 1)..], ts);
            return;
        }

        if (topic.StartsWith("starfall/c2/u/", StringComparison.Ordinal))
        {
            HandleUserPayload(msg, DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
            return;
        }

        if (topic.StartsWith("starfall/c2/g/", StringComparison.Ordinal))
        {
            string[] p = msg.Split('|', 5);
            if (p.Length < 5 || p[0] != "GMSG") return;
            string code = p[1], from = p[2], gName = Unb64(p[3]), text = Unb64(p[4]);
            if (string.Equals(from, activeNick, StringComparison.OrdinalIgnoreCase)) return;
            if (store.OnIncomingGroupMessage(code, gName, from, text))
                emit("chat", new System.Text.Json.Nodes.JsonObject { ["kind"] = "group", ["code"] = code, ["from"] = from, ["text"] = text });
        }
    }

    private void HandleUserPayload(string msg, long ts)
    {
        string[] p = msg.Split('|', 3);
        if (p.Length < 3) return;
        string kind = p[0], from = p[1], body = p[2];
        if (string.Equals(from, activeNick, StringComparison.OrdinalIgnoreCase)) return;

        bool changed = kind switch
        {
            "REQ" => store.OnIncomingRequest(from),
            "ACC" => store.OnIncomingAccept(from),
            "DEC" => store.OnIncomingDecline(from),
            "DEL" => store.OnIncomingRemoved(from),
            "DM" => store.OnIncomingDirect(from, Unb64(body), ts),
            "GINV" => HandleGroupInvite(from, body),
            _ => false
        };
        if (changed)
        {
            if (kind == "ACC") { EnsureSub(OnlineTopic(from)); EnsureSub(WhereTopic(from)); }
            emit("chat", new System.Text.Json.Nodes.JsonObject { ["kind"] = kind, ["from"] = from });
        }
    }

    private bool HandleGroupInvite(string from, string body)
    {
        int col = body.IndexOf(':');
        string code = (col > 0 ? body[..col] : body).Trim().ToUpperInvariant();
        string name = col > 0 ? Unb64(body[(col + 1)..]) : code;
        return store.OnIncomingGroupInvite(from, code, string.IsNullOrWhiteSpace(name) ? code : name);
    }

    private void SubscribeNow(int pktId, string topic)
    {
        using var b = new MemoryStream();
        b.WriteByte((byte)((pktId >> 8) & 0xFF));
        b.WriteByte((byte)(pktId & 0xFF));
        WriteStr(b, topic);
        b.WriteByte(0);
        SendPacket(0x82, b.ToArray());
    }

    private void PublishNow(string topic, string payload, bool retain)
    {
        using var b = new MemoryStream();
        WriteStr(b, topic);
        byte[] bytes = Encoding.UTF8.GetBytes(payload);
        b.Write(bytes, 0, bytes.Length);
        SendPacket(retain ? 0x31 : 0x30, b.ToArray());
    }

    private void SendPacket(int header, byte[] body)
    {
        var ns = stream;
        if (ns == null) return;
        lock (writeLock)
        {
            ns.WriteByte((byte)header);
            int n = body.Length;
            do
            {
                int b = n & 0x7F;
                n >>= 7;
                if (n > 0) b |= 0x80;
                ns.WriteByte((byte)b);
            } while (n > 0);
            if (body.Length > 0) ns.Write(body, 0, body.Length);
            ns.Flush();
        }
    }

    private static void WriteStr(MemoryStream b, string s)
    {
        byte[] bytes = Encoding.UTF8.GetBytes(s);
        b.WriteByte((byte)((bytes.Length >> 8) & 0xFF));
        b.WriteByte((byte)(bytes.Length & 0xFF));
        b.Write(bytes, 0, bytes.Length);
    }

    private static int ReadByteStrict(Stream s)
    {
        int b = s.ReadByte();
        if (b < 0) throw new IOException("EOF");
        return b;
    }

    private static int ReadVarInt(Stream s)
    {
        int v = 0, shift = 0, b;
        do
        {
            b = ReadByteStrict(s);
            v |= (b & 0x7F) << shift;
            shift += 7;
        } while ((b & 0x80) != 0);
        return v;
    }

    private static byte[] ReadExact(Stream s, int len)
    {
        byte[] buf = new byte[len];
        int off = 0;
        while (off < len)
        {
            int n = s.Read(buf, off, len - off);
            if (n <= 0) throw new IOException("EOF");
            off += n;
        }
        return buf;
    }

    private void CloseTcp()
    {
        var c = tcp;
        tcp = null;
        stream = null;
        if (c != null) try { c.Close(); } catch { }
    }

    public void Dispose()
    {
        disposed = true;
        CloseTcp();
    }
}
