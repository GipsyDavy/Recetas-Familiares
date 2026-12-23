# Relevo operativo

**Tarea activa:** `fix-2026-12-23-favoritos-cruzados`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/cambios-perdidos-sync`, en el worktree `C:/tmp/w22`, desde `main` (`aea0fb2`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.2 de la [hoja de ruta](docs/roadmap.md). Solo Android.

- **Anterior:** los sprints 2.1 y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos.
- **Fallos:** quitar un favorito mientras se sincroniza podía no servir (H25); en Room quedaba activo contenido que el servidor ya había
  sustituido (H27) o de recetas borradas, que salía en las sugerencias de la compra (R35, H37); y si una subida llegaba pero su respuesta
  no, lo editado después se perdía (R6, H34).
- **Cómo:** marcar, quitar, crear, editar y borrar se guardan siempre primero en Room y se suben enseguida. Antes de subir se apunta en
  `sent_changes` (versión 5 de Room) un resumen SHA-256 de cada cambio y la versión que le dará el servidor. Si la respuesta se pierde, la
  descarga siguiente reconoce por las dos cosas que salió de aquí y conserva lo editado después. Si el servidor lo rechaza, se olvida. El
  contenido de una receta borrada se retira con ella.
- **Tarea anterior:** `fix-2026-12-23-cambios-perdidos-sync` agotó sus tres rondas. En la última, [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/antigravity.md) aprobó con
  reservas y [Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/codex.md) pidió cambios. La sustituye esta, con rondas nuevas, y se apoya en la autorización del
  usuario del 2026-12-22 («te autorizo a realizar las correcciones que consideres mejor […] y el encargo de todas aquellas revisiones que
  consideres oportunas»). No se ha aceptado ningún riesgo.
- **Qué corrige esta:**
  - **R70:** lo creado aquí sube con versión base 0. Si ya había llegado y su respuesta se perdió, choca en vez de pisar lo que otra persona
    cambió después.
  - **R71:** una nota de una receta borrada sube sin ella, pero aquí no se separa hasta que el servidor confirma el borrado.
  - **R72:** si se sabe la versión que daría alguna de las veces que se marcó una receta, la hora no cuenta para ninguna.
  - **R73 y H72:** al guardar despensa, notas o compra, lo que no se tocó en el formulario conserva lo que haya ahora. Sin cambios no se sube nada.
  - **R74 y H71:** los espacios de los extremos se tratan igual que en el servidor, al guardar y en el resumen de lo enviado.
- **Ronda 1, sobre `02c28a5`:** [Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-altas/codex.md) (R80 a R84) y [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-altas/antigravity.md) (H80 a H83) piden cambios. Corregido:
  - **R80 y H80:** los favoritos creados aquí también suben con versión base 0. Quitar uno cuya respuesta se perdió ya no quita el que otra persona
    volvió a marcar después.
  - **R81:** si el servidor rechaza el borrado de una receta, los ingredientes y pasos que se habían editado en ella se conservan y suben.
  - **R84 y H81:** un alta cuya respuesta se perdió y que nadie ha tocado se da por subida, también en la compra. Antes subía otra vez y podía hacer
    que se descartara lo que otra persona hubiera tachado sin red.
  - **R82 y H83:** los espacios que el formulario quita y el servidor conserva no cuentan como un cambio. Las notas se separan de su receta borrada
    antes de compararlas con el servidor, así no se suben otra vez.
  - **R83 y H82:** guardar el nombre de una lista sin cambiarlo no sube nada. Precisados los residuos de abajo.
- **Validado sobre `5d2a277`:** 393 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. De los 65 errores
  introducidos a propósito en lo que cambia esta tarea, uno a uno, 63 hacen fallar las pruebas; los otros dos no cambian nada observable. Los 49 de la
  tarea anterior no se han repetido.
- **Probado en el emulador:** API 33, contra el servidor y la base de pruebas, con el código de la ronda 1 (`02c28a5`). Un artículo creado con la respuesta perdida y cambiado
  después por otra persona: el servidor contesta 409 y queda lo de la otra persona en los dos lados. El mismo caso sin que nadie más lo toque, editado
  después en el móvil: queda la edición en los dos lados.
- **Residuos:**
  - Si un envío no llegó y otra persona guarda justo lo mismo sobre la misma versión, pasa por propio: el servidor no dice quién lo hizo.
  - Si el favorito que el servidor recupera no se conocía aquí, se comparan la hora del móvil y la del servidor.
  - Si dos personas marcan por primera vez la misma receta entre la descarga previa y la subida, se pierde la respuesta y la otra la quita, puede
    volver a quedar marcada.
  - La 1.5.0 no apunta lo que envía. Si allí se perdió la respuesta de una edición, o de un alta enviada más de una vez, lo que se cambie después sobre
    esa misma fila pierde contra lo que ya había llegado, aunque nadie más la tocara.
  - Cerrar la sesión o cambiar de familia sin red, o antes de que acabe la subida, sigue dejando atrás lo pendiente (sprint 6.2).
  - Si dos personas cambian lo mismo, gana la que llegó antes al servidor, ahora también en despensa y notas, y sin aviso (sprint 2.3).
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
- **Ronda 2, sobre `f2431e4`:** Codex (R90 a R92) pide cambios. Antigravity (H90 y H91) aprueba con reservas. Corregido:
  - **R90 y H90:** una marca cuya respuesta se perdió no se repite si el favorito del servidor ya tiene la versión que ella dejaba o una posterior.
    Para saberlo, antes de subir una marca nueva se descarga. Repetirla recuperaba el favorito que otra persona había quitado después.
  - **R91:** una nota ya subida se compara como se envió, sin su receta en borrado, y no sube otra vez aunque llegue en una página anterior a la de
    ese borrado.
  - **R92** es anterior a esta tarea: una lista que llega tarde puede volver a llenar Room tras cerrar la sesión (sprint 6.2). **H91**, dos textos de
    la hoja de ruta, se corrige al cerrar.
- **Ronda 3, sobre `5d2a277`:** Codex (R100 y R101) pide cambios. Antigravity (H100 a H102) aprueba con reservas. Los dos describen los mismos casos de
  favoritos y difieren en la gravedad: Alta y Baja. Rondas agotadas; no se ha aceptado ningún riesgo.
  - **R100 y H100:** si la descarga previa ya trae el favorito activo, la marca de aquí se envía sin apuntar su versión. Si se pierde la respuesta y otra
    persona lo quita, el reintento lo vuelve a marcar.
  - **R101 y H101:** una marca hecha entre la comprobación previa y la lectura del lote sube sin descargar antes. Si no llega, puede descartarse.
  - **H102:** si el borrado de una receta se rechaza en la misma página que una nota ya subida, la nota sube otra vez sin cambios.
- **Decisión del usuario del 2026-12-23:** «Sí, corrígelos», en respuesta a corregir los tres casos en una tarea nueva y, si la validación sale bien,
  enviarla a Codex y Antigravity. Esta tarea sustituye a `fix-2026-12-23-cambios-perdidos-altas`, con rondas nuevas.
- **Siguiente paso:** corregir R100, R101 y H102, validar y pedir la ronda 1.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando avisó de que había vuelto. Ese día autorizó
  validar esta corrección y enviar la ronda 3. Subir, fusionar, desplegar, firmar y aceptar riesgos necesitan su permiso.
