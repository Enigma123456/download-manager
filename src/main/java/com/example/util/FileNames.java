package com.example.util;

import java.net.URI;
import java.nio.file.Path;
import java.util.function.Predicate;

public final class FileNames {
    private static final String DEFAULT_NAME = "download.dat";

    private FileNames() {}

    public static String fromUrl(String url) {
        String name = "";
        try {
            String path = URI.create(url.trim()).getPath();
            if (path != null) {
                name = path.substring(path.lastIndexOf('/') + 1);
            }
        } catch (IllegalArgumentException ignored) {
            // залишаємо ім'я за замовчуванням
        }
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return name.isEmpty() ? DEFAULT_NAME : name;
    }

    public static String nameOf(String savePath) {
        Path name = Path.of(savePath).getFileName();
        return name == null ? savePath : name.toString();
    }

    public static Path uniquePath(Path directory, String fileName, Predicate<Path> isTaken) {
        Path candidate = directory.resolve(fileName);
        if (!isTaken.test(candidate)) {
            return candidate;
        }
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        for (int i = 1; ; i++) {
            candidate = directory.resolve(base + " (" + i + ")" + ext);
            if (!isTaken.test(candidate)) {
                return candidate;
            }
        }
    }
}