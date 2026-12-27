package com.krikbuzz.backend;

import static com.krikbuzz.backend.service.PredictionService.points;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PredictionPointsTest {
    @Test
    void exactIsTenAdjacentIsThree() {
        assertEquals(10, points("0-5", 5));
        assertEquals(3, points("0-5", 6));
        assertEquals(10, points("6-10", 10));
        assertEquals(10, points("11+", 11));
        assertEquals(0, points("0-5", 11));
    }
}
