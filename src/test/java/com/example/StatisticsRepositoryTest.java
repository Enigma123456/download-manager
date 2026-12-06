package com.example;

import com.example.repository.DatabaseContext;
import com.example.repository.StatisticsRepository;
import com.example.repository.StatisticsRepository.DownloadRecord;
import com.example.repository.StatisticsRepository.Summary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Перевіряє SQL-запити статистики на справжній SQLite (тимчасовий файл). */
public class StatisticsRepositoryTest {

    private static DownloadRecord record(String file, String host, long bytes, long transferred,
                                         long durationMs, double speed, double peak, String result) {
        return new DownloadRecord(file, "https://" + host + "/" + file, host, bytes, transferred, durationMs, speed, peak, result);
    }

    private StatisticsRepository repositoryWithSampleData(Path dir) {
        StatisticsRepository repo = new StatisticsRepository(new DatabaseContext(dir.resolve("stats.db").toString()));
        repo.add(record("a.bin", "x.com", 1000, 1000, 500, 2000.0, 3000.0, "COMPLETED"));
        repo.add(record("b.bin", "x.com", 3000, 2000, 1000, 2000.0, 0.0, "COMPLETED"));   // старий запис без піку
        repo.add(record("c.bin", "y.org", 500, 500, 100, 5000.0, 7000.0, "COMPLETED"));
        repo.add(record("d.bin", "y.org", 0, 0, 50, 0.0, 9999.0, "ERROR"));
        return repo;
    }

    @Test
    public void summaryCountsOnlyCompletedForVolumeAndSpeed(@TempDir Path dir) {
        Summary summary = repositoryWithSampleData(dir).getSummary();

        assertEquals(3, summary.completed());
        assertEquals(1, summary.failed());
        assertEquals(4500, summary.totalBytes());
        assertEquals(7000.0, summary.maxSpeed(), 0.001, "найвища швидкість = найбільший пік серед завершених");
        assertEquals(533, summary.averageDurationMs(), "середній час завантаження, мс");
        assertEquals(3500 * 1000.0 / 1600, summary.averageSpeed(), 0.001);
    }

    @Test
    public void emptyDatabaseGivesZeroSummary(@TempDir Path dir) {
        StatisticsRepository repo = new StatisticsRepository(new DatabaseContext(dir.resolve("empty.db").toString()));

        Summary summary = repo.getSummary();

        assertEquals(0, summary.completed());
        assertEquals(0, summary.averageSpeed(), 0.001);
        assertEquals(0, repo.getDaily(30).size());
    }

    @Test
    public void dailyAndHostBreakdown(@TempDir Path dir) {
        StatisticsRepository repo = repositoryWithSampleData(dir);

        var days = repo.getDaily(30);
        assertEquals(1, days.size());
        assertEquals(LocalDate.now().toString(), days.get(0).day());
        assertEquals(3, days.get(0).count());
        assertEquals(4500, days.get(0).bytes());

        var hosts = repo.getTopHosts(10);
        assertEquals("x.com", hosts.get(0).host());
        assertEquals(4000, hosts.get(0).bytes());
        assertEquals("y.org", hosts.get(1).host());
        assertEquals(500, hosts.get(1).bytes(), "завантаження з помилкою не входить в обсяг");
    }
}
