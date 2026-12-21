package authn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import testsupport.Fake;
import testsupport.FakeEntityManager;
import testsupport.TestSupport;

/**
 * Contract (agreed decision, see project.md): missing or unknown credentials -> 401,
 * known user with a wrong password -> 403, unreadable credentials -> 400.
 */
class RESTRequestFilterTest {

    /** Resource methods used only to give the filter something to inspect. */
    static final class SampleResource {
        @Secured
        public void securedMethod() {
        }

        public void publicMethod() {
        }
    }

    private FakeEntityManager em;
    private RESTRequestFilter filter;
    private Method resourceMethod;
    private Response aborted;
    private final MultivaluedMap<String, String> headers = new MultivaluedHashMap<>();

    @BeforeEach
    void setUp() throws Exception {
        em = new FakeEntityManager()
                .answer(q -> "sob".equals(q.params.get("username"))
                        ? List.of(TestSupport.credentials(1L, "sob", "sob"))
                        : List.of());
        filter = new RESTRequestFilter();
        TestSupport.inject(filter, "em", em.get());
        TestSupport.inject(filter, "resourceInfo", Fake.of(ResourceInfo.class, (m, a) -> {
            if (m.equals("getResourceMethod")) {
                return resourceMethod;
            }
            throw Fake.unexpected("ResourceInfo." + m);
        }));
        resourceMethod = SampleResource.class.getMethod("securedMethod");
    }

    private void runFilter() throws Exception {
        filter.filter(Fake.of(ContainerRequestContext.class, (m, a) -> {
            switch (m) {
                case "getHeaders":
                    return headers;
                case "abortWith":
                    aborted = (Response) a[0];
                    return null;
                default:
                    throw Fake.unexpected("ContainerRequestContext." + m);
            }
        }));
    }

    private void authorization(String value) {
        headers.putSingle(HttpHeaders.AUTHORIZATION, value);
    }

    @Test
    @DisplayName("requests that did not match a resource method pass through")
    void noResourceMethodPasses() throws Exception {
        resourceMethod = null;
        runFilter();
        assertNull(aborted);
        assertTrue(em.queries().isEmpty());
    }

    @Test
    @DisplayName("methods without @Secured pass without credentials")
    void unsecuredMethodPasses() throws Exception {
        resourceMethod = SampleResource.class.getMethod("publicMethod");
        runFilter();
        assertNull(aborted);
    }

    @Test
    void missingHeaderIs401() throws Exception {
        runFilter();
        assertEquals(401, aborted.getStatus());
        assertEquals("Basic realm=\"Homework1\"", aborted.getHeaderString(HttpHeaders.WWW_AUTHENTICATE));
        assertTrue(em.queries().isEmpty());
    }

    @Test
    void emptyHeaderListIs401() throws Exception {
        headers.put(HttpHeaders.AUTHORIZATION, List.of());
        runFilter();
        assertEquals(401, aborted.getStatus());
        assertEquals("Basic realm=\"Homework1\"", aborted.getHeaderString(HttpHeaders.WWW_AUTHENTICATE));
    }

    @Test
    @DisplayName("credentials without ':' cannot be split and are a 400")
    void credentialsWithoutSeparatorAre400() throws Exception {
        authorization(TestSupport.basicRaw("sob"));
        runFilter();
        assertEquals(400, aborted.getStatus());
        assertTrue(em.queries().isEmpty());
    }

    @Test
    void validCredentialsPass() throws Exception {
        authorization(TestSupport.basic("sob", "sob"));
        runFilter();
        assertNull(aborted);
        assertEquals("named:Credentials.findUser", em.onlyQuery().jpql);
        assertEquals(Map.of("username", "sob"), em.onlyQuery().params);
    }

    @Test
    void unknownUserIs401() throws Exception {
        authorization(TestSupport.basic("mallory", "sob"));
        runFilter();
        assertEquals(401, aborted.getStatus());
        assertEquals("Basic realm=\"Homework1\"", aborted.getHeaderString(HttpHeaders.WWW_AUTHENTICATE));
        assertEquals(Map.of("username", "mallory"), em.onlyQuery().params);
    }

    @Test
    void wrongPasswordIs403() throws Exception {
        authorization(TestSupport.basic("sob", "nope"));
        runFilter();
        assertEquals(403, aborted.getStatus());
        assertNull(aborted.getHeaderString(HttpHeaders.WWW_AUTHENTICATE));
    }
}
