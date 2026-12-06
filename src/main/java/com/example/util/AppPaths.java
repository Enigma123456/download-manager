package com.example.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class AppPaths {
    public static final String DATA_DIR_PROPERTY = "dm.dataDir";

    private AppPaths() {}

    public static Path dataDirectory() {
        Path directory;
        String override = System.getProperty(DATA_DIR_PROPERTY);
        if (override != null && !override.isBlank()) {
            directory = Path.of(override.trim());
        } else {
            String appData = System.getenv("APPDATA");
            boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            directory = windows && appData != null && !appData.isBlank()
                    ? Path.of(appData, "DownloadManager")
                    : Path.of(System.getProperty("user.home"), ".download-manager");
        }
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            System.err.println("Не вдалося створити папку даних " + directory + ": " + e.getMessage());
        }
        return directory;
    }

    public static Path databaseFile() {
        return dataDirectory().resolve("manager.db");
    }
}
