package com.prismpath.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.prismpath.input.Action;
import com.prismpath.input.KeyInput;
import com.prismpath.level.LevelCatalog;
import com.prismpath.model.Level;
import com.prismpath.net.NetClient;
import com.prismpath.net.OnlineSession;
import com.prismpath.net.Protocol;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Zwei echte {@link OnlineSession}s spielen über den echten Server. Die
 * Callbacks laufen wie im Spiel auf einem Thread (hier dem Test-Thread).
 */
class OnlineEndToEndTest {

    private static final LevelCatalog CATALOG = LevelCatalog.load();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    /** Wie der Desktop-Client, aber Callbacks landen in einer Warteschlange statt bei libGDX. */
    static final class QueuedClient implements NetClient {
        final ConcurrentLinkedQueue<Runnable> events = new ConcurrentLinkedQueue<>();
        private CompletableFuture<WebSocket> sending;
        private WebSocket socket;

        @Override
        public void connect(String url, Listener listener) {
            HTTP.newWebSocketBuilder().buildAsync(URI.create(url), new WebSocket.Listener() {
                private final StringBuilder partial = new StringBuilder();

                @Override
                public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                    partial.append(data);
                    if (last) {
                        String text = partial.toString();
                        partial.setLength(0);
                        events.add(() -> listener.onMessage(text));
                    }
                    ws.request(1);
                    return null;
                }

                @Override
                public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
                    events.add(() -> listener.onClose("closed"));
                    return null;
                }
            }).thenAccept(ws -> {
                synchronized (this) {
                    socket = ws;
                    sending = CompletableFuture.completedFuture(ws);
                }
                events.add(listener::onOpen);
            });
        }

        @Override
        public synchronized void send(String text) {
            if (sending != null) {
                sending = sending.thenCompose(ws -> ws.sendText(text, true));
            }
        }

        @Override
        public synchronized void close() {
            if (socket != null) {
                socket.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
            }
        }

        void drain() {
            Runnable r;
            while ((r = events.poll()) != null) {
                r.run();
            }
        }
    }

    private GameServer server;
    private QueuedClient ca;
    private QueuedClient cb;
    private OnlineSession a;
    private OnlineSession b;
    private long clock;

    @BeforeEach
    void start() {
        server = new GameServer(CATALOG, null);
        server.start("127.0.0.1", 0);
        String url = "ws://127.0.0.1:" + server.port() + "/ws";
        ca = new QueuedClient();
        cb = new QueuedClient();
        a = new OnlineSession(ca, url, () -> clock);
        b = new OnlineSession(cb, url, () -> clock);
    }

    @AfterEach
    void stop() {
        a.close();
        b.close();
        server.stop();
    }

    /** Ein Frame (~16 ms) für beide Clients, bis {@code done} gilt. */
    private void runUntil(BooleanSupplier done, KeyInput keysA, KeyInput keysB) throws InterruptedException {
        for (int i = 0; i < 600; i++) {
            ca.drain();
            cb.drain();
            if (done.getAsBoolean()) {
                return;
            }
            clock += 16;
            a.update(0.016f, keysA, clock);
            b.update(0.016f, keysB, clock);
            Thread.sleep(16);
        }
        fail("Bedingung nicht erreicht");
    }

    @Test
    void zweiSpielerFindenSichUndSteuernIhreFiguren() throws Exception {
        KeyInput none = (id, act) -> false;
        runUntil(() -> a.state() == OnlineSession.State.CONNECTED
            && b.state() == OnlineSession.State.CONNECTED, none, none);

        a.createRoom();
        runUntil(() -> a.room() != null, none, none);
        String code = a.room().code;
        b.joinRoom(code.toLowerCase());
        runUntil(() -> b.room() != null && Protocol.PHASE_LOBBY.equals(b.room().phase), none, none);
        assertEquals(1, a.playerId());
        assertEquals(2, b.playerId());

        b.startLevel(3);
        runUntil(() -> a.isPlaying() && b.isPlaying(), none, none);

        // A (blau) läuft nach oben, B (grün) nach links; jeder steuert nur die eigene Figur
        Level start = CATALOG.create(3);
        KeyInput up = (id, act) -> act == Action.UP;
        KeyInput left = (id, act) -> act == Action.LEFT;
        runUntil(() -> {
            Level seen = CATALOG.create(3);
            a.snapshot().applyTo(seen);
            return seen.players().get(0).pos.y > start.players().get(0).pos.y + 20
                && seen.players().get(1).pos.x < start.players().get(1).pos.x - 20;
        }, up, left);
        assertTrue(a.pingMs() >= 0, "Ping gemessen");

        // B geht: A wartet wieder
        b.close();
        runUntil(() -> Protocol.PHASE_WAITING.equals(a.room().phase), none, none);
        assertEquals(1, a.room().players.length);
    }
}
