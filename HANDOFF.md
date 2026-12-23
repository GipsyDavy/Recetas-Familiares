# Relevo operativo

**Tarea activa:** `fix-2026-12-23-cambios-perdidos-altas`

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
- **Qué corrige esta, en `02c28a5`:**
  - **R70:** lo creado aquí sube con versión base 0. Si ya había llegado y su respuesta se perdió, choca en vez de pisar lo que otra persona
    cambió después. Los favoritos siguen sin versión base: marcar dos veces es lo mismo.
  - **R71:** una nota de una receta borrada sube sin ella, pero aquí no se separa hasta que el servidor confirma el borrado.
  - **R72:** si se sabe la versión que daría alguna de las veces que se marcó una receta, la hora no cuenta para ninguna.
  - **R73 y H72:** al guardar despensa, notas o compra, lo que no se tocó en el formulario conserva lo que haya ahora. Sin cambios no se sube nada.
  - **R74 y H71:** los espacios de los extremos se tratan igual que en el servidor, al guardar y en el resumen de lo enviado.
- **Validado sobre `02c28a5`:** 372 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. Treinta y ocho errores
  introducidos a propósito en lo que cambia esta tarea, uno a uno, hacen fallar las pruebas; otro más no cambia nada observable. Los 49 de la
  anterior no se han repetido.
- **Probado en el emulador:** API 33, contra el servidor y la base de pruebas, con este código. Un artículo creado con la respuesta perdida y cambiado
  después por otra persona: el servidor contesta 409 y queda lo de la otra persona en los dos lados. El mismo caso sin que nadie más lo toque, editado
  después en el móvil: queda la edición en los dos lados.
- **Residuos:**
  - Si un envío no llegó y otra persona guarda justo lo mismo sobre la misma versión, pasa por propio: el servidor no dice quién lo hizo.
  - Si el favorito que el servidor recupera no se conocía aquí, se comparan la hora del móvil y la del servidor.
  - Algo creado en la 1.5.0 cuya respuesta se perdió y que se vuelve a tocar antes de actualizar: si otra persona también lo cambió, gana el servidor.
  - Cerrar la sesión o cambiar de familia sin red, o antes de que acabe la subida, sigue dejando atrás lo pendiente (sprint 6.2).
  - Si dos personas cambian lo mismo, gana la que llegó antes al servidor, ahora también en despensa y notas, y sin aviso (sprint 2.3).
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
- **Ronda 1 sobre `02c28a5`:** Codex (R80 a R84) y Antigravity (H80 a H83) piden cambios.
  - **R80 y H80:** quitar un favorito cuya alta perdió la respuesta puede quitar el que otra persona volvió a marcar.
  - **R81:** si el servidor rechaza el borrado de una receta, se pierde lo que se había editado en sus ingredientes y pasos.
  - **H81 y R84:** un alta de la compra cuya respuesta se perdió y que nadie ha tocado vuelve a subir, y puede descartar lo de otra persona.
- **Siguiente paso:** corregir los tres y, a la vez, R82, R83, H82 y las notas de H83. Después, la ronda 2.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.
