package integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import jakarta.ws.rs.core.Response;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import model.entities.Customer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import testsupport.TestSupport;

class CustomerIT extends IntegrationTestBase {

    private long sob;
    private long alice;
    private long carol;

    @BeforeEach
    void seed() throws SQLException {
        sob = seedCustomer("sob", "sob", "SOB test user");
        alice = seedCustomer("alice", "alice-pw", "Alice");
        carol = seedCustomer("carol", "carol-pw", "Carol");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> links(Response r) {
        return (Map<String, Object>) ((Map<String, Object>) r.getEntity()).get("_links");
    }

    @Test
    void findAllReturnsEveryStoredCustomerWithUsername() {
        List<Customer> all = request(em -> customers(em).findAll());
        Map<Long, String> usernames = all.stream()
                .collect(Collectors.toMap(Customer::getId, Customer::getUsername));
        assertEquals(Map.of(sob, "sob", alice, "alice", carol, "carol"), usernames);
    }

    @Test
    @DisplayName("HATEOAS links point to the highest stored id of each author, not other authors'")
    void linksUseTheLastStoredRowOfThatAuthor() throws SQLException {
        long firstPrompt = seedPrompt("first", false, sob);
        long lastPrompt = seedPrompt("second", true, sob);
        long aliceTool = seedTool("alice tool", "python", false, alice);
        long sobTool = seedTool("sob tool", "python", true, sob);
        seedPrompt("alice prompt", false, alice);

        Response r = request(em -> customers(em).find(sob));

        assertEquals(200, r.getStatus());
        assertEquals(Map.of(
                "last-prompt-added", Map.of("href", "/prompt/" + lastPrompt),
                "last-tool-added", Map.of("href", "/tool/" + sobTool)), links(r));
        assertFalse(lastPrompt < firstPrompt);
        assertFalse(sobTool < aliceTool);
        Map<?, ?> body = (Map<?, ?>) r.getEntity();
        assertEquals("sob", body.get("username"));
        assertEquals("sob@example.com", body.get("email"));
        assertFalse(body.containsKey("password"));
    }

    @Test
    void linksOmitMissingResources() throws SQLException {
        long tool = seedTool("only tool", "python", false, alice);
        assertEquals(Map.of("last-tool-added", Map.of("href", "/tool/" + tool)),
                links(request(em -> customers(em).find(alice))));
        assertEquals(Map.of(), links(request(em -> customers(em).find(carol))));
    }

    @Test
    @DisplayName("GET /customer/me finds the stored customer of the credentials' username")
    void meIsTheCustomerOfTheCredentials() {
        Response r = request(em -> customers(em).findMe(TestSupport.basic("alice", "alice-pw")));
        assertEquals(200, r.getStatus());
        Customer me = (Customer) r.getEntity();
        assertEquals(alice, me.getId());
        assertEquals("alice", me.getUsername());
    }

    @Test
    void unknownCustomerIs404() {
        assertEquals(404, request(em -> customers(em).find(carol + 1000)).getStatus());
    }
}
