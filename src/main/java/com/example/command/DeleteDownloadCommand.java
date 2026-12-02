package com.example.command;

import com.example.repository.DownloadRepository;
import com.example.model.DownloadTask;

import java.util.Map;

public class DeleteDownloadCommand implements DownloadCommand {
    private final int taskId;
    private final DownloadTask task;
    private final DownloadRepository repository;
    private final Map<Integer, DownloadTask> activeTasks;

    public DeleteDownloadCommand(int taskId, DownloadTask task, DownloadRepository repository, Map<Integer, DownloadTask> activeTasks) {
        this.taskId = taskId;
        this.task = task;
        this.repository = repository;
        this.activeTasks = activeTasks;
    }

    @Override
    public void execute() {
        if (task != null) {
            task.pauseTask();
            activeTasks.remove(taskId);
        }
        repository.delete(taskId);
    }
}