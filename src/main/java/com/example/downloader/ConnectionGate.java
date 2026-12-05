package com.example.downloader;

import java.util.function.BooleanSupplier;

public class ConnectionGate {
    private int limit;
    private int active;

    public ConnectionGate(int limit) {
        this.limit = Math.max(1, limit);
    }

    public synchronized boolean acquire(BooleanSupplier cancelled) {
        while (active >= limit) {
            if (cancelled.getAsBoolean()) {
                return false;
            }
            try {
                wait(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        active++;
        return true;
    }

    public synchronized void release() {
        active--;
        notifyAll();
    }

    public synchronized int reduceLimit() {
        if (limit > 1) {
            limit--;
        }
        return limit;
    }

    public synchronized int getLimit() {
        return limit;
    }
}
