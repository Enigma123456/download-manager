package com.example;

import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.repository.StatisticsRepository;
import com.example.repository.StatisticsRepository.DownloadRecord;
import com.example.service.StatisticsService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Логіка підрахунку статистики на фальшивому годиннику й без БД. */
public class StatisticsServiceTest {

    private static class RecordingRepository extends StatisticsRepository {
        final List<DownloadRecord> records = new ArrayList<>();

        RecordingRepository() {
            super(null);
        }

        @Override
        public synchronized void add(DownloadRecord record) {
            records.add(record);
        }
    }

    private final RecordingRepository repository = new RecordingRepository();
    private final AtomicLong clock = new AtomicLong();
    private final StatisticsService service = new StatisticsService(repository, clock::get);

    private static DownloadTask task(long total) {
        DownloadTask task = new DownloadTask(1, "https://files.example.com/path/movie.mp4",
                "C:/Downloads/movie.mp4", 0, total, DownloadStatus.DOWNLOADING);
        return task;
    }

    @Test
    public void completedDownloadIsRecordedWithSpeed() {
        DownloadTask task = task(2_000_000);
        clock.set(1000);
        service.onTaskAdded(task);

        clock.set(3000);                                   // качалось 2 секунди
        task.setDownloadedBytes(2_000_000);
        task.setStatus(DownloadStatus.COMPLETED);
        service.onStatusChanged(task);

        assertEquals(1, repository.records.size());
        DownloadRecord record = repository.records.get(0);
        assertEquals("COMPLETED", record.result());
        assertEquals("movie.mp4", record.fileName());
        assertEquals("files.example.com", record.host());
        assertEquals(2_000_000, record.bytes());
        assertEquals(2_000_000, record.transferredBytes());
        assertEquals(2000, record.durationMs());
        assertEquals(1_000_000.0, record.avgSpeed(), 0.001);
    }

    @Test
    public void timeOnPauseIsNotCounted() {
        DownloadTask task = task(3000);
        clock.set(0);
        service.onTaskAdded(task);

        clock.set(1000);                                   // 1 с качання, 1000 байт
        task.setDownloadedBytes(1000);
        task.setStatus(DownloadStatus.PAUSED);
        service.onStatusChanged(task);

        clock.set(50_000);                                 // довга пауза
        task.setStatus(DownloadStatus.DOWNLOADING);
        service.onStatusChanged(task);

        clock.set(52_000);                                 // ще 2 с качання, ще 2000 байт
        task.setDownloadedBytes(3000);
        task.setStatus(DownloadStatus.COMPLETED);
        service.onStatusChanged(task);

        DownloadRecord record = repository.records.get(0);
        assertEquals(3000, record.durationMs(), "пауза не входить у тривалість");
        assertEquals(3000, record.transferredBytes());
        assertEquals(1000.0, record.avgSpeed(), 0.001);
    }

    @Test
    public void downloadResumedAfterRestartCountsOnlyNewlyTransferredBytes() {
        DownloadTask task = new DownloadTask(7, "https://a.com/x.bin", "x.bin", 500, 1500, DownloadStatus.PAUSED);
        service.onTaskAdded(task);                         // завантажене з БД: сесії ще немає
        clock.set(10_000);
        task.setStatus(DownloadStatus.DOWNLOADING);
        service.onStatusChanged(task);                     // користувач натиснув «Продовжити»

        clock.set(11_000);
        task.setDownloadedBytes(1500);
        task.setStatus(DownloadStatus.COMPLETED);
        service.onStatusChanged(task);

        DownloadRecord record = repository.records.get(0);
        assertEquals(1500, record.bytes(), "обсяг файлу");
        assertEquals(1000, record.transferredBytes(), "за цей запуск отримано лише 1000 байт");
    }

    @Test
    public void errorIsRecordedAndNextAttemptStartsFresh() {
        DownloadTask task = task(1000);
        clock.set(0);
        service.onTaskAdded(task);

        clock.set(500);
        task.setStatus(DownloadStatus.ERROR);
        service.onStatusChanged(task);

        assertEquals(1, repository.records.size());
        assertEquals("ERROR", repository.records.get(0).result());

        clock.set(2000);
        task.setStatus(DownloadStatus.DOWNLOADING);
        service.onStatusChanged(task);
        clock.set(2400);
        task.setDownloadedBytes(1000);
        task.setStatus(DownloadStatus.COMPLETED);
        service.onStatusChanged(task);

        assertEquals(2, repository.records.size());
        assertEquals("COMPLETED", repository.records.get(1).result());
        assertEquals(400, repository.records.get(1).durationMs());
    }

    @Test
    public void peakSpeedIsTheHighestInstantaneousSpeedSeenDuringDownload() {
        DownloadTask task = task(2_000_000);
        clock.set(0);
        service.onTaskAdded(task);

        for (double speed : new double[]{100_000, 900_000, 400_000}) {
            task.setSpeedBytesPerSec(speed);
            service.onProgress(task);
        }
        clock.set(4000);
        task.setDownloadedBytes(2_000_000);
        task.setStatus(DownloadStatus.COMPLETED);
        service.onStatusChanged(task);

        DownloadRecord record = repository.records.get(0);
        assertEquals(900_000.0, record.peakSpeed(), 0.001);
        assertEquals(500_000.0, record.avgSpeed(), 0.001);
    }

    @Test
    public void progressOfPausedDownloadDoesNotChangePeak() {
        DownloadTask task = task(1000);
        clock.set(0);
        service.onTaskAdded(task);
        task.setStatus(DownloadStatus.PAUSED);
        service.onStatusChanged(task);

        task.setSpeedBytesPerSec(5_000_000);
        service.onProgress(task);                          // запізніла подія після паузи

        clock.set(100);
        task.setStatus(DownloadStatus.DOWNLOADING);
        service.onStatusChanged(task);
        clock.set(1100);
        task.setDownloadedBytes(1000);
        task.setStatus(DownloadStatus.COMPLETED);
        service.onStatusChanged(task);

        assertEquals(1000.0, repository.records.get(0).peakSpeed(), 0.001, "пік не може бути вищим за середню");
    }

    @Test
    public void removedDownloadLeavesNoTrace() {
        DownloadTask task = task(1000);
        service.onTaskAdded(task);

        service.onTaskRemoved(task);

        assertTrue(repository.records.isEmpty());
    }
}
