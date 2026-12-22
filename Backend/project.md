# Steering: backend REST (SOB, practice 1)

Trigger: always active for any task inside `Backend/`.
Functional source of truth: `EnunciadoParte1_Backend.pdf`. If this file and
the assignment contradict each other, the assignment wins and this file must
be corrected.

## 1. Context

REST API acting as a repository for **prompts** (templates for an LLM) and
**tools** (reusable programs) owned by **customers** (registered users).
It only stores and serves metadata: it never executes prompts or code.

Consumers: Postman (client and test suite for this practice) and, in practice
2, a Jakarta MVC frontend that is a separate project. There is no view,
session, or MVC code here.

## 2. Stack (exact versions)

| Component | Version / value |
|---|---|
| JDK | 17 (GlassFish 6.2.1 does not start with newer JDKs) |
| Server | GlassFish 6.2.1, Jakarta EE 9, `domain1` domain |
| API | JAX-RS (Jersey) + JSON-B (Yasson). `jakarta.*` packages, never `javax.*` |
| Persistence | JPA with EclipseLink 3.0 over Java DB (Derby) on `localhost:1527` |
| Build | NetBeans/Ant web project. No Maven or Gradle; do not add dependencies |
| Testing | Postman (desktop application) |

Fixed names that must not be renamed: persistence unit `Homework1PU`,
datasource JNDI `java:app/jdbc/homework1`, web context `/Homework1`. The Derby
*database* is called `sob_grup_65` (assignment: `sob_grup_NN`); it appears in
`web/WEB-INF/glassfish-resources.xml`, `web/install.jsp`, `web/index.html` and
`run-backend.bat`. A database left over from the old name `homework1` is not
reused (stale tables such as `PROMPT_TAGS` can block `drop-and-create`).

## 3. Architecture

```
Postman / frontend
      │  HTTP + JSON
authn.RESTRequestFilter      only acts on methods annotated with @Secured
      │
service.*FacadeREST          one @Stateless per resource: REST + validation + queries
      │  EntityManager (JTA, injected)
model.entities.*             JPA entities, also input and output JSON
      │
Derby
```

| Path | Contents |
|---|---|
| `src/java/model/entities/` | `Customer`, `Prompt`, `Tool`, `Tag`, `StrictBooleanDeserializer` (strict JSON for `private`) |
| `src/java/service/` | `RESTapp` (base path), `AbstractFacade`, `PromptFacadeREST`, `ToolFacadeREST`, `CustomerFacadeREST`, `JsonBodyErrorMapper` (400 for unreadable JSON bodies) |
| `src/java/authn/` | `Secured`, `RESTRequestFilter`, `Credentials` (teacher-provided code) |
| `src/conf/persistence.xml` | `drop-and-create` schema: every deployment deletes the data |
| `web/install.jsp` | only initial data loader |
| `test/` | `TEST.md` (rules), `COVERAGE.md` (suites, paths, results), Java unit and integration tests, `build-tests.xml`, and `postman/` (collection, environment, batch runner) |
| `build/`, `dist/` | generated; never edit them |

There is no service or separate DTO layer: these are deliberate decisions to
keep the practice simple. Do not introduce them without asking.

## 4. Data model

| Relationship | Owning side (has the FK) | Inverse side |
|---|---|---|
| Customer 1–N Prompt | `Prompt.author` (`@ManyToOne`) | `Customer.prompts` (`mappedBy="author"`) |
| Customer 1–N Tool | `Tool.author` (`@ManyToOne`) | `Customer.tools` (`mappedBy="author"`) |
| Prompt N–M Tool | `Prompt.tools` (`PROMPT_TOOL` table) | `Tool.prompts` (`mappedBy="tools"`) |
| Prompt N–M Tag | `Prompt.tagEntities` (`PROMPT_TAG` table: `PROMPT_ID`, `TAG_ID`) | `Tag.prompts` (`mappedBy="tagEntities"`) |
| Customer 1–1 Credentials | `Customer.credentials` | — |

- The username and password live in `authn.Credentials`, not in `Customer`.
- `Tag` (`id` from `TAG_GEN`, unique `code`) is a **closed catalog**: the API
  never creates tags, `install.jsp` seeds `text`, `code`, `language`, `notes`.
  The JPA field is `Prompt.tagEntities` (`List<Tag>`, hidden from JSON). In JSON
  the property `tags` stays a plain list of codes (`["text","code"]`), through
  `Prompt.getTags()` / `setTags(List<String>)`; `setTags` builds detached `Tag`
  stubs that `PromptFacadeREST.createPrompt` resolves against the catalog.
- Actual columns that differ from field names: `language` → `LANG`
  (`LANGUAGE` is reserved in Derby), `isPrivate` → `ISPRIVATE`
  (`SMALLINT` 0/1), `author` → `AUTHOR_ID`.
- `Tool.code` is a `@Lob`. `Prompt.template` is `VARCHAR(255)` by team
  decision: a longer template fails when saved.

## 5. API contract

Base: `http://localhost:8080/Homework1/rest/api/v1`. The version is in
`@ApplicationPath` in `RESTapp`; a v2 would be another base path, not a
parameter.

| Method and path | Auth | Responses |
|---|---|---|
| `GET /prompt?author=&tag=` | no | 200, list ordered by title (`tag` never matches private prompts) |
| `GET /prompt?author=&tag=&page=&size=` | no | 200 one page + `X-Total-Count`, 400 |
| `GET /prompt/tags` | no | 200, distinct tag codes of public prompts, sorted |
| `GET /prompt/{id}` | only if private | 200, 401, 404 |
| `POST /prompt` | `@Secured` | 201 + `Location` + `{"id":n}`, 400, 403 |
| `GET /prompt/{id}/tools` | only if private | 200, 204 if it has no tools, 401, 404 |
| `PUT /prompt/{id}/tools` (body `[1,3]`) | `@Secured` (+ author if the prompt is private) | 204, 400, 403, 404 |
| `GET /tool?author=&language=` | no | 200, list ordered by name |
| `GET /tool/{id}` | only if private | 200, 401, 404 |
| `POST /tool` | `@Secured` | 201 + `Location` + `{"id":n}`, 400, 403 |
| `GET /customer` | no | 200 |
| `GET /customer/{id}` | no | 200 with `_links`, 404 |
| `GET /customer/me` | `@Secured` | 200, 401, 403, 404, 400 (malformed header) |

Contract rules:

- **Filters**: always in the JPQL query, never by filtering lists in Java.
  `author` is the credentials `username` (for example `?author=sob`).
- **Private resources in lists**: always returned, but reduced. Prompt: `id`,
  `title`, `author`, `creationDate`. Tool: `id`, `name`, `author`, `language`.
  This does not depend on whether the client is authenticated.
- **Pagination** (practice 2): `page` (>= 1, default 1) and `size` (1..50,
  default 9). Sending either one paginates (ordered by title, then id) and adds
  `X-Total-Count`. Without both, the whole list is returned, with no header.
  Reduced private items always carry `"private": true`.
- **No leaks through filters**: the `tag` filter only looks at **public**
  prompts (`AND p.isPrivate = false` in the JPQL), for anonymous and
  authenticated callers alike. A private prompt is listed without
  `description`/`tags`, so letting a tag match it would reveal its tags
  (`?tag=code` would enumerate them). Decision: no exception for the owner;
  the owner reads the prompt with `GET /prompt/{id}`. The `author` filter
  and the tool `language` filter only match data that the reduced form
  already shows (author, language), so private resources stay in them.
  Audited with no leak: `GET /prompt`, `/prompt/{id}` and
  `/prompt/{id}/tools` (401 without credentials for private prompts),
  `GET /tool`, `/tool/{id}`, `GET /customer` and `/customer/{id}` (only
  ids in `_links`; `Tool.prompts` is not serialized). An authenticated
  non-owner sees a private prompt or tool complete only through the
  `GET /{id}` routes, as before.
- **Prompt JSON** (responses): `id`, `title`, `description`, `template`, `tags`
  (list of tag codes), `creationDate`, `author` (customer object). Public
  prompts expose `description` and `tags`; private ones only in the reduced
  form above (and complete for authenticated `GET /prompt/{id}`). Tools are not
  included: request them at `/prompt/{id}/tools`.
- **Tool JSON** (responses): `id`, `name`, `description`, `language`, `code`,
  `version`, `creationDate`, `author`.
- **`private` is input-only** (except in reduced list items, see above): POST
  bodies may carry `"private": true|false`, but other responses never contain it (`@JsonbTransient` on `isPrivate()`); a client
  recognises a private resource by its reduced content.
- **`PUT /prompt/{id}/tools`**: any authenticated user may relink a public
  prompt; if the prompt is **private**, the authenticated user must be its
  author, otherwise `403 {"error": "only the author can change the tools of a
  private prompt"}` and nothing changes (checked after the 404 and before
  validating the tool ids).
- **Customer JSON**: `id`, `name`, `email`, `username`. Never the password.
- **`GET /customer/me`** (practice 2): the customer behind the Basic
  credentials, same JSON as above without `_links`; the frontend uses it to
  verify a login. The password is checked again in full, so one that only
  matches up to a `:` (which the filter would accept) gives `401`. `404` if
  the credentials have no customer.
- **POST**: the author arrives as `"author": {"id": n}`, tools as
  `"tools": [{"id": n}]` and tags as `"tags": ["code"]` (codes of the Tag
  catalog; duplicates are collapsed; an unknown or blank code gives
  `400 {"error": "some tag does not exist"}`).
  The author **must be the authenticated user**: otherwise `403
  {"error": "author does not match the authenticated user"}` (checked after
  the "author does not exist" 400, nothing is stored). The server does not
  silently replace the author, so a wrong client is told instead of ignored. The server ignores client `id` and `creationDate`
  and sets its own. Empty `language` is stored as `python`.
- **400 errors**: body `{"error": "message"}`. This includes request bodies that
  are not valid JSON (`"malformed JSON body"`) or whose values cannot be bound
  to the expected type (`"invalid JSON body"`), mapped by `JsonBodyErrorMapper`.
  `private` only accepts the JSON literals `true`/`false`; a string such as
  `"yes"` or a number is rejected (`StrictBooleanDeserializer`).
- **Authentication on `@Secured` routes**: no credentials or an unknown user
  gives `401`; a known user with a wrong password gives `403` (team decision,
  kept from the teacher's filter); credentials that cannot be split into
  `user:password` give `400`. Conditional authentication on private resources
  answers `401` in every failing case.
- **Every `401` carries `WWW-Authenticate: Basic realm="Homework1"`** (built by
  `RESTRequestFilter.unauthorized()`; never write `Response.status(401)` by
  hand). Without it a browser shows the error instead of the login dialog. The
  `403` for a wrong password does not carry it.
- **HATEOAS**: `"_links": {"last-prompt-added": {"href": "/prompt/3"},
  "last-tool-added": {"href": "/tool/3"}}`; omit a link that does not exist.

Assignment options not implemented: `PUT /prompt/{id}`, `PUT /tool/{id}`,
`DELETE /tool/{id}`, `PUT /customer/{id}`, XML.

## 6. Code conventions

- Identifiers in English and `camelCase`; the key field is called `id`.
- IDs: `Long`, `GenerationType.SEQUENCE`, `<Entity>_Gen` generator with
  `allocationSize = 1`. Never assign them manually.
- One `<Resource>FacadeREST` class per resource, `@Stateless`, extending
  `AbstractFacade<T>` and declaring `@Path`, `@Produces`, and `@Consumes`
  JSON at class level.
- REST methods return `Response` with an explicit status, except list methods,
  which return `List` directly.
- A REST method cannot have the same name and parameters as an
  `AbstractFacade` method (`create`, `edit`, `remove`): use `createPrompt`, etc.
- Do not throw expected errors inside a `@Stateless` (the container wraps them
  and returns 500): return an error `Response`.
- Cut cycles and sensitive data with `@JsonbTransient`. On a field it hides
  reading and writing; on a getter it only hides output (`Prompt.tools` is
  accepted in POST but not returned).
- Required authentication: `@Secured`. Conditional authentication (public
  unless private): `isAuthenticated(authorization)` from `AbstractFacade` with
  `@HeaderParam(HttpHeaders.AUTHORIZATION)`.
- Optional-filter queries use `StringBuilder` and named parameters. Do not use
  `:param IS NULL OR ...` (Derby rejects it).
- Always inject `EntityManager` with `@PersistenceContext`; never use
  `EntityManagerFactory` or manual transactions.

## 7. Known defects: do not copy them

| Where | Defect | What to do |
|---|---|---|
| `authn.Credentials` | Imports `javax.xml.bind` | Use `jakarta.*` in new code |
| `AbstractFacade.findAll/findRange/count` | Raw types and unchecked warnings | Do not replicate; use `TypedQuery` for new queries |

## 8. Initial data (`web/install.jsp`)

- Also seeds 10 demo prompts so the catalog has two pages.
- Run once after each deployment; a second run fails because of a duplicate
  key in `CREDENTIALS`.
- Each `INSERT` has an explicit column list and requests the ID with
  `NEXT VALUE FOR <ENTITY>_GEN`.
- Foreign keys use literals (`1`, `2`) assuming fresh sequences; therefore
  insert order matters (`TAG` rows before `PROMPT_TAG`; 17 inserts in total).
- The `sob` / `sob` user and its `Customer` must always exist. A second user,
  `alice` / `alice`, owns one public `javascript` tool (`reverse_text`) and no
  prompts: the Postman suite uses it for the author and language filters and
  for a HATEOAS response that only has `last-tool-added`.
- If an entity changes, update `install.jsp` in the same change.

## 9. Testing

Functional API testing is defined in `test/TEST.md`. Postman must cover every
implemented route with real objects, successful cases, invalid inputs,
authentication failures, persistence checks, and exact HTTP assertions.
Automated Java tests and JaCoCo coverage rules are also defined there.
`test/COVERAGE.md` describes the three suites, the selected decision paths,
and the latest results. Commands, with a JDK 17 as `JAVA_HOME`:

| Suite | Command | Needs |
|---|---|---|
| Unit + integration + JaCoCo gates | `ant -f test/build-tests.xml` | GlassFish installed (only its libraries are used) |
| Postman end to end | `test\postman\run-postman.bat` | Derby, GlassFish, Postman CLI; redeploys first |

Run the Postman batch before the Java suites to keep both reports: the
redeploy runs `ant clean`, which deletes `build/test`.

## 10. How to run

1. Automatic alternative: run `run-backend.bat`. It detects Java, GlassFish,
   Derby, and Ant without depending on this project's location. If an
   installation is not in a standard location, define `JAVA_HOME`,
   `GLASSFISH_HOME`, `ANT_HOME`, or `DERBY_HOME` before running it.
2. Manual alternative: start Java DB from NetBeans and run the project
   (deploys to GlassFish and recreates the tables).
3. Open `http://localhost:8080/Homework1/install.jsp` once.
4. Run the Postman collection as specified in `test/TEST.md`, or the whole
   batch with `test\postman\run-postman.bat` (it also does steps 1 and 3).

## Known authentication limitations (`RESTRequestFilter`)

- Passwords containing `:` and non-ASCII usernames or passwords cannot log in from the Frontend.
- Some `@Secured` routes accept `user:password:anything`; `GET /customer/me` re-checks the full password.
- `GET /customer/me` returns `400` for a malformed `Authorization` header.
