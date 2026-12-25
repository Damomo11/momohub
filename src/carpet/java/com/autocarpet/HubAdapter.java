package com.autocarpet;

import com.autocarpet.carto.CartographerModule;
import com.autocarpet.carto.SchematicQueue;
import com.autocarpet.util.BlockActions;
import com.autocarpet.util.Rotations;
import dev.momohub.carpet.CarpetOptions;
import dev.momohub.carpet.CarpetSession;
import static dev.momohub.carpet.CarpetOptions.Value.*;

public final class HubAdapter implements CarpetSession.Engine {
    private final CartographerModule module=new CartographerModule();
    private final MapReview review=new MapReview(module);
    private boolean started;

    @Override public void installPlatform() { SchematicQueue.installPlatform(); }
    @Override public void checkWorld() { module.checkWorld(); }
    @Override public boolean running() { return module.isEnabled(); }
    @Override public void stop() {
        review.reset();
        if(running()) module.toggle();
    }

    @Override public void start(CarpetOptions options) {
        review.reset();
        module.printRange.set(options.get(COLUMNS));
        module.printerRange.set(options.get(REACH));
        module.printerCount.set(options.get(BATCH));
        module.extraSupply.set(options.get(SUPPLY));
        module.pauseTicks.set(options.get(BETWEEN_MAPS));
        module.actionDelay.set(options.get(ACTION));
        module.placeTimeout.set(options.get(RETRY));
        module.restartDelay.set(options.get(RESTART));
        module.autoName.set(options.nameMaps);
        module.printerNearest.set(options.nearest);
        module.turning.set(options.followWalking);
        if(started) module.initSetting.set(true);
        module.toggle();
        started=true;
    }

    @Override public void tick(boolean screenOpen) {
        if(review.waiting(screenOpen)) return;
        if(!screenOpen) {
            if(module.isWalkingState()) Rotations.tick();
            BlockActions.tickBreaking();
        }
        var before=module.debugState();
        module.onTick();
        if(before==CartographerModule.State.DRAW && module.debugState()==CartographerModule.State.LOCK)
            review.begin();
    }
}
