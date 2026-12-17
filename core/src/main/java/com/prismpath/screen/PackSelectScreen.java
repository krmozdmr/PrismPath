package com.prismpath.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.prismpath.PrismPathGame;
import com.prismpath.ui.UiSkin;

/** Paketauswahl: Starter (Level 1-8), Fortgeschritten (Level 9-16) und Experte (Level 17-24). */
public final class PackSelectScreen extends ScreenAdapter {

    private final Stage stage = new Stage(new FitViewport(1280, 720));
    private final Skin skin = UiSkin.create();
    private final PrismPathGame game;

    public PackSelectScreen(PrismPathGame game) {
        this.game = game;
        Ui ui = new Ui(stage, skin);
        ui.image(UiSkin.texture(skin, "background"), 0, 0, 1280, 720);
        ui.plate(0, 0, 1280, 720, new Color(0.015f, 0.035f, 0.07f, 0.70f));
        ui.plate(0, 602, 1280, 118, new Color(0.02f, 0.04f, 0.075f, 0.82f));
        ui.plate(0, 0, 1280, 68, new Color(0.02f, 0.04f, 0.075f, 0.88f));
        ui.label("Prism Path", 32, 640, 600, 34, 1.2f, UiSkin.TEXT, Align.left);
        ui.label("PAKET WÄHLEN", 0, 526, 1280, 68, 3f, UiSkin.TEXT, Align.center);

        int total = game.catalog().size();
        pack(game, 0, "STARTER (LEVEL 1-8)", 385, true);
        pack(game, 1, "FORTGESCHRITTEN (LEVEL 9-16)", 275, total > PrismPathGame.PACK_SIZE);
        pack(game, 2, "EXPERTE (LEVEL 17-24)", 165, total > PrismPathGame.PACK_SIZE * 2);

        TextButton back = new TextButton("ZURÜCK", skin, "plate");
        back.getLabel().setFontScale(1.4f);
        back.setBounds(108, 64, 220, 70);
        back.addListener(Ui.navigate(game::leaveSelection));
        stage.addActor(back);
        ui.label(game.isOnlinePick() ? "ONLINE: DAS GEWÄHLTE LEVEL STARTET FÜR BEIDE  -  ESC: ZURÜCK ZUM RAUM"
            : "ESC: HAUPTMENÜ", 0, 24, 1280, 24, 0.75f, Color.valueOf("88a9b8"), Align.center);

        stage.addListener(new InputListener() {
            private boolean done;

            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE && !done) {
                    done = true;
                    Gdx.app.postRunnable(game::leaveSelection);
                    return true;
                }
                return false;
            }
        });
    }

    private void pack(PrismPathGame game, int number, String text, float y, boolean available) {
        TextButton button = new TextButton(available ? text : text + " - BALD", skin, "plate");
        button.getLabel().setFontScale(1.45f);
        button.setBounds(340, y, 600, 86);
        if (available) {
            button.addListener(Ui.navigate(() -> game.showPack(number)));
        } else {
            button.getLabel().setColor(UiSkin.MUTED);
        }
        stage.addActor(button);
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