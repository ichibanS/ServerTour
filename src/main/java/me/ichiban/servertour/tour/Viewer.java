package me.ichiban.servertour.tour;

import me.ichiban.servertour.camera.Camera;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;

public final class Viewer {

    enum Phase {
        TRAVEL, STAY
    }

    final Player player;
    final Tour tour;
    final List<Location> points;
    final Camera camera;
    final boolean preview;
    final BeforeTour saved;
    BossBar bar;

    int index;
    Phase phase = Phase.STAY;
    int tick;
    int phaseTicks;

    // last place the camera was sent to (drift too), the next travel starts here
    Location current;
    Location stayAt;
    // the curve goes through before, from, to and after
    Location before;
    Location from;
    Location to;
    Location after;

    // true while the plugin itself teleports them or changes their gamemode, so the listener doesnt think they left
    boolean internal;

    long lastSneak;
    long skipArmedAt;

    Viewer(Player player, Tour tour, List<Location> points, Camera camera, boolean preview, BeforeTour saved) {
        this.player = player;
        this.tour = tour;
        this.points = points;
        this.camera = camera;
        this.preview = preview;
        this.saved = saved;
    }

    public boolean isPreview() { return preview; }

    boolean canSkip() {
        return preview || tour.allowSkip();
    }

    void withoutListener(Runnable change) {
        internal = true;
        try {
            change.run();
        } finally {
            internal = false;
        }
    }

    public boolean isInternal() { return internal; }
}
