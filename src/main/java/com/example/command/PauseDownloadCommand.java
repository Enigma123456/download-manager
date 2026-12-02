package com.example.command;

import com.example.repository.DownloadRepository;
import com.example.model.DownloadTask;

import java.util.Map;

public class PauseDownloadCommand implements DownloadCommand {
    private final DownloadTask task;
    private final DownloadRepository repository;
    private final Map<Integer, DownloadTask> activeTasks;

    public PauseDownloadCommand(DownloadTask task, DownloadRepository repository, Map<Integer, DownloadTask> activeTasks) {
        this.task = task;
        this.repository = repository;
        this.activeTasks = activeTasks;
    }

    @Override
    public void execute() {
        if (task == null) {
            return;
        }
        int taskId = task.getTaskId();
        task.pauseTask();
        activeTasks.remove(taskId);
        repository.update(taskId, task.getDownloadedBytes(), task.getStatus());
    }
}