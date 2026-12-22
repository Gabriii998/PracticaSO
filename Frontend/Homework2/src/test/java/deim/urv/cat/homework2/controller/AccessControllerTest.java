package deim.urv.cat.homework2.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import deim.urv.cat.homework2.client.PromptClients;
import deim.urv.cat.homework2.client.StubBackend;
import deim.urv.cat.homework2.session.UserSession;
import jakarta.mvc.Models;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What a 401 from the Backend does to the session. */
class AccessControllerTest {

    private StubBackend backend;
    private final PromptController controller = new PromptController();
    private final UserSession session = new UserSession();

    @BeforeEach
    void start() throws IOException {
        backend = new StubBackend();
        backend.status = 401;
        backend.body = "";
        controller.prompts = PromptClients.open(backend.url());
        controller.userSession = session;
        controller.models = mock(Models.class);
    }

    @AfterEach
    void stop() {
        backend.close();
    }

    private void assertSentToLogin(Response response) {
        assertEquals("redirect:/login?reason=private&returnUrl=%2Fprompts%2F2", response.getEntity());
    }

    @Test
    void credentialsTheBackendNoLongerAcceptsAreDropped() {
        session.login(1L, "sob", "Basic old");
        assertSentToLogin(controller.show("2"));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void aLateAnonymousAnswerKeepsANewLogin() {
        backend.onRequest = () -> session.login(1L, "sob", "Basic new");
        assertSentToLogin(controller.show("2"));
        assertTrue(session.isAuthenticated());
    }

    @Test
    void aLateAnswerForOldCredentialsKeepsANewLogin() {
        session.login(1L, "sob", "Basic old");
        backend.onRequest = () -> session.login(1L, "sob", "Basic new");
        assertSentToLogin(controller.show("2"));
        assertEquals("Basic new", session.getAuthorizationHeader());
    }
}
