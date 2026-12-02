package com.example.command;

import com.example.repository.DownloadRepository;
import com.example.model.DownloadTask;

import java.util.Map;

public class StartDownloadCommand implements DownloadCommand {
    private final DownloadTask task;
    private final DownloadRepository repository;
    private final Map<Integer, DownloadTask> activeTasks;

    public StartDownloadCommand(DownloadTask task, DownloadRepository repository, Map<Integer, DownloadTask> activeTasks) {
        this.task = task;
        this.repository = repository;
        this.activeTasks = activeTasks;
    }

    @Override
    public void execute() {
        int taskId = repository.add(task);
        if (taskId != -1) {
            task.setTaskId(taskId);
            activeTasks.put(taskId, task);
            task.start();
        }
    }
}