using System.Diagnostics;
using Microsoft.VisualBasic.FileIO;
using Microsoft.Win32;

namespace StarfallLauncher;

/// <summary>
/// "Uninstall" from Windows Apps runs StarfallLauncher.exe --uninstall. Removes the program, its shortcuts and its Apps
/// entry. Builds, worlds and settings stay unless the user also asks to remove them — then they go to the Recycle Bin.
/// </summary>
public static class Uninstaller
{
    private const string Key = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\StarfallLauncher";
    private const string AppName = "Starfall Launcher";

    public static void Run()
    {
        string dir = AppContext.BaseDirectory.TrimEnd('\\');
        string? registered;
        using (var k = Registry.CurrentUser.OpenSubKey(Key)) registered = k?.GetValue("InstallLocation") as string;
        // only remove a folder the installer created and registered, and only if this launcher lives in it
        bool ownFolder = registered != null && string.Equals(Path.GetFullPath(registered).TrimEnd('\\'), dir, StringComparison.OrdinalIgnoreCase)
                         && File.Exists(Path.Combine(dir, "StarfallLauncher.exe"));

        if (MessageBox.Show("Удалить Starfall Launcher с этого компьютера?", AppName, MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes) return;
        foreach (var p in Process.GetProcessesByName("StarfallLauncher"))
            if (p.Id != Environment.ProcessId)
            {
                MessageBox.Show("Сначала закройте Starfall Launcher.", AppName, MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }

        string data = Backend.Settings.Dir;
        bool removeData = Directory.Exists(data) && MessageBox.Show(
            "Удалить также сборки, миры, скачанные файлы игры и настройки?\n\n" + data + "\n\nОни будут перемещены в корзину. Нажмите «Нет», чтобы оставить их.",
            AppName, MessageBoxButtons.YesNo, MessageBoxIcon.Warning, MessageBoxDefaultButton.Button2) == DialogResult.Yes;

        foreach (string lnk in new[]
                 {
                     Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), AppName + ".lnk"),
                     Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), AppName + ".lnk"),
                 })
        {
            try { if (File.Exists(lnk)) File.Delete(lnk); } catch { /* keep going */ }
        }
        try { Registry.CurrentUser.DeleteSubKeyTree(Key, false); } catch { /* already gone */ }
        if (removeData)
        {
            try { FileSystem.DeleteDirectory(data, UIOption.OnlyErrorDialogs, RecycleOption.SendToRecycleBin); } catch { /* user can remove it by hand */ }
        }

        if (ownFolder)
        {
            // the running exe can't delete its own folder: a hidden cmd waits for this process to exit, then removes it
            int pid = Environment.ProcessId;
            string cmd = $"/c (for /l %i in (1,1,30) do (tasklist /FI \"PID eq {pid}\" | find \"{pid}\" >nul && timeout /t 1 /nobreak >nul)) & rmdir /s /q \"{dir}\"";
            Process.Start(new ProcessStartInfo("cmd.exe", cmd) { CreateNoWindow = true, UseShellExecute = false, WorkingDirectory = Path.GetTempPath() });
        }
        MessageBox.Show("Starfall Launcher удалён." + (removeData ? "" : "\nСборки и настройки остались в " + data), AppName, MessageBoxButtons.OK, MessageBoxIcon.Information);
    }
}
