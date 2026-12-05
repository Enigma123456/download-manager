package com.example.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public class SettingsRepository {
    private final DatabaseContext dbContext;

    public SettingsRepository(DatabaseContext dbContext) {
        this.dbContext = dbContext;
    }

    public synchronized Optional<String> get(String key) {
        String sql = "SELECT setting_value FROM Settings WHERE setting_key = ?";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, key);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.ofNullable(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            System.err.println("Помилка читання налаштування: " + e.getMessage());
        }
        return Optional.empty();
    }

    public synchronized void set(String key, String value) {
        String sql = "INSERT OR REPLACE INTO Settings (setting_key, setting_value) VALUES (?, ?)";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, key);
            pstmt.setString(2, value);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Помилка збереження налаштування: " + e.getMessage());
        }
    }

    public int getInt(String key, int defaultValue) {
        return get(key).map(value -> {
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }).orElse(defaultValue);
    }

    public void setInt(String key, int value) {
        set(key, Integer.toString(value));
    }
}
