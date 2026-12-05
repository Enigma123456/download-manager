package com.example;

import com.example.downloader.SegmentedDownloader;
import com.example.repository.DatabaseContext;
import com.example.repository.DownloadRepository;
import com.example.repository.SettingsRepository;
import com.example.service.AppSettings;
import com.example.service.DownloadManager;
import com.example.ui.MainWindow;

import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        DatabaseContext context = new DatabaseContext();
        DownloadRepository repository = new DownloadRepository(context);
        AppSettings settings = new AppSettings(new SettingsRepository(context));

        DownloadManager manager = new DownloadManager(repository,
                (task, callback) -> new SegmentedDownloader(task, callback, settings::getSegmentCount));
        manager.loadFromDatabase();

        SwingUtilities.invokeLater(() -> new MainWindow(manager, settings).setVisible(true));
    }
}
