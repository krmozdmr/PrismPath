package com.prismpath;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Screen;
import com.prismpath.level.LevelCatalog;
import com.prismpath.net.NetClient;
import com.prismpath.net.OnlineSession;
import com.prismpath.screen.GameScreen;
import com.prismpath.screen.LevelSelectScreen;
import com.prismpath.screen.PackSelectScreen;
import com.prismpath.screen.MenuScreen;
import com.prismpath.screen.OnlineGameScreen;
import com.prismpath.screen.OnlineLobbyScreen;
import com.prismpath.ui.MenuMusic;

/** Einstiegspunkt des Spiels; wechselt zwischen Menü, Levelauswahl und Spiel. */
public class PrismPathGame extends Game {

    /** Anzahl Level pro Paket. */
    public static final int PACK_SIZE = 8;

    private final NetClient.Factory net;
    private final String serverUrl;
    private OnlineSession online;
    private int pack;
    private LevelCatalog catalog;
    private MenuMusic music;

    /** Ohne Online-Spiel. */
    public PrismPathGame() {
        this(null, null);
    }

    /**
     * @param net erzeugt WebSocket-Verbindungen für diese Plattform, {@code null}: kein Online-Spiel
     * @param serverUrl Adresse des Servers, z. B. {@code wss://example.org/ws}
     */
    public PrismPathGame(NetClient.Factory net, String serverUrl) {
        this.net = net;
        this.serverUrl = serverUrl;
    }

    @Override
    public void create() {
        catalog = LevelCatalog.load(path -> Gdx.files.internal(path).readString("UTF-8"));
        music = new MenuMusic();
        showMenu();
    }

    public LevelCatalog catalog() {
        return catalog;
    }

    public MenuMusic music() {
        return music;
    }

    public void showMenu() {
        leaveOnline();
        change(new MenuScreen(this), true);
    }

    /** {@code true}, wenn diese Plattform online spielen kann. */
    public boolean hasOnline() {
        return net != null && serverUrl != null;
    }

    /**
     * Öffnet das Online-Menü. Ohne Sitzung wird eine Verbindung aufgebaut; eine
     * getrennte bleibt bestehen, damit das Menü den Grund zeigen kann.
     */
    public void showOnlineLobby() {
        if (!hasOnline()) {
            showMenu();
            return;
        }
        if (online == null) {
            online = new OnlineSession(net.create(), serverUrl);
        }
        change(new OnlineLobbyScreen(this, online), true);
    }

    /** Neue Verbindung nach einer Trennung. */
    public void reconnectOnline() {
        leaveOnline();
        showOnlineLobby();
    }

    public void showOnlineGame() {
        if (online == null) {
            showMenu();
            return;
        }
        change(new OnlineGameScreen(this, online), false);
    }

    private void leaveOnline() {
        if (online != null) {
            online.close();
            online = null;
        }
    }

    public int pack() {
        return pack;
    }

    public void showPackSelect() {
        change(new PackSelectScreen(this), true);
    }

    public void showPack(int number) {
        pack = number;
        showLevelSelect();
    }

    public void showLevelSelect() {
        change(new LevelSelectScreen(this), true);
    }

    public void startLevel(int index) {
        pack = index / PACK_SIZE;
        change(new GameScreen(this, index), false);
    }

    private void change(Screen next, boolean menuMusic) {
        Screen previous = getScreen();
        setScreen(next);
        if (previous != null) {
            previous.dispose();
        }
        music.setWanted(menuMusic);
    }

    @Override
    public void dispose() {
        leaveOnline();
        if (getScreen() != null) {
            getScreen().hide();
            getScreen().dispose();
        }
        if (music != null) {
            music.dispose();
        }
    }
}
