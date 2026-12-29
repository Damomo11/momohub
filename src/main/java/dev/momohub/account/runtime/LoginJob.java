package dev.momohub.account.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.account.MicrosoftLogin;
import dev.momohub.platform.ScreenCompat;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.Screen;

/** Results belong only to the initiating screen and original session. */
final class LoginJob {
    private final Minecraft client = Minecraft.getInstance();
    private final User original = client.getUser();
    private final Screen owner;
    private final Thread worker;
    private boolean cancelled;

    LoginJob(Screen owner, UUID expected, boolean remember, Consumer<String> code, Consumer<MicrosoftLogin.Failure> completed) {
        this.owner = owner;
        worker = Thread.ofVirtual().name("MomoHub Microsoft login").start(() -> {
            try {
                var login = MicrosoftLogin.login(Accounts.store, expected, code == null ? null :
                    value -> client.execute(() -> { if (active()) code.accept(value); }), remember);
                var session = ClientSession.prepare(client, login);
                client.execute(() -> {
                    if (!active()) return;
                    ((ClientSession.Target)client).momohub$install(session);
                    completed.accept(null);
                });
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
            } catch (Exception | LinkageError error) {
                // Never pass a provider response, token or device code into a log or toast.
                var failure = error instanceof MicrosoftLogin.Failure f ? f :
                    new MicrosoftLogin.Failure(t("ui.sign_in_service_unavailable_try_again_later","登录服务不可用，请稍后重试"),
                        error instanceof com.mojang.authlib.exceptions.AuthenticationUnavailableException);
                client.execute(() -> { if (active()) completed.accept(failure); });
            }
        });
    }

    private boolean active() {
        return !cancelled && ScreenCompat.current(client) == owner && client.getUser() == original
            && client.level == null && client.getConnection() == null;
    }

    void cancel() {
        cancelled = true;
        worker.interrupt();
    }
}
