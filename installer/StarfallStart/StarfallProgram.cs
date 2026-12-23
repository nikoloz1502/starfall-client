using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.IO;
using System.Linq;
using System.Net;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;

internal static class StarfallProgram
{
	public sealed class Release
	{
		public Asset[] assets { get; set; }
	}

	public sealed class Asset
	{
		public string name { get; set; }

		public string browser_download_url { get; set; }

		public string digest { get; set; }
	}

	private const string UpdateRepo = "nikoloz1502/starfall-client";

	private const string Marker = "starfall-release.txt";

	[STAThread]
	private static int Main(string[] args)
	{
		Application.EnableVisualStyles();
		Application.SetCompatibleTextRenderingDefault(false);
		ServicePointManager.SecurityProtocol = SecurityProtocolType.Tls12;
		string text = args.FirstOrDefault((string s) => s.StartsWith("--profile-dir=", StringComparison.Ordinal));
		string profile = ((text == null) ? ExistingClient.DefaultProfile() : Path.GetFullPath(text.Substring(14)));
		string text2 = AppDomain.CurrentDomain.BaseDirectory.TrimEnd(new char[1] { Path.DirectorySeparatorChar });
		if (ExistingClient.AutoUpdates(profile) && !IsRunning(text2))
		{
			try
			{
				ApplyInstalledClient(text2, profile);
				if (!args.Contains("--offline") && StartUpdate(text2, profile))
				{
					return 0;
				}
			}
			catch (Exception ex)
			{
				try
				{
					File.WriteAllText(Path.Combine(text2, "last-update-error.txt"), ex.Message);
				}
				catch (IOException)
				{
				}
				catch (UnauthorizedAccessException)
				{
				}
			}
		}
		StartLauncher(text2);
		return 0;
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

	private static HttpWebRequest Request(string url, int timeout)
	{
		HttpWebRequest httpWebRequest = (HttpWebRequest)WebRequest.Create(url);
		httpWebRequest.UserAgent = "Starfall-Launcher";
		httpWebRequest.Timeout = timeout;
		httpWebRequest.ReadWriteTimeout = 20000;
		return httpWebRequest;
	}

	private static bool StartUpdate(string root, string profile)
	{
		string path = Path.Combine(root, "starfall-release.txt");
		if (!File.Exists(path) || !Version.TryParse(File.ReadAllText(path).Trim(), out Version result))
		{
			return false;
		}
		HttpWebRequest httpWebRequest = Request("https://api.github.com/repos/nikoloz1502/starfall-client/releases/latest", 5000);
		httpWebRequest.Accept = "application/vnd.github+json";
		Release release;
		try
		{
			using WebResponse webResponse = httpWebRequest.GetResponse();
			using StreamReader streamReader = new StreamReader(webResponse.GetResponseStream());
			release = new JavaScriptSerializer().Deserialize<Release>(streamReader.ReadToEnd());
		}
		catch (WebException ex)
		{
			if (ex.Response is HttpWebResponse { StatusCode: HttpStatusCode.NotFound } httpWebResponse)
			{
				httpWebResponse.Dispose();
				return false;
			}
			throw;
		}
		if (release == null || release.assets == null)
		{
			return false;
		}
		Version newest;
		Asset asset = SelectAsset(release, "^StarfallSetup-(\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?)\\.exe$", result, out newest);
		if (asset == null)
		{
			UpdateClient(root, profile, release);
			return false;
		}
		string fullName = Directory.CreateDirectory(Path.Combine(Path.GetTempPath(), "StarfallUpdate")).FullName;
		string text = Path.Combine(fullName, Guid.NewGuid().ToString("N") + ".exe");
		try
		{
			DownloadWithWindow(asset, text, "Обновление Starfall Launcher до " + newest);
			ProcessStartInfo processStartInfo = new ProcessStartInfo(text, "--silent --launch --wait-pid=" + Process.GetCurrentProcess().Id + " " + QuotePathArgument("--target=", root) + " " + QuotePathArgument("--profile-dir=", profile));
			processStartInfo.WorkingDirectory = fullName;
			processStartInfo.UseShellExecute = false;
			Process.Start(processStartInfo);
			return true;
		}
		catch
		{
			if (File.Exists(text))
			{
				File.Delete(text);
			}
			throw;
		}
	}

	private static Asset SelectAsset(Release release, string pattern, Version minimum, out Version newest)
	{
		newest = minimum;
		Asset result = null;
		Asset[] assets = release.assets;
		foreach (Asset asset in assets)
		{
			Match match = Regex.Match(asset.name ?? "", pattern, RegexOptions.CultureInvariant);
			if (match.Success && Version.TryParse(match.Groups[1].Value, out Version result2) && !(result2 <= newest) && Regex.IsMatch(asset.digest ?? "", "^sha256:[a-fA-F0-9]{64}$") && Uri.TryCreate(asset.browser_download_url, UriKind.Absolute, out Uri result3) && !(result3.Scheme != "https") && result3.Host.Equals("github.com", StringComparison.OrdinalIgnoreCase) && result3.AbsolutePath.StartsWith("/nikoloz1502/starfall-client/releases/download/", StringComparison.OrdinalIgnoreCase) && result3.AbsolutePath.EndsWith("/" + asset.name, StringComparison.Ordinal))
			{
				result = asset;
				newest = result2;
			}
		}
		return result;
	}

	private static void UpdateClient(string root, string profile, Release release)
	{
		Version newest;
		Asset asset = SelectAsset(release, "^starfall-client-(\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?)\\.jar$", new Version(0, 0, 0), out newest);
		if (asset == null || !ExistingClient.HasOlderInstances(profile, newest))
		{
			return;
		}
		string fullName = Directory.CreateDirectory(Path.Combine(root, "starfall")).FullName;
		string text = Path.Combine(fullName, asset.name);
		if (ExistingClient.Meta(text) == newest)
		{
			ExistingClient.Apply(text, profile);
			return;
		}
		string text2 = Path.Combine(fullName, ".starfall-download-" + Guid.NewGuid().ToString("N"));
		try
		{
			DownloadWithWindow(asset, text2, "Обновление Starfall Client до " + newest);
			if (ExistingClient.Meta(text2) != newest)
			{
				throw new InvalidDataException("Версия клиента не совпадает с релизом.");
			}
			if (!File.Exists(text))
			{
				File.Move(text2, text);
			}
			ExistingClient.Apply(File.Exists(text2) ? text2 : text, profile);
		}
		finally
		{
			if (File.Exists(text2))
			{
				File.Delete(text2);
			}
		}
	}

	/// <summary>Shows a sleek dark Starfall progress window while downloading and verifying an automatic update.</summary>
	private static void DownloadWithWindow(Asset asset, string file, string title)
	{
		Exception error = null;
		using UpdateProgressForm dlg = new UpdateProgressForm(title);
		dlg.Shown += (_, _) =>
		{
			Thread t = new Thread(() =>
			{
				try
				{
					Download(asset, file, (done, total, status) => dlg.SetProgress(done, total, status));
				}
				catch (Exception ex)
				{
					error = ex;
				}
				finally
				{
					try { dlg.BeginInvoke(new Action(dlg.Close)); } catch { }
				}
			}) { IsBackground = true };
			t.Start();
		};
		Application.Run(dlg);
		if (error != null) throw error;
	}

	private static void Download(Asset asset, string file, Action<long, long, string> progress)
	{
		progress?.Invoke(0, 0, "Подключение к серверу обновлений…");
		using (WebResponse webResponse = Request(asset.browser_download_url, 15000).GetResponse())
		{
			long total = webResponse.ContentLength;
			using Stream input = webResponse.GetResponseStream();
			using FileStream destination = new FileStream(file, FileMode.CreateNew);
			byte[] buf = new byte[65536];
			long done = 0;
			int n;
			long lastTick = 0;
			while ((n = input.Read(buf, 0, buf.Length)) > 0)
			{
				destination.Write(buf, 0, n);
				done += n;
				long now = Environment.TickCount;
				if (now - lastTick >= 60 || done == total)
				{
					lastTick = now;
					string mbDone = (done / 1048576.0).ToString("0.0");
					string status = total > 0
						? $"Скачивание: {mbDone} / {(total / 1048576.0):0.0} МБ ({Math.Min(100, (int)(done * 100L / total))}%)"
						: $"Скачивание: {mbDone} МБ…";
					progress?.Invoke(done, total, status);
				}
			}
		}
		progress?.Invoke(1, 1, "Проверка целостности файла…");
		using SHA256 sHA = SHA256.Create();
		using FileStream inputStream = File.OpenRead(file);
		string text = BitConverter.ToString(sHA.ComputeHash(inputStream)).Replace("-", "");
		if (!text.Equals(asset.digest.Substring(7), StringComparison.OrdinalIgnoreCase))
		{
			throw new InvalidDataException("Контрольная сумма файла не совпадает.");
		}
		progress?.Invoke(1, 1, "Запуск обновления…");
	}

	private sealed class UpdateProgressForm : Form
	{
		private string statusText = "Подготовка к обновлению…";
		private float fraction = 0f;
		private readonly string heading;

		public UpdateProgressForm(string heading)
		{
			this.heading = heading;
			Text = "Starfall · Обновление";
			FormBorderStyle = FormBorderStyle.None;
			StartPosition = FormStartPosition.CenterScreen;
			Size = new Size(420, 142);
			BackColor = Color.FromArgb(11, 15, 25);
			DoubleBuffered = true;
			TopMost = true;
			try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
		}

		public void SetProgress(long done, long total, string status)
		{
			if (IsDisposed) return;
			try
			{
				BeginInvoke(new Action(() =>
				{
					statusText = status;
					fraction = total > 0 ? Math.Max(0f, Math.Min(1f, (float)done / total)) : 0f;
					Invalidate();
				}));
			}
			catch { }
		}

		protected override void OnPaint(PaintEventArgs e)
		{
			Graphics g = e.Graphics;
			g.SmoothingMode = SmoothingMode.AntiAlias;
			Rectangle r = new Rectangle(0, 0, Width - 1, Height - 1);
			using (LinearGradientBrush bg = new LinearGradientBrush(r, Color.FromArgb(14, 20, 34), Color.FromArgb(9, 12, 20), 45f))
				g.FillRectangle(bg, r);
			using (Pen border = new Pen(Color.FromArgb(90, 124, 156, 255), 1.5f))
				g.DrawRectangle(border, 1, 1, Width - 3, Height - 3);

			using Font fBrand = new Font("Segoe UI", 9.5f, FontStyle.Bold);
			using Font fTitle = new Font("Segoe UI", 11.5f, FontStyle.Bold);
			using Font fSub = new Font("Segoe UI", 9.2f, FontStyle.Regular);
			using SolidBrush bAcc = new SolidBrush(Color.FromArgb(124, 156, 255));
			using SolidBrush bTxt = new SolidBrush(Color.FromArgb(242, 245, 252));
			using SolidBrush bSub = new SolidBrush(Color.FromArgb(156, 168, 196));

			g.DrawString("✦ STARFALL UPDATER", fBrand, bAcc, 22, 18);
			g.DrawString(heading, fTitle, bTxt, 22, 42);
			g.DrawString(statusText, fSub, bSub, 22, 72);

			// Progress track + smooth glowing gradient fill
			Rectangle track = new Rectangle(22, 102, Width - 44, 12);
			using (SolidBrush tb = new SolidBrush(Color.FromArgb(30, 38, 58)))
				g.FillRectangle(tb, track);
			int fillW = Math.Max(8, (int)(track.Width * fraction));
			Rectangle fill = new Rectangle(track.X, track.Y, Math.Min(track.Width, fillW), track.Height);
			using (LinearGradientBrush fb = new LinearGradientBrush(track, Color.FromArgb(92, 148, 255), Color.FromArgb(178, 124, 255), 0f))
				g.FillRectangle(fb, fill);
		}
	}
}
