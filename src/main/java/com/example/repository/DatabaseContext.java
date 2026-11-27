package com.example.repository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseContext {
    // Шлях до файлу бази даних. Він створиться прямо в папці твого проєкту
    private final String connectionString = "jdbc:sqlite:manager.db";

    public DatabaseContext() {
        initDatabase();
    }

    // Метод для встановлення підключення до бази
    public Connection connect() throws SQLException {
        return DriverManager.getConnection(connectionString);
    }

    // Метод, який створює таблицю, якщо її ще немає
    private void initDatabase() {
        String createTableSQL = """
            CREATE TABLE IF NOT EXISTS DownloadTasks (
                task_id INTEGER PRIMARY KEY AUTOINCREMENT,
                url VARCHAR(255) NOT NULL,
                save_path VARCHAR(255) NOT NULL,
                downloaded_bytes INTEGER DEFAULT 0,
                status VARCHAR(20) DEFAULT 'Created',
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP
            );
        """;

        try (Connection conn = connect();
             Statement stmt = conn.createStatement()) {
            // Виконуємо SQL-запит
            stmt.execute(createTableSQL);
            System.out.println("База даних успішно ініціалізована! Таблиця DownloadTasks готова.");
        } catch (SQLException e) {
            System.out.println("Помилка при створенні бази даних: " + e.getMessage());
        }
    }

    // Точка входу для тестування бази даних
    public static void main(String[] args) {
        new DatabaseContext();
    }
}
