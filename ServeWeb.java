// SPDX-License-Identifier: GPL-3.0-or-later
import com.sun.net.httpserver.HttpServer;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;

/** PC only: shows work/ios/app/Web in a browser, for this computer only. java ServeWeb.java FOLDER [PORT] */
public final class ServeWeb {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]).toRealPath();
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 8765;
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.createContext("/", exchange -> {
            String name = exchange.getRequestURI().getPath().substring(1);
            Path file = root.resolve(name.isEmpty() ? "index.html" : name).normalize();
            if (name.equals("ui-check.js")) file = root.resolve("../../ui-check.js").normalize(); // the only file outside
            boolean found = (file.startsWith(root) || name.equals("ui-check.js")) && Files.isRegularFile(file);
            byte[] body = found ? Files.readAllBytes(file) : new byte[0];
            String type = name.endsWith(".js") ? "text/javascript; charset=utf-8" : name.endsWith(".css") ? "text/css; charset=utf-8"
                : name.endsWith(".png") ? "image/png" : name.endsWith(".webmanifest") ? "application/manifest+json"
                : "text/html; charset=utf-8";
            exchange.getResponseHeaders().set("Content-Type", type);
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(found ? 200 : 404, body.length == 0 ? -1 : body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        server.start();
        System.out.println("http://localhost:" + port + "/");
    }
}
