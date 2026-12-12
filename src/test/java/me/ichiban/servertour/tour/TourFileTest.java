package me.ichiban.servertour.tour;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TourFileTest {

    @TempDir
    Path dir;

    private File file;
    private TourFile store;
    private World world;

    @BeforeEach
    void setUp() throws Exception {
        world = MockBukkit.mock().addSimpleWorld("world");
        file = dir.resolve("tours.yml").toFile();
        try (InputStream bundled = getClass().getResourceAsStream("/tours.yml")) {
            Files.copy(bundled, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        store = new TourFile(file, LoggerFactory.getLogger("TourStoreTest"));
        store.load();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void theExampleTourLoads() {
        Tour welcome = store.get("welcome");
        assertEquals(4, welcome.points().size());
        assertTrue(welcome.allowSkip());
        assertEquals(Tour.EndAt.START, welcome.endAt());
        assertEquals(Duration.ZERO, welcome.points().get(0).travel());
        assertEquals(Duration.ofSeconds(4), welcome.points().get(1).travel());
        assertEquals(Duration.ofSeconds(5), welcome.points().get(1).stay());
        assertEquals(2, welcome.finishActions().size());
        assertEquals(Duration.ofSeconds(5 + 3 * 9), welcome.length());
    }

    @Test
    void theEditorBuildsATourAndKeepsTheFileComments() throws Exception {
        assertTrue(store.create("market"));
        assertFalse(store.create("market"), "ids are unique");

        assertEquals(1, store.addPoint("market", new Location(world, 1, 70, 2, 90, 10)));
        assertEquals(2, store.addPoint("market", new Location(world, 30, 72, 2, -90, 20)));
        assertTrue(store.edit("market", 2, "title", "<gold>Fish stall"));
        assertTrue(store.edit("market", 2, "travel", "6s"));
        assertFalse(store.edit("market", 2, "stay", "a while"), "times are checked");
        assertTrue(store.setPoint("market", 1, new Location(world, 5, 71, 5, 0, 0)));
        assertFalse(store.removePoint("market", 9));

        // read it from the file again like after a restart
        TourFile fresh = new TourFile(file, LoggerFactory.getLogger("TourStoreTest"));
        fresh.load();
        Tour market = fresh.get("market");
        assertEquals(2, market.points().size());
        assertEquals("world, 5, 71, 5, 0, 0", market.points().get(0).at().format());
        assertEquals("<gold>Fish stall", market.points().get(1).title());
        assertEquals(Duration.ofSeconds(6), market.points().get(1).travel());
        assertEquals(Duration.ZERO, market.points().get(0).travel(), "the first point is a cut");
        assertTrue(Files.readString(file.toPath()).contains("The quickest way to build one is in-game"),
                "header comments survive saving");

        assertTrue(fresh.removePoint("market", 1));
        assertEquals(1, fresh.get("market").points().size());
        fresh.delete("market");
        assertNull(fresh.get("market"));
        assertEquals(4, fresh.get("welcome").points().size(), "other tours are untouched");
    }

    @Test
    void brokenPointsAreSkipped() throws Exception {
        Files.writeString(file.toPath(), """
                tours:
                  t:
                    points:
                      - at: "world, 1, 2, 3"
                      - at: "nowhere"
                      - at: "world, 4, 5, 6"
                        travel: soon
                """);
        store.load();
        Tour t = store.get("t");
        assertEquals(2, t.points().size());
        assertEquals(Duration.ofSeconds(3), t.points().get(1).travel(), "bad time falls back to 3s");
    }

    @Test
    void endAtCanBeALocation() throws Exception {
        Files.writeString(file.toPath(), """
                tours:
                  t:
                    end-at: "world, 0.5, 64, 0.5, 0, 0"
                    points: [{at: "world, 1, 2, 3"}]
                """);
        store.load();
        assertEquals(Tour.EndAt.SPOT, store.get("t").endAt());
    }

    @Test
    void aFileWithAMistakeIsNeverSavedOver() throws Exception {
        String broken = Files.readString(file.toPath()) + "\n\tbroken: [\n"; // yaml hates tabs
        Files.writeString(file.toPath(), broken);
        store.load();

        assertEquals(4, store.get("welcome").points().size(), "the tours already loaded keep working");
        assertThrows(IOException.class, () -> store.addPoint("welcome", new Location(world, 1, 70, 2)));
        assertThrows(IOException.class, () -> store.create("market"));
        assertEquals(broken, Files.readString(file.toPath()), "the file is untouched");
    }

    @Test
    void handEditsSurviveAnInGameEdit() throws Exception {
        Files.writeString(file.toPath(), Files.readString(file.toPath()).replace("Welcome tour", "Hello tour"));
        store.addPoint("welcome", new Location(world, 1, 70, 2));
        assertTrue(Files.readString(file.toPath()).contains("Hello tour"));
        assertEquals(5, store.get("welcome").points().size());
    }
}
