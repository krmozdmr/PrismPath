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
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.prismpath.PrismPathGame;
import com.prismpath.input.GdxKeyInput;
import com.prismpath.input.KeyInput;
import com.prismpath.input.PlayerController;
import com.prismpath.level.LevelCatalog;
import com.prismpath.light.RayTracer;
import com.prismpath.light.TraceResult;
import com.prismpath.model.Level;
import com.prismpath.render.LevelRenderer;
import com.prismpath.ui.UiSkin;

/**
 * Spielschleife eines Levels (Abb. 2): Eingabe, Strahlen, Levelende, Zeichnen.
 * Nach dem Lösen öffnet sich die Tür; stehen beide Figuren darin, beginnt das
 * nächste Level. R startet das Level neu, Esc öffnet das Menü (Frage 8).
 */
public final class GameScreen extends ScreenAdapter {

    /** Größter Zeitschritt, damit nach Rucklern niemand durch Wände springt. */
    private static final float MAX_DT = 1f / 20f;

    private final PrismPathGame game;
    private final LevelCatalog catalog;
    private final KeyInput input = new GdxKeyInput();
    private final PlayerController controller = new PlayerController();
    private final RayTracer tracer = new RayTracer();

    private final OrthographicCamera camera = new OrthographicCamera();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final SpriteBatch batch = new SpriteBatch();
    private final BitmapFont font = pixelFont();
    private final LevelRenderer renderer = new LevelRenderer(shapes, batch);
    private final FitViewport viewport;

    private int levelIndex;
    private Level level;
    private TraceResult trace = TraceResult.EMPTY;
    private boolean solved;

    public GameScreen(PrismPathGame game, int levelIndex) {
        this.game = game;
        this.catalog = game.catalog();
        this.viewport = new FitViewport(1280, 720, camera);
        load(levelIndex);
    }

    private void load(int index) {
        levelIndex = index;
        level = catalog.create(index);
        renderer.reset();
        solved = false;
        viewport.setWorldSize(level.width, level.height);
        viewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
    }

    /** Pixelschrift des Menüs, mit scharfen Pixeln; nur ganzzahlig skalieren. */
    private static BitmapFont pixelFont() {
        BitmapFont f = new BitmapFont(Gdx.files.classpath(UiSkin.FOLDER + "pixel-font.fnt"));
        f.getRegion().getTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        return f;
    }

    private boolean hasNextLevel() {
        return levelIndex + 1 < catalog.size();
    }

    @Override
    public void render(float delta) {
        if (Gdx.input.isKeyJustPressed(Keys.ESCAPE)) {
            Gdx.app.postRunnable(game::showMenu);
        }
        if (Gdx.input.isKeyJustPressed(Keys.R)) {
            load(levelIndex);
        }
        if (level.isFinished() && hasNextLevel()) {
            load(levelIndex + 1);
        }
        float dt = Math.min(delta, MAX_DT);

        controller.update(level, input, dt);
        trace = tracer.trace(level);
        solved = level.isSolved();

        ScreenUtils.clear(Color.BLACK);
        viewport.apply();
        shapes.setProjectionMatrix(camera.combined);
        batch.setProjectionMatrix(camera.combined);
        renderer.render(level, trace, dt);
        batch.begin();
        drawHud();
        batch.end();
    }

    /** Texte über dem Level; {@code batch} ist schon gestartet. */
    private void drawHud() {
        font.setColor(Color.WHITE);
        font.draw(batch, "LEVEL " + (levelIndex + 1) + "/" + catalog.size() + ": "
            + level.name.toUpperCase(java.util.Locale.ROOT), 32, level.height - 32);
        font.setColor(UiSkin.MUTED);
        font.draw(batch, "P1: WASD LEERTASTE Q/E   P2: PFEILE M Ö/Ç   SHIFT: FEIN   R: NEU   ESC: MENÜ",
            32, 46);
        if (solved) {
            font.setColor(Color.WHITE);
            font.getData().setScale(2f);
            font.draw(batch, "LEVEL GELÖST!", 0, level.height - 44, level.width, Align.center, false);
            font.getData().setScale(1f);
            String next = !hasNextLevel() && level.isFinished()
                ? "ALLE LEVEL GESCHAFFT!" : "BEIDE ZUR TÜR!";
            font.setColor(UiSkin.CYAN);
            font.draw(batch, next, 0, level.height - 96, level.width, Align.center, false);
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
