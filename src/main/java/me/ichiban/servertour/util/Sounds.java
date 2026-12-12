package me.ichiban.servertour.util;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;

import java.util.Locale;

// uses the minecraft sound ids ("entity.player.levelup") so it works on every version
public final class Sounds {

    private Sounds() {
    }

    // "sound [volume] [pitch]", a wrong one just plays nothing
    public static void play(Audience audience, String spec) {
        if (spec == null || spec.isBlank()) return;
        String[] parts = spec.trim().split("\\s+");
        try {
            float volume = parts.length > 1 ? Float.parseFloat(parts[1]) : 1f;
            float pitch = parts.length > 2 ? Float.parseFloat(parts[2]) : 1f;
            Key key = Key.key(parts[0].toLowerCase(Locale.ROOT));
            audience.playSound(Sound.sound(key, Sound.Source.MASTER, volume, pitch), Sound.Emitter.self());
        } catch (InvalidKeyException | NumberFormatException ignored) {
        }
    }
}
