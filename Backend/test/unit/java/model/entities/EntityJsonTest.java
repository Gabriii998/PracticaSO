package model.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import authn.Credentials;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbException;
import java.io.StringReader;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import testsupport.TestSupport;

/**
 * Accessors of the entities and the JSON-B contract their annotations define:
 * which properties are written to and read from JSON (password and cycles hidden).
 */
class EntityJsonTest {

    private static Jsonb jsonb;

    @BeforeAll
    static void createJsonb() {
        jsonb = JsonbBuilder.create();
    }

    @AfterAll
    static void closeJsonb() throws Exception {
        jsonb.close();
    }

    private static JsonObject toJson(Object entity) {
        return Json.createReader(new StringReader(jsonb.toJson(entity))).readObject();
    }

    @Test
    void customerAccessors() {
        Customer c = new Customer();
        Credentials cred = TestSupport.credentials(3L, "ana", "pw");
        Prompt p = new Prompt();
        Tool t = new Tool();
        c.setId(3L);
        c.setName("Ana");
        c.setEmail("ana@example.com");
        c.setCredentials(cred);
        c.setPrompts(List.of(p));
        c.setTools(List.of(t));

        assertEquals(Long.valueOf(3L), c.getId());
        assertEquals("Ana", c.getName());
        assertEquals("ana@example.com", c.getEmail());
        assertSame(cred, c.getCredentials());
        assertEquals("ana", c.getUsername());
        assertEquals(List.of(p), c.getPrompts());
        assertEquals(List.of(t), c.getTools());
    }

    @Test
    void usernameIsNullWithoutCredentials() {
        assertNull(new Customer().getUsername());
    }

    @Test
    void credentialsAccessors() {
        Credentials c = new Credentials();
        c.setId(9L);
        c.setUsername("u");
        c.setPassword("p");
        assertEquals(Long.valueOf(9L), c.getId());
        assertEquals("u", c.getUsername());
        assertEquals("p", c.getPassword());
    }

    @Test
    void promptAccessors() {
        Prompt p = new Prompt();
        Customer author = new Customer();
        Tool tool = new Tool();
        Date date = new Date(1_000L);
        p.setId(1L);
        p.setTitle("T");
        p.setDescription("D");
        p.setTemplate("X {{y}}");
        p.setPrivate(true);
        p.setTags(List.of("a"));
        p.setCreationDate(date);
        p.setAuthor(author);
        p.setTools(List.of(tool));

        assertEquals(Long.valueOf(1L), p.getId());
        assertEquals("T", p.getTitle());
        assertEquals("D", p.getDescription());
        assertEquals("X {{y}}", p.getTemplate());
        assertTrue(p.isPrivate());
        assertEquals(List.of("a"), p.getTags());
        assertEquals(date, p.getCreationDate());
        assertSame(author, p.getAuthor());
        assertEquals(List.of(tool), p.getTools());
    }

    @Test
    void toolAccessors() {
        Tool t = new Tool();
        Customer author = new Customer();
        Prompt prompt = new Prompt();
        Date date = new Date(2_000L);
        t.setId(2L);
        t.setName("n");
        t.setDescription("d");
        t.setLanguage("python");
        t.setCode("pass");
        t.setVersion("1.2");
        t.setPrivate(true);
        t.setCreationDate(date);
        t.setAuthor(author);
        t.setPrompts(List.of(prompt));

        assertEquals(Long.valueOf(2L), t.getId());
        assertEquals("n", t.getName());
        assertEquals("d", t.getDescription());
        assertEquals("python", t.getLanguage());
        assertEquals("pass", t.getCode());
        assertEquals("1.2", t.getVersion());
        assertTrue(t.isPrivate());
        assertEquals(date, t.getCreationDate());
        assertSame(author, t.getAuthor());
        assertEquals(List.of(prompt), t.getPrompts());
        assertFalse(new Tool().isPrivate(), "tools are public by default");
        assertFalse(new Prompt().isPrivate(), "prompts are public by default");
    }

    @Test
    @DisplayName("Customer JSON: id, name, email, username; never credentials or password")
    void customerJsonHidesCredentials() {
        Customer c = TestSupport.customer(1L, "SOB", "sob", "super-secret");
        c.setPrompts(List.of(new Prompt()));
        c.setTools(List.of(new Tool()));

        JsonObject json = toJson(c);

        assertEquals(Set.of("id", "name", "email", "username"), json.keySet());
        assertEquals(1, json.getInt("id"));
        assertEquals("sob", json.getString("username"));
        assertFalse(jsonb.toJson(c).contains("super-secret"));
    }

    @Test
    @DisplayName("Prompt JSON: tools are not written, the private flag is called 'private'")
    void promptJsonShape() {
        Prompt p = new Prompt();
        p.setId(4L);
        p.setTitle("T");
        p.setDescription("D");
        p.setTemplate("X");
        p.setPrivate(true);
        p.setTags(List.of("a", "b"));
        p.setCreationDate(new Date(0L));
        p.setAuthor(TestSupport.customer(1L, "SOB", "sob", "pw"));
        p.setTools(List.of(new Tool()));

        JsonObject json = toJson(p);

        assertEquals(Set.of("id", "title", "description", "template", "tags",
                "creationDate", "author"), json.keySet());
        assertFalse(json.containsKey("private"), "the private flag is accepted on input but never written");
        assertEquals("a", json.getJsonArray("tags").getString(0));
        assertEquals("b", json.getJsonArray("tags").getString(1));
        assertEquals(Set.of("id", "name", "email", "username"), json.getJsonObject("author").keySet());
    }

    @Test
    @DisplayName("Prompt JSON input: author and tools are read as id references; tools stay writable")
    void promptJsonInput() {
        Prompt p = jsonb.fromJson("{\"title\":\"T\",\"template\":\"X\",\"private\":true,"
                + "\"tags\":[\"a\"],\"author\":{\"id\":1},\"tools\":[{\"id\":2},{\"id\":3}]}", Prompt.class);

        assertEquals("T", p.getTitle());
        assertTrue(p.isPrivate());
        assertEquals(List.of("a"), p.getTags());
        assertEquals(Long.valueOf(1L), p.getAuthor().getId());
        assertEquals(2, p.getTools().size());
        assertEquals(Long.valueOf(2L), p.getTools().get(0).getId());
        assertEquals(Long.valueOf(3L), p.getTools().get(1).getId());
    }

    @Test
    @DisplayName("Tool JSON: prompts are hidden in both directions")
    void toolJsonShape() {
        Tool t = new Tool();
        t.setId(5L);
        t.setName("n");
        t.setDescription("d");
        t.setLanguage("python");
        t.setCode("pass");
        t.setVersion("1");
        t.setCreationDate(new Date(0L));
        t.setAuthor(TestSupport.customer(1L, "SOB", "sob", "pw"));
        t.setPrompts(List.of(new Prompt()));

        assertEquals(Set.of("id", "name", "description", "language", "code", "version",
                "creationDate", "author"), toJson(t).keySet());

        Tool read = jsonb.fromJson("{\"name\":\"n\",\"prompts\":[{\"id\":1}]}", Tool.class);
        assertNull(read.getPrompts());
    }

    @Test
    @DisplayName("'private' accepts the JSON literals true and false on prompts and tools")
    void privateAcceptsJsonBooleans() {
        assertTrue(jsonb.fromJson("{\"private\":true}", Prompt.class).isPrivate());
        assertFalse(jsonb.fromJson("{\"private\":false}", Prompt.class).isPrivate());
        assertTrue(jsonb.fromJson("{\"private\":true}", Tool.class).isPrivate());
        assertFalse(jsonb.fromJson("{\"private\":false}", Tool.class).isPrivate());
        assertFalse(jsonb.fromJson("{\"title\":\"no flag\"}", Prompt.class).isPrivate(), "absent means public");
    }

    @Test
    @DisplayName("'private' rejects strings, numbers and null instead of coercing them to false")
    void privateRejectsNonBooleans() {
        for (String value : new String[]{"\"yes\"", "\"true\"", "\"false\"", "\"\"", "1", "0", "null", "{}", "[]"}) {
            String json = "{\"private\":" + value + "}";
            assertThrows(JsonbException.class, () -> jsonb.fromJson(json, Prompt.class), "Prompt " + json);
            assertThrows(JsonbException.class, () -> jsonb.fromJson(json, Tool.class), "Tool " + json);
        }
    }

    @Test
    @DisplayName("'private' is read from requests but never written in responses")
    void privateIsNotSerialized() {
        Tool t = new Tool();
        t.setPrivate(true);
        assertFalse(toJson(t).containsKey("private"));
        Prompt p = new Prompt();
        p.setPrivate(true);
        assertFalse(toJson(p).containsKey("private"));
    }

    @Test
    @DisplayName("Customer JSON input cannot set credentials")
    void customerJsonInputIgnoresCredentials() {
        Customer c = jsonb.fromJson("{\"name\":\"x\",\"credentials\":{\"username\":\"u\",\"password\":\"p\"}}",
                Customer.class);
        assertEquals("x", c.getName());
        assertNull(c.getCredentials());
    }
}
