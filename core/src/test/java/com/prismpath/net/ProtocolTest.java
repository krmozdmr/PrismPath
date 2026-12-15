package com.prismpath.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.prismpath.input.Action;
import com.prismpath.input.KeyInput;
import com.prismpath.input.PlayerController;
import com.prismpath.level.LevelCatalog;
import com.prismpath.model.GameObject;
import com.prismpath.model.Level;
import com.prismpath.model.Player;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProtocolTest {

    private final LevelCatalog catalog = LevelCatalog.load();

    @Test
    void inputBitsHinUndZurueck() {
        Set<Action> down = EnumSet.of(Action.UP, Action.GRAB, Action.FINE);
        KeyInput keys = (id, a) -> id == 2 && down.contains(a);
        int bits = InputBits.pack(keys, 2);
        for (Action a : Action.values()) {
            assertEquals(down.contains(a), InputBits.isDown(bits, a), a.name());
        }
        assertEquals(0, InputBits.pack(keys, 1));
        assertTrue(InputBits.isValid(InputBits.MAX));
        assertFalse(InputBits.isValid(InputBits.MAX + 1));
        assertFalse(InputBits.isValid(-1));
    }

    @Test
    void remoteKeyInputIgnoriertUngueltiges() {
        RemoteKeyInput in = new RemoteKeyInput();
        in.set(1, InputBits.MAX);
        in.set(3, InputBits.MAX);
        in.set(2, InputBits.MAX + 1);
        assertTrue(in.isDown(1, Action.LEFT));
        assertFalse(in.isDown(2, Action.LEFT));
        assertEquals(0, in.get(3));
        in.clear(1);
        assertFalse(in.isDown(1, Action.LEFT));
    }

    @Test
    void eingabeNachrichtHinUndZurueck() {
        String text = Protocol.encodeInput(42, new int[] {0, 5, InputBits.MAX});
        Protocol.InputBatch batch = Protocol.decodeInput(Protocol.parse(text));
        assertEquals(Protocol.INPUT, Protocol.type(Protocol.parse(text)));
        assertEquals(42, batch.firstSeq);
        assertArrayEquals(new int[] {0, 5, InputBits.MAX}, batch.bits);
    }

    @Test
    void fehlerhafteNachrichtenWerdenAbgelehnt() {
        assertThrows(IllegalArgumentException.class, () -> Protocol.parse("kein json {"));
        assertThrows(IllegalArgumentException.class, () -> Protocol.parse("[1,2]"));
        assertThrows(IllegalArgumentException.class, () -> Protocol.parse("{\"x\":1}"));
        String[] bad = {
            "{\"t\":\"i\",\"s\":1,\"k\":[]}",
            "{\"t\":\"i\",\"s\":-1,\"k\":[1]}",
            "{\"t\":\"i\",\"s\":1,\"k\":[1.5]}",
            "{\"t\":\"i\",\"s\":1,\"k\":[\"1\"]}",
            "{\"t\":\"i\",\"s\":1,\"k\":[9999]}",
            "{\"t\":\"i\",\"s\":1,\"k\":[0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0]}",
            "{\"t\":\"i\",\"s\":99999999999,\"k\":[1]}",
            "{\"t\":\"i\",\"k\":[1]}",
        };
        for (String text : bad) {
            assertThrows(IllegalArgumentException.class,
                () -> Protocol.decodeInput(Protocol.parse(text)), text);
        }
    }

    @Test
    void snapshotUebertraegtFigurenUndObjekte() {
        Level server = catalog.create(0);
        Player p = server.players().get(0);
        GameObject mirror = server.objects().get(1);
        p.pos.set(321.25f, 123.5f);
        p.facing = 90;
        p.held = mirror;
        p.updateHeld();
        mirror.angle = 33.33f;

        String text = Snapshot.capture(7, 0, server).encode();
        Snapshot snap = Snapshot.decode(Protocol.parse(text));
        Level client = catalog.create(0);
        snap.applyTo(client);

        assertEquals(7, snap.tick);
        assertEquals(0, snap.levelIndex);
        Player q = client.players().get(0);
        assertEquals(321.25f, q.pos.x, 0.005f);
        assertEquals(123.5f, q.pos.y, 0.005f);
        assertEquals(90, q.facing, 0.005f);
        assertSame(client.objects().get(1), q.held);
        assertNull(client.players().get(1).held);
        for (int i = 0; i < server.objects().size(); i++) {
            GameObject a = server.objects().get(i);
            GameObject b = client.objects().get(i);
            assertEquals(a.pos.x, b.pos.x, 0.005f);
            assertEquals(a.pos.y, b.pos.y, 0.005f);
            assertEquals(a.angle, b.angle, 0.005f);
        }
    }

    @Test
    void clientFolgtDemServerUeberSnapshots() {
        Level server = catalog.create(3);
        Level client = catalog.create(3);
        RemoteKeyInput in = new RemoteKeyInput();
        PlayerController controller = new PlayerController();
        in.set(1, InputBits.pack((id, a) -> a == Action.RIGHT || a == Action.UP, 1));
        in.set(2, InputBits.pack((id, a) -> a == Action.LEFT, 2));
        for (int tick = 0; tick < 90; tick++) {
            controller.update(server, in, 1f / Protocol.TICK_RATE);
            Snapshot.decode(Protocol.parse(Snapshot.capture(tick, 3, server).encode())).applyTo(client);
        }
        for (int i = 0; i < server.players().size(); i++) {
            Player a = server.players().get(i);
            Player b = client.players().get(i);
            assertEquals(a.pos.x, b.pos.x, 0.005f);
            assertEquals(a.pos.y, b.pos.y, 0.005f);
        }
    }

    @Test
    void snapshotFuerEinAnderesLevelWirdAbgelehnt() {
        Snapshot snap = Snapshot.capture(1, 1, catalog.create(1));
        Level other = catalog.create(0);
        float x = other.players().get(0).pos.x;
        assertThrows(IllegalArgumentException.class, () -> snap.applyTo(other));
        assertEquals(x, other.players().get(0).pos.x); // unverändert

        assertThrows(IllegalArgumentException.class, () -> Snapshot.decode(Protocol.parse(
            "{\"t\":\"snap\",\"n\":1,\"lv\":0,\"p\":[1,2,3],\"o\":[]}")));
        String badHeld = "{\"t\":\"snap\",\"n\":1,\"lv\":0,\"p\":[1,0,0,0,99,2,0,0,0,-1],\"o\":"
            + objectsOf(catalog.create(0)) + "}";
        Level level = catalog.create(0);
        assertThrows(IllegalArgumentException.class,
            () -> Snapshot.decode(Protocol.parse(badHeld)).applyTo(level));
    }

    private static String objectsOf(Level level) {
        StringBuilder sb = new StringBuilder();
        Protocol.appendArray(sb, new int[level.objects().size() * Snapshot.OBJECT_FIELDS]);
        return sb.toString();
    }
}
