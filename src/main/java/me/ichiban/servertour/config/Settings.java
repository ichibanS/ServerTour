package me.ichiban.servertour.config;

import me.ichiban.servertour.util.Durations;
import org.bukkit.configuration.file.FileConfiguration;
import org.slf4j.Logger;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public record Settings(String firstJoinTour, Duration firstJoinDelay, boolean smoothCamera, double drift,
        boolean sneakToSkip, Set<String> allowedCommands, boolean bossbar) {

    public static Settings load(FileConfiguration c, Logger log) {
        Duration delay = Durations.parse(c.getString("first-join.delay", "3s"));
        if (delay == null) {
            log.warn("first-join.delay '{}' is not a time like 3s, using 3s", c.getString("first-join.delay"));
            delay = Duration.ofSeconds(3);
        }
        String mode = c.getString("camera.mode", "smooth").toLowerCase(Locale.ROOT);
        if (!mode.equals("smooth") && !mode.equals("simple")) {
            log.warn("camera.mode '{}' should be smooth or simple, using smooth", mode);
            mode = "smooth";
        }
        List<String> commands = c.getStringList("during-tour.allowed-commands");
        return new Settings(c.getString("first-join.tour", "").trim(), delay, mode.equals("smooth"),
                Math.max(0, Math.min(5, c.getDouble("camera.drift", 0.25))),
                c.getBoolean("during-tour.sneak-to-skip", true), commands.stream()
                        .map(s -> s.toLowerCase(Locale.ROOT).replace("/", "")).collect(Collectors.toUnmodifiableSet()),
                c.getBoolean("during-tour.bossbar", true));
    }
}
