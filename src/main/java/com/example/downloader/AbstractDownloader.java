package com.example.downloader;

import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.util.ErrorMessages;

public abstract class AbstractDownloader implements Runnable {

    public interface Callback {
        void onProgress(DownloadTask task);
        void onFinished(DownloadTask task);

        default long speedLimitFor(DownloadTask task) {
            return 0;
        }
    }

    private static final long PROGRESS_INTERVAL_MS = 250;

    protected final DownloadTask task;
    private final Callback callback;
    private volatile boolean stopRequested;

    private long lastReportNanos;
    private long lastReportBytes;

    private final Object throttleLock = new Object();
    private long throttleWindowStart;
    private long throttleWindowBytes;

    protected AbstractDownloader(DownloadTask task, Callback callback) {
        this.task = task;
        this.callback = callback;
    }

    // ---------------- Шаблонний метод ----------------

    @Override
    public final void run() {
        task.setErrorMessage(null);
        task.setConnections(1);
        try {
            connect();
            if (!stopRequested) {
                lastReportNanos = System.nanoTime();
                lastReportBytes = task.getDownloadedBytes();
                transfer();
            }
            if (stopRequested) {
                task.setStatus(DownloadStatus.PAUSED);
            } else {
                verify();
                task.setStatus(DownloadStatus.COMPLETED);
            }
        } catch (Exception e) {
            if (stopRequested) {
                task.setStatus(DownloadStatus.PAUSED);
            } else {
                task.setErrorMessage(ErrorMessages.describe(e));
                task.setStatus(DownloadStatus.ERROR);
            }
        } finally {
            try {
                release();
            } catch (Exception ignored) {
            }
            if (task.getStatus() == DownloadStatus.DOWNLOADING) {
                task.setStatus(DownloadStatus.ERROR); // аварійний вихід
            }
            task.setSpeedBytesPerSec(0);
            callback.onFinished(task);
        }
    }

    // ---------------- Кроки, які визначають підкласи ----------------

    protected abstract void connect() throws Exception;

    protected abstract void transfer() throws Exception;

    protected void verify() throws Exception {
        long total = task.getTotalBytes();
        if (total >= 0 && task.getDownloadedBytes() != total) {
            throw new java.io.IOException("Файл завантажено не повністю ("
                    + task.getDownloadedBytes() + " з " + total + " байт)");
        }
    }

    protected void release() throws Exception {}

    protected void onStop() {}

    // ---------------- Спільні можливості для підкласів ----------------


    public final void stop() {
        stopRequested = true;
        onStop();
    }

    protected final boolean isStopRequested() {
        return stopRequested;
    }

    protected final void throttle(int bytes) {
        long limit = callback.speedLimitFor(task);
        long sleepNanos = 0;

        synchronized (throttleLock) {
            if (limit <= 0) {
                throttleWindowStart = 0;    // ліміт зняли: наступного разу почнемо нове вікно
            } else {
                long now = System.nanoTime();
                if (throttleWindowStart == 0 || now - throttleWindowStart > 1_000_000_000L) {
                    throttleWindowStart = now;
                    throttleWindowBytes = 0;
                }
                throttleWindowBytes += bytes;
                long expectedNanos = throttleWindowBytes * 1_000_000_000L / limit;
                sleepNanos = expectedNanos - (now - throttleWindowStart);
            }
        }
        while (sleepNanos > 0 && !stopRequested) {
            long slice = Math.min(sleepNanos, 50_000_000L);
            try {
                Thread.sleep(slice / 1_000_000L, (int) (slice % 1_000_000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            sleepNanos -= slice;
        }
    }

    protected final void reportProgress() {
        long now = System.nanoTime();
        long elapsedMs = (now - lastReportNanos) / 1_000_000;
        if (elapsedMs < PROGRESS_INTERVAL_MS) {
            return;
        }
        long bytes = task.getDownloadedBytes();
        task.setSpeedBytesPerSec((bytes - lastReportBytes) * 1000.0 / elapsedMs);
        lastReportNanos = now;
        lastReportBytes = bytes;
        callback.onProgress(task);
    }

}