package deim.urv.cat.homework2.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import org.junit.jupiter.api.Test;

class UserSessionTest {

    private static UserSession loggedIn(String header) {
        UserSession session = new UserSession();
        session.login(1L, "sob", header);
        return session;
    }

    @Test
    void startsAnonymous() {
        UserSession session = new UserSession();
        assertFalse(session.isAuthenticated());
        assertNull(session.getUsername());
        assertNull(session.getCustomerId());
        assertNull(session.getAuthorizationHeader());
    }

    @Test
    void loginStoresTheUserAndLogoutForgetsEverything() {
        UserSession session = loggedIn("Basic a");
        assertTrue(session.isAuthenticated());
        assertEquals("sob", session.getUsername());
        assertEquals(Long.valueOf(1), session.getCustomerId());
        assertEquals("Basic a", session.getAuthorizationHeader());

        session.logout();

        assertFalse(session.isAuthenticated());
        assertNull(session.getUsername());
        assertNull(session.getAuthorizationHeader());
    }

    @Test
    void logoutIfOnlyEndsTheLoginThatSentThatHeader() {
        UserSession session = loggedIn("Basic new");
        session.logoutIf(null);
        session.logoutIf("Basic old");
        assertTrue(session.isAuthenticated());

        session.logoutIf("Basic new");
        assertFalse(session.isAuthenticated());
    }

    @Test
    void survivesSessionSerialization() throws IOException, ClassNotFoundException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(loggedIn("Basic a"));
        }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            UserSession copy = (UserSession) in.readObject();
            assertEquals("sob", copy.getUsername());
            assertEquals("Basic a", copy.getAuthorizationHeader());
        }
    }
}
