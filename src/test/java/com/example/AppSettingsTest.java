package com.example;

import com.example.service.AppSettings;
import com.example.support.InMemorySettingsRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppSettingsTest {

    @Test
    public void defaults() {
        AppSettings settings = new AppSettings(new InMemorySettingsRepository());

        assertEquals(0, settings.getSpeedLimitKb());
        assertEquals(AppSettings.DEFAULT_SEGMENTS, settings.getSegmentCount());
    }

    @Test
    public void valuesAreStoredInTheRepository() {
        InMemorySettingsRepository repository = new InMemorySettingsRepository();
        AppSettings settings = new AppSettings(repository);

        settings.setSpeedLimitKb(500);
        settings.setSegmentCount(6);

        // новий об'єкт над тим самим сховищем (як після перезапуску програми) бачить збережене
        AppSettings afterRestart = new AppSettings(repository);
        assertEquals(500, afterRestart.getSpeedLimitKb());
        assertEquals(6, afterRestart.getSegmentCount());
    }

    @Test
    public void downloadDirectoryDefaultsToDownloadsAndIsRemembered() {
        InMemorySettingsRepository repository = new InMemorySettingsRepository();
        AppSettings settings = new AppSettings(repository);

        assertEquals(java.nio.file.Path.of(System.getProperty("user.home"), "Downloads").toString(), settings.getDownloadDir());

        settings.setDownloadDir("  D:/Movies ");
        settings.setDownloadDir("   ");                       // порожнє значення ігноруємо

        assertEquals("D:/Movies", new AppSettings(repository).getDownloadDir());
    }

    @Test
    public void valuesAreClampedToValidRange() {
        AppSettings settings = new AppSettings(new InMemorySettingsRepository());

        settings.setSpeedLimitKb(-5);
        settings.setSegmentCount(100);
        assertEquals(0, settings.getSpeedLimitKb());
        assertEquals(AppSettings.MAX_SEGMENTS, settings.getSegmentCount());

        settings.setSegmentCount(0);
        assertEquals(1, settings.getSegmentCount());
    }

    @Test
    public void garbageInStorageFallsBackToDefaults() {
        InMemorySettingsRepository repository = new InMemorySettingsRepository();
        repository.set("speed_limit_kb", "abc");
        repository.set("segments_per_file", "");

        AppSettings settings = new AppSettings(repository);

        assertEquals(0, settings.getSpeedLimitKb());
        assertEquals(AppSettings.DEFAULT_SEGMENTS, settings.getSegmentCount());
    }
}
