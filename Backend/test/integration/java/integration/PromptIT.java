package integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import model.entities.Prompt;
import model.entities.Tool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import testsupport.TestSupport;

class PromptIT extends IntegrationTestBase {

    private static final String BASE = "http://localhost:8080/Homework1/rest/api/v1/prompt";

    private long sob;
    private long alice;
    private long publicTool;
    private long privateTool;

    @BeforeEach
    void seedUsersAndTools() throws SQLException {
        sob = seedCustomer("sob", "sob", "SOB test user");
        alice = seedCustomer("alice", "alice-pw", "Alice");
        publicTool = seedTool("word_count", "python", false, sob);
        privateTool = seedTool("to_upper", "python", true, sob);
    }

    private static List<String> titles(List<Prompt> prompts) {
        return prompts.stream().map(Prompt::getTitle).collect(Collectors.toList());
    }

    private Jsonb jsonb() {
        return JsonbBuilder.create();
    }

    @Nested
    @DisplayName("GET /prompt filters run in the database")
    class Listing {

        private long codeReview;

        @BeforeEach
        void seedPrompts() throws SQLException {
            seedPrompt("Summarize", false, sob, "text", "nlp");
            codeReview = seedPrompt("Code review", true, sob, "code");
            seedPrompt("Translate", false, alice, "text");
            seedPrompt("Brainstorm", false, alice);
        }

        @Test
        void allPromptsOrderedByTitle() {
            List<Prompt> all = request(em -> prompts(em).list(null, null));
            assertEquals(List.of("Brainstorm", "Code review", "Summarize", "Translate"), titles(all));
        }

        @Test
        void authorFilterUsesTheCredentialsUsername() {
            assertEquals(List.of("Brainstorm", "Translate"), titles(request(em -> prompts(em).list("alice", null))));
            assertEquals(List.of("Code review", "Summarize"), titles(request(em -> prompts(em).list("sob", null))));
        }

        @Test
        void authorFilterDoesNotMatchTheCustomerName() {
            assertEquals(List.of(), request(em -> prompts(em).list("Alice", null)));
        }

        @Test
        void tagFilter() {
            assertEquals(List.of("Summarize", "Translate"), titles(request(em -> prompts(em).list(null, "text"))));
            assertEquals(List.of("Summarize"), titles(request(em -> prompts(em).list(null, "nlp"))));
        }

        @Test
        void tagAndAuthorTogether() {
            assertEquals(List.of("Translate"), titles(request(em -> prompts(em).list("alice", "text"))));
            assertEquals(List.of(), request(em -> prompts(em).list("alice", "code")));
        }

        @Test
        void unknownFilterValuesGiveEmptyLists() {
            assertEquals(List.of(), request(em -> prompts(em).list("nobody", null)));
            assertEquals(List.of(), request(em -> prompts(em).list(null, "missing")));
        }

        @Test
        @DisplayName("a private prompt is listed with id, title, author and its stored date only")
        void privatePromptSummaryFromDatabase() {
            Prompt summary = request(em -> prompts(em).list(null, "code")).get(0);
            assertEquals(Long.valueOf(codeReview), summary.getId());
            assertEquals("Code review", summary.getTitle());
            assertEquals("sob", summary.getAuthor().getUsername());
            assertEquals(SEEDED_AT.getTime(), summary.getCreationDate().getTime());
            assertTrue(summary.isPrivate());
            assertNull(summary.getTemplate());
            assertNull(summary.getDescription());
            assertNull(summary.getTags());
        }
    }

    @Nested
    @DisplayName("GET /prompt/{id} and /prompt/{id}/tools with stored credentials")
    class Reading {

        private long open;
        private long hidden;

        @BeforeEach
        void seedPrompts() throws SQLException {
            open = seedPrompt("Open", false, sob, "a", "b");
            hidden = seedPrompt("Hidden", true, sob);
            seedLink(open, publicTool);
            seedLink(open, privateTool);
        }

        @Test
        @DisplayName("the stored prompt serializes after the transaction, without tools")
        void publicPromptJsonAfterCommit() throws Exception {
            Response r = request(em -> prompts(em).find(open, null));
            assertEquals(200, r.getStatus());
            String json;
            try (Jsonb jsonb = jsonb()) {
                json = jsonb.toJson(r.getEntity());
            }
            Map<String, Object> parsed;
            try (Jsonb jsonb = jsonb()) {
                parsed = jsonb.fromJson(json, Map.class);
            }
            assertEquals("Open", parsed.get("title"));
            assertEquals("Template of Open {{x}}", parsed.get("template"));
            assertEquals(List.of("a", "b"), parsed.get("tags"));
            assertEquals(Boolean.FALSE, parsed.get("private"));
            assertEquals("sob", ((Map<?, ?>) parsed.get("author")).get("username"));
            assertTrue(!parsed.containsKey("tools"));
        }

        @Test
        void privatePromptNeedsTheStoredPassword() {
            assertEquals(401, request(em -> prompts(em).find(hidden, null)).getStatus());
            assertEquals(401, request(em -> prompts(em).find(hidden, TestSupport.basic("sob", "wrong"))).getStatus());
            assertEquals(401, request(em -> prompts(em).find(hidden, TestSupport.basic("ghost", "sob"))).getStatus());
            Response ok = request(em -> prompts(em).find(hidden, TestSupport.basic("alice", "alice-pw")));
            assertEquals(200, ok.getStatus());
            assertEquals("Hidden", ((Prompt) ok.getEntity()).getTitle());
        }

        @Test
        void unknownPromptIs404() {
            assertEquals(404, request(em -> prompts(em).find(hidden + 1000, null)).getStatus());
            assertEquals(404, request(em -> prompts(em).tools(hidden + 1000, null)).getStatus());
        }

        @Test
        @DisplayName("tools of a prompt come from PROMPT_TOOL; private ones are reduced for anonymous callers")
        void toolsOfAPrompt() {
            Response anonymous = request(em -> prompts(em).tools(open, null));
            assertEquals(200, anonymous.getStatus());
            @SuppressWarnings("unchecked")
            Map<Long, Tool> byId = ((List<Tool>) anonymous.getEntity()).stream()
                    .collect(Collectors.toMap(Tool::getId, t -> t));
            assertEquals(2, byId.size());
            assertEquals("def word_count(): pass", byId.get(publicTool).getCode());
            assertNull(byId.get(privateTool).getCode());
            assertEquals("to_upper", byId.get(privateTool).getName());

            Response authenticated = request(em -> prompts(em).tools(open, TestSupport.basic("sob", "sob")));
            @SuppressWarnings("unchecked")
            List<Tool> full = (List<Tool>) authenticated.getEntity();
            assertTrue(full.stream().allMatch(t -> t.getCode() != null));
        }

        @Test
        void promptWithoutStoredToolsIs204() {
            assertEquals(204, request(em -> prompts(em).tools(hidden, TestSupport.basic("sob", "sob"))).getStatus());
            assertEquals(401, request(em -> prompts(em).tools(hidden, null)).getStatus());
        }
    }

    @Nested
    @DisplayName("POST /prompt stores rows")
    class Creating {

        private Prompt body(String json) {
            try (Jsonb jsonb = jsonb()) {
                return jsonb.fromJson(json, Prompt.class);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Test
        @DisplayName("the JSON body is stored with author FK, tags, tools and a server-side id and date")
        void createdPromptIsStored() throws SQLException {
            Prompt p = body("{\"id\":9999,\"title\":\"Explain\",\"description\":\"d\",\"template\":\"Explain {{x}}\","
                    + "\"private\":true,\"tags\":[\"edu\",\"text\"],"
                    + "\"author\":{\"id\":" + alice + "},\"tools\":[{\"id\":" + privateTool + "},{\"id\":" + publicTool + "}]}");

            long before = System.currentTimeMillis();
            Response r = request(em -> prompts(em).createPrompt(p, TestSupport.uriInfo(BASE)));
            long after = System.currentTimeMillis();

            assertEquals(201, r.getStatus());
            long id = (Long) ((Map<?, ?>) r.getEntity()).get("id");
            assertEquals(URI.create(BASE + "/" + id), r.getLocation());
            assertTrue(id != 9999L);

            List<Object> row = row("SELECT TITLE, DESCRIPTION, TEMPLATE, ISPRIVATE, AUTHOR_ID, CREATIONDATE"
                    + " FROM PROMPT WHERE ID = ?", id);
            assertEquals("Explain", row.get(0));
            assertEquals("d", row.get(1));
            assertEquals("Explain {{x}}", row.get(2));
            assertEquals(1, ((Number) row.get(3)).intValue());
            assertEquals(alice, ((Number) row.get(4)).longValue());
            long stored = ((Timestamp) row.get(5)).getTime();
            assertTrue(stored >= before - 1 && stored <= after + 1, "creation date set by the server");
            assertEquals(List.of("edu", "text"),
                    column("SELECT TAGS FROM PROMPT_TAGS WHERE PROMPT_ID = ? ORDER BY TAGS", id));
            assertEquals(List.of(publicTool, privateTool),
                    column("SELECT TOOLS_ID FROM PROMPT_TOOL WHERE PROMPTS_ID = ? ORDER BY TOOLS_ID", id)
                            .stream().map(v -> ((Number) v).longValue()).collect(Collectors.toList()));
            assertEquals(1L, count("SELECT COUNT(*) FROM PROMPT"));
        }

        @Test
        @DisplayName("a template of 3000 characters (far beyond the old 255) is stored whole")
        void longTemplateIsStored() throws SQLException {
            String template = "x".repeat(3000);
            Prompt p = body("{\"title\":\"Long\",\"template\":\"" + template + "\",\"author\":{\"id\":" + sob + "}}");
            Response r = request(em -> prompts(em).createPrompt(p, TestSupport.uriInfo(BASE)));
            assertEquals(201, r.getStatus());
            long id = (Long) ((Map<?, ?>) r.getEntity()).get("id");
            assertEquals(template, row("SELECT TEMPLATE FROM PROMPT WHERE ID = ?", id).get(0));
        }

        @Test
        void invalidReferencesStoreNothing() throws SQLException {
            Prompt unknownTool = body("{\"title\":\"T\",\"template\":\"X\",\"author\":{\"id\":" + sob + "},"
                    + "\"tools\":[{\"id\":" + publicTool + "},{\"id\":" + (privateTool + 500) + "}]}");
            Response r1 = request(em -> prompts(em).createPrompt(unknownTool, TestSupport.uriInfo(BASE)));
            assertEquals(400, r1.getStatus());
            assertEquals(Map.of("error", "some tool does not exist"), r1.getEntity());

            Prompt unknownAuthor = body("{\"title\":\"T\",\"template\":\"X\",\"author\":{\"id\":" + (alice + 500) + "}}");
            Response r2 = request(em -> prompts(em).createPrompt(unknownAuthor, TestSupport.uriInfo(BASE)));
            assertEquals(Map.of("error", "author does not exist"), r2.getEntity());

            assertEquals(0L, count("SELECT COUNT(*) FROM PROMPT"));
            assertEquals(0L, count("SELECT COUNT(*) FROM PROMPT_TOOL"));
        }
    }

    @Nested
    @DisplayName("PUT /prompt/{id}/tools replaces PROMPT_TOOL rows")
    class Relinking {

        private long prompt;
        private long otherTool;

        @BeforeEach
        void seedRelinkFixture() throws SQLException {
            prompt = seedPrompt("Relink me", false, sob);
            otherTool = seedTool("reverse", "javascript", false, alice);
            seedLink(prompt, publicTool);
        }

        private List<Long> linkedTools() throws SQLException {
            return column("SELECT TOOLS_ID FROM PROMPT_TOOL WHERE PROMPTS_ID = ? ORDER BY TOOLS_ID", prompt)
                    .stream().map(v -> ((Number) v).longValue()).collect(Collectors.toList());
        }

        @Test
        void replaceTheToolSet() throws SQLException {
            Response r = request(em -> prompts(em).setTools(prompt, List.of(otherTool, privateTool)));
            assertEquals(204, r.getStatus());
            assertEquals(List.of(privateTool, otherTool), linkedTools());
        }

        @Test
        void emptyListUnlinksEverything() throws SQLException {
            assertEquals(204, request(em -> prompts(em).setTools(prompt, List.of())).getStatus());
            assertEquals(List.of(), linkedTools());
            assertEquals(2L + 1L, count("SELECT COUNT(*) FROM TOOL"), "tools themselves are not deleted");
        }

        @Test
        void unknownToolKeepsTheStoredLinks() throws SQLException {
            Response r = request(em -> prompts(em).setTools(prompt, List.of(otherTool, otherTool + 900)));
            assertEquals(400, r.getStatus());
            assertEquals(List.of(publicTool), linkedTools());
        }

        @Test
        void unknownPromptChangesNothing() throws SQLException {
            assertEquals(404, request(em -> prompts(em).setTools(prompt + 900, List.of(otherTool))).getStatus());
            assertEquals(List.of(publicTool), linkedTools());
        }
    }
}
