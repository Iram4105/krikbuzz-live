package com.krikbuzz.backend;

import static com.krikbuzz.backend.service.PredictionService.points;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PredictionPointsTest {
    @Test
    void everyBucketScoresExactAdjacentAndIncorrectResults() {
        assertEquals(10, points("0-5", 0));
        assertEquals(10, points("0-5", 5));
        assertEquals(3, points("0-5", 6));
        assertEquals(0, points("0-5", 11));

        assertEquals(3, points("6-10", 5));
        assertEquals(10, points("6-10", 6));
        assertEquals(10, points("6-10", 10));
        assertEquals(3, points("6-10", 11));

        assertEquals(0, points("11+", 5));
        assertEquals(3, points("11+", 10));
        assertEquals(10, points("11+", 11));
        assertEquals(10, points("11+", 100));
    }

    @Test
    void rejectsUnknownBucketAndNegativeRuns() {
        assertThrows(IllegalArgumentException.class, () -> points("unknown", 5));
        assertThrows(IllegalArgumentException.class, () -> points("0-5", -1));
    }
}
