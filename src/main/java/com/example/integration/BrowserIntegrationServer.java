package com.example.integration;

import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.util.UrlValidator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BrowserIntegrationServer {
    public static final int DEFAULT_PORT = 48151;
    public static final String REQUIRED_HEADER = "X-Download-Manager";

    private static final Pattern URL_FIELD = Pattern.compile("\"url\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    private final DownloadManager manager;
    private final Supplier<String> downloadDirectory;
    private final HttpServer server;

    public BrowserIntegrationServer(DownloadManager manager, Supplier<String> downloadDirectory, int port)
            throws IOException {
        this.manager = manager;
        this.downloadDirectory = downloadDirectory;
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        server.createContext("/ping", this::handlePing);
        server.createContext("/add", this::handleAdd);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "browser-integration");
            thread.setDaemon(true);
            return thread;
        }));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    // ---------------- обробники ----------------

    private void handlePing(HttpExchange exchange) throws IOException {
        respond(exchange, 200, "{\"status\":\"ok\"}");
    }

    private void handleAdd(HttpExchange exchange) throws IOException {
        try {
            if (!"POST".equals(exchange.getRequestMethod())) {
                respond(exchange, 405, "{\"error\":\"use POST\"}");
                return;
            }
            if (!"1".equals(exchange.getRequestHeaders().getFirst(REQUIRED_HEADER))) {
                respond(exchange, 403, "{\"error\":\"missing " + REQUIRED_HEADER + " header\"}");
                return;
            }
            String body = new String(exchange.getRequestBody().readNBytes(8192), StandardCharsets.UTF_8);
            String url = extractUrl(body);
            if (url == null || !UrlValidator.isValid(url)) {
                respond(exchange, 400, "{\"error\":\"invalid url\"}");
                return;
            }
            try {
                DownloadTask task = manager.add(url, downloadDirectory.get());
                respond(exchange, 200, "{\"status\":\"added\",\"id\":" + task.getId() + "}");
            } catch (RuntimeException e) {
                respond(exchange, 500, "{\"error\":\"could not add download\"}");
            }
        } finally {
            exchange.close();
        }
    }

    private static void respond(HttpExchange exchange, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    public static String extractUrl(String json) {
        if (json == null) {
            return null;
        }
        Matcher matcher = URL_FIELD.matcher(json);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1)
                .replace("\\/", "/")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .trim();
    }
}
