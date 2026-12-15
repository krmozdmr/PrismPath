package com.prismpath.net;

import com.badlogic.gdx.utils.JsonValue;
import com.prismpath.model.GameObject;
import com.prismpath.model.Level;
import com.prismpath.model.Player;
import java.util.List;

/**
 * Zustand eines laufenden Levels, wie der Server ihn an die Clients schickt:
 * Figuren (Position, Blickrichtung, getragenes Objekt) und Objekte (Position,
 * Winkel). Wände, Ziele und Strahlen schickt er nicht: die Wände kennt der
 * Client aus der Leveldatei, die Strahlen rechnet er selbst mit dem
 * {@code RayTracer} aus.
 *
 * <p>Zahlen gehen als ganze Hundertstel über die Leitung, also ohne
 * Exponentschreibweise und mit festem Raster.
 */
public final class Snapshot {

    /** Werte pro Figur: id, x, y, Blickrichtung, Index des getragenen Objekts (-1: keins). */
    static final int PLAYER_FIELDS = 5;
    /** Werte pro Objekt: x, y, Winkel. */
    static final int OBJECT_FIELDS = 3;
    private static final float SCALE = 100f;

    public final int tick;
    public final int levelIndex;
    final int[] players;
    final int[] objects;

    Snapshot(int tick, int levelIndex, int[] players, int[] objects) {
        if (players.length % PLAYER_FIELDS != 0 || objects.length % OBJECT_FIELDS != 0) {
            throw new IllegalArgumentException("Snapshot hat eine falsche Länge");
        }
        this.tick = tick;
        this.levelIndex = levelIndex;
        this.players = players;
        this.objects = objects;
    }

    /** Hält den aktuellen Zustand von {@code level} fest. */
    public static Snapshot capture(int tick, int levelIndex, Level level) {
        List<GameObject> objs = level.objects();
        List<Player> ps = level.players();
        int[] o = new int[objs.size() * OBJECT_FIELDS];
        for (int i = 0; i < objs.size(); i++) {
            GameObject g = objs.get(i);
            o[i * OBJECT_FIELDS] = fixed(g.pos.x);
            o[i * OBJECT_FIELDS + 1] = fixed(g.pos.y);
            o[i * OBJECT_FIELDS + 2] = fixed(g.angle);
        }
        int[] p = new int[ps.size() * PLAYER_FIELDS];
        for (int i = 0; i < ps.size(); i++) {
            Player pl = ps.get(i);
            p[i * PLAYER_FIELDS] = pl.id;
            p[i * PLAYER_FIELDS + 1] = fixed(pl.pos.x);
            p[i * PLAYER_FIELDS + 2] = fixed(pl.pos.y);
            p[i * PLAYER_FIELDS + 3] = fixed(pl.facing);
            p[i * PLAYER_FIELDS + 4] = pl.held == null ? -1 : objs.indexOf(pl.held);
        }
        return new Snapshot(tick, levelIndex, p, o);
    }

    /**
     * Überträgt den Zustand auf {@code level}, das aus derselben Leveldatei
     * stammen muss.
     *
     * @throws IllegalArgumentException wenn Figuren oder Objekte nicht zum Level passen;
     *     {@code level} bleibt dann unverändert
     */
    public void applyTo(Level level) {
        List<GameObject> objs = level.objects();
        if (objects.length != objs.size() * OBJECT_FIELDS
            || players.length != level.players().size() * PLAYER_FIELDS) {
            throw new IllegalArgumentException("Snapshot passt nicht zum Level");
        }
        Player[] targets = new Player[players.length / PLAYER_FIELDS];
        for (int i = 0; i < targets.length; i++) {
            targets[i] = playerById(level, players[i * PLAYER_FIELDS]);
            int held = players[i * PLAYER_FIELDS + 4];
            if (targets[i] == null || held < -1 || held >= objs.size()) {
                throw new IllegalArgumentException("Snapshot passt nicht zum Level");
            }
        }
        for (int i = 0; i < objs.size(); i++) {
            GameObject g = objs.get(i);
            g.pos.set(real(objects[i * OBJECT_FIELDS]), real(objects[i * OBJECT_FIELDS + 1]));
            g.angle = real(objects[i * OBJECT_FIELDS + 2]);
        }
        for (int i = 0; i < targets.length; i++) {
            Player pl = targets[i];
            pl.pos.set(real(players[i * PLAYER_FIELDS + 1]), real(players[i * PLAYER_FIELDS + 2]));
            pl.facing = real(players[i * PLAYER_FIELDS + 3]);
            int held = players[i * PLAYER_FIELDS + 4];
            pl.held = held < 0 ? null : objs.get(held);
        }
    }

    /** Als JSON-Nachricht: {@code {"t":"snap","n":tick,"lv":level,"p":[...],"o":[...]}}. */
    public String encode() {
        StringBuilder sb = new StringBuilder(32 + 8 * (players.length + objects.length));
        sb.append("{\"t\":\"").append(Protocol.SNAPSHOT)
            .append("\",\"n\":").append(tick)
            .append(",\"lv\":").append(levelIndex)
            .append(",\"p\":");
        Protocol.appendArray(sb, players);
        sb.append(",\"o\":");
        Protocol.appendArray(sb, objects);
        return sb.append('}').toString();
    }

    /**
     * Liest eine Nachricht vom Typ {@link Protocol#SNAPSHOT}.
     *
     * @throws IllegalArgumentException bei fehlenden oder falschen Feldern
     */
    public static Snapshot decode(JsonValue msg) {
        return new Snapshot(
            Protocol.requireInt(msg, "n"),
            Protocol.requireInt(msg, "lv"),
            Protocol.requireIntArray(msg, "p"),
            Protocol.requireIntArray(msg, "o"));
    }

    private static Player playerById(Level level, int id) {
        for (Player p : level.players()) {
            if (p.id == id) {
                return p;
            }
        }
        return null;
    }

    static int fixed(float v) {
        return Math.round(v * SCALE);
    }

    static float real(int v) {
        return v / SCALE;
    }
}
