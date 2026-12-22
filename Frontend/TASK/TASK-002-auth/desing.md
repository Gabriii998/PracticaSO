# Design 02: User Authentication, Server Session, and Private Prompt Guard

## 1. End-to-End Request Flows

### 1.1 Login Flow (PRG Pattern + Stateless Backend Verification)
```text
Browser
  │ 1. GET /mvc/login (optional ?reason=private&returnUrl=/mvc/prompts/2)
  ▼
AuthController (@Controller, Frontend WAR)
  │ Maps fixed reason code -> message, validates returnUrl, renders login.jsp
  ▼
Browser (Bootstrap Login Form + hidden CSRF token + hidden returnUrl)
  │ 2. POST /mvc/login (username, password, csrf, returnUrl)
  ▼
AuthController (@POST, @CsrfProtected)
  │ Validates non-blank fields -> builds Basic Auth header -> calls AuthRestClient
  ▼
AuthRestClient (jakarta.ws.rs.client.Client)
  │ 3. GET /Homework1/rest/api/v1/customer/me  [Authorization: Basic <base64>]
  ▼
Backend WAR: RESTRequestFilter (@Secured) -> CustomerFacadeREST.getCurrentCustomer()
  │ Validates against Derby Credentials -> returns 200 Customer JSON (or 401/403)
  ▼
AuthController
  ├── 200 OK:
  │     request.changeSessionId() (session fixation protection)
  │     UserSession.login(customer.id, customer.username, authHeader)
  │     return "redirect:" + safeReturnUrl   ──► HTTP 303 See Other (PRG)
  └── 401 / 403:
        Models.put("errorMessage", "Invalid username or password.")
        return "login.jsp"

```

### 1.2 Private Prompt Guard Flow (`GET /mvc/prompts/{id}`)

```text
Browser ──► GET /mvc/prompts/2 (carries HttpOnly JSESSIONID cookie automatically)
                │
                ▼
         PromptController.showPrompt(id)
                │ Calls PromptRestClient.findPromptById(id, userSession.getAuthHeaderOrNull())
                ▼
         Backend: GET /Homework1/rest/api/v1/prompt/2
                ├── 200 OK  ──► render WEB-INF/views/prompt-detail-placeholder.jsp
                ├── 401     ──► HTTP 303 redirect to /mvc/login?reason=private&returnUrl=/mvc/prompts/2
                └── 404     ──► render controlled "Prompt not found" view

```

## 2. Backend Additive Extension (`Backend/`)

* **New endpoint in `CustomerFacadeREST`:**
* `@GET @Path("me") @Secured`
* Reads `@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization`.
* Extracts the `username` (already verified by `RESTRequestFilter`), fetches the corresponding `Customer` via a `TypedQuery` with named parameter `:username`, and returns `Response.ok(customer).build()` (`id`, `name`, `email`, `username` — password excluded via existing `@JsonbTransient`).
* If somehow no `Customer` row is linked to the valid credential, returns `404`.


* **Zero breaking changes:** All existing routes, status codes (`401`/`403`), and Postman tests remain untouched.

## 3. Frontend Components (`Frontend/`)

### 3.1 Session State (`session/` or `model/`)

* **`UserSession`** (`@SessionScoped`, `@Named("userSession")`, `implements Serializable`):
* Fields: `Long customerId`, `String username`, `String authorizationHeader` (kept strictly in server RAM; **never** exposed in JSPs or serialized to the browser).
* Methods: `isAuthenticated()`, `login(Long id, String username, String authHeader)`, `logout()`, `getUsername()`, `getCustomerId()`, `getAuthorizationHeader()`.
* Naming it `@Named("userSession")` lets `header.jspf` cleanly check `${userSession.authenticated}` and `<c:out value="${userSession.username}"/>` via EL without scriptlets.



### 3.2 REST Client Updates (`client/`)

* **`AuthRestClient`** (`@ApplicationScoped`):
* `Optional<CustomerDTO> authenticate(String username, String password)`: encodes `username + ":" + password` in UTF-8 Base64, calls `GET /customer/me` with `Authorization: Basic ...`.
* Returns `Optional.of(CustomerDTO)` on `200`, `Optional.empty()` on `401`/`403`, and throws `BackendUnavailableException` on connection/5xx errors.


* **`PromptRestClient`** (extend from Spec 01):
* Add `PromptAccessResult findPromptById(Long id, String authHeaderOrNull)`: calls `GET /prompt/{id}` attaching `Authorization` only when non-null, and explicitly distinguishes `FOUND (200)`, `UNAUTHORIZED (401)`, and `NOT_FOUND (404)`.



### 3.3 Safe Redirect Utility (`util/` or inside `AuthController`)

* **`ReturnUrlValidator.sanitize(String returnUrl)`**:
* Accepts only internal paths starting with a single `/` (and not `//`, not containing `\`, `\r`, or `\n`, and matching an allowed application prefix such as `/prompts`).
* Returns `/prompts` for any null, blank, or invalid value.



### 3.4 Controllers (`controller/`)

* **`AuthController`** (`@Controller`):
* `GET /login`: if `userSession.isAuthenticated()`, returns `"redirect:/prompts"`. Otherwise maps fixed `reason` code (`"private"` → `"This prompt / tool is private. Log in is required to access the content."`), validates `returnUrl`, populates `Models`, and returns `"login.jsp"`.
* `POST /login` (`@CsrfProtected`): validates `@FormParam("username")` and `@FormParam("password")` non-blank, calls `AuthRestClient.authenticate(...)`. On success, calls `request.changeSessionId()`, populates `userSession`, and returns `"redirect:" + safeReturnUrl` (HTTP 303 PRG). On failure, sets generic error message and returns `"login.jsp"`.
* `POST /logout` (`@CsrfProtected`): clears `userSession`, invalidates `HttpSession` (`HttpSession s = request.getSession(false); if (s != null) s.invalidate();`), and returns `"redirect:/prompts"` (HTTP 303 PRG).


* **`PromptController`** (extend from Spec 01):
* Add `GET /prompts/{id}`: parses `id` safely, calls `PromptRestClient.findPromptById(...)`. On `401`, returns `"redirect:/login?reason=private&returnUrl=" + encodedTarget`. On `200`, puts minimal `promptId`/`title` in `Models` and returns `"prompt-detail-placeholder.jsp"`. On `404`, renders a clean not-found view.



### 3.5 Views (`web/WEB-INF/views/`)

* **`fragments/header.jspf`:** Uses `<c:choose>` on `${userSession.authenticated}` to render either the `"Login"` link or `"Benvingut <c:out value='${userSession.username}'/>!"` + `<form method="post" action=".../logout">` containing `<input type="hidden" name="${mvc.csrf.name}" value="${mvc.csrf.token}"/>`.
* **`login.jsp`:** Centered Bootstrap card with top alert slots (`infoMessage` for private redirect, `errorMessage` for invalid credentials), `<form method="post">`, `<label for="...">` pairs, `username` (`type="text"`), `password` (`type="password"`, `autocomplete="current-password"`), hidden CSRF token, and hidden `returnUrl`. No registration links.
* **`prompts.jsp` (update from Spec 01):** Replace the static `prompt-placeholder.html` link on each card title with `<c:url value="/mvc/prompts/${prompt.id}"/>` (retaining `.prompt-title:hover` underline CSS).
* **`prompt-detail-placeholder.jsp`:** Minimal valid view inside `WEB-INF/views/` using shared header/footer and displaying placeholder text (`"Prompt detail placeholder"`), ready for Spec 03.

## 4. Security Verification Matrix

| Threat | Mitigation |
| --- | --- |
| CSRF on Login / Logout | `@CsrfProtected` on `POST /login` and `POST /logout` + `${mvc.csrf.name}` / `${mvc.csrf.token}` hidden inputs.

 |
| Credential Exposure | Passwords and Basic Auth headers live exclusively in server-side `UserSession`; never stored in cookies, `localStorage`, HTML inputs, or logs. `JSESSIONID` cookie is `HttpOnly`. |
| Session Fixation | `request.changeSessionId()` called immediately upon successful authentication; `session.invalidate()` called on logout. |
| User Enumeration | Both `401` (unknown user) and `403` (wrong password) from Backend map to the identical UI message `"Invalid username or password."`.

 |
| Open Redirect | `returnUrl` strictly validated to internal relative app paths; external URLs and `//` prefixes fall back to `/prompts`. |
| XSS / Content Spoofing | Fixed `reason=private` lookup on server (never echo raw query strings into banners); all dynamic output escaped with `<c:out>`. |
