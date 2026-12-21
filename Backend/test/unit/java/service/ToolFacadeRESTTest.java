package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.Date;
import java.util.List;
import java.util.Map;
import model.entities.Customer;
import model.entities.Tool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import testsupport.FakeEntityManager;
import testsupport.FakeEntityManager.RecordedQuery;
import testsupport.TestSupport;

class ToolFacadeRESTTest {

    private static final String BASE = "http://localhost:8080/Homework1/rest/api/v1/tool";

    private FakeEntityManager em;
    private ToolFacadeREST facade;
    private Customer sob;

    @BeforeEach
    void setUp() {
        em = new FakeEntityManager();
        facade = new ToolFacadeREST();
        TestSupport.inject(facade, "em", em.get());
        sob = TestSupport.customer(1L, "SOB", "sob", "sob");
        em.put(Customer.class, 1L, sob);
    }

    private Tool tool(Long id, String name, boolean isPrivate) {
        Tool t = new Tool();
        t.setId(id);
        t.setName(name);
        t.setDescription("description of " + name);
        t.setLanguage("python");
        t.setCode("def " + name + "(): pass");
        t.setVersion("1.0");
        t.setPrivate(isPrivate);
        t.setCreationDate(new Date(1_700_000_000_000L));
        t.setAuthor(sob);
        return t;
    }

    private Tool newToolBody() {
        Tool t = new Tool();
        t.setName("slugify");
        t.setCode("def slugify(s): return s");
        Customer ref = new Customer();
        ref.setId(1L);
        t.setAuthor(ref);
        return t;
    }

    @Nested
    @DisplayName("GET /tool?author=&language=")
    class ListTools {

        @Test
        void noFiltersOrdersByName() {
            facade.list(null, null);
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT t FROM Tool t WHERE 1 = 1 ORDER BY t.name", q.jpql);
            assertEquals(Tool.class, q.resultClass);
            assertTrue(q.params.isEmpty());
        }

        @Test
        void authorFilter() {
            facade.list("alice", null);
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT t FROM Tool t WHERE 1 = 1"
                    + " AND t.author.credentials.username = :author ORDER BY t.name", q.jpql);
            assertEquals(Map.of("author", "alice"), q.params);
        }

        @Test
        void languageFilter() {
            facade.list(null, "javascript");
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT t FROM Tool t WHERE 1 = 1 AND t.language = :language ORDER BY t.name", q.jpql);
            assertEquals(Map.of("language", "javascript"), q.params);
        }

        @Test
        void bothFilters() {
            facade.list("sob", "python");
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT t FROM Tool t WHERE 1 = 1 AND t.author.credentials.username = :author"
                    + " AND t.language = :language ORDER BY t.name", q.jpql);
            assertEquals(Map.of("author", "sob", "language", "python"), q.params);
        }

        @Test
        void privateToolsAreSummarised() {
            Tool open = tool(1L, "a_open", false);
            Tool hidden = tool(2L, "b_hidden", true);
            em.answer(q -> List.of(open, hidden));

            List<Tool> result = facade.list(null, null);

            assertEquals(2, result.size());
            assertSame(open, result.get(0));
            Tool s = result.get(1);
            assertEquals(Long.valueOf(2L), s.getId());
            assertEquals("b_hidden", s.getName());
            assertSame(sob, s.getAuthor());
            assertEquals("python", s.getLanguage());
            assertTrue(s.isPrivate());
            assertNull(s.getCode());
            assertNull(s.getDescription());
            assertNull(s.getVersion());
            assertNull(s.getCreationDate());
            assertEquals("def b_hidden(): pass", hidden.getCode(), "managed entity untouched");
        }
    }

    @Nested
    @DisplayName("GET /tool/{id}")
    class FindTool {

        @Test
        void unknownIdIs404() {
            Response r = facade.find(9L, null);
            assertEquals(404, r.getStatus());
            assertFalse(r.hasEntity());
        }

        @Test
        void publicToolNeedsNoCredentials() {
            Tool t = tool(1L, "open", false);
            em.put(Tool.class, 1L, t);
            Response r = facade.find(1L, null);
            assertEquals(200, r.getStatus());
            assertSame(t, r.getEntity());
            assertTrue(em.queries().isEmpty());
        }

        @Test
        void privateToolWithoutCredentialsIs401() {
            em.put(Tool.class, 2L, tool(2L, "hidden", true));
            Response r = facade.find(2L, null);
            assertEquals(401, r.getStatus());
            assertEquals("Basic realm=\"Homework1\"", r.getHeaderString("WWW-Authenticate"));
        }

        @Test
        void privateToolWithUnknownUserIs401() {
            em.put(Tool.class, 2L, tool(2L, "hidden", true));
            assertEquals(401, facade.find(2L, TestSupport.basic("ghost", "ghost")).getStatus());
        }

        @Test
        void privateToolWithValidCredentials() {
            em.answer(q -> List.of(TestSupport.credentials(1L, "sob", "sob")));
            Tool t = tool(2L, "hidden", true);
            em.put(Tool.class, 2L, t);
            Response r = facade.find(2L, TestSupport.basic("sob", "sob"));
            assertEquals(200, r.getStatus());
            assertSame(t, r.getEntity());
        }
    }

    @Nested
    @DisplayName("POST /tool")
    class CreateTool {

        private Response create(Tool body) {
            return facade.createTool(body, TestSupport.uriInfo(BASE), TestSupport.basic("sob", "sob"));
        }

        @BeforeEach
        void answerSobCredentials() {
            em.answer(q -> q.jpql.equals("named:Credentials.findUser") && "sob".equals(q.params.get("username"))
                    ? List.of(TestSupport.credentials(1L, "sob", "sob"))
                    : List.of());
        }

        @Test
        void authorOtherThanTheAuthenticatedUserIs403() {
            em.put(Customer.class, 2L, TestSupport.customer(2L, "Alice", "alice", "alice"));
            Tool t = newToolBody();
            t.getAuthor().setId(2L);
            Response r = create(t);
            assertEquals(403, r.getStatus());
            assertEquals(Map.of("error", "author does not match the authenticated user"), r.getEntity());
            assertTrue(em.persisted().isEmpty());
        }

        @Test
        void wrongPasswordCannotCreateEvenForItsOwnAuthor() {
            Response r = facade.createTool(newToolBody(), TestSupport.uriInfo(BASE), TestSupport.basic("sob", "bad"));
            assertEquals(403, r.getStatus());
            assertTrue(em.persisted().isEmpty());
        }

        private void assertBadRequest(Response r, String message) {
            assertEquals(400, r.getStatus());
            assertEquals(Map.of("error", message), r.getEntity());
            assertTrue(em.persisted().isEmpty());
        }

        @Test
        void missingBodyIs400() {
            assertBadRequest(create(null), "name and code are required");
        }

        @Test
        void blankNameIs400() {
            Tool t = newToolBody();
            t.setName("  ");
            assertBadRequest(create(t), "name and code are required");
        }

        @Test
        void missingNameIs400() {
            Tool t = newToolBody();
            t.setName(null);
            assertBadRequest(create(t), "name and code are required");
        }

        @Test
        void missingCodeIs400() {
            Tool t = newToolBody();
            t.setCode(null);
            assertBadRequest(create(t), "name and code are required");
        }

        @Test
        void blankCodeIs400() {
            Tool t = newToolBody();
            t.setCode("\n");
            assertBadRequest(create(t), "name and code are required");
        }

        @Test
        void missingAuthorIs400() {
            Tool t = newToolBody();
            t.setAuthor(null);
            assertBadRequest(create(t), "author does not exist");
        }

        @Test
        void authorWithoutIdIs400() {
            Tool t = newToolBody();
            t.setAuthor(new Customer());
            assertBadRequest(create(t), "author does not exist");
        }

        @Test
        void unknownAuthorIs400() {
            Tool t = newToolBody();
            t.getAuthor().setId(3L);
            assertBadRequest(create(t), "author does not exist");
        }

        @Test
        @DisplayName("201: server id/date, managed author, python by default")
        void validToolIsCreatedWithDefaultLanguage() {
            Tool t = newToolBody();
            t.setId(777L);
            t.setCreationDate(new Date(0L));
            em.nextId(50L);

            long before = System.currentTimeMillis();
            Response r = create(t);
            long after = System.currentTimeMillis();

            assertEquals(201, r.getStatus());
            assertEquals(URI.create(BASE + "/50"), r.getLocation());
            assertEquals(Map.of("id", 50L), r.getEntity());
            assertEquals(List.of(t), em.persisted());
            assertSame(sob, t.getAuthor());
            assertEquals("python", t.getLanguage());
            assertTrue(t.getCreationDate().getTime() >= before && t.getCreationDate().getTime() <= after);
        }

        @Test
        void blankLanguageBecomesPython() {
            Tool t = newToolBody();
            t.setLanguage("   ");
            assertEquals(201, create(t).getStatus());
            assertEquals("python", t.getLanguage());
        }

        @Test
        void explicitLanguageIsKept() {
            Tool t = newToolBody();
            t.setLanguage("javascript");
            assertEquals(201, create(t).getStatus());
            assertEquals("javascript", t.getLanguage());
        }
    }

    @Test
    void entityManagerIsTheInjectedOne() {
        assertSame(em.get(), facade.getEntityManager());
    }
}
