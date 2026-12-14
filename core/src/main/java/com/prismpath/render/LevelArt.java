package com.prismpath.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

/**
 * Lädt die Pixel-Art des Levels: Boden- und Wandkacheln aus {@code tiles/}
 * und die Objekt-Sprites aus {@code objects/}. Alle Bilder sind 32x32 und
 * werden mit scharfen Pixeln gezeichnet.
 */
public final class LevelArt implements Disposable {

    private final Array<Texture> textures = new Array<>();

    public final Texture floor = tile("tiles/floor.png");
    public final Texture wall = tile("tiles/wall.png");
    public final TextureRegion door = sprite("objects/door.png");
    public final TextureRegion mirror = sprite("objects/mirror.png");
    public final TextureRegion prism = sprite("objects/prism.png");
    public final TextureRegion mixer = sprite("objects/mixer.png");
    public final TextureRegion target = sprite("objects/target.png");
    public final TextureRegion source = sprite("objects/source.png");
    public final TextureRegion teleporter = sprite("objects/teleporter.png");
    public final TextureRegion teleporterArrival = sprite("objects/teleporter-arrival.png");

    /** Kachel, die sich über beliebig große Flächen wiederholt. */
    private Texture tile(String path) {
        Texture t = load(path);
        t.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        return t;
    }

    private TextureRegion sprite(String path) {
        return new TextureRegion(load(path));
    }

    private Texture load(String path) {
        Texture t = new Texture(Gdx.files.classpath(path));
        t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        textures.add(t);
        return t;
    }

    @Override
    public void dispose() {
        for (Texture t : textures) {
            t.dispose();
        }
        textures.clear();
    }
}
