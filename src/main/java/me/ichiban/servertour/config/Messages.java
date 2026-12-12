package me.ichiban.servertour.config;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

// messages.yml, keys that are missing come from the one in the jar
public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final YamlConfiguration file;
    private final TagResolver prefix;

    public Messages(File path, Reader bundled) {
        file = YamlConfiguration.loadConfiguration(path);
        file.setDefaults(YamlConfiguration.loadConfiguration(bundled));
        prefix = Placeholder.parsed("prefix", string("prefix"));
    }

    public String string(String key) {
        String value = file.getString(key);
        return value != null ? value : "";
    }

    // one line or a list, both work
    public List<String> list(String key) {
        if (file.isList(key)) return file.getStringList(key);
        String line = file.getString(key);
        return line == null ? List.of() : List.of(line);
    }

    public Component get(String key, TagResolver... tags) {
        return parse(string(key), tags);
    }

    public List<Component> lines(String key, TagResolver... tags) {
        List<Component> out = new ArrayList<>();
        for (String line : list(key))
            out.add(parse(line, tags));
        return out;
    }

    public Component parse(String text, TagResolver... tags) {
        return MM.deserialize(text, TagResolver.resolver(prefix, TagResolver.resolver(tags)));
    }

    public void send(Audience to, String key, TagResolver... tags) {
        for (Component line : lines(key, tags))
            to.sendMessage(line);
    }
}
