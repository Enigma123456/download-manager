package com.example.downloader;

import java.util.ArrayList;
import java.util.List;

public final class SegmentLayout {
    private SegmentLayout() {}

    public record Range(long start, long end) {
        public long length() {
            return end - start + 1;
        }
    }

    public static List<Range> split(long total, int count) {
        if (total <= 0 || count < 1) {
            throw new IllegalArgumentException("total і count мають бути додатними");
        }
        int parts = (int) Math.min(count, total);
        long base = total / parts;
        long extra = total % parts;
        List<Range> ranges = new ArrayList<>();
        long start = 0;
        for (int i = 0; i < parts; i++) {
            long length = base + (i < extra ? 1 : 0);
            ranges.add(new Range(start, start + length - 1));
            start += length;
        }
        return ranges;
    }
}
