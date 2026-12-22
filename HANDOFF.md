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
- **Ronda 2 de Codex y ronda 1 de Antigravity: cambios requeridos.** H14, H15, H17 y H18, resueltos; H16, a medias. Contrastado
  por Claude Code leyendo el código, sin reproducir. Cuatro Altas de Codex: volver a marcar sin red un favorito mientras se sube
  su borrado se pierde al llegar la respuesta (H19, de esta corrección; Antigravity la da como Media); volver a marcarlo sin red
  tras quitarlo con red sube una versión caducada y se pierde (H20, de esta corrección); el favorito de una receta creada y
  borrada sin red queda huérfano y detiene toda la sincronización de ese teléfono (H21, heredado, también en la 1.4.1); guardar
  ingredientes o pasos por REST deja en Android una versión de receta anterior a la real (H22, heredado, ampliado a las altas
  porque las versiones empiezan en 1). Dos Medias: un favorito descartado por el servidor puede reutilizarse y dejar un borrado
  que se reenvía sin fin (H23, de esta corrección; lo dan ambos), y la primera alta simultánea del mismo favorito por REST y por
  subida puede chocar (H24, heredado). [Codex](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/codex.md),
  [Antigravity](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/antigravity.md).
- **Corregidos H19 a H24** por orden del usuario, reproducidos antes con pruebas. H22 se resuelve en el servidor: guardar
  ingredientes, pasos o fotos ya no sube la versión de la receta. Detalle y consecuencias en `CONTINUAR.md`.
- **Validada de nuevo** sobre `979a5e8` el 2026-12-22: servidor 288 pruebas, escritorio 174 (1 omitida) y Android 232, sin
  fallos; `assembleDebug` correcto; escaneo sprint con salida 0. Sin prueba manual.
- **Ronda 3 de Codex, la última: cambios requeridos. Ronda 2 de Antigravity: aprobada con reservas,** todas Bajas. H16 y H19 a
  H24, resueltos en su secuencia original. Contrastado por Claude Code leyendo el código, sin reproducir:
  - H25 (Alta, heredado): `toggle` lee los favoritos fuera de la transacción de `deleteRow`. Si entre las dos llega la respuesta
    que cambia el identificador, quitarlo se pierde. Ventana de milisegundos.
  - H26 (Alta, de esta corrección): borrar sin red una receta borra también los ingredientes, pasos o fotos que otra persona cambió
    después. Está documentado en `CONTINUAR.md`. Codex lo considera bloqueante; Antigravity, aceptable.
  - H27 (Media, heredado): al editar con red, Android no retira los ingredientes y pasos sustituidos hasta la siguiente
    descarga. Editar sin red antes de ella da un 409 propio, del que se recupera conservando la edición de la receta.
  - Antigravity (Baja), descartado: suponía que `FavoriteRecipeEntity.restore()` no sube la versión de un favorito activo, pero la
    sube siempre, igual que el servidor simulado de la prueba. Sí es cierto el comentario obsoleto en `SyncControllerTest` (el
    contenido ya no sube la versión de la receta).
  - Informes: [Codex](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/codex.md),
    [Antigravity](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/antigravity.md).
- **Riesgo aceptado por el usuario (2026-12-22): «Acepto el riesgo».** La tarea queda APROBADA. H26 queda como comportamiento
  normal; H25 y H27 pasan a una tarea aparte.
- **Siguiente paso:** con orden del usuario, subir `feat/lista-compra-main` y abrir la PR nueva; decidir entonces qué se hace con la
  PR #37, en borrador y en conflicto. Si cambia el código, la aceptación y las revisiones dejan de valer.
- **Para integrar:** PR hacia `main` con merge commit y la orden del usuario. **Fusionar despliega solo en producción** y
  aplica las migraciones V21 y V22. El APK se reparte justo después. Solo quien haya marcado productos de la compra sin red
  con la versión anterior debe abrirla con red y esperar a que sincronice antes de instalar; el resto instala directamente.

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
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC. Hay un Maven 3.9.11 en
  `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin`. La suite del backend necesita además `DB_TEST_*` y el
  túnel WireGuard activo.
