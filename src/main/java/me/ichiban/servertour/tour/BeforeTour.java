package me.ichiban.servertour.tour;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;

// everything a tour changes on the player, saved on them before it starts
// if the server crashes mid tour they get put back on the next join, so nobody is stuck in spectator
public record BeforeTour(GameMode mode, Location location, boolean allowFlight, boolean flying) {

    public static BeforeTour of(Player player) {
        return new BeforeTour(player.getGameMode(), player.getLocation().clone(), player.getAllowFlight(),
                player.isFlying());
    }

    public void store(Player player, NamespacedKey key) {
        Location l = location;
        String text = String.join("|", mode.name(), l.getWorld().getName(), String.valueOf(l.getX()),
                String.valueOf(l.getY()), String.valueOf(l.getZ()), String.valueOf(l.getYaw()),
                String.valueOf(l.getPitch()), String.valueOf(allowFlight), String.valueOf(flying));
        player.getPersistentDataContainer().set(key, PersistentDataType.STRING, text);
    }

    // if the save is broken they get the default gamemode at spawn, so theyre never stuck
    public static BeforeTour read(Player player, NamespacedKey key) {
        String text = player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (text == null) return null;
        try {
            String[] p = text.split("\\|");
            World world = Bukkit.getWorld(p[1]);
            // the world could be deleted by now
            Location at = world == null
                    ? Bukkit.getWorlds().getFirst().getSpawnLocation()
                    : new Location(world, Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4]),
                            Float.parseFloat(p[5]), Float.parseFloat(p[6]));
            return new BeforeTour(GameMode.valueOf(p[0].toUpperCase(Locale.ROOT)), at, Boolean.parseBoolean(p[7]),
                    Boolean.parseBoolean(p[8]));
        } catch (RuntimeException e) {
            return new BeforeTour(Bukkit.getDefaultGameMode(), Bukkit.getWorlds().getFirst().getSpawnLocation(), false,
                    false);
        }
    }

    public static boolean exists(Player player, NamespacedKey key) {
        return player.getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    public static void clear(Player player, NamespacedKey key) {
        player.getPersistentDataContainer().remove(key);
    }
}
