package com.prismpath.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.TimeUtils;
import com.prismpath.light.BeamSegment;
import com.prismpath.light.LightSource;
import com.prismpath.light.Mirror;
import com.prismpath.light.Mixer;
import com.prismpath.light.Prism;
import com.prismpath.light.Target;
import com.prismpath.light.TraceResult;
import com.prismpath.model.GameObject;
import com.prismpath.model.Level;
import com.prismpath.model.Player;
import com.prismpath.model.Teleporter;
import com.prismpath.model.Wall;

/**
 * Zeichnet Level, Strahlen und Figuren in Pixel-Art. Die Reihenfolge ist:
 * Boden, Wände, Tür und Teleporter; Strahlen und Schatten; Objekte; Roboter;
 * zuletzt die Fokusringe. Ändert den Spielzustand nie.
 *
 * <p>Die Sprites sind so ausgerichtet, dass sie zur Geometrie der Objekte
 * passen: Spiegel und Prisma decken genau die Fläche ab, die Strahlen treffen.
 */
public final class LevelRenderer implements Disposable {

    private static final float TILE = 32f;
    private static final Color DOOR = Color.valueOf("e0b050");
    /** Der Boden wird abgedunkelt, damit Wände, Objekte und Strahlen davor stehen. */
    private static final Color FLOOR_TINT = new Color(0.55f, 0.57f, 0.62f, 1f);
    private static final Color SHADOW = new Color(0.02f, 0.03f, 0.05f, 0.55f);
    private static final Color PLAYER_1 = Color.valueOf("4f8cff");
    private static final Color PLAYER_2 = Color.valueOf("49d17d");
    private static final float BEAM_WIDTH = 3f;
    /** So stark wird der Fokusring beim Blinken höchstens abgedunkelt. */
    private static final float FOCUS_DIM = 0.6f;
    /** Ein Ziel, das nicht leuchtet, zeigt nur so viel seiner Farbe. */
    private static final float UNLIT = 0.35f;

    // Drehpunkt (in Pixeln von links unten) und Maßstab je Sprite; siehe objects/*.png.
    private static final float MIRROR_SCALE = Mirror.HALF_LENGTH * 2 / 30f;
    private static final float PRISM_SCALE = Prism.RADIUS * 1.5f / 22f;
    private static final float PRISM_ORIGIN_X = 11.3f;
    private static final float PRISM_ORIGIN_Y = 15.5f;
    private static final float MIXER_SCALE = 1.6f;
    private static final float MIXER_ORIGIN_X = 15f;
    private static final float MIXER_ORIGIN_Y = 16.5f;
    private static final float SOURCE_SCALE = 1.5f;
    private static final float SOURCE_ORIGIN_X = 13.5f;
    private static final float TELEPORTER_SCALE = Teleporter.RADIUS * 2 / 30f;

    private final ShapeRenderer shapes;
    private final Batch batch;
    private final LevelArt art = new LevelArt();
    private final RobotSprites robots = new RobotSprites();
    private final Color tmp = new Color();

    public LevelRenderer(ShapeRenderer shapes, Batch batch) {
        this.shapes = shapes;
        this.batch = batch;
    }

    /** Nach einem Levelwechsel aufrufen, damit die Roboter nicht weiterlaufen. */
    public void reset() {
        robots.reset();
    }

    /** Zeichnet das ganze Level; Batch und ShapeRenderer dürfen nicht gestartet sein. */
    public void render(Level level, TraceResult trace, float dt) {
        batch.begin();
        batch.setColor(FLOOR_TINT);
        tiled(art.floor, 0, 0, level.width, level.height);
        batch.setColor(Color.WHITE);
        for (Wall w : level.walls()) {
            tiled(art.wall, w.rect.x, w.rect.y, w.rect.width, w.rect.height);
        }
        if (level.door() != null && !level.isDoorOpen()) {
            drawDoor(level.door().rect);
        }
        for (GameObject o : level.objects()) {
            if (o instanceof Teleporter) {
                Teleporter t = (Teleporter) o;
                sprite(t.exit != null ? art.teleporter : art.teleporterArrival,
                    t.pos.x, t.pos.y, 16, 16, TELEPORTER_SCALE, 0);
            }
        }
        batch.end();

        Gdx.gl.glEnable(GL20.GL_BLEND);
        shapes.begin(ShapeType.Filled);
        for (GameObject o : level.objects()) {
            if (o instanceof Target && ((Target) o).lit) {
                shapes.setColor(tmp.set(LightPalette.of(((Target) o).color)).mul(1, 1, 1, 0.35f));
                shapes.circle(o.pos.x, o.pos.y, o.radius + 8f);
            }
        }
        for (BeamSegment b : trace.beams) {
            shapes.setColor(LightPalette.of(b.color));
            shapes.rectLine(b.start, b.end, BEAM_WIDTH);
        }
        for (Player p : level.players()) {
            shapes.setColor(SHADOW);
            shapes.ellipse(p.pos.x - Player.RADIUS, p.pos.y - Player.RADIUS - 6f, Player.RADIUS * 2, 12f);
            if (p.held != null) {
                shapes.setColor(tmp.set(colorOf(p)).mul(1, 1, 1, 0.6f));
                shapes.rectLine(p.pos, p.held.pos, 2f);
            }
        }
        shapes.end();

        batch.begin();
        for (GameObject o : level.objects()) {
            drawObject(o);
        }
        batch.setColor(Color.WHITE);
        robots.draw(batch, level, dt);
        batch.end();

        shapes.begin(ShapeType.Line);
        if (level.isDoorOpen()) {
            Rectangle d = level.door().rect;
            shapes.setColor(DOOR);
            shapes.rect(d.x, d.y, d.width, d.height);
        }
        for (Player p : level.players()) {
            drawFocus(level, p);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    /** Füllt ein Rechteck mit einer Kachel, am Level ausgerichtet, damit Wände nahtlos aneinanderstoßen. */
    private void tiled(Texture t, float x, float y, float w, float h) {
        batch.draw(t, x, y, w, h, x / TILE, -(y + h) / TILE, (x + w) / TILE, -y / TILE);
    }

    /** Die geschlossene Tür als Reihe quadratischer Torflügel entlang der Öffnung. */
    private void drawDoor(Rectangle d) {
        float size = Math.min(d.width, d.height);
        if (d.width >= d.height) {
            for (float x = d.x; x < d.x + d.width - 0.5f; x += size) {
                batch.draw(art.door, x, d.y, Math.min(size, d.x + d.width - x), size);
            }
        } else {
            for (float y = d.y; y < d.y + d.height - 0.5f; y += size) {
                batch.draw(art.door, d.x, y, size, Math.min(size, d.y + d.height - y));
            }
        }
    }

    private void drawObject(GameObject o) {
        batch.setColor(Color.WHITE);
        if (o instanceof Mirror) {
            sprite(art.mirror, o.pos.x, o.pos.y, 16, 16.5f, MIRROR_SCALE, o.angle);
        } else if (o instanceof Prism) {
            sprite(art.prism, o.pos.x, o.pos.y, PRISM_ORIGIN_X, PRISM_ORIGIN_Y, PRISM_SCALE, o.angle);
        } else if (o instanceof Mixer) {
            sprite(art.mixer, o.pos.x, o.pos.y, MIXER_ORIGIN_X, MIXER_ORIGIN_Y, MIXER_SCALE, o.angle);
        } else if (o instanceof Target) {
            Target t = (Target) o;
            tmp.set(LightPalette.of(t.color));
            if (!t.lit) {
                tmp.mul(UNLIT, UNLIT, UNLIT, 1f).add(0.18f, 0.2f, 0.24f, 0f);
            }
            batch.setColor(tmp);
            sprite(art.target, t.pos.x, t.pos.y, 16, 16, 1f, 0);
        } else if (o instanceof LightSource) {
            LightSource s = (LightSource) o;
            batch.setColor(LightPalette.of(s.color));
            sprite(art.source, s.pos.x, s.pos.y, SOURCE_ORIGIN_X, 16, SOURCE_SCALE, s.angle);
        }
    }

    /** Zeichnet ein 32x32-Sprite so, dass {@code (ox, oy)} auf {@code (x, y)} liegt. */
    private void sprite(TextureRegion r, float x, float y, float ox, float oy, float scale, float angle) {
        batch.draw(r, x - ox, y - oy, ox, oy, r.getRegionWidth(), r.getRegionHeight(), scale, scale, angle);
    }

    /**
     * Dünner Ring in der Farbe der Figur um das Objekt, mit dem sie gerade etwas
     * tun kann: durchgehend beim getragenen Objekt, leicht blinkend in Reichweite.
     */
    private void drawFocus(Level level, Player p) {
        GameObject o = p.focus(level);
        if (o == null) {
            return;
        }
        tmp.set(colorOf(p));
        if (o != p.held) {
            float phase = TimeUtils.millis() % 1000 / 1000f; // eine Sekunde pro Blinken
            tmp.mul(1f - FOCUS_DIM * (0.5f + 0.5f * MathUtils.sinDeg(phase * 360f)));
            tmp.a = 1f;
        }
        shapes.setColor(tmp);
        // Etwas Abstand je Figur, damit sich zwei Ringe um dasselbe Objekt nicht überdecken.
        shapes.circle(o.pos.x, o.pos.y, o.radius + 3f + 3f * p.id);
    }

    private static Color colorOf(Player p) {
        return p.id == 1 ? PLAYER_1 : PLAYER_2;
    }

    @Override
    public void dispose() {
        art.dispose();
        robots.dispose();
    }
}
