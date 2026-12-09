package com.example.controller;

import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.util.FileNames;

public class DeleteDownloadCommand implements DownloadCommand {
    private final DownloadManager manager;
    private final DownloadTask task;
    private final boolean deleteFile;

    public DeleteDownloadCommand(DownloadManager manager, DownloadTask task, boolean deleteFile) {
        this.manager = manager;
        this.task = task;
        this.deleteFile = deleteFile;
    }

    @Override
    public void execute() {
        manager.remove(task.getId(), deleteFile);
    }

    @Override
    public boolean isUndoable() {
        return !deleteFile;
    }

    @Override
    public boolean undo() {
        return !deleteFile && manager.restore(task);
    }

    @Override
    public String getDescription() {
        return "Видалення «" + FileNames.nameOf(task.getSavePath()) + "»";
    }
}