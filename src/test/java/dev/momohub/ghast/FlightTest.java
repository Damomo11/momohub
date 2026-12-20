package dev.momohub.ghast;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.momohub.ghast.FlightPreset.*;

class FlightTest {
    private static final double EPS = 1e-10;

    @Test void lockedPreset() {
        assertEquals(7.1, HORIZONTAL);
        assertEquals(7.1, VERTICAL);
        assertTrue(SPRINT);
        assertEquals(1.8, MULTIPLIER);
        assertEquals(1.00, DAMPING);
        assertEquals(0.8, RETAIN);
        assertEquals(300, WINDOW_MS);
        assertEquals(200, MAX_TAP_HOLD_MS);
        assertTrue(HINT);
    }

    private FlightMotion cruise(boolean always, boolean key) {
        FlightMotion v = FlightMotion.ZERO;
        for (int i = 0; i < 150; ++i) v = v.step(0, 1, 0, 1, always, key);
        return v;
    }

    @Test void baseSpeed() {
        var v = cruise(false, false);
        assertEquals(7.1, v.z() * 20, EPS);
        assertEquals(7.1, v.y() * 20, EPS);
    }

    @Test void alwaysSprintWithoutKeyBoostsBothAxes() {
        assertEquals(1.8, boost(true, false));
        var v = cruise(true, false);
        assertEquals(12.78, v.z() * 20, EPS);
        assertEquals(12.78, v.y() * 20, EPS);
        assertEquals(v, cruise(false, true));
        assertEquals(v, cruise(true, true));
    }

    @Test void sprintReleaseReturnsToBase() {
        FlightMotion v = cruise(false, true);
        for (int i = 0; i < 150; ++i) v = v.step(0, 1, 0, 1, false, false);
        assertEquals(7.1, v.z() * 20, EPS);
        assertEquals(7.1, v.y() * 20, EPS);
    }

    @Test void yawOnlyNeverProducesVerticalMovement() {
        // Only yaw is accepted by the movement API. Inclining the view cannot affect it.
        for (int yaw = -180; yaw <= 180; yaw++) {
            var v = FlightMotion.ZERO.step(yaw, 1, 0, 0, true, false);
            assertEquals(0, v.y());
            assertEquals(-Math.sin(Math.toRadians(yaw)) * 0.1278, v.x(), EPS);
            assertEquals(Math.cos(Math.toRadians(yaw)) * 0.1278, v.z(), EPS);
        }
    }

    @Test void diagonalStrafeAndDive() {
        var v = FlightMotion.ZERO.step(0, 1, 1, -1, false, false);
        assertTrue(v.x() > 0 && v.z() > 0);
        assertEquals(0.071, Math.hypot(v.x(), v.z()), EPS);
        assertEquals(-0.071, v.y(), EPS);
    }

    @Test void brakeRetainsEightyPercentThenStops() {
        var v = new FlightMotion(0.5, -0.5, 0.5);
        v = v.step(0, 0, 0, 0, true, false);
        assertEquals(new FlightMotion(0.4, -0.4, 0.4), v);
        for (int i = 0; i < 50; i++) v = v.step(0, 0, 0, 0, false, false);
        assertEquals(FlightMotion.ZERO, v);
    }

    @Test void serverLimitMatchesFlightAndClampsForgedValues() {
        assertEquals(Math.hypot(7.1, 7.1) / 20, limit(false, false), EPS);
        double max = Math.hypot(12.78, 12.78) / 20;
        assertEquals(max, limit(false, true), EPS);
        assertEquals(max, limit(true, false), EPS);
        assertEquals(max * max, allowance(9999), EPS);
        for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, -1, 0})
            assertEquals(0, allowance(invalid));
    }
}
