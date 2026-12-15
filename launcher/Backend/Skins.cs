using System.Net.Http.Headers;
using System.Text.Json.Nodes;

namespace StarfallLauncher.Backend;

/// <summary>
/// Changes the skin of a Microsoft (licensed) account through Minecraft's official profile API. Offline accounts have no
/// Mojang profile, so their skin cannot be changed here.
/// </summary>
public static class Skins
{
    private const string Profile = "https://api.minecraftservices.com/minecraft/profile";

    /// <summary>Reads a local PNG for the preview and checks that Minecraft accepts its size.</summary>
    public static JsonObject Read(string path)
    {
        byte[] bytes = File.ReadAllBytes(path);
        var (w, h) = PngSize(bytes);
        if (w != 64 || (h != 64 && h != 32)) throw new Exception($"Скин должен быть PNG 64×64 или 64×32 (у этого файла {w}×{h})");
        if (bytes.Length > 1024 * 1024) throw new Exception("Файл скина слишком большой");
        return new JsonObject
        {
            ["path"] = path,
            ["name"] = Path.GetFileName(path),
            ["dataUrl"] = "data:image/png;base64," + Convert.ToBase64String(bytes),
            ["height"] = h,
        };
    }

    private static (int w, int h) PngSize(byte[] b)
    {
        byte[] sig = { 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };
        if (b.Length < 24 || !b.Take(8).SequenceEqual(sig)) throw new Exception("Это не PNG-файл");
        int w = b[16] << 24 | b[17] << 16 | b[18] << 8 | b[19];
        int h = b[20] << 24 | b[21] << 16 | b[22] << 8 | b[23];
        return (w, h);
    }

    /// <summary>Current skin of the account: texture URL and model (classic / slim).</summary>
    public static async Task<JsonObject> Info(Account acc)
    {
        if (acc.Type != "msa") return new JsonObject { ["supported"] = false };
        var profile = await Http.GetJson(Profile, Auth(acc));
        var active = profile["skins"]?.AsArray().FirstOrDefault(s => s?["state"]?.ToString() == "ACTIVE");
        var capes = new JsonArray();
        foreach (var c in profile["capes"]?.AsArray() ?? new JsonArray())
        {
            capes.Add(new JsonObject
            {
                ["id"] = c?["id"]?.ToString(),
                ["alias"] = c?["alias"]?.ToString(),
                ["url"] = c?["url"]?.ToString(),
                ["active"] = c?["state"]?.ToString() == "ACTIVE",
            });
        }
        return new JsonObject
        {
            ["supported"] = true,
            ["name"] = profile["name"]?.ToString(),
            ["url"] = active?["url"]?.ToString(),
            ["variant"] = active?["variant"]?.ToString()?.ToLowerInvariant() == "slim" ? "slim" : "classic",
            ["capes"] = capes,
        };
    }

    public static async Task Upload(Account acc, string path, string variant)
    {
        if (acc.Type != "msa") throw new Exception("Скин меняется только у аккаунта Microsoft (лицензии)");
        Read(path); // size check
        using var content = new MultipartFormDataContent();
        content.Add(new StringContent(variant == "slim" ? "slim" : "classic"), "variant");
        var file = new ByteArrayContent(await File.ReadAllBytesAsync(path));
        file.Headers.ContentType = new MediaTypeHeaderValue("image/png");
        content.Add(file, "file", "skin.png");
        using var req = new HttpRequestMessage(HttpMethod.Post, Profile + "/skins") { Content = content };
        req.Headers.Authorization = new AuthenticationHeaderValue("Bearer", acc.McToken);
        await Send(req);
    }

    public static async Task Reset(Account acc)
    {
        if (acc.Type != "msa") throw new Exception("Скин меняется только у аккаунта Microsoft (лицензии)");
        using var req = new HttpRequestMessage(HttpMethod.Delete, Profile + "/skins/active");
        req.Headers.Authorization = new AuthenticationHeaderValue("Bearer", acc.McToken);
        await Send(req);
    }

    /// <summary>Shows one of the capes the account owns (Minecon, Migrator, Vanilla…), or hides the cape when id is empty.</summary>
    public static async Task SetCape(Account acc, string? capeId)
    {
        if (acc.Type != "msa") throw new Exception("Плащи есть только у аккаунта Microsoft (лицензии)");
        using var req = string.IsNullOrEmpty(capeId)
            ? new HttpRequestMessage(HttpMethod.Delete, Profile + "/capes/active")
            : new HttpRequestMessage(HttpMethod.Put, Profile + "/capes/active")
            {
                Content = new StringContent(new JsonObject { ["capeId"] = capeId }.ToJsonString(), System.Text.Encoding.UTF8, "application/json")
            };
        req.Headers.Authorization = new AuthenticationHeaderValue("Bearer", acc.McToken);
        await Send(req);
    }

    private static async Task Send(HttpRequestMessage req)
    {
        using var res = await Http.Client.SendAsync(req);
        if (res.IsSuccessStatusCode) return;
        string body = await res.Content.ReadAsStringAsync();
        throw new Exception((int)res.StatusCode == 429
            ? "Слишком часто — Minecraft разрешает менять скин не чаще раза в минуту, попробуйте позже"
            : $"Minecraft не принял скин (HTTP {(int)res.StatusCode}): {(body.Length > 200 ? body[..200] : body)}");
    }

    private static Dictionary<string, string> Auth(Account acc) => new() { ["Authorization"] = "Bearer " + acc.McToken };
}
