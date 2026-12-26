package dev.momohub.account;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import net.lenni0451.commons.httpclient.HttpClient;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.java.JavaAuthManager;
import net.raphimc.minecraftauth.msa.exception.MsaRequestException;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.service.impl.DeviceCodeMsaAuthService;

/** A new token chain per switch, including when Minecraft rejected a still unexpired token. */
public final class MicrosoftLogin {
    public record Session(UUID id, String name, String token) {
        @Override public String toString() { return "Session[" + id + "]"; }
    }
    public static final class Failure extends Exception {
        public final boolean temporary;
        public Failure(String message) { this(message, false); }
        public Failure(String message, boolean temporary) {
            super(message);
            this.temporary = temporary;
        }
    }

    public static Session login(AccountStore store, UUID expected, Consumer<String> showCode, boolean remember)
            throws Failure, InterruptedException {
        return login(MinecraftAuth.createHttpClient("MomoHub/1.0"), store, expected, showCode, remember);
    }

    static Session login(HttpClient http, AccountStore store, UUID expected, Consumer<String> showCode, boolean remember)
            throws Failure, InterruptedException {
        try {
            var builder = JavaAuthManager.create(http);
            JavaAuthManager auth;
            String previous = null;
            if (showCode != null) {
                Consumer<MsaDeviceCode> callback = code -> showCode.accept(code.getUserCode());
                auth = builder.login(DeviceCodeMsaAuthService::new, callback);
            } else {
                try { previous = store.grant(expected); }
                catch (IOException unavailable) { throw new Failure("请重新授权此账号"); }
                auth = builder.login(previous);
            }
            var profile = auth.getMinecraftProfile().getUpToDate();
            verify(expected, profile.getId());
            String refresh = auth.getMsaToken().getCached().getRefreshToken();
            if (refresh == null) refresh = previous;
            if (refresh == null || refresh.isBlank()) throw new Failure("未获得自动登录授权");
            if (Thread.interrupted()) throw new InterruptedException();
            synchronized (store) {
                if (Thread.interrupted()) throw new InterruptedException();
                if (showCode == null) {
                    var original = store.find(expected);
                    if (original == null) throw new Failure("此账号已移除");
                    remember = original.persisted();
                }
                if (!store.save(profile.getId(), profile.getName(), refresh, remember))
                    throw new Failure("无法清除旧凭据，请检查文件权限");
            }
            return new Session(profile.getId(), profile.getName(), auth.getMinecraftToken().getCached().getToken());
        } catch (MsaRequestException rejected) {
            if (rejected.getResponse().getStatusCode() >= 500)
                throw new Failure("微软登录服务暂时不可用", true);
            throw new Failure("微软授权已失效或被取消，请重新授权");
        } catch (TimeoutException timeout) {
            throw new Failure("授权超时，请重试");
        } catch (net.lenni0451.commons.httpclient.exceptions.HttpRequestException error) {
            throw new Failure("登录失败，请检查 Xbox 账号和游戏资格", error.getResponse().getStatusCode() >= 500);
        } catch (IOException error) {
            throw new Failure("无法连接登录服务，请检查网络", true);
        }
    }

    static void verify(UUID expected, UUID actual) throws Failure {
        if (actual == null || (expected != null && !expected.equals(actual)))
            throw new Failure("账号不匹配，请授权原来的账号");
    }
}
