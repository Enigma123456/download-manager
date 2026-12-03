package com.example.util;

public final class Formats {
    private static final String[] UNITS = {"КБ", "МБ", "ГБ", "ТБ"};

    private Formats() {}

    public static String bytes(long bytes) {
        if (bytes < 0) {
            return "—";
        }
        if (bytes < 1024) {
            return bytes + " Б";
        }
        double value = bytes;
        int unit = -1;
        do {
            value /= 1024;
            unit++;
        } while (value >= 1024 && unit < UNITS.length - 1);
        return String.format("%.1f %s", value, UNITS[unit]);
    }

    public static String speed(double bytesPerSec) {
        return bytes((long) bytesPerSec) + "/с";
    }
}
