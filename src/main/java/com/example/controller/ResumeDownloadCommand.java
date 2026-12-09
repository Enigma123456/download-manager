package com.example.controller;

import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.util.FileNames;

public class ResumeDownloadCommand implements DownloadCommand {
    private final DownloadManager manager;
    private final DownloadTask task;
    private boolean successful;

    public ResumeDownloadCommand(DownloadManager manager, DownloadTask task) {
        this.manager = manager;
        this.task = task;
    }

    @Override
    public void execute() {
        successful = manager.resume(task.getId());
    }

    public boolean isSuccessful() {
        return successful;
    }

    @Override
    public boolean isUndoable() {
        return successful;
    }

    @Override
    public boolean undo() {
        return manager.pause(task.getId());
    }

    @Override
    public String getDescription() {
        return "Продовження «" + FileNames.nameOf(task.getSavePath()) + "»";
    }
}