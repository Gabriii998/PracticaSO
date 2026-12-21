
## 4. Hoja de ruta de tareas refinada (Backlog SDD)

Tus 4 bloques iniciales van bien encaminados, pero conviene **desglosarlos en tareas atómicas con orden de dependencias** (como en `tasks.md` de SDD) y corregir el punto de unificar carpetas.

### Aclaración clave sobre "Unificar Backend y Frontend"

* **Sí unifica en el repositorio Git** (mantén la estructura monorepo que ya tienes: `Backend/`, `Frontend/`, `documentacio/`, `PROJECT.md` en la raíz) y unifica los steering files para que compartan fuente de verdad.
* **No fusiones ambos en un único proyecto NetBeans/WAR:** el enunciado de P2 exige entregar el proyecto NetBeans cliente MVC consumiendo el Backend REST de P1. Si los fusionas en un solo WAR, perderás la separación cliente/servidor y te arriesgas a acoplar vistas con JPA. En NetBeans simplemente abres ambos proyectos y los despliegas en el mismo GlassFish `domain1` (por ejemplo `/Homework1` para Backend y `/Homework2` para Frontend).



### Orden recomendado de tareas (`tasks.md`)

1. **T0 · Verificar estructura y código base de P2**
* Confirmar el proyecto base de Jakarta MVC (Eclipse Krazo) del Campus Virtual en lugar de `Frontend/UserService/` (que ahora solo es un ejemplo JAX-RS en memoria).


* Verificar qué versión exacta de Krazo y CSS/Bootstrap viene o acuerda con el profesor, y fijarla en `PROJECT.md`.
* Limpiar nombres de steering files (`PROJECT.md`, `Frontend/FRONTEND.md`, `Frontend/JAVASCRIPT.md`, mantener `Backend/project.md` y eliminar duplicados/typos como `PROYECT.md` y `Businnes-rules.md`).




2. **T1 · Sanear el Backend (Pràctica 1)**
* Revisar `GET /prompt`: incluir el booleano `private` en los prompts privados reducidos (y decidir si se expone  o solo en públicos) para que el Frontend pueda mostrar el icono público/privado sin hacks.





* Actualizar cuando tengáis el número de grupo.


* *(Opcional futuro)* Normalizar 
* Pasar la suite completa de tests Java + Postman del Backend para garantizar cero regresiones.




3. **T2 · Infraestructura base del Frontend (Jakarta MVC + Cliente REST)**
* Configurar aplicación Jakarta MVC (`@ApplicationPath`), CDI (`beans.xml`) y carpeta protegida `web/WEB-INF/views/`.
* Crear modelos cliente (`PromptDTO`, `ToolDTO`, `CustomerDTO` — POJOs limpios con `jakarta.json.bind` si hace falta, sin JPA).
* Crear capa adaptadora de cliente REST (`BackendApiClient` / `PromptClient`, `ToolClient`, `CustomerClient`) usando `jakarta.ws.rs.client.Client` para consumir `/Homework1/rest/api/v1` y enviar cabecera `Authorization: Basic ...` cuando haya sesión activa.
* Crear bean de sesión (`UserSession`, `@SessionScoped`) para gestionar usuario autenticado, credenciales en memoria de sesión (solo servidor) y `returnUrl` validado contra Open Redirect.


4. **T3 · Layout común, CSS base y Autenticación (Login / Logout / Perfil)**
* Crear fragmentos comunes (`header.jspf` con `"Login"` vs `"Benvingut {username}!"` + `"Logout"`, y `footer.jspf`) y `web/resources/css/styles.css` responsivo (móvil + escritorio).
* Implementar `AuthController` (`GET /login`, `POST /login` con `@CsrfProtected`, `POST /logout`) validando contra el Backend (usuario `sob`/`sob` obligatorio) y redirigiendo a `returnUrl` (o mostrando error superior si falla).
* Implementar `ProfileController` + `profile.jsp` al pulsar en el nombre de usuario (mostrando datos del perfil y enlaces HATEOAS `last-prompt-added` / `last-tool-added`, nunca contraseñas).




5. **T4 · Catálogo de Prompts y Filtros (Parte Pública)**
* Implementar `PromptController` (`GET /prompts` como índice principal) consumiendo `GET /prompt?author=&tag=`.
* Crear `prompts.jsp`: grid 3×3 responsivo ordenado por título, formulario de filtros por autor y etiqueta (`method="get"`), tarjetas con título, descripción breve, autor, etiquetas e icono público/privado.


6. **T5 · Pantallas de Detalle (Prompt + Eines compatibles + Tool)**
* Implementar `GET /prompts/{id}` en `PromptController`: consultar `GET /prompt/{id}` y `GET /prompt/{id}/tools`. Si el Backend responde `401` (prompt privado sin autenticar), guardar `returnUrl` y redirigir a `/login` con el mensaje de error.
* Crear `prompt-detail.jsp` (título, descripción completa, plantilla en bloque `<pre><code>` con botón JS de copiar, autor, fecha, etiquetas y tarjetas/botones clicables de herramientas compatibles).
* Implementar `ToolController` (`GET /tools/{id}`) + `tool-detail.jsp` (nombre, descripción, código, lenguaje, autor, versión, fecha, etiquetas opcionales, y misma protección para tools privadas).


7. **T6 · Ampliaciones opcionales (elegir 1–2 bien hechas para subir nota)**
* Prioridad 1 (alta nota, poco riesgo): **Diseño responsivo** (móvil + escritorio) + **Hashing de contraseñas** en BD.
* Prioridad 2 (opcional del enunciado): **Registro de nuevos usuarios** o botón **"▶ Executar amb Agent" (Pyodide + Ollama)** en `prompt-detail.jsp`.


8. **T7 · Pruebas de aceptación y Documentación PDF**
* Verificar manualmente y/o con tests el flujo exacto de evaluación del profesor (Run en NetBeans → índice → navegar público → intentar ver privado → login `sob`/`sob` → retorno automático al detalle).
* Redactar `documentacio.pdf` siguiendo el índice obligatorio de la sección 3 del enunciado (incluyendo los 3 elementos que más/menos gustaron ordenados por prioridad).

