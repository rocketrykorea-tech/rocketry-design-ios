// SPDX-License-Identifier: GPL-3.0-or-later
// Rocketry Design for Windows: shows the app's own pages (the Web folder, the same as in the iOS app) in WebView2 and
// does what a page cannot: files, the kept design, links to other apps and the language. The page calls it through
// chrome.webview (see ask() in app.js). Nothing is loaded from the internet.
// Written for the C# 5 compiler that comes with Windows (.NET Framework 4.8): no newer language features.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Globalization;
using System.IO;
using System.Reflection;
using System.Text;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

[assembly: AssemblyTitle("Rocketry Design")]
[assembly: AssemblyProduct("Rocketry Design")]
[assembly: AssemblyCompany("ROCKETRY")]
[assembly: AssemblyCopyright("GPL-3.0-or-later. Based on OpenRocket, copyright Sampo Niskanen and contributors")]
[assembly: AssemblyVersion(RocketryDesign.Program.Version + ".0")]
[assembly: AssemblyFileVersion(RocketryDesign.Program.Version + ".0")]

namespace RocketryDesign
{
    static class Program
    {
        public const string Version = "2.4.2";

        [STAThread]
        static void Main(string[] args)
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new AppWindow(args.Length > 0 ? args[0] : null));
        }
    }

    sealed class AppWindow : Form
    {
        const string Host = "rocketry-design.invalid";
        const string Start = "https://" + Host + "/index.html";
        const int LargestFile = 8 * 1024 * 1024;

        readonly WebView2 web = new WebView2();
        readonly JavaScriptSerializer json = new JavaScriptSerializer { MaxJsonLength = int.MaxValue };
        readonly string data = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "RocketryDesign");
        string waitingFile;      // a file given on the command line, opened once the page is ready
        bool pageIsReady;
        bool closing, mayClose;
        bool dialogOpen;

        public AppWindow(string file)
        {
            waitingFile = file;
            Text = "Rocketry Design";
            Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
            StartPosition = FormStartPosition.Manual;
            BackColor = Color.FromArgb(0xf2, 0xf4, 0xfa);
            web.Dock = DockStyle.Fill;
            web.DefaultBackgroundColor = BackColor;
            Controls.Add(web);
            Load += delegate { Place(); Begin(); };
            FormClosing += OnClosing;
        }

        [System.Runtime.InteropServices.DllImport("user32.dll")]
        static extern int GetDpiForWindow(IntPtr window);

        /// 1180 × 800 at 100 % scaling, never larger than the screen, in the middle.
        void Place()
        {
            // WinForms on .NET Framework reports 96 here without an app.config; Windows knows the real value.
            float scale = GetDpiForWindow(Handle) / 96f;
            if (scale <= 0) scale = 1;
            var area = Screen.FromControl(this).WorkingArea;
            MinimumSize = new Size((int)(420 * scale), (int)(560 * scale));
            var size = new Size(Math.Min((int)(1180 * scale), area.Width), Math.Min((int)(800 * scale), area.Height));
            Bounds = new Rectangle(area.X + (area.Width - size.Width) / 2, area.Y + (area.Height - size.Height) / 2, size.Width, size.Height);
        }

        async void Begin()
        {
            try
            {
                Directory.CreateDirectory(data);
                var environment = await CoreWebView2Environment.CreateAsync(null, Path.Combine(data, "WebView2"), new CoreWebView2EnvironmentOptions());
                await web.EnsureCoreWebView2Async(environment);
            }
            catch (WebView2RuntimeNotFoundException)
            {
                Fail("Microsoft Edge WebView2 Runtime is not installed.\nhttps://developer.microsoft.com/microsoft-edge/webview2/");
                return;
            }
            catch (Exception error)
            {
                Fail(error.Message);
                return;
            }
            var core = web.CoreWebView2;
            var settings = core.Settings;
            settings.AreDevToolsEnabled = Environment.GetEnvironmentVariable("ROCKETRY_DEVTOOLS") == "1";
            settings.IsStatusBarEnabled = false;
            settings.IsZoomControlEnabled = false;          // Ctrl + wheel zooms the drawings instead
            settings.AreBrowserAcceleratorKeysEnabled = false;
            settings.IsPasswordAutosaveEnabled = false;
            settings.IsGeneralAutofillEnabled = false;
            settings.AreHostObjectsAllowed = false;
            core.SetVirtualHostNameToFolderMapping(Host, Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "Web"), CoreWebView2HostResourceAccessKind.Deny);
            // The window shows only the app's own pages; links go to the person's browser through "link".
            core.NavigationStarting += (s, e) => { if (!e.Uri.StartsWith("https://" + Host + "/", StringComparison.Ordinal)) e.Cancel = true; };
            core.NewWindowRequested += (s, e) => { e.Handled = true; };
            core.ContextMenuRequested += OnContextMenu;
            core.WebMessageReceived += OnMessage;
            core.NavigationCompleted += (s, e) => { pageIsReady = e.IsSuccess; Deliver(); };
            // If the page's process ends, it starts again with the kept design.
            core.ProcessFailed += (s, e) =>
            {
                pageIsReady = false;
                if (e.ProcessFailedKind == CoreWebView2ProcessFailedKind.BrowserProcessExited) { Fail("WebView2 stopped."); return; }
                BeginInvoke(new Action(() => core.Navigate(Start)));
            };
            core.Navigate(Start);
        }

        void Fail(string message)
        {
            MessageBox.Show(this, message, "Rocketry Design", MessageBoxButtons.OK, MessageBoxIcon.Error);
            mayClose = true;
            Close();
        }

        /// Only copy, cut, paste and the like: no reload, print or "save as".
        void OnContextMenu(object sender, CoreWebView2ContextMenuRequestedEventArgs e)
        {
            var allowed = new HashSet<string> { "copy", "cut", "paste", "pasteAndMatchStyle", "selectAll", "undo", "redo", "spellCheck", "other" };
            var items = e.MenuItems;
            for (int i = items.Count - 1; i >= 0; i--)
            {
                if (!allowed.Contains(items[i].Name) || items[i].Kind == CoreWebView2ContextMenuItemKind.Submenu) items.RemoveAt(i);
            }
            if (items.Count == 0) e.Handled = true;
        }

        // ---- The kept design and the language

        string KeptFile { get { return Path.Combine(data, "design.json"); } }
        string LanguageFile { get { return Path.Combine(data, "language.txt"); } }

        Dictionary<string, object> LoadAnswer()
        {
            var languages = new List<string>();
            if (File.Exists(LanguageFile)) languages.Add(File.ReadAllText(LanguageFile).Trim());
            languages.Add(CultureInfo.CurrentUICulture.Name);
            languages.Add(CultureInfo.InstalledUICulture.Name);
            var answer = new Dictionary<string, object>();
            answer["languages"] = languages;
            answer["version"] = Program.Version;
            answer["platform"] = "Windows";
            try
            {
                if (File.Exists(KeptFile)) answer["kept"] = json.DeserializeObject(File.ReadAllText(KeptFile, Encoding.UTF8));
            }
            catch (Exception) { /* a damaged file is left out: the app starts with a new design */ }
            return answer;
        }

        static void WriteAtomically(string path, string text)
        {
            var temporary = path + ".new";
            File.WriteAllText(temporary, text, new UTF8Encoding(false));
            if (File.Exists(path)) File.Replace(temporary, path, null); else File.Move(temporary, path);
        }

        // ---- Files

        static Dictionary<string, object> Read(string path)
        {
            var answer = new Dictionary<string, object>();
            try
            {
                var length = new FileInfo(path).Length;
                if (length > LargestFile) answer["error"] = "large";
                else answer["data"] = Convert.ToBase64String(File.ReadAllBytes(path));
            }
            catch (Exception) { answer["error"] = "read"; }
            return answer;
        }

        void Deliver()
        {
            if (!pageIsReady || waitingFile == null) return;
            var file = Read(waitingFile);
            waitingFile = null;
            var message = new Dictionary<string, object>();
            message["file"] = file;
            web.CoreWebView2.PostWebMessageAsJson(json.Serialize(message));
        }

        object Open()
        {
            using (var dialog = new OpenFileDialog())
            {
                dialog.Filter = "OpenRocket (*.ork)|*.ork|*.*|*.*";
                if (dialog.ShowDialog(this) != DialogResult.OK) return null;
                return Read(dialog.FileName);
            }
        }

        object Save(Dictionary<string, object> message)
        {
            var name = message.ContainsKey("name") ? message["name"] as string : null;
            var text = message.ContainsKey("data") ? message["data"] as string : null;
            if (name == null || text == null || name.IndexOfAny(Path.GetInvalidFileNameChars()) >= 0 || !name.EndsWith(".ork", StringComparison.Ordinal))
                throw new InvalidOperationException("Nothing to save");
            var bytes = Convert.FromBase64String(text);
            using (var dialog = new SaveFileDialog())
            {
                dialog.Filter = "OpenRocket (*.ork)|*.ork";
                dialog.FileName = name;
                dialog.OverwritePrompt = true;
                if (dialog.ShowDialog(this) != DialogResult.OK) return false;
                File.WriteAllBytes(dialog.FileName, bytes);
                return true;
            }
        }

        // ---- Links

        /// Only web pages, calls and mail; each opens in the program Windows chooses for it.
        static object OpenLink(string text)
        {
            Uri url;
            if (text == null || !Uri.TryCreate(text, UriKind.Absolute, out url)) return false;
            if (url.Scheme != "https" && url.Scheme != "tel" && url.Scheme != "mailto") return false;
            try
            {
                Process.Start(new ProcessStartInfo(url.AbsoluteUri) { UseShellExecute = true });
                return true;
            }
            catch (Exception) { return false; } // nothing can open it, such as a call on a PC
        }

        // ---- What the page asks for

        void OnMessage(object sender, CoreWebView2WebMessageReceivedEventArgs e)
        {
            if (!e.Source.StartsWith("https://" + Host + "/", StringComparison.Ordinal)) return;
            Dictionary<string, object> message;
            try { message = json.DeserializeObject(e.WebMessageAsJson) as Dictionary<string, object>; }
            catch (Exception) { return; }
            if (message == null || !message.ContainsKey("action")) return;
            var action = message["action"] as string;
            object id = message.ContainsKey("id") ? message["id"] : null;
            // Later, so that a file window does not open inside the page's message.
            BeginInvoke(new Action(() => Answer(id, action, message)));
        }

        void Answer(object id, string action, Dictionary<string, object> message)
        {
            object result = null;
            string error = null;
            try
            {
                switch (action)
                {
                    case "load":
                        result = LoadAnswer();
                        break;
                    case "keep":
                        if (!message.ContainsKey("design")) throw new InvalidOperationException("No design");
                        WriteAtomically(KeptFile, json.Serialize(message["design"]));
                        result = true;
                        break;
                    case "language":
                        var tag = message.ContainsKey("tag") ? message["tag"] as string : null;
                        if (tag == null) throw new InvalidOperationException("No language");
                        WriteAtomically(LanguageFile, tag);
                        result = true;
                        break;
                    case "open":
                    case "save":
                        if (dialogOpen) throw new InvalidOperationException("Another window is open");
                        dialogOpen = true;
                        try { result = action == "open" ? Open() : Save(message); }
                        finally { dialogOpen = false; }
                        break;
                    case "link":
                        result = OpenLink(message.ContainsKey("url") ? message["url"] as string : null);
                        break;
                    case "closed":
                        if (closing) { mayClose = true; Close(); }
                        return;
                    default:
                        throw new InvalidOperationException("Unknown action");
                }
            }
            catch (Exception problem) { error = problem.Message; }
            if (id == null || web.CoreWebView2 == null) return;
            var reply = new Dictionary<string, object>();
            reply["id"] = id;
            if (error != null) reply["error"] = error; else reply["result"] = result;
            web.CoreWebView2.PostWebMessageAsJson(json.Serialize(reply));
        }

        // ---- Closing: the page keeps the design first (at most 3 seconds)

        void OnClosing(object sender, FormClosingEventArgs e)
        {
            if (mayClose || !pageIsReady || web.CoreWebView2 == null) return;
            e.Cancel = true;
            if (closing) return;
            closing = true;
            var timer = new Timer { Interval = 3000 };
            timer.Tick += delegate { timer.Stop(); mayClose = true; Close(); };
            timer.Start();
            var ignored = web.CoreWebView2.ExecuteScriptAsync(
                "Promise.resolve(window.rocketryClosing && rocketryClosing()).catch(console.error)" +
                ".finally(() => chrome.webview.postMessage({ action: 'closed' }))");
        }
    }
}
