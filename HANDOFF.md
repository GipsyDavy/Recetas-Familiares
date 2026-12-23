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
- **Cómo:** marcar, quitar y borrar se guardan siempre primero en Room y los sube la sincronización. Antes de subir se apunta un resumen
  SHA-256 de cada cambio enviado (tabla `sent_changes`, versión 5 de Room): si la respuesta se pierde, la descarga siguiente reconoce que lo
  que trae el servidor salió de aquí y conserva lo editado después. El contenido de una receta borrada se retira con ella.
- **Validado sobre `1762825`:** 331 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. Veintidós errores
  introducidos a propósito, uno a uno, hacen fallar las pruebas.
- **Probado en el emulador** (API 33) contra la base de pruebas: al actualizar desde la rama anterior (Room 4 a 5), dos cambios sin subir de la compra siguen
  y suben. Marcar una receta y borrar otra sin red, con la respuesta de la subida perdida, llega una sola vez y nada borrado reaparece. Si se
  quita un favorito, se pierde la respuesta y otra persona lo vuelve a marcar, queda marcado.
- **Residuos:** al reconocer un favorito quitado se compara la hora del móvil con la del servidor. Crear despensa o notas con red y la respuesta
  perdida sigue pudiendo duplicarlas, y una fila no válida bloquea la subida de todo (anteriores, sin sprint). Si dos personas cambian lo
  mismo, gana una sin aviso (2.3). No probado en un móvil real ni al actualizar desde la 1.5.0 instalada.
- **Ronda 1 sobre `1762825`:** [Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/codex.md) y [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/antigravity.md) piden cambios.
  Seis impiden aprobar:
  - **R50:** tras un rechazo del servidor (409 o 400), el mismo cambio hecho por otra persona pasaba por propio y se pisaba.
  - **R51 (H52):** lo mismo con una versión posterior del servidor que vuelve a tener el contenido enviado.
  - **R52 (H51):** editar despensa o notas con red, perder la respuesta y borrarlo después lo hace reaparecer.
  - **R53:** un favorito quitado antes de que su subida llegue al servidor, con la respuesta perdida, se queda marcado.
  - **H50:** marcar favoritos y borrar esperaban diez segundos a subir; al cerrar la sesión antes se perdían.
  - **R54 (H53):** las secuencias de favoritos probadas eran 648, no las 3.888 que se declararon.
  - Para después: R55, coste de retirar el contenido de muchas recetas borradas a la vez.
- **Siguiente paso:** corregir, validar y ronda 2.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.
