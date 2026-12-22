# Test suites, coverage and decision paths

Rules: `test/TEST.md`. This file records what each suite covers, how to run
it, the decision paths selected for path coverage, and the latest results.

## Suites and boundaries

| Suite | Location | Boundary under test | Oracle |
|---|---|---|---|
| Unit (JUnit 5) | `test/unit/java` | One class at a time. `EntityManager`, `UriInfo`, `ResourceInfo` and `ContainerRequestContext` are hand-written fakes (`test/support/java/testsupport`), not a mocking library | Exact JPQL text and named parameters, exact `Response` status and entity, fields of returned objects, JSON-B property sets |
| Integration (JUnit 5) | `test/integration/java` | Facades + real EclipseLink mappings and JPQL + Derby in memory (`Homework1IT` unit). `JaxRsPipelineIT` adds GlassFish's own Jersey runtime in-process (routing, `@Secured` filter, JSON-B, exception mapper) | Rows seeded and read back with plain JDBC/SQL, not through JPA |
| Postman (end to end) | `test/postman` | Deployed WAR on GlassFish + Derby over HTTP | Exact status, `Content-Type`, `Location`, complete JSON key sets, exact error bodies, follow-up `GET`s |

Each behavior belongs to one suite: decision logic and the query *text* go
in the unit tests; query *results*, filters, ordering and stored rows in the
integration tests; the HTTP contract in Postman. Where a case appears twice,
the boundary is different. For example, a 400 for malformed JSON is checked
in-process in `JaxRsPipelineIT`, where the bug lived, and over HTTP in Postman.

## How to run

Use a JDK 17 as `JAVA_HOME` (GlassFish 6.2.1 does not run on newer JDKs).

```bat
rem Java suites + JaCoCo gates (only GlassFish's libraries are used; no server needed)
"%ANT_HOME%\bin\ant" -f test\build-tests.xml

rem Postman batch: redeploy (drop-and-create), install.jsp, 106 requests; exit code != 0 on any failure
test\postman\run-postman.bat
```

- The first run of `build-tests.xml` downloads JUnit Platform Console 1.11.3
  and JaCoCo 0.8.12 into `test/lib` (git-ignored). If the JVM does not trust
  the network's TLS proxy, place the three jars there manually; they are
  listed in `test-fetch-libs`.
- Reports: `build/test/results/{unit,integration}` (JUnit XML),
  `build/test/coverage/{unit,integration,combined}/index.html` (JaCoCo),
  `build/test/results/postman` (Postman run summary).
- The Postman runner uses `--no-report-events`, so results stay local.
- The Postman collection is an ordered workflow. It must start on a freshly
  deployed database: its first request loads `install.jsp` and fails if the
  17 fixture rows cannot be inserted. IDs are never assumed. They are read
  from responses into collection variables.

## Coverage gates (JaCoCo)

All production classes are measured. **Nothing is excluded.** `Secured` is
an annotation without executable code, so JaCoCo does not list it.
`-proc:none` keeps the EclipseLink metamodel generator from adding generated
classes. The gates are in `test-coverage` and fail the build:

| Report | Line | Branch | Method | Class |
|---|---|---|---|---|
| Unit | >= 90% | >= 80% | >= 90% | >= 80% |
| Integration | >= 80% | >= 80% | >= 80% | >= 80% |
| Combined | >= 90% | >= 80% | >= 90% | >= 80% |

Latest results (2026-12-22, from `build/test/coverage/*/jacoco.csv`):

| Report | Tests | Line | Branch | Method | Classes |
|---|---|---|---|---|---|
| Unit | 131 | 96.8% (427/441) | 94.9% (188/198) | 95.4% (125/131) | 14/14 |
| Integration | 62 | 88.7% (391/441) | 82.8% (164/198) | 84.0% (110/131) | 13/14 |
| Combined | 193 | 96.8% (427/441) | 94.9% (188/198) | 95.4% (125/131) | 14/14 |
| Postman | 106 requests | 350/350 assertions | | | |

The Postman batch was run twice in a row with the same result, which shows
the reset between runs works.

## Selected decision paths

JaCoCo measures branches, not paths. These are the paths selected in each
decision flow. Each one has at least one explicit test (U = unit,
I = integration, P = Postman folder). Every selected path below is covered.

**`AbstractFacade.isAuthenticated`**
1. no header -> false, no query (U)
2. scheme other than `Basic ` -> false, no query (U)
3. undecodable Base64 -> false, no query (U, P 02)
4. payload without `:` -> false, no query (U)
5. unknown user -> false (U, I, P 02)
6. wrong password -> false (U, I, P 02/03)
7. correct credentials -> true, including passwords that contain `:` (U, I)

**`RESTRequestFilter.filter`** (agreed contract: 401 / 403 / 400)
1. no matched method -> pass (U)
2. method without `@Secured` -> pass (U)
3. `@Secured`, no header or an empty list -> 401 (U, I, P 05/06/07)
4. `user:password` cannot be split -> 400 (U, P 05)
5. unknown user -> 401 (U, I, P 05)
6. wrong password -> 403 (U, I, P 05/06/07)
7. valid -> pass (U, I, P)

**`PromptFacadeREST.list` / `ToolFacadeREST.list`**
1. no filter, 2. author only, 3. tag/language only, 4. both: exact JPQL (U); real results, empty results and ordering (I, P 02/03/05/06)
5. element private -> summary; public -> unchanged (U, I, P)
6. tag filter -> `p.isPrivate = false` in the JPQL, so private prompts never match a tag, for anonymous and authenticated callers (U, I, P 03/06)
7. authenticated non-owner: private prompts and tools stay reduced in lists (I, P 05/06); no route leaks private description, tags, template, code or the `private` flag (JaxRsPipelineIT)

**`find` (prompt and tool)**
1. unknown id -> 404 (U, I, P)
2. public, no credentials -> 200 (U, P)
3. private, not authenticated -> 401 (U, I, P)
4. private, authenticated -> 200 complete (U, I, P)

**`PromptFacadeREST.createPrompt`**
1. null body, 2. blank/missing title, 3. blank/missing template -> 400 required (U, P 06)
4. missing author, 5. author without id, 6. unknown author -> 400 author (U, I, P 06)
7. unknown tool, 8. tool without id -> 400 tool, nothing stored (U, I, P 06)
9. valid without tools -> 201 with an empty tool list (U, P 06)
10. valid with tools -> 201, Location, server id/date, rows in `PROMPT`, `PROMPT_TAG`, `PROMPT_TOOL` (U, I, P 06)
11. unknown or blank tag code -> 400 tag, nothing stored; duplicated codes linked once (U, I, P 06)
12. author is not the authenticated user -> 403, nothing stored (U, I, P 06)

**`ToolFacadeREST.createTool`**
1. null body, 2. blank/missing name, 3. blank/missing code -> 400 (U, I, P 05)
4. missing, id-less or unknown author -> 400 (U, I, P 05)
5. missing or blank language -> stored `python` (U, I, P 05)
6. explicit language -> kept (U, I, P 05)
7. author is not the authenticated user -> 403, nothing stored (U, I, P 05)

**`PromptFacadeREST.tools`**
1. unknown prompt -> 404; 2. private + anonymous -> 401; 3. no tools -> 204;
4. anonymous -> private tools summarised; 5. authenticated -> complete (U, I, P 03/07)

**`PromptFacadeREST.setTools`**
1. unknown prompt -> 404; 2. null body -> 400; 3. unknown or null id -> 400, links unchanged;
4. valid -> 204, set replaced (not appended); 5. `[]` -> 204, all links removed (U, I, P 07)
6. private prompt, caller is not its author (or has no valid credentials) -> 403 `{"error": ...}`, links unchanged (U, I, JaxRsPipelineIT, P 07)
7. private prompt, caller is the author -> 204; public prompt, any authenticated user -> 204 (U, I, P 07)

**`CustomerFacadeREST.find`**
1. unknown -> 404; 2. both links; 3. only the tool link; 4. only the prompt link; 5. no links (U, I, P 04/08)

**`CustomerFacadeREST.findMe`**
1. no credentials or unknown user -> 401; 2. wrong password -> 403 (both from the filter; I, P 01)
3. password matching only up to a `:` -> 401 (U, I)
4. no customer for the credentials -> 404 (U); 5. valid -> 200 without password (U, I, P 01)

**`JsonBodyErrorMapper.toResponse`**
1. JSON-P parse error -> 400 `malformed JSON body` (U, I, P)
2. parse error wrapped in a `JsonbException` -> still `malformed` (U)
3. binding error -> 400 `invalid JSON body` (U, I, P)
4. any other `ProcessingException` -> logged, 500 (U)

**`StrictBooleanDeserializer` (`private` on prompts and tools)**
1. JSON `true` / `false` -> stored as given (U, I, P)
2. string (`"yes"`, `"true"`), number, `null`, object or array -> 400 `invalid JSON body`, nothing stored (U, I, P 05/06)

## Mutation check

Each mutant below was applied alone, both Java suites were run, and the
code was restored (`9/9 killed`):

| Mutant | Failing tests (unit, integration) |
|---|---|
| private-prompt check inverted in `find` | 3, 1 |
| private prompts not summarised in the list | 1, 2 |
| prompts ordered by id instead of title | 4, 2 |
| 204 branch of `GET /prompt/{id}/tools` broken | 2, 1 |
| default language `py` instead of `python` | 2, 2 |
| `isAuthenticated` without the `user:password` check | 1, 0 |
| HATEOAS emits links for authors without resources | 3, 1 |
| mapper no longer detects malformed JSON | 2, 1 |
| filter answers 401 instead of 403 for a wrong password | 1, 2 |

## Defects found while testing

| Defect | Status |
|---|---|
| Malformed JSON or wrong value types in a request body gave a container 500 HTML page (Jersey's JSON-B reader wraps the error in `ProcessingException`) | Fixed: `JsonBodyErrorMapper` -> 400 `{"error": ...}`; guarded by `JaxRsPipelineIT` and Postman |
| JSON-B (Yasson) turned any string in `"private"` (for example `"yes"`) into `false`, silently creating a public resource | Fixed: `StrictBooleanDeserializer` on `setPrivate` accepts only `true`/`false`; other values -> 400 `invalid JSON body` |
| `run-backend.bat` did not start Derby when run non-interactively (nested quotes, `timeout` needs a console) and opened a browser that could load `install.jsp` | Fixed in the script; `SOB_NO_BROWSER=1` also passes `-Ddisplay.browser=false` to Ant |

## Known limitations (not certified by any test)

- `Prompt.template` longer than 4000 characters fails when stored (see
  `project.md`); there is no contract for that response yet.
- The author of a new prompt or tool is not checked against the
  authenticated user (pending decision in `project.md`).
- When `run-backend.bat` starts Derby itself, Derby inherits the console, so
  a caller that captures the script's output (for example a CI step) waits
  until Derby stops. Start Derby beforehand in that case.
