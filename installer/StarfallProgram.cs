using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Net;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Security;
using System.Text.RegularExpressions;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Win32;

internal static class StarfallProgram
{
	private const string UpdateRepo = "nikoloz1502/starfall-client";
	private const string Marker = "starfall-release.txt";
	private const string InstallKey = "Software\\Starfall\\Launcher";
	private const string UninstallKey = "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\";

	private static readonly string SetupVersion =
		(Assembly.GetExecutingAssembly().GetCustomAttribute<AssemblyInformationalVersionAttribute>()?.InformationalVersion ?? "1.4.8.0").Split('+')[0];

	[STAThread]
	private static int Main(string[] args)
	{
		Application.EnableVisualStyles();
		Application.SetCompatibleTextRenderingDefault(false);
		ServicePointManager.SecurityProtocol = SecurityProtocolType.Tls12;

		if (args.Length >= 2 && args[0].Equals("/update", StringComparison.OrdinalIgnoreCase))
		{
			WaitForLauncherExit(args[1].Trim().Trim('"'));
			args = new[] { "--silent", "--launch", "--target=" + args[1].Trim().Trim('"') };
		}

		string profileArg = args.FirstOrDefault(s => s.StartsWith("--profile-dir=", StringComparison.Ordinal));
		string profile = profileArg == null ? ExistingClient.DefaultProfile() : Path.GetFullPath(profileArg.Substring(14));
		bool silent = args.Contains("--silent");
		bool shortcuts = !args.Contains("--no-shortcut");
		bool launchFlag = args.Contains("--launch");
		string targetArg = args.FirstOrDefault(s => s.StartsWith("--target=", StringComparison.Ordinal));
		bool setupContinue = targetArg != null && args.Contains("--setup-continue");
		string destination = null;

		try
		{
			destination = targetArg == null ? DetectDestination() : NormalizeDestination(targetArg.Substring(9));
			WaitForStarter(args);

			if (!silent && !setupContinue)
			{
				using var form = new CosmicSetupForm(destination, profile, shortcuts);
				Application.Run(form);
				return form.ExitCode;
			}

			string location = Assembly.GetExecutingAssembly().Location;
			if (location.StartsWith(destination + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
			{
				ContinueFromTemp(location, destination, profile, silent, shortcuts, launchFlag);
				return 0;
			}

			EnsureWorkingDirOutside(destination);
			Install(destination, shortcuts, desktopShortcut: false, null);
			ApplyInstalledClient(destination, profile);
			if (!silent || launchFlag)
			{
				StartLauncher(destination);
			}
			return 0;
		}
		catch (Exception ex)
		{
			if (!silent || launchFlag)
			{
				MessageBox.Show("Установка Starfall не завершилась.\n" + ex.Message, "Starfall", MessageBoxButtons.OK, MessageBoxIcon.Error);
			}
			if (launchFlag && destination != null && IsLauncher(destination))
			{
				StartLauncher(destination);
			}
			return 1;
		}
	}

	internal static void EnsureWorkingDirOutside(string destination)
	{
		string cur = Environment.CurrentDirectory.TrimEnd(Path.DirectorySeparatorChar);
		if (string.Equals(cur, destination, StringComparison.OrdinalIgnoreCase)
			|| cur.StartsWith(destination + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
		{
			Environment.CurrentDirectory = Path.GetDirectoryName(destination);
		}
	}

	internal static void ApplyInstalledClient(string root, string profile)
	{
		try { ExistingClient.ApplyBundled(root, profile); }
		catch (IOException) { }
		catch (UnauthorizedAccessException) { }
		catch (ArgumentException) { }
	}

	private static bool IsRunning(string directory)
	{
		string b = Path.Combine(directory, "StarfallLauncher.exe");
		foreach (Process process in Process.GetProcessesByName("StarfallLauncher"))
		{
			try
			{
				if (string.Equals(process.MainModule.FileName, b, StringComparison.OrdinalIgnoreCase)) return true;
			}
			catch (Win32Exception) { }
			catch (InvalidOperationException) { }
			finally { process.Dispose(); }
		}
		return false;
	}

	internal static void StartLauncher(string directory)
	{
		Process.Start(new ProcessStartInfo(Path.Combine(directory, "StarfallLauncher.exe"))
		{
			WorkingDirectory = directory,
			UseShellExecute = true
		});
	}

	private static string QuotePathArgument(string option, string path)
		=> "\"" + Regex.Replace(option + path, "\\\\+$", "$0$0") + "\"";

	internal static bool IsLauncher(string root)
		=> !string.IsNullOrWhiteSpace(root)
		&& File.Exists(Path.Combine(root, "StarfallLauncher.exe"))
		&& File.Exists(Path.Combine(root, "StarfallLauncher.dll"))
		&& File.Exists(Path.Combine(root, "wwwroot", "index.html"));

	internal static string NormalizeDestination(string input)
	{
		if (string.IsNullOrWhiteSpace(input) || !Path.IsPathRooted(input))
			throw new IOException("Укажите полный путь к папке Starfall.");
		string fullPath = Path.GetFullPath(input.Trim());
		if (string.Equals(Path.GetPathRoot(fullPath), fullPath, StringComparison.OrdinalIgnoreCase))
			throw new IOException("Выберите папку для Starfall внутри диска.");
		return fullPath.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar);
	}

	private static string ExistingLocation(RegistryKey hive, string path)
	{
		try
		{
			using RegistryKey key = hive.OpenSubKey(path);
			if (key == null) return null;
			foreach (string name in new[] { "InstallLocation", "Inno Setup: App Path" })
			{
				string text = key.GetValue(name) as string;
				if (!string.IsNullOrWhiteSpace(text) && IsLauncher(text))
					return NormalizeDestination(text);
			}
		}
		catch (IOException) { }
		catch (ArgumentException) { }
		catch (UnauthorizedAccessException) { }
		catch (SecurityException) { }
		return null;
	}

	private static string DetectDestination()
	{
		string existing = ExistingLocation(Registry.CurrentUser, InstallKey);
		if (existing != null) return existing;

		foreach (RegistryKey hive in new[] { Registry.CurrentUser, Registry.LocalMachine })
		{
			foreach (string sub in new[] { "StarfallLauncher", "StarfallLauncher_is1", "Starfall", "Starfall_is1" })
			{
				string hit = ExistingLocation(hive, UninstallKey + sub)
					?? ExistingLocation(hive, UninstallKey.Replace("Software\\", "Software\\WOW6432Node\\") + sub);
				if (hit != null) return hit;
			}
		}

		string localAppData = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
		string def = Path.Combine(localAppData, "Programs", "Starfall");
		string baseDir = AppDomain.CurrentDomain.BaseDirectory;
		if (IsLauncher(baseDir)) return NormalizeDestination(baseDir);

		foreach (string candidate in new[]
		{
			def,
			Path.Combine(localAppData, "Programs", "StarfallLauncher"),
			Path.Combine(localAppData, "StarfallLauncher")
		})
		{
			if (IsLauncher(candidate)) return candidate;
		}
		return def;
	}

	private static void WaitForLauncherExit(string directory)
	{
		for (int i = 0; i < 60 && IsRunning(directory.TrimEnd(Path.DirectorySeparatorChar)); i++)
			System.Threading.Thread.Sleep(500);
	}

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
		string arg = args.FirstOrDefault(s => s.StartsWith("--wait-pid=", StringComparison.Ordinal));
		if (arg == null || !int.TryParse(arg.Substring(11), out int pid)) return;
		try
		{
			using Process p = Process.GetProcessById(pid);
			if (!p.WaitForExit(15000)) throw new IOException("Закройте предыдущий запуск Starfall.");
		}
		catch (ArgumentException) { }
	}

	internal static void ContinueFromTemp(string currentSetup, string destination, string profile, bool quiet, bool shortcuts, bool launch)
	{
		string tempDir = Directory.CreateDirectory(Path.Combine(Path.GetTempPath(), "StarfallUpdate")).FullName;
		string copy = Path.Combine(tempDir, Guid.NewGuid().ToString("N") + ".exe");
		File.Copy(currentSetup, copy);
		using Process self = Process.GetCurrentProcess();
		string arguments = "--setup-continue --wait-pid=" + self.Id + " "
			+ QuotePathArgument("--target=", destination) + " "
			+ QuotePathArgument("--profile-dir=", profile)
			+ (quiet ? " --silent" : "")
			+ (shortcuts ? "" : " --no-shortcut")
			+ (launch ? " --launch" : "");
		Process.Start(new ProcessStartInfo(copy, arguments)
		{
			WorkingDirectory = tempDir,
			UseShellExecute = false
		});
	}

	internal static void Install(string root, bool shortcuts, bool desktopShortcut, Action<int, string> progress)
	{
		progress?.Invoke(4, "Проверка папки установки…");
		if (IsRunning(root))
			throw new IOException("Закройте лаунчер и запустите установщик ещё раз.");
		if (Directory.Exists(root) && ((File.GetAttributes(root) & FileAttributes.ReparsePoint) != 0 || (!IsLauncher(root) && Directory.EnumerateFileSystemEntries(root).Any())))
			throw new IOException("Выберите пустую папку или папку установленного лаунчера Starfall.");

		string parent = Path.GetDirectoryName(root);
		Directory.CreateDirectory(parent);
		string stage = Path.Combine(parent, ".starfall-stage-" + Guid.NewGuid().ToString("N"));
		Directory.CreateDirectory(stage);

		try
		{
			progress?.Invoke(10, "Распаковка Starfall Launcher и клиента 1.21.11…");
			using (Stream stream = Assembly.GetExecutingAssembly().GetManifestResourceStream("starfall.payload"))
			{
				using ZipArchive zip = new ZipArchive(stream, ZipArchiveMode.Read);
				string prefix = stage + Path.DirectorySeparatorChar;
				int total = Math.Max(1, zip.Entries.Count);
				int done = 0;
				foreach (ZipArchiveEntry entry in zip.Entries)
				{
					string fullPath = Path.GetFullPath(Path.Combine(stage, entry.FullName.Replace('/', Path.DirectorySeparatorChar)));
					if (!fullPath.StartsWith(prefix, StringComparison.OrdinalIgnoreCase))
						throw new InvalidDataException("Некорректный путь в пакете.");
					if (string.IsNullOrEmpty(entry.Name))
					{
						Directory.CreateDirectory(fullPath);
					}
					else
					{
						Directory.CreateDirectory(Path.GetDirectoryName(fullPath));
						entry.ExtractToFile(fullPath);
					}
					done++;
					if (done % 4 == 0 || done == total)
					{
						int pct = 10 + (int)(done * 72.0 / total);
						progress?.Invoke(pct, "Распаковка файлов (" + done + " / " + total + ")…");
					}
				}
			}

			if (!File.Exists(Path.Combine(stage, Marker)) || !IsLauncher(stage) || !File.Exists(Path.Combine(stage, "StarfallStart.exe")))
				throw new InvalidDataException("Установочный пакет неполон.");

			progress?.Invoke(86, "Применение установки…");
			string backup = null;
			if (Directory.Exists(root))
			{
				if (IsLauncher(root))
				{
					CopyMissing(root, stage);
					backup = Path.Combine(parent, "Starfall-backup-" + DateTime.Now.ToString("yyyyMMdd-HHmmss") + "-" + Guid.NewGuid().ToString("N").Substring(0, 6));
					Directory.Move(root, backup);
				}
				else
				{
					Directory.Delete(root, recursive: false);
				}
			}

			try
			{
				Directory.Move(stage, root);
				PruneBackups(parent, backup);
			}
			catch
			{
				if (backup != null && !Directory.Exists(root)) Directory.Move(backup, root);
				throw;
			}
		}
		finally
		{
			if (string.Equals(Path.GetDirectoryName(Path.GetFullPath(stage)), parent, StringComparison.OrdinalIgnoreCase) && Directory.Exists(stage))
				Directory.Delete(stage, recursive: true);
		}

		if (!shortcuts)
		{
			progress?.Invoke(100, "Готово!");
			return;
		}

		progress?.Invoke(93, "Создание ярлыков и регистрация…");
		try
		{
			using RegistryKey reg = Registry.CurrentUser.CreateSubKey(InstallKey);
			reg.SetValue("InstallLocation", root);
		}
		catch (UnauthorizedAccessException) { }
		catch (IOException) { }
		catch (SecurityException) { }

		RegisterUninstall(root);
		try
		{
			CreateShortcut(root, Environment.GetFolderPath(Environment.SpecialFolder.Programs), "Starfall.lnk");
			if (desktopShortcut)
			{
				CreateShortcut(root, Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), "Starfall Launcher.lnk");
			}
		}
		catch (Exception) { }

		progress?.Invoke(100, "Установка завершена!");
	}

	private static void CreateShortcut(string directory, string folder, string name)
	{
		Type shellType = Type.GetTypeFromProgID("WScript.Shell", throwOnError: true);
		dynamic shell = Activator.CreateInstance(shellType);
		dynamic lnk = shell.CreateShortcut(Path.Combine(folder, name));
		lnk.TargetPath = Path.Combine(directory, "StarfallStart.exe");
		lnk.IconLocation = Path.Combine(directory, "StarfallLauncher.exe") + ",0";
		lnk.WorkingDirectory = directory;
		lnk.Save();
	}

	private static void CopyMissing(string source, string destination)
	{
		if ((File.GetAttributes(source) & FileAttributes.ReparsePoint) != 0) return;
		Directory.CreateDirectory(destination);
		foreach (string file in Directory.EnumerateFiles(source))
		{
			string target = Path.Combine(destination, Path.GetFileName(file));
			if (!File.Exists(target) && !Directory.Exists(target) && (File.GetAttributes(file) & FileAttributes.ReparsePoint) == 0)
				File.Copy(file, target, overwrite: false);
		}
		foreach (string dir in Directory.EnumerateDirectories(source))
		{
			string target = Path.Combine(destination, Path.GetFileName(dir));
			if (!File.Exists(target)) CopyMissing(dir, target);
		}
	}

	// =========================================================================
	// COSMIC PREMIUM MINIMALISM SETUP WIZARD UI
	// =========================================================================
	private sealed class CosmicSetupForm : Form
	{
		[DllImport("user32.dll")] private static extern bool ReleaseCapture();
		[DllImport("user32.dll")] private static extern IntPtr SendMessage(IntPtr hWnd, int msg, int wParam, int lParam);
		[DllImport("dwmapi.dll")] private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int attrValue, int attrSize);

		private static readonly Color BgDark = Color.FromArgb(10, 13, 22);
		private static readonly Color BgBody = Color.FromArgb(13, 17, 29);
		private static readonly Color BgFooter = Color.FromArgb(9, 12, 20);
		private static readonly Color BgInput = Color.FromArgb(20, 26, 42);
		private static readonly Color BorderSubtle = Color.FromArgb(38, 48, 72);
		private static readonly Color Accent1 = Color.FromArgb(124, 156, 255);
		private static readonly Color Accent2 = Color.FromArgb(181, 123, 255);
		private static readonly Color TextMain = Color.FromArgb(242, 245, 252);
		private static readonly Color TextSub = Color.FromArgb(154, 165, 190);
		private static readonly Color TextMuted = Color.FromArgb(104, 116, 145);

		private readonly string profileDir;
		private readonly bool allowShortcuts;
		private readonly Image logoImage;
		private readonly Timer animTimer;
		private readonly (float x, float y, float r, float phase)[] stars;
		private float animTime;

		private readonly TextBox pathBox;
		private readonly CosmicButton browseBtn;
		private readonly CosmicCheck desktopCheck;
		private readonly CosmicCheck launchCheck;
		private readonly CosmicButton installBtn;
		private readonly CosmicButton cancelBtn;

		private Rectangle closeRect = new Rectangle(598, 12, 30, 28);
		private bool closeHover;
		private bool installing;
		private bool isUpdate;
		private int progressValue;
		private string progressText = "";

		public int ExitCode { get; private set; } = 0;

		public CosmicSetupForm(string initialDestination, string profile, bool shortcuts)
		{
			profileDir = profile;
			allowShortcuts = shortcuts;

			Text = "Starfall Setup " + SetupVersion;
			Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
			FormBorderStyle = FormBorderStyle.None;
			StartPosition = FormStartPosition.CenterScreen;
			ClientSize = new Size(640, 434);
			BackColor = BgDark;
			DoubleBuffered = true;
			Font = new Font("Segoe UI", 9.5f);

			try
			{
				using Stream s = Assembly.GetExecutingAssembly().GetManifestResourceStream("starfall.logo");
				if (s != null) logoImage = Image.FromStream(s);
			}
			catch { }

			var rnd = new Random(1337);
			stars = Enumerable.Range(0, 48).Select(_ => (
				(float)rnd.NextDouble() * 640f,
				(float)rnd.NextDouble() * 164f,
				0.8f + (float)rnd.NextDouble() * 1.6f,
				(float)(rnd.NextDouble() * Math.PI * 2)
			)).ToArray();

			// Path textbox inside dark painted frame
			pathBox = new TextBox
			{
				Left = 36,
				Top = 232,
				Width = 446,
				BorderStyle = BorderStyle.None,
				BackColor = BgInput,
				ForeColor = TextMain,
				Font = new Font("Segoe UI", 10f),
				Text = initialDestination
			};
			pathBox.TextChanged += (_, _) => RefreshMode();

			browseBtn = new CosmicButton
			{
				Left = 502,
				Top = 222,
				Width = 110,
				Height = 36,
				Text = "Обзор…",
				Primary = false
			};
			browseBtn.Click += OnBrowse;

			desktopCheck = new CosmicCheck
			{
				Left = 28,
				Top = 282,
				Width = 320,
				Height = 26,
				Text = "Создать ярлык на рабочем столе",
				Checked = shortcuts,
				Visible = shortcuts
			};

			launchCheck = new CosmicCheck
			{
				Left = 28,
				Top = shortcuts ? 314 : 282,
				Width = 320,
				Height = 26,
				Text = "Запустить Starfall после установки",
				Checked = true
			};

			cancelBtn = new CosmicButton
			{
				Left = 362,
				Top = 376,
				Width = 104,
				Height = 38,
				Text = "Отмена",
				Primary = false
			};
			cancelBtn.Click += (_, _) => { if (!installing) Close(); };

			installBtn = new CosmicButton
			{
				Left = 476,
				Top = 376,
				Width = 136,
				Height = 38,
				Text = "Установить",
				Primary = true
			};
			installBtn.Click += OnInstallClick;

			Controls.AddRange(new Control[] { pathBox, browseBtn, desktopCheck, launchCheck, cancelBtn, installBtn });

			animTimer = new Timer { Interval = 33 };
			animTimer.Tick += (_, _) =>
			{
				animTime += 0.033f;
				Invalidate(new Rectangle(0, 0, Width, 170));
				if (installing) Invalidate(new Rectangle(24, 270, Width - 48, 86));
			};
			animTimer.Start();

			HandleCreated += (_, _) =>
			{
				try
				{
					int dark = 1;
					DwmSetWindowAttribute(Handle, 20, ref dark, sizeof(int));
					int corner = 2;
					DwmSetWindowAttribute(Handle, 33, ref corner, sizeof(int));
					int border = 0x00483026;
					DwmSetWindowAttribute(Handle, 34, ref border, sizeof(int));
				}
				catch { }
			};

			RefreshMode();
		}

		protected override void Dispose(bool disposing)
		{
			if (disposing)
			{
				animTimer?.Dispose();
				logoImage?.Dispose();
			}
			base.Dispose(disposing);
		}

		private void RefreshMode()
		{
			isUpdate = IsLauncher(pathBox.Text);
			installBtn.Text = isUpdate ? "Обновить" : "Установить";
			installBtn.Enabled = !string.IsNullOrWhiteSpace(pathBox.Text) && !installing;
			Invalidate(new Rectangle(0, 166, Width, 110));
		}

		private void OnBrowse(object sender, EventArgs e)
		{
			if (installing) return;
			using var dlg = new FolderBrowserDialog
			{
				Description = "Выберите папку установки Starfall",
				ShowNewFolderButton = true
			};
			if (Directory.Exists(pathBox.Text)) dlg.SelectedPath = pathBox.Text;
			if (dlg.ShowDialog(this) == DialogResult.OK) pathBox.Text = dlg.SelectedPath;
		}

		private async void OnInstallClick(object sender, EventArgs e)
		{
			if (installing) return;
			string destination;
			try { destination = NormalizeDestination(pathBox.Text); }
			catch (Exception ex)
			{
				MessageBox.Show(ex.Message, "Starfall", MessageBoxButtons.OK, MessageBoxIcon.Warning);
				return;
			}

			string selfExe = Assembly.GetExecutingAssembly().Location;
			if (selfExe.StartsWith(destination + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
			{
				ContinueFromTemp(selfExe, destination, profileDir, false, allowShortcuts, launchCheck.Checked);
				Close();
				return;
			}

			installing = true;
			pathBox.Enabled = false;
			browseBtn.Enabled = false;
			desktopCheck.Visible = false;
			launchCheck.Visible = false;
			cancelBtn.Enabled = false;
			installBtn.Enabled = false;
			installBtn.Text = "Установка…";
			progressValue = 2;
			progressText = "Подготовка…";
			Invalidate();

			bool wantDesktop = allowShortcuts && desktopCheck.Checked;
			bool wantLaunch = launchCheck.Checked;

			try
			{
				await Task.Run(() =>
				{
					EnsureWorkingDirOutside(destination);
					Install(destination, allowShortcuts, wantDesktop, (pct, msg) =>
					{
						if (!IsDisposed)
						{
							BeginInvoke((Action)(() =>
							{
								progressValue = pct;
								progressText = msg;
								Invalidate(new Rectangle(24, 270, Width - 48, 86));
							}));
						}
					});
					ApplyInstalledClient(destination, profileDir);
				});

				progressValue = 100;
				progressText = "Готово! Запуск Starfall…";
				Invalidate();
				await Task.Delay(380);
				if (wantLaunch) StartLauncher(destination);
				ExitCode = 0;
				Close();
			}
			catch (Exception ex)
			{
				installing = false;
				pathBox.Enabled = true;
				browseBtn.Enabled = true;
				desktopCheck.Visible = allowShortcuts;
				launchCheck.Visible = true;
				cancelBtn.Enabled = true;
				RefreshMode();
				Invalidate();
				MessageBox.Show("Установка Starfall не завершилась.\n\n" + ex.Message, "Starfall", MessageBoxButtons.OK, MessageBoxIcon.Error);
				ExitCode = 1;
			}
		}

		protected override void OnMouseDown(MouseEventArgs e)
		{
			base.OnMouseDown(e);
			if (e.Button != MouseButtons.Left) return;
			if (closeRect.Contains(e.Location))
			{
				if (!installing) Close();
				return;
			}
			if (e.Y < 168)
			{
				ReleaseCapture();
				SendMessage(Handle, 0xA1, 0x2, 0);
			}
		}

		protected override void OnMouseMove(MouseEventArgs e)
		{
			base.OnMouseMove(e);
			bool over = closeRect.Contains(e.Location);
			if (over != closeHover)
			{
				closeHover = over;
				Cursor = over ? Cursors.Hand : Cursors.Default;
				Invalidate(closeRect);
			}
		}

		protected override void OnPaint(PaintEventArgs e)
		{
			Graphics g = e.Graphics;
			g.SmoothingMode = SmoothingMode.AntiAlias;
			g.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;

			// 1. Header background: deep cosmic gradient + nebula glow
			var headerRect = new Rectangle(0, 0, Width, 168);
			using (var hBrush = new LinearGradientBrush(headerRect, Color.FromArgb(10, 14, 26), Color.FromArgb(18, 24, 46), 25f))
				g.FillRectangle(hBrush, headerRect);

			PaintNebula(g, 90, 40, 260, Color.FromArgb(52, 124, 156, 255));
			PaintNebula(g, 520, 120, 220, Color.FromArgb(44, 181, 123, 255));

			// Twinkling starfield
			foreach (var st in stars)
			{
				float a = 0.32f + 0.68f * (0.5f + 0.5f * (float)Math.Sin(animTime * 2.1f + st.phase));
				using var sb = new SolidBrush(Color.FromArgb((int)(a * 210), 225, 236, 255));
				g.FillEllipse(sb, st.x, st.y, st.r, st.r);
			}

			// Logo glass emblem
			var logoBox = new Rectangle(28, 46, 74, 74);
			using (GraphicsPath lp = RoundedRect(logoBox, 18))
			using (var lbg = new LinearGradientBrush(logoBox, Color.FromArgb(42, 124, 156, 255), Color.FromArgb(24, 181, 123, 255), 135f))
			using (var lpen = new Pen(Color.FromArgb(110, 165, 195, 255), 1.2f))
			{
				g.FillPath(lbg, lp);
				g.DrawPath(lpen, lp);
			}
			if (logoImage != null)
			{
				g.InterpolationMode = InterpolationMode.HighQualityBicubic;
				g.DrawImage(logoImage, new Rectangle(38, 56, 54, 54));
			}

			// Header title, version pill & subtitle
			using (var fTitle = new Font("Segoe UI", 21f, FontStyle.Bold))
			using (var bMain = new SolidBrush(TextMain))
				g.DrawString("STARFALL", fTitle, bMain, 118, 44);

			string verPill = "v" + SetupVersion + " · MC 1.21.11";
			using (var fPill = new Font("Segoe UI", 8.5f, FontStyle.Bold))
			{
				SizeF sz = g.MeasureString(verPill, fPill);
				var pr = new RectangleF(120, 86, sz.Width + 16, 20);
				using GraphicsPath pp = RoundedRect(Rectangle.Round(pr), 10);
				using var pbg = new SolidBrush(Color.FromArgb(46, 124, 156, 255));
				using var ppen = new Pen(Color.FromArgb(115, 124, 156, 255), 1f);
				using var ptb = new SolidBrush(Color.FromArgb(196, 214, 255));
				g.FillPath(pbg, pp);
				g.DrawPath(ppen, pp);
				g.DrawString(verPill, fPill, ptb, pr.X + 8, pr.Y + 2.5f);
			}

			using (var fSub = new Font("Segoe UI", 9.5f))
			using (var bSub = new SolidBrush(TextSub))
				g.DrawString("Клиент Minecraft нового поколения, сборки, моды и шейдеры.", fSub, bSub, 120, 115);

			// Close button
			using (GraphicsPath cp = RoundedRect(closeRect, 8))
			using (var cbg = new SolidBrush(closeHover ? Color.FromArgb(224, 72, 82) : Color.FromArgb(28, 255, 255, 255)))
				g.FillPath(cbg, cp);
			using (var xpen = new Pen(closeHover ? Color.White : TextSub, 1.5f))
			{
				int cx = closeRect.X + closeRect.Width / 2;
				int cy = closeRect.Y + closeRect.Height / 2;
				g.DrawLine(xpen, cx - 4, cy - 4, cx + 4, cy + 4);
				g.DrawLine(xpen, cx + 4, cy - 4, cx - 4, cy + 4);
			}

			// Accent separator beam
			using (var beam = new LinearGradientBrush(new Rectangle(0, 167, Width, 2), Color.Transparent, Color.Transparent, 0f))
			{
				beam.InterpolationColors = new ColorBlend
				{
					Colors = new[] { BorderSubtle, Accent1, Accent2, BorderSubtle },
					Positions = new[] { 0f, 0.35f, 0.65f, 1f }
				};
				g.FillRectangle(beam, 0, 167, Width, 2);
			}

			// 2. Body
			using (var bodyBrush = new SolidBrush(BgBody))
				g.FillRectangle(bodyBrush, 0, 169, Width, 190);

			// Mode header & label
			string modeTitle = isUpdate ? "Обновление существующего лаунчера" : "Папка установки";
			using (var fLbl = new Font("Segoe UI Semibold", 9.5f))
			using (var bMain = new SolidBrush(TextMain))
				g.DrawString(modeTitle, fLbl, bMain, 28, 192);

			string modeHint = isUpdate ? "Сборки и профили будут сохранены" : "Рекомендуется путь по умолчанию";
			using (var fHint = new Font("Segoe UI", 8.5f))
			using (var bMuted = new SolidBrush(TextMuted))
			{
				SizeF hz = g.MeasureString(modeHint, fHint);
				g.DrawString(modeHint, fHint, bMuted, Width - 28 - hz.Width, 194);
			}

			// Input container around TextBox
			var inputRect = new Rectangle(28, 222, 464, 36);
			using (GraphicsPath ip = RoundedRect(inputRect, 10))
			using (var ibg = new SolidBrush(BgInput))
			using (var ipen = new Pen(pathBox.Focused ? Accent1 : BorderSubtle, 1.2f))
			{
				g.FillPath(ibg, ip);
				g.DrawPath(ipen, ip);
			}

			// Live progress bar when installing
			if (installing)
			{
				using (var fProg = new Font("Segoe UI Semibold", 9.5f))
				using (var bMain = new SolidBrush(TextMain))
				using (var bAcc = new SolidBrush(Accent1))
				{
					g.DrawString(progressText, fProg, bMain, 28, 284);
					string pct = progressValue + "%";
					SizeF pz = g.MeasureString(pct, fProg);
					g.DrawString(pct, fProg, bAcc, Width - 28 - pz.Width, 284);
				}

				var track = new Rectangle(28, 312, Width - 56, 10);
				using (GraphicsPath tp = RoundedRect(track, 5))
				using (var tbg = new SolidBrush(Color.FromArgb(26, 33, 52)))
					g.FillPath(tbg, tp);

				int fw = Math.Max(10, (int)(track.Width * Math.Max(0, Math.Min(100, progressValue)) / 100.0));
				var fill = new Rectangle(track.X, track.Y, fw, track.Height);
				using (GraphicsPath fp = RoundedRect(fill, 5))
				using (var fbg = new LinearGradientBrush(track, Accent1, Accent2, 0f))
					g.FillPath(fbg, fp);
			}

			// 3. Footer
			using (var footBrush = new SolidBrush(BgFooter))
				g.FillRectangle(footBrush, 0, 359, Width, Height - 359);
			using (var fLine = new Pen(Color.FromArgb(28, 36, 56), 1f))
				g.DrawLine(fLine, 0, 359, Width, 359);

			using (var fFoot = new Font("Segoe UI", 8.5f))
			using (var bMuted = new SolidBrush(TextMuted))
				g.DrawString("Java и Minecraft скачаются сами при первом запуске.", fFoot, bMuted, 28, 388);

			// Crisp outer hairline frame
			using (var outer = new Pen(Color.FromArgb(52, 66, 98), 1f))
				g.DrawRectangle(outer, 0, 0, Width - 1, Height - 1);
		}

		private static void PaintNebula(Graphics g, int cx, int cy, int radius, Color center)
		{
			var rect = new Rectangle(cx - radius, cy - radius, radius * 2, radius * 2);
			using var path = new GraphicsPath();
			path.AddEllipse(rect);
			using var pgb = new PathGradientBrush(path)
			{
				CenterColor = center,
				SurroundColors = new[] { Color.Transparent }
			};
			g.FillPath(pgb, path);
		}

		internal static GraphicsPath RoundedRect(Rectangle r, int radius)
		{
			var path = new GraphicsPath();
			int d = Math.Max(2, radius * 2);
			path.AddArc(r.X, r.Y, d, d, 180, 90);
			path.AddArc(r.Right - d, r.Y, d, d, 270, 90);
			path.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90);
			path.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
			path.CloseFigure();
			return path;
		}
	}

	private sealed class CosmicButton : Control
	{
		private bool hovered;
		private bool pressed;
		public bool Primary { get; set; }

		public CosmicButton()
		{
			DoubleBuffered = true;
			Cursor = Cursors.Hand;
			Font = new Font("Segoe UI Semibold", 9.5f);
		}

		protected override void OnMouseEnter(EventArgs e) { hovered = true; Invalidate(); base.OnMouseEnter(e); }
		protected override void OnMouseLeave(EventArgs e) { hovered = false; pressed = false; Invalidate(); base.OnMouseLeave(e); }
		protected override void OnMouseDown(MouseEventArgs e) { if (e.Button == MouseButtons.Left) { pressed = true; Invalidate(); } base.OnMouseDown(e); }
		protected override void OnMouseUp(MouseEventArgs e) { pressed = false; Invalidate(); base.OnMouseUp(e); }

		protected override void OnPaint(PaintEventArgs e)
		{
			Graphics g = e.Graphics;
			g.SmoothingMode = SmoothingMode.AntiAlias;
			g.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;
			var rect = new Rectangle(0, 0, Width - 1, Height - 1);
			using GraphicsPath p = CosmicSetupForm.RoundedRect(rect, 10);

			if (Primary)
			{
				Color c1 = !Enabled ? Color.FromArgb(62, 74, 108) : pressed ? Color.FromArgb(104, 134, 232) : hovered ? Color.FromArgb(142, 172, 255) : Color.FromArgb(124, 156, 255);
				Color c2 = !Enabled ? Color.FromArgb(80, 68, 114) : pressed ? Color.FromArgb(156, 102, 232) : hovered ? Color.FromArgb(196, 142, 255) : Color.FromArgb(181, 123, 255);
				using var br = new LinearGradientBrush(rect, c1, c2, 18f);
				g.FillPath(br, p);
				using var rim = new Pen(Color.FromArgb(95, 255, 255, 255), 1f);
				g.DrawPath(rim, p);
			}
			else
			{
				Color bg = !Enabled ? Color.FromArgb(18, 22, 34) : pressed ? Color.FromArgb(30, 38, 58) : hovered ? Color.FromArgb(34, 43, 66) : Color.FromArgb(24, 30, 48);
				using var br = new SolidBrush(bg);
				using var pen = new Pen(hovered && Enabled ? Color.FromArgb(124, 156, 255) : Color.FromArgb(46, 58, 86), 1.1f);
				g.FillPath(br, p);
				g.DrawPath(pen, p);
			}

			Color fg = Primary ? Color.FromArgb(10, 14, 24) : (Enabled ? Color.FromArgb(236, 240, 250) : Color.FromArgb(104, 116, 145));
			TextRenderer.DrawText(g, Text, Font, rect, fg, TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter);
		}
	}

	private sealed class CosmicCheck : Control
	{
		private bool hovered;
		private bool isChecked;
		public bool Checked { get => isChecked; set { isChecked = value; Invalidate(); } }

		public CosmicCheck()
		{
			DoubleBuffered = true;
			Cursor = Cursors.Hand;
			Font = new Font("Segoe UI", 9.5f);
		}

		protected override void OnMouseEnter(EventArgs e) { hovered = true; Invalidate(); base.OnMouseEnter(e); }
		protected override void OnMouseLeave(EventArgs e) { hovered = false; Invalidate(); base.OnMouseLeave(e); }
		protected override void OnClick(EventArgs e) { Checked = !Checked; base.OnClick(e); }

		protected override void OnPaint(PaintEventArgs e)
		{
			Graphics g = e.Graphics;
			g.SmoothingMode = SmoothingMode.AntiAlias;
			g.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;

			var box = new Rectangle(1, (Height - 18) / 2, 18, 18);
			using GraphicsPath bp = CosmicSetupForm.RoundedRect(box, 5);
			if (isChecked)
			{
				using var br = new LinearGradientBrush(box, Color.FromArgb(124, 156, 255), Color.FromArgb(181, 123, 255), 135f);
				g.FillPath(br, bp);
				using var ck = new Pen(Color.FromArgb(10, 14, 24), 2.1f) { StartCap = LineCap.Round, EndCap = LineCap.Round, LineJoin = LineJoin.Round };
				g.DrawLines(ck, new[] { new Point(box.X + 4, box.Y + 9), new Point(box.X + 8, box.Y + 13), new Point(box.X + 14, box.Y + 5) });
			}
			else
			{
				using var br = new SolidBrush(Color.FromArgb(20, 26, 42));
				using var pen = new Pen(hovered ? Color.FromArgb(124, 156, 255) : Color.FromArgb(56, 68, 98), 1.3f);
				g.FillPath(br, bp);
				g.DrawPath(pen, bp);
			}

			TextRenderer.DrawText(g, Text, Font, new Rectangle(28, 0, Width - 28, Height), Color.FromArgb(220, 228, 245), TextFormatFlags.VerticalCenter);
		}
	}
}
