package com.prismpath.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.prismpath.PrismPathGame;
import com.prismpath.input.GdxKeyInput;
import com.prismpath.input.KeyInput;
import com.prismpath.level.LevelCatalog;
import com.prismpath.light.RayTracer;
import com.prismpath.light.TraceResult;
import com.prismpath.model.Level;
import com.prismpath.net.OnlineSession;
import com.prismpath.net.Protocol;
import com.prismpath.net.Snapshot;
import com.prismpath.render.LevelRenderer;
import com.prismpath.ui.UiSkin;
import java.util.Locale;

/**
 * Online-Spiel: Der Server rechnet, dieser Screen schickt nur die eigenen
 * Tasten und zeichnet den letzten {@link Snapshot}. Die Strahlen rechnet der
 * Client selbst aus den Positionen. Beide Tastenbelegungen steuern die eigene
 * Figur. R startet das Level für beide neu, Esc führt beide zur Levelauswahl.
 */
public final class OnlineGameScreen extends ScreenAdapter {

    private static final float MAX_DT = 1f / 20f;

    private final PrismPathGame game;
    private final OnlineSession session;
    private final LevelCatalog catalog;
    private final GdxKeyInput keyboard = new GdxKeyInput();
    /** Eigene Figur mit WASD/Leertaste/Q/E oder Pfeilen/M/Ö/Ç. */
    private final KeyInput keys = (id, action) -> keyboard.isDown(1, action) || keyboard.isDown(2, action);
    private final RayTracer tracer = new RayTracer();

    private final OrthographicCamera camera = new OrthographicCamera();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final SpriteBatch batch = new SpriteBatch();
    private final BitmapFont font = pixelFont();
    private final LevelRenderer renderer = new LevelRenderer(shapes, batch);
    private final FitViewport viewport = new FitViewport(1280, 720, camera);

    private int levelIndex = -1;
    private Level level;
    private int appliedTick = Integer.MIN_VALUE;
    private TraceResult trace = TraceResult.EMPTY;
    private boolean leaving;

    public OnlineGameScreen(PrismPathGame game, OnlineSession session) {
        this.game = game;
        this.session = session;
        this.catalog = game.catalog();
    }

    private static BitmapFont pixelFont() {
        BitmapFont f = new BitmapFont(Gdx.files.internal(UiSkin.FOLDER + "pixel-font.fnt"));
        f.getRegion().getTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        return f;
    }

    @Override
    public void render(float delta) {
        float dt = Math.min(delta, MAX_DT);
        if (Gdx.input.isKeyJustPressed(Keys.ESCAPE)) {
            // beide zurück zur Levelauswahl; der Raum bleibt bestehen
            session.backToLevelSelect();
        }
        if (Gdx.input.isKeyJustPressed(Keys.R)) {
            session.restartLevel();
        }
        long now = TimeUtils.millis();
        session.update(delta, keys, now);

        Protocol.RoomInfo room = session.room();
        if (session.state() == OnlineSession.State.CLOSED
            || room == null || !Protocol.PHASE_PLAYING.equals(room.phase)) {
            leave(game::showOnlineLobby); // Mitspieler weg oder Verbindung verloren
        }
        applySnapshot();

        ScreenUtils.clear(Color.BLACK);
        if (level == null) {
            return;
        }
        trace = tracer.trace(level);
        viewport.apply();
        shapes.setProjectionMatrix(camera.combined);
        batch.setProjectionMatrix(camera.combined);
        renderer.render(level, trace, dt);
        batch.begin();
        drawHud();
        batch.end();
    }

    private void applySnapshot() {
        Snapshot snap = session.snapshot();
        if (snap == null || snap.tick == appliedTick
            || snap.levelIndex < 0 || snap.levelIndex >= catalog.size()) {
            return;
        }
        if (snap.levelIndex != levelIndex || level == null) {
            levelIndex = snap.levelIndex;
            level = catalog.create(levelIndex);
            renderer.reset();
            viewport.setWorldSize(level.width, level.height);
            viewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
        }
        try {
            snap.applyTo(level);
            appliedTick = snap.tick;
        } catch (IllegalArgumentException e) {
            // passt nicht (z. B. andere Levelversion): letzten Stand weiter zeigen
        }
    }

    private void drawHud() {
        font.setColor(Color.WHITE);
        font.draw(batch, "LEVEL " + (levelIndex + 1) + "/" + catalog.size() + ": "
            + level.name.toUpperCase(Locale.ROOT), 32, level.height - 32);
        Protocol.RoomInfo room = session.room();
        String me = session.playerId() == 1 ? "BLAU" : "GRÜN";
        String ping = session.pingMs() < 0 ? "" : "   PING " + session.pingMs() + " MS";
        font.setColor(UiSkin.MUTED);
        font.draw(batch, "RAUM " + (room == null ? "-" : room.code) + "   DU: " + me + ping
            + "   WASD/PFEILE  LEERTASTE/M  Q/E  R: NEU  ESC: LEVELAUSWAHL", 32, 46);
        if (level.isSolved()) {
            font.setColor(Color.WHITE);
            font.getData().setScale(2f);
            font.draw(batch, "LEVEL GELÖST!", 0, level.height - 44, level.width, Align.center, false);
            font.getData().setScale(1f);
            boolean last = levelIndex + 1 >= catalog.size();
            font.setColor(UiSkin.CYAN);
            font.draw(batch, last && level.isFinished() ? "ALLE LEVEL GESCHAFFT!" : "BEIDE ZUR TÜR!",
                0, level.height - 96, level.width, Align.center, false);
        }
    }

    /** Screen nur einmal wechseln, und erst nach dem laufenden Frame. */
    private void leave(Runnable next) {
        if (!leaving) {
            leaving = true;
            Gdx.app.postRunnable(next);
        }
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
    }

    @Override
    public void dispose() {
        shapes.dispose();
        batch.dispose();
        font.dispose();
        renderer.dispose();
    }
}
