package com.example.repository;

import com.example.model.DownloadTask;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class DownloadRepository {
    private final DatabaseContext dbContext;

    public DownloadRepository(DatabaseContext dbContext) {
        this.dbContext = dbContext;
    }

    public int add(DownloadTask task) {
        String sql = "INSERT INTO DownloadTasks (url, save_path, downloaded_bytes, status) VALUES (?, ?, ?, ?)";
        try (Connection conn = dbContext.connect();
             // Вказуємо, що хочемо отримати згенеровані ключі
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setString(1, task.getUrl());
            pstmt.setString(2, task.getSavePath());
            pstmt.setLong(3, task.getDownloadedBytes());
            pstmt.setString(4, task.getStatus());
            pstmt.executeUpdate();

            // Отримуємо ID
            try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    return generatedKeys.getInt(1);
                }
            }
        } catch (SQLException e) {
            System.out.println("Помилка збереження: " + e.getMessage());
        }
        return -1;
    }

    // НОВИЙ МЕТОД: Оновлення статусу та прогресу в БД
    public void update(int taskId, long downloadedBytes, String status) {
        String sql = "UPDATE DownloadTasks SET downloaded_bytes = ?, status = ? WHERE task_id = ?";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, downloadedBytes);
            pstmt.setString(2, status);
            pstmt.setInt(3, taskId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.out.println("Помилка оновлення: " + e.getMessage());
        }
    }

    public void delete(int taskId) {
        String sql = "DELETE FROM DownloadTasks WHERE task_id = ?";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, taskId);
            pstmt.executeUpdate();
            System.out.println("Запис з ID " + taskId + " успішно видалено.");

        } catch (SQLException e) {
            System.out.println("Помилка видалення: " + e.getMessage());
        }
    }

    // Вибірка з БД
    public List<DownloadTask> getAll() {
        List<DownloadTask> tasks = new ArrayList<>();
        String sql = "SELECT * FROM DownloadTasks";
        try (Connection conn = dbContext.connect();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                tasks.add(new DownloadTask(
                        rs.getInt("task_id"),
                        rs.getString("url"),
                        rs.getString("save_path"),
                        rs.getLong("downloaded_bytes"),
                        rs.getString("status")
                ));
            }
        } catch (SQLException e) {
            System.out.println("Помилка вибірки: " + e.getMessage());
        }
        return tasks;
    }
}