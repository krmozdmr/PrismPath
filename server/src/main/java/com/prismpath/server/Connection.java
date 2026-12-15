package com.prismpath.server;

/** Verbindung zu einem Client; im Test ein Platzhalter, sonst ein WebSocket. */
public interface Connection {

    /** Schickt eine Nachricht, ohne zu blockieren. */
    void send(String message);

    /** Trennt die Verbindung. */
    void close();
}
