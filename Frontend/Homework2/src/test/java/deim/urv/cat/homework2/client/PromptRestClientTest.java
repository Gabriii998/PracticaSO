package deim.urv.cat.homework2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PromptRestClientTest {

    private StubBackend backend;
    private final PromptRestClient client = new PromptRestClient();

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
    void aFoundPromptIsReadAndTheHeaderForwarded() throws BackendUnavailableException {
        backend.body = "{\"id\":3,\"title\":\"T\",\"template\":\"x\"}";

        PromptAccessResult result = client.findPromptById(3L, "Basic abc");

        assertEquals(PromptAccessResult.Status.FOUND, result.getStatus());
        assertEquals("T", result.getPrompt().getTitle());
        assertEquals("/api/prompt/3", backend.path);
        assertEquals("Basic abc", backend.authorization);
    }

    @Test
    void anonymousRequestsSendNoHeader() throws BackendUnavailableException {
        client.findPromptById(3L, null);
        assertNull(backend.authorization);
    }

    @Test
    void unauthorizedAndMissingAreToldApart() throws BackendUnavailableException {
        backend.body = "";
        backend.status = 401;
        assertEquals(PromptAccessResult.Status.UNAUTHORIZED, client.findPromptById(3L, null).getStatus());
        backend.status = 404;
        assertEquals(PromptAccessResult.Status.NOT_FOUND, client.findPromptById(3L, null).getStatus());
    }

    @Test
    void otherAnswersMeanUnavailable() {
        backend.body = "";
        for (int status : new int[]{403, 500, 503}) {
            backend.status = status;
            assertThrows(BackendUnavailableException.class,
                    () -> client.findPromptById(3L, null), String.valueOf(status));
        }
    }

    @Test
    void anUnreachableBackendIsUnavailable() {
        backend.close();
        assertThrows(BackendUnavailableException.class, () -> client.findPromptById(3L, null));
    }
}
