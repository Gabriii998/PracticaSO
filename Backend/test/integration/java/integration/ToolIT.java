package integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import model.entities.Tool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import testsupport.TestSupport;

class ToolIT extends IntegrationTestBase {

    private static final String BASE = "http://localhost:8080/Homework1/rest/api/v1/tool";

    private long sob;
    private long alice;
    private long hidden;

    @BeforeEach
    void seed() throws SQLException {
        sob = seedCustomer("sob", "sob", "SOB test user");
        alice = seedCustomer("alice", "alice-pw", "Alice");
        seedTool("word_count", "python", false, sob);
        hidden = seedTool("to_upper", "python", true, sob);
        seedTool("reverse_text", "javascript", false, alice);
        seedTool("lint", "javascript", true, alice);
    }

    private static List<String> names(List<Tool> tools) {
        return tools.stream().map(Tool::getName).collect(Collectors.toList());
    }

    private static Tool body(String json) {
        try (Jsonb jsonb = JsonbBuilder.create()) {
            return jsonb.fromJson(json, Tool.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void allToolsOrderedByName() {
        assertEquals(List.of("lint", "reverse_text", "to_upper", "word_count"),
                names(request(em -> tools(em).list(null, null))));
    }

    @Test
    void authorAndLanguageFiltersRunInTheDatabase() {
        assertEquals(List.of("lint", "reverse_text"), names(request(em -> tools(em).list("alice", null))));
        assertEquals(List.of("to_upper", "word_count"), names(request(em -> tools(em).list(null, "python"))));
        assertEquals(List.of("lint", "reverse_text"), names(request(em -> tools(em).list("alice", "javascript"))));
        assertEquals(List.of(), request(em -> tools(em).list("sob", "javascript")));
        assertEquals(List.of(), request(em -> tools(em).list(null, "Python")), "language match is exact");
    }

    @Test
    @DisplayName("private tools in lists keep id, name, author and language")
    void privateToolSummary() {
        Tool lint = request(em -> tools(em).list(null, null)).get(0);
        assertEquals("lint", lint.getName());
        assertEquals("javascript", lint.getLanguage());
        assertEquals("alice", lint.getAuthor().getUsername());
        assertTrue(lint.isPrivate());
        assertNull(lint.getCode());
        assertNull(lint.getVersion());
        assertNull(lint.getCreationDate());
    }

    @Test
    void privateToolNeedsStoredCredentials() {
        assertEquals(401, request(em -> tools(em).find(hidden, null)).getStatus());
        assertEquals(401, request(em -> tools(em).find(hidden, TestSupport.basic("alice", "wrong"))).getStatus());
        Response ok = request(em -> tools(em).find(hidden, TestSupport.basic("alice", "alice-pw")));
        assertEquals(200, ok.getStatus());
        assertEquals("def to_upper(): pass", ((Tool) ok.getEntity()).getCode());
        assertEquals(404, request(em -> tools(em).find(hidden + 1000, null)).getStatus());
    }

    @Test
    @DisplayName("POST stores the tool with LANG=python by default and the code as a CLOB")
    void createdToolIsStored() throws Exception {
        String longCode = "def big():\n" + "    x = 1\n".repeat(200);
        Tool t = body("{\"id\":4242,\"name\":\"big\",\"description\":\"d\",\"version\":\"3.1\",\"private\":true,"
                + "\"code\":" + quote(longCode) + ",\"author\":{\"id\":" + alice + "}}");

        Response r = request(em -> tools(em).createTool(t, TestSupport.uriInfo(BASE),
                TestSupport.basic("alice", "alice-pw")));

        assertEquals(201, r.getStatus());
        long id = (Long) ((Map<?, ?>) r.getEntity()).get("id");
        assertEquals(URI.create(BASE + "/" + id), r.getLocation());
        assertTrue(id != 4242L);
        List<Object> row = row("SELECT NAME, LANG, VERSION, ISPRIVATE, AUTHOR_ID, CODE FROM TOOL WHERE ID = ?", id);
        assertEquals("big", row.get(0));
        assertEquals("python", row.get(1));
        assertEquals("3.1", row.get(2));
        assertEquals(1, ((Number) row.get(3)).intValue());
        assertEquals(alice, ((Number) row.get(4)).longValue());
        assertEquals(longCode, row.get(5));
    }

    @Test
    void explicitLanguageIsStored() throws SQLException {
        Tool t = body("{\"name\":\"js\",\"code\":\"x\",\"language\":\"javascript\",\"author\":{\"id\":" + sob + "}}");
        long id = (Long) ((Map<?, ?>) request(em -> tools(em).createTool(t, TestSupport.uriInfo(BASE),
                TestSupport.basic("sob", "sob"))).getEntity()).get("id");
        assertEquals("javascript", row("SELECT LANG FROM TOOL WHERE ID = ?", id).get(0));
    }

    @Test
    void invalidToolStoresNothing() throws SQLException {
        long before = count("SELECT COUNT(*) FROM TOOL");
        Tool unknownAuthor = body("{\"name\":\"n\",\"code\":\"x\",\"author\":{\"id\":" + (alice + 77) + "}}");
        assertEquals(400, request(em -> tools(em).createTool(unknownAuthor, TestSupport.uriInfo(BASE), TestSupport.basic("sob", "sob"))).getStatus());
        Tool noCode = body("{\"name\":\"n\",\"author\":{\"id\":" + sob + "}}");
        assertEquals(400, request(em -> tools(em).createTool(noCode, TestSupport.uriInfo(BASE), TestSupport.basic("sob", "sob"))).getStatus());
        assertEquals(before, count("SELECT COUNT(*) FROM TOOL"));
    }

    @Test
    @DisplayName("author impersonation: alice cannot create a tool for sob")
    void authorMustBeTheAuthenticatedUser() throws SQLException {
        long before = count("SELECT COUNT(*) FROM TOOL");
        Tool t = body("{\"name\":\"n\",\"code\":\"x\",\"author\":{\"id\":" + sob + "}}");
        Response r = request(em -> tools(em).createTool(t, TestSupport.uriInfo(BASE),
                TestSupport.basic("alice", "alice-pw")));
        assertEquals(403, r.getStatus());
        assertEquals(Map.of("error", "author does not match the authenticated user"), r.getEntity());
        assertEquals(before, count("SELECT COUNT(*) FROM TOOL"));
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }
}
