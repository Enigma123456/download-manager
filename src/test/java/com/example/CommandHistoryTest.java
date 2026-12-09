package com.example;

import com.example.controller.CommandHistory;
import com.example.controller.DownloadCommand;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CommandHistoryTest {

    private static class FakeCommand implements DownloadCommand {
        final String name;
        final boolean undoable;
        final boolean undoSucceeds;
        final List<String> log;

        FakeCommand(String name, boolean undoable, boolean undoSucceeds, List<String> log) {
            this.name = name;
            this.undoable = undoable;
            this.undoSucceeds = undoSucceeds;
            this.log = log;
        }

        @Override public void execute() { log.add("do " + name); }
        @Override public boolean isUndoable() { return undoable; }
        @Override public boolean undo() { log.add("undo " + name); return undoSucceeds; }
        @Override public String getDescription() { return name; }
    }

    @Test
    public void undoRunsInReverseOrder() {
        List<String> log = new ArrayList<>();
        CommandHistory history = new CommandHistory();
        history.execute(new FakeCommand("A", true, true, log));
        history.execute(new FakeCommand("B", true, true, log));

        assertEquals("B", history.peekDescription());
        assertTrue(history.undo());
        assertTrue(history.undo());

        assertEquals(List.of("do A", "do B", "undo B", "undo A"), log);
        assertFalse(history.canUndo());
    }

    @Test
    public void notUndoableCommandsAreExecutedButNotStored() {
        List<String> log = new ArrayList<>();
        CommandHistory history = new CommandHistory();

        history.execute(new FakeCommand("irreversible", false, true, log));

        assertEquals(List.of("do irreversible"), log);
        assertFalse(history.canUndo());
        assertNull(history.peekDescription());
    }

    @Test
    public void undoOnEmptyHistoryReturnsFalse() {
        assertFalse(new CommandHistory().undo());
    }

    @Test
    public void failedUndoIsReportedAndCommandIsDropped() {
        CommandHistory history = new CommandHistory();
        history.execute(new FakeCommand("A", true, false, new ArrayList<>()));

        assertFalse(history.undo());
        assertFalse(history.canUndo());
    }

    @Test
    public void historyForgetsOldestCommandsOverLimit() {
        List<String> log = new ArrayList<>();
        CommandHistory history = new CommandHistory(2);
        history.execute(new FakeCommand("A", true, true, log));
        history.execute(new FakeCommand("B", true, true, log));
        history.execute(new FakeCommand("C", true, true, log));

        assertTrue(history.undo());   // C
        assertTrue(history.undo());   // B
        assertFalse(history.canUndo(), "A мала бути забута");
    }
}