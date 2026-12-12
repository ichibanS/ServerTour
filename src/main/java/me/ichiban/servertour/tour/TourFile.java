package me.ichiban.servertour.tour;

import me.ichiban.servertour.util.Durations;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.slf4j.Logger;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

// a broken point gets skipped with a warning, the rest of the tour still works
public final class TourFile {

    public static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");

    private final File file;
    private final Logger log;
    private YamlConfiguration yaml = new YamlConfiguration();
    private Map<String, Tour> tours = Map.of();
    private String mistake;

    public TourFile(File file, Logger log) {
        this.file = file;
        this.log = log;
    }

    // if tours.yml has a mistake it keeps the tours it already had and turns off the ingame editor
    public void load() {
        YamlConfiguration fresh = new YamlConfiguration();
        try {
            if (file.exists()) fresh.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            mistake = e.getMessage();
            log.error("tours.yml has a mistake, not loading it and the ingame editor is off: {}", mistake);
            return;
        }
        mistake = null;
        yaml = fresh;
        tours = parse(yaml, log);
    }

    public Map<String, Tour> getTours() { return tours; }

    public Tour get(String id) {
        return id == null ? null : tours.get(id.toLowerCase(Locale.ROOT));
    }

    public static Map<String, Tour> parse(YamlConfiguration yaml, Logger log) {
        Map<String, Tour> out = new LinkedHashMap<>();
        ConfigurationSection root = yaml.getConfigurationSection("tours");
        if (root == null) return out;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Consumer<String> warn = msg -> log.warn("tours.yml, tour '{}': {}", id, msg);
            List<Tour.Point> points = new ArrayList<>();
            List<Map<?, ?>> raw = s.getMapList("points");
            for (int i = 0; i < raw.size(); i++) {
                try {
                    points.add(point(raw.get(i), i == 0, warn));
                } catch (IllegalArgumentException e) {
                    warn.accept("point " + (i + 1) + " skipped: " + e.getMessage());
                }
            }

            String end = s.getString("end-at", "start").trim();
            Tour.EndAt endAt = Tour.EndAt.START;
            Spot endSpot = null;
            if (end.equalsIgnoreCase("last")) endAt = Tour.EndAt.LAST;
            else if (!end.equalsIgnoreCase("start")) {
                try {
                    endSpot = Spot.parse(end);
                    endAt = Tour.EndAt.SPOT;
                } catch (IllegalArgumentException e) {
                    warn.accept("end-at: " + e.getMessage() + ". Using start.");
                }
            }

            out.put(id.toLowerCase(Locale.ROOT),
                    new Tour(id.toLowerCase(Locale.ROOT), s.getString("name", id), s.getBoolean("allow-skip", true),
                            s.getBoolean("allow-replay", true), endAt, endSpot, s.getBoolean("reward-once", true),
                            List.copyOf(s.getStringList("finish-actions")), List.copyOf(points)));
        }
        return out;
    }

    private static Tour.Point point(Map<?, ?> m, boolean first, Consumer<String> warn) {
        Spot at = Spot.parse(str(m.get("at")));
        Duration travel = time(m.get("travel"), first ? Duration.ZERO : Duration.ofSeconds(3), "travel", warn);
        Duration stay = time(m.get("stay"), Duration.ofSeconds(5), "stay", warn);
        if (stay.isZero()) stay = Duration.ofSeconds(1);
        return new Tour.Point(at, travel, stay, str(m.get("title")), str(m.get("subtitle")), lines(m.get("text")),
                str(m.get("sound")), lines(m.get("actions")));
    }

    private static Duration time(Object raw, Duration fallback, String field, Consumer<String> warn) {
        if (raw == null) return fallback;
        String text = String.valueOf(raw).trim();
        if (text.equals("0") || text.equals("0s")) return Duration.ZERO;
        Duration d = Durations.parse(text);
        if (d == null) {
            warn.accept(field + " '" + text + "' isn't a time like 4s. Using " + Durations.format(fallback) + ".");
            return fallback;
        }
        return d;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static List<String> lines(Object o) {
        if (o == null) return List.of();
        if (o instanceof List<?> list) return list.stream().map(String::valueOf).toList();
        String s = String.valueOf(o);
        return s.isBlank() ? List.of() : List.of(s);
    }

    public boolean create(String id) throws IOException {
        reread();
        String path = "tours." + id;
        if (yaml.contains(path)) return false;
        yaml.set(path + ".name", "<#12a8ec>" + Character.toUpperCase(id.charAt(0)) + id.substring(1).replace('_', ' '));
        yaml.set(path + ".allow-skip", true);
        yaml.set(path + ".allow-replay", true);
        yaml.set(path + ".end-at", "start");
        yaml.set(path + ".reward-once", true);
        yaml.set(path + ".finish-actions", List.of());
        yaml.set(path + ".points", List.of());
        save();
        return true;
    }

    public void delete(String id) throws IOException {
        reread();
        yaml.set("tours." + id, null);
        save();
    }

    public int addPoint(String id, Location at) throws IOException {
        reread();
        List<Map<String, Object>> points = points(id);
        Map<String, Object> point = new LinkedHashMap<>();
        point.put("at", Spot.of(at).format());
        point.put("travel", points.isEmpty() ? "0s" : "4s");
        point.put("stay", "5s");
        point.put("title", "<#12a8ec>Point " + (points.size() + 1));
        point.put("subtitle", "");
        point.put("text", List.of());
        points.add(point);
        yaml.set("tours." + id + ".points", points);
        save();
        return points.size();
    }

    public boolean setPoint(String id, int number, Location at) throws IOException {
        return change(id, number, p -> p.put("at", Spot.of(at).format()));
    }

    public boolean removePoint(String id, int number) throws IOException {
        reread();
        List<Map<String, Object>> points = points(id);
        if (number < 1 || number > points.size()) return false;
        points.remove(number - 1);
        yaml.set("tours." + id + ".points", points);
        save();
        return true;
    }

    public boolean edit(String id, int number, String field, String value) throws IOException {
        if ((field.equals("travel") || field.equals("stay")) && !value.matches("0s?") && Durations.parse(value) == null)
            return false;
        return change(id, number, p -> p.put(field, value));
    }

    private boolean change(String id, int number, Consumer<Map<String, Object>> edit) throws IOException {
        reread();
        List<Map<String, Object>> points = points(id);
        if (number < 1 || number > points.size()) return false;
        edit.accept(points.get(number - 1));
        yaml.set("tours." + id + ".points", points);
        save();
        return true;
    }

    private List<Map<String, Object>> points(String id) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<?, ?> m : yaml.getMapList("tours." + id + ".points")) {
            Map<String, Object> copy = new LinkedHashMap<>();
            m.forEach((k, v) -> copy.put(String.valueOf(k), v));
            out.add(copy);
        }
        return out;
    }

    // always read the file again before editing so it doesnt undo changes made by hand
    // and never save if it couldnt be read, that would wipe every tour in it
    private void reread() throws IOException {
        load();
        if (mistake != null) throw new IOException("tours.yml has a mistake, fix it first: " + mistake);
    }

    private void save() throws IOException {
        yaml.save(file);
        tours = parse(yaml, log);
    }
}
