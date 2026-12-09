package com.example.controller;

import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.util.FileNames;

public class StartDownloadCommand implements DownloadCommand {
    private final DownloadManager manager;
    private final String url;
    private final String directory;
    private DownloadTask createdTask;

    public StartDownloadCommand(DownloadManager manager, String url, String directory) {
        this.manager = manager;
        this.url = url;
        this.directory = directory;
    }

    @Override
    public void execute() {
        createdTask = manager.add(url, directory);
    }

    public DownloadTask getCreatedTask() {
        return createdTask;
    }

    @Override
    public boolean isUndoable() {
        return createdTask != null;
    }

    @Override
    public boolean undo() {
        if (createdTask == null || manager.findTask(createdTask.getId()) != createdTask
                || createdTask.getStatus() == DownloadStatus.COMPLETED) {
            return false;
        }
        manager.remove(createdTask.getId(), true);
        return true;
    }

    @Override
    public String getDescription() {
        return "Додавання «" + FileNames.nameOf(createdTask.getSavePath()) + "»";
    }
}