package com.prismpath.render;

import com.badlogic.gdx.math.Vector2;
import com.prismpath.model.Player;

/**
 * Wählt für eine Figur das Bild aus den Roboter-Sprites: im Stand eines von
 * 8 Richtungsbildern, beim Laufen eines von {@value #WALK_FRAMES} Laufbildern
 * in einer von 4 Richtungen. Braucht kein Fenster und ist testbar.
 *
 * <p>Ob die Figur läuft, ergibt sich aus der Bewegung seit der letzten
 * Positionsänderung. Im Online-Spiel kommt die Position seltener als die Frames
 * (Snapshots), daher läuft die Figur noch {@value #WALK_GRACE} s nach dem
 * letzten Schritt weiter. Ein Sprung durch einen Teleporter zählt nicht als Laufen.
 */
public final class RobotPose {

    public static final int WALK_FRAMES = 8;
    /** Dauer eines Laufbilds in Sekunden. */
    public static final float FRAME_SECONDS = 0.1f;

    /** Kleinere Bewegungen gelten als Stillstand. */
    private static final float MIN_STEP = 0.01f;
    /** So lange gilt eine Figur nach dem letzten Schritt noch als laufend. */
    public static final float WALK_GRACE = 0.15f;
    /** Längere Pausen zählen nicht mehr als Laufzeit für einen Schritt. */
    private static final float MAX_GAP = 0.25f;

    private final Vector2 last = new Vector2();
    private boolean hasLast;
    private boolean walking;
    private float walkTime;
    /** Zeit seit der letzten Positionsänderung. */
    private float sinceMove;

    /** Übernimmt die Position nach dem Frame mit der Dauer {@code dt}. */
    public void update(Vector2 pos, float dt) {
        sinceMove = Math.min(sinceMove + dt, MAX_GAP);
        float step = hasLast ? last.dst(pos) : 0;
        last.set(pos);
        hasLast = true;
        if (step > MIN_STEP) {
            // so weit kommt man zu Fuß seit der letzten Änderung; weiter: Teleporter
            boolean walked = step <= Player.SPEED * sinceMove * 1.5f + MIN_STEP;
            sinceMove = 0;
            if (!walked) {
                walking = false;
                walkTime = 0;
                return;
            }
            walking = true;
        } else if (sinceMove > WALK_GRACE) {
            walking = false;
        }
        walkTime = walking ? walkTime + dt : 0;
    }

    public boolean isWalking() {
        return walking;
    }

    /** Laufbild 0 bis {@value #WALK_FRAMES} - 1. */
    public int walkFrame() {
        return (int) (walkTime / FRAME_SECONDS) % WALK_FRAMES;
    }

    /** Standbild für die Blickrichtung: 0 Ost, 1 Nordost, 2 Nord, ... 7 Südost. */
    public static int idleIndex(float facing) {
        return Math.round(normalize(facing) / 45f) % 8;
    }

    /** Laufzeile für die Blickrichtung: 0 Ost, 1 Nord, 2 West, 3 Süd. */
    public static int walkRow(float facing) {
        return Math.round(normalize(facing) / 90f) % 4;
    }

    private static float normalize(float degrees) {
        float a = degrees % 360f;
        return a < 0 ? a + 360f : a;
    }
}
