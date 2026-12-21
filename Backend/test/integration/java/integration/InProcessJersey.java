package integration;

import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.SecurityContext;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.concurrent.TimeUnit;
import org.glassfish.jersey.internal.MapPropertiesDelegate;
import org.glassfish.jersey.server.ApplicationHandler;
import org.glassfish.jersey.server.ContainerRequest;
import org.glassfish.jersey.server.ContainerResponse;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.server.spi.ContainerResponseWriter;

/**
 * Runs GlassFish's own Jersey runtime in-process (no HTTP server, no EJB/CDI):
 * real routing, @Secured filter, JSON-B readers/writers and exception mappers.
 */
final class InProcessJersey {

    static final String BASE = "http://localhost:8080/Homework1/rest/api/v1/";

    /** What the client would receive. */
    static final class Reply {
        final int status;
        final MultivaluedMap<String, Object> headers;
        final String body;

        Reply(int status, MultivaluedMap<String, Object> headers, String body) {
            this.status = status;
            this.headers = headers;
            this.body = body;
        }

        String header(String name) {
            Object value = headers.getFirst(name);
            return value == null ? null : value.toString();
        }
    }

    private final ApplicationHandler handler;

    /** Components are classes or already-configured instances. */
    InProcessJersey(Object... components) {
        ResourceConfig config = new ResourceConfig();
        for (Object component : components) {
            if (component instanceof Class) {
                config.register((Class<?>) component);
            } else {
                config.register(component);
            }
        }
        handler = new ApplicationHandler(config);
    }

    Reply call(String method, String path, String authorization, String jsonBody) {
        ContainerRequest request = new ContainerRequest(URI.create(BASE), URI.create(BASE + path), method,
                ANONYMOUS, new MapPropertiesDelegate(), handler.getConfiguration());
        if (authorization != null) {
            request.getHeaders().putSingle("Authorization", authorization);
        }
        if (jsonBody != null) {
            request.getHeaders().putSingle("Content-Type", "application/json");
            request.setEntityStream(new ByteArrayInputStream(jsonBody.getBytes(StandardCharsets.UTF_8)));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Object[] head = new Object[2];
        Throwable[] failure = new Throwable[1];
        request.setWriter(new ContainerResponseWriter() {
            @Override
            public OutputStream writeResponseStatusAndHeaders(long contentLength, ContainerResponse response) {
                head[0] = response.getStatus();
                head[1] = response.getHeaders();
                return out;
            }

            @Override
            public boolean suspend(long timeOut, TimeUnit timeUnit, TimeoutHandler timeoutHandler) {
                return false;
            }

            @Override
            public void setSuspendTimeout(long timeOut, TimeUnit timeUnit) {
            }

            @Override
            public void commit() {
            }

            @Override
            public void failure(Throwable error) {
                failure[0] = error;
            }

            @Override
            public boolean enableResponseBuffering() {
                return false;
            }
        });
        handler.handle(request);
        if (failure[0] != null) {
            throw new AssertionError("unmapped exception reached the container", failure[0]);
        }
        @SuppressWarnings("unchecked")
        MultivaluedMap<String, Object> headers = (MultivaluedMap<String, Object>) head[1];
        return new Reply((Integer) head[0], headers, out.toString(StandardCharsets.UTF_8));
    }

    private static final SecurityContext ANONYMOUS = new SecurityContext() {
        @Override
        public Principal getUserPrincipal() {
            return null;
        }

        @Override
        public boolean isUserInRole(String role) {
            return false;
        }

        @Override
        public boolean isSecure() {
            return false;
        }

        @Override
        public String getAuthenticationScheme() {
            return null;
        }
    };
}
