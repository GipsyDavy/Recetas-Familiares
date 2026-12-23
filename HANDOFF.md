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
- **Siguiente paso:** validar, evidencia y ronda 1 de Codex y Antigravity.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.
