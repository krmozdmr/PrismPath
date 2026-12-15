package com.prismpath.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class InputQueueTest {

    @Test
    void eineEingabeProTickInReihenfolge() {
        InputQueue q = new InputQueue();
        q.add(5, new int[] {1, 2});
        q.add(7, new int[] {3});
        assertEquals(1, q.next());
        assertEquals(2, q.next());
        assertEquals(3, q.next());
    }

    @Test
    void doppelteTicksWerdenIgnoriert() {
        InputQueue q = new InputQueue();
        q.add(0, new int[] {1, 2});
        q.add(1, new int[] {9, 3});
        assertEquals(3, q.size());
        assertEquals(1, q.next());
        assertEquals(2, q.next());
        assertEquals(3, q.next());
    }

    @Test
    void verspaeteteEingabeWiederholtDieLetzteKurz() {
        InputQueue q = new InputQueue();
        q.add(0, new int[] {4});
        assertEquals(4, q.next());
        for (int i = 0; i < InputQueue.MAX_REPEAT; i++) {
            assertEquals(4, q.next());
        }
        assertEquals(0, q.next(), "danach losgelassen");
        assertEquals(0, q.next());
    }

    @Test
    void stauVerliertDieAeltesten() {
        InputQueue q = new InputQueue();
        int[] bits = new int[InputQueue.MAX_QUEUE + 4];
        for (int i = 0; i < bits.length; i++) {
            bits[i] = i;
        }
        q.add(0, bits);
        assertEquals(InputQueue.MAX_QUEUE, q.size());
        assertEquals(4, q.next());
    }

    @Test
    void resetVergisstAlles() {
        InputQueue q = new InputQueue();
        q.add(10, new int[] {1});
        q.reset();
        assertEquals(0, q.next());
        q.add(0, new int[] {2});
        assertEquals(2, q.next(), "nach reset gelten auch kleinere Ticks wieder");
    }
}
