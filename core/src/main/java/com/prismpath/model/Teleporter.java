package com.prismpath.model;

import com.badlogic.gdx.math.Vector2;

/**
 * Bodenplatte, die eine Figur zum verbundenen Teleporter {@link #exit} bringt
 * (FA05, Frage 9). Er teleportiert nur Figuren, keinen Lichtstrahl.
 *
 * <p>Der Teleporter ist fest und nicht drehbar. Figuren laufen über ihn
 * hinweg, er hält also niemanden auf. Ohne {@link #exit} ist er nur Ankunft:
 * man kommt dort an, aber nicht von dort weg.
 */
public final class Teleporter extends GameObject {

    public static final float RADIUS = 22f;

    /** Ziel der Teleportation oder {@code null}. */
    public Teleporter exit;

    public Teleporter(float x, float y) {
        super(x, y, 0, RADIUS, false, false);
    }

    /** {@code true}, wenn {@code point} auf der Platte liegt. */
    public boolean contains(Vector2 point) {
        return pos.dst2(point) <= radius * radius;
    }

    /**
     * Setzt die Figur auf den Ausgang. Ein getragenes Objekt kommt mit.
     *
     * @return {@code false}, wenn es keinen Ausgang gibt
     */
    public boolean teleport(Player player) {
        if (exit == null || exit == this) {
            return false;
        }
        player.pos.set(exit.pos);
        player.arrivedAt = exit;
        player.updateHeld();
        return true;
    }

    /** Figuren laufen über die Platte; sie schiebt niemanden weg. */
    @Override
    public boolean pushOut(Vector2 center, float r) {
        return false;
    }
}
