# Steering: backend REST (SOB, práctica 1)

Trigger: siempre activo para cualquier tarea dentro de `Backend/`.
Fuente de verdad funcional: `EnunciadoParte1_Backend.pdf`. Si este fichero y el
enunciado se contradicen, gana el enunciado y hay que corregir este fichero.

## 1. Contexto

API REST que actúa como repositorio de **prompts** (plantillas para un LLM) y
**tools** (programas Python) propiedad de **customers** (usuarios registrados).
Solo almacena y sirve metadatos: nunca ejecuta prompts ni código.

Consumidores: Postman (cliente y juego de pruebas de esta práctica) y, en la
práctica 2, un frontend Jakarta MVC que es otro proyecto. Aquí no va código de
vistas, sesiones ni MVC.

## 2. Stack (versiones exactas)

| Pieza | Versión / valor |
|---|---|
| JDK | 17 (GlassFish 6.2.1 no arranca con JDK más nuevos) |
| Servidor | GlassFish 6.2.1, Jakarta EE 9, dominio `domain1` |
| API | JAX-RS (Jersey) + JSON-B (Yasson). Paquetes `jakarta.*`, nunca `javax.*` |
| Persistencia | JPA con EclipseLink 3.0 sobre Java DB (Derby) en `localhost:1527` |
| Build | Proyecto web NetBeans/Ant. No hay Maven ni Gradle; no añadir dependencias |
| Pruebas | Postman (aplicación de escritorio) |

Nombres fijos que no se renombran: unidad de persistencia `Homework1PU`,
datasource `java:app/jdbc/homework1`, contexto web `/Homework1`.

## 3. Arquitectura

```
Postman / frontend
      │  HTTP + JSON
authn.RESTRequestFilter      solo actúa en métodos anotados con @Secured
      │
service.*FacadeREST          un @Stateless por recurso: REST + validación + consultas
      │  EntityManager (JTA, inyectado)
model.entities.*             entidades JPA, también son el JSON de entrada y salida
      │
Derby
```

| Ruta | Contenido |
|---|---|
| `src/java/model/entities/` | `Customer`, `Prompt`, `Tool` |
| `src/java/service/` | `RESTapp` (ruta base), `AbstractFacade`, `PromptFacadeREST`, `ToolFacadeREST`, `CustomerFacadeREST` |
| `src/java/authn/` | `Secured`, `RESTRequestFilter`, `Credentials` (código del profesor) |
| `src/conf/persistence.xml` | esquema `drop-and-create`: cada despliegue borra los datos |
| `web/install.jsp` | única carga de datos iniciales |
| `postman/` | colección y entorno exportados de Postman |
| `build/`, `dist/` | generados; nunca se editan |

No hay capa de servicio ni DTOs separados: son decisiones tomadas a propósito
para mantener la práctica simple. No introducirlos sin pedirlo.

## 4. Modelo de datos

| Relación | Lado propietario (tiene la FK) | Lado inverso |
|---|---|---|
| Customer 1–N Prompt | `Prompt.author` (`@ManyToOne`) | `Customer.prompts` (`mappedBy="author"`) |
| Customer 1–N Tool | `Tool.author` (`@ManyToOne`) | `Customer.tools` (`mappedBy="author"`) |
| Prompt N–M Tool | `Prompt.tools` (tabla `PROMPT_TOOL`) | `Tool.prompts` (`mappedBy="tools"`) |
| Customer 1–1 Credentials | `Customer.credentials` | — |

- El usuario y la contraseña viven en `authn.Credentials`, no en `Customer`.
- `Prompt.tags` es un `@ElementCollection` (tabla `PROMPT_TAGS`).
- Columnas reales que no coinciden con el nombre del campo: `language` → `LANG`
  (`LANGUAGE` es reservada en Derby), `isPrivate` → `ISPRIVATE` (`SMALLINT` 0/1),
  `author` → `AUTHOR_ID`.
- `Tool.code` es `@Lob`. `Prompt.template` es `VARCHAR(255)` por decisión del
  equipo: una plantilla más larga falla al guardarse.

## 5. Contrato de la API

Base: `http://localhost:8080/Homework1/rest/api/v1`. La versión va en
`@ApplicationPath` de `RESTapp`; una v2 sería otra ruta base, no un parámetro.

| Método y ruta | Auth | Respuestas |
|---|---|---|
| `GET /prompt?author=&tag=` | no | 200, lista ordenada por título |
| `GET /prompt/{id}` | solo si es privado | 200, 401, 404 |
| `POST /prompt` | `@Secured` | 201 + `Location` + `{"id":n}`, 400 |
| `GET /prompt/{id}/tools` | solo si es privado | 200, 204 si no tiene tools, 401, 404 |
| `PUT /prompt/{id}/tools` (cuerpo `[1,3]`) | `@Secured` | 204, 400, 404 |
| `GET /tool?author=&language=` | no | 200, lista ordenada por nombre |
| `GET /tool/{id}` | solo si es privada | 200, 401, 404 |
| `POST /tool` | `@Secured` | 201 + `Location` + `{"id":n}`, 400 |
| `GET /customer` | no | 200 |
| `GET /customer/{id}` | no | 200 con `_links`, 404 |

Reglas del contrato:

- **Filtros**: siempre en la consulta JPQL, nunca filtrando listas en Java.
  `author` es el `username` de las credenciales (p. ej. `?author=sob`).
- **Privados en listados**: se devuelven siempre, pero reducidos. Prompt: `id`,
  `title`, `author`, `creationDate`. Tool: `id`, `name`, `author`, `language`.
  Esto no depende de si el cliente está autenticado.
- **JSON de Prompt**: `id`, `title`, `description`, `template`, `private`,
  `tags`, `creationDate`, `author` (objeto customer). Las tools no van dentro:
  se piden en `/prompt/{id}/tools`.
- **JSON de Tool**: `id`, `name`, `description`, `language`, `code`, `version`,
  `private`, `creationDate`, `author`.
- **JSON de Customer**: `id`, `name`, `email`, `username`. Nunca la contraseña.
- **POST**: el autor llega como `"author": {"id": n}` y las tools como
  `"tools": [{"id": n}]`. El servidor ignora `id` y `creationDate` del cliente y
  pone los suyos. `language` vacío se guarda como `python`.
- **Errores 400**: cuerpo `{"error": "mensaje"}`.
- **HATEOAS**: `"_links": {"last-prompt-added": {"href": "/prompt/3"},
  "last-tool-added": {"href": "/tool/3"}}`; se omite el enlace que no exista.

Opcionales del enunciado sin implementar: `PUT /prompt/{id}`, `PUT /tool/{id}`,
`DELETE /tool/{id}`, `PUT /customer/{id}`, XML.

## 6. Convenciones de código

- Identificadores en inglés y `camelCase`; el campo clave se llama `id`.
- IDs: `Long`, `GenerationType.SEQUENCE`, generador `<Entidad>_Gen` con
  `allocationSize = 1`. Nunca se asignan a mano.
- Una clase `<Recurso>FacadeREST` por recurso, `@Stateless`, que extiende
  `AbstractFacade<T>` y declara `@Path`, `@Produces` y `@Consumes` JSON a nivel
  de clase.
- Los métodos REST devuelven `Response` con el código explícito, salvo los
  listados, que devuelven la `List` directamente.
- Un método REST no puede llamarse igual que uno de `AbstractFacade` con los
  mismos parámetros (`create`, `edit`, `remove`): usar `createPrompt`, etc.
- No lanzar excepciones para errores esperados dentro de un `@Stateless` (el
  contenedor las envuelve y sale un 500): devolver el `Response` de error.
- Ciclos y datos sensibles se cortan con `@JsonbTransient`. En el campo oculta
  lectura y escritura; en el getter solo oculta la salida (así `Prompt.tools`
  se acepta en el POST pero no se devuelve).
- Autenticación obligatoria: `@Secured`. Autenticación condicional (recurso
  público salvo que sea privado): `isAuthenticated(authorization)` de
  `AbstractFacade` con `@HeaderParam(HttpHeaders.AUTHORIZATION)`.
- Consultas con filtros opcionales: JPQL construido con `StringBuilder` y
  parámetros con nombre. No usar `:param IS NULL OR ...` (Derby lo rechaza).
- `EntityManager` siempre inyectado con `@PersistenceContext`; nunca
  `EntityManagerFactory` ni transacciones manuales.

## 7. Defectos conocidos: no copiarlos

| Dónde | Defecto | Qué hacer |
|---|---|---|
| `Comment`, `Topic`, `CommentFacadeREST` | Ejemplos del esqueleto, pendientes de borrar | No usarlos de modelo ni referenciarlos |
| `authn.Credentials` | Importa `javax.xml.bind` | En código nuevo, `jakarta.*` |
| `RESTRequestFilter` | Contraseña incorrecta devuelve 403 en vez de 401 | Código del profesor; no tocar sin pedirlo |
| `AbstractFacade.findAll/findRange/count` | Tipos crudos y avisos `unchecked` | No replicar; consultas nuevas con `TypedQuery` |
| `POST /prompt`, `POST /tool` | No comprueban que el autor sea el usuario autenticado | Decisión pendiente; no cambiar sin pedirlo |
| Nombre de la base de datos | Es `homework1`; el enunciado pide `sob_grup_NN` | Cambiarlo en `glassfish-resources.xml` e `install.jsp` cuando se conozca el grupo |

## 8. Datos iniciales (`web/install.jsp`)

- Se ejecuta una sola vez tras cada despliegue; una segunda vez falla por clave
  duplicada en `CREDENTIALS`.
- Cada `INSERT` lleva la lista de columnas explícita y pide el ID con
  `NEXT VALUE FOR <ENTIDAD>_GEN`.
- Las claves foráneas usan literales (`1`, `2`) que suponen secuencias recién
  creadas; por eso el orden de los `INSERT` importa.
- Debe existir siempre el usuario `sob` / `sob` con su `Customer`.
- Si cambia una entidad, se actualiza `install.jsp` en el mismo cambio.

## 9. Pruebas con Postman

- La colección exportada vive en `postman/SOB_P1.postman_collection.json` y el
  entorno en `postman/local.postman_environment.json`. Cada cambio del contrato
  actualiza la colección en el mismo cambio.
- Variable de entorno `baseUrl` = `http://localhost:8080/Homework1/rest/api/v1`.
  Ninguna petición lleva la URL escrita a mano.
- Autenticación Basic a nivel de colección con `sob` / `sob`; las peticiones que
  prueban el caso sin credenciales usan "No Auth".
- Una carpeta por recurso (`prompt`, `tool`, `customer`). Cada petición tiene
  en "Tests" al menos la comprobación del código HTTP.
- Casos mínimos por endpoint: caso correcto; ID inexistente (404); recurso
  privado sin credenciales (401); `@Secured` sin credenciales (401); entrada
  inválida en cada regla de validación (400).
- La colección debe pasar entera con el Collection Runner sobre una base recién
  cargada: desplegar, abrir `install.jsp` una vez, ejecutar.
- Los IDs creados por un POST se guardan en variables de colección; ninguna
  petición posterior depende de un ID escrito a mano distinto de los sembrados.

## 10. Cómo ejecutar

1. Alternativa automática: ejecutar `run-backend.bat`. Detecta Java, GlassFish,
   Derby y Ant sin depender de la ubicación de este proyecto. Si alguna
   instalación no está en una ubicación estándar, se puede definir
   `JAVA_HOME`, `GLASSFISH_HOME`, `ANT_HOME` o `DERBY_HOME` antes de ejecutarlo.
2. Alternativa manual: arrancar Java DB desde NetBeans y hacer *Run* del
   proyecto (despliega en GlassFish y recrea las tablas).
3. Abrir `http://localhost:8080/Homework1/install.jsp` una vez.
4. Ejecutar la colección de Postman.

## 11. Antes de dar un cambio por terminado

- Compila sin errores y no añade avisos nuevos.
- Entidades, `install.jsp`, colección de Postman y la tabla de la sección 5
  dicen lo mismo.
- Ninguna respuesta contiene la contraseña ni provoca un ciclo de serialización.
- Se ha probado desplegado, no solo compilado; si no se pudo, se dice.
- Si falta una decisión funcional que el enunciado no fija, se pregunta antes
  de implementarla y la respuesta se anota en este fichero.
