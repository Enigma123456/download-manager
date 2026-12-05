package com.example;

import com.example.downloader.SegmentedDownloader;
import com.example.integration.BrowserIntegrationServer;
import com.example.repository.DatabaseContext;
import com.example.repository.DownloadRepository;
import com.example.repository.SettingsRepository;
import com.example.repository.StatisticsRepository;
import com.example.service.AppSettings;
import com.example.service.DownloadManager;
import com.example.service.StatisticsService;
import com.example.ui.MainWindow;

import javax.swing.SwingUtilities;
import java.io.IOException;

/** Точка входу застосунку. */
public class Main {
    public static void main(String[] args) {
        DatabaseContext context = new DatabaseContext();
        DownloadRepository repository = new DownloadRepository(context);
        AppSettings settings = new AppSettings(new SettingsRepository(context));
        StatisticsRepository statistics = new StatisticsRepository(context);

        // Фабрика завантажувачів: кожне завантаження качається кількома з'єднаннями, де це можливо
        DownloadManager manager = new DownloadManager(repository,
                (task, callback) -> new SegmentedDownloader(task, callback, settings::getSegmentCount));
        manager.addListener(new StatisticsService(statistics));      // Observer: ведення статистики
        manager.loadFromDatabase();

        startBrowserIntegration(manager, settings);

        SwingUtilities.invokeLater(() -> new MainWindow(manager, settings, statistics).setVisible(true));
    }

    /** Локальний сервер для розширень браузера. Якщо порт зайнятий, програма просто працює без нього. */
    private static void startBrowserIntegration(DownloadManager manager, AppSettings settings) {
        try {
            BrowserIntegrationServer server = new BrowserIntegrationServer(
                    manager, settings::getDownloadDir, BrowserIntegrationServer.DEFAULT_PORT);
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        } catch (IOException e) {
            System.err.println("Інтеграція з браузерами недоступна: " + e.getMessage());
        }
    }
}
