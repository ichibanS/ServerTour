package me.ichiban.servertour.tour;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SpotTest {

    private ServerMock server;
    private World world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("world");
        world.setSpawnLocation(100, 64, -200);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void absoluteLocations() {
        Location at = Spot.parse("world, 10.5, 70, -3, 90, 15").resolve();
        assertEquals(10.5, at.getX());
        assertEquals(70, at.getY());
        assertEquals(-3, at.getZ());
        assertEquals(90, at.getYaw());
        assertEquals(15, at.getPitch());
        assertEquals(world, at.getWorld());
    }

    @Test
    void spawnRelativeLocationsFollowTheSpawn() {
        Location at = Spot.parse("spawn, ~0, ~14, ~-18, 0, 30").resolve();
        assertEquals(100.5, at.getX());
        assertEquals(78, at.getY());
        assertEquals(-217.5, at.getZ());
        assertEquals(30, at.getPitch());
    }

    @Test
    void spacesWorkTooAndYawPitchAreOptional() {
        Location at = Spot.parse("world 1 2 3").resolve();
        assertEquals(1, at.getX());
        assertEquals(0, at.getYaw());
    }

    @Test
    void missingWorldsResolveToNothing() {
        assertNull(Spot.parse("nether_2, 0, 0, 0").resolve());
    }

    @Test
    void mistakesAreExplained() {
        assertThrows(IllegalArgumentException.class, () -> Spot.parse("world, 1, 2"));
        assertThrows(IllegalArgumentException.class, () -> Spot.parse("world, a, 2, 3"));
        assertThrows(IllegalArgumentException.class, () -> Spot.parse(""));
    }

    @Test
    void formatRoundTrips() {
        Spot spot = Spot.parse("spawn, ~0, ~14.25, ~-18, -90, 30");
        assertEquals("spawn, ~0, ~14.25, ~-18, -90, 30", spot.format());
        assertEquals(spot, Spot.parse(spot.format()));
        assertEquals("world, 1.23, 64, -5, 45.5, 10", Spot.of(new Location(world, 1.2345, 64, -5, 45.5f, 10)).format());
    }
}
