package me.ichiban.servertour.tour;

import java.time.Duration;
import java.util.List;

public record Tour(String id, String name, boolean allowSkip, boolean allowReplay, EndAt endAt, Spot endSpot,
        boolean rewardOnce, List<String> finishActions, List<Point> points) {

    public enum EndAt {
        START, LAST, SPOT
    }

    public record Point(Spot at, Duration travel, Duration stay, String title, String subtitle, List<String> text,
            String sound, List<String> actions) {
    }

    public Duration length() {
        Duration total = Duration.ZERO;
        for (int i = 0; i < points.size(); i++) {
            if (i > 0) total = total.plus(points.get(i).travel());
            total = total.plus(points.get(i).stay());
        }
        return total;
    }
}
