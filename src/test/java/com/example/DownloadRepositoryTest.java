package com.example;

import com.example.model.DownloadPriority;
import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.repository.DatabaseContext;
import com.example.repository.DownloadRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Перевіряє справжню SQLite, але у тимчасовому файлі, а не у вашій manager.db. */
public class DownloadRepositoryTest {

    @Test
    public void addUpdateDeleteCycle(@TempDir Path tempDir) {
        DownloadRepository repo = new DownloadRepository(new DatabaseContext(tempDir.resolve("test.db").toString()));

        int id = repo.add(new DownloadTask("https://test.com/dummy.pdf", "dummy.pdf"));
        assertTrue(id > 0, "add() має повернути згенерований ID");

        repo.update(id, 5000, 10000, DownloadStatus.PAUSED);

        DownloadTask loaded = find(repo.getAll(), id);
        assertNotNull(loaded);
        assertEquals(5000, loaded.getDownloadedBytes());
        assertEquals(10000, loaded.getTotalBytes());
        assertEquals(DownloadStatus.PAUSED, loaded.getStatus());
        assertEquals("https://test.com/dummy.pdf", loaded.getUrl());

        repo.delete(id);
        assertEquals(0, repo.getAll().size());
    }

    @Test
    public void getAllKeepsInsertionOrder(@TempDir Path tempDir) {
        DownloadRepository repo = new DownloadRepository(new DatabaseContext(tempDir.resolve("order.db").toString()));
        int first = repo.add(new DownloadTask("https://a.com/1", "1"));
        int second = repo.add(new DownloadTask("https://a.com/2", "2"));

        List<DownloadTask> all = repo.getAll();
        assertEquals(first, all.get(0).getId());
        assertEquals(second, all.get(1).getId());
    }

    @Test
    public void priorityIsStoredAndDefaultsToNormal(@TempDir Path tempDir) {
        DownloadRepository repo = new DownloadRepository(new DatabaseContext(tempDir.resolve("prio.db").toString()));

        DownloadTask high = new DownloadTask("https://a.com/high", "high");
        high.setPriority(DownloadPriority.HIGH);
        int highId = repo.add(high);
        int normalId = repo.add(new DownloadTask("https://a.com/normal", "normal"));

        assertEquals(DownloadPriority.HIGH, find(repo.getAll(), highId).getPriority());
        assertEquals(DownloadPriority.NORMAL, find(repo.getAll(), normalId).getPriority());

        repo.updatePriority(normalId, DownloadPriority.LOW);
        assertEquals(DownloadPriority.LOW, find(repo.getAll(), normalId).getPriority());
    }

    @Test
    public void individualSpeedLimitIsStored(@TempDir Path tempDir) {
        DownloadRepository repo = new DownloadRepository(new DatabaseContext(tempDir.resolve("limit.db").toString()));
        DownloadTask limited = new DownloadTask("https://a.com/l", "l");
        limited.setSpeedLimitKb(300);
        int limitedId = repo.add(limited);
        int plainId = repo.add(new DownloadTask("https://a.com/p", "p"));

        assertEquals(300, find(repo.getAll(), limitedId).getSpeedLimitKb());
        assertEquals(0, find(repo.getAll(), plainId).getSpeedLimitKb());

        repo.updateSpeedLimit(plainId, 50);
        assertEquals(50, find(repo.getAll(), plainId).getSpeedLimitKb());
    }

    private static DownloadTask find(List<DownloadTask> tasks, int id) {
        return tasks.stream().filter(t -> t.getId() == id).findFirst().orElse(null);
    }
}
