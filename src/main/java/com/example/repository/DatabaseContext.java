package com.example.repository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseContext {
    private final String connectionString;

    public DatabaseContext() {
        this("manager.db");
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

        try (Connection conn = connect();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createTableSQL);
            stmt.execute(createSettingsSQL);
            ensureColumn(conn, "total_bytes", "INTEGER DEFAULT -1");
            ensureColumn(conn, "priority", "VARCHAR(10) DEFAULT 'NORMAL'");
        } catch (SQLException e) {
            System.err.println("Помилка при створенні бази даних: " + e.getMessage());
        }
    }

    private void ensureColumn(Connection conn, String column, String definition) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA table_info(DownloadTasks)")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE DownloadTasks ADD COLUMN " + column + " " + definition);
        }
    }
}
