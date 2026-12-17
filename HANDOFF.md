# Relevo operativo

**Tarea activa:** `gov-2026-12-16-cierre`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: DESCONOCIDO | Nivel: H]** · 2026-12-16

## Retomar aquí

Rama local `gov/adaptacion-recetas` en el checkout principal, sin upstream. Empezar por [AGENTS.md §1](AGENTS.md).

- **Historial:** `gov-2026-09-17` (Codex) y `gov-2026-12-16` (Claude Code) cerradas como `SUSTITUIDA`. Los informes de
  cada ronda están en `docs/operations/validation/<tarea>/`. En la ronda 3 de `gov-2026-12-16`, Antigravity dio
  `APROBADA_CON_RESERVAS` y Codex `CAMBIOS_REQUERIDOS` con dos Alta; la plaza de Codex se escaló y el usuario ordenó
  abrir una sucesora.
- **`gov-2026-12-16-cierre`** corrige:
  - el clasificador: servicios y repositorios del backend, y autenticación, sesión, chat, familia, sincronización,
    cliente de API, socket y caché de imágenes en los clientes, son H;
  - el alcance ligado a la evidencia (`scope`: base, ámbito y tareas sustituidas);
  - la decisión del usuario sobre una escalada (`risk_accepted`), que antes no podía registrarse;
  - rondas consecutivas y escalada definitiva en la última ronda;
  - las dos Bajas de Antigravity (plantilla `Task: <id | L | M>` y registro sin `tasks`).
- **Riesgo residual documentado:** los perfiles de Maven y Gradle no cuentan pruebas (Media de Codex).
- **Implementación** en `52ec510` y, tras un hallazgo HIGH del plugin de seguridad (`risk_accepted` permitía
  aprobarse sin revisión), en el commit siguiente: solo tras agotar la ronda 3 con veredicto y con otra revisión
  favorable real. 56 pruebas, 41 mutaciones en rojo, Semgrep y TruffleHog sin hallazgos.
- **Ronda 1 de revisiones (sobre `3532430`):** Codex `CAMBIOS_REQUERIDOS` (dos Alta: `risk_accepted` sin ligar al
  informe ni a la evidencia; `AppContainer.kt`, `Repositories.kt` y el `RecipeRepository.java` de Desktop fuera de H) y
  Antigravity `APROBADA_CON_RESERVAS` (dos Medias y una Baja). Corregidos en la ronda 2 de correcciones: 60 pruebas, 47
  mutaciones en rojo, Semgrep y TruffleHog sin hallazgos.
- **Ronda 2 de revisiones (sobre `f2645ff`):** Antigravity `APROBADA_CON_RESERVAS` (dos Bajas); Codex
  `CAMBIOS_REQUERIDOS` (un Alta: el autor histórico de la ronda agotada no se comprobaba; una Media: la huella de la
  evidencia). Corregidos, junto con las Bajas (`AppContext.java` y `UserRepository.java` de Desktop son H): 61
  pruebas, 50 mutaciones en rojo, Semgrep y TruffleHog sin hallazgos. Evidencia vigente sobre `3427006`.
- **Ronda 3 de revisiones (sobre `3427006`), la última:** Antigravity `APROBADA`, sin hallazgos nuevos. Codex
  `CAMBIOS_REQUERIDOS`: sus dos hallazgos de la ronda 2 resueltos; un Alta nuevo (un merge automático puede llevar un
  cambio a una ruta H sin que el validador vea esas rutas: `diff-tree` no lista las de un merge) y una Baja (una
  plaza puede avanzar de ronda sin veredicto). Plaza de Codex escalada al usuario.
- **Decisión del usuario (2026-12-17):** acepta el riesgo de la plaza de Codex (`risk_accepted`). Tarea `APROBADA`.
- **Pendiente:** orden del usuario para integrar en `main` por PR. Después, tarea H aparte: que el validador vea las
  rutas que cambia un merge (rutas cuyo resultado difiere de ambos padres) y exigir veredicto antes de avanzar de
  ronda. Después, integrar en `main` por PR con merge commit
  (orden del usuario) y, si lo decide, marcar el gate como obligatorio.
- **Seguridad de la conexión:** el informe y las acciones pendientes del usuario están fuera de Git, en
  `.security-reports/`.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- `main` no contiene esta gobernanza. Integrarla requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.