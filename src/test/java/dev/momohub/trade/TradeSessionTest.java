package dev.momohub.trade;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradeSessionTest {
    @Test void onlyRequestedMenuCanConsumeOneMatchingOffer() {
        var s=new TradeSession();
        Object menu=new Object();
        assertFalse(s.consume(menu,2,2));
        s.request();
        s.opened(menu);
        assertFalse(s.consume(menu,2,3));
        assertFalse(s.consume(new Object(),2,2));
        assertTrue(s.consume(menu,2,2));
        assertFalse(s.consume(menu,2,2));
        s.request();
        s.cancel();
        s.opened(menu);
        assertFalse(s.consume(menu,2,2));
    }

    @Test void switchingServerDropsDelayedActionsAndQueueEvenIfContainerIdsRepeat() {
        var s=new TradeSession();
        Object player=new Object(), server=new Object();
        s.attach(server,player);
        s.enqueue(UUID.randomUUID());
        s.request();
        s.delayDrop();
        s.attach(server,player);
        assertEquals(1,s.size());
        s.attach(new Object(),player);
        assertEquals(0,s.size());
        assertFalse(s.pending());
        for(int i=0;i<6;i++) assertFalse(s.dropDue());
        s.request();
        var menu=new Object();
        s.opened(menu);
        assertTrue(s.consume(menu,1,1));
        s.delayDrop();
        for(int i=0;i<4;i++) assertFalse(s.dropDue());
        assertTrue(s.dropDue());
        s.request();
        s.attach(server,new Object());
        assertFalse(s.pending());
    }

    @Test void manualUseAlsoProtectsAgainstOffersArrivingBeforeNextAutoOpen() {
        var s=new TradeSession();
        s.request();
        s.manualUse();
        assertFalse(s.pending());
        s.opened(new Object());
        for(int i=0;i<20;i++) assertTrue(s.waitForManualUse());
        assertFalse(s.waitForManualUse());
        s.manualUse();
        s.clear();
        assertFalse(s.waitForManualUse());
    }

    @Test void pausingKeepsQueueButDoesNotRunOldActionsOnResume() {
        var s=new TradeSession();
        s.enqueue(UUID.randomUUID());
        s.request();
        s.delayDrop();
        s.pause();
        assertFalse(s.pending());
        assertEquals(1,s.size());
        for(int i=0;i<6;i++) assertFalse(s.dropDue());
    }
}
