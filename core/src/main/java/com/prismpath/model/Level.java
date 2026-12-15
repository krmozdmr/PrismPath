package com.prismpath.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ein Level mit Wänden, Objekten und Figuren. Die Spielfläche reicht von
 * (0, 0) bis ({@link #width}, {@link #height}).
 */
public final class Level {

    public final String name;
    public final float width;
    public final float height;

    private final List<Wall> walls = new ArrayList<>();
    private final List<GameObject> objects = new ArrayList<>();
    private final List<Player> players = new ArrayList<>();
    private Wall door;

    public Level(float width, float height) {
        this("", width, height);
    }

    public Level(String name, float width, float height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Levelgröße muss positiv sein");
        }
        this.name = name == null ? "" : name;
        this.width = width;
        this.height = height;
    }

    public Wall addWall(Wall wall) {
        walls.add(wall);
        return wall;
    }

    public <T extends GameObject> T addObject(T object) {
        objects.add(object);
        return object;
    }

    public Player addPlayer(Player player) {
        players.add(player);
        return player;
    }

    /**
     * Setzt die Tür im Außenrahmen. Sie ist ein Wandstück, das nur offen ist,
     * solange das Level gelöst ist.
     */
    public Wall setDoor(Wall door) {
        this.door = door;
        return door;
    }

    /** Die Tür oder {@code null}, wenn das Level keine hat. */
    public Wall door() {
        return door;
    }

    public boolean isDoorOpen() {
        return door != null && isSolved();
    }

    /**
     * {@code true}, wenn die Tür offen ist und alle Figuren in der Türöffnung
     * stehen. Steht nur eine Figur dort, ist das Level noch nicht zu Ende.
     */
    public boolean isFinished() {
        if (!isDoorOpen() || players.isEmpty()) {
            return false;
        }
        for (Player p : players) {
            if (!door.rect.contains(p.pos)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Bringt jede Figur, die auf einem Teleporter steht, zu dessen Ausgang.
     * Wer gerade angekommen ist, muss die Platte erst verlassen, bevor sie ihn
     * zurückbringt. Steht eine andere Figur auf dem Ausgang, wartet man.
     */
    public void useTeleporters() {
        for (Player p : players) {
            if (p.arrivedAt != null && !p.arrivedAt.contains(p.pos)) {
                p.arrivedAt = null;
            }
            Teleporter pad = teleporterUnder(p);
            if (pad != null && pad != p.arrivedAt && pad.exit != null && isFree(pad.exit, p)) {
                pad.teleport(p);
            }
        }
    }

    private Teleporter teleporterUnder(Player p) {
        for (GameObject o : objects) {
            if (o instanceof Teleporter && ((Teleporter) o).contains(p.pos)) {
                return (Teleporter) o;
            }
        }
        return null;
    }

    private boolean isFree(Teleporter pad, Player traveller) {
        for (Player other : players) {
            if (other != traveller
                && Collision.overlaps(pad.pos, Player.RADIUS, other.pos, Player.RADIUS)) {
                return false;
            }
        }
        return true;
    }

    public List<Wall> walls() {
        return Collections.unmodifiableList(walls);
    }

    public List<GameObject> objects() {
        return Collections.unmodifiableList(objects);
    }

    public List<Player> players() {
        return Collections.unmodifiableList(players);
    }

    /**
     * {@code true}, wenn das Level mindestens ein Ziel hat und alle Ziele
     * leuchten (Frage 5).
     */
    public boolean isSolved() {
        boolean anyGoal = false;
        for (GameObject o : objects) {
            if (o instanceof Goal) {
                anyGoal = true;
                if (!((Goal) o).isLit()) {
                    return false;
                }
            }
        }
        return anyGoal;
    }

    /** {@code true}, wenn eine Figur dieses Objekt trägt. */
    public boolean isHeld(GameObject object) {
        for (Player p : players) {
            if (p.held == object) {
                return true;
            }
        }
        return false;
    }

    /** Wände, die geschlossene Tür und alle Objekte, die gerade nicht getragen werden. */
    public List<Solid> solidObjects() {
        List<Solid> result = new ArrayList<>(walls);
        if (door != null && !isDoorOpen()) {
            result.add(door);
        }
        for (GameObject o : objects) {
            if (!isHeld(o)) {
                result.add(o);
            }
        }
        return result;
    }

    /** Alles, was {@code player} blockiert: {@link #solidObjects()} und die anderen Figuren. */
    public List<Solid> solidsFor(Player player) {
        List<Solid> result = solidObjects();
        for (Player p : players) {
            if (p != player) {
                result.add(p);
            }
        }
        return result;
    }
}
