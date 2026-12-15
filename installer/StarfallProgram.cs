using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Net;
using System.Reflection;
using System.Security;
using System.Text.RegularExpressions;
using System.Windows.Forms;
using Microsoft.Win32;

internal static class StarfallProgram
{
	private const string UpdateRepo = "nikoloz1502/starfall-client";

	private const string Marker = "starfall-release.txt";

	private const string InstallKey = "Software\\Starfall\\Launcher";

	private const string UninstallKey = "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\";

	private static readonly string SetupVersion = Assembly.GetExecutingAssembly().GetCustomAttribute<AssemblyInformationalVersionAttribute>().InformationalVersion;

	[STAThread]
	private static int Main(string[] args)
	{
		Application.EnableVisualStyles();
		ServicePointManager.SecurityProtocol = SecurityProtocolType.Tls12;
		// Launchers 1.2.4–1.3.9 update with:  StarfallSetup.exe /update "<install dir>"
		// → the same as a silent StarfallStart update into that folder, then start the launcher again.
		if (args.Length >= 2 && args[0].Equals("/update", StringComparison.OrdinalIgnoreCase))
		{
			WaitForLauncherExit(args[1].Trim().Trim('"'));
			args = new string[3] { "--silent", "--launch", "--target=" + args[1].Trim().Trim('"') };
		}
		string text = args.FirstOrDefault((string s) => s.StartsWith("--profile-dir=", StringComparison.Ordinal));
		string profile = ((text == null) ? ExistingClient.DefaultProfile() : Path.GetFullPath(text.Substring(14)));
		bool flag = args.Contains("--silent");
		bool shortcuts = !args.Contains("--no-shortcut");
		bool flag2 = args.Contains("--launch");
		string text2 = args.FirstOrDefault((string s) => s.StartsWith("--target=", StringComparison.Ordinal));
		string destination = null;
		try
		{
			destination = ((text2 == null) ? DetectDestination() : NormalizeDestination(text2.Substring(9)));
			bool flag3 = text2 != null && args.Contains("--setup-continue");
			if (!flag && !flag3 && !ChooseDestination(ref destination))
			{
				return 0;
			}
			WaitForStarter(args);
			string location = Assembly.GetExecutingAssembly().Location;
			if (location.StartsWith(destination + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
			{
				ContinueFromTemp(location, destination, profile, flag, shortcuts, flag2);
				return 0;
			}
			string text3 = Environment.CurrentDirectory.TrimEnd(Path.DirectorySeparatorChar);
			if (string.Equals(text3, destination, StringComparison.OrdinalIgnoreCase) || text3.StartsWith(destination + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
			{
				Environment.CurrentDirectory = Path.GetDirectoryName(destination);
			}
			Install(destination, shortcuts);
			ApplyInstalledClient(destination, profile);
			if (!flag || flag2)
			{
				StartLauncher(destination);
			}
			return 0;
		}
		catch (Exception ex)
		{
			if (!flag || flag2)
			{
				MessageBox.Show("Установка Starfall не завершилась.\n" + ex.Message, "Starfall", MessageBoxButtons.OK, MessageBoxIcon.Hand);
			}
			if (flag2 && destination != null && IsLauncher(destination))
			{
				StartLauncher(destination);
			}
			return 1;
		}
	}

	private static void ApplyInstalledClient(string root, string profile)
	{
		try
		{
			ExistingClient.ApplyBundled(root, profile);
		}
		catch (IOException)
		{
		}
		catch (UnauthorizedAccessException)
		{
		}
		catch (ArgumentException)
		{
		}
	}

	private static bool IsRunning(string directory)
	{
		string b = Path.Combine(directory, "StarfallLauncher.exe");
		Process[] processesByName = Process.GetProcessesByName("StarfallLauncher");
		foreach (Process process in processesByName)
		{
			try
			{
				if (string.Equals(process.MainModule.FileName, b, StringComparison.OrdinalIgnoreCase))
				{
					return true;
				}
			}
			catch (Win32Exception)
			{
			}
			catch (InvalidOperationException)
			{
			}
			finally
			{
				process.Dispose();
			}
		}
		return false;
	}

	private static void StartLauncher(string directory)
	{
		ProcessStartInfo processStartInfo = new ProcessStartInfo(Path.Combine(directory, "StarfallLauncher.exe"));
		processStartInfo.WorkingDirectory = directory;
		processStartInfo.UseShellExecute = true;
		Process.Start(processStartInfo);
	}

	private static string QuotePathArgument(string option, string path)
	{
		return "\"" + Regex.Replace(option + path, "\\\\+$", "$0$0") + "\"";
	}

	private static bool IsLauncher(string root)
	{
		if (File.Exists(Path.Combine(root, "StarfallLauncher.exe")) && File.Exists(Path.Combine(root, "StarfallLauncher.dll")))
		{
			return File.Exists(Path.Combine(root, "wwwroot", "index.html"));
		}
		return false;
	}

	private static string NormalizeDestination(string input)
	{
		if (string.IsNullOrWhiteSpace(input) || !Path.IsPathRooted(input))
		{
			throw new IOException("Укажите полный путь к папке Starfall.");
		}
		string fullPath = Path.GetFullPath(input.Trim());
		if (string.Equals(Path.GetPathRoot(fullPath), fullPath, StringComparison.OrdinalIgnoreCase))
		{
			throw new IOException("Выберите папку для Starfall внутри диска.");
		}
		return fullPath.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar);
	}

	private static string ExistingLocation(RegistryKey hive, string path)
	{
		try
		{
			using RegistryKey registryKey = hive.OpenSubKey(path);
			if (registryKey == null)
			{
				return null;
			}
			string[] array = new string[2] { "InstallLocation", "Inno Setup: App Path" };
			foreach (string name in array)
			{
				string text = registryKey.GetValue(name) as string;
				if (!string.IsNullOrWhiteSpace(text) && IsLauncher(text))
				{
					return NormalizeDestination(text);
				}
			}
		}
		catch (IOException)
		{
		}
		catch (ArgumentException)
		{
		}
		catch (UnauthorizedAccessException)
		{
		}
		catch (SecurityException)
		{
		}
		return null;
	}

	private static string DetectDestination()
	{
		string text = ExistingLocation(Registry.CurrentUser, "Software\\Starfall\\Launcher");
		if (text != null)
		{
			return text;
		}
		RegistryKey[] array = new RegistryKey[2]
		{
			Registry.CurrentUser,
			Registry.LocalMachine
		};
		foreach (RegistryKey hive in array)
		{
			string[] array2 = new string[4] { "StarfallLauncher", "StarfallLauncher_is1", "Starfall", "Starfall_is1" };
			foreach (string text2 in array2)
			{
				string text3 = ExistingLocation(hive, "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\" + text2) ?? ExistingLocation(hive, "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\".Replace("Software\\", "Software\\WOW6432Node\\") + text2);
				if (text3 != null)
				{
					return text3;
				}
			}
		}
		string folderPath = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
		string text4 = Path.Combine(folderPath, "Programs", "Starfall");
		string baseDirectory = AppDomain.CurrentDomain.BaseDirectory;
		if (IsLauncher(baseDirectory))
		{
			return NormalizeDestination(baseDirectory);
		}
		string[] array3 = new string[3]
		{
			text4,
			Path.Combine(folderPath, "Programs", "StarfallLauncher"),
			Path.Combine(folderPath, "StarfallLauncher")
		};
		foreach (string text5 in array3)
		{
			if (IsLauncher(text5))
			{
				return text5;
			}
		}
		return text4;
	}

	private static bool ChooseDestination(ref string destination)
	{
		Form window = new Form
		{
			Text = "Starfall " + SetupVersion,
			StartPosition = FormStartPosition.CenterScreen,
			FormBorderStyle = FormBorderStyle.FixedDialog,
			MaximizeBox = false,
			MinimizeBox = false,
			ClientSize = new Size(520, 155),
			AutoScaleMode = AutoScaleMode.Dpi
		};
		try
		{
			Label title = new Label
			{
				Left = 16,
				Top = 17,
				Width = 485,
				Height = 26
			};
			TextBox folder = new TextBox
			{
				Left = 16,
				Top = 48,
				Width = 382,
				Text = destination
			};
			Button button = new Button();
			button.Left = 407;
			button.Top = 46;
			button.Width = 97;
			button.Text = "Обзор…";
			Button button2 = button;
			Label detail = new Label
			{
				Left = 16,
				Top = 79,
				Width = 486,
				Height = 28
			};
			Button action = new Button
			{
				Left = 310,
				Top = 115,
				Width = 95,
				DialogResult = DialogResult.OK
			};
			Button button3 = new Button();
			button3.Left = 410;
			button3.Top = 115;
			button3.Width = 95;
			button3.Text = "Отмена";
			button3.DialogResult = DialogResult.Cancel;
			Button button4 = button3;
			Action refresh = delegate
			{
				bool flag = IsLauncher(folder.Text);
				title.Text = (flag ? "Обновление существующего лаунчера" : "Установка лаунчера Starfall");
				action.Text = (flag ? "Обновить" : "Установить");
				detail.Text = (flag ? "Лаунчер обновится в выбранной папке. Профиль игры будет сохранён." : "Выберите пустую папку или папку установленного лаунчера.");
				action.Enabled = !string.IsNullOrWhiteSpace(folder.Text);
			};
			folder.TextChanged += delegate
			{
				refresh();
			};
			button2.Click += delegate
			{
				using FolderBrowserDialog folderBrowserDialog = new FolderBrowserDialog
				{
					Description = "Выберите папку Starfall",
					ShowNewFolderButton = true
				};
				if (Directory.Exists(folder.Text))
				{
					folderBrowserDialog.SelectedPath = folder.Text;
				}
				if (folderBrowserDialog.ShowDialog(window) == DialogResult.OK)
				{
					folder.Text = folderBrowserDialog.SelectedPath;
				}
			};
			window.Controls.AddRange(new Control[6] { title, folder, button2, detail, action, button4 });
			window.AcceptButton = action;
			window.CancelButton = button4;
			refresh();
			if (window.ShowDialog() != DialogResult.OK)
			{
				return false;
			}
			destination = NormalizeDestination(folder.Text);
			return true;
		}
		finally
		{
			if (window != null)
			{
				((IDisposable)window).Dispose();
			}
		}
	}

	/// <summary>The old launcher starts the installer and then closes itself; give it up to 30 s.</summary>
	private static void WaitForLauncherExit(string directory)
	{
		for (int i = 0; i < 60 && IsRunning(directory.TrimEnd(Path.DirectorySeparatorChar)); i++)
		{
			System.Threading.Thread.Sleep(500);
		}
	}

	/// <summary>Each update moves the previous launcher to Starfall-backup-*; keep only the newest one (≈150 MB each).</summary>
	private static void PruneBackups(string parent, string keep)
	{
		try
		{
			foreach (string dir in Directory.GetDirectories(parent, "Starfall-backup-*"))
			{
				if (keep != null && string.Equals(dir, keep, StringComparison.OrdinalIgnoreCase)) continue;
				if ((File.GetAttributes(dir) & FileAttributes.ReparsePoint) != 0) continue;
				try { Directory.Delete(dir, recursive: true); } catch (IOException) { } catch (UnauthorizedAccessException) { }
			}
		}
		catch (IOException) { }
		catch (UnauthorizedAccessException) { }
	}

	/// <summary>"Apps & features" entry: StarfallLauncher.exe --uninstall removes the launcher (Uninstaller.cs).</summary>
	private static void RegisterUninstall(string root)
	{
		try
		{
			string exe = Path.Combine(root, "StarfallLauncher.exe");
			using RegistryKey k = Registry.CurrentUser.CreateSubKey("Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\StarfallLauncher");
			k.SetValue("DisplayName", "Starfall Launcher");
			k.SetValue("DisplayVersion", SetupVersion);
			k.SetValue("Publisher", "Starfall");
			k.SetValue("DisplayIcon", exe + ",0");
			k.SetValue("InstallLocation", root);
			k.SetValue("UninstallString", "\"" + exe + "\" --uninstall");
			k.SetValue("QuietUninstallString", "\"" + exe + "\" --uninstall");
			k.SetValue("NoModify", 1, RegistryValueKind.DWord);
			k.SetValue("NoRepair", 1, RegistryValueKind.DWord);
		}
		catch (Exception) { }
	}

	private static void WaitForStarter(string[] args)
	{
		string text = args.FirstOrDefault((string s) => s.StartsWith("--wait-pid=", StringComparison.Ordinal));
		if (text == null || !int.TryParse(text.Substring(11), out var result))
		{
			return;
		}
		try
		{
			using Process process = Process.GetProcessById(result);
			if (!process.WaitForExit(15000))
			{
				throw new IOException("Закройте предыдущий запуск Starfall.");
			}
		}
		catch (ArgumentException)
		{
		}
	}

	private static void ContinueFromTemp(string currentSetup, string destination, string profile, bool quiet, bool shortcuts, bool launch)
	{
		string fullName = Directory.CreateDirectory(Path.Combine(Path.GetTempPath(), "StarfallUpdate")).FullName;
		string text = Path.Combine(fullName, Guid.NewGuid().ToString("N") + ".exe");
		File.Copy(currentSetup, text);
		using Process process = Process.GetCurrentProcess();
		string arguments = "--setup-continue --wait-pid=" + process.Id + " " + QuotePathArgument("--target=", destination) + " " + QuotePathArgument("--profile-dir=", profile) + (quiet ? " --silent" : "") + (shortcuts ? "" : " --no-shortcut") + (launch ? " --launch" : "");
		ProcessStartInfo processStartInfo = new ProcessStartInfo(text, arguments);
		processStartInfo.WorkingDirectory = fullName;
		processStartInfo.UseShellExecute = false;
		Process.Start(processStartInfo);
	}

	private static void Install(string root, bool shortcuts)
	{
		if (IsRunning(root))
		{
			throw new IOException("Закройте лаунчер и запустите установщик ещё раз.");
		}
		if (Directory.Exists(root) && ((File.GetAttributes(root) & FileAttributes.ReparsePoint) != 0 || (!IsLauncher(root) && Directory.EnumerateFileSystemEntries(root).Any())))
		{
			throw new IOException("Выберите пустую папку или папку установленного лаунчера Starfall.");
		}
		string directoryName = Path.GetDirectoryName(root);
		Directory.CreateDirectory(directoryName);
		string text = Path.Combine(directoryName, ".starfall-stage-" + Guid.NewGuid().ToString("N"));
		Directory.CreateDirectory(text);
		try
		{
			using (Stream stream = Assembly.GetExecutingAssembly().GetManifestResourceStream("starfall.payload"))
			{
				using ZipArchive zipArchive = new ZipArchive(stream, ZipArchiveMode.Read);
				string value = text + Path.DirectorySeparatorChar;
				foreach (ZipArchiveEntry entry in zipArchive.Entries)
				{
					string fullPath = Path.GetFullPath(Path.Combine(text, entry.FullName.Replace('/', Path.DirectorySeparatorChar)));
					if (!fullPath.StartsWith(value, StringComparison.OrdinalIgnoreCase))
					{
						throw new InvalidDataException("Некорректный путь в пакете.");
					}
					if (string.IsNullOrEmpty(entry.Name))
					{
						Directory.CreateDirectory(fullPath);
						continue;
					}
					Directory.CreateDirectory(Path.GetDirectoryName(fullPath));
					entry.ExtractToFile(fullPath);
				}
			}
			if (!File.Exists(Path.Combine(text, "starfall-release.txt")) || !IsLauncher(text) || !File.Exists(Path.Combine(text, "StarfallStart.exe")))
			{
				throw new InvalidDataException("Установочный пакет неполон.");
			}
			string text2 = null;
			if (Directory.Exists(root))
			{
				if (IsLauncher(root))
				{
					CopyMissing(root, text);
					text2 = Path.Combine(directoryName, "Starfall-backup-" + DateTime.Now.ToString("yyyyMMdd-HHmmss") + "-" + Guid.NewGuid().ToString("N").Substring(0, 6));
					Directory.Move(root, text2);
				}
				else
				{
					Directory.Delete(root, recursive: false);
				}
			}
			try
			{
				Directory.Move(text, root);
				PruneBackups(directoryName, text2);
			}
			catch
			{
				if (text2 != null && !Directory.Exists(root))
				{
					Directory.Move(text2, root);
				}
				throw;
			}
		}
		finally
		{
			if (string.Equals(Path.GetDirectoryName(Path.GetFullPath(text)), directoryName, StringComparison.OrdinalIgnoreCase) && Directory.Exists(text))
			{
				Directory.Delete(text, recursive: true);
			}
		}
		if (!shortcuts)
		{
			return;
		}
		try
		{
			using RegistryKey registryKey = Registry.CurrentUser.CreateSubKey("Software\\Starfall\\Launcher");
			registryKey.SetValue("InstallLocation", root);
		}
		catch (UnauthorizedAccessException)
		{
		}
		catch (IOException)
		{
		}
		catch (SecurityException)
		{
		}
		RegisterUninstall(root);
		try
		{
			CreateShortcut(root);
		}
		catch (Exception)
		{
			MessageBox.Show("Starfall установлен. Для запуска откройте StarfallStart.exe в папке установки.", "Starfall", MessageBoxButtons.OK, MessageBoxIcon.Asterisk);
		}
	}

	private static void CreateShortcut(string directory)
	{
		Type typeFromProgID = Type.GetTypeFromProgID("WScript.Shell", throwOnError: true);
		dynamic val = Activator.CreateInstance(typeFromProgID);
		string folderPath = Environment.GetFolderPath(Environment.SpecialFolder.Programs);
		dynamic val2 = val.CreateShortcut(Path.Combine(folderPath, "Starfall.lnk"));
		val2.TargetPath = Path.Combine(directory, "StarfallStart.exe");
		val2.IconLocation = Path.Combine(directory, "StarfallLauncher.exe") + ",0";
		val2.WorkingDirectory = directory;
		val2.Save();
	}

	private static void CopyMissing(string source, string destination)
	{
		if ((File.GetAttributes(source) & FileAttributes.ReparsePoint) != 0)
		{
			return;
		}
		Directory.CreateDirectory(destination);
		foreach (string item in Directory.EnumerateFiles(source))
		{
			string text = Path.Combine(destination, Path.GetFileName(item));
			if (!File.Exists(text) && !Directory.Exists(text) && (File.GetAttributes(item) & FileAttributes.ReparsePoint) == 0)
			{
				File.Copy(item, text, overwrite: false);
			}
		}
		foreach (string item2 in Directory.EnumerateDirectories(source))
		{
			string text2 = Path.Combine(destination, Path.GetFileName(item2));
			if (!File.Exists(text2))
			{
				CopyMissing(item2, text2);
			}
		}
	}
}
