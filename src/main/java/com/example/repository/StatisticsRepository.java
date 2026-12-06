package com.example.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class StatisticsRepository {

    public record DownloadRecord(String fileName, String url, String host, long bytes,
                                 long transferredBytes, long durationMs, double avgSpeed,
                                 double peakSpeed, String result) {}

    public record Summary(long completed, long failed, long totalBytes,
                          long transferredBytes, long durationMs, double maxSpeed, long averageDurationMs) {
        public double averageSpeed() {
            return durationMs > 0 ? transferredBytes * 1000.0 / durationMs : 0;
        }
    }

    public record Daily(String day, long count, long bytes) {}

    public record HostStat(String host, long count, long bytes) {}

    private final DatabaseContext dbContext;

    public StatisticsRepository(DatabaseContext dbContext) {
        this.dbContext = dbContext;
    }

    public synchronized void add(DownloadRecord record) {
        String sql = """
            INSERT INTO DownloadStats
                (file_name, url, host, bytes, transferred_bytes, duration_ms, avg_speed, peak_speed, result)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, record.fileName());
            pstmt.setString(2, record.url());
            pstmt.setString(3, record.host());
            pstmt.setLong(4, record.bytes());
            pstmt.setLong(5, record.transferredBytes());
            pstmt.setLong(6, record.durationMs());
            pstmt.setDouble(7, record.avgSpeed());
            pstmt.setDouble(8, record.peakSpeed());
            pstmt.setString(9, record.result());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Помилка запису статистики: " + e.getMessage());
        }
    }

    public synchronized Summary getSummary() {
        String sql = """
            SELECT
                COALESCE(SUM(CASE WHEN result = 'COMPLETED' THEN 1 ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN result = 'ERROR' THEN 1 ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN result = 'COMPLETED' THEN bytes ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN result = 'COMPLETED' THEN transferred_bytes ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN result = 'COMPLETED' THEN duration_ms ELSE 0 END), 0),
                COALESCE(MAX(CASE WHEN result = 'COMPLETED' THEN MAX(peak_speed, avg_speed) END), 0),
                COALESCE(AVG(CASE WHEN result = 'COMPLETED' THEN duration_ms END), 0)
            FROM DownloadStats
        """;
        try (Connection conn = dbContext.connect();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return new Summary(rs.getLong(1), rs.getLong(2), rs.getLong(3),
                        rs.getLong(4), rs.getLong(5), rs.getDouble(6), (long) rs.getDouble(7));
            }
        } catch (SQLException e) {
            System.err.println("Помилка читання статистики: " + e.getMessage());
        }
        return new Summary(0, 0, 0, 0, 0, 0, 0);
    }

    public synchronized List<Daily> getDaily(int maxDays) {
        String sql = """
            SELECT date(finished_at, 'localtime') AS day, COUNT(*) AS cnt, COALESCE(SUM(bytes), 0) AS total
            FROM DownloadStats
            WHERE result = 'COMPLETED'
            GROUP BY day
            ORDER BY day DESC
            LIMIT ?
        """;
        List<Daily> result = new ArrayList<>();
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, maxDays);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    result.add(new Daily(rs.getString(1), rs.getLong(2), rs.getLong(3)));
                }
            }
        } catch (SQLException e) {
            System.err.println("Помилка читання статистики: " + e.getMessage());
        }
        return result;
    }

    public synchronized List<HostStat> getTopHosts(int limit) {
        String sql = """
            SELECT host, COUNT(*) AS cnt, COALESCE(SUM(bytes), 0) AS total
            FROM DownloadStats
            WHERE result = 'COMPLETED' AND host IS NOT NULL
            GROUP BY host
            ORDER BY total DESC
            LIMIT ?
        """;
        List<HostStat> result = new ArrayList<>();
        try (Connection conn = dbContext.connect();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, limit);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    result.add(new HostStat(rs.getString(1), rs.getLong(2), rs.getLong(3)));
                }
            }
        } catch (SQLException e) {
            System.err.println("Помилка читання статистики: " + e.getMessage());
        }
        return result;
    }
}
