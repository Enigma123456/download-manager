package com.example.ui;

import com.example.repository.StatisticsRepository;
import com.example.repository.StatisticsRepository.Daily;
import com.example.repository.StatisticsRepository.HostStat;
import com.example.repository.StatisticsRepository.Summary;
import com.example.util.Formats;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

public class StatisticsDialog extends JDialog {
    private final StatisticsRepository repository;

    private final JLabel completedLabel = new JLabel();
    private final JLabel failedLabel = new JLabel();
    private final JLabel volumeLabel = new JLabel();
    private final JLabel averageLabel = new JLabel();
    private final JLabel maxLabel = new JLabel();
    private final JLabel durationLabel = new JLabel();
    private final DefaultTableModel dailyModel = new DefaultTableModel(new String[]{"Дата", "Завантажень", "Обсяг"}, 0);
    private final DefaultTableModel hostModel = new DefaultTableModel(new String[]{"Сервер", "Завантажень", "Обсяг"}, 0);

    public StatisticsDialog(JFrame parent, StatisticsRepository repository) {
        super(parent, "Статистика завантажень", true);
        this.repository = repository;
        setSize(560, 490);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout(10, 10));

        JPanel summary = new JPanel(new GridLayout(6, 2, 5, 5));
        summary.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        summary.add(new JLabel("Завершено завантажень:"));
        summary.add(completedLabel);
        summary.add(new JLabel("Завершено з помилкою:"));
        summary.add(failedLabel);
        summary.add(new JLabel("Загальний обсяг:"));
        summary.add(volumeLabel);
        summary.add(new JLabel("Середня швидкість:"));
        summary.add(averageLabel);
        summary.add(new JLabel("Найвища швидкість:"));
        summary.add(maxLabel);
        summary.add(new JLabel("Середній час завантаження:"));
        summary.add(durationLabel);
        add(summary, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("За днями", new JScrollPane(new JTable(dailyModel)));
        tabs.addTab("За серверами", new JScrollPane(new JTable(hostModel)));
        add(tabs, BorderLayout.CENTER);

        JButton refresh = new JButton("Оновити");
        JButton close = new JButton("Закрити");
        refresh.addActionListener(e -> load());
        close.addActionListener(e -> setVisible(false));
        JPanel buttons = new JPanel();
        buttons.add(refresh);
        buttons.add(close);
        add(buttons, BorderLayout.SOUTH);

        load();
    }

    private void load() {
        Summary summary = repository.getSummary();
        completedLabel.setText(Long.toString(summary.completed()));
        failedLabel.setText(Long.toString(summary.failed()));
        volumeLabel.setText(Formats.bytes(summary.totalBytes()));
        averageLabel.setText(summary.durationMs() > 0 ? Formats.speed(summary.averageSpeed()) : "—");
        maxLabel.setText(summary.maxSpeed() > 0 ? Formats.speed(summary.maxSpeed()) : "—");
        durationLabel.setText(summary.completed() > 0 ? Formats.duration(summary.averageDurationMs()) : "—");

        dailyModel.setRowCount(0);
        List<Daily> days = repository.getDaily(30);
        for (Daily day : days) {
            dailyModel.addRow(new Object[]{day.day(), day.count(), Formats.bytes(day.bytes())});
        }

        hostModel.setRowCount(0);
        List<HostStat> hosts = repository.getTopHosts(10);
        for (HostStat host : hosts) {
            hostModel.addRow(new Object[]{host.host(), host.count(), Formats.bytes(host.bytes())});
        }
    }
}
