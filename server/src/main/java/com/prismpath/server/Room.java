package com.prismpath.server;

import com.prismpath.input.PlayerController;
import com.prismpath.level.LevelCatalog;
import com.prismpath.light.RayTracer;
import com.prismpath.model.Level;
import com.prismpath.net.Protocol;
import com.prismpath.net.RemoteKeyInput;
import com.prismpath.net.Snapshot;
import java.util.Map;
import java.util.TreeMap;

/**
 * Ein Raum für genau zwei Spieler. Der Server rechnet das Level hier mit
 * derselben Spiellogik wie das lokale Spiel ({@link PlayerController},
 * {@link RayTracer}) und schickt den Clients regelmäßig {@link Snapshot}s.
 *
 * <p>Ablauf: {@code waiting} (ein Spieler) → {@code lobby} (beide da, ein
 * Spieler wählt ein Level) → {@code playing}. Ist ein Level geschafft (beide
 * an der offenen Tür), startet das nächste. Geht ein Spieler, wartet der Raum
 * wieder.
 *
 * <p>Nicht threadsicher: alle Aufrufe kommen vom Spiel-Thread.
 */
final class Room {

    static final int MAX_PLAYERS = 2;
    static final int SNAPSHOT_EVERY_TICKS = 2;
    static final float DT = 1f / Protocol.TICK_RATE;

    final String code;
    private final LevelCatalog catalog;
    private final Map<Integer, Connection> clients = new TreeMap<>();
    private final InputQueue[] queues = new InputQueue[MAX_PLAYERS + 1];
    private final RemoteKeyInput input = new RemoteKeyInput();
    private final RayTracer tracer = new RayTracer();
    private PlayerController controller;
    private Level level;
    private int levelIndex;
    private String phase = Protocol.PHASE_WAITING;
    private int tick;

    Room(String code, LevelCatalog catalog) {
        this.code = code;
        this.catalog = catalog;
        for (int id = 1; id <= MAX_PLAYERS; id++) {
            queues[id] = new InputQueue();
        }
    }

    boolean isFull() {
        return clients.size() >= MAX_PLAYERS;
    }

    boolean isEmpty() {
        return clients.isEmpty();
    }

    String phase() {
        return phase;
    }

    int levelIndex() {
        return levelIndex;
    }

    /** Laufendes Level oder {@code null}. */
    Level level() {
        return level;
    }

    /**
     * Nimmt einen Spieler auf.
     *
     * @return seine Figur (1 oder 2) oder -1, wenn der Raum voll ist
     */
    int join(Connection connection) {
        int id = freeId();
        if (id < 0) {
            return -1;
        }
        clients.put(id, connection);
        queues[id].reset();
        input.clear(id);
        connection.send(Protocol.encodeWelcome(id, code));
        if (Protocol.PHASE_WAITING.equals(phase) && isFull()) {
            phase = Protocol.PHASE_LOBBY;
        }
        broadcastRoom();
        return id;
    }

    void leave(int id) {
        if (clients.remove(id) == null) {
            return;
        }
        queues[id].reset();
        input.clear(id);
        phase = Protocol.PHASE_WAITING;
        level = null;
        broadcastRoom();
    }

    /** Startet ein Level; geht nur, wenn beide Spieler da sind. */
    void start(int id, int index) {
        if (!clients.containsKey(id) || !isFull() || index < 0 || index >= catalog.size()) {
            return;
        }
        load(index);
        phase = Protocol.PHASE_PLAYING;
        broadcastRoom();
        broadcastSnapshot();
    }

    /** Setzt das laufende Level auf den Anfang zurück. */
    void restart(int id) {
        if (!clients.containsKey(id) || level == null) {
            return;
        }
        load(levelIndex);
        broadcastSnapshot();
    }

    /** Beide zurück zur Levelauswahl; der Raum und beide Spieler bleiben. */
    void back(int id) {
        if (!clients.containsKey(id) || level == null) {
            return;
        }
        level = null;
        phase = isFull() ? Protocol.PHASE_LOBBY : Protocol.PHASE_WAITING;
        broadcastRoom();
    }

    void input(int id, Protocol.InputBatch batch) {
        if (clients.containsKey(id)) {
            queues[id].add(batch.firstSeq, batch.bits);
        }
    }

    /** Ein Spielschritt von {@link #DT} Sekunden. */
    void tick() {
        tick++;
        if (level == null) {
            return;
        }
        for (int id = 1; id <= MAX_PLAYERS; id++) {
            input.set(id, queues[id].next());
        }
        controller.update(level, input, DT);
        tracer.trace(level);
        if (level.isFinished() && levelIndex + 1 < catalog.size()) {
            load(levelIndex + 1);
            broadcastRoom();
            broadcastSnapshot();
        } else if (tick % SNAPSHOT_EVERY_TICKS == 0) {
            broadcastSnapshot();
        }
    }

    private void load(int index) {
        levelIndex = index;
        level = catalog.create(index);
        controller = new PlayerController();
        tracer.trace(level);
    }

    private int freeId() {
        for (int id = 1; id <= MAX_PLAYERS; id++) {
            if (!clients.containsKey(id)) {
                return id;
            }
        }
        return -1;
    }

    private void broadcastRoom() {
        int[] ids = new int[clients.size()];
        int i = 0;
        for (int id : clients.keySet()) {
            ids[i++] = id;
        }
        broadcast(Protocol.encodeRoom(code, phase, levelIndex, ids));
    }

    private void broadcastSnapshot() {
        if (level != null) {
            broadcast(Snapshot.capture(tick, levelIndex, level).encode());
        }
    }

    private void broadcast(String message) {
        for (Connection c : clients.values()) {
            c.send(message);
        }
    }
}
