# Spec 02: User Authentication, Server Session, and Private Prompt Guard

## Context
The Practice 2 Jakarta MVC frontend currently renders the public prompt catalog (Spec 01), where every prompt title opens a static blank placeholder. The application now needs user authentication against the Practice 1 REST backend (including the mandatory `sob`/`sob` user), server-side session tracking, navbar state switching (`Login` vs. `Benvingut {username}!`), and an authentication guard when accessing private prompts.

## Goal
Implement pure server-side Jakarta MVC login/logout backed by HTTP Basic verification against a new read-only Backend endpoint (`GET /rest/api/v1/customer/me`), maintain authenticated state in a server-side session (`JSESSIONID`), guard private prompt navigation with automatic post-login return (PRG pattern), and display the authenticated username across all pages.

## Locked Decisions
- **D1 (Backend Verification Endpoint):** Add a read-only `GET /rest/api/v1/customer/me` endpoint annotated with `@Secured` in `Backend` (`CustomerFacadeREST`), reusing `RESTRequestFilter` without changing any existing Practice 1 route.
- **D2 (Private Prompt Guard):** Prompt titles in `prompts.jsp` are standard HTML `<a href>` links pointing to `PromptController` (`GET /prompts/{id}`). The controller delegates access control to Backend `GET /prompt/{id}`: if the Backend responds `401` (private prompt and no valid session), the controller redirects to `/login` with a private-access banner and saves `returnUrl`; if `200` (public prompt or authenticated user), it renders the placeholder detail view (Spec 03 will populate it).
- **D3 (New Account / Registration):** Completely out of scope for Spec 02 (no registration form HTML, link, or backend logic).
- **D4 (Authenticated Header & Profile):** Store `username` (and `customerId`) in server-side session upon successful login and display `"Benvingut {username}!"` + `"Logout"` in the shared navbar. The full user profile page (`GET /profile` with HATEOAS) is deferred to a later spec.
- **D5 (Password Hashing in DB):** Deferred to a later optional spec; keep existing `Credentials` verification intact.

## Functional Requirements
1. **Shared Navbar (`header.jspf`):**
   - When unauthenticated: displays `"Login"` link pointing to `GET /login`. Must NOT display `"Benvingut ..."` or `"Logout"`.
   - When authenticated: displays `"Benvingut {username}!"` and a `"Logout"` button (submitting `POST /logout` with CSRF token). Must NOT display `"Login"`.
2. **Login Page (`GET /login` & `POST /login`):**
   - Renders a Bootstrap-styled login form (`method="post"`) with `username`, `password`, hidden CSRF token, and hidden `returnUrl` (if present).
   - Validates credentials server-side by calling Backend `GET /rest/api/v1/customer/me` with `Authorization: Basic`.
   - **On success (`200`):** Rotates session ID, stores authenticated user data (`username`, `customerId`, and server-side Basic Auth header) in `UserSession`, and redirects using the **PRG pattern** (`303 See Other`) to the validated `returnUrl` (or to `/prompts` if none).
   - **On failure (`401` / `403` / empty fields):** Re-renders `login.jsp` with a visible top error alert (`"Invalid username or password."`), preserving the entered `username` (never the password) and `returnUrl`.
3. **Private Prompt Access Guard (`GET /prompts/{id}`):**
   - Calls Backend `GET /prompt/{id}` (attaching the Basic Auth header from `UserSession` only if the user is authenticated).
   - If the Backend returns `401`: redirects (`303`) to `/login?reason=private&returnUrl=/prompts/{id}`. On `/login`, `reason=private` renders the top notice: `"This prompt / tool is private. Log in is required to access the content."`
   - If the Backend returns `200`: renders `WEB-INF/views/prompt-detail-placeholder.jsp`.
   - If the Backend returns `404`: renders a clean not-found view/message (no HTTP 500).
4. **Logout (`POST /logout`):**
   - Protected by `@CsrfProtected`.
   - Invalidates the server-side `HttpSession` and redirects (`303`) to `/prompts`.

## Acceptance Criteria
- [ ] Opening the catalog unauthenticated displays `"Login"` in the navbar and never displays `"Benvingut ..."`.
- [ ] Clicking a **public** prompt title while unauthenticated opens the placeholder view without requiring login.
- [ ] Clicking a **private** prompt title while unauthenticated redirects to `/login`, displays `"This prompt / tool is private. Log in is required to access the content."` at the top, and remembers the target prompt URL.
- [ ] Submitting `sob` / `sob` on `/login` authenticates against the Backend, responds with an HTTP `303` redirect (PRG), returns automatically to the page that triggered login (the private prompt placeholder or the catalog), and displays `"Benvingut sob!"` in the navbar.
- [ ] Refreshing the browser (F5) after login does NOT trigger a browser form-resubmission warning.
- [ ] Submitting wrong credentials (unknown user or wrong password) re-renders `/login` with the same generic top error message and does not create an authenticated session.
- [ ] Clicking `"Logout"` invalidates the session, redirects (`303`) to `/prompts`, restores `"Login"` in the navbar, and blocks private prompts again.
- [ ] Attempting `returnUrl=https://evil.example` or `returnUrl=//evil.example` is rejected and safely falls back to `/prompts`.
- [ ] Submitting `POST /login` or `POST /logout` without a valid Jakarta MVC CSRF token is rejected.
- [ ] Existing Practice 1 Backend Java and Postman test suites still pass with zero regressions.

## Edge Cases
- **Direct access to `GET /prompts/{id}` via URL bar** for a private prompt while logged out: intercepted identically to clicking from the catalog.
- **Already authenticated user visiting `GET /login`:** redirects (`303`) directly to `/prompts`.
- **Empty or whitespace-only `username` / `password`:** rejected server-side before calling the Backend, re-rendering `/login` with the top error alert.
- **Backend unavailable during login or prompt check:** caught gracefully; renders a clean error banner without exposing stack traces.
- **Malformed `id` in `/prompts/{id}`** (e.g., `/prompts/abc`): handled cleanly (400/404 view, never HTTP 500).
- **Unknown `reason` query parameter on `/login`:** ignored (never echoed directly into HTML).

## Out of Scope
- User registration / "Create new account" UI, links, or endpoints (deferred to a later spec).
- Full prompt detail content and compatible tools listing (deferred to Detail spec).
- Tool detail view (deferred to Detail spec).
- User profile screen (`GET /profile` and HATEOAS links) when clicking `"Benvingut {username}!"`.
- Password hashing in the Backend database (deferred to optional enhancements spec).