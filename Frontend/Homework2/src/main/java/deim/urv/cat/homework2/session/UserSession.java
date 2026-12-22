package deim.urv.cat.homework2.session;

import jakarta.enterprise.context.SessionScoped;
import jakarta.inject.Named;
import java.io.Serializable;

/**
 * Who is logged in. Lives in the server-side HTTP session only.
 *
 * <p>Requests of the same session can run at the same time, so the state is one
 * immutable value: readers never see the fields of two different logins.
 */
@SessionScoped
@Named("userSession")
public class UserSession implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final class Login implements Serializable {

        private static final long serialVersionUID = 1L;

        private final Long customerId;
        private final String username;
        // Sent to the Backend on the user's behalf: never put it in a view or a log.
        private final String authorizationHeader;

        private Login(Long customerId, String username, String authorizationHeader) {
            this.customerId = customerId;
            this.username = username;
            this.authorizationHeader = authorizationHeader;
        }
    }

    private static final Login ANONYMOUS = new Login(null, null, null);

    private volatile Login current = ANONYMOUS;

    public synchronized void login(Long customerId, String username, String authorizationHeader) {
        current = new Login(customerId, username, authorizationHeader);
    }

    public synchronized void logout() {
        current = ANONYMOUS;
    }

    /**
     * Logs out only if this header is still the stored one, so that a late
     * answer to an older request cannot end a newer login.
     */
    public synchronized void logoutIf(String authorizationHeader) {
        if (authorizationHeader != null && authorizationHeader.equals(current.authorizationHeader)) {
            current = ANONYMOUS;
        }
    }

    public boolean isAuthenticated() {
        return current.authorizationHeader != null;
    }

    public Long getCustomerId() {
        return current.customerId;
    }

    public String getUsername() {
        return current.username;
    }

    public String getAuthorizationHeader() {
        return current.authorizationHeader;
    }
}
