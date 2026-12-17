package com.prismpath.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.prismpath.PrismPathGame;
import com.prismpath.level.LevelCatalog;
import com.prismpath.ui.UiSkin;
import java.util.Locale;

/**
 * Levelauswahl: eine Karte pro Level aus {@code levels/index.json} mit
 * Nummer, Name und Vorschau des Ausgangszustands. Bis zu vier pro Reihe.
 */
public final class LevelSelectScreen extends ScreenAdapter {

    private static final String[] ACCENTS = {"75dcf3", "99e5a5", "edc17b", "c2a8ef"};
    private static final int PER_ROW = 4;
    private static final float CARD_W = 248;
    private static final float GAP = 24;

    private final Stage stage = new Stage(new FitViewport(1280, 720));
    private final Skin skin = UiSkin.create();
    private final PrismPathGame game;

    public LevelSelectScreen(PrismPathGame game) {
        this.game = game;
        Ui ui = new Ui(stage, skin);
        ui.image(UiSkin.texture(skin, "background"), 0, 0, 1280, 720);
        ui.plate(0, 0, 1280, 720, new Color(0.015f, 0.035f, 0.07f, 0.70f));
        ui.plate(0, 602, 1280, 118, new Color(0.02f, 0.04f, 0.075f, 0.82f));
        ui.plate(0, 0, 1280, 68, new Color(0.02f, 0.04f, 0.075f, 0.88f));
        ui.label("Prism Path", 32, 640, 600, 34, 1.2f, UiSkin.TEXT, Align.left);
        ui.label("LEVEL", 908, 640, 340, 30, 0.85f, Color.valueOf("88a9b8"), Align.right);
        String packTitle = game.pack() == 0 ? "STARTER"
            : game.pack() == 1 ? "FORTGESCHRITTEN"
            : "EXPERTE";
        ui.label(packTitle, 300, 627, 680, 60, 2.2f, UiSkin.TEXT, Align.center);
        ui.label("GEMEINSAM LÖSEN. DAS LICHT INS ZIEL BRINGEN.", 300, 604, 680, 26, 0.85f,
            UiSkin.MUTED, Align.center);

        LevelCatalog catalog = game.catalog();
        NinePatchDrawable frame = skin.get("plate", NinePatchDrawable.class);
        Texture white = skin.get("white", Texture.class);
        int first = game.pack() * PrismPathGame.PACK_SIZE;
        int count = Math.min(PrismPathGame.PACK_SIZE, catalog.size() - first);
        int rows = (count + PER_ROW - 1) / PER_ROW;
        float cardH = rows > 1 ? 200 : 278;
        for (int i = 0; i < count; i++) {
            int row = i / PER_ROW;
            int inRow = Math.min(PER_ROW, count - row * PER_ROW);
            float x = (1280 - inRow * CARD_W - (inRow - 1) * GAP) / 2f + (i % PER_ROW) * (CARD_W + GAP);
            float y = 192 + (rows - 1 - row) * (cardH + 16) - (rows > 1 ? 40 : 0);
            Color accent = Color.valueOf(ACCENTS[i % ACCENTS.length]);

            Button.ButtonStyle style = new Button.ButtonStyle();
            style.up = frame.tint(Color.valueOf("aac3ce"));
            style.over = frame.tint(accent);
            style.down = frame.tint(Color.valueOf("62868e"));
            Button card = new Button(style);
            card.setBounds(x, y, CARD_W, cardH);
            card.pad(18, 16, 18, 16);
            final int index = first + i;
            card.addListener(Ui.navigate(() -> game.startLevel(index)));

            Label number = new Label(Integer.toString(index + 1), skin);
            number.setColor(accent);
            number.setFontScale(2.4f);
            number.setTouchable(Touchable.disabled);
            Label name = new Label(catalog.name(index).toUpperCase(Locale.ROOT), skin);
            name.setColor(Color.valueOf("d9e8e9"));
            name.setFontScale(0.85f);
            name.setAlignment(Align.right);
            name.setEllipsis(true);
            name.setTouchable(Touchable.disabled);
            card.add(number).width(48).left();
            card.add(name).growX().right().row();
            card.add(new LevelPreview(catalog.create(index), white)).colspan(2)
                .size(CARD_W - 32, cardH - 120).padTop(8).padBottom(10).row();
            Label enter = new Label("STARTEN", skin);
            enter.setFontScale(0.85f);
            enter.setColor(accent);
            enter.setTouchable(Touchable.disabled);
            card.add(enter).colspan(2);
            stage.addActor(card);
        }

        TextButton back = new TextButton("ZURÜCK", skin, "plate");
        back.getLabel().setFontScale(1.4f);
        back.setBounds(108, 94, 220, 70);
        back.addListener(Ui.navigate(game::showPackSelect));
        stage.addActor(back);
        ui.label("LEVEL ANKLICKEN ZUM STARTEN", 380, 112, 792, 28, 0.85f, UiSkin.MUTED, Align.right);
        ui.label("ESC: PAKETAUSWAHL", 0, 24, 1280, 24, 0.75f, Color.valueOf("88a9b8"), Align.center);

        stage.addListener(new InputListener() {
            private boolean done;

            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE && !done) {
                    done = true;
                    Gdx.app.postRunnable(game::showPackSelect);
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
    }

    @Override
    public void render(float delta) {
        game.updateOnlinePick(delta);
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
