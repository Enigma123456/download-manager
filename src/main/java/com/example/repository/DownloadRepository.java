package com.example.repository;

import com.example.model.DownloadPriority;
import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class DownloadRepository {
    private final DatabaseContext dbContext;

    public DownloadRepository(DatabaseContext dbContext) {
        this.dbContext = dbContext;
    }

    public synchronized int add(DownloadTask task) {
        String sql = "INSERT INTO DownloadTasks (url, save_path, downloaded_bytes, total_bytes, status, priority, speed_limit_kb) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setString(1, task.getUrl());
            pstmt.setString(2, task.getSavePath());
            pstmt.setLong(3, task.getDownloadedBytes());
            pstmt.setLong(4, task.getTotalBytes());
            pstmt.setString(5, task.getStatus().name());
            pstmt.setString(6, task.getPriority().name());
            pstmt.setInt(7, task.getSpeedLimitKb());
            pstmt.executeUpdate();

            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        } catch (SQLException e) {
            System.err.println("Помилка збереження: " + e.getMessage());
        }
        return -1;
    }

    public synchronized void update(int taskId, long downloadedBytes, long totalBytes, DownloadStatus status) {
        String sql = "UPDATE DownloadTasks SET downloaded_bytes = ?, total_bytes = ?, status = ? WHERE task_id = ?";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, downloadedBytes);
            pstmt.setLong(2, totalBytes);
            pstmt.setString(3, status.name());
            pstmt.setInt(4, taskId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Помилка оновлення: " + e.getMessage());
        }
    }

    public synchronized void updatePriority(int taskId, DownloadPriority priority) {
        String sql = "UPDATE DownloadTasks SET priority = ? WHERE task_id = ?";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, priority.name());
            pstmt.setInt(2, taskId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Помилка оновлення пріоритету: " + e.getMessage());
        }
    }

    public synchronized void updateSpeedLimit(int taskId, int kilobytesPerSec) {
        String sql = "UPDATE DownloadTasks SET speed_limit_kb = ? WHERE task_id = ?";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, kilobytesPerSec);
            pstmt.setInt(2, taskId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Помилка оновлення ліміту: " + e.getMessage());
        }
    }

    public synchronized void delete(int taskId) {
        String sql = "DELETE FROM DownloadTasks WHERE task_id = ?";
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, taskId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Помилка видалення: " + e.getMessage());
        }
    }

    public synchronized List<DownloadTask> getAll() {
        List<DownloadTask> tasks = new ArrayList<>();
        String sql = "SELECT * FROM DownloadTasks ORDER BY task_id";
        try (Connection conn = dbContext.connect();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                long total = rs.getLong("total_bytes");
                if (rs.wasNull()) {
                    total = -1;
                }
                DownloadTask task = new DownloadTask(
                        rs.getInt("task_id"),
                        rs.getString("url"),
                        rs.getString("save_path"),
                        rs.getLong("downloaded_bytes"),
                        total,
                        DownloadStatus.fromDb(rs.getString("status"))
                );
                task.setPriority(DownloadPriority.fromDb(rs.getString("priority")));
                task.setSpeedLimitKb(rs.getInt("speed_limit_kb"));
                tasks.add(task);
            }
        } catch (SQLException e) {
            System.err.println("Помилка вибірки: " + e.getMessage());
        }
        return tasks;
    }
}