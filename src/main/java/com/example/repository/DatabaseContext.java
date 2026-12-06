package com.example.repository;

import com.example.util.AppPaths;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseContext {
    private final String connectionString;

    public DatabaseContext() {
        this(AppPaths.databaseFile().toString());
    }

    public DatabaseContext(String dbFilePath) {
        this.connectionString = "jdbc:sqlite:" + dbFilePath;
        initDatabase();
    }

    public Connection connect() throws SQLException {
        return DriverManager.getConnection(connectionString);
    }

    private void initDatabase() {
        String createTableSQL = """
            CREATE TABLE IF NOT EXISTS DownloadTasks (
                task_id INTEGER PRIMARY KEY AUTOINCREMENT,
                url VARCHAR(255) NOT NULL,
                save_path VARCHAR(255) NOT NULL,
                downloaded_bytes INTEGER DEFAULT 0,
                total_bytes INTEGER DEFAULT -1,
                priority VARCHAR(10) DEFAULT 'NORMAL',
                speed_limit_kb INTEGER DEFAULT 0,
                status VARCHAR(20) DEFAULT 'PAUSED',
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP
            );
        """;

        String createSettingsSQL = """
            CREATE TABLE IF NOT EXISTS Settings (
                setting_key VARCHAR(50) PRIMARY KEY,
                setting_value VARCHAR(255)
            );
        """;

        String createStatsSQL = """
            CREATE TABLE IF NOT EXISTS DownloadStats (
                stat_id INTEGER PRIMARY KEY AUTOINCREMENT,
                file_name VARCHAR(255),
                url VARCHAR(500),
                host VARCHAR(255),
                bytes INTEGER DEFAULT 0,
                transferred_bytes INTEGER DEFAULT 0,
                duration_ms INTEGER DEFAULT 0,
                avg_speed REAL DEFAULT 0,
                peak_speed REAL DEFAULT 0,
                result VARCHAR(10) NOT NULL,
                finished_at DATETIME DEFAULT CURRENT_TIMESTAMP
            );
        """;

        try (Connection conn = connect();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createTableSQL);
            stmt.execute(createSettingsSQL);
            stmt.execute(createStatsSQL);
            // Міграція для баз, створених старішими версіями програми (без нових колонок)
            ensureColumn(conn, "DownloadTasks", "total_bytes", "INTEGER DEFAULT -1");
            ensureColumn(conn, "DownloadTasks", "priority", "VARCHAR(10) DEFAULT 'NORMAL'");
            ensureColumn(conn, "DownloadTasks", "speed_limit_kb", "INTEGER DEFAULT 0");
            ensureColumn(conn, "DownloadStats", "peak_speed", "REAL DEFAULT 0");
        } catch (SQLException e) {
            System.err.println("Помилка при створенні бази даних: " + e.getMessage());
        }
    }

    private void ensureColumn(Connection conn, String table, String column, String definition) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }
}
