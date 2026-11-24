package integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import authn.RESTRequestFilter;
import authn.Secured;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.Response;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import model.entities.Customer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import service.AbstractFacade;
import testsupport.Fake;
import testsupport.TestSupport;

/**
 * Credentials lookup against the real CREDENTIALS table (named query + unique
 * username) and the generic AbstractFacade operations against real rows.
 */
class AuthenticationAndFacadeIT extends IntegrationTestBase {

    static final class SecuredResource {
        @Secured
        public void create() {
        }
    }

    /** Generic facade over Customer, as the REST facades extend it. */
    static final class CustomerFacade extends AbstractFacade<Customer> {
        private final EntityManager em;

        CustomerFacade(EntityManager em) {
            super(Customer.class);
            this.em = em;
        }

        @Override
        protected EntityManager getEntityManager() {
            return em;
        }

        boolean authenticated(String header) {
            return isAuthenticated(header);
        }
    }

    private long sob;

    @BeforeEach
    void seed() throws SQLException {
        sob = seedCustomer("sob", "sob", "SOB test user");
        seedCustomer("alice", "alice-pw", "Alice");
        seedCustomer("bob", "bob-pw", "Bob");
    }

    /** Runs the @Secured filter with a real EntityManager; returns the abort status or null. */
    private Integer filter(String authorization) {
        return request(em -> {
            RESTRequestFilter filter = new RESTRequestFilter();
            TestSupport.inject(filter, "em", em);
            TestSupport.inject(filter, "resourceInfo", Fake.of(ResourceInfo.class, (m, a) -> {
                try {
                    return SecuredResource.class.getMethod("create");
                } catch (NoSuchMethodException e) {
                    throw new IllegalStateException(e);
                }
            }));
            MultivaluedHashMap<String, String> headers = new MultivaluedHashMap<>();
            if (authorization != null) {
                headers.putSingle(HttpHeaders.AUTHORIZATION, authorization);
            }
            Integer[] status = new Integer[1];
            try {
                filter.filter(Fake.of(ContainerRequestContext.class, (m, a) -> {
                    if (m.equals("getHeaders")) {
                        return headers;
                    }
                    if (m.equals("abortWith")) {
                        status[0] = ((Response) a[0]).getStatus();
                        return null;
                    }
                    throw Fake.unexpected(m);
                }));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return status[0];
        });
    }

    @Test
    @DisplayName("@Secured filter: stored user passes, unknown 401, wrong password 403, no header 401")
    void securedFilterAgainstStoredCredentials() {
        assertNull(filter(TestSupport.basic("alice", "alice-pw")));
        assertEquals(Integer.valueOf(401), filter(TestSupport.basic("mallory", "alice-pw")));
        assertEquals(Integer.valueOf(403), filter(TestSupport.basic("alice", "sob")));
        assertEquals(Integer.valueOf(401), filter(null));
    }

    @Test
    @DisplayName("conditional authentication matches the stored username and password exactly")
    void isAuthenticatedAgainstStoredCredentials() {
        assertEquals(Boolean.TRUE, request(em -> new CustomerFacade(em).authenticated(TestSupport.basic("bob", "bob-pw"))));
        assertEquals(Boolean.FALSE, request(em -> new CustomerFacade(em).authenticated(TestSupport.basic("BOB", "bob-pw"))));
        assertEquals(Boolean.FALSE, request(em -> new CustomerFacade(em).authenticated(TestSupport.basic("bob", "alice-pw"))));
    }

    @Test
    void usernamesAreUniqueInTheDatabase() {
        assertThrows(SQLException.class, () -> seedCustomer("sob", "other", "Duplicate"));
    }

    @Test
    void countAndRangeReadRealRows() {
        assertEquals(Integer.valueOf(3), request(em -> new CustomerFacade(em).count()));
        assertEquals(2, request(em -> new CustomerFacade(em).findRange(new int[]{0, 1})).size());
        assertEquals(1, request(em -> new CustomerFacade(em).findRange(new int[]{2, 2})).size());
        assertEquals(0, request(em -> new CustomerFacade(em).findRange(new int[]{3, 5})).size());
        Set<Long> ids = new HashSet<>();
        request(em -> new CustomerFacade(em).findRange(new int[]{0, 2})).forEach(c -> ids.add(c.getId()));
        assertEquals(3, ids.size(), "range [0, 2] returns the three distinct customers");
    }

    @Test
    void editAndRemoveChangeRows() throws SQLException {
        request(em -> {
            CustomerFacade facade = new CustomerFacade(em);
            Customer c = facade.find(sob);
            c.setName("Renamed");
            facade.edit(c);
            return null;
        });
        assertEquals("Renamed", row("SELECT NAME FROM CUSTOMER WHERE ID = ?", sob).get(0));

        long carol = seedCustomer("carol", "c", "Carol");
        request(em -> {
            CustomerFacade facade = new CustomerFacade(em);
            facade.remove(facade.find(carol));
            return null;
        });
        assertEquals(List.of(), row("SELECT NAME FROM CUSTOMER WHERE ID = ?", carol));
    }

    @Test
    @DisplayName("a customer that still owns prompts cannot be removed (FK on PROMPT.AUTHOR_ID)")
    void removingAnAuthorWithPromptsFails() throws SQLException {
        seedPrompt("owned", false, sob);
        assertThrows(PersistenceException.class, () -> request(em -> {
            CustomerFacade facade = new CustomerFacade(em);
            facade.remove(facade.find(sob));
            em.flush();
            return null;
        }));
        assertEquals(1L, count("SELECT COUNT(*) FROM CUSTOMER WHERE ID = ?", sob));
    }
}
