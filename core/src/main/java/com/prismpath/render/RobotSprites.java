package com.prismpath.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.prismpath.model.Level;
import com.prismpath.model.Player;
import java.util.HashMap;
import java.util.Map;

/**
 * Zeichnet die Figuren als Roboter: Figur 1 blau, Figur 2 grün. Die Bilder
 * liegen unter {@code characters/<farbe>-robot/}; welches Bild gezeigt wird,
 * entscheidet {@link RobotPose}. Ändert den Spielzustand nie.
 */
public final class RobotSprites implements Disposable {

    /** Der Roboter steht etwas über dem Mittelpunkt, die Füße am unteren Rand der Figur. */
    private static final float OFFSET_Y = 6f;

    private static final class Sheet {
        final Texture idle;
        final Texture walk;
        final TextureRegion[] idleFrames = new TextureRegion[8];
        final TextureRegion[][] walkFrames = new TextureRegion[4][RobotPose.WALK_FRAMES];

        Sheet(String folder) {
            idle = new Texture(Gdx.files.classpath(folder + "/idle.png"));
            walk = new Texture(Gdx.files.classpath(folder + "/walk.png"));
            int s = idle.getHeight();
            for (int i = 0; i < 8; i++) {
                idleFrames[i] = new TextureRegion(idle, i * s, 0, s, s);
            }
            int w = walk.getHeight() / 4;
            for (int row = 0; row < 4; row++) {
                for (int f = 0; f < RobotPose.WALK_FRAMES; f++) {
                    walkFrames[row][f] = new TextureRegion(walk, f * w, row * w, w, w);
                }
            }
        }
    }

    private final Sheet blue = new Sheet("characters/blue-robot");
    private final Sheet green = new Sheet("characters/green-robot");
    private final Map<Integer, RobotPose> poses = new HashMap<>();

    /** Setzt die Laufzustände zurück, z. B. nach einem Levelwechsel. */
    public void reset() {
        poses.clear();
    }

    /** Zeichnet alle Figuren; {@code batch} muss schon gestartet sein. */
    public void draw(Batch batch, Level level, float dt) {
        for (Player p : level.players()) {
            RobotPose pose = poses.computeIfAbsent(p.id, id -> new RobotPose());
            pose.update(p.pos, dt);
            Sheet sheet = p.id == 1 ? blue : green;
            TextureRegion frame = pose.isWalking()
                ? sheet.walkFrames[RobotPose.walkRow(p.facing)][pose.walkFrame()]
                : sheet.idleFrames[RobotPose.idleIndex(p.facing)];
            float w = frame.getRegionWidth();
            float h = frame.getRegionHeight();
            batch.draw(frame, Math.round(p.pos.x - w / 2), Math.round(p.pos.y + OFFSET_Y - h / 2));
        }
    }

    @Override
    public void dispose() {
        blue.idle.dispose();
        blue.walk.dispose();
        green.idle.dispose();
        green.walk.dispose();
    }
}
