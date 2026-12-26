package dev.momohub;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.momohub.Automation.Task.*;

class AutomationTest {
    @Test void aTransferOwnsInteractionsUntilReleasedOrDisconnected() {
        var actions=new Automation();
        Object world=new Object(), player=new Object();
        actions.beginTick(world,player);
        assertTrue(actions.acquire(STORE));
        assertFalse(actions.acquire(TRADE));
        actions.release(TRADE);
        actions.beginTick(world,player);
        assertFalse(actions.acquire(CROSSBOW));
        assertTrue(actions.acquire(STORE));
        actions.release(STORE);
        actions.beginTick(world,player);
        assertTrue(actions.acquire(BEACON));
        actions.beginTick(new Object(),player);
        assertTrue(actions.acquire(CARPET));
        actions.reset();
        assertFalse(actions.owns(CARPET));
    }

    @Test void singleUseProtectsOnlyTheCurrentTickAndRespawnReleasesClaims() {
        var actions=new Automation();
        Object world=new Object(), player=new Object();
        actions.beginTick(world,player);
        assertTrue(actions.use(VAULT));
        assertFalse(actions.acquire(TRADE));
        actions.beginTick(world,player);
        assertTrue(actions.acquire(TRADE));
        actions.beginTick(world,new Object());
        assertTrue(actions.acquire(BUILDER));
    }
}
