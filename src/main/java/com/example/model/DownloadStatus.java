package com.example.model;

public enum DownloadStatus {
    DOWNLOADING("Завантажується"),
    PAUSED("Пауза"),
    COMPLETED("Завершено"),
    ERROR("Помилка");

    private final String displayName;

    DownloadStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean canPause() {
        return this == DOWNLOADING;
    }

    public boolean canResume() {
        return this == PAUSED || this == ERROR;
    }

    public static DownloadStatus fromDb(String value) {
        if (value != null) {
            try {
                return valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {

            }
        }
        return PAUSED;
    }
}