package deim.urv.cat.homework2.client;

import deim.urv.cat.homework2.Property;
import deim.urv.cat.homework2.model.CustomerDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** Server-side verification of credentials against the Backend. */
@ApplicationScoped
public class AuthRestClient {

    @Inject
    @Property(key = "backend.base.url")
    String baseUrl;

    private Client client;

    @PostConstruct
    void open() {
        client = ClientBuilder.newBuilder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build();
    }

    @PreDestroy
    void close() {
        client.close();
    }

    /** The "Authorization" header value for these credentials. */
    public static String basicHeader(String username, String password) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /** The customer behind the credentials, or empty when the Backend rejects them. */
    public Optional<CustomerDTO> authenticate(String username, String password)
            throws BackendUnavailableException {
        try (Response response = client.target(baseUrl).path("customer/me")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, basicHeader(username, password))
                .get()) {
            int status = response.getStatus();
            if (status == Response.Status.OK.getStatusCode()) {
                return Optional.of(response.readEntity(CustomerDTO.class));
            }
            // 400: credentials the Backend cannot split, such as a password of ":".
            if (status == Response.Status.BAD_REQUEST.getStatusCode()
                    || status == Response.Status.UNAUTHORIZED.getStatusCode()
                    || status == Response.Status.FORBIDDEN.getStatusCode()) {
                return Optional.empty();
            }
            throw new BackendUnavailableException("the Backend answered " + status);
        } catch (ProcessingException e) {
            throw new BackendUnavailableException("cannot verify the credentials", e);
        }
    }
}
