package dev.momohub.account.runtime;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import dev.momohub.account.MicrosoftLogin;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

/** Resolve the profile and multiplayer permissions off the render thread before swapping anything. */
public record ClientSession(User user, YggdrasilAuthenticationService authentication, UserApiService api,
                            UserApiService.UserProperties properties, ProfileResult profile) {
    public interface Target {
        void momohub$install(ClientSession session);
    }

    static ClientSession prepare(Minecraft client, MicrosoftLogin.Session login) throws Exception {
        var auth = new YggdrasilAuthenticationService(client.getProxy());
        var api = auth.createUserApiService(login.token());
        var properties = api.fetchProperties();
        var profile = client.services().sessionService().fetchProfile(login.id(), true);
        if (properties == null || profile == null || !profile.profile().id().equals(login.id()))
            throw new MicrosoftLogin.Failure("无法验证玩家档案，请重试");
        var user = new User(login.name(), login.id(), login.token(), Optional.empty(), Optional.empty());
        return new ClientSession(user, auth, api, properties, profile);
    }
}
