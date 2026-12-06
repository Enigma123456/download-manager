package com.example.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Executors;

/**
 * Локальний HTTP-сервер для тестів: тестуємо завантаження без інтернету.
 *  /file.bin            - швидко, підтримує Range (докачування)
 *  /slow.bin            - повільно (10 мс на 4 КБ), підтримує Range (щоб встигти натиснути паузу)
 *  /veryslow.bin        - дуже повільно (40 мс на 4 КБ), підтримує Range
 *  /norange.bin         - швидко, ігнорує Range (завжди 200)
 *  /slow-norange.bin    - повільно, ігнорує Range
 *  /limited.bin         - повільно, але не більше 2 одночасних з'єднань (інакше 429), як у Hetzner
 *  /busy-after-probe.bin - пробний запит Range 0-0 проходить, усі інші дістають 429
 *  /redirect            - 302 на /file.bin
 *  будь-що інше         - 404
 */
public class TestHttpServer implements AutoCloseable {
    public static final byte[] DATA = createData(400_000);

    private final HttpServer server;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final AtomicInteger limitedActive = new AtomicInteger();

    public TestHttpServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(executor);
        server.createContext("/file.bin", ex -> serve(ex, true, 0));
        server.createContext("/slow.bin", ex -> serve(ex, true, 10));
        server.createContext("/veryslow.bin", ex -> serve(ex, true, 40));
        server.createContext("/norange.bin", ex -> serve(ex, false, 0));
        server.createContext("/slow-norange.bin", ex -> serve(ex, false, 10));
        server.createContext("/limited.bin", ex -> {
            if (limitedActive.incrementAndGet() > 2) {
                limitedActive.decrementAndGet();
                tooManyRequests(ex);
                return;
            }
            try {
                serve(ex, true, 10);
            } finally {
                limitedActive.decrementAndGet();
            }
        });
        server.createContext("/busy-after-probe.bin", ex -> {
            if ("bytes=0-0".equals(ex.getRequestHeaders().getFirst("Range"))) {
                serve(ex, true, 0);
            } else {
                tooManyRequests(ex);
            }
        });
        server.createContext("/redirect", ex -> {
            ex.getResponseHeaders().add("Location", "/file.bin");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.start();
    }

    public String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private static void tooManyRequests(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().add("Retry-After", "0");
        ex.sendResponseHeaders(429, -1);
        ex.close();
    }

    private void serve(HttpExchange ex, boolean supportRange, int sleepMs) {
        try {
            long start = 0;
            long end = DATA.length - 1;
            boolean partial = false;
            String range = ex.getRequestHeaders().getFirst("Range");
            if (supportRange && range != null && range.startsWith("bytes=")) {
                String spec = range.substring("bytes=".length());
                int dash = spec.indexOf('-');
                start = Long.parseLong(spec.substring(0, dash));
                String endText = spec.substring(dash + 1);
                if (!endText.isEmpty()) {
                    end = Math.min(end, Long.parseLong(endText));
                }
                if (start >= DATA.length) {
                    ex.getResponseHeaders().add("Content-Range", "bytes */" + DATA.length);
                    ex.sendResponseHeaders(416, -1);
                    return;
                }
                partial = true;
            }
            long length = end - start + 1;
            if (partial) {
                ex.getResponseHeaders().add("Content-Range", "bytes " + start + "-" + end + "/" + DATA.length);
                ex.sendResponseHeaders(206, length);
            } else {
                ex.sendResponseHeaders(200, length);
            }
            try (OutputStream out = ex.getResponseBody()) {
                int pos = (int) start;
                while (pos <= end) {
                    int chunk = (int) Math.min(4096, end - pos + 1);
                    out.write(DATA, pos, chunk);
                    out.flush();
                    pos += chunk;
                    if (sleepMs > 0) {
                        Thread.sleep(sleepMs);
                    }
                }
            }
        } catch (IOException | InterruptedException ignored) {
            // клієнт міг розірвати з'єднання (пауза) - це нормально
        } finally {
            ex.close();
        }
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }

    private static byte[] createData(int size) {
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) {
            data[i] = (byte) ((i * 31 + 7) % 251);
        }
        return data;
    }
}
