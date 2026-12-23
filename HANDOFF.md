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
- **Rondas 1 y 2:** [Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/codex.md) pidió cambios en las dos; [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/antigravity.md), en la
  primera, y aprobó con reservas la segunda. La ronda 1 se corrigió en `f1d659a` y la 2, en `7a5b848`:
  - **R60, R61 y H60:** despensa y notas se crean y editan solo en Room y suben con versión base. Ya no hay una vía aparte que deshaga un
    borrado, ni duplicados al crear con la respuesta perdida. Lo que el servidor no admite no se guarda y se dice por qué.
  - **R62 y H61:** apuntar, enviar y olvidar lo rechazado ya no se corta a mitad.
  - **R63:** si se sabe la versión del favorito, la hora no cuenta.
  - **R64:** el resumen de una nota incluye su receta. Una nota pendiente de una receta borrada sube sin ella.
  - **R65:** la prueba del cierre reabre la base desde disco.
  - **Propio:** actualizar recetas o despensa ya no devuelve una versión anterior a la confirmada aquí.
- **Validado sobre `7a5b848`:** 355 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. Cuarenta y nueve
  errores introducidos a propósito, uno a uno, hacen fallar las pruebas; dos no lo hacían y se añadieron sus pruebas.
- **Probado en el emulador** (API 33) contra la base de pruebas, con ese código: dos toques en «Guardar» crean un solo artículo; editarlo dos
  veces y borrarlo perdiendo todas las respuestas acaba en borrado en los dos lados; una nota sin texto no se guarda, se dice y conserva lo
  escrito. Con el código de la ronda 1 y sin repetir: actualización de Room 4 a 5 con cambios sin subir, y favorito que otra persona vuelve a
  marcar.
- **Residuos:**
  - Si un envío no llegó y otra persona guarda justo lo mismo sobre la misma versión, pasa por propio: el servidor no dice quién lo hizo.
  - Si el favorito que el servidor recupera no se conocía aquí, se comparan la hora del móvil y la del servidor.
  - Cerrar la sesión o cambiar de familia sin red, o antes de que acabe la subida, sigue dejando atrás lo pendiente (sprint 6.2).
  - Si dos personas cambian lo mismo, gana la que llegó antes al servidor, ahora también en despensa y notas, y sin aviso (sprint 2.3).
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
- **Ronda 3:** Antigravity aprobó con reservas y Codex pidió cambios (R70, R71 y R72, altas), con las rondas agotadas. La tarea queda SUSTITUIDA por
  `fix-2026-12-23-cambios-perdidos-altas`, que los corrige con rondas nuevas y se apoya en la autorización del usuario del 2026-12-22 («te autorizo a realizar las
  correcciones que consideres mejor […] y el encargo de todas aquellas revisiones que consideres oportunas»). No se ha aceptado ningún riesgo.
- **Siguiente paso:** corregir R70 a R74, validar y enviar la ronda 1 de la sucesora.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.
