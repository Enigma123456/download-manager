package com.example.service;

import com.example.repository.SettingsRepository;

public class AppSettings {
    static final String KEY_SPEED_LIMIT_KB = "speed_limit_kb";
    static final String KEY_SEGMENTS = "segments_per_file";

    public static final int DEFAULT_SEGMENTS = 4;
    public static final int MAX_SEGMENTS = 8;

    private final SettingsRepository repository;

    public AppSettings(SettingsRepository repository) {
        this.repository = repository;
    }

    public int getSpeedLimitKb() {
        return Math.max(0, repository.getInt(KEY_SPEED_LIMIT_KB, 0));
    }

    public void setSpeedLimitKb(int kilobytesPerSec) {
        repository.setInt(KEY_SPEED_LIMIT_KB, Math.max(0, kilobytesPerSec));
    }

    public int getSegmentCount() {
        int value = repository.getInt(KEY_SEGMENTS, DEFAULT_SEGMENTS);
        return Math.max(1, Math.min(MAX_SEGMENTS, value));
    }

    public void setSegmentCount(int count) {
        repository.setInt(KEY_SEGMENTS, Math.max(1, Math.min(MAX_SEGMENTS, count)));
    }
}
