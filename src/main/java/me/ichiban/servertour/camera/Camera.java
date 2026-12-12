package me.ichiban.servertour.camera;

import org.bukkit.Location;

public interface Camera {

    void start(Location at);

    void move(Location to, int ticks);

    void cut(Location to);

    boolean attached();

    void reattach();

    void stop();

    int keyframeTicks();
}
