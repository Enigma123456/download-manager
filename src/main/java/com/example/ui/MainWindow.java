package com.example.ui;

import com.example.controller.ChangePriorityCommand;
import com.example.controller.ChangeSpeedLimitCommand;
import com.example.controller.CommandHistory;
import com.example.controller.DeleteDownloadCommand;
import com.example.controller.PauseDownloadCommand;
import com.example.controller.ResumeDownloadCommand;
import com.example.controller.StartDownloadCommand;
import com.example.model.DownloadPriority;
import com.example.model.DownloadTask;
import com.example.repository.StatisticsRepository;
import com.example.service.AppSettings;
import com.example.service.DownloadManager;
import com.example.util.FileNames;

import javax.swing.*;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class MainWindow extends JFrame {
    private final DownloadManager manager;
    private final CommandHistory history = new CommandHistory();
    private final DownloadTableModel tableModel;
    private final JTable table;
    private final JButton undoButton = new JButton("Скасувати");
    private final AppSettings settings;
    private final StatisticsRepository statistics;
    private final JSpinner limitSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 10_000_000, 100));
    private final JSpinner segmentsSpinner = new JSpinner(
            new SpinnerNumberModel(AppSettings.DEFAULT_SEGMENTS, 1, AppSettings.MAX_SEGMENTS, 1));

    public MainWindow(DownloadManager manager, AppSettings settings, StatisticsRepository statistics) {
        this.manager = manager;
        this.settings = settings;
        this.statistics = statistics;

        setTitle("Download Manager");
        setSize(1250, 430);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        // Перед виходом зупиняємо потоки, щоб прогрес устиг зберегтися в БД
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                manager.shutdown();
            }
        });

        tableModel = new DownloadTableModel(manager);
        table = new JTable(tableModel);
        table.setRowHeight(24);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(DownloadTableModel.COL_PROGRESS).setCellRenderer(new ProgressRenderer());
        table.getColumnModel().getColumn(DownloadTableModel.COL_NAME).setPreferredWidth(160);
        table.getColumnModel().getColumn(DownloadTableModel.COL_URL).setPreferredWidth(280);
        table.getColumnModel().getColumn(DownloadTableModel.COL_SIZE).setPreferredWidth(80);
        table.getColumnModel().getColumn(DownloadTableModel.COL_PROGRESS).setPreferredWidth(120);
        table.getColumnModel().getColumn(DownloadTableModel.COL_SPEED).setPreferredWidth(90);
        table.getColumnModel().getColumn(DownloadTableModel.COL_PRIORITY).setPreferredWidth(90);
        table.getColumnModel().getColumn(DownloadTableModel.COL_LIMIT).setPreferredWidth(80);
        table.getColumnModel().getColumn(DownloadTableModel.COL_STATUS).setPreferredWidth(250);

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.getViewport().addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                table.clearSelection();
            }
        });
        add(scrollPane, BorderLayout.CENTER);

        JButton addButton = new JButton("Додати");
        JButton pauseButton = new JButton("Пауза");
        JButton resumeButton = new JButton("Продовжити");
        JButton deleteButton = new JButton("Видалити");
        JButton priorityButton = new JButton("Пріоритет");
        JButton statisticsButton = new JButton("Статистика");
        JButton fileLimitButton = new JButton("Ліміт файлу");

        JPanel buttonsRow = new JPanel();
        buttonsRow.add(addButton);
        buttonsRow.add(pauseButton);
        buttonsRow.add(resumeButton);
        buttonsRow.add(deleteButton);
        buttonsRow.add(Box.createHorizontalStrut(20));
        buttonsRow.add(priorityButton);
        buttonsRow.add(fileLimitButton);
        buttonsRow.add(Box.createHorizontalStrut(20));
        buttonsRow.add(undoButton);
        buttonsRow.add(statisticsButton);

        JPanel settingsRow = new JPanel();
        settingsRow.add(new JLabel("Загальний ліміт швидкості, КБ/с (0 = без обмежень):"));
        settingsRow.add(limitSpinner);
        settingsRow.add(Box.createHorizontalStrut(20));
        settingsRow.add(new JLabel("З'єднань на файл:"));
        settingsRow.add(segmentsSpinner);

        JPanel bottomPanel = new JPanel(new GridLayout(2, 1));
        bottomPanel.add(buttonsRow);
        bottomPanel.add(settingsRow);
        add(bottomPanel, BorderLayout.SOUTH);

        addButton.addActionListener(e -> onAdd());
        pauseButton.addActionListener(e -> onPause());
        resumeButton.addActionListener(e -> onResume());
        deleteButton.addActionListener(e -> onDelete());
        priorityButton.addActionListener(e -> onPriority(priorityButton));
        fileLimitButton.addActionListener(e -> onFileLimit());
        undoButton.addActionListener(e -> onUndo());
        statisticsButton.addActionListener(e -> new StatisticsDialog(this, statistics).setVisible(true));

        // Гаряча клавіша Ctrl+Z
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), "undo");
        getRootPane().getActionMap().put("undo", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                onUndo();
            }
        });

        // Ліміт швидкості: відновлюємо збережене значення і застосовуємо зміни одразу
        limitSpinner.setValue(settings.getSpeedLimitKb());
        applySpeedLimit();
        limitSpinner.addChangeListener(e -> applySpeedLimit());

        // Кількість з'єднань на файл діє на нові завантаження і на докачування без частин
        segmentsSpinner.setValue(settings.getSegmentCount());
        segmentsSpinner.addChangeListener(e -> settings.setSegmentCount((Integer) segmentsSpinner.getValue()));

        updateUndoButton();
    }

    private void applySpeedLimit() {
        int kilobytes = (Integer) limitSpinner.getValue();
        manager.setGlobalSpeedLimit(kilobytes * 1024L);
        settings.setSpeedLimitKb(kilobytes);
    }

    private void onPriority(Component anchor) {
        DownloadTask task = selectedTask("Виберіть рядок, щоб змінити пріоритет.");
        if (task == null) {
            return;
        }
        JPopupMenu menu = new JPopupMenu();
        ButtonGroup group = new ButtonGroup();
        for (DownloadPriority priority : DownloadPriority.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(priority.getDisplayName(), priority == task.getPriority());
            item.addActionListener(e -> {
                history.execute(new ChangePriorityCommand(manager, task, priority));
                updateUndoButton();
            });
            group.add(item);
            menu.add(item);
        }
        menu.show(anchor, 0, -menu.getPreferredSize().height);
    }

    private void onFileLimit() {
        DownloadTask task = selectedTask("Виберіть рядок, щоб встановити ліміт швидкості.");
        if (task == null) {
            return;
        }
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(task.getSpeedLimitKb(), 0, 10_000_000, 100));
        JPanel panel = new JPanel(new BorderLayout(10, 5));
        panel.add(new JLabel("Ліміт швидкості для цього файлу, КБ/с (0 = без індивідуального ліміту):"), BorderLayout.NORTH);
        panel.add(spinner, BorderLayout.CENTER);
        int choice = JOptionPane.showConfirmDialog(this, panel, "Ліміт файлу «" + FileNames.nameOf(task.getSavePath()) + "»",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice == JOptionPane.OK_OPTION) {
            history.execute(new ChangeSpeedLimitCommand(manager, task, (Integer) spinner.getValue()));
            updateUndoButton();
        }
    }

    private void onAdd() {
        AddTaskDialog dialog = new AddTaskDialog(this, settings.getDownloadDir());
        dialog.setVisible(true);
        if (!dialog.isConfirmed()) {
            return;
        }
        settings.setDownloadDir(dialog.getSavePath());      // запам'ятовуємо останню папку
        try {
            history.execute(new StartDownloadCommand(manager, dialog.getUrl(), dialog.getSavePath()));
        } catch (RuntimeException ex) {
            JOptionPane.showMessageDialog(this, "Не вдалося додати завантаження: " + ex.getMessage(),
                    "Помилка", JOptionPane.ERROR_MESSAGE);
        }
        updateUndoButton();
    }

    private void onPause() {
        DownloadTask task = selectedTask("Виберіть рядок для паузи.");
        if (task == null) {
            return;
        }
        if (!task.getStatus().canPause()) {
            JOptionPane.showMessageDialog(this, "Це завантаження не активне.");
            return;
        }
        history.execute(new PauseDownloadCommand(manager, task));
        updateUndoButton();
    }

    private void onResume() {
        DownloadTask task = selectedTask("Виберіть рядок для відновлення.");
        if (task == null) {
            return;
        }
        if (!task.getStatus().canResume()) {
            JOptionPane.showMessageDialog(this, "Продовжити можна лише завантаження на паузі або з помилкою.");
            return;
        }
        ResumeDownloadCommand command = new ResumeDownloadCommand(manager, task);
        history.execute(command);
        if (!command.isSuccessful()) {
            JOptionPane.showMessageDialog(this, "Завантаження ще зупиняється, спробуйте за мить.");
        }
        updateUndoButton();
    }

    private void onDelete() {
        DownloadTask task = selectedTask("Виберіть рядок для видалення.");
        if (task == null) {
            return;
        }
        String[] options = {"Тільки запис", "Запис і файл (без скасування)", "Скасувати"};
        int choice = JOptionPane.showOptionDialog(this,
                "Видалити завантаження \"" + FileNames.nameOf(task.getSavePath()) + "\"?",
                "Підтвердження видалення",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, options, options[0]);
        if (choice == 0 || choice == 1) {
            history.execute(new DeleteDownloadCommand(manager, task, choice == 1));
            updateUndoButton();
        }
    }

    private void onUndo() {
        if (!history.canUndo()) {
            return;
        }
        String description = history.peekDescription();
        if (!history.undo()) {
            JOptionPane.showMessageDialog(this,
                    "Не вдалося скасувати: " + description + ". Стан завантаження вже змінився.");
        }
        updateUndoButton();
    }

    private void updateUndoButton() {
        undoButton.setEnabled(history.canUndo());
        undoButton.setToolTipText(history.canUndo() ? "Скасувати: " + history.peekDescription() + " (Ctrl+Z)" : null);
    }

    private DownloadTask selectedTask(String hint) {
        int row = table.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, hint);
            return null;
        }
        return tableModel.getTaskAt(table.convertRowIndexToModel(row));
    }

    private static class ProgressRenderer extends JProgressBar implements TableCellRenderer {
        ProgressRenderer() {
            super(0, 100);
            setStringPainted(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            int percent = value instanceof Integer i ? i : -1;
            if (percent < 0) {
                setValue(0);
                setString("—");
            } else {
                setValue(percent);
                setString(percent + "%");
            }
            return this;
        }
    }
}
