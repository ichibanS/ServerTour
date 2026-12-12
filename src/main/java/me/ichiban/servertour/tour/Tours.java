package me.ichiban.servertour.tour;

import me.ichiban.servertour.ServerTour;
import me.ichiban.servertour.camera.Camera;
import me.ichiban.servertour.camera.CameraPath;
import me.ichiban.servertour.camera.SimpleCamera;
import me.ichiban.servertour.camera.SmoothCamera;
import me.ichiban.servertour.config.Messages;
import me.ichiban.servertour.util.Sounds;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class Tours {

    public enum Reason {
        COMPLETED, SKIPPED, QUIT, STOPPED, GAMEMODE_CHANGED
    }

    public enum StartResult {
        STARTED, ALREADY_WATCHING, NO_POINTS, WORLD_MISSING
    }

    private static final long SAME_SNEAK_MS = 250;
    private static final long SKIP_CONFIRM_MS = 2500;

    private final ServerTour plugin;
    private final NamespacedKey stateKey;
    private final NamespacedKey seenKey;
    private final NamespacedKey completedKey;
    private final NamespacedKey againKey;
    private final Map<UUID, Viewer> viewers = new HashMap<>();
    private Function<Player, Camera> cameras;
    private BiConsumer<Player, String> rewards;

    public Tours(ServerTour plugin, BiConsumer<Player, String> rewards) {
        this.plugin = plugin;
        this.rewards = rewards;
        this.stateKey = new NamespacedKey(plugin, "saved-state");
        this.seenKey = new NamespacedKey(plugin, "seen");
        this.completedKey = new NamespacedKey(plugin, "completed");
        this.againKey = new NamespacedKey(plugin, "first-join-again");
        this.cameras = player -> plugin.getSettings().smoothCamera()
                ? new SmoothCamera(player)
                : new SimpleCamera(player);
    }

    void cameras(Function<Player, Camera> cameras) {
        this.cameras = cameras;
    }

    public void setRewards(BiConsumer<Player, String> rewards) { this.rewards = rewards; }

    public Viewer viewer(Player player) {
        return viewers.get(player.getUniqueId());
    }

    public boolean watching(Player player) {
        return viewers.containsKey(player.getUniqueId());
    }

    private Messages m() {
        return plugin.getMessages();
    }

    public StartResult start(Player player, Tour tour, int fromPoint, boolean preview) {
        if (viewers.containsKey(player.getUniqueId())) return StartResult.ALREADY_WATCHING;
        if (tour.points().isEmpty()) return StartResult.NO_POINTS;
        List<Location> locations = new ArrayList<>();
        for (Tour.Point point : tour.points()) {
            Location at = point.at().resolve();
            if (at == null) return StartResult.WORLD_MISSING;
            locations.add(at);
        }
        int from = Math.max(0, Math.min(fromPoint, locations.size() - 1));

        // if theres still a save from a crash thats their real state, so use that one
        BeforeTour saved = BeforeTour.exists(player, stateKey)
                ? BeforeTour.read(player, stateKey)
                : BeforeTour.of(player);
        saved.store(player, stateKey);

        Viewer viewer = new Viewer(player, tour, List.copyOf(locations), cameras.apply(player), preview, saved);
        viewers.put(player.getUniqueId(), viewer);
        if (!preview) addTo(player, seenKey, tour.id());
        player.getPersistentDataContainer().remove(againKey);

        viewer.withoutListener(() -> {
            player.setGameMode(GameMode.SPECTATOR);
            viewer.camera.start(locations.get(from));
        });
        viewer.current = locations.get(from);

        if (plugin.getSettings().bossbar()) {
            viewer.bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
            player.showBossBar(viewer.bar);
        }
        TagResolver name = tourTag(tour);
        m().send(player, viewer.canSkip() ? "tour.started" : "tour.started-no-skip", name);
        arrive(viewer, from);
        return StartResult.STARTED;
    }

    public void tick() {
        for (Viewer viewer : new ArrayList<>(viewers.values())) {
            if (!viewer.player.isOnline()) {
                end(viewer, Reason.QUIT);
                continue;
            }
            step(viewer);
        }
    }

    private void step(Viewer viewer) {
        if (!viewer.camera.attached()) viewer.withoutListener(viewer.camera::reattach);
        viewer.tick++;
        int key = viewer.camera.keyframeTicks();
        boolean keyframe = (viewer.tick - 1) % key == 0;

        if (viewer.phase == Viewer.Phase.TRAVEL) {
            if (keyframe) {
                int target = Math.min(viewer.tick - 1 + key, viewer.phaseTicks);
                Location at = CameraPath.between(viewer.before, viewer.from, viewer.to, viewer.after,
                        CameraPath.ease((double) target / viewer.phaseTicks));
                move(viewer, at, target - (viewer.tick - 1));
            }
            if (viewer.tick >= viewer.phaseTicks) arrive(viewer, viewer.index);
        } else {
            double drift = plugin.getSettings().drift();
            if (key == 1) {
                // here the player is the camera, without this they could fly off into someones base
                move(viewer, drift > 0 ? CameraPath.drift(viewer.stayAt, drift * viewer.tick / 20.0) : viewer.stayAt,
                        1);
            } else if (keyframe && drift > 0) {
                int target = Math.min(viewer.tick - 1 + key, viewer.phaseTicks);
                move(viewer, CameraPath.drift(viewer.stayAt, drift * target / 20.0), target - (viewer.tick - 1));
            }
            if (viewer.tick >= viewer.phaseTicks) next(viewer);
        }

        if (viewer.tick % 40 == 0 && viewers.containsKey(viewer.player.getUniqueId())) hint(viewer);
    }

    private void move(Viewer viewer, Location at, int ticks) {
        viewer.withoutListener(() -> viewer.camera.move(at, Math.max(1, ticks)));
        viewer.current = at;
    }

    private void arrive(Viewer viewer, int index) {
        viewer.index = index;
        viewer.phase = Viewer.Phase.STAY;
        viewer.tick = 0;
        Tour.Point point = viewer.tour.points().get(index);
        viewer.phaseTicks = ticks(point.stay());
        viewer.stayAt = viewer.points.get(index);
        if (viewer.camera.keyframeTicks() == 1) move(viewer, viewer.stayAt, 1);
        viewer.current = viewer.stayAt;

        Player p = viewer.player;
        if (!point.title().isBlank() || !point.subtitle().isBlank()) {
            long stayMs = Math.max(1000, point.stay().toMillis() - 1000);
            p.showTitle(Title.title(m().parse(point.title()), m().parse(point.subtitle()),
                    Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(stayMs), Duration.ofMillis(500))));
        }
        for (String line : point.text())
            p.sendMessage(m().parse(line));
        Sounds.play(p, point.sound());
        // if reward-once is on, replaying a tour you finished doesnt give the rewards from the stops again
        if (!viewer.preview && !(viewer.tour.rewardOnce() && has(p, completedKey, viewer.tour.id()))) {
            run(p, viewer.tour, point.actions());
        }

        showStop(viewer, index);
        hint(viewer);
    }

    // set when the camera starts moving, so the bar says where its going and not where it was
    private void showStop(Viewer viewer, int index) {
        if (viewer.bar == null) return;
        String title = PlainTextComponentSerializer.plainText()
                .serialize(m().parse(viewer.tour.points().get(index).title()));
        viewer.bar.name(m().get("tour.bossbar", tourTag(viewer.tour),
                Placeholder.unparsed("point", title.isBlank() ? "#" + (index + 1) : title),
                Placeholder.unparsed("number", String.valueOf(index + 1)),
                Placeholder.unparsed("count", String.valueOf(viewer.points.size()))));
        viewer.bar.progress((float) (index + 1) / viewer.points.size());
    }

    private void next(Viewer viewer) {
        int nextIndex = viewer.index + 1;
        if (nextIndex >= viewer.points.size()) {
            end(viewer, Reason.COMPLETED);
            return;
        }
        Tour.Point point = viewer.tour.points().get(nextIndex);
        Location target = viewer.points.get(nextIndex);
        Location start = viewer.current;
        if (point.travel().isZero() || !start.getWorld().equals(target.getWorld())) {
            viewer.withoutListener(() -> viewer.camera.cut(target));
            arrive(viewer, nextIndex);
            return;
        }
        viewer.index = nextIndex;
        showStop(viewer, nextIndex);
        viewer.phase = Viewer.Phase.TRAVEL;
        viewer.tick = 0;
        viewer.phaseTicks = ticks(point.travel());
        viewer.from = start;
        viewer.to = target;
        Location previous = nextIndex >= 2 ? viewer.points.get(nextIndex - 2) : start;
        viewer.before = previous.getWorld().equals(start.getWorld()) ? previous : start;
        Location following = nextIndex + 1 < viewer.points.size() ? viewer.points.get(nextIndex + 1) : target;
        viewer.after = following.getWorld().equals(target.getWorld()) ? following : target;
    }

    private void hint(Viewer viewer) {
        if (!plugin.getSettings().sneakToSkip() || !viewer.canSkip()) return;
        boolean armed = System.currentTimeMillis() - viewer.skipArmedAt < SKIP_CONFIRM_MS;
        viewer.player.sendActionBar(m().get(armed ? "tour.skip-confirm" : "tour.skip-hint"));
    }

    public boolean skip(Player player) {
        Viewer viewer = viewer(player);
        if (viewer == null || !viewer.canSkip()) return false;
        end(viewer, Reason.SKIPPED);
        return true;
    }

    // sneaking would leave the camera, so 2 presses in a few seconds skip the tour if its allowed
    // true if the player was in a tour
    public boolean sneak(Player player) {
        Viewer viewer = viewer(player);
        if (viewer == null) return false;
        long now = System.currentTimeMillis();
        if (now - viewer.lastSneak < SAME_SNEAK_MS) return true; // same press, it just came in twice
        viewer.lastSneak = now;
        if (!plugin.getSettings().sneakToSkip() || !viewer.canSkip()) return true;
        if (now - viewer.skipArmedAt < SKIP_CONFIRM_MS) {
            end(viewer, Reason.SKIPPED);
        } else {
            viewer.skipArmedAt = now;
            player.sendActionBar(m().get("tour.skip-confirm"));
        }
        return true;
    }

    public void end(Viewer viewer, Reason reason) {
        if (viewers.remove(viewer.player.getUniqueId()) == null) return;
        Player p = viewer.player;
        viewer.camera.stop();
        if (viewer.bar != null) p.hideBossBar(viewer.bar);

        BeforeTour saved = BeforeTour.exists(p, stateKey) ? BeforeTour.read(p, stateKey) : viewer.saved;
        boolean watched = reason == Reason.COMPLETED || reason == Reason.SKIPPED;
        Location destination = watched && !viewer.preview ? destination(viewer, saved) : saved.location();

        if (reason != Reason.GAMEMODE_CHANGED) p.setGameMode(saved.mode());
        boolean moved = p.teleport(destination);
        p.setAllowFlight(saved.allowFlight() || p.getGameMode() == GameMode.CREATIVE);
        if (saved.flying() && p.getAllowFlight()) p.setFlying(true);
        if (moved || reason != Reason.QUIT) BeforeTour.clear(p, stateKey); // if that failed the next join tries again

        TagResolver name = tourTag(viewer.tour);
        switch (reason) {
            case COMPLETED -> {
                m().send(p, "tour.finished", name);
                if (!viewer.preview) {
                    boolean first = !has(p, completedKey, viewer.tour.id());
                    addTo(p, completedKey, viewer.tour.id());
                    if (first || !viewer.tour.rewardOnce()) run(p, viewer.tour, viewer.tour.finishActions());
                }
            }
            case SKIPPED -> m().send(p, "tour.skipped", name);
            case STOPPED, GAMEMODE_CHANGED -> m().send(p, "tour.stopped", name);
            case QUIT -> {
            }
        }
    }

    public void stopAll() {
        for (Viewer viewer : new ArrayList<>(viewers.values()))
            end(viewer, Reason.STOPPED);
    }

    private Location destination(Viewer viewer, BeforeTour saved) {
        return switch (viewer.tour.endAt()) {
            case START -> saved.location();
            case SPOT -> {
                Location at = viewer.tour.endSpot().resolve();
                yield at != null ? at : saved.location();
            }
            case LAST -> { // put them on the ground under the last point, looking the same way
                Location last = viewer.points.getLast();
                Block ground = last.getWorld().getHighestBlockAt(last);
                // only void, lava or water under it, nowhere safe to stand
                if (!ground.getType().isSolid()) yield saved.location();
                Location at = ground.getLocation().add(0.5, 1, 0.5);
                at.setYaw(last.getYaw());
                yield at;
            }
        };
    }

    public boolean restoreLeftover(Player player) {
        if (watching(player) || !BeforeTour.exists(player, stateKey)) return false;
        BeforeTour saved = BeforeTour.read(player, stateKey);
        player.setGameMode(saved.mode());
        player.teleport(saved.location());
        player.setAllowFlight(saved.allowFlight() || saved.mode() == GameMode.CREATIVE);
        BeforeTour.clear(player, stateKey);
        plugin.getSLF4JLogger().info("Put {} back after an interrupted tour", player.getName());
        return true;
    }

    public boolean wantsFirstJoinTour(Player player, Tour tour) {
        if (tour == null || watching(player)) return false;
        boolean again = player.getPersistentDataContainer().has(againKey, PersistentDataType.BYTE);
        return (!player.hasPlayedBefore() || again) && !has(player, seenKey, tour.id());
    }

    public void reset(Player player) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        pdc.remove(seenKey);
        pdc.remove(completedKey);
        pdc.set(againKey, PersistentDataType.BYTE, (byte) 1);
    }

    public boolean hasSeen(Player player, String tourId) {
        return has(player, seenKey, tourId);
    }

    boolean hasCompleted(Player player, String tourId) {
        return has(player, completedKey, tourId);
    }

    private void run(Player player, Tour tour, List<String> actions) {
        if (actions.isEmpty()) return;
        String tourName = PlainTextComponentSerializer.plainText().serialize(m().parse(tour.name()));
        for (String action : actions) {
            rewards.accept(player, action.replace("{player}", player.getName()).replace("{tour}", tourName));
        }
    }

    private TagResolver tourTag(Tour tour) {
        return Placeholder.component("tour", m().parse(tour.name()));
    }

    private static int ticks(Duration d) {
        return (int) Math.max(1, d.toMillis() / 50);
    }

    private static Set<String> list(Player player, NamespacedKey key) {
        String raw = player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        Set<String> out = new LinkedHashSet<>();
        if (raw != null && !raw.isBlank()) out.addAll(Arrays.asList(raw.split(",")));
        return out;
    }

    private static boolean has(Player player, NamespacedKey key, String id) {
        return list(player, key).contains(id);
    }

    private static void addTo(Player player, NamespacedKey key, String id) {
        Set<String> set = list(player, key);
        if (set.add(id)) player.getPersistentDataContainer().set(key, PersistentDataType.STRING, String.join(",", set));
    }
}
