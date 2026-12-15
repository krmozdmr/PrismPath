package com.prismpath.server;

import com.prismpath.level.LevelCatalog;
import com.prismpath.net.Protocol;
import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import io.javalin.websocket.WsContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.jetty.websocket.api.WriteCallback;

/**
 * HTTP- und WebSocket-Server. Liefert unter {@code /} die Web-Version des
 * Spiels aus (falls ein Ordner angegeben ist), unter {@code /ws} laufen die
 * Nachrichten aus {@link Protocol}, {@code /healthz} antwortet mit {@code ok}.
 *
 * <p>Alle Spiellogik läuft auf einem einzigen Thread ({@code game-loop});
 * die Netzwerk-Threads reichen Nachrichten nur dorthin weiter.
 */
public final class GameServer {

    /** Größte erlaubte Nachricht in Zeichen; eine volle Eingabe-Nachricht ist ~100. */
    static final int MAX_MESSAGE_SIZE = 1024;
    /** Mehr Nachrichten pro Sekunde und Verbindung gelten als Missbrauch. */
    static final int MAX_MESSAGES_PER_SECOND = 240;
    /** Ungesendete Nachrichten an einen Client, ab denen er als hängend gilt. */
    static final int MAX_PENDING_SENDS = 256;
    /** Ohne Nachricht (Clients pingen) wird die Verbindung nach dieser Zeit getrennt. */
    static final Duration IDLE_TIMEOUT = Duration.ofSeconds(30);

    private final GameHub hub;
    private final Path staticDir;
    private final ScheduledExecutorService loop = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "game-loop");
        t.setDaemon(true);
        return t;
    });
    /** Nur auf dem Spiel-Thread benutzt. */
    private final Map<String, GameHub.Session> sessions = new HashMap<>();
    private Javalin app;

    /** @param staticDir Ordner mit der Web-Version oder {@code null} */
    public GameServer(LevelCatalog catalog, Path staticDir) {
        this.hub = new GameHub(catalog);
        this.staticDir = staticDir;
    }

    public void start(String host, int port) {
        app = Javalin.create(config -> {
            config.showJavalinBanner = false;
            config.jetty.modifyWebSocketServletFactory(factory -> {
                factory.setMaxTextMessageSize(MAX_MESSAGE_SIZE);
                factory.setMaxBinaryMessageSize(MAX_MESSAGE_SIZE);
                factory.setIdleTimeout(IDLE_TIMEOUT);
            });
            if (staticDir != null && Files.isDirectory(staticDir)) {
                // echter Pfad: Jetty liefert nichts aus, was über einen Symlink
                // erreicht wird (auf dem Server ist /opt/prismpath/current einer)
                String dir = realPath(staticDir);
                config.staticFiles.add(files -> {
                    files.hostedPath = "/";
                    files.directory = dir;
                    files.location = Location.EXTERNAL;
                });
            }
        });
        app.get("/healthz", ctx -> ctx.result("ok"));
        app.ws("/ws", ws -> {
            ws.onConnect(ctx -> {
                ctx.attribute("rate", new RateLimit());
                WsConnection conn = new WsConnection(ctx);
                String id = ctx.sessionId();
                post(() -> sessions.put(id, hub.open(conn)));
            });
            ws.onMessage(ctx -> {
                RateLimit rate = ctx.attribute("rate");
                if (rate != null && !rate.allow(System.nanoTime())) {
                    ctx.closeSession(1008, "too many messages");
                    return;
                }
                String id = ctx.sessionId();
                String text = ctx.message();
                post(() -> {
                    GameHub.Session s = sessions.get(id);
                    if (s != null) {
                        hub.message(s, text);
                    }
                });
            });
            ws.onClose(ctx -> drop(ctx.sessionId()));
            ws.onError(ctx -> drop(ctx.sessionId()));
        });
        app.start(host, port);
        long period = TimeUnit.SECONDS.toNanos(1) / Protocol.TICK_RATE;
        loop.scheduleAtFixedRate(this::tick, period, period, TimeUnit.NANOSECONDS);
    }

    private static String realPath(Path dir) {
        try {
            return dir.toRealPath().toString();
        } catch (java.io.IOException e) {
            return dir.toAbsolutePath().toString();
        }
    }

    /** Tatsächlicher Port (wichtig bei Port 0 im Test). */
    public int port() {
        return app.port();
    }

    public void stop() {
        loop.shutdownNow();
        if (app != null) {
            app.stop();
        }
    }

    private void tick() {
        try {
            hub.tick();
        } catch (RuntimeException e) {
            // ein Fehler in einem Raum darf den Server nicht anhalten
            System.err.println("Fehler im Spielschritt: " + e);
            e.printStackTrace();
        }
    }

    private void drop(String id) {
        post(() -> {
            GameHub.Session s = sessions.remove(id);
            if (s != null) {
                hub.close(s);
            }
        });
    }

    private void post(Runnable task) {
        try {
            loop.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    System.err.println("Fehler bei einer Nachricht: " + e);
                    e.printStackTrace();
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            // Server fährt herunter
        }
    }

    /** Höchstens {@link #MAX_MESSAGES_PER_SECOND} Nachrichten pro Sekunde. */
    static final class RateLimit {
        private long windowStart;
        private int count;

        boolean allow(long nowNanos) {
            if (nowNanos - windowStart >= TimeUnit.SECONDS.toNanos(1)) {
                windowStart = nowNanos;
                count = 0;
            }
            return ++count <= MAX_MESSAGES_PER_SECOND;
        }
    }

    /** Sendet, ohne den Spiel-Thread zu blockieren. */
    private static final class WsConnection implements Connection {
        private final WsContext ctx;
        private final AtomicInteger pending = new AtomicInteger();

        WsConnection(WsContext ctx) {
            this.ctx = ctx;
        }

        @Override
        public void send(String message) {
            if (!ctx.session.isOpen()) {
                return;
            }
            if (pending.incrementAndGet() > MAX_PENDING_SENDS) {
                close();
                return;
            }
            ctx.session.getRemote().sendString(message, new WriteCallback() {
                @Override
                public void writeFailed(Throwable x) {
                    pending.decrementAndGet();
                }

                @Override
                public void writeSuccess() {
                    pending.decrementAndGet();
                }
            });
        }

        @Override
        public void close() {
            ctx.closeSession(1008, "client too slow");
        }
    }
}
