
# REVIEW: Modified code in Promp.java and Tag.java

## Additional task: 
1. java:install.jsp: tendrás que insertar los Tag con NEXT VALUE FOR TAG_GEN y poblar PROMPT_TAG.   

2. PromptFacadeREST: el filtro GET /prompt?tag=... y POST /prompt tendrán que resolver Tag existentes (por id o code) y rechazar con 400 si piden una etiqueta inexistente.  

3. JSON-B: si el cliente envía ["coding", "data"] o [{"id": 1}], cambia el contrato respecto a @ElementCollection.   

4. Tests / project.md: hay que actualizar documentación y pruebas que asumen PROMPT_TAGS.   