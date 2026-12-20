package dev.momohub.ghast;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GhastOptionsTest {
    @Test void defaultsMatchStandalonePreferences() {
        var options = new GhastOptions();
        assertFalse(options.alwaysSprint);
        assertTrue(options.hideGhast);
    }
}
