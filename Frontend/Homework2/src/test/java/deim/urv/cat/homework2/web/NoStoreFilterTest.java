package deim.urv.cat.homework2.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import deim.urv.cat.homework2.session.UserSession;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import org.junit.jupiter.api.Test;

class NoStoreFilterTest {

    private static Object cacheControl(UserSession session) {
        NoStoreFilter filter = new NoStoreFilter();
        filter.userSession = session;
        MultivaluedMap<String, Object> headers = new MultivaluedHashMap<>();
        ContainerResponseContext response = mock(ContainerResponseContext.class);
        when(response.getHeaders()).thenReturn(headers);
        filter.filter(null, response);
        return headers.getFirst("Cache-Control");
    }

    @Test
    void onlyPagesOfALoggedInUserAreNotStored() {
        UserSession session = new UserSession();
        assertNull(cacheControl(session));
        session.login(1L, "sob", "Basic a");
        assertEquals("no-store", cacheControl(session));
    }
}
