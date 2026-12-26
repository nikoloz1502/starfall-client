using System.Collections.Concurrent;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>
/// Admins and bans of Starfall Launcher without a server of our own. Every admin keeps one signed document
/// ("I gave admin to…", "I banned…") as a retained message on the same free public MQTT brokers the chat uses.
///
/// Anyone can write to those brokers, so nothing is trusted by name: a document counts only when it is signed with
/// the player key that Mojang issues for a paid account, and Mojang's own signature ties that key to the UUID.
/// The root of trust is <see cref="OwnerUuid"/>; everybody else is an admin only through a signed chain from the owner.
///
/// This gives rights inside Starfall only. It never gives operator rights or any access on Minecraft servers.
/// </summary>
public sealed class AdminCenter
{
    public const string OwnerUuid = "b6cfe44a8b7a4f3dbcea64374cee909d";
    public const string OwnerName = "nikoloz1502";

    public sealed class Options
    {
        public string Owner = OwnerUuid;
        public string OwnerNick = OwnerName;
        public string[] Brokers = { "broker.hivemq.com:1883", "broker.emqx.io:1883", "test.mosquitto.org:1883", "mqtt.eclipseprojects.io:1883" };
        public string Prefix = "starfall/adm1";
        public string Dir = Settings.Dir;
        public Func<Task<List<byte[]>>> MojangKeys = FetchMojangKeys;
        public Func<Account, Task<Signer>> Certificate = FetchCertificate;
        public Func<string, Task<(string Uuid, string Name)?>> Lookup = LookupPlayer;
        public int QuietMs = 1500;
        public int MaxMs = 9000;
        public int GraceMs = 1500;
    }

    /// <summary>A player's signing key plus Mojang's signature that it belongs to this UUID.</summary>
    public sealed record Signer(string Uuid, RSA Key, byte[] PublicKey, long ExpiresAt, byte[] MojangSignature);

    private sealed record Doc(string Author, long Time, JsonObject Data, string Raw);
    private sealed record Admin(string Uuid, string Name, bool CanOp, string By);
    private sealed record Ban(string Key, string Name, string? Uuid, string Reason, long Until, long Time, string By);

    private readonly Options opt;
    private readonly Accounts accounts;
    private readonly Func<bool> countMe;
    private readonly Action<string, JsonObject> emit;
    private readonly SemaphoreSlim gate = new(1, 1);
    private readonly object state = new();
    private readonly Dictionary<string, Doc> docs = new();
    private readonly Dictionary<string, long> installs = new();
    private Dictionary<string, Admin> admins = new();
    private Dictionary<string, Ban> bans = new();
    private List<byte[]> mojangKeys = new();
    private Signer? signer;
    private long syncedAt;
    private string lastShown = "";

    private string CachePath => Path.Combine(opt.Dir, "admin-cache.json");
    private string IdPath => Path.Combine(opt.Dir, "install-id.txt");
    private string DocTopic(string uuid) => $"{opt.Prefix}/d/{uuid}";
    private static long NowMs => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

    public AdminCenter(Accounts accounts, Func<bool> countMe, Action<string, JsonObject> emit, Options? options = null)
    {
        this.accounts = accounts;
        this.countMe = countMe;
        this.emit = emit;
        opt = options ?? new Options();
        LoadCache();
    }

    public void Start() => _ = Task.Run(async () =>
    {
        while (true)
        {
            try { await Sync(false); } catch { /* offline: the last known signed state stays in force */ }
            await Task.Delay(TimeSpan.FromMinutes(4));
        }
    });

    // ================================================================ who may do what

    public bool IsOwner(Account? a) => a is { Type: "msa" } && a.Uuid == opt.Owner;

    private Admin? AdminOf(Account? a)
    {
        if (a is not { Type: "msa" }) return null;
        lock (state) return admins.GetValueOrDefault(a.Uuid);
    }

    /// <summary>The ban in force for this account, or null. Licensed players match by UUID, the others by nickname.</summary>
    private Ban? BanOf(Account? a)
    {
        if (a == null) return null;
        lock (state)
            return bans.Values.FirstOrDefault(b => (b.Until == 0 || b.Until > NowMs)
                && (a.Type == "msa" ? b.Uuid == a.Uuid : b.Key == a.Name.ToLowerInvariant()));
    }

    public bool IsBanned => BanOf(accounts.Current) != null;

    public void ThrowIfBanned()
    {
        if (BanOf(accounts.Current) is { } b) throw new Exception($"BANNED|{b.Until}|{b.Reason}");
    }

    /// <summary>What the interface may show for the selected account.</summary>
    public JsonObject Me()
    {
        var a = accounts.Current;
        var ban = BanOf(a);
        bool owner = IsOwner(a);
        var admin = AdminOf(a);
        return new JsonObject
        {
            ["role"] = owner ? "owner" : admin != null ? "admin" : null,
            ["canOp"] = owner || admin?.CanOp == true,
            ["ban"] = ban == null ? null : new JsonObject { ["until"] = ban.Until, ["reason"] = ban.Reason },
        };
    }

    public JsonObject Panel()
    {
        var o = Me();
        if (o["role"] == null) throw new Exception("Это доступно только админам Starfall");
        string me = accounts.Current!.Uuid;
        bool owner = me == opt.Owner;
        lock (state)
        {
            var list = new JsonArray { new JsonObject { ["uuid"] = opt.Owner, ["name"] = opt.OwnerNick, ["owner"] = true } };
            foreach (var a in admins.Values.OrderBy(x => x.Name, StringComparer.OrdinalIgnoreCase))
                list.Add(new JsonObject { ["uuid"] = a.Uuid, ["name"] = a.Name, ["canOp"] = a.CanOp, ["by"] = NameOf(a.By), ["mine"] = owner || a.By == me });
            var banned = new JsonArray();
            foreach (var b in bans.Values.Where(b => b.Until == 0 || b.Until > NowMs).OrderByDescending(b => b.Time))
                banned.Add(new JsonObject { ["key"] = b.Key, ["name"] = b.Name, ["reason"] = b.Reason, ["until"] = b.Until, ["by"] = NameOf(b.By), ["mine"] = owner || b.By != opt.Owner });
            long now = NowMs / 1000;
            o["admins"] = list;
            o["bans"] = banned;
            o["total"] = installs.Count;
            o["online"] = installs.Values.Count(t => now - t < 600);
            o["synced"] = syncedAt;
        }
        return o;
    }

    private string NameOf(string uuid) => uuid == opt.Owner ? opt.OwnerNick : admins.GetValueOrDefault(uuid)?.Name ?? "?";

    // ================================================================ actions

    public async Task<JsonObject> Op(string name, bool canOp)
    {
        var player = await opt.Lookup(CheckNick(name)) ?? throw new Exception("Лицензионного аккаунта с таким ником нет. Опку можно выдать только на лицензию");
        return await Change((me, data) =>
        {
            if (!(me == opt.Owner || admins.GetValueOrDefault(me)?.CanOp == true)) throw new Exception("Выдавать опку тебе не разрешено");
            if (player.Uuid == opt.Owner) throw new Exception("Это владелец Starfall");
            if (me != opt.Owner && Section(docs.GetValueOrDefault(opt.Owner)?.Data, "ops").ContainsKey(player.Uuid))
                throw new Exception("Этим игроком управляет только владелец");
            Section(data, "ops")[player.Uuid] = new JsonObject { ["n"] = player.Name, ["on"] = true, ["op"] = canOp && me == opt.Owner };
        });
    }

    public Task<JsonObject> Deop(string uuid) => Change((me, data) =>
    {
        var target = admins.GetValueOrDefault(uuid) ?? throw new Exception("Этот игрок уже не админ");
        if (me != opt.Owner && target.By != me) throw new Exception("Забрать опку может только тот, кто её выдал, или владелец");
        // the bans this admin made (and those of admins they appointed) stay in force: the owner takes them over
        if (me == opt.Owner)
            foreach (var b in bans.Values.Where(b => b.By == uuid || admins.GetValueOrDefault(b.By)?.By == uuid))
                Section(data, "bans")[b.Key] = BanJson(b.Name, b.Uuid, b.Reason, b.Until, b.Time);
        Section(data, "ops")[uuid] = new JsonObject { ["n"] = target.Name, ["on"] = false };
    });

    public async Task<JsonObject> BanPlayer(string name, string reason, int hours)
    {
        name = CheckNick(name);
        reason = reason.Trim();
        if (reason.Length > 120) reason = reason[..120];
        var player = await opt.Lookup(name);
        return await Change((me, data) =>
        {
            string key = name.ToLowerInvariant();
            if (player?.Uuid == opt.Owner || key == opt.OwnerNick.ToLowerInvariant()) throw new Exception("Владельца забанить нельзя");
            if (player != null && player.Value.Uuid == me) throw new Exception("Себя забанить нельзя");
            if (player != null && admins.ContainsKey(player.Value.Uuid)) throw new Exception("Это админ. Сначала забери у него опку");
            if (me != opt.Owner && bans.GetValueOrDefault(key)?.By == opt.Owner) throw new Exception("Этот бан выдал владелец, менять его может только он");
            Section(data, "bans")[key] = BanJson(player?.Name ?? name, player?.Uuid, reason, hours <= 0 ? 0 : NowMs + hours * 3600_000L, NowMs);
        });
    }

    public Task<JsonObject> Unban(string key) => Change((me, data) =>
    {
        var b = bans.GetValueOrDefault(key) ?? throw new Exception("Этот игрок уже не в бане");
        if (me != opt.Owner && b.By == opt.Owner) throw new Exception("Этот бан выдал владелец, снять его может только он");
        Section(data, "bans")[key] = new JsonObject { ["n"] = b.Name, ["on"] = false, ["t"] = Math.Max(NowMs, b.Time + 1) };
    });

    private static JsonObject BanJson(string name, string? uuid, string reason, long until, long time) =>
        new() { ["n"] = name, ["u"] = uuid, ["r"] = reason, ["until"] = until, ["on"] = true, ["t"] = time };

    private static string CheckNick(string name)
    {
        name = name.Trim();
        if (!System.Text.RegularExpressions.Regex.IsMatch(name, "^[A-Za-z0-9_]{1,16}$")) throw new Exception("Ник: латиница, цифры и _, до 16 символов");
        return name;
    }

    /// <summary>Reads the newest state, applies one change to my own document, signs it and sends it to every broker.</summary>
    private async Task<JsonObject> Change(Action<string, JsonObject> edit)
    {
        await gate.WaitAsync();
        try
        {
            var acc = accounts.Current ?? throw new Exception("NO_ACCOUNT");
            if (!IsOwner(acc) && AdminOf(acc) == null) throw new Exception("Это доступно только админам Starfall");
            acc = await accounts.Ready(acc);
            await Exchange(false);
            // the read above may have just told us that this account is no longer an admin
            if (!IsOwner(acc) && AdminOf(acc) == null) throw new Exception("Это доступно только админам Starfall");
            if (signer == null || signer.Uuid != acc.Uuid || signer.ExpiresAt < NowMs + 600_000) signer = await opt.Certificate(acc);

            string raw;
            lock (state)
            {
                var mine = docs.GetValueOrDefault(acc.Uuid);
                var data = mine == null ? new JsonObject() : JsonNode.Parse(mine.Data.ToJsonString())!.AsObject();
                edit(acc.Uuid, data);
                data["t"] = Math.Max(NowMs, (mine?.Time ?? 0) + 1);
                data["n"] = acc.Name;
                raw = Sign(signer, data.ToJsonString());
            }
            var doc = Verify(acc.Uuid, raw) ?? throw new Exception("Mojang не подтвердил подпись этого аккаунта. Войди в Microsoft заново");
            bool sent = await AnyBroker(opt.Brokers.Select(b => Send(b, DocTopic(acc.Uuid), raw)));
            if (!sent) throw new Exception("Не получилось отправить: нет связи с сетью чата. Ничего не изменилось");
            lock (state) { docs[acc.Uuid] = doc; Resolve(); }
            SaveCache();
            Announce();
            return Panel();
        }
        finally { gate.Release(); }
    }

    // ================================================================ signatures

    private const string SignPrefix = "starfall-admin-v1:";

    private static string Sign(Signer s, string data) => new JsonObject
    {
        ["d"] = data,
        ["k"] = Convert.ToBase64String(s.PublicKey),
        ["e"] = s.ExpiresAt,
        ["c"] = Convert.ToBase64String(s.MojangSignature),
        ["s"] = Convert.ToBase64String(s.Key.SignData(Encoding.UTF8.GetBytes(SignPrefix + data), HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1)),
    }.ToJsonString();

    /// <summary>What Mojang signs for a player key: UUID, expiry time and the key itself, all big-endian.</summary>
    public static byte[] CertificateBytes(string uuid, long expiresAt, byte[] publicKey)
    {
        var head = new byte[24];
        Convert.FromHexString(uuid).CopyTo(head, 0);
        System.Buffers.Binary.BinaryPrimitives.WriteInt64BigEndian(head.AsSpan(16), expiresAt);
        return head.Concat(publicKey).ToArray();
    }

    private Doc? Verify(string author, string raw)
    {
        try
        {
            if (raw.Length is 0 or > 400_000) return null;
            var o = JsonNode.Parse(raw)!;
            string d = o["d"]!.GetValue<string>();
            byte[] key = Convert.FromBase64String(o["k"]!.GetValue<string>());
            long expires = o["e"]!.GetValue<long>();
            byte[] cert = Convert.FromBase64String(o["c"]!.GetValue<string>());
            byte[] signed = CertificateBytes(author, expires, key);
            List<byte[]> trusted;
            lock (state) trusted = mojangKeys;
            bool mojang = trusted.Any(k =>
            {
                using var rsa = RSA.Create();
                rsa.ImportSubjectPublicKeyInfo(k, out _);
                return rsa.VerifyData(signed, cert, HashAlgorithmName.SHA1, RSASignaturePadding.Pkcs1);
            });
            if (!mojang) return null;
            using var player = RSA.Create();
            player.ImportSubjectPublicKeyInfo(key, out _);
            if (!player.VerifyData(Encoding.UTF8.GetBytes(SignPrefix + d), Convert.FromBase64String(o["s"]!.GetValue<string>()), HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1)) return null;
            var data = JsonNode.Parse(d)!.AsObject();
            long time = data["t"]!.GetValue<long>();
            return time > expires ? null : new Doc(author, time, data, raw);
        }
        catch { return null; }
    }

    private static async Task<List<byte[]>> FetchMojangKeys()
    {
        var json = await Http.GetJson("https://api.minecraftservices.com/publickeys");
        return json["playerCertificateKeys"]!.AsArray().Select(k => Convert.FromBase64String(k!["publicKey"]!.ToString())).ToList();
    }

    private static async Task<Signer> FetchCertificate(Account acc)
    {
        var json = await Http.PostJson("https://api.minecraftservices.com/player/certificates", new JsonObject(), new() { ["Authorization"] = "Bearer " + acc.McToken });
        // the PEM headers say "RSA PRIVATE KEY", but inside is PKCS#8 / SubjectPublicKeyInfo, so the labels are ignored
        static byte[] Pem(JsonNode n) => Convert.FromBase64String(string.Concat(n.ToString().Split('\n').Where(l => !l.StartsWith("-----")).Select(l => l.Trim())));
        var key = RSA.Create();
        key.ImportPkcs8PrivateKey(Pem(json["keyPair"]!["privateKey"]!), out _);
        long expires = DateTimeOffset.Parse(json["expiresAt"]!.ToString(), System.Globalization.CultureInfo.InvariantCulture).ToUnixTimeMilliseconds();
        return new Signer(acc.Uuid, key, Pem(json["keyPair"]!["publicKey"]!), expires, Convert.FromBase64String(json["publicKeySignatureV2"]!.ToString()));
    }

    private static async Task<(string, string)?> LookupPlayer(string name)
    {
        using var res = await Http.Client.GetAsync("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + Uri.EscapeDataString(name));
        if (res.StatusCode is System.Net.HttpStatusCode.NotFound or System.Net.HttpStatusCode.NoContent) return null;
        if (!res.IsSuccessStatusCode) throw new Exception("Mojang сейчас не отвечает, попробуй через минуту");
        var o = JsonNode.Parse(await res.Content.ReadAsStringAsync())!;
        return (o["id"]!.ToString().Replace("-", "").ToLowerInvariant(), o["name"]!.ToString());
    }

    // ================================================================ documents → admins and bans

    private static JsonObject Section(JsonObject? data, string name)
    {
        if (data?[name] is JsonObject o) return o;
        var fresh = new JsonObject();
        if (data != null) data[name] = fresh;
        return fresh;
    }

    private static bool Flag(JsonNode? n, string key) => n is JsonObject o && o[key] is JsonValue v && v.TryGetValue(out bool b) && b;
    private static long Num(JsonNode? n, string key) => n is JsonObject o && o[key] is JsonValue v && v.TryGetValue(out long l) ? l : 0;
    private static string Str(JsonNode? n, string key) => n is JsonObject o ? o[key]?.ToString() ?? "" : "";

    private void Resolve()
    {
        var found = new Dictionary<string, Admin>();
        var ownerOps = Section(docs.GetValueOrDefault(opt.Owner)?.Data, "ops");
        foreach (var (uuid, v) in ownerOps)
            if (uuid != opt.Owner && Flag(v, "on")) found[uuid] = new Admin(uuid, Str(v, "n"), Flag(v, "op"), opt.Owner);
        // one step further only: people appointed by an admin can never appoint others
        foreach (var chief in found.Values.Where(a => a.CanOp).ToList())
            foreach (var (uuid, v) in Section(docs.GetValueOrDefault(chief.Uuid)?.Data, "ops"))
                if (uuid != opt.Owner && !ownerOps.ContainsKey(uuid) && !found.ContainsKey(uuid) && Flag(v, "on"))
                    found[uuid] = new Admin(uuid, Str(v, "n"), false, chief.Uuid);

        // for every nickname the newest decision wins, but a ban by the owner cannot be lifted by anyone else
        var latest = new Dictionary<string, (Ban Ban, bool On)>();
        foreach (string author in found.Keys.Append(opt.Owner))
            foreach (var (key, v) in Section(docs.GetValueOrDefault(author)?.Data, "bans"))
            {
                string uuid = Str(v, "u");
                bool on = Flag(v, "on");
                if (key == opt.OwnerNick.ToLowerInvariant() || uuid == opt.Owner || (author != opt.Owner && found.ContainsKey(uuid))) continue;
                var ban = new Ban(key, Str(v, "n"), uuid.Length == 0 ? null : uuid, Str(v, "r"), Num(v, "until"), Num(v, "t"), author);
                bool wins = !latest.TryGetValue(key, out var old)
                    || (author == opt.Owner && on)
                    || (!(old.Ban.By == opt.Owner && old.On) && ban.Time > old.Ban.Time);
                if (wins) latest[key] = (ban, on);
            }
        admins = found;
        bans = latest.Where(x => x.Value.On).ToDictionary(x => x.Key, x => x.Value.Ban);
    }

    private HashSet<string> Authors()
    {
        lock (state) return admins.Keys.Append(opt.Owner).ToHashSet();
    }

    // ================================================================ exchange with the brokers

    public async Task Sync(bool stats)
    {
        await gate.WaitAsync();
        try { await Exchange(stats && (IsOwner(accounts.Current) || AdminOf(accounts.Current) != null)); }
        finally { gate.Release(); }
    }

    private async Task Exchange(bool stats)
    {
        try
        {
            var keys = await opt.MojangKeys();
            if (keys.Count > 0) lock (state) mojangKeys = keys;
        }
        catch { /* the keys from the cache still work */ }
        if (await AnyBroker(opt.Brokers.Select(b => Visit(b, stats)))) syncedAt = NowMs;
        SaveCache();
        Announce();
    }

    /// <summary>
    /// Waits for the brokers, but not for a dead one: after the first success the others get a little more time and then
    /// finish in the background. What they bring later is still used, because the newest signed document always wins.
    /// </summary>
    private async Task<bool> AnyBroker(IEnumerable<Task<bool>> visits)
    {
        var left = visits.ToList();
        Task? enough = null;
        while (left.Count > 0)
        {
            var done = await Task.WhenAny(enough == null ? left : left.Cast<Task>().Append(enough));
            if (done == enough) break;
            left.Remove((Task<bool>)done);
            if (await (Task<bool>)done) enough ??= Task.Delay(opt.GraceMs);
        }
        return enough != null;
    }

    /// <summary>One short visit to a broker: read the documents, leave my install mark, restore documents it has lost.</summary>
    private async Task<bool> Visit(string broker, bool stats)
    {
        try
        {
            using var cts = new CancellationTokenSource(opt.MaxMs + 6000);
            using var m = await Mqtt.Connect(broker, cts.Token);
            var asked = new HashSet<string>();
            var here = new Dictionary<string, long>();
            async Task Ask()
            {
                foreach (string uuid in Authors())
                    if (asked.Add(uuid)) await m.Subscribe(DocTopic(uuid), cts.Token);
            }
            await Ask();
            if (stats) await m.Subscribe(opt.Prefix + "/r/+", cts.Token);
            string id = InstallId();
            if (countMe()) await m.Publish($"{opt.Prefix}/r/{id}", (NowMs / 1000).ToString(), cts.Token);
            else await m.Publish($"{opt.Prefix}/r/{id}", "", cts.Token); // an empty retained message erases the mark

            long end = Environment.TickCount64 + opt.MaxMs;
            while (Environment.TickCount64 < end)
            {
                var msg = await m.Next(opt.QuietMs, cts.Token);
                if (msg == null) break;
                string[] t = msg.Value.Topic[(opt.Prefix.Length + 1)..].Split('/');
                if (t.Length != 2) continue;
                if (t[0] == "r")
                {
                    if (t[1].Length == 32 && long.TryParse(msg.Value.Text, out long seen))
                        lock (state) if (installs.Count < 200_000) installs[t[1]] = Math.Max(Math.Min(seen, NowMs / 1000), installs.GetValueOrDefault(t[1]));
                }
                else if (t[0] == "d" && asked.Contains(t[1]) && Verify(t[1], msg.Value.Text) is { } doc)
                {
                    here[t[1]] = doc.Time;
                    lock (state)
                        if (docs.GetValueOrDefault(t[1]) is not { } old || old.Time < doc.Time) { docs[t[1]] = doc; Resolve(); }
                    await Ask(); // the owner's document may have named new admins
                }
            }
            // signed documents cannot be changed on the way, so any launcher may put a lost or replaced one back
            List<Doc> restore;
            lock (state) restore = docs.Values.Where(d => asked.Contains(d.Author) && here.GetValueOrDefault(d.Author) < d.Time).ToList();
            foreach (var d in restore) await m.Publish(DocTopic(d.Author), d.Raw, cts.Token);
            await m.Finish(cts.Token);
            return true;
        }
        catch { return false; }
    }

    private static async Task<bool> Send(string broker, string topic, string text)
    {
        try
        {
            using var cts = new CancellationTokenSource(10_000);
            using var m = await Mqtt.Connect(broker, cts.Token);
            await m.Publish(topic, text, cts.Token);
            await m.Finish(cts.Token);
            return true;
        }
        catch { return false; }
    }

    private void Announce()
    {
        var me = Me();
        string shown = accounts.Current?.Uuid + me.ToJsonString();
        if (shown == lastShown) return;
        lastShown = shown;
        emit("admin", me);
    }

    // ================================================================ cache

    /// <summary>A random number of this installation. It is not made from the nickname, the account or the computer.</summary>
    private string InstallId()
    {
        lock (state)
        {
            try
            {
                string s = File.Exists(IdPath) ? File.ReadAllText(IdPath).Trim() : "";
                if (s.Length == 32) return s;
                Directory.CreateDirectory(opt.Dir);
                s = Guid.NewGuid().ToString("N");
                File.WriteAllText(IdPath, s);
                return s;
            }
            catch { return new string('0', 32); }
        }
    }

    private void SaveCache()
    {
        try
        {
            string json;
            lock (state)
            {
                var d = new JsonObject();
                foreach (string a in admins.Keys.Append(opt.Owner)) if (docs.TryGetValue(a, out var doc)) d[a] = doc.Raw;
                var k = new JsonArray();
                foreach (byte[] key in mojangKeys) k.Add(Convert.ToBase64String(key));
                var i = new JsonObject();
                foreach (var (id, seen) in installs) i[id] = seen;
                json = new JsonObject { ["keys"] = k, ["docs"] = d, ["installs"] = i }.ToJsonString();
            }
            Directory.CreateDirectory(opt.Dir);
            File.WriteAllText(CachePath, json);
        }
        catch { /* read-only profile: works without the cache */ }
    }

    private void LoadCache()
    {
        try
        {
            if (!File.Exists(CachePath)) return;
            var o = JsonNode.Parse(File.ReadAllText(CachePath))!;
            mojangKeys = o["keys"]!.AsArray().Select(k => Convert.FromBase64String(k!.ToString())).ToList();
            foreach (var (id, seen) in o["installs"]!.AsObject()) installs[id] = seen!.GetValue<long>();
            foreach (var (author, raw) in o["docs"]!.AsObject())
                if (Verify(author, raw!.ToString()) is { } doc) docs[author] = doc;
            Resolve();
        }
        catch { /* damaged cache: the brokers have everything */ }
    }

    // ================================================================ MQTT 3.1.1, only what a short visit needs

    private sealed class Mqtt : IDisposable
    {
        private readonly TcpClient tcp = new() { NoDelay = true };
        private NetworkStream net = null!;
        private readonly HashSet<int> unconfirmed = new();
        private readonly Queue<(string Topic, string Text)> inbox = new();
        private Task<(int Type, byte[] Body)>? reading;
        private int packet;

        public static async Task<Mqtt> Connect(string broker, CancellationToken ct)
        {
            var m = new Mqtt();
            try
            {
                string[] hp = broker.Split(':');
                using var limit = CancellationTokenSource.CreateLinkedTokenSource(ct);
                limit.CancelAfter(6500);
                await m.tcp.ConnectAsync(hp[0], int.Parse(hp[1]), limit.Token);
                m.net = m.tcp.GetStream();
                var b = new MemoryStream();
                Str(b, "MQTT");
                b.Write(new byte[] { 4, 2, 0, 60 });
                Str(b, "sfadm-" + Guid.NewGuid().ToString("N")[..12]);
                await m.Write(0x10, b, limit.Token);
                var (type, body) = await m.Read(limit.Token);
                if (type != 0x20 || body.Length < 2 || body[1] != 0) throw new IOException("CONNACK");
                return m;
            }
            catch { m.Dispose(); throw; }
        }

        public async Task Subscribe(string topic, CancellationToken ct)
        {
            var b = new MemoryStream();
            int id = ++packet;
            b.Write(new[] { (byte)(id >> 8), (byte)id });
            Str(b, topic);
            b.WriteByte(0);
            await Write(0x82, b, ct);
        }

        /// <summary>Retained, with confirmation (QoS 1): <see cref="Finish"/> waits until the broker has really taken it.</summary>
        public async Task Publish(string topic, string text, CancellationToken ct)
        {
            var b = new MemoryStream();
            int id = ++packet;
            Str(b, topic);
            b.Write(new[] { (byte)(id >> 8), (byte)id });
            b.Write(Encoding.UTF8.GetBytes(text));
            unconfirmed.Add(id);
            await Write(0x33, b, ct);
        }

        public async Task<(string Topic, string Text)?> Next(int quietMs, CancellationToken ct)
        {
            while (inbox.Count == 0)
                if (!await Pump(quietMs, ct)) return null;
            return inbox.Dequeue();
        }

        public async Task Finish(CancellationToken ct)
        {
            while (unconfirmed.Count > 0)
                if (!await Pump(6000, ct)) throw new IOException("no PUBACK");
            await Write(0xE0, new MemoryStream(), ct);
        }

        // the read is kept between calls: cancelling it half way would lose the packet boundary
        private async Task<bool> Pump(int waitMs, CancellationToken ct)
        {
            reading ??= Read(ct);
            if (await Task.WhenAny(reading, Task.Delay(waitMs, ct)) != reading) { ct.ThrowIfCancellationRequested(); return false; }
            var (type, body) = await reading;
            reading = null;
            if (type == 0x40 && body.Length >= 2) unconfirmed.Remove((body[0] << 8) | body[1]);
            if ((type & 0xF0) == 0x30 && body.Length >= 2)
            {
                int len = (body[0] << 8) | body[1], pos = 2 + len + (((type >> 1) & 3) > 0 ? 2 : 0);
                if (pos <= body.Length) inbox.Enqueue((Encoding.UTF8.GetString(body, 2, len), Encoding.UTF8.GetString(body, pos, body.Length - pos)));
            }
            return true;
        }

        private async Task<(int, byte[])> Read(CancellationToken ct)
        {
            int type = (await Exact(1, ct))[0], len = 0, shift = 0, b;
            do
            {
                b = (await Exact(1, ct))[0];
                len |= (b & 0x7F) << shift;
                shift += 7;
            } while ((b & 0x80) != 0 && shift < 28);
            if (len > 1_000_000) throw new IOException("packet too large");
            return (type, await Exact(len, ct));
        }

        private async Task<byte[]> Exact(int n, CancellationToken ct)
        {
            var buf = new byte[n];
            for (int off = 0; off < n;)
            {
                int got = await net.ReadAsync(buf.AsMemory(off), ct);
                if (got <= 0) throw new IOException("EOF");
                off += got;
            }
            return buf;
        }

        private async Task Write(int type, MemoryStream body, CancellationToken ct)
        {
            var b = new MemoryStream();
            b.WriteByte((byte)type);
            int n = (int)body.Length;
            do
            {
                int x = n & 0x7F;
                n >>= 7;
                b.WriteByte((byte)(n > 0 ? x | 0x80 : x));
            } while (n > 0);
            body.WriteTo(b);
            await net.WriteAsync(b.ToArray(), ct);
        }

        private static void Str(MemoryStream b, string s)
        {
            byte[] x = Encoding.UTF8.GetBytes(s);
            b.Write(new[] { (byte)(x.Length >> 8), (byte)x.Length });
            b.Write(x);
        }

        public void Dispose() => tcp.Dispose();
    }
}
