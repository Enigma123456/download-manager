package com.example.model;

import java.util.concurrent.atomic.AtomicLong;

public class DownloadTask {
    private volatile int id;
    private final String url;
    private final String savePath;
    private final AtomicLong downloadedBytes = new AtomicLong();
    private volatile long totalBytes = -1;
    private volatile DownloadStatus status;
    private volatile String errorMessage;
    private volatile double speedBytesPerSec;
    private volatile DownloadPriority priority = DownloadPriority.NORMAL;
    private volatile int speedLimitKb;
    private volatile int connections = 1;

    public DownloadTask(String url, String savePath) {
        this.url = url;
        this.savePath = savePath;
        this.status = DownloadStatus.DOWNLOADING;
    }

    public DownloadTask(int id, String url, String savePath, long downloadedBytes,
                        long totalBytes, DownloadStatus status) {
        this.id = id;
        this.url = url;
        this.savePath = savePath;
        this.downloadedBytes.set(downloadedBytes);
        this.totalBytes = totalBytes;
        this.status = status;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUrl() { return url; }
    public String getSavePath() { return savePath; }

    public long getDownloadedBytes() { return downloadedBytes.get(); }
    public void setDownloadedBytes(long value) { downloadedBytes.set(value); }
    public void addDownloadedBytes(long delta) { downloadedBytes.addAndGet(delta); }

    public long getTotalBytes() { return totalBytes; }
    public void setTotalBytes(long totalBytes) { this.totalBytes = totalBytes; }

    public DownloadStatus getStatus() { return status; }
    public void setStatus(DownloadStatus status) { this.status = status; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public double getSpeedBytesPerSec() { return speedBytesPerSec; }
    public void setSpeedBytesPerSec(double speed) { this.speedBytesPerSec = speed; }

    public int getSpeedLimitKb() { return speedLimitKb; }
    public void setSpeedLimitKb(int kilobytesPerSec) { this.speedLimitKb = Math.max(0, kilobytesPerSec); }

    public int getConnections() { return connections; }
    public void setConnections(int connections) { this.connections = connections; }

    public DownloadPriority getPriority() { return priority; }
    public void setPriority(DownloadPriority priority) { this.priority = priority; }

    public int getProgressPercent() {
        long total = totalBytes;
        if (total < 0) {
            return -1;
        }
        if (total == 0) {
            return status == DownloadStatus.COMPLETED ? 100 : 0;
        }
        return (int) Math.min(100, downloadedBytes.get() * 100 / total);
    }

    @Override
    public String toString() {
        return "DownloadTask#" + id + "[" + status + ", " + downloadedBytes.get() + "/" + totalBytes + ", " + url + "]";
    }
}
