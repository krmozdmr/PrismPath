package com.prismpath.net;

import com.prismpath.input.Action;
import com.prismpath.input.KeyInput;

/**
 * Eingabe, die übers Netz kommt: der Server setzt pro Tick die
 * {@link InputBits} jeder Figur, und der {@code PlayerController} liest sie wie
 * eine Tastatur.
 */
public final class RemoteKeyInput implements KeyInput {

    /** Figuren 1 und 2; Index 0 bleibt frei. */
    private final int[] bits = new int[3];

    /** Ungültige Figuren oder Bits werden ignoriert. */
    public void set(int playerId, int inputBits) {
        if (playerId >= 1 && playerId < bits.length && InputBits.isValid(inputBits)) {
            bits[playerId] = inputBits;
        }
    }

    public int get(int playerId) {
        return playerId >= 1 && playerId < bits.length ? bits[playerId] : 0;
    }

    /** Alle Tasten loslassen, z. B. wenn ein Spieler die Verbindung verliert. */
    public void clear(int playerId) {
        set(playerId, 0);
    }

    @Override
    public boolean isDown(int playerId, Action action) {
        return InputBits.isDown(get(playerId), action);
    }
}
