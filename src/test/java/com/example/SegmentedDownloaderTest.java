package com.example;

import com.example.downloader.SegmentedDownloader;
import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.service.DownloadManager;
import com.example.support.InMemoryDownloadRepository;
import com.example.support.TestHttpServer;
import com.example.support.Wait;
import com.example.util.PartFiles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Завантаження кількома з'єднаннями (Template Method: другий підклас) на локальному сервері. */
public class SegmentedDownloaderTest {
    private static final long KB = 1024;
    private static final long SMALL_SEGMENT = 50_000;   // 400 000 байт -> до 8 частин

    private TestHttpServer server;
    private InMemoryDownloadRepository repository;
    private DownloadManager manager;
    private Path dir;

    @BeforeEach
    public void setUp() throws IOException {
        server = new TestHttpServer();
        repository = new InMemoryDownloadRepository();
        manager = newManager(4, SMALL_SEGMENT);
        dir = Files.createTempDirectory("dm-segment-test");
    }

    @AfterEach
    public void tearDown() {
        manager.shutdown();
        server.close();
    }

    private DownloadManager newManager(int segments, long minSegmentBytes) {
        return new DownloadManager(repository,
                (task, callback) -> new SegmentedDownloader(task, callback, () -> segments, minSegmentBytes));
    }

    private DownloadTask add(String path) {
        return manager.add(server.url(path), dir.toString());
    }

    private void waitIdle(DownloadTask task, DownloadStatus status) {
        Wait.until("статус " + status + " (зараз " + task.getStatus() + ", " + task.getErrorMessage() + ")",
                () -> task.getStatus() == status && !manager.isActive(task.getId()), 20_000);
    }

    private long filesInDir() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.count();
        }
    }

    @Test
    public void downloadsInSeveralPartsAndProducesIdenticalFile() throws IOException {
        DownloadTask task = add("/file.bin");

        waitIdle(task, DownloadStatus.COMPLETED);

        assertEquals(4, task.getConnections());
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
        assertEquals(TestHttpServer.DATA.length, task.getTotalBytes());
        assertEquals(1, filesInDir(), "тимчасові part-файли мають зникнути після злиття");
    }

    @Test
    public void followsRedirectsBeforeSplittingTheFile() throws IOException {
        DownloadTask task = add("/redirect");

        waitIdle(task, DownloadStatus.COMPLETED);

        assertEquals(4, task.getConnections());
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void pauseKeepsPartsAndResumeFinishesTheFile() throws IOException {
        DownloadTask task = add("/veryslow.bin");
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000, 10_000);

        assertTrue(manager.pause(task.getId()));
        waitIdle(task, DownloadStatus.PAUSED);

        Path target = Path.of(task.getSavePath());
        assertEquals(4, PartFiles.countExisting(target));
        long sumOfParts = 0;
        for (int i = 0; i < 4; i++) {
            sumOfParts += Files.size(PartFiles.partPath(target, i));
        }
        assertEquals(sumOfParts, task.getDownloadedBytes(), "прогрес = сума розмірів частин");
        assertTrue(task.getDownloadedBytes() < TestHttpServer.DATA.length, "пауза мала спрацювати до завершення");

        assertTrue(manager.resume(task.getId()));
        waitIdle(task, DownloadStatus.COMPLETED);

        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(target));
        assertEquals(0, PartFiles.countExisting(target));
        assertEquals(1, filesInDir());
    }

    @Test
    public void downloadContinuesFromPartsAfterApplicationRestart() throws IOException {
        DownloadTask task = add("/veryslow.bin");
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000, 10_000);
        manager.pause(task.getId());
        waitIdle(task, DownloadStatus.PAUSED);
        int id = task.getId();
        manager.shutdown();                                   // «закрили програму»

        DownloadManager restarted = newManager(4, SMALL_SEGMENT);   // «відкрили знову»: той самий сховок
        restarted.loadFromDatabase();
        DownloadTask loaded = restarted.findTask(id);
        try {
            assertEquals(DownloadStatus.PAUSED, loaded.getStatus());
            assertTrue(restarted.resume(id));
            Wait.until("завершення", () -> loaded.getStatus() == DownloadStatus.COMPLETED
                    && !restarted.isActive(id), 20_000);

            assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(loaded.getSavePath())));
        } finally {
            restarted.shutdown();
        }
    }

    @Test
    public void fallsBackToSingleConnectionWhenServerIgnoresRange() throws IOException {
        DownloadTask task = add("/norange.bin");

        waitIdle(task, DownloadStatus.COMPLETED);

        assertEquals(1, task.getConnections());
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
        assertEquals(1, filesInDir());
    }

    @Test
    public void smallFilesAreNotSplit() throws IOException {
        manager.shutdown();
        manager = newManager(4, 1024 * 1024);                 // мінімальна частина 1 МБ, а файл 400 КБ

        DownloadTask task = add("/file.bin");
        waitIdle(task, DownloadStatus.COMPLETED);

        assertEquals(1, task.getConnections());
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void singleConnectionSettingDisablesSplitting() throws IOException {
        manager.shutdown();
        manager = newManager(1, SMALL_SEGMENT);

        DownloadTask task = add("/file.bin");
        waitIdle(task, DownloadStatus.COMPLETED);

        assertEquals(1, task.getConnections());
        assertEquals(0, PartFiles.countExisting(Path.of(task.getSavePath())));
    }

    @Test
    public void speedLimitIsSharedByAllConnectionsOfOneFile() throws IOException {
        manager.setGlobalSpeedLimit(200 * KB);                // 400 000 байт мають качатись майже 2 секунди
        long start = System.nanoTime();

        DownloadTask task = add("/file.bin");
        waitIdle(task, DownloadStatus.COMPLETED);

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs >= 1200, "ліміт діє на файл у цілому, а не на кожне з'єднання: " + elapsedMs + " мс");
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void deletingWithFileAlsoRemovesTemporaryParts() throws IOException {
        DownloadTask task = add("/veryslow.bin");
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000, 10_000);
        manager.pause(task.getId());
        waitIdle(task, DownloadStatus.PAUSED);
        assertTrue(filesInDir() >= 4);

        manager.remove(task.getId(), true);

        assertEquals(0, filesInDir(), "після видалення разом із файлом у папці не лишається нічого");
    }

    @Test
    public void adaptsToServerThatAllowsOnlyTwoConnections() throws IOException {
        DownloadTask task = add("/limited.bin");          // сервер дозволяє 2 з'єднання, а ми просимо 4

        waitIdle(task, DownloadStatus.COMPLETED);

        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
        assertTrue(task.getConnections() <= 2, "кількість з'єднань має зменшитись, а вона " + task.getConnections());
        assertEquals(1, filesInDir());
    }

    @Test
    public void givesClearErrorWhenServerKeepsRefusing() {
        DownloadTask task = add("/busy-after-probe.bin");

        Wait.until("помилка", () -> task.getStatus() == DownloadStatus.ERROR, 30_000);

        assertTrue(task.getErrorMessage().contains("429"), task.getErrorMessage());
        assertTrue(task.getErrorMessage().contains("обмежив"), task.getErrorMessage());
    }

    @Test
    public void errorInOnePartStopsTheWholeDownloadWithMessage() {
        DownloadTask task = add("/missing.bin");

        Wait.until("помилка", () -> task.getStatus() == DownloadStatus.ERROR, 10_000);

        assertTrue(task.getErrorMessage().contains("404"), task.getErrorMessage());
        assertFalse(manager.isActive(task.getId()) && task.getStatus() != DownloadStatus.ERROR);
    }
}
