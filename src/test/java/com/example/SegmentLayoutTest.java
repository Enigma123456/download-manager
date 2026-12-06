package com.example;

import com.example.downloader.SegmentLayout;
import com.example.downloader.SegmentLayout.Range;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SegmentLayoutTest {

    @Test
    public void rangesCoverWholeFileWithoutGapsOrOverlaps() {
        for (long total : new long[]{1, 7, 100, 400_000, 1_000_003}) {
            for (int count : new int[]{1, 2, 3, 4, 8}) {
                List<Range> ranges = SegmentLayout.split(total, count);
                long expectedStart = 0;
                for (Range range : ranges) {
                    assertEquals(expectedStart, range.start(), "total=" + total + " count=" + count);
                    expectedStart = range.end() + 1;
                }
                assertEquals(total, expectedStart, "діапазони мають закінчуватись на кінці файлу");
            }
        }
    }

    @Test
    public void sizesDifferByAtMostOneByte() {
        List<Range> ranges = SegmentLayout.split(10, 3);   // 4 + 3 + 3
        assertEquals(4, ranges.get(0).length());
        assertEquals(3, ranges.get(1).length());
        assertEquals(3, ranges.get(2).length());
    }

    @Test
    public void neverCreatesMoreSegmentsThanBytes() {
        assertEquals(2, SegmentLayout.split(2, 8).size());
    }

    @Test
    public void layoutIsDeterministicSoItCanBeRestoredAfterPause() {
        assertEquals(SegmentLayout.split(400_000, 4), SegmentLayout.split(400_000, 4));
    }
}
