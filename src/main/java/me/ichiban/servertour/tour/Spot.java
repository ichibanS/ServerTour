package me.ichiban.servertour.tour;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.math.BigDecimal;
import java.util.List;

// camera position from tours.yml: "world, x, y, z, yaw, pitch"
// world can be "spawn" (the main world) and ~ means from that worlds spawn, so the example tour works on any server
public record Spot(String world, double x, double y, double z, boolean rx, boolean ry, boolean rz, float yaw,
        float pitch) {

    public static final String SPAWN = "spawn";

    public static Spot parse(String text) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("no location");
        List<String> parts = List.of(text.trim().split("\\s*,\\s*|\\s+"));
        if (parts.size() != 4 && parts.size() != 6) {
            throw new IllegalArgumentException("'" + text + "' should be \"world, x, y, z, yaw, pitch\"");
        }
        String world = parts.get(0);
        try {
            double[] xyz = new double[3];
            boolean[] rel = new boolean[3];
            for (int i = 0; i < 3; i++) {
                String p = parts.get(i + 1);
                rel[i] = p.startsWith("~");
                String number = rel[i] ? p.substring(1) : p;
                xyz[i] = number.isEmpty() ? 0 : Double.parseDouble(number);
            }
            float yaw = parts.size() == 6 ? Float.parseFloat(parts.get(4)) : 0f;
            float pitch = parts.size() == 6 ? Float.parseFloat(parts.get(5)) : 0f;
            return new Spot(world, xyz[0], xyz[1], xyz[2], rel[0], rel[1], rel[2], yaw,
                    Math.max(-90, Math.min(90, pitch)));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + text + "' has a coordinate that isn't a number");
        }
    }

    public static Spot of(Location at) {
        return new Spot(at.getWorld().getName(), round(at.getX()), round(at.getY()), round(at.getZ()), false, false,
                false, (float) round(at.getYaw()), (float) round(at.getPitch()));
    }

    public Location resolve() {
        World w = world.equalsIgnoreCase(SPAWN) ? Bukkit.getWorlds().getFirst() : Bukkit.getWorld(world);
        if (w == null) return null;
        Location spawn = w.getSpawnLocation();
        return new Location(w, rx ? spawn.getBlockX() + 0.5 + x : x, ry ? spawn.getBlockY() + y : y,
                rz ? spawn.getBlockZ() + 0.5 + z : z, yaw, pitch);
    }

    public String format() {
        return String.join(", ", world, num(x, rx), num(y, ry), num(z, rz), num(yaw, false), num(pitch, false));
    }

    private static String num(double value, boolean relative) {
        // 2 decimals max and no extra zeros, like 64, 45.5, 1.23
        String s = BigDecimal.valueOf(Math.round(value * 100) / 100.0).stripTrailingZeros().toPlainString();
        return relative ? "~" + s : s;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
