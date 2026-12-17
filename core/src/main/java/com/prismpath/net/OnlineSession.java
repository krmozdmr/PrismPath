package com.prismpath.net;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.TimeUtils;
import com.prismpath.input.KeyInput;

/**
 * Client-Seite des Online-Spiels: Verbindung, Raum, eigene Figur, letzter
 * {@link Snapshot}. Die Screens lesen nur den Zustand und rufen jeden Frame
 * {@link #update} auf.
 *
 * <p>Eingaben gehen mit genau {@value Protocol#TICK_RATE} pro Sekunde raus,
 * egal wie schnell der Bildschirm zeichnet; der Server verarbeitet eine pro
 * Tick. Alle {@value #PING_INTERVAL_MS} ms misst ein Ping die Laufzeit.
 */
public final class OnlineSession implements NetClient.Listener {

    public enum State {
        /** Verbindung wird aufgebaut. */
        CONNECTING,
        /** Verbunden, aber noch in keinem Raum. */
        CONNECTED,
        /** In einem Raum; Details in {@link #room()}. */
        IN_ROOM,
        /** Verbindung beendet; Grund in {@link #closeReason()}. */
        CLOSED
    }

    static final int PING_INTERVAL_MS = 2000;
    static final float STEP = 1f / Protocol.TICK_RATE;
    /** Höchstens so viel Zeit wird nach einem Hänger nachgeholt. */
    static final float MAX_BACKLOG = 0.25f;

    /** Uhr in Millisekunden; im Test steuerbar. */
    public interface Clock {
        long millis();
    }

    private final NetClient client;
    private final Clock clock;
    private State state = State.CONNECTING;
    private String closeReason = "";
    private String error = "";
    private int playerId;
    private Protocol.RoomInfo room;
    private Snapshot snapshot;
    private int pingMs = -1;
    private int seq;
    private float accumulator;
    private final int[] pending = new int[Protocol.MAX_INPUTS_PER_MESSAGE];
    private int pendingCount;
    /** Lange her, aber ohne Überlauf bei {@code now - lastPingAt}. */
    private long lastPingAt = Long.MIN_VALUE / 2;

    public OnlineSession(NetClient client, String url) {
        this(client, url, TimeUtils::millis);
    }

    public OnlineSession(NetClient client, String url, Clock clock) {
        this.client = client;
        this.clock = clock;
        client.connect(url, this);
    }

    public State state() {
        return state;
    }

    /** Figur 1 (blau) oder 2 (grün); 0 vor dem Beitreten. */
    public int playerId() {
        return playerId;
    }

    /** Aktueller Raum oder {@code null}. */
    public Protocol.RoomInfo room() {
        return room;
    }

    /** Letzter Snapshot oder {@code null}. */
    public Snapshot snapshot() {
        return snapshot;
    }

    /** Laufzeit hin und zurück in ms, -1 solange unbekannt. */
    public int pingMs() {
        return pingMs;
    }

    /** Letzter Fehler vom Server ({@code Protocol.ERROR_*}) oder leer. */
    public String error() {
        return error;
    }

    public String closeReason() {
        return closeReason;
    }

    public boolean isPlaying() {
        return room != null && Protocol.PHASE_PLAYING.equals(room.phase) && snapshot != null
            && snapshot.levelIndex == room.levelIndex;
    }

    public void createRoom() {
        if (state == State.CONNECTED) {
            error = "";
            client.send(Protocol.encodeCreate());
        }
    }

    public void joinRoom(String code) {
        if (state != State.CONNECTED) {
            return;
        }
        if (Protocol.cleanRoomCode(code).isEmpty()) {
            error = Protocol.ERROR_BAD_CODE;
            return;
        }
        error = "";
        client.send(Protocol.encodeJoin(code));
    }

    public void startLevel(int index) {
        if (state == State.IN_ROOM) {
            client.send(Protocol.encodeStart(index));
        }
    }

    public void restartLevel() {
        if (state == State.IN_ROOM) {
            client.send(Protocol.encodeRestart());
        }
    }

    /** Beide Spieler zurück zur Levelauswahl; der Raum bleibt bestehen. */
    public void backToLevelSelect() {
        if (state == State.IN_ROOM) {
            client.send(Protocol.encodeBack());
        }
    }

    /**
     * Pro Frame aufrufen: sammelt die eigenen Eingaben im Tick-Takt und
     * schickt sie gebündelt, dazu ab und zu einen Ping.
     *
     * @param keys lokale Tasten; gelesen wird die eigene Figur ({@link #playerId()})
     * @param nowMs dieselbe Uhr wie {@link Clock}, z. B. {@code TimeUtils.millis()}
     */
    public void update(float dt, KeyInput keys, long nowMs) {
        if (state == State.CLOSED || state == State.CONNECTING) {
            return;
        }
        int now = (int) (nowMs & Integer.MAX_VALUE);
        if (nowMs - lastPingAt >= PING_INTERVAL_MS) {
            lastPingAt = nowMs;
            client.send(Protocol.encodePing(now));
        }
        if (!isPlaying()) {
            accumulator = 0;
            return;
        }
        accumulator = Math.min(accumulator + dt, MAX_BACKLOG);
        int bits = InputBits.pack(keys, playerId);
        while (accumulator >= STEP) {
            accumulator -= STEP;
            if (pendingCount == pending.length) {
                flush();
            }
            pending[pendingCount++] = bits;
        }
        flush();
    }

    /** Verbindung beenden, z. B. beim Verlassen des Online-Menüs. */
    public void close() {
        if (state != State.CLOSED) {
            state = State.CLOSED;
            closeReason = "";
            client.close();
        }
    }

    private void flush() {
        if (pendingCount == 0) {
            return;
        }
        int[] bits = new int[pendingCount];
        System.arraycopy(pending, 0, bits, 0, pendingCount);
        client.send(Protocol.encodeInput(seq, bits));
        seq += pendingCount;
        pendingCount = 0;
    }

    @Override
    public void onOpen() {
        if (state == State.CONNECTING) {
            state = State.CONNECTED;
        }
    }

    @Override
    public void onMessage(String text) {
        if (state == State.CLOSED) {
            return;
        }
        try {
            JsonValue msg = Protocol.parse(text);
            switch (Protocol.type(msg)) {
                case Protocol.WELCOME:
                    playerId = Protocol.requireInt(msg, "id");
                    state = State.IN_ROOM;
                    error = "";
                    break;
                case Protocol.ROOM:
                    room = Protocol.decodeRoom(msg);
                    break;
                case Protocol.ERROR:
                    error = Protocol.requireString(msg, "code");
                    break;
                case Protocol.SNAPSHOT:
                    Snapshot s = Snapshot.decode(msg);
                    if (snapshot == null || s.tick >= snapshot.tick) {
                        snapshot = s;
                    }
                    break;
                case Protocol.PONG:
                    // gleich beim Eintreffen messen, nicht erst im nächsten Frame
                    int rtt = (int) (clock.millis() & Integer.MAX_VALUE) - Protocol.requireInt(msg, "c");
                    if (rtt >= 0 && rtt < 60_000) {
                        pingMs = rtt;
                    }
                    break;
                default:
                    break;
            }
        } catch (IllegalArgumentException e) {
            // fehlerhafte Nachricht vom Server: ignorieren
        }
    }

    @Override
    public void onClose(String reason) {
        if (state != State.CLOSED) {
            state = State.CLOSED;
            closeReason = reason == null ? "" : reason;
        }
    }
}
