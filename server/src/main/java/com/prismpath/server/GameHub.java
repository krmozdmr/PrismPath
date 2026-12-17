package com.prismpath.server;

import com.badlogic.gdx.utils.JsonValue;
import com.prismpath.level.LevelCatalog;
import com.prismpath.net.Protocol;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Alle Räume und die Zuordnung von Verbindungen zu Räumen. Wertet die
 * Nachrichten der Clients aus ({@link Protocol}); fehlerhafte Nachrichten
 * werden still verworfen.
 *
 * <p>Kennt kein Netzwerk; {@link GameServer} ruft alles vom Spiel-Thread aus auf.
 */
final class GameHub {

    /** Obergrenze, damit niemand den Speicher mit leeren Räumen füllt. */
    static final int MAX_ROOMS = 200;

    /** Zustand einer Verbindung. */
    static final class Session {
        final Connection connection;
        Room room;
        int playerId;

        Session(Connection connection) {
            this.connection = connection;
        }
    }

    private final LevelCatalog catalog;
    private final Random random;
    private final Map<String, Room> rooms = new HashMap<>();

    GameHub(LevelCatalog catalog) {
        this(catalog, new SecureRandom());
    }

    GameHub(LevelCatalog catalog, Random random) {
        this.catalog = catalog;
        this.random = random;
    }

    Session open(Connection connection) {
        return new Session(connection);
    }

    void message(Session s, String text) {
        JsonValue msg;
        String type;
        try {
            msg = Protocol.parse(text);
            type = Protocol.type(msg);
            if (s.room == null) {
                if (Protocol.JOIN.equals(type)) {
                    join(s, msg);
                } else if (Protocol.PING.equals(type)) {
                    pong(s, msg);
                }
                return;
            }
            switch (type) {
                case Protocol.INPUT:
                    s.room.input(s.playerId, Protocol.decodeInput(msg));
                    break;
                case Protocol.START:
                    s.room.start(s.playerId, Protocol.requireInt(msg, "lv"));
                    break;
                case Protocol.RESTART:
                    s.room.restart(s.playerId);
                    break;
                case Protocol.BACK:
                    s.room.back(s.playerId);
                    break;
                case Protocol.PING:
                    pong(s, msg);
                    break;
                default:
                    break; // unbekannt oder an dieser Stelle nicht erlaubt
            }
        } catch (IllegalArgumentException e) {
            // fehlerhafte Nachricht: ignorieren
        }
    }

    void close(Session s) {
        if (s.room == null) {
            return;
        }
        Room room = s.room;
        room.leave(s.playerId);
        s.room = null;
        if (room.isEmpty()) {
            rooms.remove(room.code);
        }
    }

    /** Ein Spielschritt in allen Räumen. */
    void tick() {
        for (Room room : new ArrayList<>(rooms.values())) {
            room.tick();
        }
    }

    int roomCount() {
        return rooms.size();
    }

    Room room(String code) {
        return rooms.get(code);
    }

    private void join(Session s, JsonValue msg) {
        String mode = Protocol.requireString(msg, "mode");
        Room room;
        if (Protocol.MODE_CREATE.equals(mode)) {
            if (rooms.size() >= MAX_ROOMS) {
                s.connection.send(Protocol.encodeError(Protocol.ERROR_SERVER_FULL));
                return;
            }
            room = new Room(newCode(), catalog);
            rooms.put(room.code, room);
        } else if (Protocol.MODE_JOIN.equals(mode)) {
            String code = Protocol.cleanRoomCode(msg.getString("room", ""));
            if (code.isEmpty()) {
                s.connection.send(Protocol.encodeError(Protocol.ERROR_BAD_CODE));
                return;
            }
            room = rooms.get(code);
            if (room == null) {
                s.connection.send(Protocol.encodeError(Protocol.ERROR_NOT_FOUND));
                return;
            }
            if (room.isFull()) {
                s.connection.send(Protocol.encodeError(Protocol.ERROR_FULL));
                return;
            }
        } else {
            return;
        }
        s.room = room;
        s.playerId = room.join(s.connection);
    }

    private static void pong(Session s, JsonValue msg) {
        s.connection.send(Protocol.encodePong(Protocol.requireInt(msg, "c")));
    }

    private String newCode() {
        String alphabet = Protocol.ROOM_CODE_ALPHABET;
        String code;
        do {
            StringBuilder sb = new StringBuilder(Protocol.ROOM_CODE_LENGTH);
            for (int i = 0; i < Protocol.ROOM_CODE_LENGTH; i++) {
                sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            code = sb.toString();
        } while (rooms.containsKey(code));
        return code;
    }

    /** Für Tests: alle Codes. */
    List<String> codes() {
        return new ArrayList<>(rooms.keySet());
    }
}
