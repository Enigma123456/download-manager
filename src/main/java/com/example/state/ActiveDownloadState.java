package com.example.state;

import com.example.model.DownloadTask;

public class ActiveDownloadState implements DownloadState {
    @Override
    public void pause(DownloadTask task) {
        task.setState(new PausedDownloadState());
    }

    @Override
    public void resume(DownloadTask task) {
        // Вже завантажується, нічого не робимо
    }

    @Override
    public String getStatusName() {
        return "Downloading";
    }
}