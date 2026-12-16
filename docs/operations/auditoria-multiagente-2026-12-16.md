# Auditoría del sistema multiagente de Recetas Familiares frente al de Nemeterial (2026-12-16)

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: DESCONOCIDO (no confirmado por el host) | Nivel: H, solo lectura]**

> **Resultado (2026-12-16):** el usuario delegó las cuatro decisiones de §4. Se adoptaron así en `gov-2026-12-16`:
> base Codex (la variante de Antigravity, archivada en `archivo/gov-antigravity-2026-09-17`), firmas SSH retiradas,
> Codex por plugin y Antigravity por bloque de IDE, y push al cerrar sesión pendiente de su decisión. Las rutas de §1
> se refieren al estado previo a ese cambio.

No es normativo. No cambia `AGENTS.md`, el registro ni `scripts/agents/`. Lo que se adopte se implementa como tarea H
con sus revisiones. Nemeterial se leyó en solo lectura como referencia. No se copió nada ni se creó ningún enlace entre
los dos proyectos.

## 1. Estado real encontrado

Hay **dos variantes de gobernanza divergentes** y sin reconciliar. Las dos usan el mismo id de tarea, `gov-2026-09-17`.

| | Variante A: rama `codex/piloto-gobernanza-sin-despliegue` | Variante B: checkout principal, sin commit |
|---|---|---|
| Dónde | worktree `C:\Users\Gipsy Dávy\.codex\worktrees\0383\Recetas Familiares`, commit `eeea02e` | `C:\Users\GipsyDavy\MAVEN\Recetas Familiares`, rama `docs/punto-de-retoma-20260811`, archivos `??` / `M` |
| Autor declarado | Codex (implementador) | Google Antigravity (implementador) |
| Fecha | corte del 2026-12-16 | 2026-09-17 |
| Estado en su registro | `VALIDADA`, revisiones de Claude Code y Antigravity `PENDIENTE` | `VALIDADA`, revisiones de Claude Code y Codex `PENDIENTE` |
| Archivos | AGENTS, CLAUDE, HANDOFF, ledger, `modelos-multiagente.md`, `piloto-gobernanza.md`, `git.mjs`, `pilot.mjs`, workflow, 27 tests | AGENTS, GEMINI, HANDOFF, ledger, `MODEL_EFFORT_POLICY.md`, `.agents/rules/antigravity.md`, validador y test propios |

### Evidencia ejecutada en esta sesión (Node v24.24.0)

- Variante A: `validate-review-ledger.mjs --authorship` → salida 0 («Historial y evidencia comprobados en eeea02e»).
- Variante A: `--pending "Claude Code"` → 1 revisión pendiente (`gov-2026-09-17`, integración del procedimiento).
- Variante A: `node --test scripts/agents/governance/governance.test.mjs` → 27 pass, 0 fail, 14,7 s. El árbol sigue limpio.
- Variante B: `validate-review-ledger.mjs` → salida 0 («3 tareas, 2 revisiones pendientes»).
- No se ejecutó `pilot.mjs`, porque reescribe el JSON de evidencia. Tampoco se ejecutaron builds del producto.

### Hallazgos sobre la variante B (Antigravity), que bloquean adoptarla

- [Alta] Hechos técnicos falsos sobre el proyecto. `AGENTS.md` §6, `GEMINI.md` §5 y `rules/antigravity.md` piden
  `.\gradlew assemble`, `:desktopApp:assemble` y `test-compile`, pero no hay `gradlew` en la raíz. Desktop es JavaFX
  con Maven. También describen «Compose Desktop» y SQLDelight en Desktop. `HANDOFF.md` usa `./mvnw`, que tampoco existe.
- [Alta] Política de modelos obsoleta: «Gemini 3.8 Flash / Pro». Sin tabla de modelos por nivel ni suplentes.
- [Media] `MODEL_EFFORT_POLICY.md` y `CLAUDE.md` dicen «prohibido usar bloques manuales para copiar y pegar». Eso
  contradice tanto `CLAUDE.md` en `main` como la preferencia guardada del usuario (bloques para pegar en el IDE).
- [Media] `HANDOFF.md` afirma «Backend 116 tests verdes» sin evidencia en la sesión.
- [Baja] `risk-surfaces.mjs` declara seguir «el estándar de gobernanza de RedForge». Es una referencia ajena al proyecto.

### Hallazgos sobre la variante A (Codex)

- [Alta] **Bloqueo estructural por sobreingeniería.** El cierre exige firmas SSH Ed25519 de tres custodias distintas
  (implementador, responsable y revisores), un ancla de confianza fuera de Git y una constancia firmada para cada
  commit sin firma. El usuario ha confirmado que no dispone de tres custodias. Con eso la tarea no puede pasar nunca
  de `VALIDADA`. Nemeterial no exige firmas: declara que los trailers detectan errores, no suplantaciones, y que la
  barrera real es la revisión independiente del diff (`AGENTS.md` §8.5).
- [Media] La regla de modelo de `HANDOFF.md` paso 3 dice «si difiere **o se desconoce**, preguntar y esperar». Choca
  con la orden del usuario del 2026-12-16 y con la norma de Nemeterial (`MODEL_EFFORT_POLICY.md`, 2026-12-13): si ya
  está seleccionado, seguir sin esperar.
- [Media] La tabla `modelos-multiagente.md` cita `gpt-6.2-sol` y `gpt-6.3-astra` como «figuran en el host consultado».
  Ningún script de Recetas valida el catálogo (no hay `model-policy.mjs`), así que la afirmación no es comprobable.
- [Baja] Faltan los adaptadores de Antigravity (`GEMINI.md` y `.agents/rules/antigravity.md`). Solo existen en la
  variante B, con datos erróneos.
- Positivo: la tabla de comandos de validación es correcta (Maven para backend y Desktop, `gradle` en `android/`,
  `ios/` separado), y el validador y la batería de pruebas funcionan.

### Independencia entre proyectos (requisito del usuario)

- [Media] `GRADLE_USER_HOME` a nivel **máquina** apunta a `C:\Users\GipsyDavy\Nemeterial\spring-boot\gradle-cache`.
  La variable de usuario lo sobrescribe (`C:\Users\GipsyDavy\gradle-home`) y es la que rige hoy, pero
  `CONTINUAR.md:575` sigue documentando la ruta de Nemeterial. Hay que retirar la variable de máquina (lo hace el
  usuario, porque es configuración del sistema) y corregir esa línea.
- Ningún script de Recetas importa ni lee nada de Nemeterial. `HANDOFF.md` de la variante A lo prohíbe expresamente.

## 2. Comparación con Nemeterial

| Aspecto | Nemeterial | Recetas (variante A) | Propuesta |
|---|---|---|---|
| Niveles L/M/H y lista «siempre H» | Sí | Sí | Mantener. Añadir CI, firma Android y ADR a la lista. |
| Roles por capacidad | Sí, con orden H en 5 pasos | Sí, resumido | Adoptar la tabla y el orden de 5 pasos. |
| **Suplentes por cuota** (titular → suplente 1 → 2, `PENDIENTE_INTERVENCION_HUMANA`) | Sí | No | **Adoptar.** Es el núcleo de los relevos. |
| Política de modelos por agente y encargo, con suplente de modelo por fila y mínimo H | Sí, validada por `model-policy.mjs` | Tabla sin suplentes ni validación | **Adoptar** la estructura. Catálogo propio de Recetas, leído del host. |
| Regla interactiva de modelo y esfuerzo | Recomendar solo si difiere y esperar; si coincide, seguir | Esperar también si se desconoce | **Alinear con Nemeterial** y con la orden del usuario. |
| Distintivo con `DESCONOCIDO` si el host no confirma | Sí | Parcial | Adoptar. |
| Estados de revisión: `rounds`, máximo 3 rondas, `implementation_relays`, `brief` | Sí | No | Adoptar `rounds`, el máximo de 3, `implementation_relays` y `brief`. |
| Estados terminales `SUSTITUIDA` y `OBSOLETA` | Sí | No | Adoptar `SUSTITUIDA`. Recetas la necesita ya para la variante B. |
| Evidencia sellada (`validation:` con log, hash y commit) | Sí, por módulo | `validated_commit` y `evidence_sha256`, solo para gobernanza | Ampliar a perfiles Backend, Desktop y Android cuando haya tarea H de producto. |
| Preflight de escritura (`--preflight`) | Sí | No | Adoptar. Es barato y evita escritores concurrentes. |
| Despachador automático con leases e inventario | `dispatch.mjs` (~2000 líneas) y bridge ACP | No | Fase posterior y reducida. Ver §3. |
| Lanzador desatendido de Claude | `-Model`, `-Effort`, `-ReviewOnly` | Huella SHA-256 de un resumen aprobado | Unificar: `-Model` con `ValidatePattern`, `-Effort` y `-ReviewOnly`. La huella pasa a ser opcional. |
| Firmas SSH, ancla de confianza, tres custodias | No | Sí | **Quitar.** Volver a trailers y revisión del diff. |
| Protocolo de inicio: `fetch`, `pull --ff-only`, las tres colas | Sí | Una cola | Adoptar las tres colas. El `fetch` solo cuando la rama tenga upstream. |
| Cierre de sesión con `push` a la rama de trabajo | Obligatorio | Prohibido (piloto sin upstream) | **Decisión del usuario.** |
| `LECCIONES_OPERATIVAS.md` y `CONTEXTO_PERMANENTE_AGENTES.md` | Sí | No | **Adoptar.** Hoy ese saber vive solo en la memoria privada de Claude y otros agentes no lo ven. |
| Puerta de diseño UI antes de codificar (§8.7) | Sí | No (solo `impeccable` en `CLAUDE.md`) | Adoptar en versión corta. |
| Frontera de releases y despliegue (§8.8) | Sí | Disperso | Adoptar: Hetzner, tiendas y `main` solo con orden expresa. |
| Independencia entre proveedores y herramientas fuera del ledger | Sí | No | Adoptar. |
| Commit delegado de Antigravity | Sí (por ACP no ejecuta comandos) | No | Adoptar si se usa el bridge. Si se usa el IDE, Antigravity commitea él mismo. |
| CI de gobernanza en todas las ramas | Sí | Solo en la rama piloto | Adoptar con cuidado: los checks obligatorios con `paths` bloquean PR (lección ya aprendida). |
| Triunvirato con supervisión delegada | Sí | No | Decisión del usuario. No se recomienda por defecto. |
| Tamaño documental | Excesivo (ledger de 10 286 líneas, AGENTS de 791, CLAUDE de 650) | Contenido | **No copiar el volumen.** El propio Nemeterial recomendó adelgazar (`RECOMENDACIONES…2026-11-21` §7). |

## 3. Recomendaciones, por orden

1. **Elegir base: la variante A.** Es la más reciente, tiene hechos correctos y está probada. Pasar la variante B a
   `SUSTITUIDA` y archivarla (moverla a una rama `archivo/gov-antigravity-2026-09-17`, sin borrarla), recuperando de
   ella solo la idea de `GEMINI.md` y `rules/antigravity.md`, reescritos con datos correctos.
2. **Retirar firmas, ancla y constancias** (`git.mjs`, partes de `validate-review-ledger.mjs` y de
   `piloto-gobernanza.md`). Cierre H con el modelo de Nemeterial: evidencia vigente, dos revisiones independientes
   registradas, cero bloqueantes y autorización humana para integrar. Así desaparece la «decisión humana pendiente».
3. **Relevos y suplentes:** tabla de suplentes por agente, `PENDIENTE_INTERVENCION_HUMANA`, `implementation_relays`,
   `rounds` con un máximo de 3, `brief`.
4. **Política de modelos:** rehacer `modelos-multiagente.md` con la estructura de Nemeterial (titular, suplente, mínimo
   H por agente). Añadir un `model-policy.mjs` pequeño con el catálogo propio y su validación, y aplicar la regla
   interactiva en `AGENTS.md`, `CLAUDE.md` y `HANDOFF.md`:
   > Antes de cada tarea, comparar el modelo y el esfuerzo seleccionados con la tabla. Si coinciden, seguir sin
   > preguntar. Si difieren, recomendar ambos con su motivo en una línea y no empezar hasta que el usuario confirme el
   > cambio. Si el host no permite comprobar el esfuerzo, declararlo `DESCONOCIDO` y seguir si el usuario ya ha dicho
   > que está seleccionado.
5. **`--preflight` y protocolo de inicio con tres colas.**
6. **Documentos operativos compartidos:** `LECCIONES_OPERATIVAS.md` (emulador, rulesets de GitHub, clasificador,
   Windows, Semgrep y Avast) y `CONTEXTO_PERMANENTE_AGENTES.md` (decisiones del usuario, seguridad, entorno), sin
   secretos ni rutas de credenciales.
7. **Puerta de diseño UI y frontera de releases y despliegue**, en versión corta dentro de `AGENTS.md`.
8. **Canal de invocación:** decidir entre bloques para pegar en el IDE (preferencia guardada) y la invocación
   automática (Nemeterial). Si se elige la automática, portar primero solo el lanzador de Codex por plugin y un
   despachador mínimo (cola, lease por tarea y revisor, registro de veredicto), sin el inventario completo de procesos.
9. **Independencia:** corregir `CONTINUAR.md:575`, retirar la variable de máquina `GRADLE_USER_HOME` (la cambia el
   usuario) y quitar la mención a RedForge.

Qué **no** copiar: el volumen documental, el ledger monolítico, el mandato con tono de «terminantemente», la delegación
en el triunvirato (salvo decisión expresa) y el inventario de procesos del despachador mientras no haya invocación
automática.

## 4. Decisiones que necesita el usuario

1. Base: variante A (recomendado) o B.
2. Retirar las firmas SSH y cerrar con revisiones y autorización humana (recomendado).
3. Canal entre agentes: bloques manuales para el IDE o invocación automática por scripts.
4. `push` obligatorio a la rama de trabajo al cerrar cada sesión, como en Nemeterial.

Revisiones pendientes: `gov-2026-09-17` (variante A). Claude Code (integración) y Google Antigravity (riesgo H,
evidencia). Esta auditoría no las sustituye.
