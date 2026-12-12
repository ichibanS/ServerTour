package me.ichiban.servertour.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DurationsTest {

    @Test
    void halfSecondsAndPlainNumbersWork() {
        assertEquals(Duration.ofMillis(2500), Durations.parse("2.5s"));
        assertEquals(Duration.ofSeconds(4), Durations.parse("4"), "just a number is seconds");
        assertEquals(Duration.ofSeconds(90), Durations.parse("1m30s"));
        assertNull(Durations.parse("soon"));
        assertNull(Durations.parse("4s later"));
        assertNull(Durations.parse("0s"));
    }

    @Test
    void infoShowsTheSameTimeYouTyped() {
        for (String time : new String[]{"4s", "2.5s", "1m30s", "2m", "1h"})
            assertEquals(time, Durations.format(Durations.parse(time)));
        assertEquals("0s", Durations.format(Duration.ZERO));
    }
}
