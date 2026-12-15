package com.prismpath.net;

/**
 * WebSocket-Verbindung zum Server. Jede Plattform liefert ihre eigene
 * Umsetzung (Desktop: {@code java.net.http}, Browser: {@code WebSocket} von JS);
 * {@code core} kennt nur diese Schnittstelle.
 */
public interface NetClient {

    /** Erzeugt für jede Online-Sitzung eine neue Verbindung. */
    interface Factory {
        NetClient create();
    }

    /** Alle Aufrufe kommen auf dem Render-Thread an. */
    interface Listener {
        void onOpen();

        void onMessage(String text);

        /** Verbindung zu oder nicht zustande gekommen; danach kommt nichts mehr. */
        void onClose(String reason);
    }

    void connect(String url, Listener listener);

    /** Schickt eine Nachricht; vor {@code onOpen} oder nach dem Schließen ohne Wirkung. */
    void send(String text);

    void close();
}
