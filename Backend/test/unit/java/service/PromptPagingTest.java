package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.ws.rs.core.Response;
import java.util.List;
import model.entities.Prompt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.FakeEntityManager;
import testsupport.FakeEntityManager.RecordedQuery;
import testsupport.TestSupport;

class PromptPagingTest {

    private FakeEntityManager em;
    private PromptFacadeREST facade;

    @BeforeEach
    void setUp() {
        em = new FakeEntityManager();
        facade = new PromptFacadeREST();
        TestSupport.inject(facade, "em", em.get());
    }

    private static Prompt privatePrompt() {
        Prompt prompt = new Prompt();
        prompt.setPrivate(true);
        return prompt;
    }

    private void matches(long total, Object... page) {
        em.answer(q -> q.resultClass == Long.class ? List.of(total) : List.of(page));
    }

    @Test
    void thePageIsLimitedInTheDatabaseAndTheCountSharesTheFilters() {
        matches(12, privatePrompt());
        Response response = facade.search("sob", "code", "2", null);

        assertEquals(12L, response.getHeaders().getFirst("X-Total-Count"));
        RecordedQuery count = em.queries().get(0);
        RecordedQuery page = em.queries().get(1);
        assertEquals("SELECT COUNT(p) FROM Prompt p JOIN p.tagEntities t WHERE 1 = 1 AND p.isPrivate = false"
                + " AND p.author.credentials.username = :author AND t.code = :tag", count.jpql);
        assertEquals(count.params, page.params);
        assertEquals(9, page.firstResult);
        assertEquals(9, page.maxResults);
        List<?> items = (List<?>) response.getEntity();
        assertEquals(Boolean.TRUE, ((Prompt) items.get(0)).getPrivateMarker());
    }

    @Test
    void sizeAloneStartsAtTheFirstPage() {
        matches(1, new Prompt());
        facade.search(null, null, null, "5");
        assertEquals(0, em.queries().get(1).firstResult);
        assertEquals(5, em.queries().get(1).maxResults);
    }

    @Test
    void aPageBeyondTheEndOnlyCounts() {
        matches(3);
        Response response = facade.search(null, null, "2", "9");
        assertEquals(List.of(), response.getEntity());
        assertEquals(1, em.queries().size());
    }

    @Test
    void badNumbersAreRejectedBeforeQuerying() {
        for (String[] bad : new String[][]{{"0", "9"}, {"x", "9"}, {"1", "0"}, {"1", "51"}, {"1", "x"}}) {
            assertEquals(400, facade.search(null, null, bad[0], bad[1]).getStatus());
        }
        assertEquals(List.of(), em.queries());
    }

    @Test
    void withoutPageAndSizeThereIsNoTotalButPrivateItemsAreMarked() {
        em.answer(q -> List.of(privatePrompt()));
        Response response = facade.search(null, null, null, null);
        assertNull(response.getHeaders().getFirst("X-Total-Count"));
        assertEquals(Boolean.TRUE, ((Prompt) ((List<?>) response.getEntity()).get(0)).getPrivateMarker());
    }

    @Test
    void tagsComeFromPublicPrompts() {
        em.answer(q -> List.of("code"));
        assertEquals(List.of("code"), facade.usedTags());
        assertEquals("SELECT DISTINCT t.code FROM Prompt p JOIN p.tagEntities t"
                + " WHERE p.isPrivate = false ORDER BY t.code", em.onlyQuery().jpql);
    }
}
