# Tasks 02: User Authentication, Server Session, and Private Prompt Guard

> Prerequisite: Spec 01 (`01-catalog`) is implemented and verified on GlassFish 6.2.1.

## Phase 1 · Backend Additive Endpoint (`Backend/`)
- [x] **T1.1** Add `@GET @Path("me") @Secured` to `CustomerFacadeREST`, returning the authenticated `Customer` JSON via `TypedQuery` with named parameter `:username` (no password field).
- [x] **T1.2** Add unit/integration tests for `GET /customer/me` (`200` with `sob`/`sob`, `401` without credentials or unknown user, `403` with wrong password).
- [x] **T1.3** Run full Backend Java + Postman suites to confirm zero regressions and document `GET /customer/me` in `Backend/project.md`.

## Phase 2 · Frontend Session, Models & REST Client (`Frontend/`)
- [x] **T2.1** Create `CustomerDTO` in `model/` matching Backend `Customer` JSON (`id`, `name`, `email`, `username`).
- [x] **T2.2** Create `@SessionScoped @Named("userSession") UserSession` bean (`Serializable`) storing `customerId`, `username`, and server-side `authorizationHeader`.
- [x] **T2.3** Implement `ReturnUrlValidator` with unit tests covering valid internal paths, external URLs (`https://...`), protocol-relative URLs (`//...`), backslashes, and CRLF characters.
- [x] **T2.4** Implement `AuthRestClient` (`authenticate(username, password)` calling `GET /customer/me`) and extend `PromptRestClient` with `findPromptById(id, authHeaderOrNull)` handling `200`, `401`, and `404`.

## Phase 3 · Controllers & PRG Routing (`Frontend/`)
- [x] **T3.1** Implement `AuthController` (`GET /login`, `@CsrfProtected POST /login` with session ID rotation + HTTP 303 PRG redirect, and `@CsrfProtected POST /logout` with session invalidation + HTTP 303 PRG redirect).
- [x] **T3.2** Extend `PromptController` with `GET /prompts/{id}` calling `PromptRestClient.findPromptById(...)`: render `prompt-detail-placeholder.jsp` on `200`, redirect (`303`) to `/login?reason=private&returnUrl=...` on `401`, and handle `404`/invalid IDs cleanly.

## Phase 4 · Views & Navbar Integration (`Frontend/`)
- [x] **T4.1** Update `WEB-INF/views/fragments/header.jspf` to show exclusively `"Login"` (logged out) OR `"Benvingut {username}!"` + CSRF-protected `"Logout"` form (logged in).
- [x] **T4.2** Create `WEB-INF/views/login.jsp` (Bootstrap card, top error/private-access alert banners, CSRF hidden input, `returnUrl` hidden input, zero scriptlets, `<c:out>` everywhere, no registration UI).
- [x] **T4.3** Create `WEB-INF/views/prompt-detail-placeholder.jsp` and update `WEB-INF/views/prompts.jsp` so prompt titles link to `/mvc/prompts/${prompt.id}` (removing the obsolete static `prompt-placeholder.html`).

## Phase 5 · End-to-End Verification & Security Audit
- [x] **T5.1** Deploy Backend + Frontend on GlassFish 6.2.1, run `install.jsp`, and verify all Acceptance Criteria (public prompt click, private prompt redirect → `sob`/`sob` login → automatic 303 return to prompt placeholder, F5 reload without resubmission, wrong password error banner, and logout).
- [x] **T5.2** Verify in browser DevTools that `JSESSIONID` is `HttpOnly`, no password/Basic Auth header appears in cookies, `localStorage`, or HTML source, and tampered `returnUrl` / missing CSRF token are rejected.
- [x] **T5.3** Review the full `git diff` against `PROJECT.md` and `Frontend/FRONTEND.md` before moving to Spec 03 (Prompt & Tool detail pages).

## Notes from implementation (2026-12-22)

- `returnUrl` is relative to the MVC application path (`/prompts/{id}`), not `/mvc/prompts/{id}`: Jakarta MVC `redirect:` adds `/mvc` itself.
- Added `Error403.jsp`: rejected CSRF tokens (for example an expired session) showed the raw GlassFish page.
- T5.1/T5.2 were verified with curl and headless Chrome (DevTools protocol), not by hand in a desktop browser.
- T5.3: `Frontend/FRONTEND.md` does not exist; the diff was reviewed against `PROJECT.md`, `CSS.md` and `JAVASCRIPT.md`.
