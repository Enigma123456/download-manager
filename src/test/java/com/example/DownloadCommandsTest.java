package com.example;

import com.example.controller.ChangePriorityCommand;
import com.example.controller.ChangeSpeedLimitCommand;
import com.example.controller.CommandHistory;
import com.example.controller.DeleteDownloadCommand;
import com.example.controller.PauseDownloadCommand;
import com.example.controller.ResumeDownloadCommand;
import com.example.controller.StartDownloadCommand;
import com.example.model.DownloadPriority;
import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Тести патерна Command: виконання та скасування (undo) дій через CommandHistory. */
public class DownloadCommandsTest {
    private TestHttpServer server;
    private InMemoryDownloadRepository repository;
    private DownloadManager manager;
    private CommandHistory history;
    private Path dir;

    @BeforeEach
    public void setUp() throws IOException {
        server = new TestHttpServer();
        repository = new InMemoryDownloadRepository();
        manager = new DownloadManager(repository);
        history = new CommandHistory();
        dir = Files.createTempDirectory("dm-cmd-test");
    }

    @AfterEach
    public void tearDown() {
        manager.shutdown();
        server.close();
    }

    private DownloadTask start(String path) {
        StartDownloadCommand start = new StartDownloadCommand(manager, server.url(path), dir.toString());
        history.execute(start);
        return start.getCreatedTask();
    }

    private void waitUntilIdle(DownloadTask task, DownloadStatus status) {
        Wait.until("статус " + status, () -> task.getStatus() == status && !manager.isActive(task.getId()), 15_000);
    }

    @Test
    public void startCommandSavesTaskAndCanBeUndone() {
        DownloadTask task = start("/slow.bin");
        assertNotNull(task);
        assertTrue(task.getId() > 0, "Start має зберегти завдання в БД і призначити ID");
        assertNotNull(repository.find(task.getId()));
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 10_000);

        assertTrue(history.undo());

        assertNull(manager.findTask(task.getId()));
        assertNull(repository.find(task.getId()));
        assertFalse(Files.exists(Path.of(task.getSavePath())), "недокачаний файл має бути прибраний");
    }

    @Test
    public void undoOfStartIsRejectedForCompletedDownload() {
        DownloadTask task = start("/file.bin");
        waitUntilIdle(task, DownloadStatus.COMPLETED);

        assertFalse(history.undo());

        assertNotNull(manager.findTask(task.getId()), "завершене завантаження не видаляємо");
        assertTrue(Files.exists(Path.of(task.getSavePath())));
    }

    @Test
    public void undoOfPauseResumesDownload() throws IOException {
        DownloadTask task = start("/slow.bin");
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000);

        history.execute(new PauseDownloadCommand(manager, task));
        assertEquals("Пауза «" + Path.of(task.getSavePath()).getFileName() + "»", history.peekDescription());
        assertTrue(history.undo());

        waitUntilIdle(task, DownloadStatus.COMPLETED);
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void undoOfResumePausesAgain() {
        DownloadTask task = start("/slow.bin");
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000);
        history.execute(new PauseDownloadCommand(manager, task));
        waitUntilIdle(task, DownloadStatus.PAUSED);

        ResumeDownloadCommand resume = new ResumeDownloadCommand(manager, task);
        history.execute(resume);
        assertTrue(resume.isSuccessful());
        assertTrue(history.undo());                       // скасовуємо продовження

        waitUntilIdle(task, DownloadStatus.PAUSED);
        assertTrue(task.getDownloadedBytes() < TestHttpServer.DATA.length);
    }

    @Test
    public void undoOfRecordDeletionRestoresTaskAndKeepsOldCommandsWorking() {
        DownloadTask task = start("/file.bin");
        waitUntilIdle(task, DownloadStatus.COMPLETED);
        int oldId = task.getId();

        history.execute(new DeleteDownloadCommand(manager, task, false));
        assertNull(manager.findTask(oldId));
        assertNull(repository.find(oldId));
        assertTrue(Files.exists(Path.of(task.getSavePath())), "файл лишається, видалено лише запис");

        assertTrue(history.undo());

        assertEquals(task, manager.findTask(task.getId()), "відновлено той самий об'єкт");
        assertNotNull(repository.find(task.getId()), "запис знову є в базі");
        assertEquals(DownloadStatus.COMPLETED, task.getStatus());
        assertEquals(TestHttpServer.DATA.length, repository.find(task.getId()).getDownloadedBytes());
    }

    @Test
    public void restoredRunningDownloadComesBackPausedAndCanBeResumed() throws IOException {
        DownloadTask task = start("/slow.bin");
        Wait.until("початок завантаження", () -> task.getDownloadedBytes() > 20_000);

        history.execute(new DeleteDownloadCommand(manager, task, false));
        assertTrue(history.undo());                        // скасовуємо видалення
        assertEquals(DownloadStatus.PAUSED, task.getStatus());

        assertTrue(manager.resume(task.getId()));
        waitUntilIdle(task, DownloadStatus.COMPLETED);
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
    }

    @Test
    public void deletionTogetherWithFileCannotBeUndone() {
        DownloadTask task = start("/file.bin");
        waitUntilIdle(task, DownloadStatus.COMPLETED);
        assertFalse(history.undo(), "прибираємо команду Start з історії (її скасувати не можна)");

        history.execute(new DeleteDownloadCommand(manager, task, true));

        assertFalse(history.canUndo(), "незворотна команда не потрапляє в історію");
        assertFalse(Files.exists(Path.of(task.getSavePath())));
    }

    @Test
    public void priorityChangeCanBeUndone() {
        DownloadTask task = start("/slow.bin");
        assertEquals(DownloadPriority.NORMAL, task.getPriority());

        history.execute(new ChangePriorityCommand(manager, task, DownloadPriority.HIGH));
        assertEquals(DownloadPriority.HIGH, task.getPriority());
        assertEquals(DownloadPriority.HIGH, repository.find(task.getId()).getPriority());

        assertTrue(history.undo());
        assertEquals(DownloadPriority.NORMAL, task.getPriority());
        assertEquals(DownloadPriority.NORMAL, repository.find(task.getId()).getPriority());
    }

    @Test
    public void speedLimitChangeCanBeUndone() {
        DownloadTask another = start("/slow.bin");
        history.execute(new ChangeSpeedLimitCommand(manager, another, 500));
        assertEquals(500, another.getSpeedLimitKb());
        assertEquals(500, repository.find(another.getId()).getSpeedLimitKb());

        assertTrue(history.undo());
        assertEquals(0, another.getSpeedLimitKb());
        assertEquals(0, repository.find(another.getId()).getSpeedLimitKb());
    }

    @Test
    public void settingTheSameSpeedLimitIsNotRecorded() {
        DownloadTask task = manager.add(server.url("/slow.bin"), dir.toString());

        history.execute(new ChangeSpeedLimitCommand(manager, task, 0));   // ліміт і так 0

        assertFalse(history.canUndo());
    }

    @Test
    public void settingTheSamePriorityIsNotRecorded() {
        DownloadTask task = start("/slow.bin");
        history.undo();                                   // прибираємо з історії команду Start
        history.execute(new ChangePriorityCommand(manager, task, DownloadPriority.NORMAL));
        assertFalse(history.canUndo());
    }

    @Test
    public void commandThatChangedNothingIsNotRecorded() {
        DownloadTask task = start("/file.bin");
        waitUntilIdle(task, DownloadStatus.COMPLETED);
        assertFalse(history.undo());                       // очищаємо історію від команди Start

        history.execute(new PauseDownloadCommand(manager, task));     // нема що ставити на паузу
        ResumeDownloadCommand resume = new ResumeDownloadCommand(manager, task);
        history.execute(resume);                                       // завершене не продовжити

        assertFalse(resume.isSuccessful());
        assertFalse(history.canUndo());
    }
}
