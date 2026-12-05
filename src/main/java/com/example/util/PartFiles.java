package com.example.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

public final class PartFiles {
    private PartFiles() {}

    public static Path partPath(Path target, int index) {
        return target.resolveSibling(target.getFileName() + ".part" + index);
    }

    public static Path mergePath(Path target) {
        return target.resolveSibling(target.getFileName() + ".merge");
    }

    public static int countExisting(Path target) {
        int count = 0;
        while (Files.exists(partPath(target, count))) {
            count++;
        }
        return count;
    }

    public static void deleteParts(Path target) {
        String prefix = target.getFileName() + ".part";
        Path dir = target.toAbsolutePath().getParent();
        if (dir == null || !Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> parts = files.filter(p -> {
                String name = p.getFileName().toString();
                return name.startsWith(prefix) && name.substring(prefix.length()).matches("\\d+");
            }).toList();
            for (Path part : parts) {
                Files.deleteIfExists(part);
            }
        } catch (IOException e) {
            System.err.println("Не вдалося видалити тимчасові файли: " + e.getMessage());
        }
    }

    public static void deleteAll(Path target) {
        deleteParts(target);
        try {
            Files.deleteIfExists(mergePath(target));
        } catch (IOException e) {
            System.err.println("Не вдалося видалити тимчасовий файл: " + e.getMessage());
        }
    }
}
