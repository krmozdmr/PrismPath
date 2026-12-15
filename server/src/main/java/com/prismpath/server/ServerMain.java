package com.prismpath.server;

import com.prismpath.level.LevelCatalog;
import java.nio.file.Path;

/**
 * Startet den Spielserver. Einstellungen über Umgebungsvariablen:
 * {@code PORT} (Standard 8080), {@code HOST} (Standard 0.0.0.0) und
 * {@code STATIC_DIR} (Ordner der Web-Version, optional).
 */
public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) {
        int port = Integer.parseInt(env("PORT", "8080"));
        String host = env("HOST", "0.0.0.0");
        String dir = System.getenv("STATIC_DIR");
        GameServer server = new GameServer(LevelCatalog.load(), dir == null ? null : Path.of(dir));
        server.start(host, port);
        System.out.println("PrismPath-Server läuft auf " + host + ":" + server.port()
            + (dir == null ? " (ohne Web-Version)" : " mit Web-Version aus " + dir));
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
    }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }
}
