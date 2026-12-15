package com.prismpath.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.badlogic.gdx.utils.JsonValue;
import com.prismpath.level.LevelCatalog;
import com.prismpath.net.Protocol;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Startet den echten Server auf einem freien Port und spielt über WebSocket. */
class GameServerTest {

    @TempDir
    Path web;

    private GameServer server;
    private final HttpClient http = HttpClient.newHttpClient();

    /** WebSocket-Client, der Textnachrichten in eine Warteschlange legt. */
    static final class Client implements WebSocket.Listener {
        final BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        final StringBuilder partial = new StringBuilder();
        volatile boolean closed;
        WebSocket ws;

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                inbox.add(partial.toString());
                partial.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closed = true;
            return null;
        }

        void send(String text) {
            ws.sendText(text, true).join();
        }

        /** Wartet auf die nächste Nachricht vom Typ {@code type}. */
        JsonValue await(String type) throws InterruptedException {
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < end) {
                String text = inbox.poll(100, TimeUnit.MILLISECONDS);
                if (text != null) {
                    JsonValue msg = Protocol.parse(text);
                    if (type.equals(Protocol.type(msg))) {
                        return msg;
                    }
                }
            }
            fail("keine Nachricht vom Typ " + type);
            return null;
        }
    }

    @BeforeEach
    void start() throws Exception {
        Files.writeString(web.resolve("index.html"), "<!DOCTYPE html><title>PrismPath</title>");
        server = new GameServer(LevelCatalog.load(), web);
        server.start("127.0.0.1", 0);
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private Client connect() {
        Client c = new Client();
        c.ws = http.newWebSocketBuilder()
            .buildAsync(URI.create("ws://127.0.0.1:" + server.port() + "/ws"), c)
            .join();
        return c;
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path)).build(),
            HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void zweiSpielerSpielenZusammen() throws Exception {
        Client a = connect();
        Client b = connect();
        a.send(Protocol.encodeCreate());
        String code = a.await(Protocol.WELCOME).getString("room");
        b.send(Protocol.encodeJoin(code));
        assertEquals(2, b.await(Protocol.WELCOME).getInt("id"));

        a.send(Protocol.encodeStart(2));
        JsonValue snap = b.await(Protocol.SNAPSHOT);
        assertEquals(2, snap.getInt("lv"));
        int first = b.await(Protocol.SNAPSHOT).getInt("n");
        int later = b.await(Protocol.SNAPSHOT).getInt("n");
        assertTrue(later > first, "Snapshots laufen weiter");

        a.send(Protocol.encodePing(77));
        assertEquals(77, a.await(Protocol.PONG).getInt("c"));

        a.ws.sendClose(WebSocket.NORMAL_CLOSURE, "tschüss").join();
        JsonValue room = b.await(Protocol.ROOM);
        assertEquals(Protocol.PHASE_WAITING, Protocol.decodeRoom(room).phase);
    }

    @Test
    void healthzUndWebVersion() throws Exception {
        assertEquals("ok", get("/healthz").body());
        HttpResponse<String> index = get("/");
        assertEquals(200, index.statusCode());
        assertTrue(index.body().contains("PrismPath"));
        // nichts außerhalb des Web-Ordners (Jetty antwortet mit 400 oder 404)
        Files.writeString(web.getParent().resolve("geheim.txt"), "geheim");
        for (String path : new String[] {"/../geheim.txt", "/%2e%2e/geheim.txt", "/%2e%2e%2fgeheim.txt"}) {
            HttpResponse<String> r = get(path);
            assertTrue(r.statusCode() >= 400, path + " -> " + r.statusCode());
            assertTrue(!r.body().contains("geheim"), path);
        }
    }

    @Test
    void zuGrosseNachrichtTrenntDieVerbindung() throws Exception {
        Client c = connect();
        try {
            c.ws.sendText("x".repeat(GameServer.MAX_MESSAGE_SIZE + 1), true).join();
        } catch (RuntimeException e) {
            // schon getrennt
        }
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!c.closed && !c.ws.isInputClosed() && System.nanoTime() < end) {
            Thread.sleep(50);
        }
        assertTrue(c.closed || c.ws.isInputClosed(), "Verbindung getrennt");
    }

    @Test
    void zuVieleNachrichtenTrennenDieVerbindung() throws Exception {
        Client c = connect();
        try {
            for (int i = 0; i < GameServer.MAX_MESSAGES_PER_SECOND + 50; i++) {
                c.send(Protocol.encodePing(i));
            }
        } catch (RuntimeException e) {
            // schon getrennt
        }
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!c.closed && !c.ws.isInputClosed() && System.nanoTime() < end) {
            Thread.sleep(50);
        }
        assertTrue(c.closed || c.ws.isInputClosed(), "Verbindung getrennt");
    }
}
