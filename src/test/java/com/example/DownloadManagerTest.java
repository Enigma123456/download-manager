package com.example;

import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.observer.DownloadListener;
import com.example.service.DownloadManager;
import com.example.support.InMemoryDownloadRepository;
import com.example.support.TestHttpServer;
import com.example.support.Wait;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DownloadManagerTest {
    private TestHttpServer server;
    private InMemoryDownloadRepository repository;
    private DownloadManager manager;
    private Path dir;

    @BeforeEach
    public void setUp() throws IOException {
        server = new TestHttpServer();
        repository = new InMemoryDownloadRepository();
        manager = new DownloadManager(repository);
        dir = Files.createTempDirectory("dm-test");
    }

    @AfterEach
    public void tearDown() throws IOException {
        manager.shutdown();
        server.close();
        try (Stream<Path> files = Files.walk(dir)) {
            files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    @Test
    public void downloadsFileCompletely() throws IOException {
        DownloadTask task = manager.add(server.url("/file.bin"), dir.toString());

        waitForStatus(task, DownloadStatus.COMPLETED);

        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
        assertEquals(TestHttpServer.DATA.length, task.getTotalBytes());
        assertEquals(100, task.getProgressPercent());
        // стан у "базі" теж оновився
        Wait.until("статус у БД", () -> repository.find(task.getId()).getStatus() == DownloadStatus.COMPLETED);
        assertEquals(TestHttpServer.DATA.length, repository.find(task.getId()).getDownloadedBytes());
    }

    @Test
    public void pauseThenResumeProducesIdenticalFile() throws IOException {
        DownloadTask task = manager.add(server.url("/slow.bin"), dir.toString());

        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000);
        assertTrue(manager.pause(task.getId()));
        waitForStatus(task, DownloadStatus.PAUSED);
        Wait.until("потік зупинено", () -> !manager.isActive(task.getId()));

        long pausedAt = task.getDownloadedBytes();
        assertTrue(pausedAt < TestHttpServer.DATA.length, "пауза мала спрацювати до завершення");
        assertEquals(pausedAt, Files.size(Path.of(task.getSavePath())), "розмір файлу = завантажені байти");
        assertEquals(DownloadStatus.PAUSED, repository.find(task.getId()).getStatus());

        assertTrue(manager.resume(task.getId()));
        waitForStatus(task, DownloadStatus.COMPLETED);

        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())),
                "після докачування файл має бути ідентичним оригіналу");
    }

    @Test
    public void resumeRestartsFromScratchWhenServerIgnoresRange() throws IOException {
        DownloadTask task = manager.add(server.url("/slow-norange.bin"), dir.toString());

        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000);
        manager.pause(task.getId());
        waitForStatus(task, DownloadStatus.PAUSED);
        Wait.until("потік зупинено", () -> !manager.isActive(task.getId()));

        assertTrue(manager.resume(task.getId()));
        waitForStatus(task, DownloadStatus.COMPLETED);

        // Старий код дописав би весь файл у кінець часткового і зіпсував його
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void followsRedirects() throws IOException {
        DownloadTask task = manager.add(server.url("/redirect"), dir.toString());

        waitForStatus(task, DownloadStatus.COMPLETED);

        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void missingFileEndsWithErrorAndCanBeRetried() {
        DownloadTask task = manager.add(server.url("/missing.bin"), dir.toString());

        waitForStatus(task, DownloadStatus.ERROR);

        assertNotNull(task.getErrorMessage());
        assertTrue(task.getErrorMessage().contains("404"), task.getErrorMessage());
        assertTrue(task.getStatus().canResume());
    }

    @Test
    public void removeDeletesRecordAndOptionallyFile() {
        DownloadTask keepFile = manager.add(server.url("/file.bin"), dir.toString());
        waitForStatus(keepFile, DownloadStatus.COMPLETED);
        DownloadTask dropFile = manager.add(server.url("/file.bin"), dir.toString());
        waitForStatus(dropFile, DownloadStatus.COMPLETED);

        manager.remove(keepFile.getId(), false);
        manager.remove(dropFile.getId(), true);

        assertNull(repository.find(keepFile.getId()));
        assertNull(repository.find(dropFile.getId()));
        assertNull(manager.findTask(keepFile.getId()));
        assertTrue(Files.exists(Path.of(keepFile.getSavePath())), "файл лишається, якщо не просили видаляти");
        assertFalse(Files.exists(Path.of(dropFile.getSavePath())), "файл має бути видалений");
    }

    @Test
    public void removeStopsRunningDownload() {
        DownloadTask task = manager.add(server.url("/slow.bin"), dir.toString());
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 10_000);

        manager.remove(task.getId(), true);

        assertFalse(manager.isActive(task.getId()));
        assertNull(repository.find(task.getId()));
        assertFalse(Files.exists(Path.of(task.getSavePath())));
    }

    @Test
    public void sameUrlTwiceGetsDifferentFileNames() {
        DownloadTask first = manager.add(server.url("/slow.bin"), dir.toString());
        DownloadTask second = manager.add(server.url("/slow.bin"), dir.toString());

        assertNotEquals(first.getSavePath(), second.getSavePath());
    }

    @Test
    public void interruptedDownloadsBecomePausedOnStartup() {
        int id = repository.add(new DownloadTask("http://127.0.0.1/x.bin", dir.resolve("x.bin").toString()));
        repository.update(id, 1234, 5000, DownloadStatus.DOWNLOADING);   // програму закрили посеред завантаження

        DownloadManager restarted = new DownloadManager(repository);
        restarted.loadFromDatabase();

        assertEquals(DownloadStatus.PAUSED, restarted.findTask(id).getStatus());
        assertEquals(DownloadStatus.PAUSED, repository.find(id).getStatus());
        assertEquals(1234, restarted.findTask(id).getDownloadedBytes());
        restarted.shutdown();
    }

    @Test
    public void notifiesListeners() {
        AtomicInteger added = new AtomicInteger();
        AtomicInteger progress = new AtomicInteger();
        AtomicInteger removed = new AtomicInteger();
        Set<DownloadStatus> statuses = ConcurrentHashMap.newKeySet();
        manager.addListener(new DownloadListener() {
            @Override public void onTaskAdded(DownloadTask t) { added.incrementAndGet(); }
            @Override public void onTaskRemoved(DownloadTask t) { removed.incrementAndGet(); }
            @Override public void onProgress(DownloadTask t) { progress.incrementAndGet(); }
            @Override public void onStatusChanged(DownloadTask t) { statuses.add(t.getStatus()); }
        });

        DownloadTask task = manager.add(server.url("/slow.bin"), dir.toString());
        waitForStatus(task, DownloadStatus.COMPLETED);
        Wait.until("подія про завершення", () -> statuses.contains(DownloadStatus.COMPLETED));
        manager.remove(task.getId(), true);

        assertEquals(1, added.get());
        assertTrue(progress.get() > 0, "слухач має отримувати події прогресу");
        assertEquals(1, removed.get());
    }

    private static void waitForStatus(DownloadTask task, DownloadStatus expected) {
        Wait.until("статус " + expected + " (зараз " + task.getStatus() + ", "
                        + task.getErrorMessage() + ")",
                () -> task.getStatus() == expected, 15_000);
    }
}
