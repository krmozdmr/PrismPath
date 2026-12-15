package com.prismpath.lwjgl3;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.prismpath.PrismPathGame;

/**
 * Desktop-Starter über das LWJGL3-Backend von libGDX.
 *
 * <p>Den Online-Server legt die Umgebungsvariable {@code PRISMPATH_SERVER}
 * fest (z. B. {@code wss://example.org/ws}), sonst {@value #DEFAULT_SERVER}.
 */
public final class Lwjgl3Launcher {

    static final String DEFAULT_SERVER = "ws://localhost:8080/ws";

    private Lwjgl3Launcher() {
    }

    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Prism Path");
        config.setWindowedMode(1280, 720);
        config.useVsync(true);
        config.setForegroundFPS(60);
        String server = System.getenv("PRISMPATH_SERVER");
        if (server == null || server.isBlank()) {
            server = DEFAULT_SERVER;
        }
        new Lwjgl3Application(new PrismPathGame(JdkNetClient::new, server), config);
    }
}
