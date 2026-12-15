using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Runtime.ExceptionServices;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using System.Threading.Tasks;

namespace StarfallLauncher.Extensions;

public static class LauncherBridge
{
	private const BindingFlags Members = BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic;

	private static readonly object ProfileLock = new object();

	public static Task<JsonNode> TryCall(object api, string method, JsonNode args)
	{
		return method switch
		{
			"builds.updateStarfall" => UpdateClient(api, Text(args, "id")), 
			"profile.cosmetics" => Complete(() => Profile(api, args, "cosmetics")), 
			"profile.skin" => Complete(() => Profile(api, args, "skin")), 
			"profile.get" => Complete(() => Profile(api, args, null)), 
			_ => null, 
		};
	}

	private static async Task<JsonNode> Complete(Func<JsonNode> action)
	{
		await Task.CompletedTask;
		return action();
	}

	private static async Task<JsonNode> UpdateClient(object api, string id)
	{
		if (string.IsNullOrWhiteSpace(id) || id != Path.GetFileName(id) || id == "." || id == "..")
		{
			throw new IOException("Некорректная сборка.");
		}
		object builds = Field(api, "builds");
		object engine = Field(api, "engine");
		string game = (string)Call(builds, "GameDir", id);
		string directory = Path.GetDirectoryName(game);
		if (!(bool)Call(builds, "IsBuild", directory))
		{
			throw new IOException("Сборка не найдена.");
		}
		if ((bool)Call(engine, "IsRunning", id))
		{
			throw new IOException("Закройте игру перед обновлением клиента.");
		}
		if (File.Exists(Path.Combine(game, "logs", "latest.log")))
		{
			try
			{
				using (File.Open(Path.Combine(game, "logs", "latest.log"), FileMode.Open, FileAccess.Read, FileShare.None))
				{
				}
			}
			catch (IOException)
			{
				throw new IOException("Закройте игру перед обновлением клиента.");
			}
		}
		try
		{
			await (Task)Call(Field(api, "updater"), "Check");
		}
		catch (Exception)
		{
		}
		if ((bool)Call(engine, "IsRunning", id))
		{
			throw new IOException("Закройте игру перед обновлением клиента.");
		}
		JsonNode meta = Call(builds, "Meta", directory) as JsonNode;
		string minecraft = Text(meta, "minecraft");
		foreach (var item in (IEnumerable<(Version, string, string)>)Call(builds, "StarfallReleases"))
		{
			if (item.Item3 == minecraft && IsClientJar(item.Item2, item.Item1))
			{
				return JsonValue.Create(ReplaceClient(builds, engine, id, game, item.Item2, item.Item1));
			}
		}
		throw new IOException("Для этой сборки нет совместимой версии Starfall.");
	}

	private static bool IsClientJar(string path, Version version)
	{
		try
		{
			using ZipArchive zipArchive = ZipFile.OpenRead(path);
			ZipArchiveEntry entry = zipArchive.GetEntry("fabric.mod.json");
			if (entry == null || entry.Length > 65536)
			{
				return false;
			}
			using StreamReader streamReader = new StreamReader(entry.Open());
			JsonNode args = JsonNode.Parse(streamReader.ReadToEnd());
			return Text(args, "id") == "starfall" && Text(args, "version") == version.ToString();
		}
		catch (Exception)
		{
			return false;
		}
	}

	private static string ReplaceClient(object builds, object engine, string id, string game, string candidate, Version version)
	{
		string text = Path.Combine(game, "mods");
		if (!Directory.Exists(text))
		{
			throw new IOException("Папка модов не найдена.");
		}
		string directoryName = Path.GetDirectoryName(game);
		string[] array = new string[3] { directoryName, game, text };
		foreach (string path in array)
		{
			if ((File.GetAttributes(path) & FileAttributes.ReparsePoint) != 0)
			{
				throw new IOException("Эта папка сборки перенаправлена.");
			}
		}
		using (File.Open(Path.Combine(directoryName, ".starfall-update.lock"), FileMode.OpenOrCreate, FileAccess.Write, FileShare.None))
		{
			if ((bool)Call(engine, "IsRunning", id))
			{
				throw new IOException("Закройте игру перед обновлением клиента.");
			}
			string[] files = Directory.GetFiles(text, "starfall-client-*.jar");
			if (files.Length == 0)
			{
				throw new IOException("В сборке нет включённого клиента Starfall.");
			}
			string text2 = Path.Combine(text, Path.GetFileName(candidate));
			MethodInfo method = builds.GetType().GetMethod("SameFile", BindingFlags.Static | BindingFlags.NonPublic);
			if (files.Length == 1 && string.Equals(files[0], text2, StringComparison.OrdinalIgnoreCase) && (bool)method.Invoke(null, new object[2] { candidate, text2 }))
			{
				return version.ToString();
			}
			Regex regex = new Regex("^starfall-client-(\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?)(?:-mc[\\d.]+)?\\.jar$", RegexOptions.IgnoreCase);
			array = files;
			foreach (string path2 in array)
			{
				if ((File.GetAttributes(path2) & FileAttributes.ReparsePoint) != 0)
				{
					throw new IOException("Файл клиента перенаправлен.");
				}
				Match match = regex.Match(Path.GetFileName(path2));
				if (match.Success && Version.TryParse(match.Groups[1].Value, out Version result) && result > version)
				{
					return result.ToString();
				}
			}
			string text3 = Guid.NewGuid().ToString("N");
			string text4 = Path.Combine(text, ".client-" + text3 + ".tmp");
			string text5 = Path.Combine(directoryName, "starfall-update-backups", text3);
			List<string> list = new List<string>();
			try
			{
				File.Copy(candidate, text4, overwrite: false);
				if (!IsClientJar(text4, version))
				{
					throw new IOException("Не удалось проверить архив клиента.");
				}
				Directory.CreateDirectory(text5);
				array = files;
				foreach (string path2 in array)
				{
					File.Move(path2, Path.Combine(text5, Path.GetFileName(path2)));
					list.Add(path2);
				}
				File.Move(text4, text2);
			}
			catch
			{
				foreach (string item in list)
				{
					File.Move(Path.Combine(text5, Path.GetFileName(item)), item);
				}
				throw;
			}
			finally
			{
				if (File.Exists(text4))
				{
					File.Delete(text4);
				}
			}
			return version.ToString();
		}
	}

	private static JsonNode Profile(object api, JsonNode args, string edit)
	{
		object owner = Field(api, "accounts");
		object obj = Property(owner, "Current");
		if (obj == null)
		{
			throw new IOException("Сначала войдите в аккаунт.");
		}
		if (!string.Equals(Text(args, "account"), (string)Property(obj, "Uuid"), StringComparison.OrdinalIgnoreCase))
		{
			throw new IOException("Активный аккаунт изменился.");
		}
		if (!Guid.TryParse((string)Property(obj, "Uuid"), out var result))
		{
			throw new IOException("Некорректный аккаунт.");
		}
		bool offline = string.Equals((string)Property(obj, "Type"), "offline", StringComparison.OrdinalIgnoreCase);
		string root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "StarfallLauncher", "profiles");
		return StoreProfile(root, result, offline, args, edit);
	}

	private static JsonNode StoreProfile(string root, Guid accountId, bool offline, JsonNode args, string edit)
	{
		lock (ProfileLock)
		{
			string text = Path.Combine(root, accountId.ToString("N") + ".json");
			JsonObject jsonObject = (File.Exists(text) ? JsonNode.Parse(File.ReadAllText(text)).AsObject() : new JsonObject());
			if (edit == null)
			{
				return jsonObject;
			}
			if (edit == "skin")
			{
				if (!offline)
				{
					throw new IOException("Локальные скины доступны для офлайн-аккаунтов.");
				}
				string text2 = Text(args, "png");
				if (string.IsNullOrEmpty(text2))
				{
					jsonObject.Remove("skin");
					jsonObject.Remove("slim");
				}
				else
				{
					ValidatePng(text2);
					jsonObject["skin"] = JsonValue.Create(text2);
					jsonObject["slim"] = JsonValue.Create(Text(args, "variant") == "slim");
				}
			}
			else
			{
				JsonObject jsonObject2 = new JsonObject();
				jsonObject2["hat"] = JsonValue.Create(Number(args, "hat", 13));
				jsonObject2["wings"] = JsonValue.Create(Number(args, "wings", 12));
				jsonObject2["aura"] = JsonValue.Create(Number(args, "aura", 14));
				jsonObject2["revision"] = JsonValue.Create(Guid.NewGuid().ToString("N"));
				jsonObject["cosmetics"] = jsonObject2;
			}
			Directory.CreateDirectory(root);
			string text3 = Path.Combine(root, Guid.NewGuid().ToString("N") + ".tmp");
			try
			{
				File.WriteAllText(text3, jsonObject.ToJsonString());
				File.Move(text3, text, overwrite: true);
			}
			finally
			{
				if (File.Exists(text3))
				{
					File.Delete(text3);
				}
			}
			return jsonObject;
		}
	}

	private static void ValidatePng(string raw)
	{
		if (raw.Length > 1048576)
		{
			throw new IOException("Слишком большой файл скина.");
		}
		byte[] array = Convert.FromBase64String(raw);
		if (array.Length < 33 || array[0] != 137 || array[1] != 80 || array[2] != 78 || array[3] != 71 || array[4] != 13 || array[5] != 10 || array[6] != 26 || array[7] != 10 || array[12] != 73 || array[13] != 72 || array[14] != 68 || array[15] != 82 || array[16] != 0 || array[17] != 0 || array[18] != 0 || array[19] != 64 || array[20] != 0 || array[21] != 0 || array[22] != 0 || (array[23] != 32 && array[23] != 64))
		{
			throw new IOException("Выберите PNG 64×64 или 64×32.");
		}
	}

	private static string Text(JsonNode args, string key)
	{
		return (args != null && args[key] != null) ? args[key].GetValue<string>() : "";
	}

	private static int Number(JsonNode args, string key, int max)
	{
		int val = ((args != null && args[key] != null) ? args[key].GetValue<int>() : 0);
		return Math.Max(0, Math.Min(max, val));
	}

	private static object Field(object owner, string name)
	{
		return owner.GetType().GetField(name, BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic).GetValue(owner);
	}

	private static object Property(object owner, string name)
	{
		return owner.GetType().GetProperty(name, BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic).GetValue(owner);
	}

	private static object Call(object owner, string name, params object[] args)
	{
		try
		{
			MethodInfo method = owner.GetType().GetMethod(name, BindingFlags.Instance | BindingFlags.Static | BindingFlags.Public | BindingFlags.NonPublic);
			if (method == null)
			{
				throw new MissingMethodException(owner.GetType().FullName, name);
			}
			return method.Invoke(method.IsStatic ? null : owner, args);
		}
		catch (TargetInvocationException ex)
		{
			ExceptionDispatchInfo.Capture(ex.InnerException ?? ex).Throw();
			throw;
		}
	}
}
