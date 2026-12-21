
# Steering: Client-Side JavaScript

Trigger: active when creating or editing files matching `Frontend/**/web/**/*.js`.
Inherits all architecture and security rules from `PROJECT.md`.

## 1. Scope & Role of JavaScript in This Project

Because this application follows **server-side Jakarta MVC**, JavaScript has a strictly bounded role:
- **Allowed:** Progressive UI enhancements (copy prompt template / tool code to clipboard, client-side form UX validation, filter form helpers, responsive navbar toggles, syntax-block UX) and the **optional Pyodide/WebAssembly + local Ollama agent** (P2 section 2.4).
- **Forbidden:** Replacing Jakarta MVC controllers, managing user authentication/passwords in the browser, storing credentials in `localStorage`/`sessionStorage`, or calling the Backend REST API directly for core catalog/detail/login flows.

## 2. Modern JS & Asynchronous Rules

- **Strict mode / ES Modules:** Write clean ES6+ code (`const`/`let`, never `var`) inside external `.js` files under `web/resources/js/`, loaded with `<script defer src="...">`.
- **No callback hell:** Never nest asynchronous callbacks. Always use `Promises` with `async` / `await` and structured `try / catch / finally` blocks.
- **Event delegation / listeners:** Attach interactions with `element.addEventListener(...)` after `DOMContentLoaded` (or `defer`). Never use inline HTML `onclick="..."` handlers.
- **Graceful degradation:** Core navigation (catalog, filter submit, prompt detail, tool detail, login) must still work if JavaScript fails or is disabled.

## 3. DOM Manipulation & Security

- **Safe DOM updates:** Always update text via `element.textContent` and construct nodes with `document.createElement(...)`. Never assign untrusted API or user data to `innerHTML`, `outerHTML`, or `insertAdjacentHTML`.
- **No dynamic code execution:** Never use `eval()`, `new Function()`, or string arguments in `setTimeout`/`setInterval`.
- **Data handoff from JSP:** Pass non-sensitive metadata (e.g., prompt ID or copyable text) via HTML `data-*` attributes or dedicated `<pre>` DOM elements read by JS—never inject unescaped EL variables inside `<script>` tags.

## 4. Optional Pyodide / WebAssembly Agent (If Implemented)

- Isolate all Pyodide/Ollama logic in a dedicated module (`web/resources/js/agent-runner.js`), loaded **only** on the prompt detail page.
- Read the prompt template and compatible tools rendered by the MVC controller (or via a same-origin Frontend endpoint); do not require Backend modifications.
- Show explicit UI states (`idle`, `loading-pyodide`, `running`, `error`) and handle local Ollama unavailability cleanly without throwing unhandled promise rejections.