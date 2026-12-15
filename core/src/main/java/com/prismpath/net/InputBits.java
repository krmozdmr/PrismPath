package com.prismpath.net;

import com.prismpath.input.Action;
import com.prismpath.input.KeyInput;

/**
 * Packt die gedrückten Aktionen einer Figur in eine Zahl: Bit {@code i} steht
 * für {@code Action.values()[i]}. So schickt der Client pro Tick nur eine Zahl
 * an den Server.
 */
public final class InputBits {

    private static final Action[] ACTIONS = Action.values();

    /** Größter gültiger Wert: alle Aktionen gedrückt. */
    public static final int MAX = (1 << ACTIONS.length) - 1;

    private InputBits() {
    }

    /** Die Aktionen, die {@code playerId} laut {@code input} gerade drückt. */
    public static int pack(KeyInput input, int playerId) {
        int bits = 0;
        for (Action a : ACTIONS) {
            if (input.isDown(playerId, a)) {
                bits |= bit(a);
            }
        }
        return bits;
    }

    public static boolean isDown(int bits, Action action) {
        return (bits & bit(action)) != 0;
    }

    /** {@code true}, wenn {@code bits} nur bekannte Aktionen enthält. */
    public static boolean isValid(int bits) {
        return bits >= 0 && bits <= MAX;
    }

    private static int bit(Action action) {
        return 1 << action.ordinal();
    }
}
