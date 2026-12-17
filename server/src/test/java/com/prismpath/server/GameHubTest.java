package com.prismpath.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.utils.JsonValue;
import com.prismpath.input.Action;
import com.prismpath.level.LevelCatalog;
import com.prismpath.model.Level;
import com.prismpath.model.Player;
import com.prismpath.net.InputBits;
import com.prismpath.net.Protocol;
import com.prismpath.net.Snapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GameHubTest {

    private static final LevelCatalog CATALOG = LevelCatalog.load();

    /** Merkt sich, was der Server schickt. */
    static final class FakeConnection implements Connection {
        final List<String> sent = new ArrayList<>();
        boolean closed;

        @Override
        public void send(String message) {
            sent.add(message);
        }

        @Override
        public void close() {
            closed = true;
        }

        JsonValue last(String type) {
            for (int i = sent.size() - 1; i >= 0; i--) {
                JsonValue msg = Protocol.parse(sent.get(i));
                if (type.equals(Protocol.type(msg))) {
                    return msg;
                }
            }
            return null;
        }
    }

    private final GameHub hub = new GameHub(CATALOG, new Random(1));
    private final FakeConnection a = new FakeConnection();
    private final FakeConnection b = new FakeConnection();
    private final GameHub.Session sa = hub.open(a);
    private final GameHub.Session sb = hub.open(b);

    private String createAndJoin() {
        hub.message(sa, Protocol.encodeCreate());
        String code = a.last(Protocol.WELCOME).getString("room");
        hub.message(sb, Protocol.encodeJoin(code.toLowerCase()));
        return code;
    }

    @Test
    void raumAnlegenUndBeitreten() {
        hub.message(sa, Protocol.encodeCreate());
        JsonValue welcome = a.last(Protocol.WELCOME);
        assertEquals(1, welcome.getInt("id"));
        String code = welcome.getString("room");
        assertEquals(Protocol.PHASE_WAITING, Protocol.decodeRoom(a.last(Protocol.ROOM)).phase);

        hub.message(sb, Protocol.encodeJoin(code));
        assertEquals(2, b.last(Protocol.WELCOME).getInt("id"));
        Protocol.RoomInfo info = Protocol.decodeRoom(a.last(Protocol.ROOM));
        assertEquals(Protocol.PHASE_LOBBY, info.phase);
        assertEquals(2, info.players.length);
        assertEquals(1, hub.roomCount());
    }

    @Test
    void fehlerBeimBeitreten() {
        hub.message(sa, Protocol.encodeJoin("ZZZZZ"));
        assertEquals(Protocol.ERROR_NOT_FOUND, a.last(Protocol.ERROR).getString("code"));
        hub.message(sa, "{\"t\":\"join\",\"mode\":\"join\",\"room\":\"!\"}");
        assertEquals(Protocol.ERROR_BAD_CODE, a.last(Protocol.ERROR).getString("code"));

        String code = createAndJoin();
        FakeConnection c = new FakeConnection();
        hub.message(hub.open(c), Protocol.encodeJoin(code));
        assertEquals(Protocol.ERROR_FULL, c.last(Protocol.ERROR).getString("code"));
    }

    @Test
    void levelStartenUndSpielen() {
        createAndJoin();
        hub.message(sb, Protocol.encodeStart(3));
        JsonValue snap = a.last(Protocol.SNAPSHOT);
        assertNotNull(snap);
        assertEquals(3, snap.getInt("lv"));
        assertEquals(Protocol.PHASE_PLAYING, Protocol.decodeRoom(b.last(Protocol.ROOM)).phase);

        // Figur 1 läuft 30 Ticks nach rechts
        int right = InputBits.pack((id, act) -> act == Action.RIGHT, 1);
        int[] bits = new int[Protocol.MAX_INPUTS_PER_MESSAGE];
        java.util.Arrays.fill(bits, right);
        hub.message(sa, Protocol.encodeInput(0, bits));
        hub.message(sa, Protocol.encodeInput(20, java.util.Arrays.copyOf(bits, 10)));
        Level before = CATALOG.create(3);
        for (int i = 0; i < 30; i++) {
            hub.tick();
        }
        Level seen = CATALOG.create(3);
        Snapshot.decode(b.last(Protocol.SNAPSHOT)).applyTo(seen);
        Player p1 = seen.players().get(0);
        assertTrue(p1.pos.x > before.players().get(0).pos.x + 10, "Figur 1 hat sich bewegt");
        assertEquals(before.players().get(1).pos.x, seen.players().get(1).pos.x, 0.01f);
    }

    @Test
    void zurueckZurLevelauswahlUndNeuesLevel() {
        String code = createAndJoin();
        hub.message(sa, Protocol.encodeStart(0));
        hub.message(sb, Protocol.encodeBack());
        Protocol.RoomInfo info = Protocol.decodeRoom(a.last(Protocol.ROOM));
        assertEquals(Protocol.PHASE_LOBBY, info.phase);
        assertEquals(2, info.players.length, "beide bleiben im Raum");
        assertNull(hub.room(code).level());

        hub.message(sa, Protocol.encodeStart(5));
        assertEquals(5, b.last(Protocol.SNAPSHOT).getInt("lv"));
        assertEquals(Protocol.PHASE_PLAYING, Protocol.decodeRoom(b.last(Protocol.ROOM)).phase);
    }

    @Test
    void ohneZweitenSpielerKeinStart() {
        hub.message(sa, Protocol.encodeCreate());
        hub.message(sa, Protocol.encodeStart(0));
        assertNull(a.last(Protocol.SNAPSHOT));
    }

    @Test
    void ungueltigeNachrichtenAendernNichts() {
        createAndJoin();
        String[] junk = {"", "null", "{", "{\"t\":5}", "{\"t\":\"start\",\"lv\":999}",
            "{\"t\":\"start\",\"lv\":-1}", "{\"t\":\"start\"}", "{\"t\":\"i\",\"s\":0,\"k\":[99999]}",
            "{\"t\":\"join\",\"mode\":\"create\"}", "{\"t\":\"unbekannt\"}"};
        for (String text : junk) {
            hub.message(sa, text);
        }
        assertEquals(1, hub.roomCount());
        assertNull(a.last(Protocol.SNAPSHOT));
        assertEquals(1, a.sent.stream().filter(m -> m.contains("\"welcome\"")).count());
    }

    @Test
    void verlassenUndAufraeumen() {
        String code = createAndJoin();
        hub.message(sa, Protocol.encodeStart(0));
        hub.close(sa);
        Protocol.RoomInfo info = Protocol.decodeRoom(b.last(Protocol.ROOM));
        assertEquals(Protocol.PHASE_WAITING, info.phase);
        assertEquals(1, info.players.length);
        assertNull(hub.room(code).level());

        FakeConnection c = new FakeConnection();
        hub.message(hub.open(c), Protocol.encodeJoin(code));
        assertEquals(1, c.last(Protocol.WELCOME).getInt("id"), "freie Figur 1 wird neu vergeben");

        hub.close(sb);
        hub.close(hub.open(new FakeConnection())); // nie beigetreten
        assertEquals(1, hub.roomCount());
    }

    @Test
    void leererRaumVerschwindet() {
        hub.message(sa, Protocol.encodeCreate());
        hub.close(sa);
        assertEquals(0, hub.roomCount());
    }

    @Test
    void pingBekommtPong() {
        hub.message(sa, Protocol.encodePing(1234));
        assertEquals(1234, a.last(Protocol.PONG).getInt("c"));
    }

    @Test
    void geschafftesLevelStartetDasNaechste() {
        String code = createAndJoin();
        hub.message(sa, Protocol.encodeStart(0));
        Level level = hub.room(code).level();
        // Lösung aus LevelCatalogTest, dann beide Figuren in die Tür stellen
        level.objects().get(1).pos.set(1000, 600);
        level.objects().get(1).angle = 135;
        hub.tick();
        assertTrue(level.isDoorOpen());
        for (Player p : level.players()) {
            p.pos.set(level.door().rect.x + level.door().rect.width / 2,
                level.door().rect.y + level.door().rect.height / 2);
        }
        hub.tick();
        assertEquals(1, hub.room(code).levelIndex());
        assertEquals(1, b.last(Protocol.SNAPSHOT).getInt("lv"));
    }

    @Test
    void raumcodesSindGueltigUndVerschieden() {
        for (int i = 0; i < 50; i++) {
            hub.message(hub.open(new FakeConnection()), Protocol.encodeCreate());
        }
        assertEquals(50, hub.codes().stream().distinct().count());
        for (String code : hub.codes()) {
            assertEquals(code, Protocol.cleanRoomCode(code));
        }
    }

    @Test
    void zuVieleRaeume() {
        for (int i = 0; i < GameHub.MAX_ROOMS; i++) {
            hub.message(hub.open(new FakeConnection()), Protocol.encodeCreate());
        }
        hub.message(sa, Protocol.encodeCreate());
        assertEquals(Protocol.ERROR_SERVER_FULL, a.last(Protocol.ERROR).getString("code"));
        assertEquals(GameHub.MAX_ROOMS, hub.roomCount());
    }
}
