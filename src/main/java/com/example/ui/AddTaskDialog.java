package com.example.ui;

import javax.swing.*;
import java.awt.*;

public class AddTaskDialog extends JDialog {
    private JTextField urlField;
    private JTextField pathField;
    private boolean isConfirmed = false;

    public AddTaskDialog(JFrame parent) {
        super(parent, "Додати нове завантаження", true);
        setSize(400, 200);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());

        // Панель для полів введення
        JPanel inputPanel = new JPanel(new GridLayout(2, 2, 10, 10));
        inputPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        inputPanel.add(new JLabel("URL-адреса файлу:"));
        urlField = new JTextField();
        inputPanel.add(urlField);

        inputPanel.add(new JLabel("Шлях збереження:"));
        pathField = new JTextField("C:/Downloads"); // Значення за замовчуванням
        inputPanel.add(pathField);

        add(inputPanel, BorderLayout.CENTER);

        // Панель з кнопками
        JPanel buttonPanel = new JPanel();
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Скасувати");

        okButton.addActionListener(e -> {
            String urlText = urlField.getText().trim();
            String pathText = pathField.getText().trim();

            // Перевірка на порожні поля
            if (urlText.isEmpty() || pathText.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Будь ласка, заповніть усі поля!", "Помилка", JOptionPane.ERROR_MESSAGE);
                return;
            }

            // НОВА ПЕРЕВІРКА: чи є це посилання дійсним
            if (!urlText.startsWith("http://") && !urlText.startsWith("https://") && !urlText.startsWith("ftp://")) {
                JOptionPane.showMessageDialog(this, "URL-адреса має починатися з http://, https:// або ftp://", "Невірний формат", JOptionPane.WARNING_MESSAGE);
                return;
            }

            isConfirmed = true;
            setVisible(false);
        });

        cancelButton.addActionListener(e -> {
            isConfirmed = false;
            setVisible(false);
        });

        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        add(buttonPanel, BorderLayout.SOUTH);
    }

    public boolean isConfirmed() { return isConfirmed; }
    public String getUrl() { return urlField.getText().trim(); }
    public String getSavePath() { return pathField.getText().trim(); }
}