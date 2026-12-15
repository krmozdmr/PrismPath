package com.prismpath.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.prismpath.net.NetClient;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * WebSocket für den Desktop mit {@code java.net.http} aus dem JDK. Callbacks
 * landen per {@code postRunnable} auf dem Render-Thread.
 */
final class JdkNetClient implements NetClient {

    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    private volatile WebSocket socket;
    /** {@code sendText} darf erst nach dem vorigen Senden wieder aufgerufen werden. */
    private CompletableFuture<WebSocket> sending;
    private volatile boolean closed;
    private NetClient.Listener listener;

    @Override
    public void connect(String url, NetClient.Listener listener) {
        this.listener = listener;
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            finish("Ungültige Serveradresse");
            return;
        }
        HTTP.newWebSocketBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .buildAsync(uri, new Receiver())
            .whenComplete((ws, error) -> {
                if (error != null) {
                    finish("Server nicht erreichbar");
                    return;
                }
                if (closed) {
                    ws.abort();
                    return;
                }
                synchronized (this) {
                    socket = ws;
                    sending = CompletableFuture.completedFuture(ws);
                }
                Gdx.app.postRunnable(() -> {
                    if (!closed) {
                        listener.onOpen();
                    }
                });
            });
    }

    @Override
    public synchronized void send(String text) {
        if (closed || sending == null) {
            return;
        }
        sending = sending.thenCompose(ws -> ws.sendText(text, true))
            .exceptionally(error -> {
                finish("Verbindung unterbrochen");
                return socket;
            });
    }

    @Override
    public void close() {
        closed = true;
        WebSocket ws = socket;
        if (ws != null) {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye")
                .orTimeout(2, java.util.concurrent.TimeUnit.SECONDS)
                .whenComplete((w, e) -> ws.abort());
        }
    }

    private void finish(String reason) {
        if (closed) {
            return;
        }
        closed = true;
        Gdx.app.postRunnable(() -> listener.onClose(reason));
    }

    private final class Receiver implements WebSocket.Listener {
        private final StringBuilder partial = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                String text = partial.toString();
                partial.setLength(0);
                Gdx.app.postRunnable(() -> {
                    if (!closed) {
                        listener.onMessage(text);
                    }
                });
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
            finish(statusCode == 1008 ? "Vom Server getrennt" : "Verbindung beendet");
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            finish("Verbindung unterbrochen");
        }
    }
}
