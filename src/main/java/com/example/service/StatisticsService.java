package com.example.service;

import com.example.model.DownloadTask;
import com.example.observer.DownloadListener;
import com.example.repository.StatisticsRepository;
import com.example.repository.StatisticsRepository.DownloadRecord;
import com.example.util.FileNames;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

public class StatisticsService implements DownloadListener {

    private static final class Session {
        boolean running;
        long startedAt;
        long bytesAtStart;
        long activeMs;
        long transferred;
        double peakSpeed;
    }

    private final StatisticsRepository repository;
    private final LongSupplier clock;
    private final Map<Integer, Session> sessions = new HashMap<>();

    public StatisticsService(StatisticsRepository repository) {
        this(repository, System::currentTimeMillis);
    }

    public StatisticsService(StatisticsRepository repository, LongSupplier clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public synchronized void onTaskAdded(DownloadTask task) {
        if (task.getStatus().canPause()) {          // нове завантаження стартує одразу
            start(task);
        }
    }

    @Override
    public synchronized void onTaskRemoved(DownloadTask task) {
        sessions.remove(task.getId());
    }

    @Override
    public synchronized void onProgress(DownloadTask task) {
        Session session = sessions.get(task.getId());
        if (session != null && session.running) {
            session.peakSpeed = Math.max(session.peakSpeed, task.getSpeedBytesPerSec());
        }
    }

    @Override
    public synchronized void onStatusChanged(DownloadTask task) {
        switch (task.getStatus()) {
            case DOWNLOADING -> start(task);
            case PAUSED -> stop(task);
            case COMPLETED -> {
                stop(task);
                finish(task, "COMPLETED");
            }
            case ERROR -> {
                stop(task);
                finish(task, "ERROR");
            }
        }
    }

    private void start(DownloadTask task) {
        Session session = sessions.computeIfAbsent(task.getId(), id -> new Session());
        if (!session.running) {
            session.running = true;
            session.startedAt = clock.getAsLong();
            session.bytesAtStart = task.getDownloadedBytes();
        }
    }

    private void stop(DownloadTask task) {
        Session session = sessions.get(task.getId());
        if (session != null && session.running) {
            session.running = false;
            session.activeMs += clock.getAsLong() - session.startedAt;
            session.transferred += Math.max(0, task.getDownloadedBytes() - session.bytesAtStart);
        }
    }

    private void finish(DownloadTask task, String result) {
        Session session = sessions.remove(task.getId());
        if (session == null) {
            session = new Session();
        }
        long bytes = task.getTotalBytes() >= 0 ? task.getTotalBytes() : task.getDownloadedBytes();
        double avgSpeed = session.activeMs > 0 ? session.transferred * 1000.0 / session.activeMs : 0;
        repository.add(new DownloadRecord(FileNames.nameOf(task.getSavePath()), task.getUrl(),
                hostOf(task.getUrl()), bytes, session.transferred, session.activeMs, avgSpeed,
                Math.max(session.peakSpeed, avgSpeed), result));
    }

    private static String hostOf(String url) {
        try {
            return URI.create(url).getHost();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
