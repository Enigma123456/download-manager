package com.example.support;

import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.fail;

public final class Wait {
    private Wait() {}

    public static void until(String description, BooleanSupplier condition) {
        until(description, condition, 10_000);
    }

    public static void until(String description, BooleanSupplier condition, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                fail("Не дочекались: " + description);
            }
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                fail("Перервано під час очікування: " + description);
            }
        }
    }
}
