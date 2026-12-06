package com.example;

import com.example.util.PartFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PartFilesTest {

    @Test
    public void namesAndCounting(@TempDir Path dir) throws IOException {
        Path target = dir.resolve("movie.mp4");
        assertEquals(0, PartFiles.countExisting(target));

        Files.createFile(PartFiles.partPath(target, 0));
        Files.createFile(PartFiles.partPath(target, 1));
        Files.createFile(PartFiles.partPath(target, 3));      // розрив: частини 2 немає

        assertEquals("movie.mp4.part1", PartFiles.partPath(target, 1).getFileName().toString());
        assertEquals("movie.mp4.merge", PartFiles.mergePath(target).getFileName().toString());
        assertEquals(2, PartFiles.countExisting(target), "рахуємо лише суцільні частини від 0");
    }

    @Test
    public void deleteAllRemovesOnlyThisDownloadsTemporaryFiles(@TempDir Path dir) throws IOException {
        Path target = dir.resolve("a.zip");
        Path other = dir.resolve("a.zip.parted");              // схоже ім'я, але не частина
        Path otherDownload = dir.resolve("b.zip.part0");
        Files.createFile(target);
        Files.createFile(PartFiles.partPath(target, 0));
        Files.createFile(PartFiles.partPath(target, 1));
        Files.createFile(PartFiles.mergePath(target));
        Files.createFile(other);
        Files.createFile(otherDownload);

        PartFiles.deleteAll(target);

        assertFalse(Files.exists(PartFiles.partPath(target, 0)));
        assertFalse(Files.exists(PartFiles.partPath(target, 1)));
        assertFalse(Files.exists(PartFiles.mergePath(target)));
        assertTrue(Files.exists(target), "кінцевий файл не чіпаємо");
        assertTrue(Files.exists(other));
        assertTrue(Files.exists(otherDownload));
    }

    @Test
    public void deleteInMissingDirectoryDoesNotFail(@TempDir Path dir) {
        PartFiles.deleteAll(dir.resolve("no-such-dir").resolve("x.bin"));
    }
}
