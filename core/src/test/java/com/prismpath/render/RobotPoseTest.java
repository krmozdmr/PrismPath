package com.prismpath.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Vector2;
import com.prismpath.model.Player;
import org.junit.jupiter.api.Test;

class RobotPoseTest {

    @Test
    void standbildFolgtDerBlickrichtung() {
        assertEquals(0, RobotPose.idleIndex(0));
        assertEquals(1, RobotPose.idleIndex(45));
        assertEquals(2, RobotPose.idleIndex(90));
        assertEquals(4, RobotPose.idleIndex(180));
        assertEquals(6, RobotPose.idleIndex(270));
        assertEquals(7, RobotPose.idleIndex(315));
        assertEquals(0, RobotPose.idleIndex(350), "knapp unter 360° ist wieder Ost");
        assertEquals(6, RobotPose.idleIndex(-90));
    }

    @Test
    void laufzeileNimmtDieNaechsteHauptrichtung() {
        assertEquals(0, RobotPose.walkRow(0));
        assertEquals(1, RobotPose.walkRow(90));
        assertEquals(2, RobotPose.walkRow(180));
        assertEquals(3, RobotPose.walkRow(270));
        assertEquals(0, RobotPose.walkRow(30));
        assertEquals(1, RobotPose.walkRow(60));
        assertEquals(0, RobotPose.walkRow(340));
    }

    @Test
    void stehenOderLaufenNachDerBewegung() {
        RobotPose pose = new RobotPose();
        Vector2 pos = new Vector2(100, 100);
        pose.update(pos, 0.05f);
        assertFalse(pose.isWalking(), "das erste Frame hat keine Bewegung");
        pos.x += Player.SPEED * 0.05f;
        pose.update(pos, 0.05f);
        assertTrue(pose.isWalking());
        pose.update(pos, 0.05f);
        assertTrue(pose.isWalking(), "kurz nach dem Schritt läuft sie noch");
        for (int i = 0; i < 3; i++) {
            pose.update(pos, 0.05f);
        }
        assertFalse(pose.isWalking(), "nach " + RobotPose.WALK_GRACE + " s Stillstand steht sie");
        assertEquals(0, pose.walkFrame());
    }

    @Test
    void onlineMitSeltenerenPositionenAlsFrames() {
        // Online: 60 Frames, aber nur 30 neue Positionen pro Sekunde
        RobotPose pose = new RobotPose();
        Vector2 pos = new Vector2(100, 100);
        pose.update(pos, 1f / 60);
        int walkingFrames = 0;
        for (int frame = 1; frame <= 60; frame++) {
            if (frame % 2 == 0) {
                pos.x += Player.SPEED / 30f;
            }
            pose.update(pos, 1f / 60);
            if (pose.isWalking()) {
                walkingFrames++;
            }
        }
        assertTrue(walkingFrames >= 58, "läuft durchgehend, nicht " + walkingFrames);
        assertTrue(pose.walkFrame() > 0, "die Laufbilder wechseln");
    }

    @Test
    void laufbilderWechselnMitDerZeit() {
        RobotPose pose = new RobotPose();
        Vector2 pos = new Vector2(0, 0);
        pose.update(pos, 0);
        for (int i = 0; i < 3; i++) {
            pos.x += 5;
            pose.update(pos, 0.05f);
        }
        assertEquals(1, pose.walkFrame()); // 0,15 s
        for (int i = 0; i < 14; i++) {
            pos.x += 5;
            pose.update(pos, 0.05f);
        }
        assertEquals(0, pose.walkFrame(), "nach 8 Bildern von vorn"); // 0,85 s
    }

    @Test
    void teleportSprungIstKeinLaufen() {
        RobotPose pose = new RobotPose();
        Vector2 pos = new Vector2(100, 100);
        pose.update(pos, 0.016f);
        pos.set(600, 300);
        pose.update(pos, 0.016f);
        assertFalse(pose.isWalking());
    }
}
