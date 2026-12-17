package com.prismpath.net;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

/**
 * Nachrichten zwischen Client und Server, JSON über WebSocket. Jede Nachricht
 * ist ein Objekt mit dem Typ in {@code "t"}.
 *
 * <pre>
 * Client → Server
 *   {"t":"join","mode":"create"}               neuen Raum anlegen
 *   {"t":"join","mode":"join","room":code}     Raum mit Code beitreten
 *   {"t":"start","lv":level}                   beide Figuren: Level starten oder wechseln
 *   {"t":"restart"}                            laufendes Level neu starten
 *   {"t":"back"}                               beide zurück zur Levelauswahl (Raum bleibt)
 *   {"t":"i","s":ersterTick,"k":[bits, ...]}   Eingaben aufeinanderfolgender Ticks ({@link InputBits})
 *   {"t":"ping","c":zeit}
 * Server → Client
 *   {"t":"welcome","id":figur,"room":code}
 *   {"t":"room","code":code,"phase":phase,"lv":level,"players":[ids]}   bei jeder Änderung
 *   {"t":"error","code":fehler}
 *   {"t":"snap","n":tick,"lv":level,"p":[...],"o":[...]}   siehe {@link Snapshot}
 *   {"t":"pong","c":zeit}
 * </pre>
 *
 * <p>Alles, was vom Netz kommt, wird hier geprüft; fehlerhafte Nachrichten
 * führen zu einer {@link IllegalArgumentException}.
 */
public final class Protocol {

    public static final String JOIN = "join";
    public static final String START = "start";
    public static final String RESTART = "restart";
    public static final String BACK = "back";
    public static final String INPUT = "i";
    public static final String PING = "ping";
    public static final String WELCOME = "welcome";
    public static final String ROOM = "room";
    public static final String ERROR = "error";
    public static final String SNAPSHOT = "snap";
    public static final String PONG = "pong";

    public static final String MODE_CREATE = "create";
    public static final String MODE_JOIN = "join";

    /** Nur eine Figur im Raum. */
    public static final String PHASE_WAITING = "waiting";
    /** Beide da, Figur 1 wählt das Level. */
    public static final String PHASE_LOBBY = "lobby";
    public static final String PHASE_PLAYING = "playing";

    public static final String ERROR_BAD_CODE = "bad_code";
    public static final String ERROR_NOT_FOUND = "not_found";
    public static final String ERROR_FULL = "full";
    public static final String ERROR_SERVER_FULL = "server_full";

    /** Server-Ticks pro Sekunde. */
    public static final int TICK_RATE = 60;
    /** Höchstens so viele Ticks Eingabe in einer Nachricht. */
    public static final int MAX_INPUTS_PER_MESSAGE = 20;
    /** Länge eines Raumcodes. */
    public static final int ROOM_CODE_LENGTH = 5;
    /** Zeichen in Raumcodes, ohne leicht verwechselbare wie O/0 und I/1. */
    public static final String ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private Protocol() {
    }

    /** Inhalt einer {@link #ROOM}-Nachricht. */
    public static final class RoomInfo {
        public final String code;
        public final String phase;
        public final int levelIndex;
        public final int[] players;

        public RoomInfo(String code, String phase, int levelIndex, int[] players) {
            this.code = code;
            this.phase = phase;
            this.levelIndex = levelIndex;
            this.players = players;
        }
    }

    /**
     * Großbuchstaben, nur Zeichen aus {@link #ROOM_CODE_ALPHABET}; leer, wenn
     * nichts Gültiges übrig bleibt.
     */
    public static String cleanRoomCode(String code) {
        if (code == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        String upper = code.toUpperCase(java.util.Locale.ROOT);
        for (int i = 0; i < upper.length() && sb.length() < ROOM_CODE_LENGTH; i++) {
            char c = upper.charAt(i);
            if (ROOM_CODE_ALPHABET.indexOf(c) >= 0) {
                sb.append(c);
            }
        }
        return sb.length() == ROOM_CODE_LENGTH ? sb.toString() : "";
    }

    // ------------------------------------------------------------ Client → Server

    public static String encodeCreate() {
        return "{\"t\":\"" + JOIN + "\",\"mode\":\"" + MODE_CREATE + "\"}";
    }

    public static String encodeJoin(String code) {
        return "{\"t\":\"" + JOIN + "\",\"mode\":\"" + MODE_JOIN + "\",\"room\":\""
            + cleanRoomCode(code) + "\"}";
    }

    public static String encodeStart(int levelIndex) {
        return "{\"t\":\"" + START + "\",\"lv\":" + levelIndex + "}";
    }

    public static String encodeRestart() {
        return "{\"t\":\"" + RESTART + "\"}";
    }

    public static String encodeBack() {
        return "{\"t\":\"" + BACK + "\"}";
    }

    public static String encodePing(int clientTime) {
        return "{\"t\":\"" + PING + "\",\"c\":" + clientTime + "}";
    }

    // ------------------------------------------------------------ Server → Client

    public static String encodeWelcome(int playerId, String code) {
        return "{\"t\":\"" + WELCOME + "\",\"id\":" + playerId + ",\"room\":\"" + cleanRoomCode(code) + "\"}";
    }

    public static String encodeRoom(String code, String phase, int levelIndex, int[] players) {
        StringBuilder sb = new StringBuilder(80);
        sb.append("{\"t\":\"").append(ROOM).append("\",\"code\":\"").append(cleanRoomCode(code))
            .append("\",\"phase\":\"").append(knownPhase(phase))
            .append("\",\"lv\":").append(levelIndex).append(",\"players\":");
        appendArray(sb, players);
        return sb.append('}').toString();
    }

    public static RoomInfo decodeRoom(JsonValue msg) {
        String code = cleanRoomCode(requireString(msg, "code"));
        if (code.isEmpty()) {
            throw new IllegalArgumentException("Ungültiger Raumcode");
        }
        return new RoomInfo(code, knownPhase(requireString(msg, "phase")),
            requireInt(msg, "lv"), requireIntArray(msg, "players"));
    }

    public static String encodeError(String code) {
        return "{\"t\":\"" + ERROR + "\",\"code\":\"" + knownError(code) + "\"}";
    }

    public static String encodePong(int clientTime) {
        return "{\"t\":\"" + PONG + "\",\"c\":" + clientTime + "}";
    }

    private static String knownPhase(String phase) {
        if (PHASE_WAITING.equals(phase) || PHASE_LOBBY.equals(phase) || PHASE_PLAYING.equals(phase)) {
            return phase;
        }
        throw new IllegalArgumentException("Unbekannte Phase: " + phase);
    }

    private static String knownError(String code) {
        if (ERROR_BAD_CODE.equals(code) || ERROR_NOT_FOUND.equals(code)
            || ERROR_FULL.equals(code) || ERROR_SERVER_FULL.equals(code)) {
            return code;
        }
        throw new IllegalArgumentException("Unbekannter Fehler: " + code);
    }

    /** Eingaben einer Figur für die Ticks {@code firstSeq}, {@code firstSeq + 1}, ... */
    public static final class InputBatch {
        public final int firstSeq;
        public final int[] bits;

        public InputBatch(int firstSeq, int[] bits) {
            this.firstSeq = firstSeq;
            this.bits = bits;
        }
    }

    /**
     * Zerlegt eine Nachricht.
     *
     * @throws IllegalArgumentException wenn sie kein JSON-Objekt mit Typ ist
     */
    public static JsonValue parse(String text) {
        JsonValue msg;
        try {
            msg = new JsonReader().parse(text);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Nachricht ist kein JSON", e);
        }
        if (msg == null || !msg.isObject() || !msg.has("t") || !msg.get("t").isString()) {
            throw new IllegalArgumentException("Nachricht hat keinen Typ");
        }
        return msg;
    }

    public static String type(JsonValue msg) {
        return msg.getString("t");
    }

    public static String encodeInput(int firstSeq, int[] bits) {
        StringBuilder sb = new StringBuilder(24 + 3 * bits.length);
        sb.append("{\"t\":\"").append(INPUT).append("\",\"s\":").append(firstSeq).append(",\"k\":");
        appendArray(sb, bits);
        return sb.append('}').toString();
    }

    /**
     * Liest eine Nachricht vom Typ {@link #INPUT}.
     *
     * @throws IllegalArgumentException bei falscher Länge oder ungültigen Bits
     */
    public static InputBatch decodeInput(JsonValue msg) {
        int first = requireInt(msg, "s");
        int[] bits = requireIntArray(msg, "k");
        if (first < 0 || bits.length == 0 || bits.length > MAX_INPUTS_PER_MESSAGE) {
            throw new IllegalArgumentException("Eingabe hat eine falsche Länge");
        }
        for (int b : bits) {
            if (!InputBits.isValid(b)) {
                throw new IllegalArgumentException("Ungültige Eingabe: " + b);
            }
        }
        return new InputBatch(first, bits);
    }

    static void appendArray(StringBuilder sb, int[] values) {
        sb.append('[');
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(values[i]);
        }
        sb.append(']');
    }

    /** @throws IllegalArgumentException wenn das Feld fehlt oder keine ganze Zahl ist */
    public static int requireInt(JsonValue msg, String name) {
        JsonValue v = msg.get(name);
        if (!isInt(v)) {
            throw new IllegalArgumentException("Feld " + name + " fehlt oder ist keine ganze Zahl");
        }
        return v.asInt();
    }

    /** @throws IllegalArgumentException wenn das Feld fehlt oder nicht nur ganze Zahlen enthält */
    public static int[] requireIntArray(JsonValue msg, String name) {
        JsonValue arr = msg.get(name);
        if (arr == null || !arr.isArray()) {
            throw new IllegalArgumentException("Feld " + name + " fehlt oder ist keine Liste");
        }
        int[] result = new int[arr.size];
        int i = 0;
        for (JsonValue v = arr.child; v != null; v = v.next) {
            if (!isInt(v)) {
                throw new IllegalArgumentException("Feld " + name + " enthält keine ganze Zahl");
            }
            result[i++] = v.asInt();
        }
        return result;
    }

    /** @throws IllegalArgumentException wenn das Feld fehlt oder kein Text ist */
    public static String requireString(JsonValue msg, String name) {
        JsonValue v = msg.get(name);
        if (v == null || !v.isString()) {
            throw new IllegalArgumentException("Feld " + name + " fehlt oder ist kein Text");
        }
        return v.asString();
    }

    private static boolean isInt(JsonValue v) {
        return v != null && v.isLong() && v.asLong() == (int) v.asLong();
    }
}
