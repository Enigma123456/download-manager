package com.example.command;

import com.example.repository.DownloadRepository;
import com.example.model.DownloadTask;

import java.util.Map;

public class ResumeDownloadCommand implements DownloadCommand {
    private final int taskId;
    private final String url;
    private final String savePath;
    private final long downloadedBytes;
    private final DownloadRepository repository;
    private final Map<Integer, DownloadTask> activeTasks;

    public ResumeDownloadCommand(int taskId, String url, String savePath, long downloadedBytes,
                                 DownloadRepository repository, Map<Integer, DownloadTask> activeTasks) {
        this.taskId = taskId;
        this.url = url;
        this.savePath = savePath;
        this.downloadedBytes = downloadedBytes;
        this.repository = repository;
        this.activeTasks = activeTasks;
    }

    @Override
    public void execute() {
        DownloadTask resumeTask = new DownloadTask(taskId, url, savePath, downloadedBytes, "Paused");
        resumeTask.resumeTask();

        activeTasks.put(taskId, resumeTask);
        resumeTask.start();

        repository.update(taskId, downloadedBytes, resumeTask.getStatus());
    }
}