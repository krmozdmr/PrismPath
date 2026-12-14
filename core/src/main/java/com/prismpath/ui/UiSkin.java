package com.prismpath.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;

/**
 * Gemeinsames Aussehen der Menüs: Pixelschrift, Knöpfe und Fenster.
 *
 * <p>Die Pixelschrift enthält ASCII, ä, ö, ü und die türkischen
 * Sonderzeichen, aber kein ß.
 */
public final class UiSkin {

    public static final String FOLDER = "ui/";
    public static final Color TEXT = Color.valueOf("eaf8ec");
    public static final Color MUTED = Color.valueOf("a4cad2");
    public static final Color CYAN = Color.valueOf("75dcf3");
    public static final Color GREEN = Color.valueOf("99e5a5");
    public static final Color BACKGROUND = Color.valueOf("060b14");

    private UiSkin() {
    }

    public static Skin create() {
        Skin skin = new Skin();
        Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixel.setColor(Color.WHITE);
        pixel.fill();
        skin.add("white", new Texture(pixel));
        pixel.dispose();

        BitmapFont font = new BitmapFont(Gdx.files.classpath(FOLDER + "pixel-font.fnt"));
        font.getRegion().getTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        skin.add("default-font", font);
        skin.add("default", new Label.LabelStyle(font, Color.WHITE));

        TextButton.TextButtonStyle buttons = new TextButton.TextButtonStyle();
        buttons.font = font;
        buttons.fontColor = Color.WHITE;
        buttons.up = skin.newDrawable("white", Color.valueOf("283b55"));
        buttons.over = skin.newDrawable("white", Color.valueOf("3c597d"));
        buttons.down = skin.newDrawable("white", Color.valueOf("176b87"));
        buttons.focused = buttons.over;
        skin.add("default", buttons);

        NinePatchDrawable plate = plate(skin);
        TextButton.TextButtonStyle big = new TextButton.TextButtonStyle(buttons);
        big.up = plate;
        big.over = plate.tint(Color.valueOf("b2f3ff"));
        big.down = plate.tint(Color.valueOf("7196a3"));
        big.focused = big.over;
        skin.add("plate", big);
        skin.add("plate", plate, NinePatchDrawable.class);

        Window.WindowStyle windows = new Window.WindowStyle(font, Color.WHITE,
            skin.newDrawable("white", Color.valueOf("182536")));
        windows.stageBackground = skin.newDrawable("white", new Color(0f, 0f, 0f, 0.65f));
        skin.add("default", windows);
        return skin;
    }

    /** Lädt eine Grafik aus {@code ui/} mit scharfen Pixeln; der Skin gibt sie später frei. */
    public static Texture texture(Skin skin, String name) {
        String key = "texture-" + name;
        if (skin.has(key, Texture.class)) {
            return skin.get(key, Texture.class);
        }
        Texture t = new Texture(Gdx.files.classpath(FOLDER + name + ".png"));
        t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        skin.add(key, t);
        return t;
    }

    /** Die rechte Platte aus play-button.png; nur die Mitte wird gestreckt. */
    private static NinePatchDrawable plate(Skin skin) {
        TextureRegion region = new TextureRegion(texture(skin, "play-button"), 70, 0, 84, 48);
        return new NinePatchDrawable(new NinePatch(region, 10, 10, 16, 16));
    }
}
