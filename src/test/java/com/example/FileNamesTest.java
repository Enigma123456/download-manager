package com.example;

import com.example.util.FileNames;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class FileNamesTest {

    @Test
    public void takesLastPathSegmentWithoutQuery() {
        assertEquals("file.zip", FileNames.fromUrl("https://example.com/a/b/file.zip?token=1"));
        assertEquals("my file.pdf", FileNames.fromUrl("https://example.com/my%20file.pdf"));
    }

    @Test
    public void fallsBackToDefaultName() {
        assertEquals("download.dat", FileNames.fromUrl("https://example.com/"));
        assertEquals("download.dat", FileNames.fromUrl("https://example.com"));
    }

    @Test
    public void picksFreeNameBeforeExtension() {
        Path dir = Path.of("downloads");
        Set<Path> taken = Set.of(dir.resolve("a.zip"), dir.resolve("a (1).zip"));
        assertEquals(dir.resolve("a (2).zip"), FileNames.uniquePath(dir, "a.zip", taken::contains));
        assertEquals(dir.resolve("b.zip"), FileNames.uniquePath(dir, "b.zip", taken::contains));
    }
}
