package deim.urv.cat.homework2.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import org.junit.jupiter.api.Test;

class CatalogModelTest {

    private static String words(int count) {
        return String.join(" ", Collections.nCopies(count, "w"));
    }

    private static PromptCardDTO card(String description, boolean restricted) {
        PromptCardDTO card = new PromptCardDTO();
        card.setDescription(description);
        card.setRestricted(restricted);
        return card;
    }

    private static CatalogPageDTO page(int current, long total) {
        return new CatalogPageDTO(Collections.emptyList(), current, 9, total);
    }

    @Test
    void shortDescriptionsKeepAllTheirWords() {
        assertEquals("one two", card("  one \n two  ", false).getBriefDescription());
        assertEquals(words(30), card(words(30), false).getBriefDescription());
    }

    @Test
    void longDescriptionsAreCutAtThirtyWords() {
        assertEquals(words(30) + "…", card(words(31), false).getBriefDescription());
    }

    @Test
    void missingDescriptionsHaveAFallback() {
        assertEquals(PromptCardDTO.PRIVATE_FALLBACK, card(null, true).getBriefDescription());
        assertEquals(PromptCardDTO.NO_DESCRIPTION, card("  ", false).getBriefDescription());
    }

    @Test
    void anEmptyCatalogIsOnePageWithoutNeighbours() {
        assertEquals(1, page(1, 0).getTotalPages());
        assertFalse(page(1, 0).isHasPrevious());
        assertFalse(page(1, 0).isHasNext());
    }

    @Test
    void pageBoundaries() {
        assertEquals(1, page(1, 9).getTotalPages());
        assertEquals(2, page(1, 10).getTotalPages());
        assertTrue(page(1, 10).isHasNext());
        assertTrue(page(2, 10).isHasPrevious());
        assertFalse(page(2, 10).isHasNext());
    }

    @Test
    void aPageBeyondTheEndOffersNoPreviousOrNext() {
        assertFalse(page(999, 10).isHasPrevious());
        assertFalse(page(999, 10).isHasNext());
    }
}
