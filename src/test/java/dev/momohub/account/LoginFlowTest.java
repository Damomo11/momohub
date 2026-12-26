package dev.momohub.account;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import net.lenni0451.commons.httpclient.HttpClient;
import net.lenni0451.commons.httpclient.HttpResponse;
import net.lenni0451.commons.httpclient.requests.HttpRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LoginFlowTest {
    @TempDir Path folder;

    /** Run the real provider library, with all network I/O replaced by synthetic responses. */
    private static final class Provider extends HttpClient {
        int prompts, refreshes;
        UUID id = UUID.randomUUID();
        private static final String TOKEN = """
            {"NotAfter":"2099-01-01T00:00:00Z","Token":"test","DisplayClaims":{
                "xdi":{"did":"device"},"xui":[{"uhs":"user"}],"xti":{"tid":"title"}}}
            """;

        @Override public HttpResponse execute(HttpRequest request) throws IOException {
            String response = switch (request.getClass().getSimpleName()) {
                case "MsaDeviceCodeRequest" -> {
                    prompts++;
                    yield """
                        {"expires_in":600,"interval":5,"device_code":"test","user_code":"EXAMPLE",
                         "verification_uri":"https://www.microsoft.com/link"}
                        """;
                }
                case "MsaDeviceCodeTokenRequest" -> """
                    {"expires_in":3600,"access_token":"test","refresh_token":"initial"}
                    """;
                case "MsaRefreshTokenRequest" -> {
                    refreshes++;
                    yield """
                        {"expires_in":3600,"access_token":"test","refresh_token":"rotated"}
                        """;
                }
                case "XblDeviceAuthenticateRequest" -> TOKEN;
                case "XblSisuAuthorizeRequest" -> """
                    {"UserToken":%s,"TitleToken":%s,"AuthorizationToken":%s}
                    """.formatted(TOKEN, TOKEN, TOKEN);
                case "MinecraftLauncherLoginRequest" -> """
                    {"expires_in":3600,"token_type":"Bearer","access_token":"test-session"}
                    """;
                case "MinecraftProfileRequest" -> """
                    {"id":"%s","name":"TestPlayer"}
                    """.formatted(id.toString().replace("-", ""));
                default -> throw new AssertionError(request.getClass().getSimpleName());
            };
            return new HttpResponse(request.getURL(), 200, response.getBytes(StandardCharsets.UTF_8),
                Map.of("Content-Type", List.of("application/json")));
        }
    }

    @Test void addOnceThenRefreshSilently() throws Exception {
        var provider = new Provider();
        var store = new AccountStore(folder);
        var first = MicrosoftLogin.login(provider, store, null, code -> assertEquals("EXAMPLE", code), true);
        assertEquals("initial", store.grant(first.id()));
        assertEquals(0, provider.refreshes);
        var next = MicrosoftLogin.login(provider, store, first.id(), null, false);
        assertEquals(first.id(), next.id());
        assertEquals("rotated", store.grant(first.id()));
        assertEquals("test-session", next.token());
        assertEquals(1, provider.prompts);
        assertEquals(1, provider.refreshes);
    }

    @Test void wrongAccountCannotReplaceGrant() throws Exception {
        var provider = new Provider();
        var store = new AccountStore(folder);
        UUID expected = UUID.randomUUID();
        store.save(expected, "Original", "unchanged", true);
        assertThrows(MicrosoftLogin.Failure.class, () -> MicrosoftLogin.login(provider, store, expected, null, false));
        assertEquals("unchanged", store.grant(expected));
        assertNull(store.find(provider.id));
    }

    @Test void temporaryAuthorizationStaysInMemoryAfterSilentRefresh() throws Exception {
        var provider = new Provider();
        var store = new AccountStore(folder);
        var first = MicrosoftLogin.login(provider, store, null, code -> {}, false);
        MicrosoftLogin.login(provider, store, first.id(), null, true);
        assertFalse(store.find(first.id()).persisted());
        assertEquals("rotated", store.grant(first.id()));
        try (var files = java.nio.file.Files.list(folder)) { assertEquals(0, files.count()); }
    }
}
