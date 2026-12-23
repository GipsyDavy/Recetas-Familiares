# Relevo operativo

**Tarea activa:** `fix-2026-12-23-familia-miembros-chat`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/familia-de-miembros-y-chat`, en el worktree `C:\tmp\w23c`, desde `main` (`af379d1`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.3c de la [hoja de ruta](docs/roadmap.md). Solo Android: fusionarlo no despliega nada.

- **Anterior:** los sprints 2.1, 2.2, 2.2b, 2.3a, 2.3b y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos.
- **Miembros y foto (H151):** cambiar el rol, editar, quitar o invitar a alguien, y cambiar la foto, van a la familia que se veía al pedirlo, no a la que esté
  activa cuando sale la petición. La familia de la foto y la pestaña abierta se guardan por si el sistema cierra la
  aplicación mientras se elige. Ese recorrido completo, con el selector de Android, no está probado.
- **Chats (C1):** el chat familiar y cada conversación privada recuerdan su familia desde que se abren hasta que se cierran. Una respuesta que llega tarde no
  aparece en el chat de otra familia, en otra conversación ni en un chat ya cerrado.
- **Si la familia cambia sola** (la persona ya no está en la que veía), se entra en la que queda igual que al elegirla: se cierran los chats y los diálogos sobre
  gente de la anterior, se cargan los datos de la nueva y un mensaje lo dice en la pantalla principal.
- **Validado sobre `237802e`:** 490 pruebas de Android, 0 fallos, 0 omitidas. APK de depuración correcto y escaneo sin bloqueantes. 31 errores metidos a propósito en
  lo corregido, todos detectados. Los 40 de la ronda 1 no se han repetido. Sin probar en el emulador, en un móvil real ni en compilación release.
- **Residuos:** si la persona se queda sin ninguna familia con un chat abierto, el chat no se cierra solo (H205.1, sprint 6.2). Es anterior a esta tarea.
- **Ronda 1 sobre `f5101ba`:** Codex (R210 a R216) y Antigravity (H200 a H205) piden cambios. Corregido:
  - **R212:** cada vez que se abre un chat cuenta como una apertura distinta. Lo que se pidió en la anterior no se toma por lo de la nueva.
  - **R210 y H202:** lo que aún manda una conexión cerrada no cambia nada. Los avisos de las conexiones se tratan en el hilo principal.
  - **R211 y H205.2:** una respuesta que llega tras cerrar sesión, o ya con otra cuenta, se descarta. Al terminar la sesión se cierran los chats.
  - **R213, R214, H201 y H204:** con el chat cerrado no se abre el menú de compartir, no avisa un fallo de carga y no queda nada cargando. La conversación
    privada se vacía al cerrarla.
  - **R216 y H200:** el aviso de que la familia ha cambiado espera a la pantalla principal. **R215 y H203:** al volver se sigue en la misma pestaña.
- **Ronda 2 sobre `237802e`:** Codex pide cambios (R217 a R222) y Antigravity aprueba con reservas (H206 a H209). Bloquean:
  - **R217 y H207:** con dos personas de la misma familia en el mismo teléfono, la bandeja que pidió la primera aparece a la segunda.
  - **R218 y H208:** si se vacía un chat y se reabre, el historial pedido antes de vaciar puede devolver los mensajes.
  - **R219 y H206:** un mensaje atrasado de una conexión cerrada, o de una versión anterior, puede deshacer una edición o un borrado.
- **Siguiente paso:** corregir los tres y, a la vez, R220 y R221. Después, la ronda 3, que es la última.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
