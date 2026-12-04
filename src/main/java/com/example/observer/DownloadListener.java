package com.example.observer;

import com.example.model.DownloadTask;

public interface DownloadListener {
    default void onTaskAdded(DownloadTask task) {}
    default void onTaskRemoved(DownloadTask task) {}
    default void onProgress(DownloadTask task) {}
    default void onStatusChanged(DownloadTask task) {}
    default void onTaskUpdated(DownloadTask task) {}
}
