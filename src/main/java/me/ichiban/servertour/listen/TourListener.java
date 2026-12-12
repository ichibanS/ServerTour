package me.ichiban.servertour.listen;

import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import me.ichiban.servertour.ServerTour;
import me.ichiban.servertour.tour.Tour;
import me.ichiban.servertour.tour.Tours;
import me.ichiban.servertour.tour.Viewer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;

import java.util.Locale;

public final class TourListener implements Listener {

    private final ServerTour plugin;

    public TourListener(ServerTour plugin) {
        this.plugin = plugin;
    }

    private Tours tours() {
        return plugin.getTours();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        tours().restoreLeftover(player);
        Tour first = plugin.getTourFile().get(plugin.getSettings().firstJoinTour());
        if (!tours().wantsFirstJoinTour(player, first)) return;
        long delay = Math.max(1, plugin.getSettings().firstJoinDelay().toMillis() / 50);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && tours().wantsFirstJoinTour(player, first)) tours().start(player, first, 0, false);
        }, delay);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Viewer viewer = tours().viewer(event.getPlayer());
        if (viewer != null) tours().end(viewer, Tours.Reason.QUIT);
    }

    // sneaking would kick the player out of the camera, so count it as pressing skip
    @EventHandler(priority = EventPriority.LOWEST)
    public void onStopSpectating(PlayerStopSpectatingEntityEvent event) {
        Viewer viewer = tours().viewer(event.getPlayer());
        if (viewer == null || viewer.isInternal()) return;
        event.setCancelled(true);
        tours().sneak(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) tours().sneak(event.getPlayer());
    }

    // number keys in spectator and other plugins can teleport the player off the path, so block that
    @EventHandler(priority = EventPriority.LOWEST)
    public void onTeleport(PlayerTeleportEvent event) {
        Viewer viewer = tours().viewer(event.getPlayer());
        if (viewer != null && !viewer.isInternal()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        Viewer viewer = tours().viewer(player);
        if (viewer == null || viewer.isPreview() || player.hasPermission("servertour.admin")) return;
        String label = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1); // plugin:command
        if (plugin.getSettings().allowedCommands().contains(label)) return;
        event.setCancelled(true);
        plugin.getMessages().send(player, "tour.command-blocked");
    }

    // someone or some plugin changed the gamemode mid tour, so end it but keep the new gamemode
    // its 1 tick later because at MONITOR the change didnt happen yet
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        Viewer viewer = tours().viewer(event.getPlayer());
        if (viewer == null || viewer.isInternal()) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Viewer still = tours().viewer(event.getPlayer());
            if (still == viewer) tours().end(viewer, Tours.Reason.GAMEMODE_CHANGED);
        });
    }
}
