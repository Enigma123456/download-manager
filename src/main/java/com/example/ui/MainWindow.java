package com.example.ui;

import com.example.command.*;
import com.example.model.DownloadTask;
import com.example.repository.DatabaseContext;
import com.example.repository.DownloadRepository;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.Timer;

public class MainWindow extends JFrame {
    private final DownloadRepository repository;
    private JTable table;
    private DefaultTableModel tableModel;

    // Мапа для відстеження активних потоків (ID -> Потік)
    private Map<Integer, DownloadTask> activeTasks = new HashMap<>();

    public MainWindow(DownloadRepository repository) {
        this.repository = repository;

        setTitle("Download Manager");
        setSize(800, 400);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        String[] columns = {"ID", "URL", "Шлях збереження", "Завантажено (байт)", "Статус"};
        tableModel = new DefaultTableModel(columns, 0);
        table = new JTable(tableModel);

        // Приховуємо колонку ID від користувача, але залишаємо для логіки
        table.removeColumn(table.getColumnModel().getColumn(0));

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.getViewport().addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                table.clearSelection();
            }
        });
        add(scrollPane, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel();
        JButton addButton = new JButton("Додати");
        JButton pauseButton = new JButton("Пауза");
        JButton resumeButton = new JButton("Продовжити");
        JButton deleteButton = new JButton("Видалити");

        bottomPanel.add(addButton);
        bottomPanel.add(pauseButton);
        bottomPanel.add(resumeButton);
        bottomPanel.add(deleteButton);
        add(bottomPanel, BorderLayout.SOUTH);

        addButton.addActionListener(e -> {
            AddTaskDialog dialog = new AddTaskDialog(this);
            dialog.setVisible(true);

            if (dialog.isConfirmed()) {
                String url = dialog.getUrl();
                String saveDir = dialog.getSavePath();

                String fileName = url.substring(url.lastIndexOf("/") + 1);
                if (fileName.isEmpty() || !fileName.contains(".")) {
                    fileName = "download.dat";
                }

                String fullPath = saveDir;
                if (!fullPath.endsWith("/") && !fullPath.endsWith("\\")) {
                    fullPath += "\\";
                }
                fullPath += fileName;

                DownloadTask newTask = new DownloadTask(url, fullPath);
                DownloadCommand startCommand = new StartDownloadCommand(newTask, repository, activeTasks);
                startCommand.execute();

                refreshTable();
            }
        });

        pauseButton.addActionListener(e -> {
            int selectedRow = table.getSelectedRow();
            if (selectedRow >= 0) {
                int taskId = (int) tableModel.getValueAt(selectedRow, 0);
                DownloadTask task = activeTasks.get(taskId);

                if (task != null) {
                    DownloadCommand pauseCommand = new PauseDownloadCommand(task, repository, activeTasks);
                    pauseCommand.execute();

                    refreshTable();
                } else {
                    JOptionPane.showMessageDialog(this, "Це завантаження не активне.");
                }
            } else {
                JOptionPane.showMessageDialog(this, "Виберіть рядок для паузи.");
            }
        });

        resumeButton.addActionListener(e -> {
            int selectedRow = table.getSelectedRow();
            if (selectedRow >= 0) {
                int taskId = (int) tableModel.getValueAt(selectedRow, 0);
                String status = (String) tableModel.getValueAt(selectedRow, 4);

                if ("Paused".equals(status)) {
                    String url = (String) tableModel.getValueAt(selectedRow, 1);
                    String savePath = (String) tableModel.getValueAt(selectedRow, 2);
                    long downloadedBytes = (long) tableModel.getValueAt(selectedRow, 3);

                    DownloadCommand resumeCommand = new ResumeDownloadCommand(
                            taskId, url, savePath, downloadedBytes, repository, activeTasks
                    );
                    resumeCommand.execute();

                    refreshTable();
                } else {
                    JOptionPane.showMessageDialog(this, "Можна відновити лише файли зі статусом 'Paused'.");
                }
            } else {
                JOptionPane.showMessageDialog(this, "Виберіть рядок для відновлення.");
            }
        });

        deleteButton.addActionListener(e -> {
            int selectedRow = table.getSelectedRow();
            if (selectedRow >= 0) {
                int taskId = (int) tableModel.getValueAt(selectedRow, 0);
                int confirm = JOptionPane.showConfirmDialog(
                        this,
                        "Ви впевнені, що хочете видалити це завантаження?",
                        "Підтвердження видалення",
                        JOptionPane.YES_NO_OPTION
                );

                if (confirm == JOptionPane.YES_OPTION) {
                    DownloadTask task = activeTasks.get(taskId);
                    DownloadCommand deleteCommand = new DeleteDownloadCommand(taskId, task, repository, activeTasks);
                    deleteCommand.execute();

                    refreshTable();
                }
            } else {
                JOptionPane.showMessageDialog(this, "Виберіть рядок для видалення.");
            }
        });

        refreshTable();

        // Запускаємо таймер, який кожні 500 мс буде оновлювати байти в таблиці
        Timer timer = new Timer(500, e -> updateProgressInTable());
        timer.start();
    }

    public void refreshTable() {
        tableModel.setRowCount(0);
        List<DownloadTask> tasks = repository.getAll();
        for (DownloadTask task : tasks) {
            tableModel.addRow(new Object[]{
                    task.getTaskId(),
                    task.getUrl(),
                    task.getSavePath(),
                    task.getDownloadedBytes(),
                    task.getStatus()
            });
        }
    }

    private void updateProgressInTable() {
        for (int i = 0; i < tableModel.getRowCount(); i++) {
            int taskId = (int) tableModel.getValueAt(i, 0);

            if (activeTasks.containsKey(taskId)) {
                DownloadTask task = activeTasks.get(taskId);
                String currentStatus = task.getStatus();

                tableModel.setValueAt(task.getDownloadedBytes(), i, 3);
                tableModel.setValueAt(currentStatus, i, 4);

                if ("Completed".equals(currentStatus) || "Error".equals(currentStatus)) {
                    repository.update(taskId, task.getDownloadedBytes(), currentStatus);
                    activeTasks.remove(taskId);
                }
            }
        }
    }

    public static void main(String[] args) {
        DatabaseContext context = new DatabaseContext();
        DownloadRepository repo = new DownloadRepository(context);
        SwingUtilities.invokeLater(() -> new MainWindow(repo).setVisible(true));
    }
}