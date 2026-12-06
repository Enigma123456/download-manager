package com.example.service;

import com.example.downloader.AbstractDownloader;
import com.example.downloader.HttpDownloader;
import com.example.model.DownloadPriority;
import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.observer.DownloadListener;
import com.example.repository.DownloadRepository;
import com.example.util.FileNames;
import com.example.util.PartFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class DownloadManager {

    @FunctionalInterface
    public interface DownloaderFactory {
        AbstractDownloader create(DownloadTask task, AbstractDownloader.Callback callback);
    }

    private static final class ActiveDownload {
        final DownloadTask task;
        final AbstractDownloader downloader;
        final CountDownLatch done = new CountDownLatch(1);

        ActiveDownload(DownloadTask task, AbstractDownloader downloader) {
            this.task = task;
            this.downloader = downloader;
        }
    }

    private static final long PERSIST_INTERVAL_MS = 2000;
    private static final long STOP_TIMEOUT_MS = 3000;

    private final DownloadRepository repository;
    private final DownloaderFactory downloaderFactory;
    private final ExecutorService executor = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "download-worker");
        thread.setDaemon(true);
        return thread;
    });

    private final Map<Integer, DownloadTask> tasks = new ConcurrentSkipListMap<>();
    private final Map<Integer, ActiveDownload> active = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastPersist = new ConcurrentHashMap<>();
    private final List<DownloadListener> listeners = new CopyOnWriteArrayList<>();
    private volatile long globalSpeedLimit;      // байт/с, 0 = без обмежень

    private final AbstractDownloader.Callback callback = new AbstractDownloader.Callback() {
        @Override
        public void onProgress(DownloadTask task) {
            handleProgress(task);
        }

        @Override
        public void onFinished(DownloadTask task) {
            handleFinished(task);
        }

        @Override
        public long speedLimitFor(DownloadTask task) {
            return getSpeedShare(task);
        }
    };

    public DownloadManager(DownloadRepository repository) {
        this(repository, HttpDownloader::new);
    }

    public DownloadManager(DownloadRepository repository, DownloaderFactory downloaderFactory) {
        this.repository = repository;
        this.downloaderFactory = downloaderFactory;
    }

    // ---------------- Observer ----------------

    public void addListener(DownloadListener listener) {
        listeners.add(listener);
    }

    public void removeListener(DownloadListener listener) {
        listeners.remove(listener);
    }

    private void fire(Consumer<DownloadListener> event) {
        for (DownloadListener listener : listeners) {
            try {
                event.accept(listener);
            } catch (RuntimeException e) {
                e.printStackTrace();   // один слухач не повинен ламати решту
            }
        }
    }

    // ---------------- Запуск і відновлення ----------------

    public void loadFromDatabase() {
        for (DownloadTask task : repository.getAll()) {
            if (task.getStatus() == DownloadStatus.DOWNLOADING) {
                task.setStatus(DownloadStatus.PAUSED);
                persist(task);
            }
            tasks.put(task.getId(), task);
        }
    }

    public List<DownloadTask> getTasks() {
        return new ArrayList<>(tasks.values());
    }

    public DownloadTask findTask(int id) {
        return tasks.get(id);
    }

    public boolean isActive(int id) {
        return active.containsKey(id);
    }

    // ---------------- Операції (їх викликають команди) ----------------

    public DownloadTask add(String url, String directory) {
        Path dir = Path.of(directory);
        Path target = FileNames.uniquePath(dir, FileNames.fromUrl(url), this::isPathTaken);

        DownloadTask task = new DownloadTask(url.trim(), target.toString());
        int id = repository.add(task);
        if (id < 0) {
            throw new IllegalStateException("Не вдалося зберегти завантаження в базі даних");
        }
        task.setId(id);
        tasks.put(id, task);
        fire(l -> l.onTaskAdded(task));

        startDownload(task, () -> {});
        return task;
    }

    public boolean pause(int id) {
        ActiveDownload entry = active.get(id);
        if (entry == null) {
            return false;
        }
        entry.downloader.stop();
        return true;
    }

    public boolean resume(int id) {
        DownloadTask task = tasks.get(id);
        if (task == null || !task.getStatus().canResume()) {
            return false;
        }
        return startDownload(task, () -> {      // false, якщо попередній потік ще завершується
            persist(task);
            fire(l -> l.onStatusChanged(task));
        });
    }

    public void awaitStopped(int id) {
        ActiveDownload entry = active.get(id);
        if (entry != null) {
            awaitQuietly(entry);
        }
    }

    public boolean restore(DownloadTask task) {
        if (tasks.get(task.getId()) == task) {
            return false;
        }
        if (task.getStatus() == DownloadStatus.DOWNLOADING) {
            task.setStatus(DownloadStatus.PAUSED);
        }
        task.setSpeedBytesPerSec(0);
        int id = repository.add(task);
        if (id < 0) {
            return false;
        }
        task.setId(id);
        tasks.put(id, task);
        fire(l -> l.onTaskAdded(task));
        return true;
    }

    public void remove(int id, boolean deleteFile) {
        DownloadTask task = tasks.get(id);
        if (task == null) {
            return;
        }
        ActiveDownload entry = active.get(id);
        if (entry != null) {
            entry.downloader.stop();
            awaitQuietly(entry);
        }
        repository.delete(id);
        tasks.remove(id);
        lastPersist.remove(id);

        if (deleteFile) {
            try {
                Path target = Path.of(task.getSavePath());
                Files.deleteIfExists(target);
                PartFiles.deleteAll(target);
            } catch (IOException e) {
                System.err.println("Не вдалося видалити файл: " + e.getMessage());
            }
        }
        fire(l -> l.onTaskRemoved(task));
    }

    // ---------------- Швидкість і пріоритети ----------------

    public void setGlobalSpeedLimit(long bytesPerSec) {
        this.globalSpeedLimit = Math.max(0, bytesPerSec);
    }

    public long getGlobalSpeedLimit() {
        return globalSpeedLimit;
    }

    public long getSpeedShare(DownloadTask task) {
        long individual = task.getSpeedLimitKb() * 1024L;
        long share = 0;
        long limit = globalSpeedLimit;
        if (limit > 0) {
            long totalWeight = 0;
            for (ActiveDownload entry : active.values()) {
                totalWeight += entry.task.getPriority().getWeight();
            }
            long ownWeight = task.getPriority().getWeight();
            if (totalWeight < ownWeight) {
                totalWeight = ownWeight;
            }
            share = Math.max(1024, limit * ownWeight / totalWeight);
        }
        if (individual > 0) {
            return share > 0 ? Math.min(share, individual) : individual;
        }
        return share;
    }

    public void setSpeedLimit(DownloadTask task, int kilobytesPerSec) {
        task.setSpeedLimitKb(kilobytesPerSec);
        repository.updateSpeedLimit(task.getId(), task.getSpeedLimitKb());
        fire(l -> l.onTaskUpdated(task));
    }

    public void setPriority(DownloadTask task, DownloadPriority priority) {
        task.setPriority(priority);
        repository.updatePriority(task.getId(), priority);
        fire(l -> l.onTaskUpdated(task));
    }

    public void shutdown() {
        List<ActiveDownload> running = new ArrayList<>(active.values());
        for (ActiveDownload entry : running) {
            entry.downloader.stop();
        }
        for (ActiveDownload entry : running) {
            awaitQuietly(entry);
        }
        executor.shutdown();
    }

    // ---------------- Внутрішня логіка ----------------

    private boolean startDownload(DownloadTask task, Runnable beforeLaunch) {
        ActiveDownload entry = new ActiveDownload(task, downloaderFactory.create(task, callback));
        if (active.putIfAbsent(task.getId(), entry) != null) {
            return false;
        }
        task.setStatus(DownloadStatus.DOWNLOADING);
        beforeLaunch.run();
        try {
            executor.execute(entry.downloader);
        } catch (RejectedExecutionException e) {
            active.remove(task.getId());
            task.setStatus(DownloadStatus.PAUSED);
            return false;
        }
        return true;
    }

    private void handleProgress(DownloadTask task) {
        long now = System.currentTimeMillis();
        Long last = lastPersist.get(task.getId());
        if (last == null || now - last >= PERSIST_INTERVAL_MS) {
            lastPersist.put(task.getId(), now);
            persist(task);
        }
        fire(l -> l.onProgress(task));
    }

    private void handleFinished(DownloadTask task) {
        try {
            persist(task);
            lastPersist.remove(task.getId());
        } finally {
            ActiveDownload entry = active.remove(task.getId());
            if (entry != null) {
                entry.done.countDown();
            }
        }
        fire(l -> l.onStatusChanged(task));
    }

    private void persist(DownloadTask task) {
        repository.update(task.getId(), task.getDownloadedBytes(), task.getTotalBytes(), task.getStatus());
    }

    private boolean isPathTaken(Path path) {
        if (Files.exists(path)) {
            return true;
        }
        String candidate = path.toString();
        return tasks.values().stream().anyMatch(t -> t.getSavePath().equals(candidate));
    }

    private void awaitQuietly(ActiveDownload entry) {
        try {
            entry.done.await(STOP_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
