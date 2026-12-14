package com.prismpath.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LevelTeleporterTest {

    private static final float DELTA = 1e-3f;
    private final Level level = new Level(800, 600);
    private final Teleporter a = level.addObject(new Teleporter(200, 300));
    private final Teleporter b = level.addObject(new Teleporter(600, 300));
    private final Player p1 = level.addPlayer(new Player(1, 100, 300, 0));
    private final Player p2 = level.addPlayer(new Player(2, 100, 500, 0));

    LevelTeleporterTest() {
        a.exit = b;
        b.exit = a;
    }

    @Test
    void figurLaeuftAufDiePlatteUndLandetAmAusgang() {
        p1.move(1, 0, 0.5f, level); // 100 Einheiten nach rechts, genau auf A
        level.useTeleporters();
        assertEquals(600, p1.pos.x, DELTA);
        assertEquals(300, p1.pos.y, DELTA);
    }

    @Test
    void platteHaeltFigurenNichtAuf() {
        p1.move(1, 0, 0.6f, level);
        assertEquals(220, p1.pos.x, DELTA);
        assertEquals(300, p1.pos.y, DELTA);
    }

    @Test
    void keinHinUndHerSolangeManAufDemAusgangSteht() {
        p1.pos.set(200, 300);
        level.useTeleporters();
        level.useTeleporters();
        level.useTeleporters();
        assertEquals(600, p1.pos.x, DELTA);
    }

    @Test
    void nachDemVerlassenBringtDerAusgangZurueck() {
        p1.pos.set(200, 300);
        level.useTeleporters();
        p1.move(1, 0, 0.25f, level); // 50 Einheiten, runter von B
        level.useTeleporters();
        assertEquals(650, p1.pos.x, DELTA);
        p1.move(-1, 0, 0.25f, level); // zurück auf B
        level.useTeleporters();
        assertEquals(200, p1.pos.x, DELTA);
    }

    @Test
    void besetzterAusgangLaesstWarten() {
        p2.pos.set(600, 300);
        p1.pos.set(200, 300);
        level.useTeleporters();
        assertEquals(200, p1.pos.x, DELTA);
        p2.pos.set(600, 500);
        level.useTeleporters();
        assertEquals(600, p1.pos.x, DELTA);
    }

    @Test
    void ohneAusgangNurAnkunft() {
        b.exit = null;
        p1.pos.set(600, 300);
        level.useTeleporters();
        assertEquals(600, p1.pos.x, DELTA);
    }

    @Test
    void objektKannNichtAufDiePlatteGelegtWerden() {
        GameObject box = level.addObject(new GameObjectTest.Box(0, 0, 0, true, true));
        p1.pos.set(160, 300);
        p1.facing = 0;
        p1.held = box;
        p1.updateHeld();
        assertEquals(false, p1.drop(level), "die Platte bleibt frei");
    }
}
