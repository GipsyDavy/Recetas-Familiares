# Relevo operativo

**Tarea activa:** `fix-2026-12-22-recetas-guardado`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama local `fix/recetas-guardado`, en el worktree `recetas-lista-compra`, desde `main` (`669ed1e`, etiqueta `v1.5.0`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.1 de la [hoja de ruta](docs/roadmap.md), por orden del usuario del 2026-12-22 («Sí, hazlo todo»).

- **Anterior:** la 1.5.0 está publicada y su aviso, activo. La PR #37 se cerró sin fusionar y el borrador de la 1.4.2 se borró.
- **Fallos corregidos:** al crear, un error posterior al alta creaba otra receta; al editar sin red se perdían los ingredientes y pasos
  cambiados; la nota de un ingrediente se perdía siempre; «1,5» se guardaba sin cantidad, y el formulario se cerraba aunque no se guardara.
- **Cómo:** como la compra, la receta y su contenido se guardan primero en Room, con identificador propio y en una transacción, y los sube
  la sincronización. Solo sube lo que cambió, borrados incluidos, y cada ingrediente o paso por sí mismo, sin su receta. Lo que otra persona
  cambió con el formulario abierto, también el orden, se respeta si aquí no se tocó. Solo Android, sin cambios de servidor.
- **Ronda 1 sobre `2cd5803`:** [Codex](docs/operations/validation/fix-2026-12-22-recetas-guardado/codex.md) y
  [Antigravity](docs/operations/validation/fix-2026-12-22-recetas-guardado/antigravity.md) pidieron cambios. Corregido en `b47bf53`:
  - **R28:** una receta nueva se guarda en la familia en la que se empezó; si cambia la familia o la persona, no se guarda y se explica.
  - **R29:** los borrados de ingredientes y pasos suben sin contenido, así que uno no válido de la 1.5.0 ya no bloquea la subida.
  - **R30:** guardar respeta el orden que puso otra persona, salvo que aquí se cambiara, y no sube lo que nadie tocó.
  - **H28:** cambiar solo ingredientes o pasos no sube la receta, y el título que cambió otra persona sobrevive.
  - **H29 (es R32):** lo añadido y quitado antes de subir se olvida tras la subida.
  - **H30, H32 y R34:** aviso junto al botón, hoja de ruta al día y servidor simulado con los límites y borrados del real.
- **Validado sobre `b47bf53`:** 315 pruebas de Android, 0 fallos; escaneo del sprint sin bloqueantes. Dieciocho errores introducidos
  a propósito, uno a uno, hacen fallar las pruebas.
- **Probado en el emulador** (API 33) contra la base de pruebas: sin título, el aviso se ve junto al botón. Se añadió sin red solo un
  ingrediente mientras otra persona cambiaba el título y el orden de los pasos: el servidor y el móvil lo conservan todo.
- **Residuos:** si dos personas cambian el mismo campo o la misma fila, gana una sin aviso (sprint 2.3, con R31 y R33). Una respuesta perdida
  seguida de otra edición es R6 (2.2, con H34). Una fila no válida de otra sección, o una receta activa no válida de la 1.5.0 que no se edite,
  bloquea la subida de todo (candidata al 2.2). H31 y H33, sin sprint.
- **Antes de la próxima versión de Android:** sprint 2.4, en el servidor. La subida por sincronización no enciende en los demás el aviso de
  novedades de recetas, que sí daba el alta directa.
- **Revisiones:** Codex y Antigravity aprueban con reservas en la ronda 2, sobre `b47bf53`, sin bloqueantes. Quedan R35 y H37 (restos de una receta
  borrada en las sugerencias de la compra) y R36 (una prueba) en el 2.2, y H35 (texto al editar tras cambiar de familia) sin sprint.
- **Siguiente paso:** PR y fusión, con la autorización de abajo. No despliega nada: solo cambia Android. Después, el sprint 2.4.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.

## Pendiente en tareas aparte

- H25 y H27 de la ronda 3 de Codex, en su
  [informe](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/codex.md), y el comentario obsoleto de `SyncControllerTest`.
- Reservas Bajas de Antigravity a la compra, en su
  [informe](docs/operations/validation/feat-2026-12-18-lista-compra-cierre/antigravity.md).
- Avisar cuando un 409 descarta un cambio propio porque otro también lo tocó.
- Bucle de reconexión de Android y escritorio tras el cierre 1008, y cortes de sesión que faltan (borrado de cuenta y otros).
  Detalle en el [informe del chat](docs/operations/validation/fix-2026-12-20-ws-expulsion/claude-code.md).
- **Para la próxima revisión de la tabla de modelos** (Baja de Codex): al volver de un cambio de modelo por los filtros,
  restaurar el perfil que tenía esa H, incluido `xhigh` si ya estaba justificado, y no siempre `high`.
- Recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` y `CLAUDE.md`), sin aplicar.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit. Vale la autorización de arriba mientras siga vigente.
- `mvn` no está en el `PATH` de este PC. Hay un Maven 3.9.11 en
  `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin`. La suite del backend necesita además `DB_TEST_*` y el
  túnel WireGuard activo.
