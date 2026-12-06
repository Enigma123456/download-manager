package com.example;

import com.example.model.DownloadPriority;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ліміт швидкості, розподіл між завантаженнями та пріоритети. */
public class SpeedLimitTest {
    private static final long KB = 1024;

    private TestHttpServer server;
    private InMemoryDownloadRepository repository;
    private DownloadManager manager;
    private Path dir;

    @BeforeEach
    public void setUp() throws IOException {
        server = new TestHttpServer();
        repository = new InMemoryDownloadRepository();
        manager = new DownloadManager(repository);
        dir = Files.createTempDirectory("dm-speed-test");
    }

    @AfterEach
    public void tearDown() {
        manager.shutdown();
        server.close();
    }

    private DownloadTask add(String path) {
        return manager.add(server.url(path), dir.toString());
    }

    private static void waitCompleted(DownloadTask task) {
        Wait.until("завершення " + task, () -> task.getStatus() == DownloadStatus.COMPLETED, 20_000);
    }

    @Test
    public void withoutLimitThereIsNoThrottling() {
        DownloadTask task = add("/slow.bin");
        assertEquals(0, manager.getSpeedShare(task));
    }

    @Test
    public void globalLimitSlowsDownTheDownload() throws IOException {
        manager.setGlobalSpeedLimit(200 * KB);          // 400 000 байт мають качатись майже 2 секунди
        long start = System.nanoTime();

        DownloadTask task = add("/file.bin");
        waitCompleted(task);

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs >= 1500, "завантаження мало бути повільним, а тривало " + elapsedMs + " мс");
        assertTrue(elapsedMs < 8000, "завантаження не має бути надто повільним: " + elapsedMs + " мс");
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void limitIsSharedBetweenActiveDownloads() {
        manager.setGlobalSpeedLimit(400 * KB);          // на двох: по 200 КБ/с кожному
        long start = System.nanoTime();

        DownloadTask first = add("/file.bin");
        DownloadTask second = add("/file.bin");
        waitCompleted(first);
        waitCompleted(second);

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        // Якби ліміт діяв на кожне окремо, обидва завершились би за ~1 с, а спільний ліміт дає ~2 с
        assertTrue(elapsedMs >= 1500, "ліміт має ділитись між завантаженнями, а вийшло " + elapsedMs + " мс");
    }

    @Test
    public void sharesAreProportionalToPriorityWeights() {
        DownloadTask high = add("/slow.bin");
        DownloadTask normal = add("/slow.bin");
        DownloadTask low = add("/slow.bin");
        manager.setPriority(high, DownloadPriority.HIGH);       // вага 4
        manager.setPriority(normal, DownloadPriority.NORMAL);   // вага 2
        manager.setPriority(low, DownloadPriority.LOW);         // вага 1
        manager.setGlobalSpeedLimit(7_000_000);                 // 7 частин: 4 + 2 + 1

        assertEquals(4_000_000, manager.getSpeedShare(high));
        assertEquals(2_000_000, manager.getSpeedShare(normal));
        assertEquals(1_000_000, manager.getSpeedShare(low));
    }

    @Test
    public void shareGrowsWhenOtherDownloadsFinish() {
        manager.setGlobalSpeedLimit(10_000_000);
        DownloadTask quick = add("/file.bin");
        DownloadTask slowOne = add("/slow.bin");
        Wait.until("обидва активні", () -> manager.isActive(quick.getId()) && manager.isActive(slowOne.getId()), 2000);
        assertEquals(5_000_000, manager.getSpeedShare(slowOne));

        Wait.until("quick завершився", () -> !manager.isActive(quick.getId()), 20_000);

        assertEquals(10_000_000, manager.getSpeedShare(slowOne), "решта ліміту переходить до того, хто лишився");
    }

    @Test
    public void pauseStopsThrottledDownloadQuickly() {
        manager.setGlobalSpeedLimit(50 * KB);
        DownloadTask task = add("/file.bin");
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 0, 5000);

        long start = System.nanoTime();
        manager.pause(task.getId());
        Wait.until("пауза", () -> task.getStatus() == DownloadStatus.PAUSED && !manager.isActive(task.getId()), 5000);

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs < 1500, "пауза не повинна чекати кінця «сну» обмежувача: " + elapsedMs + " мс");
    }

    @Test
    public void individualLimitSlowsDownOnlyThatFile() throws IOException {
        DownloadTask slowFile = add("/file.bin");
        manager.setSpeedLimit(slowFile, 200);                    // 200 КБ/с лише для цього файлу
        long start = System.nanoTime();
        waitCompleted(slowFile);
        long limitedMs = (System.nanoTime() - start) / 1_000_000;

        DownloadTask freeFile = add("/file.bin");
        start = System.nanoTime();
        waitCompleted(freeFile);
        long freeMs = (System.nanoTime() - start) / 1_000_000;

        assertTrue(limitedMs >= 1200, "файл з лімітом 200 КБ/с мав качатись повільно: " + limitedMs + " мс");
        assertTrue(freeMs < limitedMs, "файл без ліміту має завершитись швидше");
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(slowFile.getSavePath())));
    }

    @Test
    public void strictestOfIndividualAndGlobalLimitApplies() {
        DownloadTask task = add("/slow.bin");

        manager.setSpeedLimit(task, 100);                        // 100 КБ/с
        assertEquals(100 * KB, manager.getSpeedShare(task), "лише індивідуальний ліміт");

        manager.setGlobalSpeedLimit(10_000_000);                 // загальний ліміт значно вищий
        assertEquals(100 * KB, manager.getSpeedShare(task), "діє суворіший: індивідуальний");

        manager.setGlobalSpeedLimit(50 * KB);                    // загальний ліміт нижчий
        assertEquals(50 * KB, manager.getSpeedShare(task), "діє суворіший: частка загального");

        manager.setSpeedLimit(task, 0);                          // індивідуальний зняли
        assertEquals(50 * KB, manager.getSpeedShare(task));
    }

    @Test
    public void individualLimitIsPersistedAndAnnounced() {
        AtomicInteger updates = new AtomicInteger();
        manager.addListener(new DownloadListener() {
            @Override public void onTaskUpdated(DownloadTask t) { updates.incrementAndGet(); }
        });
        DownloadTask task = add("/slow.bin");

        manager.setSpeedLimit(task, 250);

        assertEquals(250, repository.find(task.getId()).getSpeedLimitKb());
        assertEquals(1, updates.get());
    }

    @Test
    public void priorityChangeIsPersistedAndAnnounced() {
        AtomicInteger updates = new AtomicInteger();
        manager.addListener(new DownloadListener() {
            @Override public void onTaskUpdated(DownloadTask t) { updates.incrementAndGet(); }
        });
        DownloadTask task = add("/slow.bin");

        manager.setPriority(task, DownloadPriority.HIGH);

        assertEquals(DownloadPriority.HIGH, repository.find(task.getId()).getPriority());
        assertEquals(1, updates.get());
    }
}
