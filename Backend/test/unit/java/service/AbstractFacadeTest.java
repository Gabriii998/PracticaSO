package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import model.entities.Customer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import testsupport.FakeEntityManager;
import testsupport.FakeEntityManager.RecordedQuery;
import testsupport.TestSupport;

class AbstractFacadeTest {

    /** Concrete facade so the abstract class is tested on its own. */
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
    }

    private FakeEntityManager em;
    private CustomerFacade facade;

    @BeforeEach
    void setUp() {
        em = new FakeEntityManager();
        // Only "sob" / "secret" exists.
        em.answer(q -> "sob".equals(q.params.get("username"))
                ? List.of(TestSupport.credentials(1L, "sob", "secret"))
                : List.of());
        facade = new CustomerFacade(em.get());
    }

    @Test
    @DisplayName("isAuthenticated: no header is anonymous and does not query the database")
    void nullHeaderIsAnonymous() {
        assertFalse(facade.isAuthenticated(null));
        assertTrue(em.queries().isEmpty());
    }

    @Test
    @DisplayName("isAuthenticated: a non-Basic scheme is rejected without a lookup")
    void otherSchemeIsRejected() {
        assertFalse(facade.isAuthenticated("Bearer c29iOnNlY3JldA=="));
        assertFalse(facade.isAuthenticated("basic c29iOnNlY3JldA=="));
        assertTrue(em.queries().isEmpty());
    }

    @Test
    @DisplayName("isAuthenticated: undecodable Base64 is rejected without a lookup")
    void invalidBase64IsRejected() {
        assertFalse(facade.isAuthenticated("Basic %%%not-base64%%%"));
        assertTrue(em.queries().isEmpty());
    }

    @Test
    @DisplayName("isAuthenticated: a payload without ':' is rejected without a lookup")
    void payloadWithoutColonIsRejected() {
        assertFalse(facade.isAuthenticated(TestSupport.basicRaw("sobsecret")));
        assertTrue(em.queries().isEmpty());
    }

    @Test
    @DisplayName("isAuthenticated: unknown user is rejected after looking up that username")
    void unknownUserIsRejected() {
        assertFalse(facade.isAuthenticated(TestSupport.basic("mallory", "secret")));
        RecordedQuery q = em.onlyQuery();
        assertEquals("named:Credentials.findUser", q.jpql);
        assertEquals(Map.of("username", "mallory"), q.params);
    }

    @Test
    @DisplayName("isAuthenticated: known user with a wrong password is rejected")
    void wrongPasswordIsRejected() {
        assertFalse(facade.isAuthenticated(TestSupport.basic("sob", "Secret")));
        assertFalse(facade.isAuthenticated(TestSupport.basic("sob", "")));
    }

    @Test
    @DisplayName("isAuthenticated: correct credentials are accepted")
    void correctCredentialsAreAccepted() {
        assertTrue(facade.isAuthenticated(TestSupport.basic("sob", "secret")));
        assertEquals(Map.of("username", "sob"), em.onlyQuery().params);
    }

    @Test
    @DisplayName("isAuthenticated: only the first ':' separates user and password")
    void passwordMayContainColons() {
        em.answer(q -> List.of(TestSupport.credentials(2L, "ana", "a:b:c")));
        assertTrue(facade.isAuthenticated(TestSupport.basic("ana", "a:b:c")));
        assertEquals("ana", em.onlyQuery().params.get("username"));
    }

    @Test
    @DisplayName("isAuthenticated: whitespace around the Base64 token is ignored")
    void surroundingWhitespaceIsTrimmed() {
        String header = TestSupport.basic("sob", "secret") + "  ";
        assertTrue(facade.isAuthenticated(header));
    }

    @Test
    void createPersistsTheEntity() {
        Customer c = new Customer();
        facade.create(c);
        assertEquals(List.of(c), em.persisted());
    }

    @Test
    void editMergesTheEntity() {
        Customer c = new Customer();
        facade.edit(c);
        assertEquals(List.of(c), em.merged());
    }

    @Test
    void removeMergesThenRemovesTheEntity() {
        Customer c = new Customer();
        facade.remove(c);
        assertEquals(List.of(c), em.merged());
        assertEquals(List.of(c), em.removed());
    }

    @Test
    void findLooksUpByEntityClassAndId() {
        Customer c = new Customer();
        em.put(Customer.class, 7L, c);
        assertSame(c, facade.find(7L));
        assertNull(facade.find(8L));
    }

    @Test
    void findAllSelectsTheEntityRoot() {
        Customer a = new Customer();
        Customer b = new Customer();
        em.answer(q -> List.of(a, b));
        assertEquals(List.of(a, b), facade.findAll());
        assertEquals("criteria: from Customer select root", em.onlyQuery().jpql);
    }

    @Test
    @DisplayName("findRange: [2, 5] reads 4 rows starting at row 2")
    void findRangeComputesWindow() {
        Customer a = new Customer();
        em.answer(q -> List.of(a));
        assertEquals(List.of(a), facade.findRange(new int[]{2, 5}));
        RecordedQuery q = em.onlyQuery();
        assertEquals(Integer.valueOf(4), q.maxResults);
        assertEquals(Integer.valueOf(2), q.firstResult);
    }

    @Test
    @DisplayName("findRange: a single-row range [0, 0] reads 1 row")
    void findRangeSingleRow() {
        facade.findRange(new int[]{0, 0});
        assertEquals(Integer.valueOf(1), em.onlyQuery().maxResults);
        assertEquals(Integer.valueOf(0), em.onlyQuery().firstResult);
    }

    @Test
    void countConvertsTheLongResult() {
        em.answer(q -> List.of(7L));
        assertEquals(7, facade.count());
        assertEquals("criteria: from Customer select expression", em.onlyQuery().jpql);
    }
}
