package com.experiencecore.shared;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ExperienceMathTest {

    @Test
    void shouldCalculateRoundedDelta() {
        long delta = ExperienceMath.calculateGameDelta(10, 1.5D, 5, 2);
        Assertions.assertEquals(38L, delta);
    }

    @Test
    void shouldRejectZeroWinnerCount() {
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> ExperienceMath.calculateGameDelta(10, 1.0D, 5, 0));
    }
}
