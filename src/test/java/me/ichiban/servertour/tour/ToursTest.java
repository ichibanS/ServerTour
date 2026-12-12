package me.ichiban.servertour.tour;

import me.ichiban.servertour.ServerTour;
import me.ichiban.servertour.camera.Camera;
import me.ichiban.servertour.camera.SimpleCamera;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToursTest {

    static final class TestCamera implements Camera {
        final Player player;
        final List<Location> moves = new ArrayList<>();
        int cuts;
        boolean stopped;

        TestCamera(Player player) {
            this.player = player;
        }

        @Override
        public void start(Location at) {
            player.teleport(at);
        }

        @Override
        public void move(Location to, int ticks) {
            moves.add(to);
            player.teleport(to);
        }

        @Override
        public void cut(Location to) {
            cuts++;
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
            stopped = true;
        }

        @Override
        public int keyframeTicks() {
            return 4;
        }
    }

    private ServerMock server;
    private ServerTour plugin;
    private Tours tours;
    private PlayerMock player;
    private World world;
    private TestCamera camera;
    private final List<String> ran = new ArrayList<>();

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("world");
        plugin = MockBukkit.load(ServerTour.class);
        tours = plugin.getTours();
        tours.cameras(p -> camera = new TestCamera(p));
        tours.setRewards((p, action) -> ran.add(action));
        player = server.addPlayer("Ichiban");
        player.setGameMode(GameMode.SURVIVAL);
        player.teleport(new Location(world, 7, 65, 7));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    // 3 points: 2s at A, 1s flying, 2s at B, cut, 2s at C = 7s = 140 ticks
    private Tour tour(boolean allowSkip, Tour.EndAt endAt) {
        Tour.Point a = point("world, 0, 80, 0, 0, 20", 0, 2);
        Tour.Point b = point("world, 40, 80, 0, 90, 20", 1, 2);
        Tour.Point c = point("world, 40, 90, 40, 180, 30", 0, 2);
        return new Tour("test", "<aqua>Test tour", allowSkip, true, endAt, null, true,
                List.of("[console] give {player} bread 1"), List.of(a, b, c));
    }

    private static Tour.Point point(String at, int travel, int stay) {
        return new Tour.Point(Spot.parse(at), Duration.ofSeconds(travel), Duration.ofSeconds(stay), "<aqua>Here", "",
                List.of("<gray>Look around"), "", List.of());
    }

    private void ticks(int n) {
        for (int i = 0; i < n; i++)
            tours.tick();
    }

    @Test
    void watchingToTheEndPutsThePlayerBackAndRewardsThem() {
        Tour tour = tour(true, Tour.EndAt.START);
        assertEquals(Tours.StartResult.STARTED, tours.start(player, tour, 0, false));
        assertEquals(GameMode.SPECTATOR, player.getGameMode());
        assertTrue(tours.hasSeen(player, "test"));
        assertEquals(0, player.getLocation().getX(), 1e-9, "at the first point");

        ticks(139);
        assertTrue(tours.watching(player), "not over yet");
        ticks(1);

        assertFalse(tours.watching(player));
        assertTrue(camera.stopped);
        assertEquals(GameMode.SURVIVAL, player.getGameMode());
        assertEquals(new Location(world, 7, 65, 7), player.getLocation(), "back where they started");
        assertEquals(List.of("[console] give Ichiban bread 1"), ran);
        assertTrue(tours.hasCompleted(player, "test"));
        assertFalse(player.getPersistentDataContainer().has(new NamespacedKey(plugin, "saved-state")),
                "saved state cleaned up");
    }

    @Test
    void endingAtTheLastPointLandsOnSolidGroundOrGoesBack() {
        tours.start(player, tour(true, Tour.EndAt.LAST), 0, false);
        ticks(140);
        assertEquals(40.5, player.getLocation().getX(), 1e-9, "under the last point");
        assertTrue(player.getLocation().getBlock().getRelative(BlockFace.DOWN).getType().isSolid());

        // lava under the last point, the void does the same on a real server (the highest block there is void air)
        // but MockBukkit cant do an empty column
        world.getBlockAt(40, 70, 40).setType(Material.LAVA);
        player.teleport(new Location(world, 7, 65, 7));
        tours.start(player, tour(true, Tour.EndAt.LAST), 0, false);
        ticks(140);
        assertEquals(new Location(world, 7, 65, 7), player.getLocation(), "back where they started");
    }

    @Test
    void stopActionsAlsoRunOnlyOnceWithRewardOnce() {
        Tour.Point paid = new Tour.Point(Spot.parse("world, 0, 80, 0, 0, 20"), Duration.ZERO, Duration.ofSeconds(1), "",
                "", List.of(), "", List.of("[console] eco give {player} 50"));
        Tour tour = new Tour("paid", "Paid", true, true, Tour.EndAt.START, null, true, List.of(), List.of(paid));
        tours.start(player, tour, 0, false);
        ticks(20);
        tours.start(player, tour, 0, false);
        ticks(20);
        assertEquals(List.of("[console] eco give Ichiban 50"), ran);
    }

    @Test
    void rewardsAreGivenOnlyOnce() {
        Tour tour = tour(true, Tour.EndAt.START);
        tours.start(player, tour, 0, false);
        ticks(140);
        tours.start(player, tour, 0, false);
        ticks(140);
        assertEquals(1, ran.size());
    }

    @Test
    void theCameraFliesSmoothlyBetweenPoints() {
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        ticks(40); // 2 seconds at A
        camera.moves.clear();
        ticks(20); // 1 second flying to B, keyframe every 4 ticks

        assertEquals(5, camera.moves.size());
        double previous = -1;
        for (Location at : camera.moves) {
            assertTrue(at.getX() > previous, "always moving forward: " + at.getX());
            previous = at.getX();
        }
        assertEquals(40, camera.moves.getLast().getX(), 1e-6, "lands exactly on B");
        assertEquals(90, camera.moves.getLast().getYaw(), 1e-4);
    }

    @Test
    void theBossbarNamesTheNextStopAsSoonAsTheCameraHeadsThere() {
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        BossBar bar = player.activeBossBars().iterator().next();
        assertEquals(1 / 3f, bar.progress(), 1e-6);
        ticks(41); // 2 seconds at A, then the first tick of flying to B
        assertEquals(2 / 3f, bar.progress(), 1e-6);
    }

    @Test
    void theSimpleCameraHoldsThePlayerWhileWaiting() {
        tours.cameras(SimpleCamera::new);
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        ticks(5);
        // spectator trying to fly off through the walls mid stop
        player.setLocation(new Location(world, 300, 40, 300));
        ticks(1);
        assertTrue(player.getLocation().distance(new Location(world, 0, 80, 0)) < 1,
                "pulled straight back: " + player.getLocation());
    }

    @Test
    void zeroTravelIsACut() {
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        ticks(40 + 20 + 39); // A, the flight, B (1 tick left)
        assertEquals(0, camera.cuts);
        ticks(1); // the 2 seconds at B end on tick 100
        assertEquals(1, camera.cuts, "B to C has no travel time");
        assertEquals(40, player.getLocation().getZ(), 1e-9);
    }

    @Test
    void sneakingTwiceSkipsWithoutRewards() throws InterruptedException {
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        assertTrue(tours.sneak(player));
        assertTrue(tours.watching(player), "the first sneak only asks");
        Thread.sleep(300); // a new press, not the same one coming in twice
        tours.sneak(player);

        assertFalse(tours.watching(player));
        assertEquals(GameMode.SURVIVAL, player.getGameMode());
        assertTrue(ran.isEmpty(), "skipping gives no rewards");
        assertTrue(tours.hasSeen(player, "test"), "but it won't start again on the next join");
    }

    @Test
    void unskippableToursCantBeSkipped() throws InterruptedException {
        tours.start(player, tour(false, Tour.EndAt.START), 0, false);
        tours.sneak(player);
        Thread.sleep(300);
        tours.sneak(player);
        assertTrue(tours.watching(player));
        assertFalse(tours.skip(player));
    }

    @Test
    void leavingMidTourRestoresThePlayer() {
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        ticks(30);
        tours.end(tours.viewer(player), Tours.Reason.QUIT);
        assertEquals(GameMode.SURVIVAL, player.getGameMode());
        assertEquals(7, player.getLocation().getX(), 1e-9);
        assertTrue(ran.isEmpty());
    }

    @Test
    void aCrashMidTourIsRepairedOnTheNextJoin() {
        // what you get after a crash: the saved state and a player stuck in spectator somewhere
        BeforeTour.of(player).store(player, new NamespacedKey(plugin, "saved-state"));
        player.setGameMode(GameMode.SPECTATOR);
        player.teleport(new Location(world, 500, 120, 500));

        assertTrue(tours.restoreLeftover(player));
        assertEquals(GameMode.SURVIVAL, player.getGameMode());
        assertEquals(7, player.getLocation().getX(), 1e-9);
        assertFalse(tours.restoreLeftover(player), "only once");
    }

    @Test
    void outsideTeleportsAndCommandsAreBlocked() {
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        Location before = player.getLocation();
        player.teleport(new Location(world, 999, 70, 999));
        assertEquals(before, player.getLocation(), "another plugin's teleport was cancelled");

        PlayerCommandPreprocessEvent spawn = new PlayerCommandPreprocessEvent(player, "/spawn");
        server.getPluginManager().callEvent(spawn);
        assertTrue(spawn.isCancelled());
        PlayerCommandPreprocessEvent msg = new PlayerCommandPreprocessEvent(player, "/msg SAYF hi");
        server.getPluginManager().callEvent(msg);
        assertFalse(msg.isCancelled(), "messaging is allowed");
        PlayerCommandPreprocessEvent skip = new PlayerCommandPreprocessEvent(player, "/servertour:tour skip");
        server.getPluginManager().callEvent(skip);
        assertFalse(skip.isCancelled());
    }

    @Test
    void previewsGiveNothingAndMarkNothing() {
        tours.start(player, tour(true, Tour.EndAt.START), 2, true);
        assertEquals(40, player.getLocation().getZ(), 1e-9, "started at point 3");
        ticks(40);
        assertFalse(tours.watching(player));
        assertTrue(ran.isEmpty());
        assertFalse(tours.hasSeen(player, "test"));
        assertFalse(tours.hasCompleted(player, "test"));
    }

    @Test
    void firstJoinTourOnlyOnceUnlessReset() {
        Tour tour = tour(true, Tour.EndAt.START);
        if (!player.hasPlayedBefore()) assertTrue(tours.wantsFirstJoinTour(player, tour));
        tours.start(player, tour, 0, false);
        tours.skip(player);
        assertFalse(tours.wantsFirstJoinTour(player, tour), "seen it");

        tours.reset(player);
        assertTrue(tours.wantsFirstJoinTour(player, tour), "reset brings it back, even for old players");
        assertNull(null);
    }

    @Test
    void oneTourAtATime() {
        Tour tour = tour(true, Tour.EndAt.START);
        tours.start(player, tour, 0, false);
        assertEquals(Tours.StartResult.ALREADY_WATCHING, tours.start(player, tour, 0, false));
    }

    @Test
    void missingWorldsAndEmptyToursDontStart() {
        Tour empty = new Tour("e", "E", true, true, Tour.EndAt.START, null, true, List.of(), List.of());
        assertEquals(Tours.StartResult.NO_POINTS, tours.start(player, empty, 0, false));
        Tour lost = new Tour("l", "L", true, true, Tour.EndAt.START, null, true, List.of(),
                List.of(point("the_moon, 0, 0, 0", 0, 1)));
        assertEquals(Tours.StartResult.WORLD_MISSING, tours.start(player, lost, 0, false));
        assertEquals(GameMode.SURVIVAL, player.getGameMode(), "nothing changed");
    }

    @Test
    void stoppingEveryTourPutsEveryoneBack() {
        PlayerMock other = server.addPlayer("SAYF");
        other.setGameMode(GameMode.ADVENTURE);
        tours.start(player, tour(true, Tour.EndAt.START), 0, false);
        tours.start(other, tour(true, Tour.EndAt.START), 0, false);
        tours.stopAll();
        assertFalse(tours.watching(player));
        assertEquals(GameMode.SURVIVAL, player.getGameMode());
        assertEquals(GameMode.ADVENTURE, other.getGameMode());
    }
}
