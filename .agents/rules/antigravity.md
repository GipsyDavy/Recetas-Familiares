# Recetas Familiares — reglas para Google Antigravity

Este espacio de trabajo es **Recetas Familiares**: Backend Spring Boot + PostgreSQL (Maven), Android nativo (Kotlin +
Compose, Gradle desde `android/`), Desktop JavaFX (Maven) e iOS con Kotlin Multiplatform (`ios/composeApp`; el módulo
`shared/` está previsto, pero todavía no existe).

Antes de actuar, leer en este orden:
1. `AGENTS.md` — norma común.
2. `GEMINI.md` — adaptador de Antigravity.
3. `HANDOFF.md` y `.agents/review-ledger.yaml` — tarea activa y revisiones pendientes.
4. `CONTINUAR.md` — estado del producto.

Reglas clave:
- Clasificar L/M/H según `AGENTS.md` §2. Aislamiento entre familias, auth, fotos, sincronización, migraciones,
  contratos, servidor, CI y gobernanza son siempre H.
- Distintivo al inicio y al cierre con modelo y esfuerzo reales, o `DESCONOCIDO`.
- Un solo escritor por archivo y dentro de las `owned_paths` de su tarea. Las revisiones son de solo lectura.
- Commits con `Agent: Google Antigravity` y `Task: <id | L | M>`.
- Nunca inventar resultados de pruebas. No hay `gradlew` en la raíz.
