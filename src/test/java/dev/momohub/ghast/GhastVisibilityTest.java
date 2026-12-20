package dev.momohub.ghast;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.momohub.ghast.GhastVisibility.shouldHide;

class GhastVisibilityTest {
    @Test void pitchBoundaryAndLookingUp() {
        for (float pitch : new float[] {-90, 0, Math.nextDown(20f), Float.NaN})
            assertFalse(shouldHide(true, true, true, pitch));
        assertTrue(shouldHide(true, true, true, 20));
        assertTrue(shouldHide(true, true, true, 90));
    }

    @Test void otherMountsAlwaysStayVisible() {
        assertFalse(shouldHide(true, true, false, 90));
    }

    @Test void switchAndFirstPersonBothRequired() {
        assertFalse(shouldHide(false, true, true, 90));
        assertFalse(shouldHide(true, false, true, 90));
        assertFalse(shouldHide(false, false, true, 90));
    }
}
