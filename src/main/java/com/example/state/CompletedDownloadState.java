package com.example.state;

import com.example.model.DownloadTask;

public class CompletedDownloadState implements DownloadState {
    @Override
    public void pause(DownloadTask task) {}

    @Override
    public void resume(DownloadTask task) {}

    @Override
    public String getStatusName() {
        return "Completed";
    }
}