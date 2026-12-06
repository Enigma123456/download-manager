package com.example;

import com.example.repository.DatabaseContext;
import com.example.repository.SettingsRepository;
import com.example.service.AppSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Перевіряє таблицю Settings у справжній SQLite (у тимчасовому файлі). */
public class SettingsRepositoryTest {

    @Test
    public void missingKeyGivesDefault(@TempDir Path dir) {
        SettingsRepository repo = new SettingsRepository(new DatabaseContext(dir.resolve("s.db").toString()));

        assertTrue(repo.get("nothing").isEmpty());
        assertEquals(42, repo.getInt("nothing", 42));
    }

    @Test
    public void setOverwritesExistingValue(@TempDir Path dir) {
        SettingsRepository repo = new SettingsRepository(new DatabaseContext(dir.resolve("s.db").toString()));

        repo.set("key", "one");
        repo.set("key", "two");

        assertEquals("two", repo.get("key").orElseThrow());
    }

    @Test
    public void valuesSurviveReopeningTheDatabase(@TempDir Path dir) {
        String db = dir.resolve("persist.db").toString();
        new AppSettings(new SettingsRepository(new DatabaseContext(db))).setSpeedLimitKb(750);

        AppSettings reopened = new AppSettings(new SettingsRepository(new DatabaseContext(db)));

        assertEquals(750, reopened.getSpeedLimitKb());
    }
}
