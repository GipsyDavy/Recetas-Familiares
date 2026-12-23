# Relevo operativo

**Tarea activa:** `fix-2026-12-23-vaciar-y-cerrar-chat`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/familia-de-miembros-y-chat`, en el worktree `C:\tmp\w23c`, desde `main` (`af379d1`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.3c de la [hoja de ruta](docs/roadmap.md) y sustituye a `fix-2026-12-23-familia-miembros-chat`. Solo Android: fusionarlo no despliega nada.

- **Anterior:** los sprints 2.1, 2.2, 2.2b, 2.3a, 2.3b y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos.
- **Miembros y foto (H151):** cambiar el rol, editar, quitar o invitar a alguien, y cambiar la foto, van a la familia que se veía al pedirlo, no a la que esté
  activa cuando sale la petición. La familia de la foto y la pestaña abierta se guardan por si el sistema cierra la
  aplicación mientras se elige. Ese recorrido completo, con el selector de Android, no está probado.
- **Chats (C1):** el chat familiar y cada conversación privada recuerdan su familia desde que se abren hasta que se cierran. Una respuesta que llega tarde no
  aparece en el chat de otra familia, en otra conversación ni en la sesión de otra persona.
- **Si la familia cambia sola** (la persona ya no está en la que veía), se entra en la que queda igual que al elegirla: se cierran los chats y los diálogos sobre
  gente de la anterior, se cargan los datos de la nueva y un mensaje lo dice en la pantalla principal.
- **Validado sobre `fc01fb5`:** 500 pruebas de Android, 0 fallos; escaneo sin bloqueantes y APK de depuración. 4 errores metidos a propósito en lo corregido, todos detectados. Sin probar en el emulador, en un móvil real ni en compilación release. **Antes, sobre `aa38007`:** 498 pruebas de Android, 0 fallos; escaneo sin bloqueantes y APK de depuración. 28 errores metidos a propósito en lo corregido, todos detectados. Los de rondas anteriores no se han repetido. Sin probar en el emulador, en un móvil real ni en compilación release.
- **Residuos**, para el sprint 6.2:
  - Si la persona se queda sin ninguna familia con un chat abierto, el chat no se cierra solo (H205.1). Es anterior a esta tarea.
  - El fallo al cargar la bandeja avisa aunque ya se haya cerrado (R222), y el aviso de cambio de familia se repite si se abre un chat antes de que se quite (H209).
  - El nombre o la foto del perfil que se guardan justo antes de cerrar sesión pueden quedar puestos a la cuenta siguiente. Es anterior, está en `UserRepository` y no toca
    los chats ni la familia.
  - Un mensaje que ya venía de camino al vaciar el chat, o que otra persona edita después, vuelve a verse. También es anterior.
- **Ronda 1 sobre `f5101ba`:** Codex (R210 a R216) y Antigravity (H200 a H205) piden cambios. Corregido:
  - **R212:** cada vez que se abre un chat cuenta como una apertura distinta. Lo que se pidió en la anterior no se toma por lo de la nueva.
  - **R210 y H202:** lo que aún manda una conexión cerrada no cambia nada. Los avisos de las conexiones se tratan en el hilo principal.
  - **R211 y H205.2:** una respuesta que llega tras cerrar sesión, o ya con otra cuenta, se descarta. Al terminar la sesión se cierran los chats.
  - **R213, R214, H201 y H204:** con el chat cerrado no se abre el menú de compartir, no avisa un fallo de carga y no queda nada cargando. La conversación
    privada se vacía al cerrarla.
  - **R216 y H200:** el aviso de que la familia ha cambiado espera a la pantalla principal. **R215 y H203:** al volver se sigue en la misma pestaña.
- **Ronda 2 sobre `237802e`:** Codex pide cambios (R217 a R222) y Antigravity aprueba con reservas (H206 a H209). Corregido:
  - **R217 y H207:** la bandeja, abrir una conversación, los chats y las novedades recuerdan también la persona. Otra de la misma familia que entre en ese teléfono no recibe
    lo que pidió la anterior.
  - **R218 y H208:** al vaciar un chat, lo que se hubiera pedido antes (historial, mensajes anteriores y consulta de respaldo) deja de valer, y se vuelve a cargar.
  - **R219 y H206:** una conexión cerrada ya no mete mensajes en el chat reabierto, y ningún mensaje vuelve a una versión anterior (`syncVersion`).
  - **R220:** cada sesión cuenta como distinta, aunque entre otra vez la misma persona. **R221:** el aviso de versión nueva cede el sitio al de cambio de familia y vuelve después.
- **Ronda 3 sobre `aa38007`:** Antigravity aprueba (H210) y Codex pide cambios (R223 y R224). Agotadas las rondas, Claude Code decide corregir en esta tarea, con la autorización de abajo,
  y no acepta ningún riesgo:
  - **R223 y H210:** al vaciar el chat familiar y cerrarlo antes de que respondiera el servidor, lo borrado volvía a verse al reabrirlo. Ahora se vacía al cerrarlo, como el privado. A cambio, al
    reabrirlo se espera a que cargue.
  - **R224:** la prueba del vaciado comprueba los dos órdenes de llegada de las respuestas.
- **Revisión:** aprobada con reservas en la ronda 1 por [Codex](docs/operations/validation/fix-2026-12-23-vaciar-y-cerrar-chat/codex.md) (R225 y R226, Bajas) y aprobada por [Antigravity](docs/operations/validation/fix-2026-12-23-vaciar-y-cerrar-chat/antigravity.md) (H211, Baja), sin bloqueantes. El destino
  de cada reserva está en la hoja de ruta.
- **Siguiente paso:** fusionar la PR con la CI en verde. No despliega nada. Después, el sprint 4.2.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
