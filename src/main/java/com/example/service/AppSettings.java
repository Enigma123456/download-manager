package com.example.service;

import java.util.prefs.Preferences;

public class AppSettings {
    private static final String KEY_SPEED_LIMIT_KB = "speedLimitKb";

    private final Preferences preferences = Preferences.userNodeForPackage(AppSettings.class);

    public int getSpeedLimitKb() {
        return preferences.getInt(KEY_SPEED_LIMIT_KB, 0);
    }

    public void setSpeedLimitKb(int kilobytesPerSec) {
        preferences.putInt(KEY_SPEED_LIMIT_KB, kilobytesPerSec);
    }
}
