package com.example.model;

public enum DownloadPriority {
    LOW("Низький", 1),
    NORMAL("Звичайний", 2),
    HIGH("Високий", 4);

    private final String displayName;
    private final int weight;

    DownloadPriority(String displayName, int weight) {
        this.displayName = displayName;
        this.weight = weight;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getWeight() {
        return weight;
    }

    public static DownloadPriority fromDb(String value) {
        if (value != null) {
            try {
                return valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // повертаємо значення за замовчуванням нижче
            }
        }
        return NORMAL;
    }
}
