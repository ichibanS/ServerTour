package me.ichiban.servertour.util;

import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// times for the camera: 4s, 2.5s, 1m30s
public final class Durations {

    private static final Pattern PART = Pattern.compile("(\\d{1,6}(?:\\.\\d{1,3})?)\\s*([smh])");

    private Durations() {
    }

    // null if its not a time, just a number means seconds
    public static Duration parse(String text) {
        if (text == null || text.isBlank()) return null;
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (Character.isDigit(s.charAt(s.length() - 1))) s += "s";
        Matcher m = PART.matcher(s);
        long ms = 0;
        int end = 0;
        while (m.find()) {
            if (!s.substring(end, m.start()).isBlank()) return null;
            int unit = switch (m.group(2)) {
                case "s" -> 1000;
                case "m" -> 60_000;
                default -> 3_600_000;
            };
            ms += Math.round(Double.parseDouble(m.group(1)) * unit);
            end = m.end();
        }
        return end == s.length() && ms > 0 ? Duration.ofMillis(ms) : null;
    }

    public static String format(Duration duration) {
        long ms = duration.toMillis();
        long h = ms / 3_600_000, m = ms % 3_600_000 / 60_000, left = ms % 60_000;
        String out = (h > 0 ? h + "h" : "") + (m > 0 ? m + "m" : "");
        if (left == 0 && !out.isEmpty()) return out;
        return out + (left % 1000 == 0 ? String.valueOf(left / 1000) : String.valueOf(left / 1000.0)) + "s";
    }
}
