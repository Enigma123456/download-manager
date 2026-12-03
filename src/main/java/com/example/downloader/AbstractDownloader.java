package com.example.downloader;

import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;

public abstract class AbstractDownloader implements Runnable {

    public interface Callback {
        void onProgress(DownloadTask task);
        void onFinished(DownloadTask task);
    }

    private static final long PROGRESS_INTERVAL_MS = 250;

    protected final DownloadTask task;
    private final Callback callback;
    private volatile boolean stopRequested;

    private long lastReportNanos;
    private long lastReportBytes;

    protected AbstractDownloader(DownloadTask task, Callback callback) {
        this.task = task;
        this.callback = callback;
    }

    //Шаблонний метод

    @Override
    public final void run() {
        task.setErrorMessage(null);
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
                task.setErrorMessage(describe(e));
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

    //Кроки, які визначають підкласи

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

    //Спільні можливості для підкласів

    public final void stop() {
        stopRequested = true;
        onStop();
    }

    protected final boolean isStopRequested() {
        return stopRequested;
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

    private static String describe(Exception e) {
        String message = e.getMessage();
        return message != null && !message.isBlank() ? message : e.getClass().getSimpleName();
    }
}
