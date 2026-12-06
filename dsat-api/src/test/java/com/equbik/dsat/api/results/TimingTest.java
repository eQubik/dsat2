package com.equbik.dsat.api.results;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TimingTest {

    @Test
    void durationIsTheMillisecondsBetweenTwoTimeStamps() {
        assertEquals(1500L, Timing.millisBetween("2026-01-01T10:00:00", "2026-01-01T10:00:01.500"));
        // LocalDateTime.toString drops zero seconds
        assertEquals(60_000L, Timing.millisBetween("2026-01-01T10:00", "2026-01-01T10:01"));
    }

    @Test
    void aClockThatWentBackIsZeroNotNegative() {
        assertEquals(0L, Timing.millisBetween("2026-01-01T10:00:01", "2026-01-01T10:00:00"));
    }

    @Test
    void anUnfinishedOrBrokenTimeIsNoDuration() {
        assertNull(Timing.millisBetween(null, "2026-01-01T10:00:00"));
        assertNull(Timing.millisBetween("2026-01-01T10:00:00", null));
        assertNull(Timing.millisBetween("not a time", "2026-01-01T10:00:00"));
    }

    @Test
    void aStepThatHasNotEndedHasNoDuration() {
        assertNull(new StepResult().getDurationMs());
    }

}
