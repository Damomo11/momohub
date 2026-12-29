package dev.momohub.account.runtime;

import static dev.momohub.Texts.t;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import dev.momohub.account.MicrosoftLogin;
import dev.momohub.account.AccountStore;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

/** Resolve the profile and multiplayer permissions off the render thread before swapping anything. */
public record ClientSession(User user, YggdrasilAuthenticationService authentication, UserApiService api,
                            UserApiService.UserProperties properties, ProfileResult profile) {
    public interface Target {
        void momohub$install(ClientSession session);
    }

    static ClientSession offline(Minecraft client, AccountStore.Profile account) {
        if (!account.offline()) throw new IllegalArgumentException("Expected an offline account");
        var auth = YggdrasilAuthenticationService.createOffline(client.getProxy());
        var user = new User(account.name(), account.id(), "", Optional.empty(), Optional.empty());
        return new ClientSession(user, auth, UserApiService.OFFLINE,
            UserApiService.OFFLINE_PROPERTIES, new ProfileResult(new GameProfile(account.id(), account.name())));
    }

    static ClientSession prepare(Minecraft client, MicrosoftLogin.Session login) throws Exception {
        var auth = new YggdrasilAuthenticationService(client.getProxy());
        var api = auth.createUserApiService(login.token());
        var properties = api.fetchProperties();
        var profile = client.services().sessionService().fetchProfile(login.id(), true);
        if (properties == null || profile == null || !profile.profile().id().equals(login.id()))
            throw new MicrosoftLogin.Failure(t("ui.could_not_verify_the_player_profile_try_again","无法验证玩家档案，请重试"));
        var user = new User(login.name(), login.id(), login.token(), Optional.empty(), Optional.empty());
        return new ClientSession(user, auth, api, properties, profile);
    }
}
