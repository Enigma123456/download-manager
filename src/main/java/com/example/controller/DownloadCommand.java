package com.example.controller;

public interface DownloadCommand {

    void execute();

    boolean isUndoable();

    boolean undo();

    String getDescription();
}
