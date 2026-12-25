package dev.momohub.players.runtime;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LabelLayoutTest {
    @Test void textAlignsToPhysicalPixelsAtDifferentGuiScales() {
        for (int guiScale : new int[]{1, 2, 3, 4}) {
            var layout = LabelLayout.fit(233.37f, 120.63f, 312, 84, 1920/guiScale, 1080/guiScale, guiScale, 100);
            assertEquals(2, layout.scale()*guiScale, 0.001);
            assertEquals(Math.round(layout.center()*guiScale), layout.center()*guiScale, 0.001);
            assertEquals(Math.round(layout.top()*guiScale), layout.top()*guiScale, 0.001);
        }
    }

    @Test void tagScalesAroundItsBottomCenter() {
        for (int percent : new int[]{50, 75, 100, 135, 200}) {
            var tag = LabelLayout.fit(480, 320, 304, 80, 960, 540, 2, percent);
            assertEquals(percent / 100f, tag.scale(), 0.001);
            assertEquals(480, tag.center());
            assertEquals(320, tag.top() + 80 * tag.scale(), 0.001);
        }
    }

    @Test void labelAlreadyAtScreenLimitCanStillShrink() {
        var full = LabelLayout.fit(160, 120, 760, 233, 320, 180, 3, 100);
        var small = LabelLayout.fit(160, 120, 760, 233, 320, 180, 3, 50);
        assertEquals(full.scale() * 0.5f, small.scale(), 0.001);
    }

    @Test void longEnchantNamesAndManyLevelsStayOnScreen() {
        for (int x : new int[]{0, 160, 319}) {
            var layout = LabelLayout.fit(x, 12, 760, 233, 320, 180, 3, 200);
            float half = layout.scale()*380;
            assertTrue(layout.center()-half >= 1 && layout.center()+half <= 319);
            assertTrue(layout.top() >= 1 && layout.top()+233*layout.scale() < 90);
        }
    }
}
