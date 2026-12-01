package com.example.model;

import com.example.state.*;

import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class DownloadTask extends Thread {
    private int taskId;
    private String url;
    private String savePath;
    private long downloadedBytes;

    private DownloadState currentState;

    public DownloadTask(int taskId, String url, String savePath, long downloadedBytes, String statusString) {
        this.taskId = taskId;
        this.url = url;
        this.savePath = savePath;
        this.downloadedBytes = downloadedBytes;

        if ("Paused".equals(statusString)) {
            this.currentState = new PausedDownloadState();
        } else if ("Completed".equals(statusString)) {
            this.currentState = new CompletedDownloadState();
        } else if ("Error".equals(statusString)) {
            this.currentState = new ErrorDownloadState();
        } else {
            this.currentState = new ActiveDownloadState();
        }
    }

    public DownloadTask(String url, String savePath) {
        this.url = url;
        this.savePath = savePath;
        this.downloadedBytes = 0;
        this.currentState = new ActiveDownloadState(); // Початковий стан
    }

    public int getTaskId() { return taskId; }
    public void setTaskId(int taskId) { this.taskId = taskId; }
    public String getUrl() { return url; }
    public String getSavePath() { return savePath; }
    public long getDownloadedBytes() { return downloadedBytes; }

    public String getStatus() {
        return currentState.getStatusName();
    }

    public void setState(DownloadState newState) {
        this.currentState = newState;
    }

    public void pauseTask() {
        currentState.pause(this);
    }

    public void resumeTask() {
        currentState.resume(this);
    }

    @Override
    public void run() {
        try {
            URL downloadUrl = new URL(this.url);
            HttpURLConnection connection = (HttpURLConnection) downloadUrl.openConnection();

            if (this.downloadedBytes > 0) {
                connection.setRequestProperty("Range", "bytes=" + this.downloadedBytes + "-");
            }

            try (InputStream in = connection.getInputStream();
                 FileOutputStream out = new FileOutputStream(this.savePath, this.downloadedBytes > 0)) {

                byte[] buffer = new byte[4096];
                int bytesRead;

                while ((bytesRead = in.read(buffer)) != -1) {
                    if (currentState instanceof PausedDownloadState) {
                        break; // Виходимо з циклу, потік завершується
                    }
                    out.write(buffer, 0, bytesRead);
                    this.downloadedBytes += bytesRead;
                }

                if (!(currentState instanceof PausedDownloadState)) {
                    setState(new CompletedDownloadState());
                }
            }
        } catch (Exception e) {
            setState(new ErrorDownloadState());
            e.printStackTrace();
        }
    }
}
