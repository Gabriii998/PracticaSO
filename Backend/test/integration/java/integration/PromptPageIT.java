package integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import service.PromptFacadeREST;
import testsupport.TestSupport;

/** Pagination and GET /prompt/tags through the real Jersey routing and JSON-B. */
class PromptPageIT extends IntegrationTestBase {

    private long sob;

    @BeforeEach
    void seed() throws SQLException {
        sob = seedCustomer("sob", "sob", "SOB test user");
        seedPrompt("Delta", false, sob, "text");
        seedPrompt("Alpha", false, sob, "text", "code");
        seedPrompt("Charlie", true, sob, "secret");
        seedPrompt("Bravo", false, sob);
        seedPrompt("Echo", false, sob, "text");
    }

    private InProcessJersey.Reply get(String path) {
        return request(em -> {
            PromptFacadeREST facade = new PromptFacadeREST();
            TestSupport.inject(facade, "em", em);
            return new InProcessJersey(facade).call("GET", path, null, null);
        });
    }

    private static int occurrences(String text, String piece) {
        return text.split(piece, -1).length - 1;
    }

    private static void assertTitles(InProcessJersey.Reply reply, String... titles) {
        assertEquals(200, reply.status);
        assertEquals(titles.length, occurrences(reply.body, "\"title\""), reply.body);
        int previous = -1;
        for (String title : titles) {
            int at = reply.body.indexOf("\"" + title + "\"");
            assertTrue(at > previous, reply.body);
            previous = at;
        }
    }

    @Test
    void pagesAreOrderedAndCarryTheTotal() {
        InProcessJersey.Reply first = get("prompt?page=1&size=2");
        assertTitles(first, "Alpha", "Bravo");
        assertEquals("5", first.header("X-Total-Count"));
        assertTitles(get("prompt?page=2&size=2"), "Charlie", "Delta");
        assertTitles(get("prompt?page=3&size=2"), "Echo");
    }

    @Test
    void aPageBeyondTheEndIsEmptyEvenWhenTheOffsetOverflows() {
        assertTitles(get("prompt?page=999"));
        InProcessJersey.Reply huge = get("prompt?page=2147483647&size=50");
        assertTitles(huge);
        assertEquals("5", huge.header("X-Total-Count"));
    }

    @Test
    void filtersApplyToTheCountToo() {
        InProcessJersey.Reply reply = get("prompt?author=sob&tag=text&page=2&size=2");
        assertTitles(reply, "Echo");
        assertEquals("3", reply.header("X-Total-Count"));
    }

    @Test
    void privateItemsAreMarkedWithOrWithoutPagination() {
        InProcessJersey.Reply paged = get("prompt?page=1");
        assertEquals(1, occurrences(paged.body, "\"private\":true"), paged.body);
        assertFalse(paged.body.contains("\"secret\""));

        InProcessJersey.Reply whole = get("prompt");
        assertEquals(1, occurrences(whole.body, "\"private\":true"), whole.body);
        assertNull(whole.header("X-Total-Count"));
    }

    @Test
    void invalidPageOrSizeIs400() {
        for (String query : List.of("page=0", "page=-1", "page=abc", "size=0", "size=51", "page=")) {
            assertEquals(400, get("prompt?" + query).status, query);
        }
    }

    @Test
    void tagsAreDistinctSortedAndPublicOnly() {
        InProcessJersey.Reply reply = get("prompt/tags");
        assertEquals(200, reply.status);
        assertEquals("[\"code\",\"text\"]", reply.body);
    }
}
