package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Response;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import model.entities.Customer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import testsupport.FakeEntityManager;
import testsupport.FakeEntityManager.RecordedQuery;
import testsupport.TestSupport;

class CustomerFacadeRESTTest {

    private static final String PROMPT_MAX =
            "SELECT MAX(e.id) FROM Prompt e WHERE e.author.id = :author";
    private static final String TOOL_MAX =
            "SELECT MAX(e.id) FROM Tool e WHERE e.author.id = :author";

    private FakeEntityManager em;
    private CustomerFacadeREST facade;
    private Customer sob;

    @BeforeEach
    void setUp() {
        em = new FakeEntityManager();
        facade = new CustomerFacadeREST();
        TestSupport.inject(facade, "em", em.get());
        sob = TestSupport.customer(1L, "SOB test user", "sob", "top-secret");
        em.put(Customer.class, 1L, sob);
    }

    /** Answers the two MAX(id) queries with the given values (null = no rows for that author). */
    private void lastIds(Long lastPrompt, Long lastTool) {
        em.answer(q -> {
            if (q.jpql.equals(PROMPT_MAX)) {
                return FakeEntityManager.rows(lastPrompt);
            }
            if (q.jpql.equals(TOOL_MAX)) {
                return FakeEntityManager.rows(lastTool);
            }
            throw new AssertionError("unexpected query " + q.jpql);
        });
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(Response r) {
        return (Map<String, Object>) r.getEntity();
    }

    @Test
    @DisplayName("GET /customer returns every customer from the criteria query")
    void findAllReturnsAllCustomers() {
        Customer alice = TestSupport.customer(2L, "Alice", "alice", "alice");
        em.answer(q -> List.of(sob, alice));
        assertEquals(List.of(sob, alice), facade.findAll());
        assertEquals("criteria: from Customer select root", em.onlyQuery().jpql);
    }

    /** Answers the credentials lookup and the customer lookup of GET /customer/me. */
    private void account(List<Object> credentials, List<Object> customers) {
        em.answer(q -> q.jpql.equals("named:Credentials.findUser") ? credentials : customers);
    }

    @Test
    @DisplayName("GET /customer/me returns the customer of the authenticated username")
    void meReturnsTheAuthenticatedCustomer() {
        account(List.of(TestSupport.credentials(1L, "sob", "top-secret")), List.of(sob));

        Response r = facade.findMe(TestSupport.basic("sob", "top-secret"));

        assertEquals(200, r.getStatus());
        assertSame(sob, r.getEntity());
        RecordedQuery lookup = em.queries().get(1);
        assertEquals("SELECT c FROM Customer c WHERE c.credentials.username = :username", lookup.jpql);
        assertEquals(Map.of("username", "sob"), lookup.params);
    }

    @Test
    void meWithoutACustomerRowIs404() {
        account(List.of(TestSupport.credentials(1L, "sob", "top-secret")), List.of());
        assertEquals(404, facade.findMe(TestSupport.basic("sob", "top-secret")).getStatus());
    }

    @Test
    @DisplayName("GET /customer/me rejects a password the filter would truncate at ':'")
    void meRejectsCredentialsThatDoNotMatchInFull() {
        account(List.of(TestSupport.credentials(1L, "sob", "top-secret")), List.of(sob));
        Response r = facade.findMe(TestSupport.basic("sob", "top-secret:junk"));
        assertEquals(401, r.getStatus());
        assertEquals("Basic realm=\"Homework1\"", r.getHeaderString("WWW-Authenticate"));
    }

    @Test
    void unknownCustomerIs404WithoutLinkQueries() {
        Response r = facade.find(99L);
        assertEquals(404, r.getStatus());
        assertFalse(r.hasEntity());
        assertEquals(List.of(), em.queries());
    }

    @Test
    @DisplayName("GET /customer/{id}: id, name, email, username and both links, never the password")
    void customerWithPromptsAndTools() {
        lastIds(12L, 7L);

        Response r = facade.find(1L);

        assertEquals(200, r.getStatus());
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("id", 1L);
        expected.put("name", "SOB test user");
        expected.put("email", "sob@example.com");
        expected.put("username", "sob");
        Map<String, Object> links = new LinkedHashMap<>();
        links.put("last-prompt-added", Map.of("href", "/prompt/12"));
        links.put("last-tool-added", Map.of("href", "/tool/7"));
        expected.put("_links", links);
        assertEquals(expected, body(r));
        assertEquals(List.of("id", "name", "email", "username", "_links"), new ArrayList<>(body(r).keySet()));
        assertFalse(body(r).containsValue("top-secret"));

        List<RecordedQuery> queries = em.queries();
        assertEquals(2, queries.size());
        assertEquals(PROMPT_MAX, queries.get(0).jpql);
        assertEquals(Long.class, queries.get(0).resultClass);
        assertEquals(Map.of("author", 1L), queries.get(0).params);
        assertEquals(TOOL_MAX, queries.get(1).jpql);
        assertEquals(Map.of("author", 1L), queries.get(1).params);
    }

    @Test
    void onlyTheExistingLinkIsReturned() {
        lastIds(null, 3L);
        Map<String, Object> links = (Map<String, Object>) body(facade.find(1L)).get("_links");
        assertEquals(Map.of("last-tool-added", Map.of("href", "/tool/3")), links);
    }

    @Test
    void onlyThePromptLinkIsReturned() {
        lastIds(4L, null);
        Map<String, Object> links = (Map<String, Object>) body(facade.find(1L)).get("_links");
        assertEquals(Map.of("last-prompt-added", Map.of("href", "/prompt/4")), links);
    }

    @Test
    void customerWithoutResourcesHasEmptyLinks() {
        lastIds(null, null);
        assertEquals(Map.of(), body(facade.find(1L)).get("_links"));
    }

    @Test
    void customerWithoutCredentialsHasNullUsername() {
        Customer orphan = new Customer();
        orphan.setId(5L);
        em.put(Customer.class, 5L, orphan);
        lastIds(null, null);
        Map<String, Object> b = body(facade.find(5L));
        assertEquals(5L, b.get("id"));
        assertEquals(null, b.get("username"));
    }

    @Test
    void entityManagerIsTheInjectedOne() {
        assertSame(em.get(), facade.getEntityManager());
    }

    @Test
    @DisplayName("RESTapp publishes the API under the versioned path rest/api/v1")
    void applicationPathIsVersioned() {
        assertEquals("rest/api/v1", RESTapp.class.getAnnotation(ApplicationPath.class).value());
        assertEquals(Map.of(), new RESTapp().getProperties());
    }
}
