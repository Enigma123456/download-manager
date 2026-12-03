package com.example.command;

public interface DownloadCommand {

    void execute();

    boolean isUndoable();

    boolean undo();

    String getDescription();
}
