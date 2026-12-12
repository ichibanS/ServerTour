package me.ichiban.servertour.camera;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;

// the smooth camera, the player spectates an invisible item display that gets teleported a few ticks ahead
// with a teleport duration, so the client glides there (same trick map makers use for cutscenes)
//
// the glide has to be longer than the time between moves, or it stutters every time a move comes 1 tick late
public final class SmoothCamera implements Camera {

    private static final int KEYFRAME = 2;
    private static final int GLIDE = 8;

    private final Player player;
    private ItemDisplay display;

    public SmoothCamera(Player player) {
        this.player = player;
    }

    @Override
    public void start(Location at) {
        player.teleport(at);
        spawn(at);
    }

    @Override
    public void move(Location to, int ticks) {
        if (display == null || !display.isValid()) return;
        if (!to.getWorld().equals(display.getWorld())) {
            cut(to);
            return;
        }
        display.setTeleportDuration(Math.min(59, Math.max(GLIDE, ticks)));
        display.teleport(to);
    }

    @Override
    public void cut(Location to) {
        remove();
        player.setSpectatorTarget(null);
        player.teleport(to);
        spawn(to);
    }

    @Override
    public boolean attached() {
        Entity target = player.getSpectatorTarget();
        return display != null && target != null && target.getUniqueId().equals(display.getUniqueId());
    }

    @Override
    public void reattach() {
        if (display != null && display.isValid()) player.setSpectatorTarget(display);
    }

    @Override
    public void stop() {
        if (player.isOnline() && player.getSpectatorTarget() != null) player.setSpectatorTarget(null);
        remove();
    }

    @Override
    public int keyframeTicks() {
        return KEYFRAME;
    }

    private void spawn(Location at) {
        display = at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false); // never saved to the world, even if the server crashes
            d.setTeleportDuration(0);
            d.setViewRange(4f);
        });
        player.setSpectatorTarget(display);
    }

    private void remove() {
        if (display != null) display.remove();
        display = null;
    }
}
