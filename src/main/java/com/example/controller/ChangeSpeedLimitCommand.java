package com.example.controller;

import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.util.FileNames;

public class ChangeSpeedLimitCommand implements DownloadCommand {
    private final DownloadManager manager;
    private final DownloadTask task;
    private final int newLimitKb;
    private int oldLimitKb;
    private boolean changed;

    public ChangeSpeedLimitCommand(DownloadManager manager, DownloadTask task, int newLimitKb) {
        this.manager = manager;
        this.task = task;
        this.newLimitKb = Math.max(0, newLimitKb);
    }

    @Override
    public void execute() {
        oldLimitKb = task.getSpeedLimitKb();
        changed = oldLimitKb != newLimitKb;
        if (changed) {
            manager.setSpeedLimit(task, newLimitKb);
        }
    }

    @Override
    public boolean isUndoable() {
        return changed;
    }

    @Override
    public boolean undo() {
        manager.setSpeedLimit(task, oldLimitKb);
        return true;
    }

    @Override
    public String getDescription() {
        return "Ліміт «" + FileNames.nameOf(task.getSavePath()) + "»: "
                + (newLimitKb > 0 ? newLimitKb + " КБ/с" : "без обмеження");
    }
}
