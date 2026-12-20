package dev.momohub.ghast;

import org.junit.jupiter.api.Test;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.junit.jupiter.api.Assertions.*;

class DoubleTapDismountDetectorTest {
    private final DoubleTapDismountDetector detector = new DoubleTapDismountDetector();
    private boolean press(long ms) { return detector.update(true, MILLISECONDS.toNanos(ms)); }
    private boolean release(long ms) { return detector.update(false, MILLISECONDS.toNanos(ms)); }

    @Test void exactLimitsAndNoRepeats() {
        assertFalse(press(0));
        assertFalse(press(100));
        assertFalse(release(200));
        assertTrue(press(500));
        assertFalse(press(501));
        assertFalse(release(510));
        assertFalse(press(520));
    }

    @Test void holdingOneNanosecondTooLongInvalidatesTap() {
        press(0);
        assertFalse(detector.update(false, MILLISECONDS.toNanos(200) + 1));
        assertFalse(press(201));
    }

    @Test void longClimbThenShortPressStartsNewSequence() {
        press(0);
        assertFalse(release(2000));
        assertFalse(press(2010));
        release(2030);
        assertTrue(press(2050));
    }

    @Test void oneNanosecondPastWindowIsTooLate() {
        press(0);
        release(50);
        assertFalse(detector.update(true, MILLISECONDS.toNanos(350) + 1));
    }

    @Test void expiredWindowStartsFreshTap() {
        press(0);
        release(30);
        assertFalse(press(331));
        release(360);
        assertTrue(press(385));
    }

    @Test void dismountClearsTap() {
        press(10);
        release(40);
        detector.reset(false);
        assertFalse(press(60));
    }

    @Test void screenOrFocusLossClearsArmedTapAndIgnoresHeldKey() {
        press(0);
        release(30);
        detector.reset(true);
        assertFalse(press(40));
        release(50);
        assertFalse(press(60));
    }
}
