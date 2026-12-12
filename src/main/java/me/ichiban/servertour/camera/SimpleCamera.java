package me.ichiban.servertour.camera;

import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class SimpleCamera implements Camera {

    private final Player player;

    public SimpleCamera(Player player) {
        this.player = player;
    }

    @Override
    public void start(Location at) {
        player.teleport(at);
    }

    @Override
    public void move(Location to, int ticks) {
        player.teleport(to);
    }

    @Override
    public void cut(Location to) {
        player.teleport(to);
    }

    @Override
    public boolean attached() {
        return true;
    }

    @Override
    public void reattach() {
    }

    @Override
    public void stop() {
    }

    @Override
    public int keyframeTicks() {
        return 1;
    }
}
