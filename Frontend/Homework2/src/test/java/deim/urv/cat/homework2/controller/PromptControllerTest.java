package deim.urv.cat.homework2.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class PromptControllerTest {

    @Test
    void anythingButAPositiveNumberIsPageOne() {
        for (String raw : new String[]{null, "", "0", "-3", "abc", "99999999999"}) {
            assertEquals(1, PromptController.parsePage(raw), String.valueOf(raw));
        }
        assertEquals(999, PromptController.parsePage(" 999 "));
    }

    @Test
    void onlyPositiveDigitsAreAPromptId() {
        for (String raw : new String[]{null, "", "0", "-1", "+1", "abc", "1.5", "99999999999999999999"}) {
            assertNull(PromptController.parseId(raw), String.valueOf(raw));
        }
        assertEquals(Long.valueOf(12), PromptController.parseId("12"));
    }

    @Test
    void blankFiltersAreOmitted() {
        assertNull(PromptController.trimToNull("   "));
        assertNull(PromptController.trimToNull(null));
        assertEquals("sob", PromptController.trimToNull(" sob "));
    }
}
