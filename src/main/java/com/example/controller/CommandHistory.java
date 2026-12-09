package com.example.controller;

import java.util.ArrayDeque;
import java.util.Deque;

public class CommandHistory {
    private static final int DEFAULT_LIMIT = 50;

    private final Deque<DownloadCommand> undoStack = new ArrayDeque<>();
    private final int limit;

    public CommandHistory() {
        this(DEFAULT_LIMIT);
    }

    public CommandHistory(int limit) {
        this.limit = limit;
    }

    public void execute(DownloadCommand command) {
        command.execute();
        if (command.isUndoable()) {
            undoStack.push(command);
            if (undoStack.size() > limit) {
                undoStack.removeLast();
            }
        }
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public String peekDescription() {
        DownloadCommand last = undoStack.peek();
        return last == null ? null : last.getDescription();
    }

    public boolean undo() {
        DownloadCommand last = undoStack.poll();
        return last != null && last.undo();
    }
}
