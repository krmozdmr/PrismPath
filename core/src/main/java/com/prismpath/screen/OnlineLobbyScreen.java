package com.prismpath.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.prismpath.PrismPathGame;
import com.prismpath.level.LevelCatalog;
import com.prismpath.net.OnlineSession;
import com.prismpath.net.Protocol;
import com.prismpath.ui.UiSkin;
import java.util.Locale;

/**
 * Online-Menü: Raum erstellen oder mit Code beitreten, auf den Mitspieler
 * warten, Level wählen. Sobald der Server das Level startet, geht es in den
 * {@link OnlineGameScreen}. Den Code tippt man einfach ein; Enter tritt bei.
 */
public final class OnlineLobbyScreen extends ScreenAdapter {

    private static final KeyInputNone NO_KEYS = new KeyInputNone();

    private final PrismPathGame game;
    private final OnlineSession session;
    private final LevelCatalog catalog;
    private final Stage stage = new Stage(new FitViewport(1280, 720));
    private final Skin skin = UiSkin.create();

    private final Label status;
    private final Label error;
    private final Label codeLabel;
    private final Label levelLabel;
    private final TextButton create;
    private final TextButton join;
    private final TextButton previous;
    private final TextButton next;
    private final TextButton start;
    private final TextButton retry;

    private final StringBuilder typed = new StringBuilder();
    private int levelChoice;
    private boolean leaving;

    public OnlineLobbyScreen(PrismPathGame game, OnlineSession session) {
        this.game = game;
        this.session = session;
        this.catalog = game.catalog();
        Ui ui = new Ui(stage, skin);
        ui.image(UiSkin.texture(skin, "background"), 0, 0, 1280, 720);
        ui.plate(0, 0, 1280, 720, new Color(0.015f, 0.035f, 0.07f, 0.55f));
        ui.plate(232, 150, 816, 450, new Color(0.025f, 0.055f, 0.09f, 0.92f));
        ui.plate(232, 592, 104, 4, UiSkin.CYAN);
        ui.plate(944, 592, 104, 4, UiSkin.GREEN);
        ui.label("ONLINE SPIELEN", 232, 520, 816, 60, 2.4f, UiSkin.TEXT, Align.center);
        status = ui.label("", 232, 460, 816, 40, 1.1f, UiSkin.MUTED, Align.center);
        codeLabel = ui.label("", 232, 380, 816, 70, 2.6f, UiSkin.CYAN, Align.center);
        levelLabel = ui.label("", 366, 290, 548, 50, 1.1f, UiSkin.TEXT, Align.center);
        error = ui.label("", 232, 160, 816, 30, 0.9f, Color.valueOf("f38b91"), Align.center);

        create = button("RAUM ERSTELLEN", 300, 220, 320, 70, session::createRoom);
        join = button("BEITRETEN", 660, 220, 320, 70, this::joinTyped);
        // die Pixelschrift hat keine Pfeile, kein < > + und kein _
        previous = button("VORIGES", 238, 290, 120, 50, () -> chooseLevel(-1));
        next = button("NÄCHSTES", 922, 290, 120, 50, () -> chooseLevel(1));
        previous.getLabel().setFontScale(0.8f);
        next.getLabel().setFontScale(0.8f);
        start = button("STARTEN", 480, 210, 320, 70, () -> session.startLevel(levelChoice));
        retry = button("NEU VERBINDEN", 480, 210, 320, 70, null);
        retry.addListener(Ui.navigate(game::reconnectOnline));

        TextButton back = new TextButton("ZURÜCK", skin, "plate");
        back.getLabel().setFontScale(1.1f);
        back.setBounds(40, 18, 200, 58);
        back.addListener(Ui.navigate(game::showMenu));
        stage.addActor(back);
        ui.label("ESC: ZURÜCK", 0, 16, 1280, 22, 0.65f, Color.valueOf("70949e"), Align.center);

        stage.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    leave(game::showMenu);
                    return true;
                }
                if (keycode == Input.Keys.BACKSPACE && typed.length() > 0) {
                    typed.setLength(typed.length() - 1);
                    return true;
                }
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) {
                    if (session.state() == OnlineSession.State.CONNECTED) {
                        joinTyped();
                    } else if (start.isVisible()) {
                        session.startLevel(levelChoice);
                    }
                    return true;
                }
                if (start.isVisible() && (keycode == Input.Keys.LEFT || keycode == Input.Keys.RIGHT)) {
                    chooseLevel(keycode == Input.Keys.LEFT ? -1 : 1);
                    return true;
                }
                return false;
            }

            @Override
            public boolean keyTyped(InputEvent event, char character) {
                if (session.state() != OnlineSession.State.CONNECTED) {
                    return false;
                }
                char c = Character.toUpperCase(character);
                if (Protocol.ROOM_CODE_ALPHABET.indexOf(c) >= 0 && typed.length() < Protocol.ROOM_CODE_LENGTH) {
                    typed.append(c);
                    return true;
                }
                return false;
            }
        });
        refresh();
    }

    private TextButton button(String text, float x, float y, float w, float h, Runnable action) {
        TextButton b = new TextButton(text, skin, "plate");
        b.getLabel().setFontScale(1.3f);
        b.setBounds(x, y, w, h);
        if (action != null) {
            b.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, Actor actor) {
                    action.run();
                }
            });
        }
        stage.addActor(b);
        return b;
    }

    private void joinTyped() {
        session.joinRoom(typed.toString());
    }

    private void chooseLevel(int step) {
        levelChoice = (levelChoice + step + catalog.size()) % catalog.size();
    }

    /** Zeigt nur, was im aktuellen Zustand passt. */
    private void refresh() {
        OnlineSession.State state = session.state();
        Protocol.RoomInfo room = session.room();
        boolean connected = state == OnlineSession.State.CONNECTED;
        boolean inRoom = state == OnlineSession.State.IN_ROOM && room != null;
        boolean lobby = inRoom && !Protocol.PHASE_WAITING.equals(room.phase);
        boolean closed = state == OnlineSession.State.CLOSED;

        create.setVisible(connected);
        join.setVisible(connected);
        previous.setVisible(lobby);
        next.setVisible(lobby);
        start.setVisible(lobby);
        levelLabel.setVisible(lobby);
        retry.setVisible(closed);

        if (state == OnlineSession.State.CONNECTING) {
            status.setText("VERBINDE MIT DEM SERVER ...");
            codeLabel.setText("");
        } else if (connected) {
            status.setText("CODE EINTIPPEN UND BEITRETEN - ODER NEUEN RAUM ERSTELLEN");
            StringBuilder shown = new StringBuilder(typed);
            while (shown.length() < Protocol.ROOM_CODE_LENGTH) {
                shown.append('-');
            }
            codeLabel.setText(shown.toString());
        } else if (inRoom) {
            String me = session.playerId() == 1 ? "BLAU" : "GRÜN";
            codeLabel.setText("RAUM " + room.code);
            status.setText(lobby
                ? "BEIDE DA! DU SPIELST " + me + ". LEVEL WÄHLEN UND STARTEN."
                : "DU SPIELST " + me + ". WARTE AUF MITSPIELER - SCHICK IHM DEN CODE.");
            levelLabel.setText("LEVEL " + (levelChoice + 1) + "/" + catalog.size() + ": "
                + catalog.name(levelChoice).toUpperCase(Locale.ROOT));
        } else if (state == OnlineSession.State.IN_ROOM) {
            status.setText("BETRETE RAUM ...");
        } else {
            codeLabel.setText("");
            String reason = session.closeReason().isEmpty() ? "VERBINDUNG BEENDET"
                : session.closeReason().toUpperCase(Locale.ROOT);
            status.setText(reason);
        }
        error.setText(errorText(session.error()));
    }

    private static String errorText(String code) {
        switch (code) {
            case Protocol.ERROR_BAD_CODE:
                return "DER CODE HAT " + Protocol.ROOM_CODE_LENGTH + " ZEICHEN";
            case Protocol.ERROR_NOT_FOUND:
                return "KEIN RAUM MIT DIESEM CODE";
            case Protocol.ERROR_FULL:
                return "DER RAUM IST SCHON VOLL";
            case Protocol.ERROR_SERVER_FULL:
                return "DER SERVER IST VOLL - SPÄTER NOCHMAL";
            default:
                return "";
        }
    }

    private void leave(Runnable target) {
        if (!leaving) {
            leaving = true;
            Gdx.app.postRunnable(target);
        }
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
        Protocol.RoomInfo room = session.room();
        if (room != null && room.levelIndex >= 0 && room.levelIndex < catalog.size()) {
            levelChoice = room.levelIndex;
        }
    }

    @Override
    public void render(float delta) {
        session.update(delta, NO_KEYS, TimeUtils.millis());
        if (session.isPlaying()) {
            leave(game::showOnlineGame);
        }
        refresh();
        ScreenUtils.clear(UiSkin.BACKGROUND);
        stage.getViewport().apply();
        stage.act(Math.min(delta, 1f / 30f));
        stage.draw();
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    @Override
    public void dispose() {
        stage.dispose();
        skin.dispose();
    }

    /** Im Menü drückt die eigene Figur nichts. */
    private static final class KeyInputNone implements com.prismpath.input.KeyInput {
        @Override
        public boolean isDown(int playerId, com.prismpath.input.Action action) {
            return false;
        }
    }
}
