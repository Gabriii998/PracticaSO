# Steering: SOB Prompts & Tools Platform (Practice 1 + Practice 2)

Trigger: always active for any task in this repository.
Functional sources of truth:
- Backend REST: `EnunciadoParte1_Backend.pdf` + `Backend/project.md`
- Frontend MVC: Enunciat de la pràctica 2 (Jakarta MVC)

If any steering file contradicts an assignment specification, the assignment wins and the steering file must be updated first.

## 1. Context

Two-tier web platform acting as a centralized repository for reusable LLM **prompts** and executable **tools** (Python and other languages) owned by registered **customers**:
- **Backend (`Backend/`):** Jakarta EE 9 RESTful API over JPA/Derby. Stores and serves metadata only; never executes prompts or tools.
- **Frontend (`Frontend/`):** Jakarta MVC web client consuming the Backend REST API over HTTP/JSON. Provides a public catalog and an authenticated private area. Never accesses the database or JPA directly.

## 2. Stack & Exact Versions

| Component | Version / Value | Notes |
|---|---|---|
| JDK | 17 | Required by GlassFish 6.2.1 |
| Application Server | GlassFish 6.2.1 | Jakarta EE 9, `domain1` |
| Namespace | `jakarta.*` | Never use `javax.*` in new code |
| Backend API | JAX-RS (Jersey) + JSON-B (Yasson) | Context `/Homework1`, base `/rest/api/v1` |
| Backend Persistence | JPA (EclipseLink 3.0) + Java DB (Derby) | `localhost:1527`, PU `Homework1PU` |
| Frontend MVC | Jakarta MVC 2.0 (Eclipse Krazo) + CDI | Verify exact Krazo JAR in P2 starter code |
| Frontend Views | JSP + JSTL + Expression Language (EL) | No Java scriptlets in JSP |
| Frontend REST Client | Jakarta REST Client (`jakarta.ws.rs.client.Client`) | Server-side calls to Backend REST |
| Styling / CSS | External CSS + Bootstrap 5.3.x, mobile first *(confirm with professor; the starter ships 3.3.7)* | Mobile + desktop responsive layout |
| Optional Local Agent | Pyodide (WebAssembly) + local Ollama | Client-side only; zero Backend changes |
| Build System | Backend: NetBeans / Ant. Frontend (`Frontend/Homework2`): Maven, as the course starter | Do not migrate either one |

## 3. Architecture & Boundaries

Keep **Backend** and **Frontend** as two separate NetBeans/WAR projects inside the same repository so the Frontend strictly consumes the REST API.

```text
Browser (HTML/CSS/light JS)
      │  HTTP (GET / POST + Session Cookie)
Frontend WAR (Jakarta MVC)
  ├── controller.*        @Controller classes: handle HTTP routes, session, redirects, populate Models
  ├── client / service.*  JAX-RS Client adapters calling Backend REST API
  ├── model.*             Client-side domain/view models (POJOs, no JPA annotations)
  └── WEB-INF/views/*.jsp Pure presentation templates (JSTL + EL)
      │  HTTP + JSON (+ Basic Auth header when user is authenticated)
Backend WAR (`/Homework1/rest/api/v1`)
  ├── authn.*             @Secured + RESTRequestFilter (HTTP Basic Auth)
  ├── service.*FacadeREST @Stateless JAX-RS resources + validation + JPQL
  └── model.entities.*    JPA entities (Customer, Prompt, Tool)
      │
Java DB (Derby)

```

Architectural constraints:

* **Never** let JSP views or browser JavaScript call the Backend REST API directly for core MVC flows (catalog, detail, login, profile). All core flows go through a Jakarta MVC `@Controller`.
* **Never** put business rules, REST calls, or authorization logic inside JSP views.
* **Never** let the Frontend connect directly to Derby or import `Backend` JPA entities directly.

## 4. Business Rules (Practice 2)

1. **Public catalog (`GET` home/prompts):**
* Always accessible (authenticated or not).
* Prompts displayed in a 3×3 (or 4×4) responsive grid, ordered alphabetically by `title`.
* Filterable by `author` (username) and `tag` via Backend query parameters (`GET /prompt?author=&tag=`), never filtered in Java memory.
* Each prompt card always shows: `title`, brief description (20–30 words when available), `author`, `tags`, and a clear public/private icon (e.g., lock icon).


2. **Prompt detail page:**
* Clicking a prompt title navigates to the controller route for prompt detail (`/prompts/{id}`).
* Displays: `title`, full `description`, `template`, `author`, `creationDate`, `tags`, and compatible `tools` (fetched from `GET /prompt/{id}/tools`) as clickable cards/buttons.
* If the prompt is private and the user is not authenticated, redirect to the Login view with an explicit error message: `"This prompt is private. Log in is required to access the content."`


3. **Tool detail page:**
* Clicking a tool navigates to `/tools/{id}` and shows: `name`, `description`, `code`, `language`, `author`, `version`, `creationDate` (and `tags` if present).
* Same private-access rule as prompts.


4. **Authentication & Navigation bar:**
* Every page header displays **either** `"Login"` (when unauthenticated) **or** `"Benvingut {username}!"` (when authenticated, linking to the user profile page) + `"Logout"`.
* Mandatory seed user: username `sob`, password `sob`.
* After successful login, redirect back to the original requested page (e.g., private prompt detail, tool detail, or catalog).
* On invalid credentials, re-render the Login form with a visible top error banner indicating incorrect credentials.



## 5. Backend API Contract (Consumed by Frontend)

Base URL (configurable constant, never scattered hardcoded strings): `http://localhost:8080/Homework1/rest/api/v1`

| Endpoint | Auth | Notes |
| --- | --- | --- |
| `GET /prompt?author=&tag=` | No | 200, ordered by title; private items returned reduced |
| `GET /prompt/{id}` | If private | 200, 401 (`WWW-Authenticate`), 404 |
| `GET /prompt/{id}/tools` | If private | 200, 204 (no tools), 401, 404 |
| `POST /prompt` | `@Secured` | 201 + `Location` + `{"id":n}`, 400 |
| `PUT /prompt/{id}/tools` | `@Secured` | 204, 400, 404 |
| `GET /tool?author=&language=` | No | 200, ordered by name; private items returned reduced |
| `GET /tool/{id}` | If private | 200, 401, 404 |
| `POST /tool` | `@Secured` | 201 + `Location` + `{"id":n}`, 400 |
| `GET /customer` | No | 200, never returns passwords |
| `GET /customer/me` | `@Secured` | 200 (the logged-in customer), 401, 403; used to verify a login |
| `GET /customer/{id}` | No | 200 with HATEOAS `_links`, 404 |

## 6. Security Rules (Mandatory)

Every controller, REST client, Backend facade, JSP view, and JS file must satisfy these verifiable rules:

### 6.1 Authentication, Sessions & Credentials

* **Server-side session only:** Store authentication state in server-side `HttpSession` (or `@SessionScoped` CDI bean). Never store passwords, Basic Auth headers, or session tokens in `localStorage`, `sessionStorage`, non-`HttpOnly` cookies, URL query strings, or hidden HTML inputs.
* **Session hygiene:** Invalidate the previous session (`session.invalidate()`) on logout and regenerate/rotate session state on login to prevent session fixation. Configure session cookies with `HttpOnly` (and `Secure` when served over HTTPS).
* **No hardcoded secrets:** Never hardcode real credentials, API keys, or Basic Auth headers in source code or frontend JavaScript (only the assignment-mandated `sob`/`sob` seed belongs in `install.jsp` / test fixtures).
* **Never leak passwords:** Passwords must never appear in JSON responses (`@JsonbTransient`), JSP models, HTML output, exception messages, or server logs.
* **Password hashing (P2 optional 2.5 — recommended):** Store passwords hashed with a slow salted algorithm (`PBKDF2WithHmacSHA256` via `javax.crypto.SecretKeyFactory` with per-user random salt, or BCrypt). Never store plaintext, unsalted hashes, MD5, or SHA-1. Compare digests in constant time (`MessageDigest.isEqual`).

### 6.2 Authorization & Access Control

* **Enforce access control on the server:** Hiding a button or link in HTML/CSS is not security. Every `@Controller` serving private prompts/tools and every Backend endpoint must verify authentication/authorization before returning data.
* **Prevent author spoofing (IDOR fix in Backend):** In `POST /prompt` and `POST /tool`, bind or verify that `author` matches the authenticated principal instead of blindly trusting a client-supplied `author.id`.
* **Safe post-login redirect (prevent Open Redirect):** When redirecting back after login (`returnUrl`), accept **only** internal relative paths starting with a single `/` (reject `http://`, `https://`, `//`, or `\`). Fallback to the catalog route if invalid.

### 6.3 Input Validation & Injection Prevention

* **Server-side validation:** Validate all inputs on the server using Jakarta Bean Validation (JSR 380: `@NotNull`, `@NotBlank`, `@Size`, `@Email`, `@Positive`) and explicit type checks (`StrictBooleanDeserializer`). HTML5 `required`/`pattern` attributes are UX hints only, never a security boundary.
* **Zero SQL / JPQL Injection:** In the Backend, build all JPQL queries with **named parameters** (`:author`, `:tag`). Never concatenate user input into JPQL/SQL strings.
* **Zero XSS (Cross-Site Scripting):**
* In JSP, always escape dynamic output using `<c:out value="${...}"/>` (or `fn:escapeXml(...)`). Never render untrusted text with raw scriptlets `<%= ... %>` or unescaped attributes.
* In JavaScript, always use `textContent` / `createElement` instead of `innerHTML`, `outerHTML`, `document.write`, or `eval`.


* **CSRF protection:** Protect all state-changing `POST` forms (login, logout, create prompt/tool, registration) with Jakarta MVC `@CsrfProtected` and the hidden CSRF token field (`<input type="hidden" name="${mvc.csrf.name}" value="${mvc.csrf.token}"/>`).

### 6.4 Error Handling & Privacy

* **No internal leaks:** Never return Java stack traces, SQL/Derby errors, or raw container 500 pages to the user. Map expected failures (400, 401, 403, 404, Backend unreachable) to clean error responses or dedicated error views.
* **Generic login error:** On failed authentication, display a generic message (`"Invalid username or password"`) without revealing whether the username exists.
* **Logging hygiene:** Never log passwords, `Authorization` headers, or sensitive personal data.

## 7. Known Defects (Do Not Copy)

* `Backend/src/java/authn/Credentials.java` and `Frontend/UserService/src/java/model/User.java` import `javax.xml.bind.*`: always use `jakarta.*` in new/refactored code.
* `Frontend/UserService/` is a JAX-RS in-memory sample, not the Jakarta MVC starter: do not build Practice 2 controllers on top of `UserResource.java`.
* `Backend` `POST /prompt` and `POST /tool` currently do not verify that `author` equals the authenticated user (fix in Backend cleanup task).
* `Backend` database name is still `homework1` instead of `sob_grup_NN` (update once group number is final).
* `Backend` reduced private prompts carry `"private": true` in `GET /prompt`, but still omit `description` and `tags`.