package com.prismpath.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

class TeleporterTest {

    private static final float DELTA = 1e-3f;

    @Test
    void istFestUndNichtDrehbar() {
        Teleporter t = new Teleporter(100, 100);
        assertFalse(t.movable);
        assertFalse(t.rotatable);
        assertFalse(t.rotate(30));
    }

    @Test
    void enthaeltPunkteAufDerPlatte() {
        Teleporter t = new Teleporter(100, 100);
        assertTrue(t.contains(new Vector2(100, 100)));
        assertTrue(t.contains(new Vector2(100 + Teleporter.RADIUS, 100)));
        assertFalse(t.contains(new Vector2(100 + Teleporter.RADIUS + 1, 100)));
    }

    @Test
    void schiebtFigurenNichtWeg() {
        Teleporter t = new Teleporter(100, 100);
        Vector2 center = new Vector2(105, 100);
        assertFalse(t.pushOut(center, Player.RADIUS));
        assertEquals(105, center.x, DELTA);
    }

    @Test
    void teleportSetztFigurAufDenAusgang() {
        Teleporter a = new Teleporter(100, 100);
        Teleporter b = new Teleporter(500, 300);
        a.exit = b;
        Player p = new Player(1, 100, 100, 0);
        assertTrue(a.teleport(p));
        assertEquals(500, p.pos.x, DELTA);
        assertEquals(300, p.pos.y, DELTA);
        assertSame(b, p.arrivedAt);
    }

    @Test
    void getragenesObjektKommtMit() {
        Teleporter a = new Teleporter(100, 100);
        a.exit = new Teleporter(500, 300);
        Player p = new Player(1, 100, 100, 0);
        GameObject held = new GameObjectTest.Box(130, 100, 0, true, true);
        p.held = held;
        a.teleport(p);
        assertEquals(300, held.pos.y, DELTA);
        assertTrue(held.pos.x > 500, "Objekt liegt vor der Figur in Blickrichtung");
    }

    @Test
    void ohneAusgangPassiertNichts() {
        Teleporter a = new Teleporter(100, 100);
        Player p = new Player(1, 100, 100, 0);
        assertFalse(a.teleport(p));
        a.exit = a;
        assertFalse(a.teleport(p));
        assertEquals(100, p.pos.x, DELTA);
    }
}
