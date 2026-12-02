// SPDX-License-Identifier: GPL-3.0-or-later
import Foundation
import WebKit

/// Serves the files of the Web folder under rocketry://app/, and nothing else.
final class AppFiles: NSObject, WKURLSchemeHandler {
    static let scheme = "rocketry"
    static let start = URL(string: "rocketry://app/index.html")!

    private static let types = ["html": "text/html", "css": "text/css", "js": "text/javascript"]

    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url, url.host == "app",
              let type = Self.types[url.pathExtension],
              let folder = Bundle.main.resourceURL?.appendingPathComponent("Web", isDirectory: true),
              // Only names directly in the folder, so no path can lead out of it.
              url.pathComponents.count == 2, url.lastPathComponent != "..",
              let data = try? Data(contentsOf: folder.appendingPathComponent(url.lastPathComponent)),
              let response = HTTPURLResponse(url: url, statusCode: 200, httpVersion: "HTTP/1.1", headerFields: [
                "Content-Type": type + "; charset=utf-8",
                "Content-Length": String(data.count),
                "Cache-Control": "no-store"
              ]) else {
            task.didFailWithError(URLError(.fileDoesNotExist))
            return
        }
        task.didReceive(response)
        task.didReceive(data)
        task.didFinish()
    }

    // Every request is answered at once, so there is nothing to stop.
    func webView(_ webView: WKWebView, stop task: WKURLSchemeTask) {}
}
