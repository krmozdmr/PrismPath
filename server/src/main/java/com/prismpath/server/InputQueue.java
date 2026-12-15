package com.prismpath.server;

import java.util.ArrayDeque;

/**
 * Eingaben einer Figur, die auf ihren Tick warten. Der Server nimmt pro Tick
 * genau eine heraus, damit auch kurze Tastendrücke (Aufnehmen) ankommen.
 *
 * <p>Kommt eine Eingabe zu spät, gilt die letzte noch {@value #MAX_REPEAT}
 * Ticks weiter, danach sind alle Tasten losgelassen. Staut sich die Schlange
 * (z. B. nach einem Hänger), fallen die ältesten Eingaben weg, damit die
 * Verzögerung nicht wächst.
 */
final class InputQueue {

    static final int MAX_QUEUE = 8;
    static final int MAX_REPEAT = 6;

    private final ArrayDeque<Integer> queue = new ArrayDeque<>();
    private int highestSeq = -1;
    private int last;
    private int repeated;

    /** Nimmt Eingaben ab Tick {@code firstSeq} auf; schon bekannte Ticks werden übersprungen. */
    void add(int firstSeq, int[] bits) {
        for (int i = 0; i < bits.length; i++) {
            int seq = firstSeq + i;
            if (seq <= highestSeq) {
                continue;
            }
            highestSeq = seq;
            queue.addLast(bits[i]);
        }
        while (queue.size() > MAX_QUEUE) {
            queue.removeFirst();
        }
    }

    /** Eingabe für den nächsten Tick. */
    int next() {
        Integer bits = queue.pollFirst();
        if (bits != null) {
            last = bits;
            repeated = 0;
            return last;
        }
        if (repeated < MAX_REPEAT) {
            repeated++;
            return last;
        }
        last = 0;
        return 0;
    }

    int size() {
        return queue.size();
    }

    /** Alles vergessen, z. B. wenn die Figur einen neuen Spieler bekommt. */
    void reset() {
        queue.clear();
        highestSeq = -1;
        last = 0;
        repeated = 0;
    }
}
