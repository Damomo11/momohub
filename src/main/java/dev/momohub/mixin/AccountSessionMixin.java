package dev.momohub.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import dev.momohub.account.runtime.ClientSession;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import org.spongepowered.asm.mixin.*;

@Mixin(Minecraft.class)
abstract class AccountSessionMixin implements ClientSession.Target {
    @Shadow @Final @Mutable private User user;
    @Shadow @Final @Mutable private UserApiService userApiService;
    @Shadow @Final @Mutable private CompletableFuture<ProfileResult> profileFuture;
    @Shadow @Final @Mutable private CompletableFuture<UserApiService.UserProperties> userPropertiesFuture;
    @Shadow @Final @Mutable private ProfileKeyPairManager profileKeyPairManager;
    @Shadow @Final @Mutable private ClientTelemetryManager telemetryManager;
    @Shadow @Final @Mutable private PlayerSocialManager playerSocialManager;
    @Shadow private ReportingContext reportingContext;
    // friends: @Shadow @Final @Mutable private net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler remoteFriendListUpdateHandler;

    @Override public void momohub$install(ClientSession next) {
        Minecraft client = (Minecraft)(Object)this;
        var keys = ProfileKeyPairManager.create(next.api(), next.user(), client.gameDirectory.toPath());
        var reports = ReportingContext.create(ReportEnvironment.local(), next.api());
        var telemetry = new ClientTelemetryManager(client, next.api(), next.user());
        var previous = telemetryManager;
        // friends: var service = next.authentication().createFriendsService(next.user().getAccessToken());
        // friends: var handler = new net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler(service, client);
        // friends: var oldHandler = remoteFriendListUpdateHandler;
        // friends: remoteFriendListUpdateHandler = handler;
        user = next.user();
        userApiService = next.api();
        profileFuture = CompletableFuture.completedFuture(next.profile());
        userPropertiesFuture = CompletableFuture.completedFuture(next.properties());
        profileKeyPairManager = keys;
        reportingContext = reports;
        telemetryManager = telemetry;
        playerSocialManager = new PlayerSocialManager(client, next.api());
        // friends: oldHandler.close();
        // friends: if (playerSocialManager.isFriendListEnabled()) handler.start();
        previous.close();
    }
}
