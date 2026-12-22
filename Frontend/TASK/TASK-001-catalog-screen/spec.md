# Spec 01: Paginated and Filterable Public Prompt Catalog

## Context
The Practice 2 Jakarta MVC frontend needs a public landing page displaying the catalog of prompts stored in the Practice 1 REST backend. Prompts must be ordered alphabetically by title, paginated in 3×3 pages (9 items per page), and filterable by author and tag using database-level queries through the REST API.

## Goal
Deliver a pure server-side Jakarta MVC catalog page (`/prompts`, also serving as the landing route) backed by paginated REST queries, styled with Bootstrap 5.3.x in a responsive 3×3 grid, with top filter controls (`author` and `tag`), pagination controls, and a placeholder blank destination when clicking a prompt title.

## Locked Decisions
- **D1 (Rendering):** Pure server-side Jakarta MVC (Controller → JSP + JSTL/EL). No AJAX/SPA rendering and no browser-to-Backend REST calls.
- **D2 (Filters):** `author` (exact match text input) and `tag` (`<select>` dropdown populated dynamically from the Backend database via `GET /prompt/tags`).
- **D3 (Backend JPQL):** Dynamic JPQL built with `StringBuilder` and named parameters (`:author`, `:tag`) in `PromptFacadeREST` (Derby-compatible, SQL/JPQL-injection safe).
- **D4 (Pagination):** Optional `page` and `size` query parameters on `GET /prompt` using JPA `setFirstResult`/`setMaxResults` plus `X-Total-Count` response header. Omitting them preserves full-list Practice 1 behavior.
- **D5 (DTOs):** Frontend-only view DTOs (`PromptCardDTO`, `CatalogPageDTO`). No DTO layer added to the Backend.
- **D6 (Private Prompts in Catalog):** Backend returns `private: true` on reduced private prompt items so the Frontend renders the public/private icon explicitly.
- **D7 (Styling):** Bootstrap 5.3.x responsive grid (`3×3` on desktop, `2` columns on tablet, `1` column on mobile) plus custom CSS hover underline on prompt titles. *(Confirm Bootstrap usage with the lab instructor per Practice 2 rules.)*
- **D8 (Title Click Placeholder):** Plain HTML link (`<a href>`) to a static blank placeholder page (`prompt-placeholder.html`), with zero JavaScript and zero REST calls.

## Functional Requirements
1. **Top Filter Bar (`<form method="get">`):**
   - Text input for `author` (exact username match, e.g., `sob`).
   - Dropdown `<select>` for `tag` with an `"All tags"` default empty option plus all distinct tags returned by the Backend.
   - Submit (`Filter`) and reset (`Clear`) controls. Submitting resets `page` to `1` and keeps active filter values visible in the form.
   - Filtering is executed exclusively in the Backend database query, never in Java/JSP memory.
2. **Responsive 3×3 Prompt Grid:**
   - Displays up to **9 prompts per page**, ordered alphabetically by `title` ascending.
   - Each Bootstrap card displays:
     - Clickable `title` that underlines on mouse hover (`:hover`) and opens the blank placeholder page.
     - Brief description (trimmed cleanly to 20–30 words for public prompts; controlled fallback text for reduced private prompts).
     - `author` name/username.
     - `tags` badges (when present).
     - Clear public/private status icon (e.g., lock vs. globe/unlock badge).
3. **Pagination Controls:**
   - Displays `Previous` and `Next` navigation links (plus current page / total pages indicator) as standard GET links preserving active `author` and `tag` query parameters.
   - `Previous` is disabled on page `1`; `Next` is disabled on the last page.

## Acceptance Criteria
- [ ] Opening the landing page without filters renders at most 9 prompts ordered alphabetically by `title`.
- [ ] Clicking `Next` loads page 2 with the next up to 9 prompts without duplicates or skipped rows; clicking `Previous` returns to page 1.
- [ ] Filtering by an existing `author` (e.g., `sob`) shows only that author's prompts, alphabetically ordered and paginated from page 1.
- [ ] Selecting a `tag` from the dropdown filters prompts by that tag via the Backend database query and preserves the selected option in the dropdown.
- [ ] Combining `author` and `tag` applies both filters simultaneously and preserves them across pagination links.
- [ ] Public and private prompts display distinct public/private icons without null-pointer errors or literal `"null"` strings.
- [ ] Hovering over any prompt title underlines it; clicking it navigates to the blank placeholder page.
- [ ] Calling Backend `GET /rest/api/v1/prompt` without `page`/`size` still passes the existing Practice 1 Postman and Java test suites.
- [ ] Submitting malicious inputs (e.g., `' OR 1=1 --`, `<script>alert(1)</script>`) does not cause SQL/JPQL errors and renders escaped plain text in HTML.

## Edge Cases
- **No matching prompts:** Show a clean empty-state alert (`"No prompts found for the selected filters."`) and hide/disable pagination controls.
- **Invalid or out-of-range `page` parameter** (`page=0`, `page=-3`, `page=999`, `page=abc`): Normalize non-numeric or `< 1` values to `1`; for pages beyond the last page, render empty state with a link back to page `1` (never HTTP 500).
- **Whitespace-only filter values:** Trim inputs before querying; treat empty strings as omitted parameters.
- **Fewer than 9 total prompts:** Render existing cards cleanly without stretching column widths; disable both `Previous` and `Next`.
- **Backend unreachable or HTTP 5xx:** Catch client exceptions in `PromptRestClient` and render a user-friendly error banner inside `prompts.jsp` without exposing stack traces.
- **No tags in database:** Dropdown still renders cleanly with only the `"All tags"` option.

## Out of Scope
- Real prompt detail view and compatible tools listing (Spec 02).
- Tool detail view (Spec 02).
- Login/Logout, session management, private prompt redirect flow, and user profile page (Spec 03).
- Prompt/tool creation forms and optional Pyodide/Ollama local agent (Spec 04).