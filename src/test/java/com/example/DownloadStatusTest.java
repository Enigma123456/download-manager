package com.example;

import com.example.model.DownloadStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DownloadStatusTest {

    @Test
    public void readsLegacyStatusStringsFromOldDatabase() {
        assertEquals(DownloadStatus.DOWNLOADING, DownloadStatus.fromDb("Downloading"));
        assertEquals(DownloadStatus.PAUSED, DownloadStatus.fromDb("Paused"));
        assertEquals(DownloadStatus.COMPLETED, DownloadStatus.fromDb("Completed"));
        assertEquals(DownloadStatus.ERROR, DownloadStatus.fromDb("Error"));
        assertEquals(DownloadStatus.PAUSED, DownloadStatus.fromDb("Created"));
        assertEquals(DownloadStatus.PAUSED, DownloadStatus.fromDb(null));
    }

    @Test
    public void transitionRules() {
        assertTrue(DownloadStatus.DOWNLOADING.canPause());
        assertFalse(DownloadStatus.PAUSED.canPause());
        assertFalse(DownloadStatus.COMPLETED.canPause());

        assertTrue(DownloadStatus.PAUSED.canResume());
        assertTrue(DownloadStatus.ERROR.canResume());
        assertFalse(DownloadStatus.DOWNLOADING.canResume());
        assertFalse(DownloadStatus.COMPLETED.canResume());
    }
}