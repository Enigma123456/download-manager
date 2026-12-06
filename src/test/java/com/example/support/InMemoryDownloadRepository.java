package com.example.support;

import com.example.model.DownloadPriority;
import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.repository.DownloadRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Репозиторій у пам'яті: тести менеджера не чіпають справжню manager.db. */
public class InMemoryDownloadRepository extends DownloadRepository {
    private final Map<Integer, DownloadTask> rows = new TreeMap<>();
    private int nextId = 1;

    public InMemoryDownloadRepository() {
        super(null);
    }

    @Override
    public synchronized int add(DownloadTask task) {
        int id = nextId++;
        rows.put(id, copy(id, task.getUrl(), task.getSavePath(),
                task.getDownloadedBytes(), task.getTotalBytes(), task.getStatus(), task.getPriority(),
                task.getSpeedLimitKb()));
        return id;
    }

    @Override
    public synchronized void update(int taskId, long downloadedBytes, long totalBytes, DownloadStatus status) {
        DownloadTask old = rows.get(taskId);
        if (old != null) {
            rows.put(taskId, copy(taskId, old.getUrl(), old.getSavePath(), downloadedBytes, totalBytes, status,
                    old.getPriority(), old.getSpeedLimitKb()));
        }
    }

    @Override
    public synchronized void updatePriority(int taskId, DownloadPriority priority) {
        DownloadTask old = rows.get(taskId);
        if (old != null) {
            old.setPriority(priority);
        }
    }

    @Override
    public synchronized void updateSpeedLimit(int taskId, int kilobytesPerSec) {
        DownloadTask old = rows.get(taskId);
        if (old != null) {
            old.setSpeedLimitKb(kilobytesPerSec);
        }
    }

    @Override
    public synchronized void delete(int taskId) {
        rows.remove(taskId);
    }

    @Override
    public synchronized List<DownloadTask> getAll() {
        List<DownloadTask> copy = new ArrayList<>();
        for (DownloadTask t : rows.values()) {
            copy.add(copy(t.getId(), t.getUrl(), t.getSavePath(),
                    t.getDownloadedBytes(), t.getTotalBytes(), t.getStatus(), t.getPriority(),
                    t.getSpeedLimitKb()));
        }
        return copy;
    }

    private static DownloadTask copy(int id, String url, String path, long downloaded, long total,
                                     DownloadStatus status, DownloadPriority priority, int speedLimitKb) {
        DownloadTask task = new DownloadTask(id, url, path, downloaded, total, status);
        task.setPriority(priority);
        task.setSpeedLimitKb(speedLimitKb);
        return task;
    }

    /** Те, що зараз лежить у "базі" для цього ID (або null). */
    public synchronized DownloadTask find(int id) {
        return getAll().stream().filter(t -> t.getId() == id).findFirst().orElse(null);
    }
}
