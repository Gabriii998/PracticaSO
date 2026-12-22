package deim.urv.cat.homework2.util;

import java.util.regex.Pattern;

/** Keeps the post-login redirect inside this application (no open redirect). */
public final class ReturnUrlValidator {

    public static final String DEFAULT_URL = "/prompts";

    // An allowlist relative to the MVC application path: the catalog or one
    // prompt, with an optional query. Anything else (other hosts, "//", "\",
    // "..", control characters) does not match. "%" must start a complete
    // escape, or building the Location URI would fail. The quantifiers are
    // possessive so that a very long query cannot overflow the stack.
    private static final Pattern ALLOWED =
            Pattern.compile("/prompts(?:/[0-9]+)?(?:\\?(?:[A-Za-z0-9_.~&=+-]++|%[0-9A-Fa-f]{2})*+)?");

    private ReturnUrlValidator() {
    }

    /** The given URL when it is allowed, the catalog otherwise. */
    public static String sanitize(String returnUrl) {
        if (returnUrl == null || !ALLOWED.matcher(returnUrl).matches()) {
            return DEFAULT_URL;
        }
        return returnUrl;
    }
}
