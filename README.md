# 🧠 Repositorio de Prompts y Herramientas para IA (SOB)

Plataforma modular para registrar, buscar y consumir plantillas de *prompts* y herramientas de código (*tools* en Python) orientadas a modelos de lenguaje (LLMs) y agentes autónomos.

Proyecto de **Sistemes Oberts (SOB)** — Grado en Ingeniería Informática.

---

## 📌 ¿Qué hace este proyecto?

El sistema está dividido en dos partes principales:

1. **Práctica 1 (Backend - API REST):** 
   - Servidor RESTful desarrollado con Java y JPA.
   - Modelo de datos centralizado para tres entidades: **Usuarios (`Customer`)**, **Prompts** y **Herramientas (`Tool`)**.
   - Respuestas formateadas en JSON, control de visibilidad (recursos públicos vs. privados), enlaces HATEOAS y autenticación HTTP Basic (`@Secured`).
2. **Práctica 2 (Frontend - Cliente Web):** 
   - Interfaz web desarrollada bajo la arquitectura **Jakarta MVC**.
   - Catálogo interactivo de prompts y herramientas con filtros por autor y etiquetas (*tags*).
   - Zona privada con control de sesión para consultar recursos protegidos.
   - *(Opcional)* Ejecución local de agentes en el navegador mediante WebAssembly


   ---

   ### Notas practica

   1. Crear tags en fucnión de la categoría
   2. Guardar lenguas 

   usuaris,
   prompts,
   eines.

   1 uuusairo -> N promps 
   1 usu -> N tools

Seguramente no: 
   N promp -> M eines
   Tool N ─── M Tool, si una herramienta puede depender de otras.

---

Conseguir que compile correctamente en NetBeans con GlassFish.
Desplegarlo.
Ejecutar install.jsp.
Probar los endpoints con Postman.
Corregir errores reales de respuestas HTTP o consultas.
Solo después empezar el frontend o preparar la entrega.

