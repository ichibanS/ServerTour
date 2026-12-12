package me.ichiban.servertour.camera;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraPathTest {

    @Test
    void easingStartsAndEndsSlowly() {
        assertEquals(0, CameraPath.ease(0), 1e-9);
        assertEquals(0.5, CameraPath.ease(0.5), 1e-9);
        assertEquals(1, CameraPath.ease(1), 1e-9);
        assertTrue(CameraPath.ease(0.1) < 0.1, "slow start");
        assertTrue(CameraPath.ease(0.9) > 0.9, "slow finish");
        assertEquals(1, CameraPath.ease(7), 1e-9, "clamped");
    }

    @Test
    void theCurvePassesThroughThePoints() {
        Vector p0 = new Vector(0, 0, 0);
        Vector p1 = new Vector(10, 5, 0);
        Vector p2 = new Vector(20, 5, 10);
        Vector p3 = new Vector(30, 0, 10);
        assertEquals(p1, CameraPath.catmullRom(p0, p1, p2, p3, 0));
        assertEquals(p2, CameraPath.catmullRom(p0, p1, p2, p3, 1));
        Vector mid = CameraPath.catmullRom(p0, p1, p2, p3, 0.5);
        assertTrue(mid.getX() > 10 && mid.getX() < 20, "in between: " + mid);
    }

    @Test
    void aStraightLineStaysStraight() {
        Vector p0 = new Vector(0, 0, 0);
        Vector p1 = new Vector(10, 0, 0);
        Vector p2 = new Vector(20, 0, 0);
        Vector p3 = new Vector(30, 0, 0);
        assertEquals(15, CameraPath.catmullRom(p0, p1, p2, p3, 0.5).getX(), 1e-9);
    }

    @Test
    void turningTakesTheShortWay() {
        assertEquals(360, CameraPath.lerpAngle(350, 10, 0.5), 1e-4); // 350 to 370, so it goes past 0
        assertEquals(0, CameraPath.lerpAngle(-10, 10, 0.5), 1e-4);
        assertEquals(135, CameraPath.lerpAngle(90, 180, 0.5), 1e-4);
        assertEquals(-135, CameraPath.lerpAngle(-90, 180, 0.5), 1e-4); // -90 to -180 is shorter than going to 180
    }
}
