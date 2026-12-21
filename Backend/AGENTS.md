# Backend agent instructions

These rules apply to all work under `Backend/`.

## Source of truth

- `AGENTS.md` is the tracked backend instruction file. Local `.github/`
  instructions and any `CLAUDE.md` files are intentionally ignored by Git;
  use this file as their shared source of truth.
- Keep `project.md` synchronized with the implementation and the assignment.
- Read `test/TEST.md` before creating, reviewing, or changing tests (on demand).
- Do not introduce a service layer, DTO layer, MVC code, or dependencies
  without an explicit request.

## Implementation rules

- Keep the Jakarta EE 9 stack and `jakarta.*` packages for new code.
- Use the existing NetBeans/Ant build; do not migrate to Maven or Gradle.
- Use `TypedQuery`, named parameters, injected `EntityManager`, and explicit
  `Response` status codes following the existing backend patterns.
- Return contract errors as responses instead of allowing expected validation
  failures to become container-wrapped `500` errors.
- Preserve JSON cycle and credential protections.
- Do not expose passwords in API responses.
- Do not use the removed skeleton classes `Comment`, `Topic`, or
  `CommentFacadeREST`.

## Completion gate

- Compile and deploy the backend when the change affects runtime behavior.
- Run the smallest relevant test command, then the complete Postman batch when
  the API contract changes.
- Report warnings and known limitations; do not hide failures with broad
  catches, permissive assertions, or success-shaped fallbacks.
