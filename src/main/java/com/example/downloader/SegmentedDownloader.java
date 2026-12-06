package com.example.downloader;

import com.example.model.DownloadTask;
import com.example.util.ErrorMessages;
import com.example.util.PartFiles;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;

public class SegmentedDownloader extends HttpDownloader {
    private static final long DEFAULT_MIN_SEGMENT_BYTES = 1024 * 1024;
    private static final int BUFFER_SIZE = 16 * 1024;
    private static final int MAX_SEGMENTS = 16;
    private static final int MAX_BUSY_RETRIES = 5;

    private final IntSupplier requestedSegments;
    private final long minSegmentBytes;

    private final List<HttpURLConnection> openConnections = new CopyOnWriteArrayList<>();
    private volatile boolean failed;
    private ExecutorService pool;
    private ConnectionGate gate;

    private boolean singleStream;
    private Path target;
    private URL finalUrl;
    private List<Segment> segments = List.of();

    private static final class Segment {
        final long start;
        final long end;
        final Path part;
        final long initial;
        long written;

        Segment(long start, long end, Path part, long initial) {
            this.start = start;
            this.end = end;
            this.part = part;
            this.initial = initial;
        }

        long length() {
            return end - start + 1;
        }

        long remaining() {
            return length() - initial - written;
        }
    }

    private record Probe(URL url, long total) {}

    private static final class ServerBusyException extends IOException {
        private static final long serialVersionUID = 1L;
        final int code;
        final long retryAfterMs;

        ServerBusyException(int code, long retryAfterMs) {
            super(ErrorMessages.http(code));
            this.code = code;
            this.retryAfterMs = retryAfterMs;
        }
    }

    public SegmentedDownloader(DownloadTask task, Callback callback, IntSupplier requestedSegments) {
        this(task, callback, requestedSegments, DEFAULT_MIN_SEGMENT_BYTES);
    }

    public SegmentedDownloader(DownloadTask task, Callback callback, IntSupplier requestedSegments,
                               long minSegmentBytes) {
        super(task, callback);
        this.requestedSegments = requestedSegments;
        this.minSegmentBytes = minSegmentBytes;
    }

    // ---------------- Крок 1: з'єднання та план частин ----------------

    @Override
    protected void connect() throws IOException {
        target = Path.of(task.getSavePath());
        int existingParts = PartFiles.countExisting(target);

        // Недокачаний файл від звичайного завантаження (без part-файлів) доводимо звичайним способом
        if (existingParts == 0 && task.getDownloadedBytes() > 0 && Files.exists(target)) {
            useSingleStream(0);
            return;
        }

        Probe probe = probe();
        if (isStopRequested()) {
            return;
        }
        if (probe.total() <= 0) {
            useSingleStream(existingParts);
            return;
        }

        // Файл на сервері змінився: старі частини вже не підходять
        if (existingParts > 0 && task.getTotalBytes() >= 0 && task.getTotalBytes() != probe.total()) {
            PartFiles.deleteAll(target);
            existingParts = 0;
        }

        int count;
        if (existingParts > 0) {
            count = existingParts;
        } else {
            int requested = Math.max(1, Math.min(MAX_SEGMENTS, requestedSegments.getAsInt()));
            long bySize = Math.max(1, probe.total() / minSegmentBytes);
            count = (int) Math.min(requested, bySize);
            if (count <= 1) {
                useSingleStream(0);
                return;
            }
        }

        finalUrl = probe.url();
        planSegments(probe.total(), count);
    }

    private void useSingleStream(int leftoverParts) throws IOException {
        if (leftoverParts > 0) {
            PartFiles.deleteAll(target);
            task.setDownloadedBytes(0);
        }
        singleStream = true;
        super.connect();
    }

    private Probe probe() throws IOException {
        URL current = toUrl(task.getUrl());
        for (int redirects = 0; redirects <= 5; redirects++) {
            HttpURLConnection c = open(current, "bytes=0-0");
            register(c);
            try {
                if (isStopRequested()) {
                    return new Probe(current, -1);
                }
                int code = c.getResponseCode();
                if (isRedirect(code)) {
                    String location = c.getHeaderField("Location");
                    if (location == null) {
                        throw new IOException("Перенаправлення без заголовка Location");
                    }
                    current = resolve(current, location);
                    continue;
                }
                if (code == HttpURLConnection.HTTP_PARTIAL) {
                    return new Probe(current, totalFromContentRange(c.getHeaderField("Content-Range")));
                }
                if (code == HttpURLConnection.HTTP_OK) {
                    return new Probe(current, -1);   // сервер ігнорує Range
                }
                if (code == 416) {
                    return new Probe(current, -1);   // порожній файл: Range 0-0 задовольнити неможливо
                }
                throw new IOException(ErrorMessages.http(code));
            } finally {
                openConnections.remove(c);
                c.disconnect();
            }
        }
        throw new IOException("Забагато перенаправлень");
    }

    private void planSegments(long total, int count) throws IOException {
        List<SegmentLayout.Range> ranges = SegmentLayout.split(total, count);
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        long[] sizes = new long[ranges.size()];
        boolean corrupted = false;
        for (int i = 0; i < ranges.size(); i++) {
            Path part = PartFiles.partPath(target, i);
            sizes[i] = Files.exists(part) ? Files.size(part) : 0;
            if (sizes[i] > ranges.get(i).length()) {
                corrupted = true;
            }
        }
        if (corrupted) {
            PartFiles.deleteAll(target);
            sizes = new long[ranges.size()];
        }

        List<Segment> planned = new ArrayList<>();
        long downloaded = 0;
        for (int i = 0; i < ranges.size(); i++) {
            Path part = PartFiles.partPath(target, i);
            if (!Files.exists(part)) {
                Files.createFile(part);
            }
            planned.add(new Segment(ranges.get(i).start(), ranges.get(i).end(), part, sizes[i]));
            downloaded += sizes[i];
        }
        segments = planned;
        task.setTotalBytes(total);
        task.setDownloadedBytes(downloaded);
        task.setConnections(planned.size());
    }

    // ---------------- Крок 2: паралельна передача ----------------

    @Override
    protected void transfer() throws IOException {
        if (singleStream) {
            super.transfer();
            return;
        }
        gate = new ConnectionGate(segments.size());
        pool = Executors.newFixedThreadPool(segments.size(), runnable -> {
            Thread thread = new Thread(runnable, "download-segment");
            thread.setDaemon(true);
            return thread;
        });
        List<Future<Void>> futures = new ArrayList<>();
        for (Segment segment : segments) {
            Callable<Void> job = () -> downloadSegment(segment);
            futures.add(pool.submit(job));
        }

        waitForSegments(futures);
        if (!isStopRequested()) {
            merge();
        }
    }

    private void waitForSegments(List<Future<Void>> futures) throws IOException {
        Throwable failure = null;
        boolean allDone;
        do {
            allDone = true;
            for (Future<Void> future : futures) {
                if (!future.isDone()) {
                    allDone = false;
                } else if (failure == null) {
                    try {
                        future.get();
                    } catch (ExecutionException e) {
                        failure = e.getCause() != null ? e.getCause() : e;
                        failed = true;               // решта частин зупиняться
                        disconnectAll();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Завантаження перервано");
                    }
                }
            }
            reportProgress();
            if (!allDone) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Завантаження перервано");
                }
            }
        } while (!allDone);

        if (failure != null && !isStopRequested()) {
            throw failure instanceof IOException io ? io : new IOException(failure.getMessage(), failure);
        }
    }

    private Void downloadSegment(Segment segment) throws IOException {
        int attempts = 0;
        while (!shouldStop() && segment.remaining() > 0) {
            if (!gate.acquire(this::shouldStop)) {
                return null;
            }
            long delay;
            try {
                transferSegment(segment);
                return null;
            } catch (ServerBusyException busy) {
                if (++attempts > MAX_BUSY_RETRIES) {
                    throw new IOException(ErrorMessages.http(busy.code));
                }
                task.setConnections(gate.reduceLimit());
                delay = busy.retryAfterMs > 0 ? busy.retryAfterMs : Math.min(5000, 300L << Math.min(attempts, 4));
            } finally {
                gate.release();
            }
            pauseBeforeRetry(delay);
        }
        return null;
    }

    private void transferSegment(Segment segment) throws IOException {
        long remaining = segment.remaining();
        if (remaining <= 0) {
            return;
        }
        long from = segment.start + segment.initial + segment.written;
        HttpURLConnection c = open(finalUrl, "bytes=" + from + "-" + segment.end);
        register(c);
        try {
            if (shouldStop()) {
                return;
            }
            int code = c.getResponseCode();
            if (code == 429 || code == 503) {
                throw new ServerBusyException(code, retryAfterMillis(c));
            }
            if (code != HttpURLConnection.HTTP_PARTIAL) {
                throw new IOException(code == HttpURLConnection.HTTP_OK
                        ? "Сервер припинив підтримувати завантаження частинами"
                        : ErrorMessages.http(code));
            }
            try (InputStream in = c.getInputStream();
                 OutputStream out = Files.newOutputStream(segment.part,
                         StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                while (!shouldStop() && remaining > 0) {
                    int read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (read < 0) {
                        break;
                    }
                    out.write(buffer, 0, read);
                    segment.written += read;
                    remaining -= read;
                    task.addDownloadedBytes(read);
                    throttle(read);
                }
            }
            if (!shouldStop() && segment.remaining() > 0) {
                throw new IOException("З'єднання завершилось раніше, ніж отримано всю частину файлу");
            }
        } finally {
            openConnections.remove(c);
            c.disconnect();
        }
    }

    private static long retryAfterMillis(HttpURLConnection c) {
        String header = c.getHeaderField("Retry-After");
        if (header == null) {
            return -1;
        }
        try {
            long seconds = Long.parseLong(header.trim());
            return Math.max(200, Math.min(30_000, seconds * 1000));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void pauseBeforeRetry(long millis) {
        long deadline = System.nanoTime() + millis * 1_000_000L;
        while (!shouldStop() && System.nanoTime() < deadline) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void merge() throws IOException {
        Path merged = PartFiles.mergePath(target);
        try (FileChannel out = FileChannel.open(merged, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            for (Segment segment : segments) {
                try (FileChannel in = FileChannel.open(segment.part, StandardOpenOption.READ)) {
                    long size = in.size();
                    long position = 0;
                    while (position < size) {
                        position += in.transferTo(position, size - position, out);
                    }
                }
            }
        }
        if (Files.size(merged) != task.getTotalBytes()) {
            throw new IOException("Розмір зібраного файлу не збігається з очікуваним");
        }
        Files.move(merged, target, StandardCopyOption.REPLACE_EXISTING);
        PartFiles.deleteParts(target);
    }

    // ---------------- Зупинка й очищення ----------------

    @Override
    protected void onStop() {
        super.onStop();
        disconnectAll();
    }

    @Override
    protected void release() {
        disconnectAll();
        if (pool != null) {
            pool.shutdownNow();
        }
        super.release();
    }

    private boolean shouldStop() {
        return isStopRequested() || failed;
    }

    private void register(HttpURLConnection c) {
        openConnections.add(c);
        if (isStopRequested()) {
            c.disconnect();
        }
    }

    private void disconnectAll() {
        for (HttpURLConnection c : openConnections) {
            c.disconnect();
        }
    }
}
