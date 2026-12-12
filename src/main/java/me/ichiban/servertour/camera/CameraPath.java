package me.ichiban.servertour.camera;

import org.bukkit.Location;
import org.bukkit.util.Vector;

// catmull-rom curve, so the camera goes through every point without sharp corners
public final class CameraPath {

    private CameraPath() {
    }

    public static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return -(Math.cos(Math.PI * t) - 1) / 2;
    }

    public static Vector catmullRom(Vector p0, Vector p1, Vector p2, Vector p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return new Vector(spline(p0.getX(), p1.getX(), p2.getX(), p3.getX(), t, t2, t3),
                spline(p0.getY(), p1.getY(), p2.getY(), p3.getY(), t, t2, t3),
                spline(p0.getZ(), p1.getZ(), p2.getZ(), p3.getZ(), t, t2, t3));
    }

    private static double spline(double a, double b, double c, double d, double t, double t2, double t3) {
        return 0.5 * (2 * b + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3);
    }

    // the short way from a to b, so 350 to 10 turns 20 degrees and not 340
    public static float lerpAngle(float a, float b, double t) {
        float diff = ((b - a) % 360 + 540) % 360 - 180;
        return (float) (a + diff * t);
    }

    public static Location between(Location before, Location from, Location to, Location after, double t) {
        Vector v = catmullRom(before.toVector(), from.toVector(), to.toVector(), after.toVector(), t);
        return new Location(from.getWorld(), v.getX(), v.getY(), v.getZ(), lerpAngle(from.getYaw(), to.getYaw(), t),
                (float) (from.getPitch() + (to.getPitch() - from.getPitch()) * t));
    }

    public static Location drift(Location at, double blocks) {
        return at.clone().add(at.getDirection().multiply(blocks));
    }
}
