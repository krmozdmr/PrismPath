package com.prismpath.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.utils.JsonValue;
import com.prismpath.input.Action;
import com.prismpath.input.KeyInput;
import com.prismpath.level.LevelCatalog;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OnlineSessionTest {

    /** Merkt sich gesendete Nachrichten; der Test spielt den Server. */
    static final class FakeClient implements NetClient {
        final List<String> sent = new ArrayList<>();
        NetClient.Listener listener;
        String url;
        boolean closed;

        @Override
        public void connect(String url, NetClient.Listener listener) {
            this.url = url;
            this.listener = listener;
        }

        @Override
        public void send(String text) {
            sent.add(text);
        }

        @Override
        public void close() {
            closed = true;
        }

        List<JsonValue> sentOfType(String type) {
            List<JsonValue> result = new ArrayList<>();
            for (String s : sent) {
                JsonValue msg = Protocol.parse(s);
                if (type.equals(Protocol.type(msg))) {
                    result.add(msg);
                }
            }
            return result;
        }
    }

    private static final KeyInput NOTHING = (id, a) -> false;

    private final FakeClient client = new FakeClient();
    private long clockMs;
    private final OnlineSession session = new OnlineSession(client, "ws://test/ws", () -> clockMs);

    private void enterPlayingRoom(int myId) {
        client.listener.onOpen();
        session.createRoom();
        client.listener.onMessage(Protocol.encodeWelcome(myId, "ABCDE"));
        client.listener.onMessage(Protocol.encodeRoom("ABCDE", Protocol.PHASE_PLAYING, 0, new int[] {1, 2}));
        client.listener.onMessage(Snapshot.capture(10, 0, LevelCatalog.load().create(0)).encode());
    }

    @Test
    void ablaufBisInsSpiel() {
        assertEquals("ws://test/ws", client.url);
        assertEquals(OnlineSession.State.CONNECTING, session.state());
        session.createRoom();
        assertTrue(client.sent.isEmpty(), "vor onOpen wird nichts gesendet");

        client.listener.onOpen();
        assertEquals(OnlineSession.State.CONNECTED, session.state());
        session.createRoom();
        assertEquals(1, client.sentOfType(Protocol.JOIN).size());

        client.listener.onMessage(Protocol.encodeWelcome(2, "ABCDE"));
        assertEquals(OnlineSession.State.IN_ROOM, session.state());
        assertEquals(2, session.playerId());
        client.listener.onMessage(Protocol.encodeRoom("ABCDE", Protocol.PHASE_LOBBY, 0, new int[] {1, 2}));
        assertEquals(Protocol.PHASE_LOBBY, session.room().phase);
        assertFalse(session.isPlaying());

        session.startLevel(4);
        assertEquals(4, client.sentOfType(Protocol.START).get(0).getInt("lv"));
        client.listener.onMessage(Protocol.encodeRoom("ABCDE", Protocol.PHASE_PLAYING, 0, new int[] {1, 2}));
        assertFalse(session.isPlaying(), "erst mit Snapshot");
        client.listener.onMessage(Snapshot.capture(1, 0, LevelCatalog.load().create(0)).encode());
        assertTrue(session.isPlaying());
    }

    @Test
    void ungueltigerCodeWirdNichtGesendet() {
        client.listener.onOpen();
        session.joinRoom("ab");
        assertEquals(Protocol.ERROR_BAD_CODE, session.error());
        assertTrue(client.sentOfType(Protocol.JOIN).isEmpty());
        session.joinRoom(" abcde ");
        assertEquals("ABCDE", client.sentOfType(Protocol.JOIN).get(0).getString("room"));
        client.listener.onMessage(Protocol.encodeError(Protocol.ERROR_NOT_FOUND));
        assertEquals(Protocol.ERROR_NOT_FOUND, session.error());
    }

    @Test
    void eingabenMitSechzigProSekundeEgalWieSchnellGezeichnetWird() {
        enterPlayingRoom(2);
        KeyInput right = (id, a) -> id == 2 && a == Action.RIGHT;
        long now = 0;
        // 1 Sekunde mit 144 Bildern pro Sekunde
        for (int frame = 0; frame < 144; frame++) {
            now += 7;
            session.update(1f / 144, right, now);
        }
        int count = 0;
        int expectedSeq = 0;
        for (JsonValue msg : client.sentOfType(Protocol.INPUT)) {
            Protocol.InputBatch batch = Protocol.decodeInput(msg);
            assertEquals(expectedSeq, batch.firstSeq, "lückenlose Ticks");
            for (int bits : batch.bits) {
                assertTrue(InputBits.isDown(bits, Action.RIGHT));
            }
            expectedSeq += batch.bits.length;
            count += batch.bits.length;
        }
        assertTrue(count >= 59 && count <= 60, "etwa 60 Ticks, nicht " + count);
    }

    @Test
    void nachEinemHaengerHoechstensEineViertelsekundeNachholen() {
        enterPlayingRoom(1);
        session.update(5f, NOTHING, 100);
        int count = 0;
        for (JsonValue msg : client.sentOfType(Protocol.INPUT)) {
            count += Protocol.decodeInput(msg).bits.length;
        }
        assertTrue(count >= 14 && count <= 15, "0,25 s = 15 Ticks, nicht " + count);
    }

    @Test
    void keineEingabenAusserhalbDesSpiels() {
        client.listener.onOpen();
        session.update(1f, NOTHING, 0);
        assertTrue(client.sentOfType(Protocol.INPUT).isEmpty());
    }

    @Test
    void pingMisstDieLaufzeit() {
        client.listener.onOpen();
        session.update(0.016f, NOTHING, 1000);
        JsonValue ping = client.sentOfType(Protocol.PING).get(0);
        assertEquals(1000, ping.getInt("c"));
        clockMs = 1042;
        client.listener.onMessage(Protocol.encodePong(1000));
        assertEquals(42, session.pingMs(), "sofort beim Pong gemessen");
        session.update(0.016f, NOTHING, 1042);
        assertEquals(1, client.sentOfType(Protocol.PING).size(), "nicht öfter als alle 2 s");
        session.update(0.016f, NOTHING, 3000);
        assertEquals(2, client.sentOfType(Protocol.PING).size());
    }

    @Test
    void aeltereSnapshotsWerdenIgnoriert() {
        enterPlayingRoom(1);
        Snapshot newest = session.snapshot();
        client.listener.onMessage(Snapshot.capture(3, 0, LevelCatalog.load().create(0)).encode());
        assertEquals(newest.tick, session.snapshot().tick);
    }

    @Test
    void kaputteNachrichtenUndSchliessen() {
        client.listener.onOpen();
        client.listener.onMessage("{kaputt");
        client.listener.onMessage("{\"t\":\"welcome\"}");
        assertEquals(OnlineSession.State.CONNECTED, session.state());

        client.listener.onClose("Server nicht erreichbar");
        assertEquals(OnlineSession.State.CLOSED, session.state());
        assertEquals("Server nicht erreichbar", session.closeReason());
        client.listener.onMessage(Protocol.encodeWelcome(1, "ABCDE"));
        assertEquals(OnlineSession.State.CLOSED, session.state());
    }

    @Test
    void closeTrenntDieVerbindung() {
        client.listener.onOpen();
        session.close();
        assertTrue(client.closed);
        assertEquals(OnlineSession.State.CLOSED, session.state());
        assertNotNull(session.closeReason());
    }
}
