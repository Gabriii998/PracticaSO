# Tasks 01: Paginated and Filterable Public Prompt Catalog

> Prerequisite: Confirm the official Practice 2 Jakarta MVC starter project is imported under `Frontend/` (replacing the in-memory `UserService` sample) and notify the lab instructor regarding Bootstrap 5.3.x.

## Phase 1 · Backend Additive Extensions (`Backend/`)
- [x] **T1.1** Update `PromptFacadeREST` to support optional `page` and `size` query parameters on `GET /prompt` using JPA `setFirstResult`/`setMaxResults` and returning the `X-Total-Count` response header, preserving full-list behavior when omitted.
- [x] **T1.2** Verify reduced private prompt responses in `GET /prompt` include `"private": true` without breaking existing fields.
- [x] **T1.3** Add read-only `GET /prompt/tags` endpoint in `PromptFacadeREST` returning distinct tags ordered alphabetically via JPQL.
- [x] **T1.4** Ensure `web/install.jsp` seeds at least 11–12 prompts (mixing public/private, authors, and tags) so pagination across at least 2 pages can be verified.
- [x] **T1.5** Add Backend unit/integration tests for pagination (`page`, `size`, `X-Total-Count`) and `GET /prompt/tags`, and run the full Java + Postman test suite to confirm zero regressions.

## Phase 2 · Frontend Models & REST Client (`Frontend/`)
- [x] **T2.1** Configure Jakarta MVC application class (`@ApplicationPath`), CDI (`WEB-INF/beans.xml`), and centralize Backend base URL configuration.
- [x] **T2.2** Implement `AuthorDTO`, `PromptCardDTO` (including 20–30 word `getBriefDescription()` trimming and private fallback), and `CatalogPageDTO` in `model/`.
- [x] **T2.3** Write unit tests for `PromptCardDTO.getBriefDescription()` and `CatalogPageDTO` page calculations (including empty list and boundary cases).
- [x] **T2.4** Implement `PromptRestClient` using `jakarta.ws.rs.client.Client` for `findPrompts(author, tag, page, size)` and `findAllTags()`, with explicit error handling when the Backend is unavailable.

## Phase 3 · Controller & Views (`Frontend/`)
- [x] **T3.1** Implement `PromptController` (`GET /prompts` and landing route) with input trimming, safe `page` parsing, REST client calls, and `Models` population.
- [x] **T3.2** Create shared layout fragments `WEB-INF/views/fragments/header.jspf` and `footer.jspf` including Bootstrap 5.3.x and `web/resources/css/styles.css`.
- [x] **T3.3** Create `web/resources/css/styles.css` with `.prompt-title:hover` underline rule, responsive card polish, and public/private badge styles.
- [x] **T3.4** Create `web/WEB-INF/views/prompts.jsp` using JSTL + EL (`<c:out>`, `<c:url>`, zero scriptlets): filter form (`author` input + `tag` `<select>`), Bootstrap 3×3 grid, empty/error states, and pagination controls.
- [x] **T3.5** Create blank static placeholder page `web/prompt-placeholder.html` linked from each card's title.

## Phase 4 · End-to-End Verification & Human Review
- [x] **T4.1** Deploy both Backend and Frontend WARs on GlassFish 6.2.1, run `install.jsp` once, and verify all Acceptance Criteria and Edge Cases manually in desktop and mobile viewports.
- [x] **T4.2** Run security spot-checks: test `' OR 1=1 --` and `<script>alert(1)</script>` in `author`/`tag`/`page` inputs and verify no SQL errors or script execution occur.
- [x] **T4.3** Review the full `git diff`, confirm compliance with `PROJECT.md` and `Frontend/FRONTEND.md`, and update `Backend/project.md` with the additive pagination and `/prompt/tags` notes.

## Notes from implementation (2026-12-22)

- Frontend project: `Frontend/Homework2` (course starter, Maven; SignUp demo and jQuery left out). `Frontend/UserService` is untouched.
- Reduced private prompts always carry `"private": true`; `install.jsp` seeds 12 prompts. Java and Postman tests updated to match.
- Pending (team): tell the lab instructor about Bootstrap 5.3.x.
