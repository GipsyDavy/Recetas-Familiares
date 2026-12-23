# Relevo operativo

**Tarea activa:** `fix-2026-12-23-cambios-perdidos-sync`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/cambios-perdidos-sync`, en el worktree `C:/tmp/w22`, desde `main` (`aea0fb2`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.2 de la [hoja de ruta](docs/roadmap.md). Solo Android.

- **Anterior:** los sprints 2.1 y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos.
- **Fallos:** quitar un favorito mientras se sincroniza podía no servir (H25); en Room quedaba activo contenido que el servidor ya había
  sustituido (H27) o de recetas borradas, que salía en las sugerencias de la compra (R35, H37); y si una subida llegaba pero su respuesta
  no, lo editado después se perdía (R6, H34).
- **Cómo:** marcar, quitar y borrar se guardan siempre primero en Room y se suben enseguida. Antes de subir se apunta en `sent_changes` (versión 5
  de Room) un resumen SHA-256 de cada cambio y la versión que le dará el servidor. Si la respuesta se pierde, la descarga siguiente reconoce
  por las dos cosas que salió de aquí y conserva lo editado después. Si el servidor lo rechaza, se olvida. El contenido de una receta borrada
  se retira con ella.
- **Ronda 1 sobre `1762825`:** [Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/codex.md) y [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/antigravity.md) pidieron cambios.
  Corregido en `f1d659a`:
  - **R50, R51 y H52:** un cambio de otra persona ya no pasa por propio tras un rechazo ni en una versión posterior.
  - **R52 y H51:** editar despensa o notas con red y sin respuesta también se apunta: borrarlo después no lo hace reaparecer.
  - **R53:** un favorito quitado antes de que su subida llegue al servidor se quita también allí.
  - **H50:** marcar favoritos y borrar suben enseguida, y si no hay permiso se explica.
  - **R54 y H53:** se prueban 1.029 secuencias de favoritos, con la nueva de R53. Las 3.888 declaradas eran 648.
- **Validado sobre `f1d659a`:** 339 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. Treinta y cuatro
  errores introducidos a propósito, uno a uno, hacen fallar las pruebas. Pasan también, una sola vez y fuera de la suite, las 7.203
  secuencias de cuatro pasos.
- **Probado en el emulador** (API 33) contra la base de pruebas, con el código de la ronda 1 y sin repetir después: al actualizar desde la rama
  anterior (Room 4 a 5), dos cambios sin subir de la compra siguen y suben. Marcar una receta y borrar otra sin red, con la respuesta perdida,
  llega una sola vez y nada borrado reaparece. Si se quita un favorito, se pierde la respuesta y otra persona lo vuelve a marcar, queda marcado.
- **Residuos:**
  - Si un envío no llegó y otra persona guarda justo lo mismo sobre la misma versión, pasa por propio: el servidor no dice quién lo hizo.
  - Si el favorito que el servidor recupera no se conocía aquí, se comparan la hora del móvil y la del servidor.
  - Cerrar la sesión o cambiar de familia sin red, o antes de que acabe la subida, sigue dejando atrás lo pendiente (sprint 6.2).
  - Crear despensa o notas con red y sin respuesta puede duplicarlas, y una fila no válida bloquea la subida de todo (anteriores, sin sprint).
  - Si dos personas cambian lo mismo, gana una sin aviso (sprint 2.3). R55, el coste de retirar muchas recetas borradas a la vez, queda sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
- **Ronda 2 sobre `f1d659a`:** Codex pidió cambios (R60 a R64) y Antigravity aprobó con reservas (H60 y H61, los mismos casos que R60 y R62).
  - **R60, R61 y H60:** editar despensa o notas con red va por una vía aparte, sin versión. Dos respuestas perdidas, o una que llega tarde,
    deshacen un borrado posterior.
  - **R62 y H61:** si se cancela mientras el servidor rechaza una subida, queda apuntada como enviada.
  - **R63:** un móvil con la hora adelantada puede quitar el favorito que otra persona volvió a marcar.
  - **R64:** no se distingue si otra persona cambió la receta de una nota.
- **Siguiente paso:** corregir los cinco y pasar la ronda 3, la última. R65 se corrige a la vez; R66 (costes) se aplaza.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.
