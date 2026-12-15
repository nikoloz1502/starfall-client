using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Text.RegularExpressions;
using System.Web.Script.Serialization;

internal static class ExistingClient
{
	private sealed class Instance
	{
		internal string Root;

		internal string Game;

		internal string Mods;

		internal string[] ModsToReplace;
	}

	private static readonly Regex Name = new Regex("^starfall-client-(\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?)\\.jar$", RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);

	private static readonly JavaScriptSerializer Json = new JavaScriptSerializer();

	internal static string DefaultProfile()
	{
		return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "StarfallLauncher");
	}

	private static Dictionary<string, object> ReadJson(string file)
	{
		if (!File.Exists(file))
		{
			return new Dictionary<string, object>();
		}
		return Json.Deserialize<Dictionary<string, object>>(File.ReadAllText(file)) ?? new Dictionary<string, object>();
	}

	private static object Value(Dictionary<string, object> settings, string name)
	{
		return settings.FirstOrDefault((KeyValuePair<string, object> kv) => kv.Key.Equals(name, StringComparison.OrdinalIgnoreCase)).Value;
	}

	internal static bool AutoUpdates(string profile)
	{
		try
		{
			object obj = Value(ReadJson(Path.Combine(profile, "settings.json")), "AutoUpdate");
			return !(obj is bool) || (bool)obj;
		}
		catch (IOException)
		{
			return true;
		}
		catch (UnauthorizedAccessException)
		{
			return true;
		}
		catch (ArgumentException)
		{
			return true;
		}
	}

	internal static bool FollowLatest(string profile)
	{
		string text = Value(ReadJson(Path.Combine(profile, "settings.json")), "StarfallVersion") as string;
		if (!string.IsNullOrWhiteSpace(text))
		{
			return text.Equals("latest", StringComparison.OrdinalIgnoreCase);
		}
		return true;
	}

	internal static Version Meta(string file)
	{
		try
		{
			using ZipArchive zipArchive = ZipFile.OpenRead(file);
			ZipArchiveEntry entry = zipArchive.GetEntry("fabric.mod.json");
			if (entry == null || entry.Length > 65536)
			{
				return null;
			}
			using StreamReader streamReader = new StreamReader(entry.Open());
			Dictionary<string, object> dictionary = Json.Deserialize<Dictionary<string, object>>(streamReader.ReadToEnd());
			if (dictionary == null || Value(dictionary, "id") as string != "starfall")
			{
				return null;
			}
			string text = ((!(Value(dictionary, "depends") is Dictionary<string, object> settings)) ? null : (Value(settings, "minecraft") as string));
			if (text == null || !Regex.IsMatch(text, "(?<![0-9.])1\\.21\\.11(?![0-9.])"))
			{
				return null;
			}
			Version result;
			return (Version.TryParse(Value(dictionary, "version") as string, out result) && result.Build >= 0) ? result : null;
		}
		catch (IOException)
		{
			return null;
		}
		catch (UnauthorizedAccessException)
		{
			return null;
		}
		catch (InvalidDataException)
		{
			return null;
		}
		catch (ArgumentException)
		{
			return null;
		}
	}

	private static IEnumerable<Instance> Eligible(string profile, Version incoming)
	{
		if (!FollowLatest(profile))
		{
			yield break;
		}
		string configured = Value(ReadJson(Path.Combine(profile, "settings.json")), "InstancesDir") as string;
		string root = (string.IsNullOrWhiteSpace(configured) ? Path.Combine(profile, "instances") : Path.GetFullPath(configured));
		if (!Directory.Exists(root))
		{
			yield break;
		}
		foreach (string directory in Directory.EnumerateDirectories(root))
		{
			if ((File.GetAttributes(directory) & FileAttributes.ReparsePoint) != 0)
			{
				continue;
			}
			string manifest = Path.Combine(directory, "starfall-build.json");
			if (!File.Exists(manifest))
			{
				continue;
			}
			Dictionary<string, object> build;
			try
			{
				build = ReadJson(manifest);
			}
			catch (IOException)
			{
				continue;
			}
			catch (UnauthorizedAccessException)
			{
				continue;
			}
			catch (ArgumentException)
			{
				continue;
			}
			if (Value(build, "minecraft") as string != "1.21.11" || !string.Equals(Value(build, "loader") as string, "fabric", StringComparison.OrdinalIgnoreCase))
			{
				continue;
			}
			string game = Path.Combine(directory, "minecraft");
			string mods = Path.Combine(game, "mods");
			if (!Directory.Exists(mods) || (File.GetAttributes(game) & FileAttributes.ReparsePoint) != 0 || (File.GetAttributes(mods) & FileAttributes.ReparsePoint) != 0 || IsPlaying(game))
			{
				continue;
			}
			List<string> old = new List<string>();
			bool conflict = false;
			foreach (string item in Directory.EnumerateFiles(mods, "starfall-client-*.jar"))
			{
				Match match = Name.Match(Path.GetFileName(item));
				if (match.Success && (File.GetAttributes(item) & FileAttributes.ReparsePoint) == 0)
				{
					Version version = Meta(item);
					if (version == null || version >= incoming)
					{
						conflict = true;
						break;
					}
					old.Add(item);
				}
			}
			if (!conflict && old.Count > 0)
			{
				yield return new Instance
				{
					Root = directory,
					Game = game,
					Mods = mods,
					ModsToReplace = old.ToArray()
				};
			}
		}
	}

	private static bool IsPlaying(string game)
	{
		string path = Path.Combine(game, "logs", "latest.log");
		if (!File.Exists(path))
		{
			return false;
		}
		try
		{
			using (File.Open(path, FileMode.Open, FileAccess.Read, FileShare.None))
			{
				return false;
			}
		}
		catch (IOException)
		{
			return true;
		}
		catch (UnauthorizedAccessException)
		{
			return true;
		}
	}

	internal static bool HasOlderInstances(string profile, Version version)
	{
		return Eligible(profile, version).Any();
	}

	internal static int ApplyBundled(string root, string profile)
	{
		string path = Path.Combine(root, "starfall");
		if (!Directory.Exists(path))
		{
			return 0;
		}
		var anon = (from file in Directory.EnumerateFiles(path, "starfall-client-*.jar")
			select new
			{
				File = file,
				Match = Name.Match(Path.GetFileName(file))
			} into item
			where item.Match.Success
			orderby new Version(item.Match.Groups[1].Value) descending
			select item).FirstOrDefault(item => Meta(item.File) != null);
		if (anon != null)
		{
			return Apply(anon.File, profile);
		}
		return 0;
	}

	internal static int Apply(string jar, string profile)
	{
		Version version = Meta(jar);
		if (version == null)
		{
			throw new InvalidDataException("Архив клиента несовместим с Minecraft 1.21.11.");
		}
		int num = 0;
		Instance[] array = Eligible(profile, version).ToArray();
		foreach (Instance target in array)
		{
			try
			{
				if (Replace(target, jar, version))
				{
					num++;
				}
			}
			catch (IOException ex)
			{
				Log(profile, ex.Message);
			}
			catch (UnauthorizedAccessException ex2)
			{
				Log(profile, ex2.Message);
			}
		}
		return num;
	}

	private static void Log(string profile, string message)
	{
		try
		{
			File.AppendAllText(Path.Combine(profile, "client-update.log"), DateTime.Now.ToString("s") + " " + message + Environment.NewLine);
		}
		catch (IOException)
		{
		}
		catch (UnauthorizedAccessException)
		{
		}
	}

	private static bool Replace(Instance target, string jar, Version version)
	{
		string text = Guid.NewGuid().ToString("N");
		string text2 = Path.Combine(target.Mods, ".starfall-" + text + ".tmp");
		string text3 = Path.Combine(target.Mods, string.Concat("starfall-client-", version, ".jar"));
		string text4 = Path.Combine(target.Root, "starfall-update-backups", text);
		List<string> list = new List<string>();
		using (File.Open(Path.Combine(target.Root, ".starfall-update.lock"), FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None))
		{
			if (File.Exists(text3) || IsPlaying(target.Game) || target.ModsToReplace.Any((string file) => !File.Exists(file)))
			{
				return false;
			}
			try
			{
				File.Copy(jar, text2, overwrite: false);
				if (Meta(text2) != version)
				{
					throw new InvalidDataException("Не удалось проверить копию клиента.");
				}
				string[] modsToReplace = target.ModsToReplace;
				foreach (string path in modsToReplace)
				{
					using (File.Open(path, FileMode.Open, FileAccess.Read, FileShare.None))
					{
					}
				}
				Directory.CreateDirectory(text4);
				string[] modsToReplace2 = target.ModsToReplace;
				foreach (string text5 in modsToReplace2)
				{
					File.Move(text5, Path.Combine(text4, Path.GetFileName(text5)));
					list.Add(text5);
				}
				File.Move(text2, text3);
				return true;
			}
			catch
			{
				foreach (string item in list)
				{
					string text6 = Path.Combine(text4, Path.GetFileName(item));
					if (!File.Exists(item) && File.Exists(text6))
					{
						File.Move(text6, item);
					}
				}
				throw;
			}
			finally
			{
				if (File.Exists(text2))
				{
					File.Delete(text2);
				}
			}
		}
	}
}
