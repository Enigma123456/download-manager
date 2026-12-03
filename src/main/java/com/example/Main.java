package com.example;

import com.example.repository.DatabaseContext;
import com.example.repository.DownloadRepository;
import com.example.service.DownloadManager;
import com.example.ui.MainWindow;

import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        DatabaseContext context = new DatabaseContext();
        DownloadRepository repository = new DownloadRepository(context);
        DownloadManager manager = new DownloadManager(repository);
        manager.loadFromDatabase();

        SwingUtilities.invokeLater(() -> new MainWindow(manager).setVisible(true));
    }
}
