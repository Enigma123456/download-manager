package com.example.ui;

import com.example.util.UrlValidator;

import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;

public class AddTaskDialog extends JDialog {
    private final JTextField urlField;
    private final JTextField pathField;
    private boolean confirmed = false;

    public AddTaskDialog(JFrame parent) {
        super(parent, "Додати нове завантаження", true);
        setSize(560, 190);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());

        JPanel inputPanel = new JPanel(new GridLayout(2, 2, 10, 10));
        inputPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        inputPanel.add(new JLabel("URL-адреса файлу:"));
        urlField = new JTextField();
        inputPanel.add(urlField);

        inputPanel.add(new JLabel("Папка збереження:"));
        pathField = new JTextField(Path.of(System.getProperty("user.home"), "Downloads").toString());
        JButton browseButton = new JButton("Огляд...");
        browseButton.addActionListener(e -> chooseDirectory());
        JPanel pathPanel = new JPanel(new BorderLayout(5, 0));
        pathPanel.add(pathField, BorderLayout.CENTER);
        pathPanel.add(browseButton, BorderLayout.EAST);
        inputPanel.add(pathPanel);

        add(inputPanel, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel();
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Скасувати");

        okButton.addActionListener(e -> {
            if (getUrl().isEmpty() || getSavePath().isEmpty()) {
                JOptionPane.showMessageDialog(this, "Будь ласка, заповніть усі поля!", "Помилка", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (!UrlValidator.isValid(getUrl())) {
                JOptionPane.showMessageDialog(this, "URL-адреса має починатися з http:// або https://", "Невірний формат", JOptionPane.WARNING_MESSAGE);
                return;
            }
            confirmed = true;
            setVisible(false);
        });
        cancelButton.addActionListener(e -> {
            confirmed = false;
            setVisible(false);
        });

        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        add(buttonPanel, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(okButton);
    }

    private void chooseDirectory() {
        JFileChooser chooser = new JFileChooser(pathField.getText());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            pathField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    public boolean isConfirmed() { return confirmed; }
    public String getUrl() { return urlField.getText().trim(); }
    public String getSavePath() { return pathField.getText().trim(); }
}