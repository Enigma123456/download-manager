package com.example.state;

import com.example.model.DownloadTask;

public interface DownloadState {
    void pause(DownloadTask task);
    void resume(DownloadTask task);
    String getStatusName();
}
