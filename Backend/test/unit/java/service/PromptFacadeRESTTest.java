package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import model.entities.Customer;
import model.entities.Prompt;
import model.entities.Tag;
import model.entities.Tool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import testsupport.FakeEntityManager;
import testsupport.FakeEntityManager.RecordedQuery;
import testsupport.TestSupport;

class PromptFacadeRESTTest {

    private static final String BASE = "http://localhost:8080/Homework1/rest/api/v1/prompt";
    private static final String GOOD_AUTH = TestSupport.basic("sob", "sob");
    private static final Date CREATED = new Date(1_700_000_000_000L);

    private FakeEntityManager em;
    private PromptFacadeREST facade;
    private Customer sob;
    private Tool publicTool;
    private Tool privateTool;

    @BeforeEach
    void setUp() {
        em = new FakeEntityManager();
        facade = new PromptFacadeREST();
        TestSupport.inject(facade, "em", em.get());
        sob = TestSupport.customer(1L, "SOB", "sob", "sob");
        publicTool = tool(1L, "word_count", false);
        privateTool = tool(2L, "to_upper", true);
        em.put(Customer.class, 1L, sob)
                .put(Tool.class, 1L, publicTool)
                .put(Tool.class, 2L, privateTool);
    }

    private static Tool tool(Long id, String name, boolean isPrivate) {
        Tool t = new Tool();
        t.setId(id);
        t.setName(name);
        t.setDescription("description of " + name);
        t.setLanguage("python");
        t.setCode("def " + name + "(): pass");
        t.setVersion("1.0");
        t.setPrivate(isPrivate);
        return t;
    }

    private Prompt prompt(Long id, String title, boolean isPrivate) {
        Prompt p = new Prompt();
        p.setId(id);
        p.setTitle(title);
        p.setDescription("description of " + title);
        p.setTemplate("template {{x}}");
        p.setPrivate(isPrivate);
        p.setTags(new ArrayList<>(List.of("tag-a", "tag-b")));
        p.setCreationDate(CREATED);
        p.setAuthor(sob);
        p.setTools(new ArrayList<>());
        return p;
    }

    /** Valid POST body: author and tools only carry ids, as the JSON does. */
    private Prompt newPromptBody() {
        Prompt p = new Prompt();
        p.setTitle("New prompt");
        p.setTemplate("Do {{x}}");
        Customer authorRef = new Customer();
        authorRef.setId(1L);
        p.setAuthor(authorRef);
        return p;
    }

    private static Tool toolRef(Long id) {
        Tool t = new Tool();
        t.setId(id);
        return t;
    }

    private void storeSobCredentials() {
        em.answer(q -> q.jpql.equals("named:Credentials.findUser") && "sob".equals(q.params.get("username"))
                ? List.of(TestSupport.credentials(1L, "sob", "sob"))
                : List.of());
    }

    @Nested
    @DisplayName("GET /prompt?author=&tag=")
    class ListPrompts {

        @Test
        void noFiltersOrdersByTitleWithoutParameters() {
            facade.list(null, null);
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT p FROM Prompt p WHERE 1 = 1 ORDER BY p.title, p.id", q.jpql);
            assertEquals(Prompt.class, q.resultClass);
            assertTrue(q.params.isEmpty());
        }

        @Test
        void authorFilterIsAQueryParameter() {
            facade.list("sob", null);
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT p FROM Prompt p WHERE 1 = 1"
                    + " AND p.author.credentials.username = :author ORDER BY p.title, p.id", q.jpql);
            assertEquals(Map.of("author", "sob"), q.params);
        }

        @Test
        void tagFilterJoinsTheTagCollection() {
            facade.list(null, "code");
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT p FROM Prompt p JOIN p.tagEntities t WHERE 1 = 1"
                    + " AND p.isPrivate = false AND t.code = :tag ORDER BY p.title, p.id", q.jpql);
            assertEquals(Map.of("tag", "code"), q.params);
        }

        @Test
        void bothFiltersAreCombined() {
            facade.list("sob", "code");
            RecordedQuery q = em.onlyQuery();
            assertEquals("SELECT p FROM Prompt p JOIN p.tagEntities t WHERE 1 = 1"
                    + " AND p.isPrivate = false AND p.author.credentials.username = :author"
                    + " AND t.code = :tag ORDER BY p.title, p.id", q.jpql);
            assertEquals(Map.of("author", "sob", "tag", "code"), q.params);
        }

        @Test
        void emptyResultStaysEmpty() {
            assertEquals(List.of(), facade.list("nobody", null));
        }

        @Test
        @DisplayName("public prompts are returned untouched, private ones reduced to id/title/author/date")
        void privatePromptsAreSummarised() {
            Prompt open = prompt(10L, "A public", false);
            Prompt hidden = prompt(11L, "B private", true);
            hidden.setTools(new ArrayList<>(List.of(publicTool)));
            em.answer(q -> List.of(open, hidden));

            List<Prompt> result = facade.list(null, null);

            assertEquals(2, result.size());
            assertSame(open, result.get(0));
            Prompt summary = result.get(1);
            assertNotEquals(hidden, summary);
            assertEquals(Long.valueOf(11L), summary.getId());
            assertEquals("B private", summary.getTitle());
            assertSame(sob, summary.getAuthor());
            assertEquals(CREATED, summary.getCreationDate());
            assertTrue(summary.isPrivate());
            assertNull(summary.getDescription());
            assertNull(summary.getTemplate());
            assertNull(summary.getTags());
            assertNull(summary.getTools());
            // The managed entity itself is not modified.
            assertEquals("template {{x}}", hidden.getTemplate());
        }
    }

    @Nested
    @DisplayName("GET /prompt/{id}")
    class FindPrompt {

        @Test
        void unknownIdIs404WithoutAuthLookup() {
            Response r = facade.find(99L, GOOD_AUTH);
            assertEquals(404, r.getStatus());
            assertFalse(r.hasEntity());
            assertTrue(em.queries().isEmpty());
        }

        @Test
        void publicPromptNeedsNoCredentials() {
            Prompt p = prompt(10L, "Public", false);
            em.put(Prompt.class, 10L, p);
            Response r = facade.find(10L, null);
            assertEquals(200, r.getStatus());
            assertSame(p, r.getEntity());
            assertTrue(em.queries().isEmpty());
        }

        @Test
        void privatePromptWithoutCredentialsIs401() {
            em.put(Prompt.class, 11L, prompt(11L, "Private", true));
            Response r = facade.find(11L, null);
            assertEquals(401, r.getStatus());
            assertEquals("Basic realm=\"Homework1\"", r.getHeaderString("WWW-Authenticate"));
            assertFalse(r.hasEntity());
        }

        @Test
        void privatePromptWithWrongPasswordIs401() {
            storeSobCredentials();
            em.put(Prompt.class, 11L, prompt(11L, "Private", true));
            assertEquals(401, facade.find(11L, TestSupport.basic("sob", "bad")).getStatus());
        }

        @Test
        void privatePromptWithValidCredentialsIsReturnedComplete() {
            storeSobCredentials();
            Prompt p = prompt(11L, "Private", true);
            em.put(Prompt.class, 11L, p);
            Response r = facade.find(11L, GOOD_AUTH);
            assertEquals(200, r.getStatus());
            assertSame(p, r.getEntity());
        }
    }

    @Nested
    @DisplayName("POST /prompt")
    class CreatePrompt {

        private Response create(Prompt body) {
            return facade.createPrompt(body, TestSupport.uriInfo(BASE), GOOD_AUTH);
        }

        @BeforeEach
        void answerCredentialsAndCatalog() {
            em.answer(q -> {
                if (q.jpql.equals("named:Credentials.findUser") && "sob".equals(q.params.get("username"))) {
                    return List.of(TestSupport.credentials(1L, "sob", "sob"));
                }
                if (q.jpql.equals("SELECT t FROM Tag t WHERE t.code = :code")) {
                    Object code = q.params.get("code");
                    if ("x".equals(code) || "y".equals(code)) {
                        Tag tag = new Tag();
                        tag.setId("x".equals(code) ? 1L : 2L);
                        tag.setCode((String) code);
                        return List.of(tag);
                    }
                }
                return List.of();
            });
        }

        private void assertBadRequest(Response r, String message) {
            assertEquals(400, r.getStatus());
            assertEquals(Map.of("error", message), r.getEntity());
            assertTrue(em.persisted().isEmpty(), "nothing may be persisted on 400");
        }

        @Test
        void missingBodyIs400() {
            assertBadRequest(create(null), "title and template are required");
        }

        @Test
        void missingTitleIs400() {
            Prompt p = newPromptBody();
            p.setTitle(null);
            assertBadRequest(create(p), "title and template are required");
        }

        @Test
        void blankTitleIs400() {
            Prompt p = newPromptBody();
            p.setTitle(" \t ");
            assertBadRequest(create(p), "title and template are required");
        }

        @Test
        void missingTemplateIs400() {
            Prompt p = newPromptBody();
            p.setTemplate(null);
            assertBadRequest(create(p), "title and template are required");
        }

        @Test
        void emptyTemplateIs400() {
            Prompt p = newPromptBody();
            p.setTemplate("");
            assertBadRequest(create(p), "title and template are required");
        }

        @Test
        void missingAuthorIs400() {
            Prompt p = newPromptBody();
            p.setAuthor(null);
            assertBadRequest(create(p), "author does not exist");
        }

        @Test
        void authorWithoutIdIs400() {
            Prompt p = newPromptBody();
            p.setAuthor(new Customer());
            assertBadRequest(create(p), "author does not exist");
        }

        @Test
        void unknownAuthorIs400() {
            Prompt p = newPromptBody();
            p.getAuthor().setId(42L);
            assertBadRequest(create(p), "author does not exist");
        }

        @Test
        void unknownTagIs400() {
            Prompt p = newPromptBody();
            p.setTags(List.of("x", "nope"));
            assertBadRequest(create(p), "some tag does not exist");
        }

        @Test
        void blankTagIs400() {
            Prompt p = newPromptBody();
            p.setTags(Arrays.asList("x", " "));
            assertBadRequest(create(p), "some tag does not exist");
        }

        @Test
        void duplicatedTagsAreResolvedOnce() {
            Prompt p = newPromptBody();
            p.setTags(List.of("x", "y", "x"));
            assertEquals(201, create(p).getStatus());
            assertEquals(List.of("x", "y"), p.getTags());
        }

        @Test
        void authorOtherThanTheAuthenticatedUserIs403() {
            Customer alice = TestSupport.customer(2L, "Alice", "alice", "alice");
            em.put(Customer.class, 2L, alice);
            Prompt p = newPromptBody();
            p.getAuthor().setId(2L);
            Response r = create(p);
            assertEquals(403, r.getStatus());
            assertEquals(Map.of("error", "author does not match the authenticated user"), r.getEntity());
            assertTrue(em.persisted().isEmpty(), "nothing may be persisted on 403");
        }

        @Test
        void unknownToolIs400() {
            Prompt p = newPromptBody();
            p.setTools(List.of(toolRef(1L), toolRef(77L)));
            assertBadRequest(create(p), "some tool does not exist");
        }

        @Test
        void toolWithoutIdIs400() {
            Prompt p = newPromptBody();
            p.setTools(List.of(new Tool()));
            assertBadRequest(create(p), "some tool does not exist");
        }

        @Test
        @DisplayName("201: server id and date, managed author and tools, Location and {id}")
        void validPromptIsCreated() {
            Prompt p = newPromptBody();
            p.setId(555L);
            p.setCreationDate(new Date(0L));
            p.setTags(List.of("x"));
            p.setTools(List.of(toolRef(2L), toolRef(1L)));
            em.nextId(1000L);

            long before = System.currentTimeMillis();
            Response r = create(p);
            long after = System.currentTimeMillis();

            assertEquals(201, r.getStatus());
            assertEquals(URI.create(BASE + "/1000"), r.getLocation());
            assertEquals(Map.of("id", 1000L), r.getEntity());
            assertEquals(List.of(p), em.persisted());
            assertEquals(Long.valueOf(1000L), p.getId());
            assertSame(sob, p.getAuthor());
            assertEquals(List.of(privateTool, publicTool), p.getTools());
            assertTrue(p.getCreationDate().getTime() >= before && p.getCreationDate().getTime() <= after,
                    "creationDate must be set by the server at request time");
            assertEquals(List.of("x"), p.getTags());
        }

        @Test
        void promptWithoutToolsIsCreatedWithEmptyToolList() {
            Prompt p = newPromptBody();
            Response r = create(p);
            assertEquals(201, r.getStatus());
            assertEquals(List.of(), p.getTools());
        }
    }

    @Nested
    @DisplayName("GET /prompt/{id}/tools")
    class GetTools {

        @Test
        void unknownPromptIs404() {
            assertEquals(404, facade.tools(99L, null).getStatus());
        }

        @Test
        void privatePromptWithoutCredentialsIs401() {
            Prompt p = prompt(11L, "Private", true);
            p.setTools(new ArrayList<>(List.of(publicTool)));
            em.put(Prompt.class, 11L, p);
            Response r = facade.tools(11L, TestSupport.basic("ghost", "x"));
            assertEquals(401, r.getStatus());
            assertFalse(r.hasEntity());
        }

        @Test
        void promptWithoutToolsIs204() {
            em.put(Prompt.class, 10L, prompt(10L, "Public", false));
            Response r = facade.tools(10L, null);
            assertEquals(204, r.getStatus());
            assertFalse(r.hasEntity());
        }

        @Test
        void privatePromptWithoutToolsIs204WhenAuthenticated() {
            storeSobCredentials();
            em.put(Prompt.class, 11L, prompt(11L, "Private", true));
            assertEquals(204, facade.tools(11L, GOOD_AUTH).getStatus());
        }

        @Test
        @DisplayName("anonymous callers get private tools reduced to id/name/author/language")
        void anonymousCallerSeesPrivateToolSummaries() {
            Prompt p = prompt(10L, "Public", false);
            p.setTools(new ArrayList<>(List.of(publicTool, privateTool)));
            em.put(Prompt.class, 10L, p);

            Response r = facade.tools(10L, null);

            assertEquals(200, r.getStatus());
            @SuppressWarnings("unchecked")
            List<Tool> tools = (List<Tool>) r.getEntity();
            assertEquals(2, tools.size());
            assertSame(publicTool, tools.get(0));
            Tool summary = tools.get(1);
            assertEquals(Long.valueOf(2L), summary.getId());
            assertEquals("to_upper", summary.getName());
            assertEquals("python", summary.getLanguage());
            assertTrue(summary.isPrivate());
            assertNull(summary.getCode());
            assertNull(summary.getDescription());
            assertNull(summary.getVersion());
        }

        @Test
        void authenticatedCallerSeesCompletePrivateTools() {
            storeSobCredentials();
            Prompt p = prompt(11L, "Private", true);
            p.setTools(new ArrayList<>(List.of(privateTool, publicTool)));
            em.put(Prompt.class, 11L, p);

            Response r = facade.tools(11L, GOOD_AUTH);

            assertEquals(200, r.getStatus());
            assertEquals(List.of(privateTool, publicTool), r.getEntity());
        }
    }

    @Nested
    @DisplayName("PUT /prompt/{id}/tools")
    class SetTools {

        private Prompt stored;

        @BeforeEach
        void storePrompt() {
            stored = prompt(10L, "Public", false);
            stored.setTools(new ArrayList<>(List.of(publicTool)));
            em.put(Prompt.class, 10L, stored);
        }

        @Test
        void unknownPromptIs404() {
            Response r = facade.setTools(99L, List.of(1L), GOOD_AUTH);
            assertEquals(404, r.getStatus());
            assertFalse(r.hasEntity());
        }

        @Test
        void missingBodyIs400AndKeepsTools() {
            Response r = facade.setTools(10L, null, GOOD_AUTH);
            assertEquals(400, r.getStatus());
            assertEquals(Map.of("error", "some tool does not exist"), r.getEntity());
            assertEquals(List.of(publicTool), stored.getTools());
        }

        @Test
        void unknownToolIs400AndKeepsTools() {
            Response r = facade.setTools(10L, List.of(2L, 404L), GOOD_AUTH);
            assertEquals(400, r.getStatus());
            assertEquals(Map.of("error", "some tool does not exist"), r.getEntity());
            assertEquals(List.of(publicTool), stored.getTools());
        }

        @Test
        void nullToolIdIs400() {
            Response r = facade.setTools(10L, Arrays.asList(1L, null), GOOD_AUTH);
            assertEquals(400, r.getStatus());
            assertEquals(List.of(publicTool), stored.getTools());
        }

        @Test
        void validIdsReplaceTheToolsInRequestOrder() {
            Response r = facade.setTools(10L, List.of(2L, 1L), GOOD_AUTH);
            assertEquals(204, r.getStatus());
            assertFalse(r.hasEntity());
            assertEquals(List.of(privateTool, publicTool), stored.getTools());
        }

        @Test
        void emptyListRemovesAllTools() {
            assertEquals(204, facade.setTools(10L, List.of(), GOOD_AUTH).getStatus());
            assertEquals(List.of(), stored.getTools());
        }

        private Prompt storePrivatePromptOfSob() {
            Prompt hidden = prompt(11L, "Private", true);
            hidden.setTools(new ArrayList<>(List.of(publicTool)));
            em.put(Prompt.class, 11L, hidden);
            return hidden;
        }

        private void storeAliceCredentials() {
            em.answer(q -> q.jpql.equals("named:Credentials.findUser") && "alice".equals(q.params.get("username"))
                    ? List.of(TestSupport.credentials(2L, "alice", "alice-pw"))
                    : List.of());
        }

        @Test
        @DisplayName("a private prompt can only be relinked by its author")
        void privatePromptOfAnotherUserIs403AndKeepsTools() {
            Prompt hidden = storePrivatePromptOfSob();
            storeAliceCredentials();

            Response r = facade.setTools(11L, List.of(2L), TestSupport.basic("alice", "alice-pw"));

            assertEquals(403, r.getStatus());
            assertEquals(Map.of("error", "only the author can change the tools of a private prompt"), r.getEntity());
            assertEquals(List.of(publicTool), hidden.getTools());
        }

        @Test
        void privatePromptWithoutValidCredentialsIs403AndKeepsTools() {
            Prompt hidden = storePrivatePromptOfSob();
            Response r = facade.setTools(11L, List.of(2L), null);
            assertEquals(403, r.getStatus());
            assertEquals(List.of(publicTool), hidden.getTools());
        }

        @Test
        void privatePromptIsRelinkedByItsAuthor() {
            Prompt hidden = storePrivatePromptOfSob();
            storeSobCredentials();
            assertEquals(204, facade.setTools(11L, List.of(2L), GOOD_AUTH).getStatus());
            assertEquals(List.of(privateTool), hidden.getTools());
        }

        @Test
        void publicPromptCanBeRelinkedByAnyAuthenticatedUser() {
            storeAliceCredentials();
            assertEquals(204, facade.setTools(10L, List.of(2L), TestSupport.basic("alice", "alice-pw")).getStatus());
            assertEquals(List.of(privateTool), stored.getTools());
        }
    }

    @Nested
    class Helpers {

        @Test
        void isBlankBoundaries() {
            assertTrue(PromptFacadeREST.isBlank(null));
            assertTrue(PromptFacadeREST.isBlank(""));
            assertTrue(PromptFacadeREST.isBlank("   "));
            assertTrue(PromptFacadeREST.isBlank("\t\n"));
            assertFalse(PromptFacadeREST.isBlank("a"));
            assertFalse(PromptFacadeREST.isBlank(" a "));
        }

        @Test
        void badRequestHasErrorBody() {
            Response r = PromptFacadeREST.badRequest("boom");
            assertEquals(400, r.getStatus());
            assertEquals(Map.of("error", "boom"), r.getEntity());
        }

        @Test
        void entityManagerIsTheInjectedOne() {
            assertSame(em.get(), facade.getEntityManager());
        }
    }
}
