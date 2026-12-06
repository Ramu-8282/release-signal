package dev.ramu.releasesignal;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

public final class ReleaseSignal {
    private static final String JSON = "application/json; charset=utf-8";

    public static void main(String[] args) throws IOException {
        Map<String, String> env = System.getenv();
        String bind = env.getOrDefault("APP_BIND", "127.0.0.1");
        int port = Integer.parseInt(env.getOrDefault("PORT", "8081"));
        boolean unhealthy = Boolean.parseBoolean(env.getOrDefault("APP_FORCE_UNHEALTHY", "false"));
        Release release = Release.fromManifest();

        HttpServer server = HttpServer.create(new InetSocketAddress(bind, port), 32);
        server.createContext("/", exchange -> handle(exchange, release, unhealthy));
        server.start();
        System.out.printf("Release Signal listening on %s:%d%n", bind, server.getAddress().getPort());
    }

    private static void handle(HttpExchange exchange, Release release, boolean unhealthy) throws IOException {
        try (exchange) {
            if (!exchange.getRequestMethod().equals("GET")) {
                exchange.getResponseHeaders().set("Allow", "GET");
                sendJson(exchange, 405, "{\"error\":\"method_not_allowed\"}");
                return;
            }

            switch (exchange.getRequestURI().getPath()) {
                case "/" -> sendResource(exchange, "index.html", "text/html; charset=utf-8");
                case "/app.css" -> sendResource(exchange, "app.css", "text/css; charset=utf-8");
                case "/app.js" -> sendResource(exchange, "app.js", "text/javascript; charset=utf-8");
                case "/health" -> {
                    if (unhealthy) {
                        sendJson(exchange, 503, "{\"status\":\"DOWN\",\"reason\":\"forced_for_lab\"}");
                    } else {
                        sendJson(exchange, 200, "{\"status\":\"UP\"}");
                    }
                }
                case "/version" -> sendJson(exchange, 200, release.toJson());
                default -> sendJson(exchange, 404, "{\"error\":\"not_found\"}");
            }
        }
    }

    private static void sendResource(HttpExchange exchange, String name, String type) throws IOException {
        try (InputStream content = ReleaseSignal.class.getResourceAsStream("/web/" + name)) {
            if (content == null) {
                sendJson(exchange, 500, "{\"error\":\"missing_web_resource\"}");
                return;
            }
            send(exchange, 200, type, content.readAllBytes());
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        send(exchange, status, JSON, (body + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", type);
        headers.set("Cache-Control", "no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Content-Security-Policy",
                "default-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private record Release(String version, String commit, String build) {
        static Release fromManifest() throws IOException {
            try (InputStream stream = ReleaseSignal.class.getResourceAsStream("/META-INF/MANIFEST.MF")) {
                Attributes attributes = stream == null ? new Attributes() : new Manifest(stream).getMainAttributes();
                return new Release(
                        read(attributes, "Implementation-Version", "dev"),
                        read(attributes, "Build-Commit", "local"),
                        read(attributes, "Build-Number", "local"));
            }
        }

        private static String read(Attributes attributes, String key, String fallback) {
            String value = attributes.getValue(key);
            return value != null && value.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,79}") ? value : fallback;
        }

        String toJson() {
            return """
                    {"application":"Release Signal","version":"%s","commit":"%s","build":"%s"}"""
                    .formatted(version, commit, build);
        }
    }
}
