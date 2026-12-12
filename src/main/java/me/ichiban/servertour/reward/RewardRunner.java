package me.ichiban.servertour.reward;

import me.ichiban.servertour.config.Messages;
import me.ichiban.servertour.util.Sounds;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.slf4j.Logger;

import java.time.Duration;
import java.util.Locale;

// what you can use in the rewards:
//
// [console] cmd    (same if you dont put anything)
// [player] cmd     [message] text   [broadcast] text
// [title] title|subtitle            [actionbar] text
// [sound] key [volume] [pitch]
public final class RewardRunner {

    private final Messages messages;
    private final Logger log;

    public RewardRunner(Messages messages, Logger log) {
        this.messages = messages;
        this.log = log;
    }

    public void run(Player player, String action) {
        String text = action.trim();
        String type = "console";
        if (text.startsWith("[")) {
            int close = text.indexOf(']');
            if (close > 0) {
                type = text.substring(1, close).trim().toLowerCase(Locale.ROOT);
                text = text.substring(close + 1).trim();
            }
        }
        switch (type) {
            case "console" -> dispatch(Bukkit.getConsoleSender(), text);
            case "player" -> dispatch(player, text);
            case "message" -> player.sendMessage(messages.parse(text));
            case "broadcast" -> {
                for (Player online : Bukkit.getOnlinePlayers())
                    online.sendMessage(messages.parse(text));
                Bukkit.getConsoleSender().sendMessage(messages.parse(text));
            }
            case "actionbar" -> player.sendActionBar(messages.parse(text));
            case "title" -> {
                String[] parts = text.split("\\|", 2);
                Component sub = parts.length > 1 ? messages.parse(parts[1]) : Component.empty();
                player.showTitle(Title.title(messages.parse(parts[0]), sub,
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))));
            }
            case "sound" -> Sounds.play(player, text);
            default -> log.warn("Unknown reward action [{}] in: {}", type, action);
        }
    }

    private void dispatch(CommandSender sender, String command) {
        String cmd = command.startsWith("/") ? command.substring(1) : command;
        try {
            if (!Bukkit.dispatchCommand(sender, cmd)) log.warn("Reward command did not run: /{}", cmd);
        } catch (RuntimeException e) {
            // some other plugins command broke, still give the player the rest
            log.warn("Reward command failed: /{} ({})", cmd, e.getMessage());
        }
    }
}
