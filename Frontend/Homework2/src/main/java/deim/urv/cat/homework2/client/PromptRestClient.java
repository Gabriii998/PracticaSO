package deim.urv.cat.homework2.client;

import deim.urv.cat.homework2.Property;
import deim.urv.cat.homework2.model.CatalogPageDTO;
import deim.urv.cat.homework2.model.PromptCardDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.client.Invocation;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Server-side calls to the prompt resources of the Backend. */
@ApplicationScoped
public class PromptRestClient {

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

    /** One page of prompts ordered by title; a null filter is not applied. */
    public CatalogPageDTO findPrompts(String author, String tag, int page, int size)
            throws BackendUnavailableException {
        WebTarget target = client.target(baseUrl).path("prompt")
                .queryParam("page", page)
                .queryParam("size", size);
        // Passed as template values so that braces typed by the user stay literal.
        if (author != null) {
            target = target.queryParam("author", "{author}").resolveTemplate("author", author);
        }
        if (tag != null) {
            target = target.queryParam("tag", "{tag}").resolveTemplate("tag", tag);
        }
        try (Response response = get(target)) {
            String total = response.getHeaderString("X-Total-Count");
            if (total == null) {
                throw new BackendUnavailableException("the Backend sent no X-Total-Count header");
            }
            List<PromptCardDTO> items = response.readEntity(new GenericType<List<PromptCardDTO>>() {
            });
            return new CatalogPageDTO(items, page, size, Long.parseLong(total));
        } catch (ProcessingException | NumberFormatException e) {
            throw new BackendUnavailableException("cannot read the prompt list", e);
        }
    }

    /** The tags offered by the filter. */
    public List<String> findAllTags() throws BackendUnavailableException {
        try (Response response = get(client.target(baseUrl).path("prompt/tags"))) {
            return response.readEntity(new GenericType<List<String>>() {
            });
        } catch (ProcessingException e) {
            throw new BackendUnavailableException("cannot read the tag list", e);
        }
    }

    /**
     * One prompt. The Backend decides who may read it; the header is only sent
     * for a logged-in user (null otherwise).
     */
    public PromptAccessResult findPromptById(Long id, String authHeaderOrNull)
            throws BackendUnavailableException {
        Invocation.Builder request = client.target(baseUrl).path("prompt").path(String.valueOf(id))
                .request(MediaType.APPLICATION_JSON);
        if (authHeaderOrNull != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authHeaderOrNull);
        }
        try (Response response = request.get()) {
            int status = response.getStatus();
            if (status == Response.Status.OK.getStatusCode()) {
                return PromptAccessResult.found(response.readEntity(PromptCardDTO.class));
            }
            if (status == Response.Status.UNAUTHORIZED.getStatusCode()) {
                return PromptAccessResult.unauthorized();
            }
            if (status == Response.Status.NOT_FOUND.getStatusCode()) {
                return PromptAccessResult.notFound();
            }
            throw new BackendUnavailableException("the Backend answered " + status);
        } catch (ProcessingException e) {
            throw new BackendUnavailableException("cannot read the prompt", e);
        }
    }

    private Response get(WebTarget target) throws BackendUnavailableException {
        Response response = target.request(MediaType.APPLICATION_JSON).get();
        if (response.getStatus() != Response.Status.OK.getStatusCode()) {
            int status = response.getStatus();
            response.close();
            throw new BackendUnavailableException("the Backend answered " + status);
        }
        return response;
    }
}
