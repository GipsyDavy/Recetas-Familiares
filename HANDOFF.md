# Relevo operativo

**Tarea activa:** `fix-2026-12-23-familia-miembros-chat`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/familia-de-miembros-y-chat`, en el worktree `C:\tmp\w23c`, desde `main` (`af379d1`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.3c de la [hoja de ruta](docs/roadmap.md). Solo Android: fusionarlo no despliega nada.

- **Anterior:** los sprints 2.1, 2.2, 2.2b, 2.3a, 2.3b y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos.
- **Miembros y foto (H151):** cambiar el rol, editar, quitar o invitar a alguien, y cambiar la foto, van a la familia que se veía al pedirlo, no a la que esté
  activa cuando sale la petición. La foto recuerda la familia aunque el sistema cierre la aplicación mientras se elige.
- **Chats (C1):** el chat familiar y cada conversación privada recuerdan su familia desde que se abren hasta que se cierran. Una respuesta que llega tarde no
  aparece en el chat de otra familia, en otra conversación ni en un chat ya cerrado.
- **Si la familia cambia sola** (la persona ya no está en la que veía), se entra en la que queda igual que al elegirla: se cierran los chats y los diálogos sobre
  gente de la anterior, se cargan los datos de la nueva y un mensaje lo dice.
- **Validado sobre `f5101ba`:** 474 pruebas de Android, 0 fallos, 0 omitidas. APK de depuración correcto y escaneo sin bloqueantes. 40 errores metidos a propósito,
  todos detectados. Sin probar en el emulador, en un móvil real ni en compilación release.
- **Residuos:** los formularios de recetas, despensa y notas ya llevaban su familia desde el 2.2b.
- **Siguiente paso:** ronda 1 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
