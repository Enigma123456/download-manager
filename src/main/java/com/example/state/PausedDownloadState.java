package com.example.state;

import com.example.model.DownloadTask;

public class PausedDownloadState implements DownloadState {
    @Override
    public void pause(DownloadTask task) {
        // Вже на паузі
    }

    @Override
    public void resume(DownloadTask task) {
        task.setState(new ActiveDownloadState());
    }

    @Override
    public String getStatusName() {
        return "Paused";
    }
}
