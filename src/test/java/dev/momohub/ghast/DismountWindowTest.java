package dev.momohub.ghast;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DismountWindowTest {
    @Test void directPacketSurvivesOnlyTwoComparisons() {
        var w = new DismountWindow();
        assertTrue(w.deferComparison());
        assertTrue(w.deferComparison());
        assertFalse(w.deferComparison());
    }

    @Test void confirmationImmediatelyEndsPrediction() {
        var w = new DismountWindow();
        w.confirm();
        assertFalse(w.deferComparison());
        for (int i = 0; i < 10; i++) assertFalse(w.expiredThisTick());
    }

    @Test void silentRejectionAllowsOnlyOneRollback() {
        var w = new DismountWindow();
        for (int i = 0; i < 4; i++) assertFalse(w.expiredThisTick());
        assertTrue(w.expiredThisTick());
        assertFalse(w.expiredThisTick());
        assertFalse(w.deferComparison());
    }
}
