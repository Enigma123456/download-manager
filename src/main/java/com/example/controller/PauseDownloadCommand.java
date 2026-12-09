package com.example.controller;

import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.util.FileNames;

public class PauseDownloadCommand implements DownloadCommand {
    private final DownloadManager manager;
    private final DownloadTask task;
    private boolean paused;

    public PauseDownloadCommand(DownloadManager manager, DownloadTask task) {
        this.manager = manager;
        this.task = task;
    }

    @Override
    public void execute() {
        paused = manager.pause(task.getId());
    }

    @Override
    public boolean isUndoable() {
        return paused;
    }

    @Override
    public boolean undo() {
        manager.awaitStopped(task.getId());
        return manager.resume(task.getId());
    }

    @Override
    public String getDescription() {
        return "Пауза «" + FileNames.nameOf(task.getSavePath()) + "»";
    }
}