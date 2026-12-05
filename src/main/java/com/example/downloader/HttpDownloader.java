package com.example.downloader;

import com.example.model.DownloadTask;
import com.example.util.ErrorMessages;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class HttpDownloader extends AbstractDownloader {
    private static final int TIMEOUT_MS = 15_000;
    private static final int MAX_REDIRECTS = 5;
    private static final int BUFFER_SIZE = 16 * 1024;

    private volatile HttpURLConnection connection;
    private long startOffset;
    private boolean alreadyComplete;

    public HttpDownloader(DownloadTask task, Callback callback) {
        super(task, callback);
    }

    @Override
    protected void connect() throws IOException {
        startOffset = resolveStartOffset();
        URL current = toUrl(task.getUrl());
        int redirects = 0;

        while (true) {
            HttpURLConnection c = open(current, startOffset);
            connection = c;
            if (isStopRequested()) {
                c.disconnect();
                return;
            }
            int code = c.getResponseCode();

            if (isRedirect(code)) {
                if (++redirects > MAX_REDIRECTS) {
                    throw new IOException("Забагато перенаправлень");
                }
                String location = c.getHeaderField("Location");
                c.disconnect();
                if (location == null) {
                    throw new IOException("Перенаправлення без заголовка Location");
                }
                current = resolve(current, location);
                continue;
            }

            if (code == HttpURLConnection.HTTP_PARTIAL) {            // 206: сервер продовжує з потрібного місця
                long total = totalFromContentRange(c.getHeaderField("Content-Range"));
                long length = c.getContentLengthLong();
                if (total < 0 && length >= 0) {
                    total = startOffset + length;
                }
                task.setTotalBytes(total);
                task.setDownloadedBytes(startOffset);
                return;
            }

            if (code == HttpURLConnection.HTTP_OK) {                 // 200: сервер віддає файл спочатку
                startOffset = 0;                                     // докачування неможливе: починаємо заново
                task.setTotalBytes(c.getContentLengthLong());        // -1, якщо розмір невідомий
                task.setDownloadedBytes(0);
                return;
            }

            if (code == 416 && startOffset > 0) {
                long total = totalFromContentRange(c.getHeaderField("Content-Range"));
                c.disconnect();
                if (total == startOffset) {
                    alreadyComplete = true;
                    task.setTotalBytes(total);
                    task.setDownloadedBytes(startOffset);
                    return;
                }
                startOffset = 0;
                continue;
            }

            c.disconnect();
            throw new IOException(ErrorMessages.http(code));
        }
    }

    @Override
    protected void transfer() throws IOException {
        if (alreadyComplete) {
            return;
        }
        Path target = Path.of(task.getSavePath());
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        OpenOption[] options = startOffset > 0
                ? new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.APPEND}
                : new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING};

        try (InputStream in = connection.getInputStream();
             OutputStream out = Files.newOutputStream(target, options)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while (!isStopRequested() && (read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                task.addDownloadedBytes(read);
                throttle(read);
                reportProgress();
            }
        }
    }

    @Override
    protected void release() {
        disconnectQuietly();
    }

    @Override
    protected void onStop() {
        disconnectQuietly();
    }

    // ---------------- допоміжні методи ----------------

    private long resolveStartOffset() throws IOException {
        if (task.getDownloadedBytes() <= 0) {
            return 0;
        }
        Path file = Path.of(task.getSavePath());
        return Files.exists(file) ? Files.size(file) : 0;
    }

    private HttpURLConnection open(URL url, long offset) throws IOException {
        return open(url, offset > 0 ? "bytes=" + offset + "-" : null);
    }

    HttpURLConnection open(URL url, String rangeHeader) throws IOException {
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(TIMEOUT_MS);
        c.setReadTimeout(TIMEOUT_MS);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", "DownloadManager/1.0");
        c.setRequestProperty("Accept-Encoding", "identity");
        if (rangeHeader != null) {
            c.setRequestProperty("Range", rangeHeader);
        }
        return c;
    }

    static boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    static URL toUrl(String text) throws IOException {
        try {
            URI uri = URI.create(text.trim());
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                throw new IOException("Підтримуються лише http та https");
            }
            return uri.toURL();
        } catch (IllegalArgumentException e) {
            throw new IOException("Некоректний URL: " + text);
        }
    }

    static URL resolve(URL base, String location) throws IOException {
        try {
            return toUrl(base.toURI().resolve(location).toString());
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw new IOException("Некоректне перенаправлення: " + location);
        }
    }

    static long totalFromContentRange(String header) {
        if (header != null) {
            int slash = header.lastIndexOf('/');
            if (slash >= 0) {
                try {
                    return Long.parseLong(header.substring(slash + 1).trim());
                } catch (NumberFormatException ignored) {
                    // розмір невідомий ("*")
                }
            }
        }
        return -1;
    }

    private void disconnectQuietly() {
        HttpURLConnection c = connection;
        if (c != null) {
            c.disconnect();
        }
    }
}
