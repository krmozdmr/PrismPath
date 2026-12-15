package com.prismpath.net;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

/**
 * Nachrichten zwischen Client und Server, JSON über WebSocket. Jede Nachricht
 * ist ein Objekt mit dem Typ in {@code "t"}.
 *
 * <pre>
 * Client → Server
 *   {"t":"i","s":ersterTick,"k":[bits, ...]}   Eingaben aufeinanderfolgender Ticks ({@link InputBits})
 * Server → Client
 *   {"t":"snap","n":tick,"lv":level,"p":[...],"o":[...]}   siehe {@link Snapshot}
 * </pre>
 *
 * <p>Alles, was vom Netz kommt, wird hier geprüft; fehlerhafte Nachrichten
 * führen zu einer {@link IllegalArgumentException}.
 */
public final class Protocol {

    public static final String INPUT = "i";
    public static final String SNAPSHOT = "snap";

    /** Server-Ticks pro Sekunde. */
    public static final int TICK_RATE = 60;
    /** Höchstens so viele Ticks Eingabe in einer Nachricht. */
    public static final int MAX_INPUTS_PER_MESSAGE = 20;

    private Protocol() {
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

    static int requireInt(JsonValue msg, String name) {
        JsonValue v = msg.get(name);
        if (!isInt(v)) {
            throw new IllegalArgumentException("Feld " + name + " fehlt oder ist keine ganze Zahl");
        }
        return v.asInt();
    }

    static int[] requireIntArray(JsonValue msg, String name) {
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

    private static boolean isInt(JsonValue v) {
        return v != null && v.isLong() && v.asLong() == (int) v.asLong();
    }
}
