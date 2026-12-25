package dev.momohub.carpet;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static dev.momohub.carpet.MapImageCheck.Decision.*;
import static org.junit.jupiter.api.Assertions.*;

class MapImageCheckTest {
    private static byte[] red() {
        byte[] pixels=new byte[128*128];
        Arrays.fill(pixels,(byte)113);
        return pixels;
    }

    @Test void oneWrongChunkBlocksLockForFiveSecondsThenNeedsANewMap() {
        var check=new MapImageCheck(red());
        byte[] colors=red();
        for(int z=64;z<80;z++) Arrays.fill(colors,z*128+64,z*128+80,(byte)101);
        assertEquals(WAIT,check.inspect(colors,700));
        assertEquals(256,check.differences());
        assertEquals(WAIT,check.inspect(colors,5699));
        assertEquals(REDRAW,check.inspect(colors,5700));
    }

    @Test void delayedUpdatesCanFinishWithoutConsumingAnotherMap() {
        var check=new MapImageCheck(red());
        assertEquals(WAIT,check.inspect(null,0));
        var colors=red();
        colors[99]=0;
        assertEquals(WAIT,check.inspect(colors,3200));
        colors[99]=113;
        assertEquals(LOCK,check.inspect(colors,5000));
    }

    @Test void incompleteMapCannotPassAndFreshMapHasItsOwnTimer() {
        var first=new MapImageCheck(red());
        assertEquals(WAIT,first.inspect(new byte[0],20));
        assertEquals(REDRAW,first.inspect(null,5020));
        var next=new MapImageCheck(red());
        assertEquals(WAIT,next.inspect(new byte[16384],6020));
        assertEquals(LOCK,next.inspect(red(),6150));
    }

    @Test void ignoreAirAndUncertainNorthEdgeButCheckFlatCarpetShading() {
        var expected=red();
        expected[25]=0;
        var colors=red();
        colors[25]=0;
        colors[26]=114;
        colors[25+128]=112;
        var check=new MapImageCheck(expected);
        assertEquals(LOCK,check.inspect(colors,0));
        colors[26+128]=112;
        assertEquals(WAIT,check.inspect(colors,5));
        assertEquals(1,check.differences());
    }

    @Test void emptyProjectionIsNotProofOfAValidMap() {
        assertThrows(IllegalArgumentException.class,()->new MapImageCheck(new byte[16384]));
    }
}
