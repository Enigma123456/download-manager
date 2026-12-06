package com.example;

import com.example.util.AppPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AppPathsTest {

    @Test
    public void dataDirectoryCanBeOverriddenAndIsCreated(@TempDir Path tempDir) {
        Path custom = tempDir.resolve("my-data");
        System.setProperty(AppPaths.DATA_DIR_PROPERTY, custom.toString());
        try {
            Path db = AppPaths.databaseFile();

            assertEquals(custom.resolve("manager.db"), db);
            assertTrue(Files.isDirectory(custom), "папка даних має створитись автоматично");
        } finally {
            System.clearProperty(AppPaths.DATA_DIR_PROPERTY);
        }
    }

    @Test
    public void defaultDirectoryIsInsideUsersProfile() {
        System.clearProperty(AppPaths.DATA_DIR_PROPERTY);

        Path directory = AppPaths.dataDirectory();

        String name = directory.getFileName().toString();
        assertTrue(name.equals("DownloadManager") || name.equals(".download-manager"), name);
    }
}
