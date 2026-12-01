package com.example.state;

import com.example.model.DownloadTask;

public class ErrorDownloadState implements DownloadState {
    @Override
    public void pause(DownloadTask task) {}

    @Override
    public void resume(DownloadTask task) {
        // При натисканні "Продовжити" після помилки, пробуємо знову
        task.setState(new ActiveDownloadState());
    }

    @Override
    public String getStatusName() {
        return "Error";
    }
}