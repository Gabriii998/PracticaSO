# Design 01: Paginated and Filterable Public Prompt Catalog

## 1. End-to-End Request Flow (Pure Jakarta MVC)

```text
Browser (HTML + Bootstrap 5.3.x)
   │  HTTP GET /prompts?author=sob&tag=coding&page=1
   ▼
PromptController (@Controller, Frontend WAR)
   │  Validates & normalizes params (author, tag, page)
   │  Calls PromptRestClient
   ▼
PromptRestClient (jakarta.ws.rs.client.Client, Frontend WAR)
   │  1) GET /Homework1/rest/api/v1/prompt?author=sob&tag=coding&page=1&size=9
   │  2) GET /Homework1/rest/api/v1/prompt/tags
   ▼
PromptFacadeREST (@Stateless, Backend WAR)
   │  TypedQuery with StringBuilder + named parameters + setFirstResult/setMaxResults
   │  Adds X-Total-Count response header
   ▼
Java DB (Derby)
   ▲
   │  JSON response -> mapped to Frontend PromptCardDTO + CatalogPageDTO
PromptController populates Jakarta MVC Models -> returns "prompts.jsp"
   │
   ▼
WEB-INF/views/prompts.jsp (JSTL + EL + <c:out>) -> rendered HTML to Browser

```

**Architectural invariants:**

* The browser never calls `/Homework1/rest/api/v1/*` directly.
* JSP views contain zero Java scriptlets (`<% ... %>`) and zero business logic.
* Frontend never imports Backend JPA entities or connects to Derby.

## 2. Backend Additive Extensions (`Backend/`)

All changes in `PromptFacadeREST` are strictly additive and backwards-compatible with Practice 1:

1. **Optional pagination on `GET /rest/api/v1/prompt`:**
* Accept optional `@QueryParam("page") Integer page` and `@QueryParam("size") Integer size`.
* When both are omitted, execute the existing query unchanged (preserving Practice 1 contract and Postman tests).
* When provided, validate `page >= 1` and `1 <= size <= 50` (default `size = 9`), apply `query.setFirstResult((page - 1) * size)` and `query.setMaxResults(size)`.
* Execute a matching `SELECT COUNT(DISTINCT p)` JPQL query using the exact same `StringBuilder` predicates and named parameters (`:author`, `:tag`) and return the count in response header `X-Total-Count` (returning a `Response` wrapping the list when paginated, or always setting the header via `Response.ok(results).header("X-Total-Count", total).build()`—verify JSON array serialization stays identical).


2. **Reduced private prompt payload (D6):**
* Confirm reduced private prompts include `"private": true` alongside `id`, `title`, `author`, and `creationDate`.


3. **Distinct tags endpoint (`GET /rest/api/v1/prompt/tags`):**
* Read-only endpoint returning a JSON array of distinct tag strings ordered alphabetically (`SELECT DISTINCT t FROM Prompt p JOIN p.tags t ORDER BY t`).



## 3. Frontend Components (`Frontend/`)

### 3.1 Model / View DTOs (`model/`)

* **`PromptCardDTO`**:
* Fields matching Backend JSON: `id` (`Long`), `title` (`String`), `description` (`String`), `isPrivate` (`boolean`, mapped to JSON `"private"`), `tags` (`List<String>`), `author` (`AuthorDTO` with `id`, `name`, `username`), `creationDate` (`String` or `Date`).
* Derived helper `getBriefDescription()`: trims `description` cleanly to a maximum of 25–30 words with `"…"` when longer; returns a clean fallback (`"Private prompt — log in to view details."`) if `isPrivate` is `true` and `description` is null/blank.


* **`CatalogPageDTO`**:
* Fields: `List<PromptCardDTO> items`, `int currentPage`, `int pageSize`, `long totalItems`, `int totalPages`, `boolean hasPrevious`, `boolean hasNext`.
* Pure calculation helper for `totalPages = (int) Math.ceil((double) totalItems / pageSize)` (minimum `1` when empty).



### 3.2 REST Client Adapter (`client/`)

* **`PromptRestClient`** (`@ApplicationScoped` CDI bean):
* Centralizes base URL (`http://localhost:8080/Homework1/rest/api/v1`).
* `CatalogPageDTO findPrompts(String author, String tag, int page, int size)`: builds query params omitting null/blank values, calls `GET /prompt`, reads `X-Total-Count`, deserializes JSON into `List<PromptCardDTO>`, and wraps into `CatalogPageDTO`.
* `List<String> findAllTags()`: calls `GET /prompt/tags` and returns an empty list gracefully if empty.
* Wraps `ProcessingException` / `WebApplicationException` into a checked or dedicated `BackendUnavailableException` so the controller can render a controlled error banner.



### 3.3 Controller (`controller/`)

* **`PromptController`** (`@Controller`, `@Path("/prompts")` plus landing route redirect/binding):
* `@GET`: accepts `@QueryParam("author") String author`, `@QueryParam("tag") String tag`, `@QueryParam("page") String rawPage`.
* Trims `author` and `tag`; parses `rawPage` safely (invalid or `< 1` defaults to `1`).
* Calls `PromptRestClient.findPrompts(author, tag, page, 9)` and `PromptRestClient.findAllTags()`.
* Populates Jakarta MVC `Models`: `catalogPage`, `availableTags`, `selectedAuthor`, `selectedTag`, `errorMessage` (if Backend fails).
* Returns `"prompts.jsp"`.



### 3.4 Views & Static Assets (`web/`)

* **`web/WEB-INF/views/fragments/header.jspf`** and **`footer.jspf`**:
* Shared navbar (application title + static `"Login"` placeholder link for Spec 03) and Bootstrap 5.3.x `<link>` / `<script defer>`.


* **`web/WEB-INF/views/prompts.jsp`**:
* Top `<form method="get" action="${pageContext.request.contextPath}/mvc/prompts">` with `author` input, `tag` `<select>`, `Filter` button, and `Clear` link.
* Bootstrap responsive grid: MOBILE FIRST. Use list format for mobiles and when we are in desktop, use grid 3x3 `<div class="row row-cols-1 row-cols-md-2 row-cols-lg-3 g-4">`.
* Each card links its title with `<a class="prompt-title" href="${pageContext.request.contextPath}/prompt-placeholder.html"><c:out value="${prompt.title}"/></a>`.
* Pagination `<nav aria-label="Catalog pagination">` building links with `<c:url>` so `author` and `tag` query parameters are safely URL-encoded and preserved.


* **`web/prompt-placeholder.html`**:
* Minimal valid blank HTML5 page (placeholder for Spec 02).


* **`web/resources/css/styles.css`**:
* Loaded after Bootstrap 5.3.x.
* `.prompt-title { text-decoration: none; }` and `.prompt-title:hover { text-decoration: underline; }`.
* Card height alignment (`h-100`) and badge styling for public/private indicators and tags.



## 4. Security Verification Matrix

| Threat | Mitigation |
| --- | --- |
| SQL / JPQL Injection | Backend uses `StringBuilder` + JPA named parameters (`:author`, `:tag`) exclusively; never concatenates user input. |
| Reflected / Stored XSS | All dynamic values in `prompts.jsp` rendered with `<c:out value="${...}"/>`; URL parameters built via `<c:url><c:param .../></c:url>`. |
| Parameter Tampering / DoS | `page` normalized to `>= 1`; `size` capped server-side (`1..50`, fixed to `9` in Frontend controller). |
| Information Disclosure | Backend connection/HTTP failures caught and translated into a generic UI error banner; no Java stack traces exposed. |