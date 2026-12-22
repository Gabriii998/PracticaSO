package deim.urv.cat.homework2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import deim.urv.cat.homework2.model.CustomerDTO;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthRestClientTest {

    private StubBackend backend;
    private final AuthRestClient client = new AuthRestClient();

    @BeforeEach
    void start() throws IOException {
        backend = new StubBackend();
        client.baseUrl = backend.url();
        client.open();
    }

    @AfterEach
    void stop() {
        client.close();
        backend.close();
    }

    @Test
    void acceptedCredentialsGiveTheCustomer() throws BackendUnavailableException {
        backend.body = "{\"id\":7,\"name\":\"n\",\"email\":\"e\",\"username\":\"sob\"}";

        CustomerDTO customer = client.authenticate("sob", "sob").get();

        assertEquals(Long.valueOf(7), customer.getId());
        assertEquals("sob", customer.getUsername());
        assertEquals("/api/customer/me", backend.path);
        assertEquals("Basic c29iOnNvYg==", backend.authorization);
    }

    @Test
    void rejectedCredentialsGiveNothing() throws BackendUnavailableException {
        backend.body = "";
        for (int status : new int[]{400, 401, 403}) {
            backend.status = status;
            assertFalse(client.authenticate("sob", "x").isPresent(), String.valueOf(status));
        }
    }

    @Test
    void otherAnswersMeanUnavailable() {
        backend.body = "";
        for (int status : new int[]{404, 500, 503}) {
            backend.status = status;
            assertThrows(BackendUnavailableException.class,
                    () -> client.authenticate("sob", "sob"), String.valueOf(status));
        }
    }

    @Test
    void anUnreachableBackendIsUnavailable() {
        backend.close();
        assertThrows(BackendUnavailableException.class, () -> client.authenticate("sob", "sob"));
    }
}
