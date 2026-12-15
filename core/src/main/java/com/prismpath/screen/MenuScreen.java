package com.prismpath.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.prismpath.PrismPathGame;
import com.prismpath.ui.UiSkin;

/** Hauptmenü mit Titel, beiden Robotern, Spielen, Musik-Schalter und Beenden. */
public final class MenuScreen extends ScreenAdapter {

    private final PrismPathGame game;
    private final Stage stage = new Stage(new FitViewport(1280, 720));
    private final Skin skin = UiSkin.create();
    private final Button musicButton;
    private final Label musicHint;

    public MenuScreen(PrismPathGame game) {
        this.game = game;
        Ui ui = new Ui(stage, skin);
        ui.image(UiSkin.texture(skin, "background"), 0, 0, 1280, 720);
        ui.plate(0, 0, 1280, 720, new Color(0.015f, 0.035f, 0.07f, 0.45f));
        ui.plate(0, 582, 1280, 138, new Color(0.02f, 0.04f, 0.075f, 0.82f));
        ui.plate(0, 0, 1280, 94, new Color(0.02f, 0.04f, 0.075f, 0.88f));
        ui.plate(232, 226, 816, 330, new Color(0.025f, 0.055f, 0.09f, 0.92f));
        ui.plate(232, 548, 104, 4, UiSkin.CYAN);
        ui.plate(944, 548, 104, 4, UiSkin.GREEN);
        ui.plate(232, 226, 104, 4, UiSkin.CYAN);
        ui.plate(944, 226, 104, 4, UiSkin.GREEN);
        ui.label("LICHT GEMEINSAM LENKEN", 32, 620, 740, 32, 1f, Color.valueOf("88a9b8"), Align.left);
        ui.label("Prism Path", 232, 414, 816, 90, 4.4f, UiSkin.TEXT, Align.center);
        ui.label("ZWEI ROBOTER. EIN RÄTSEL.", 232, 372, 816, 30, 1.1f, UiSkin.MUTED, Align.center);
        ui.plate(564, 349, 68, 3, UiSkin.CYAN);
        ui.plate(648, 349, 68, 3, UiSkin.GREEN);
        robot("blue-robot", 520, 246, 0f);
        robot("green-robot", 664, 246, 0.5f);

        musicButton = new Button(iconStyle());
        musicButton.add(new MusicIcon(UiSkin.texture(skin, "music"))).size(40);
        musicButton.setBounds(1152, 612, 68, 68);
        musicButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                game.music().toggle();
                updateMusic();
            }
        });
        stage.addActor(musicButton);
        musicHint = ui.label("", 900, 578, 320, 25, 0.65f, UiSkin.MUTED, Align.right);
        updateMusic();

        TextButton play = new TextButton("SPIELEN", skin, "plate");
        play.getLabel().setFontScale(2f);
        play.setBounds(460, 108, 360, 108);
        play.addListener(Ui.navigate(game::showPackSelect));
        stage.addActor(play);
        if (game.hasOnline()) {
            play.setBounds(276, 108, 350, 108);
            TextButton online = new TextButton("ONLINE", skin, "plate");
            online.getLabel().setFontScale(2f);
            online.setBounds(654, 108, 350, 108);
            online.addListener(Ui.navigate(game::showOnlineLobby));
            stage.addActor(online);
        }

        TextButton quit = new TextButton("BEENDEN", skin, "plate");
        quit.getLabel().setFontScale(1.1f);
        quit.setBounds(1040, 18, 200, 58);
        quit.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                Gdx.app.exit();
            }
        });
        // im Browser lässt sich das Spiel nicht beenden, nur der Tab schließen
        quit.setVisible(Gdx.app.getType() != com.badlogic.gdx.Application.ApplicationType.WebGL);
        stage.addActor(quit);
        ui.label("KOOPERATIVES LICHTRÄTSEL FÜR ZWEI", 0, 42, 1280, 24, 0.9f,
            Color.valueOf("b1c7cd"), Align.center);
        ui.label(game.hasOnline()
            ? "SPIELEN: AN EINER TASTATUR  -  ONLINE: ÜBERS INTERNET  -  ESC: BEENDEN"
            : "SPIELEN: LEVEL WÄHLEN  -  ESC: BEENDEN", 0, 16, 1280, 22, 0.65f,
            Color.valueOf("70949e"), Align.center);

        stage.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    Gdx.app.exit();
                    return true;
                }
                return false;
            }
        });
    }

    /** Roboter von vorn, der leicht auf und ab schwebt; {@code phase} versetzt die beiden. */
    private void robot(String name, float x, float y, float phase) {
        Texture sheet = new Texture(Gdx.files.internal("characters/" + name + "/idle.png"));
        sheet.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        skin.add("robot-" + name, sheet);
        int s = sheet.getHeight();
        TextureRegion south = new TextureRegion(sheet, 6 * s, 0, s, s);
        Actor actor = new Actor() {
            private float time = phase;

            @Override
            public void act(float delta) {
                super.act(delta);
                time += delta;
            }

            @Override
            public void draw(Batch batch, float parentAlpha) {
                float bob = Math.round(2 * MathUtils.sin(time * 2.5f));
                batch.setColor(1, 1, 1, parentAlpha);
                batch.draw(south, getX(), getY() + bob, getWidth(), getHeight());
            }
        };
        actor.setBounds(x, y, 96, 96);
        actor.setTouchable(Touchable.disabled);
        stage.addActor(actor);
    }

    private Button.ButtonStyle iconStyle() {
        Pixmap pixels = new Pixmap(20, 20, Pixmap.Format.RGBA8888);
        pixels.setColor(Color.valueOf("0c1c28"));
        pixels.fillRectangle(2, 2, 16, 16);
        pixels.setColor(Color.valueOf("466b7a"));
        pixels.drawRectangle(2, 2, 16, 16);
        pixels.setColor(Color.valueOf("8fbcc8"));
        pixels.drawLine(4, 2, 15, 2);
        Texture texture = new Texture(pixels);
        pixels.dispose();
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        skin.add("icon-frame", texture);
        NinePatchDrawable frame = new NinePatchDrawable(new NinePatch(texture, 5, 5, 5, 5));
        Button.ButtonStyle style = new Button.ButtonStyle();
        style.up = frame;
        style.over = frame.tint(Color.valueOf("b2f3ff"));
        style.down = frame.tint(Color.valueOf("6f9eac"));
        style.checked = frame.tint(Color.valueOf("af7480"));
        style.checkedOver = style.over;
        return style;
    }

    private void updateMusic() {
        musicButton.setProgrammaticChangeEvents(false);
        musicButton.setChecked(!game.music().isEnabled());
        musicButton.setProgrammaticChangeEvents(true);
        musicHint.setText(game.music().isEnabled() ? "MUSIK: AN" : "MUSIK: AUS");
    }

    /** Notensymbol, im ausgeschalteten Zustand mit Pixel-Schrägstrich. */
    private final class MusicIcon extends Image {
        MusicIcon(Texture texture) {
            super(texture);
            setTouchable(Touchable.disabled);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            super.draw(batch, parentAlpha);
            if (!game.music().isEnabled()) {
                Texture white = skin.get("white", Texture.class);
                batch.setColor(Color.valueOf("f38b91"));
                for (int i = 0; i < 7; i++) {
                    batch.draw(white, getX() + 4 + i * 4, getY() + 4 + i * 4, 5, 5);
                }
            }
            batch.setColor(Color.WHITE);
        }
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
    }

    @Override
    public void render(float delta) {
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
    public void hide() {
        if (Gdx.input.getInputProcessor() == stage) {
            Gdx.input.setInputProcessor(null);
        }
    }

    @Override
    public void dispose() {
        stage.dispose();
        skin.dispose();
    }
}
