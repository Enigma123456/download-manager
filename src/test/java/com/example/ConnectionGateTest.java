package com.example;

import com.example.downloader.ConnectionGate;
import com.example.support.Wait;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ConnectionGateTest {

    @Test
    public void blocksWhenLimitIsReachedUntilSomeoneReleases() throws InterruptedException {
        ConnectionGate gate = new ConnectionGate(2);
        assertTrue(gate.acquire(() -> false));
        assertTrue(gate.acquire(() -> false));

        AtomicBoolean thirdGotIn = new AtomicBoolean();
        Thread third = new Thread(() -> thirdGotIn.set(gate.acquire(() -> false)));
        third.start();

        Thread.sleep(200);
        assertFalse(thirdGotIn.get(), "третє з'єднання має чекати");

        gate.release();
        Wait.until("третє з'єднання пройшло", thirdGotIn::get, 2000);
        third.join();
    }

    @Test
    public void waitingCanBeCancelled() {
        ConnectionGate gate = new ConnectionGate(1);
        assertTrue(gate.acquire(() -> false));

        assertFalse(gate.acquire(() -> true), "скасоване очікування не повинно отримати місце");
    }

    @Test
    public void limitCanBeReducedButNotBelowOne() {
        ConnectionGate gate = new ConnectionGate(3);

        assertEquals(2, gate.reduceLimit());
        assertEquals(1, gate.reduceLimit());
        assertEquals(1, gate.reduceLimit());
        assertEquals(1, gate.getLimit());
    }
}
