package com.prismpath.render;

import com.badlogic.gdx.math.Vector2;
import com.prismpath.model.Player;

/**
 * Wählt für eine Figur das Bild aus den Roboter-Sprites: im Stand eines von
 * 8 Richtungsbildern, beim Laufen eines von {@value #WALK_FRAMES} Laufbildern
 * in einer von 4 Richtungen. Braucht kein Fenster und ist testbar.
 *
 * <p>Ob die Figur läuft, ergibt sich aus der Bewegung seit dem letzten Frame.
 * Ein Sprung durch einen Teleporter zählt nicht als Laufen.
 */
public final class RobotPose {

    public static final int WALK_FRAMES = 8;
    /** Dauer eines Laufbilds in Sekunden. */
    public static final float FRAME_SECONDS = 0.1f;

    /** Kleinere Bewegungen gelten als Stillstand. */
    private static final float MIN_STEP = 0.01f;

    private final Vector2 last = new Vector2();
    private boolean hasLast;
    private boolean walking;
    private float walkTime;

    /** Übernimmt die Position nach dem Frame mit der Dauer {@code dt}. */
    public void update(Vector2 pos, float dt) {
        float step = hasLast ? last.dst(pos) : 0;
        walking = step > MIN_STEP && step <= Player.SPEED * dt * 1.5f + MIN_STEP;
        walkTime = walking ? walkTime + dt : 0;
        last.set(pos);
        hasLast = true;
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
