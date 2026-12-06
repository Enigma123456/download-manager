package com.example.ui;

import com.example.model.DownloadStatus;
import com.example.model.DownloadTask;
import com.example.observer.DownloadListener;
import com.example.service.DownloadManager;
import com.example.util.Formats;

import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class DownloadTableModel extends AbstractTableModel implements DownloadListener {
    public static final int COL_NAME = 0;
    public static final int COL_URL = 1;
    public static final int COL_SIZE = 2;
    public static final int COL_PROGRESS = 3;
    public static final int COL_SPEED = 4;
    public static final int COL_PRIORITY = 5;
    public static final int COL_LIMIT = 6;
    public static final int COL_STATUS = 7;

    private static final String[] COLUMNS = {"Файл", "URL", "Розмір", "Прогрес", "Швидкість", "Пріоритет", "Ліміт", "Статус"};

    private final List<DownloadTask> rows = new ArrayList<>();

    public DownloadTableModel(DownloadManager manager) {
        rows.addAll(manager.getTasks());
        manager.addListener(this);
    }

    public DownloadTask getTaskAt(int modelRow) {
        return rows.get(modelRow);
    }

    // ---------------- TableModel ----------------

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return column == COL_PROGRESS ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int row, int column) {
        DownloadTask task = rows.get(row);
        return switch (column) {
            case COL_NAME -> Path.of(task.getSavePath()).getFileName().toString();
            case COL_URL -> task.getUrl();
            case COL_SIZE -> Formats.bytes(task.getTotalBytes());
            case COL_PROGRESS -> task.getProgressPercent();
            case COL_SPEED -> task.getStatus() == DownloadStatus.DOWNLOADING && task.getSpeedBytesPerSec() > 0
                    ? Formats.speed(task.getSpeedBytesPerSec()) : "";
            case COL_PRIORITY -> task.getPriority().getDisplayName();
            case COL_LIMIT -> task.getSpeedLimitKb() > 0 ? task.getSpeedLimitKb() + " КБ/с" : "—";
            case COL_STATUS -> task.getStatus() == DownloadStatus.ERROR && task.getErrorMessage() != null
                    ? task.getStatus().getDisplayName() + ": " + task.getErrorMessage()
                    : task.getStatus() == DownloadStatus.DOWNLOADING && task.getConnections() > 1
                    ? task.getStatus().getDisplayName() + " (з'єднань: " + task.getConnections() + ")"
                    : task.getStatus().getDisplayName();
            default -> "";
        };
    }

    // ---------------- DownloadListener ----------------

    @Override
    public void onTaskAdded(DownloadTask task) {
        SwingUtilities.invokeLater(() -> {
            rows.add(task);
            fireTableRowsInserted(rows.size() - 1, rows.size() - 1);
        });
    }

    @Override
    public void onTaskRemoved(DownloadTask task) {
        SwingUtilities.invokeLater(() -> {
            int index = rows.indexOf(task);
            if (index >= 0) {
                rows.remove(index);
                fireTableRowsDeleted(index, index);
            }
        });
    }

    @Override
    public void onProgress(DownloadTask task) {
        refreshRow(task);
    }

    @Override
    public void onStatusChanged(DownloadTask task) {
        refreshRow(task);
    }

    @Override
    public void onTaskUpdated(DownloadTask task) {
        refreshRow(task);
    }

    private void refreshRow(DownloadTask task) {
        SwingUtilities.invokeLater(() -> {
            int index = rows.indexOf(task);
            if (index >= 0) {
                fireTableRowsUpdated(index, index);
            }
        });
    }
}