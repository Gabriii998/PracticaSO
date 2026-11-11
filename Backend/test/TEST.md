---
name: Backend Testing
description: "Use when testing, reviewing, or adding tests for the Backend REST API. Covers Postman functional tests, valid and invalid API requests, authentication, persistence checks, and future Java coverage with JUnit and JaCoCo."
---

# Backend REST testing

This file defines the mandatory testing rules for the deployed REST API and
for future Java tests. Postman is the functional end-to-end tool; JUnit is the
assertion framework for Java tests; JaCoCo measures Java coverage. None of
these tools replaces the others.

## Exact testing rules

### Functional API coverage

- Every implemented route under `prompt`, `tool`, and `customer` must have at
  least one successful Postman request and the applicable negative requests.
- Use real request bodies and real persisted objects. Do not test only with
  mocks, empty placeholders, or hard-coded responses.
- Every Postman request must assert the exact HTTP status code. Also assert the
  response content type, required headers such as `Location`, the complete
  required JSON shape, and the exact error payload where the contract defines
  one.
- Negative tests must prove the reason for rejection: malformed JSON,
  missing fields, wrong types, invalid values, unknown IDs, missing
  credentials, invalid credentials, private-resource access, and invalid
  relationships must be separate cases where their expected responses differ.
- A test must not pass merely because an exception, any non-2xx response, or a
  non-empty response was received.
- POST, PUT, and relationship tests must verify the persisted effect with a
  later independent GET. A successful response alone is not proof that data
  was stored correctly.
- Tests must cover empty-result filters, populated filters, ordering, public
  resources, private resources, and the `204 No Content` contract.

### Independent oracles

- Every test must have an explicit oracle: a value, status, header, JSON
  property, row, relationship, or side effect that is independently expected.
- Do not calculate the expected result with the same production method, query,
  serializer, helper, or fixture builder used by the system under test.
- For list responses, assert exact fixture counts and selected exact objects;
  never use only `length > 0`, `toBeTruthy`, `toBeDefined`, or
  `not.toHaveBeenCalled`.
- For rejection tests, assert the exact status and the exact error structure
  or message fragment required by the API. Never catch an arbitrary exception
  and call that a pass.
- If a defect is discovered, write the test for the correct contract first.
  Do not encode the defect as the expected behavior; track or fix it
  separately.

### No duplication and isolation

- Each behavior must be tested once in its most appropriate test. Do not copy
  the same case into unit, Postman, integration, and regression suites without
  a distinct boundary or purpose.
- Shared setup and request helpers may be reused, but assertions must remain
  visible in the test that owns the behavior.
- Each Java test must create or clearly identify its own data, avoid relying on
  execution order, and clean up everything it creates. A Postman collection
  run may use an ordered workflow, but it must start from a known local
  database state and reset that state before the next full run.
- The production database must never be used by automated tests. Use a fresh
  local test database or recreate the schema before a full collection run.
- Tests must be deterministic and repeatable. Random data must use a recorded
  seed, and time-dependent assertions must use controlled timestamps.

### Automation and batch execution

- The complete Postman collection must run with Newman or Postman's
  Collection Runner with no manual response-by-response decisions.
- Environment variables must provide the base URL, credentials, and generated
  IDs. Tests must fail clearly when a required variable is missing.
- POST tests must save returned IDs and later requests must use those IDs.
  Never depend on an assumed auto-generated ID.
- A batch run must start from a known database state, load `install.jsp` once,
  execute the collection, report failures, and return a non-zero exit code
  when any assertion fails.
- A successful batch run must be sufficient evidence to reproduce the result;
  do not require manual inspection of console output.

### Java unit tests and coverage

- Every production method added for the API must have unit-test coverage for
  its normal result, its validation failures, and its relevant boundary cases.
- The minimum target is 80% for unit-tested production code, 80% line
  coverage, 80% branch coverage, and 80% method coverage. Class coverage must
  also be reported.
- The project must aim for at least 80% meaningful path coverage in the
  decision flows. JaCoCo does not calculate arbitrary path coverage directly;
  document the selected paths and cover them with explicit tests instead of
  claiming that branch coverage is path coverage.
- Coverage thresholds are release gates, not goals to satisfy by executing
  lines without assertions. Generated classes, deployment descriptors, and
  third-party code may be excluded only through a documented JaCoCo rule.
- JaCoCo measures coverage; JUnit performs the assertions. Both are required
  for meaningful automated Java tests.
- New or changed tests must be mutation-checked when practical: deliberately
  alter the relevant production decision and verify that the test fails, then
  restore the production code and rerun the test.

### Test quality gate

Before considering the backend tested, confirm that compilation succeeds, the
Postman collection passes in batch, the exact API contract is asserted,
coverage reports meet the thresholds, no test depends on order or residue,
and no known failing test is being used to certify broken behavior.
