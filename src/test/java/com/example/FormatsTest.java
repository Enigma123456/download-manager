package com.example;

import com.example.util.Formats;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class FormatsTest {

    @Test
    public void formatsDurations() {
        assertEquals("850 мс", Formats.duration(850));
        assertEquals("17 с", Formats.duration(17_000));
        assertEquals("2 хв 5 с", Formats.duration(125_000));
        assertEquals("1 год 3 хв", Formats.duration(3_780_000));
    }

    @Test
    public void formatsSizesAndSpeeds() {
        assertEquals("512 Б", Formats.bytes(512));
        assertEquals("—", Formats.bytes(-1));
        assertEquals("1.0 КБ", Formats.bytes(1024).replace(',', '.'));
        assertEquals("1.0 МБ/с", Formats.speed(1024 * 1024).replace(',', '.'));
    }
}
