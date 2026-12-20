package dev.momohub;

import dev.momohub.ghast.runtime.FlightServer;
import net.fabricmc.api.ModInitializer;

/** Common entrypoint so the optional server-side speed sync also loads on dedicated servers. */
public final class GhastServer implements ModInitializer {
    @Override public void onInitialize() {
        FlightServer.install();
    }
}
