using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

public sealed class Account
{
    public string Type { get; set; } = "offline";   // msa | offline
    public string Name { get; set; } = "";
    public string Uuid { get; set; } = "";          // without dashes
    public string? Xuid { get; set; }
    public string? McToken { get; set; }            // Minecraft access token (protected on disk)
    public long McExpires { get; set; }             // unix seconds
    public string? MsRefresh { get; set; }          // Microsoft refresh token (protected on disk)
}

/// <summary>
/// Minecraft accounts: Microsoft (the real login chain Microsoft → Xbox Live → XSTS → Minecraft services) and
/// offline nicknames. Tokens are encrypted with Windows DPAPI, so only this Windows user can read them.
/// </summary>
public sealed class Accounts
{
    // the public client id of the official Minecraft launcher, with Microsoft's desktop redirect page
    public const string ClientId = "00000000402b5328";
    public const string Redirect = "https://login.live.com/oauth20_desktop.srf";
    public const string Scope = "service::user.auth.xboxlive.com::MBI_SSL";
    public static string AuthorizeUrl =>
        $"https://login.live.com/oauth20_authorize.srf?client_id={ClientId}&response_type=code&scope={Uri.EscapeDataString(Scope)}" +
        $"&redirect_uri={Uri.EscapeDataString(Redirect)}&prompt=select_account";

    private static string FilePath => Path.Combine(Settings.Dir, "accounts.json");

    public List<Account> List { get; private set; } = new();
    public string Active { get; set; } = "";

    public static Accounts Load()
    {
        var a = new Accounts();
        try
        {
            if (!File.Exists(FilePath)) return a;
            var root = JsonNode.Parse(File.ReadAllText(FilePath))!;
            a.Active = root["active"]?.ToString() ?? "";
            a.List = JsonSerializer.Deserialize<List<Account>>(root["accounts"]?.ToJsonString() ?? "[]") ?? new();
            foreach (var acc in a.List)
            {
                acc.McToken = Unprotect(acc.McToken);
                acc.MsRefresh = Unprotect(acc.MsRefresh);
            }
        }
        catch { /* unreadable: start empty */ }
        return a;
    }

    public void Save()
    {
        Directory.CreateDirectory(Settings.Dir);
        var copy = List.Select(x => new Account
        {
            Type = x.Type, Name = x.Name, Uuid = x.Uuid, Xuid = x.Xuid, McExpires = x.McExpires,
            McToken = Protect(x.McToken), MsRefresh = Protect(x.MsRefresh),
        }).ToList();
        var root = new JsonObject { ["active"] = Active, ["accounts"] = JsonNode.Parse(JsonSerializer.Serialize(copy)) };
        File.WriteAllText(FilePath, root.ToJsonString(new JsonSerializerOptions { WriteIndented = true }));
    }

    public Account? Current => List.FirstOrDefault(a => a.Uuid == Active) ?? List.FirstOrDefault();

    public JsonObject Describe()
    {
        var arr = new JsonArray();
        foreach (var a in List) arr.Add(new JsonObject { ["uuid"] = a.Uuid, ["name"] = a.Name, ["type"] = a.Type });
        return new JsonObject { ["accounts"] = arr, ["active"] = Current?.Uuid };
    }

    private void Put(Account acc)
    {
        List.RemoveAll(a => a.Uuid == acc.Uuid);
        List.Add(acc);
        Active = acc.Uuid;
        Save();
    }

    public void Remove(string uuid)
    {
        List.RemoveAll(a => a.Uuid == uuid);
        if (Active == uuid) Active = List.FirstOrDefault()?.Uuid ?? "";
        Save();
    }

    // ================================================================ offline

    public Account AddOffline(string name)
    {
        name = name.Trim();
        if (!System.Text.RegularExpressions.Regex.IsMatch(name, "^[A-Za-z0-9_]{3,16}$"))
            throw new Exception("Ник: 3–16 символов, латиница, цифры и _");
        // the same UUID the game and servers in offline mode compute: v3 UUID of "OfflinePlayer:<name>"
        byte[] h = MD5.HashData(Encoding.UTF8.GetBytes("OfflinePlayer:" + name));
        h[6] = (byte)((h[6] & 0x0f) | 0x30);
        h[8] = (byte)((h[8] & 0x3f) | 0x80);
        var acc = new Account { Type = "offline", Name = name, Uuid = Convert.ToHexString(h).ToLowerInvariant() };
        Put(acc);
        return acc;
    }

    // ================================================================ Microsoft

    public async Task<Account> LoginWithCode(string code)
    {
        var ms = await Http.PostForm("https://login.live.com/oauth20_token.srf", new()
        {
            ["client_id"] = ClientId, ["code"] = code, ["grant_type"] = "authorization_code",
            ["redirect_uri"] = Redirect, ["scope"] = Scope,
        });
        var acc = await FromMicrosoft(ms["access_token"]!.ToString(), ms["refresh_token"]?.ToString());
        Put(acc);
        return acc;
    }

    /// <summary>Returns the account with a valid Minecraft token, refreshing it through Microsoft when it is about to expire.</summary>
    public async Task<Account> Ready(Account acc)
    {
        if (acc.Type != "msa") return acc;
        long now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
        if (acc.McToken != null && acc.McExpires > now + 600) return acc;
        if (string.IsNullOrEmpty(acc.MsRefresh)) throw new Exception("Сессия Microsoft истекла — войдите в аккаунт заново");
        JsonNode ms;
        try
        {
            ms = await Http.PostForm("https://login.live.com/oauth20_token.srf", new()
            {
                ["client_id"] = ClientId, ["refresh_token"] = acc.MsRefresh, ["grant_type"] = "refresh_token",
                ["redirect_uri"] = Redirect, ["scope"] = Scope,
            });
        }
        catch (Exception e)
        {
            throw new Exception("Сессия Microsoft истекла — войдите в аккаунт заново (" + e.Message + ")");
        }
        var fresh = await FromMicrosoft(ms["access_token"]!.ToString(), ms["refresh_token"]?.ToString() ?? acc.MsRefresh);
        Put(fresh);
        return fresh;
    }

    private static async Task<Account> FromMicrosoft(string msToken, string? refresh)
    {
        var xbl = await Http.PostJson("https://user.auth.xboxlive.com/user/authenticate", new JsonObject
        {
            ["Properties"] = new JsonObject { ["AuthMethod"] = "RPS", ["SiteName"] = "user.auth.xboxlive.com", ["RpsTicket"] = msToken },
            ["RelyingParty"] = "http://auth.xboxlive.com",
            ["TokenType"] = "JWT",
        });
        string xblToken = xbl["Token"]!.ToString();
        string uhs = xbl["DisplayClaims"]!["xui"]![0]!["uhs"]!.ToString();

        JsonNode xsts;
        try
        {
            xsts = await Http.PostJson("https://xsts.auth.xboxlive.com/xsts/authorize", new JsonObject
            {
                ["Properties"] = new JsonObject { ["SandboxId"] = "RETAIL", ["UserTokens"] = new JsonArray { xblToken } },
                ["RelyingParty"] = "rp://api.minecraftservices.com/",
                ["TokenType"] = "JWT",
            });
        }
        catch (Exception e) when (e.Message.Contains("2148916233"))
        {
            throw new Exception("У этой учётной записи Microsoft нет профиля Xbox — создайте его на xbox.com и попробуйте снова");
        }
        catch (Exception e) when (e.Message.Contains("2148916238"))
        {
            throw new Exception("Детская учётная запись: взрослый должен добавить её в семью Microsoft");
        }
        catch (Exception e) when (e.Message.Contains("2148916235"))
        {
            throw new Exception("Xbox Live недоступен в вашей стране");
        }

        var mc = await Http.PostJson("https://api.minecraftservices.com/authentication/login_with_xbox", new JsonObject
        {
            ["identityToken"] = $"XBL3.0 x={uhs};{xsts["Token"]}",
        });
        string mcToken = mc["access_token"]!.ToString();
        long expires = DateTimeOffset.UtcNow.ToUnixTimeSeconds() + (mc["expires_in"]?.GetValue<long>() ?? 86400);

        JsonNode profile;
        try
        {
            profile = await Http.GetJson("https://api.minecraftservices.com/minecraft/profile", new() { ["Authorization"] = "Bearer " + mcToken });
        }
        catch (Exception e) when (e.Message.StartsWith("HTTP 404"))
        {
            throw new Exception("На этом аккаунте нет Minecraft: Java Edition");
        }
        return new Account
        {
            Type = "msa",
            Name = profile["name"]!.ToString(),
            Uuid = profile["id"]!.ToString(),
            Xuid = xsts["DisplayClaims"]?["xui"]?[0]?["xid"]?.ToString(),
            McToken = mcToken,
            McExpires = expires,
            MsRefresh = refresh,
        };
    }

    // ================================================================ DPAPI

    [StructLayout(LayoutKind.Sequential)]
    private struct Blob
    {
        public int Size;
        public IntPtr Data;
    }

    [DllImport("crypt32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern bool CryptProtectData(ref Blob input, string? desc, IntPtr entropy, IntPtr reserved, IntPtr prompt, int flags, ref Blob output);

    [DllImport("crypt32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern bool CryptUnprotectData(ref Blob input, IntPtr desc, IntPtr entropy, IntPtr reserved, IntPtr prompt, int flags, ref Blob output);

    [DllImport("kernel32.dll")]
    private static extern IntPtr LocalFree(IntPtr mem);

    private static byte[]? Dpapi(byte[] data, bool protect)
    {
        var input = new Blob { Size = data.Length, Data = Marshal.AllocHGlobal(data.Length) };
        var output = new Blob();
        try
        {
            Marshal.Copy(data, 0, input.Data, data.Length);
            bool ok = protect
                ? CryptProtectData(ref input, "StarfallLauncher", IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, 1, ref output)
                : CryptUnprotectData(ref input, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, 1, ref output);
            if (!ok) return null;
            var result = new byte[output.Size];
            Marshal.Copy(output.Data, result, 0, output.Size);
            return result;
        }
        finally
        {
            Marshal.FreeHGlobal(input.Data);
            if (output.Data != IntPtr.Zero) LocalFree(output.Data);
        }
    }

    private static string? Protect(string? s) =>
        s == null ? null : Convert.ToBase64String(Dpapi(Encoding.UTF8.GetBytes(s), true) ?? Array.Empty<byte>());

    private static string? Unprotect(string? s)
    {
        if (string.IsNullOrEmpty(s)) return null;
        try
        {
            var bytes = Dpapi(Convert.FromBase64String(s), false);
            return bytes == null ? null : Encoding.UTF8.GetString(bytes);
        }
        catch
        {
            return null;
        }
    }
}
