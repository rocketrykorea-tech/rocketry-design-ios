// SPDX-License-Identifier: GPL-3.0-or-later
import UIKit
import UniformTypeIdentifiers
import WebKit

/// Shows the app's own pages (the Web folder) and does what a page cannot: files, the kept design,
/// links to other apps and the language. The page calls it through "rocketry" (see ask() in app.js).
/// Nothing is loaded from the internet.
final class AppController: UIViewController {
    static let shared = AppController()
    private nonisolated static let largestFile = 8 * 1024 * 1024

    private var web: WKWebView!
    private var picking: ((Any?, String?) -> Void)?
    private var saving: URL?
    /// A file opened from another app before the page was ready.
    private var waiting: [String: String]?
    private var pageIsReady = false

    override func loadView() {
        let configuration = WKWebViewConfiguration()
        configuration.setURLSchemeHandler(AppFiles(), forURLScheme: AppFiles.scheme)
        configuration.websiteDataStore = .nonPersistent()
        configuration.dataDetectorTypes = []
        configuration.userContentController.addScriptMessageHandler(self, contentWorld: .page, name: "rocketry")
        #if SCREENSHOTS
        if let scene = Screenshots.script { configuration.userContentController.addUserScript(scene) }
        #endif
        web = WKWebView(frame: .zero, configuration: configuration)
        web.navigationDelegate = self
        web.isOpaque = false
        web.backgroundColor = .systemBackground
        web.allowsLinkPreview = false
        web.allowsBackForwardNavigationGestures = false
        // The page handles the safe areas and scrolls inside.
        web.scrollView.contentInsetAdjustmentBehavior = .never
        web.scrollView.isScrollEnabled = false
        web.scrollView.bounces = false
        view = web
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        loadPage()
    }

    private func loadPage() {
        pageIsReady = false
        web.load(URLRequest(url: AppFiles.start))
    }

    // MARK: The kept design and the language

    private var keptFile: URL {
        get throws {
            let folder = try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                                     appropriateFor: nil, create: true)
            return folder.appendingPathComponent("design.json")
        }
    }

    private func load() -> [String: Any] {
        var languages = Locale.preferredLanguages
        if let chosen = UserDefaults.standard.string(forKey: "language") { languages.insert(chosen, at: 0) }
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?"
        var answer: [String: Any] = ["languages": languages, "version": version]
        if let data = try? Data(contentsOf: keptFile), let design = try? JSONSerialization.jsonObject(with: data) {
            answer["kept"] = design
        }
        return answer
    }

    // MARK: Files

    private nonisolated static func read(_ url: URL) -> [String: String] {
        let secured = url.startAccessingSecurityScopedResource()
        defer { if secured { url.stopAccessingSecurityScopedResource() } }
        var answer = ["error": "read"]
        var problem: NSError?
        // Coordinated, so that a file in iCloud Drive is complete.
        NSFileCoordinator().coordinate(readingItemAt: url, options: [], error: &problem) { file in
            guard let handle = try? FileHandle(forReadingFrom: file) else { return }
            defer { try? handle.close() }
            guard let data = try? handle.read(upToCount: largestFile + 1) else { return }
            answer = data.count > largestFile ? ["error": "large"] : ["data": data.base64EncodedString()]
        }
        return answer
    }

    /// A file opened from Files, Mail or another app; the page asks before it replaces changes.
    func openFromOutside(_ url: URL) {
        guard url.isFileURL else { return }
        DispatchQueue.global(qos: .userInitiated).async {
            let file = Self.read(url)
            // Other apps' files arrive as copies in the app's Inbox.
            if url.deletingLastPathComponent().lastPathComponent == "Inbox" { try? FileManager.default.removeItem(at: url) }
            DispatchQueue.main.async {
                self.waiting = file
                self.deliver()
            }
        }
    }

    private func deliver() {
        guard pageIsReady, let file = waiting else { return }
        waiting = nil
        web.callAsyncJavaScript("window.rocketryOpenFile(file)", arguments: ["file": file], in: nil, in: .page)
    }

    private func show(_ picker: UIDocumentPickerViewController, reply: @escaping (Any?, String?) -> Void) {
        guard picking == nil, presentedViewController == nil else { return reply(nil, "Another window is open") }
        picking = reply
        picker.delegate = self
        present(picker, animated: true)
    }

    private func finish(_ answer: Any?) {
        if let saving { try? FileManager.default.removeItem(at: saving.deletingLastPathComponent()) }
        saving = nil
        let reply = picking
        picking = nil
        reply?(answer, nil)
    }

    private func save(_ data: Data, as name: String, reply: @escaping (Any?, String?) -> Void) {
        // A save that is still open keeps its file.
        guard picking == nil, presentedViewController == nil else { return reply(nil, "Another window is open") }
        do {
            let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            let file = folder.appendingPathComponent(name)
            try data.write(to: file, options: .atomic)
            saving = file
            show(UIDocumentPickerViewController(forExporting: [file], asCopy: true), reply: reply)
        } catch {
            reply(nil, error.localizedDescription)
        }
    }

    // MARK: Links

    /// Only web pages, calls and mail; each opens in its own app.
    private func open(_ text: String, reply: @escaping (Any?, String?) -> Void) {
        guard let url = URL(string: text), let scheme = url.scheme?.lowercased(),
              ["https", "tel", "mailto"].contains(scheme) else { return reply(false, nil) }
        UIApplication.shared.open(url) { opened in reply(opened, nil) }
    }
}

// MARK: - What the page asks for

extension AppController: WKScriptMessageHandlerWithReply {
    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage,
                               replyHandler reply: @escaping (Any?, String?) -> Void) {
        guard message.frameInfo.isMainFrame, message.frameInfo.securityOrigin.protocol == AppFiles.scheme,
              let body = message.body as? [String: Any], let action = body["action"] as? String else {
            return reply(nil, "Not allowed")
        }
        #if SCREENSHOTS
        if action == "sceneDone" { Screenshots.markDone(); return reply(true, nil) }
        #endif
        switch action {
        case "load":
            reply(load(), nil)
        case "keep":
            do {
                guard let design = body["design"] as? [String: Any] else { return reply(nil, "No design") }
                try JSONSerialization.data(withJSONObject: design).write(to: keptFile, options: .atomic)
                reply(true, nil)
            } catch {
                reply(nil, error.localizedDescription)
            }
        case "language":
            guard let tag = body["tag"] as? String else { return reply(nil, "No language") }
            UserDefaults.standard.set(tag, forKey: "language")
            reply(true, nil)
        case "open":
            // Files without a known type, such as ORK files from other apps, can be chosen too.
            show(UIDocumentPickerViewController(forOpeningContentTypes: [.item], asCopy: true), reply: reply)
        case "save":
            guard let text = body["data"] as? String, let data = Data(base64Encoded: text),
                  let name = body["name"] as? String, !name.contains("/"), name.hasSuffix(".ork") else {
                return reply(nil, "Nothing to save")
            }
            save(data, as: name, reply: reply)
        case "link":
            open(body["url"] as? String ?? "", reply: reply)
        default:
            reply(nil, "Unknown action")
        }
    }
}

extension AppController: UIDocumentPickerDelegate {
    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        if saving != nil { return finish(true) }
        guard let url = urls.first else { return finish(nil) }
        DispatchQueue.global(qos: .userInitiated).async {
            let file = Self.read(url)
            DispatchQueue.main.async { self.finish(file) }
        }
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        finish(saving == nil ? nil : false)
    }
}

extension AppController: WKNavigationDelegate {
    /// The page stays in the app's own files.
    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
        action.request.url?.scheme == AppFiles.scheme ? .allow : .cancel
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        pageIsReady = true // until its design is shown, the page itself keeps the file
        deliver()
    }

    /// iOS may end the page to free memory: it starts again with the kept design.
    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        loadPage()
    }
}
