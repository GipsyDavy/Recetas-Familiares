# Relevo operativo

**Tarea activa:** `feat-2026-12-22-lista-compra-concurrencia`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama local `feat/lista-compra-main`, en el worktree `recetas-lista-compra`. Empezar por [AGENTS.md §1](AGENTS.md).

- **Qué es:** la lista de la compra manual de Android y escritorio (PR #37), rehecha sobre `main` (`6aca131`) porque chocaba en
  el registro y en este archivo. Mismos commits y mismo código. La rama original, `feat/lista-compra-manual` (`2d65162`),
  queda intacta en el checkout principal, con un `HANDOFF.md` modificado que no se toca.
- **Por qué hay una tarea nueva:** el riesgo que aceptó el usuario el 2026-12-18 y los veredictos estaban ligados al commit
  y a la evidencia de la rama original. Al cambiar los dos, `feat-2026-12-18-lista-compra-cierre` queda SUSTITUIDA y esta
  sucesora abre rondas nuevas. Estado y veredictos, en el [registro](.agents/review-ledger.yaml).
- **Los tres bloqueantes de la ronda 1 están corregidos** en Android y escritorio, reproducidos antes con pruebas, junto con
  los dos avisos menores. Detalle en `CONTINUAR.md`; hallazgos en el
  [informe de Codex](docs/operations/validation/feat-2026-12-22-lista-compra-main/codex.md).
- **iOS queda fuera por decisión del usuario (2026-12-22)** hasta que decida generar esa aplicación. Le falta el mismo arreglo
  del cursor de varias páginas; está en la rama local `respaldo/compra-con-cursor-ios`, sin subir.
- **Los bloqueantes de la ronda 2 también están corregidos,** con la reserva de escritorio y el fallo de los widgets que
  encontró Claude Code. Lo creado por REST nace en versión 1 (migración V22) y Android resuelve al actualizar lo que tenía en 0,
  antes de subir nada. Detalle en `CONTINUAR.md`.
- **Ronda 3 de Codex, la última: cambios requeridos.** H7, H8 y H9 quedan resueltas. Tres Altas y una Media nuevas, confirmadas
  por Claude Code leyendo el código, sin reproducir. De la última corrección: una pantalla abierta puede devolver a una fila la
  marca de la migración y perder un borrado (H10), y los borrados sin red no cambian `updatedAt` (H11, Media). Anteriores a la
  tarea: el ACK pisa lo editado durante la subida en recetas, despensa, favoritos y notas (H12), y el servidor no bloquea la
  fila en esos mismos datos (H13). La compra ya está protegida de H12 y H13.
- **Ronda 2 de Antigravity:** aprobada con reservas, todas Bajas. Añade una: textos de `SyncRepositoryRoomTest` que aún hablan
  de la versión 0.
- **Decisión del usuario (2026-12-22): corregir.** `feat-2026-12-22-lista-compra-main` queda SUSTITUIDA y la sucesora
  `feat-2026-12-22-lista-compra-concurrencia` corrige H10, H11, H12 y H13. Los cuatro se reprodujeron antes con pruebas.
- **Validada** sobre `f1e4746` el 2026-12-22: servidor 267 pruebas, escritorio 174 (1 omitida) y Android 220, sin fallos;
  `assembleDebug` correcto; escaneo sprint con salida 0. `/VibeSec` y `/security-review` sin hallazgos. Sin prueba manual.
- **Ronda 1 de Codex: cambios requeridos.** H10 y H11, resueltos; H14 a H18, nuevos.
  [Informe](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/codex.md). **Corregidos los cinco** por orden
  del usuario, reproducidos antes con pruebas. Detalle en `CONTINUAR.md`. H16 (volver a marcar sin red un favorito quitado
  detenía toda la sincronización del teléfono) también afecta a la 1.4.1 publicada: el arreglo del servidor la desbloquea
  sin actualizar la aplicación.
- **Ronda 1 de Antigravity: sin informe.** Pidió una ruta mal escrita, se le denegó y la sesión se cortó. No cuenta como ronda.
- **Validada de nuevo** sobre `5193356` el 2026-12-22: servidor 279 pruebas, escritorio 174 (1 omitida) y Android 226, sin
  fallos; `assembleDebug` correcto; escaneo sprint con salida 0. Sin prueba manual.
- **Siguiente paso:** ronda 2 de Codex y ronda 1 de Antigravity, enviadas con autorización del usuario. Encargos y salidas en
  `.superpowers/revision-5/` de este worktree (no versionado). Al recibirlas, registrar los informes y contrastar los hallazgos.
- **Para integrar:** PR hacia `main` con merge commit y la orden del usuario. **Fusionar despliega solo en producción** y
  aplica las migraciones V21 y V22. El APK se reparte justo después. Solo quien haya marcado productos de la compra sin red
  con la versión anterior debe abrirla con red y esperar a que sincronice antes de instalar; el resto instala directamente.

## Pendiente en tareas aparte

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
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC. Hay un Maven 3.9.11 en
  `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin`. La suite del backend necesita además `DB_TEST_*` y el
  túnel WireGuard activo.
