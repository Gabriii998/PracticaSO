package deim.urv.cat.homework2.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReturnUrlValidatorTest {

    private static void assertRejected(String... urls) {
        for (String url : urls) {
            assertEquals("/prompts", ReturnUrlValidator.sanitize(url), String.valueOf(url));
        }
    }

    @Test
    void internalPromptPathsAreKept() {
        for (String url : new String[]{"/prompts", "/prompts/2", "/prompts?tag=code&page=2"}) {
            assertEquals(url, ReturnUrlValidator.sanitize(url));
        }
    }

    @Test
    void missingValuesFallBackToTheCatalog() {
        assertRejected(null, "", "   ");
    }

    @Test
    void externalAndProtocolRelativeUrlsAreRejected() {
        assertRejected("https://evil.example", "http://evil.example/prompts", "//evil.example",
                "//evil.example/prompts", "evil.example", "javascript:alert(1)");
    }

    @Test
    void onlyCompletePercentEscapesAreAccepted() {
        assertRejected("/prompts?tag=%zz", "/prompts?tag=%", "/prompts?tag=a%2", "/prompts?%g0=1");
        assertEquals("/prompts?tag=%C3%a9%20", ReturnUrlValidator.sanitize("/prompts?tag=%C3%a9%20"));
    }

    @Test
    void aVeryLongQueryDoesNotOverflow() {
        String url = "/prompts?q=" + String.join("", java.util.Collections.nCopies(100_000, "a%20"));
        assertEquals(url, ReturnUrlValidator.sanitize(url));
    }

    @Test
    void backslashesAndLineBreaksAreRejected() {
        assertRejected("/\\evil.example", "\\\\evil.example", "/prompts\\..\\x",
                "/prompts\r\nSet-Cookie: a=b", "/prompts/2\n", "/prompts?a=1\r");
    }

    @Test
    void pathsOutsideTheAllowedPrefixAreRejected() {
        assertRejected("/", "/login", "/logout", "/promptsevil", "/prompts/abc", "/prompts/../login",
                "/prompts/2/../../x", "/mvc/prompts/2");
    }
}
