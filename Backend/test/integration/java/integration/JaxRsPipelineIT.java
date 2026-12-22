package integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import authn.RESTRequestFilter;
import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.persistence.EntityManager;
import java.io.StringReader;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import service.JsonBodyErrorMapper;
import testsupport.TestSupport;

/**
 * JAX-RS pipeline boundary: Jersey routing, the @Secured filter, JSON-B body
 * reading/writing and JsonBodyErrorMapper, over the real persistence unit.
 * Regression guard for request bodies that used to escape as container 500s.
 */
class JaxRsPipelineIT extends IntegrationTestBase {

    private EntityManager em;
    private InProcessJersey jersey;
    private long sob;
    private long tool;
    private long prompt;

    @BeforeEach
    void startJersey() throws SQLException {
        sob = seedCustomer("sob", "sob", "SOB test user");
        tool = seedTool("word_count", "python", false, sob);
        prompt = seedPrompt("Private prompt", true, sob, "code");
        seedLink(prompt, tool);

        em = newEntityManager();
        RESTRequestFilter filter = new RESTRequestFilter();
        TestSupport.inject(filter, "em", em);
        jersey = new InProcessJersey(prompts(em), tools(em), customers(em), filter, JsonBodyErrorMapper.class);
    }

    @AfterEach
    void closeEntityManager() {
        em.close();
    }

    /** One request in one transaction, as the container would run it. */
    private InProcessJersey.Reply call(String method, String path, String authorization, String body) {
        em.getTransaction().begin();
        try {
            return jersey.call(method, path, authorization, body);
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().commit();
            }
            em.clear();
        }
    }

    private static JsonObject object(String json) {
        return Json.createReader(new StringReader(json)).readObject();
    }

    private static JsonArray array(String json) {
        return Json.createReader(new StringReader(json)).readArray();
    }

    private void assertJsonError(InProcessJersey.Reply reply, String message) {
        assertEquals(400, reply.status);
        assertTrue(reply.header("Content-Type").startsWith("application/json"), reply.header("Content-Type"));
        assertEquals(Json.createObjectBuilder().add("error", message).build(), object(reply.body));
    }

    @Test
    @DisplayName("GET /customer/me with sob/sob -> 200 with exactly id, name, email, username")
    void meReturnsTheAuthenticatedCustomer() {
        InProcessJersey.Reply reply = call("GET", "customer/me", TestSupport.basic("sob", "sob"), null);
        assertEquals(200, reply.status);
        JsonObject me = object(reply.body);
        assertEquals(Set.of("id", "name", "email", "username"), me.keySet());
        assertEquals(sob, me.getJsonNumber("id").longValue());
        assertEquals("sob", me.getString("username"));
    }

    @Test
    @DisplayName("GET /customer/me: 401 without credentials or unknown user, 403 wrong password")
    void meRejectsBadCredentials() {
        InProcessJersey.Reply anonymous = call("GET", "customer/me", null, null);
        assertEquals(401, anonymous.status);
        assertEquals("Basic realm=\"Homework1\"", anonymous.header("WWW-Authenticate"));
        assertEquals(401, call("GET", "customer/me", TestSupport.basic("nobody", "x"), null).status);
        assertEquals(403, call("GET", "customer/me", TestSupport.basic("sob", "wrong"), null).status);
        assertEquals(401, call("GET", "customer/me", TestSupport.basic("sob", "sob:junk"), null).status);
    }

    @Test
    @DisplayName("POST /prompt with truncated JSON -> 400 malformed JSON body, nothing stored")
    void malformedPromptBody() throws SQLException {
        assertJsonError(call("POST", "prompt", TestSupport.basic("sob", "sob"), "{\"title\": "), "malformed JSON body");
        assertEquals(1L, count("SELECT COUNT(*) FROM PROMPT"));
    }

    @Test
    @DisplayName("POST /tool with a string author -> 400 invalid JSON body, nothing stored")
    void wrongTypeInToolBody() throws SQLException {
        assertJsonError(call("POST", "tool", TestSupport.basic("sob", "sob"),
                "{\"name\":\"n\",\"code\":\"x\",\"author\":\"sob\"}"), "invalid JSON body");
        assertEquals(1L, count("SELECT COUNT(*) FROM TOOL"));
    }

    @Test
    @DisplayName("PUT /prompt/{id}/tools with [\"abc\"] -> 400 invalid JSON body, links unchanged")
    void wrongTypeInIdList() throws SQLException {
        assertJsonError(call("PUT", "prompt/" + prompt + "/tools", TestSupport.basic("sob", "sob"), "[\"abc\"]"),
                "invalid JSON body");
        assertEquals(List.of(tool), column("SELECT TOOLS_ID FROM PROMPT_TOOL WHERE PROMPTS_ID = ?", prompt)
                .stream().map(v -> ((Number) v).longValue()).collect(Collectors.toList()));
    }

    @Test
    @DisplayName("\"private\": \"yes\" (or \"true\") -> 400 invalid JSON body instead of a public resource")
    void nonBooleanPrivateFlagIsRejected() throws SQLException {
        String sobAuth = TestSupport.basic("sob", "sob");
        assertJsonError(call("POST", "tool", sobAuth,
                "{\"name\":\"n\",\"code\":\"x\",\"private\":\"yes\",\"author\":{\"id\":" + sob + "}}"), "invalid JSON body");
        assertJsonError(call("POST", "prompt", sobAuth,
                "{\"title\":\"t\",\"template\":\"x\",\"private\":\"true\",\"author\":{\"id\":" + sob + "}}"), "invalid JSON body");
        assertEquals(1L, count("SELECT COUNT(*) FROM TOOL"));
        assertEquals(1L, count("SELECT COUNT(*) FROM PROMPT"));
    }

    @Test
    @DisplayName("\"private\": true is stored as private (ISPRIVATE = 1)")
    void booleanPrivateFlagIsStored() throws SQLException {
        InProcessJersey.Reply reply = call("POST", "tool", TestSupport.basic("sob", "sob"),
                "{\"name\":\"n\",\"code\":\"x\",\"private\":true,\"author\":{\"id\":" + sob + "}}");
        assertEquals(201, reply.status);
        long id = object(reply.body).getJsonNumber("id").longValue();
        assertEquals(1, ((Number) row("SELECT ISPRIVATE FROM TOOL WHERE ID = ?", id).get(0)).intValue());
    }

    @Test
    @DisplayName("the @Secured filter runs before the body is read: no credentials -> 401 even for bad JSON")
    void authenticationBeforeBody() {
        assertEquals(401, call("POST", "tool", null, "{\"name\": ").status);
        assertEquals(403, call("POST", "tool", TestSupport.basic("sob", "nope"), "{\"name\": ").status);
    }

    @Test
    @DisplayName("POST /tool -> 201 with Location and {\"id\"} written by JSON-B; the row exists")
    void createToolThroughThePipeline() throws SQLException {
        InProcessJersey.Reply reply = call("POST", "tool", TestSupport.basic("sob", "sob"),
                "{\"name\":\"slugify\",\"code\":\"def s(x): return x\",\"author\":{\"id\":" + sob + "}}");
        assertEquals(201, reply.status);
        long id = object(reply.body).getJsonNumber("id").longValue();
        assertEquals(Set.of("id"), object(reply.body).keySet());
        assertEquals(InProcessJersey.BASE + "tool/" + id, reply.header("Location"));
        assertEquals("python", row("SELECT LANG FROM TOOL WHERE ID = ?", id).get(0));
    }

    @Test
    @DisplayName("GET /prompt serializes the private summary without template, tags or tools")
    void listJsonShape() {
        InProcessJersey.Reply reply = call("GET", "prompt", null, null);
        assertEquals(200, reply.status);
        JsonArray list = array(reply.body);
        assertEquals(1, list.size());
        assertEquals(Set.of("id", "title", "author", "creationDate", "private"), list.getJsonObject(0).keySet());
        assertEquals(Set.of("id", "name", "email", "username"), list.getJsonObject(0).getJsonObject("author").keySet());
    }

    @Test
    @DisplayName("no route leaks the content, tags or tools of a private prompt or tool to anonymous callers")
    void privateResourcesNeverLeak() throws SQLException {
        long open = seedPrompt("Open prompt", false, sob, "text");
        long secretTool = seedTool("secret_tool", "python", true, sob);
        seedLink(open, secretTool);
        String[] secrets = {"about Private prompt", "Template of Private prompt", "\"tags\":[\"code\"]",
            "about secret_tool", "def secret_tool", "\"password\""};

        String[][] anonymousRoutes = {
            {"GET", "prompt"}, {"GET", "prompt?tag=code"}, {"GET", "prompt?author=sob"},
            {"GET", "prompt/" + open + "/tools"}, {"GET", "tool"}, {"GET", "tool?language=python"},
            {"GET", "tool?author=sob"}, {"GET", "customer"}, {"GET", "customer/" + sob}};
        for (String[] route : anonymousRoutes) {
            InProcessJersey.Reply reply = call(route[0], route[1], null, null);
            assertEquals(200, reply.status, route[1]);
            for (String secret : secrets) {
                assertFalse(reply.body.contains(secret), route[1] + " leaks " + secret + ": " + reply.body);
            }
        }
        // The tag filter must not even reveal that a private prompt carries the tag.
        assertEquals("[]", call("GET", "prompt?tag=code", null, null).body);
        // The private ones themselves are closed to anonymous callers.
        assertEquals(401, call("GET", "prompt/" + prompt, null, null).status);
        assertEquals(401, call("GET", "prompt/" + prompt + "/tools", null, null).status);
        assertEquals(401, call("GET", "tool/" + secretTool, null, null).status);
    }

    @Test
    @DisplayName("listings are reduced for every caller, authenticated ones included; the tag filter stays empty")
    void listingsStayReducedWhenAuthenticated() throws SQLException {
        seedCustomer("alice", "alice-pw", "Alice");
        String alice = TestSupport.basic("alice", "alice-pw");
        for (String path : new String[] {"prompt", "prompt?tag=code", "prompt?author=sob"}) {
            InProcessJersey.Reply reply = call("GET", path, alice, null);
            assertEquals(200, reply.status, path);
            assertFalse(reply.body.contains("Template of Private prompt"), path + ": " + reply.body);
            assertFalse(reply.body.contains("\"tags\""), path + ": " + reply.body);
        }
        assertEquals("[]", call("GET", "prompt?tag=code", alice, null).body);
    }

    @Test
    @DisplayName("PUT /prompt/{id}/tools on a private prompt: another user gets 403 JSON, links unchanged")
    void relinkingAPrivatePromptOfAnotherUser() throws SQLException {
        seedCustomer("alice", "alice-pw", "Alice");
        long other = seedTool("other", "python", false, sob);
        InProcessJersey.Reply denied = call("PUT", "prompt/" + prompt + "/tools",
                TestSupport.basic("alice", "alice-pw"), "[" + other + "]");
        assertEquals(403, denied.status);
        assertTrue(denied.header("Content-Type").startsWith("application/json"), denied.header("Content-Type"));
        assertEquals(Json.createObjectBuilder()
                .add("error", "only the author can change the tools of a private prompt").build(), object(denied.body));
        assertEquals(List.of(tool), column("SELECT TOOLS_ID FROM PROMPT_TOOL WHERE PROMPTS_ID = ?", prompt)
                .stream().map(v -> ((Number) v).longValue()).collect(Collectors.toList()));

        assertEquals(204, call("PUT", "prompt/" + prompt + "/tools", TestSupport.basic("sob", "sob"),
                "[" + other + "]").status);
        assertEquals(List.of(other), column("SELECT TOOLS_ID FROM PROMPT_TOOL WHERE PROMPTS_ID = ?", prompt)
                .stream().map(v -> ((Number) v).longValue()).collect(Collectors.toList()));
    }
}
