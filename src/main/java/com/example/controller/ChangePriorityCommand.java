package com.example.controller;

import com.example.model.DownloadPriority;
import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.util.FileNames;

public class ChangePriorityCommand implements DownloadCommand {
    private final DownloadManager manager;
    private final DownloadTask task;
    private final DownloadPriority newPriority;
    private DownloadPriority oldPriority;

    public ChangePriorityCommand(DownloadManager manager, DownloadTask task, DownloadPriority newPriority) {
        this.manager = manager;
        this.task = task;
        this.newPriority = newPriority;
    }

    @Override
    public void execute() {
        oldPriority = task.getPriority();
        if (oldPriority != newPriority) {
            manager.setPriority(task, newPriority);
        }
    }

    @Override
    public boolean isUndoable() {
        return oldPriority != null && oldPriority != newPriority;
    }

    @Override
    public boolean undo() {
        manager.setPriority(task, oldPriority);
        return true;
    }

    @Override
    public String getDescription() {
        return "Пріоритет «" + FileNames.nameOf(task.getSavePath()) + "»: " + newPriority.getDisplayName();
    }
}
