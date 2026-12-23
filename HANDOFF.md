# Relevo operativo

**Tarea activa:** `fix-2026-12-23-avisos-y-orden`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/avisos-y-orden`, en el worktree `C:\Users\GipsyDavy\MAVEN\recetas-ws-expulsion`, desde `main` (`742a6c2`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.3a de la [hoja de ruta](docs/roadmap.md). Servidor, Android y escritorio. **Fusionarlo despliega el servidor.**

- **Anterior:** los sprints 2.1, 2.2, 2.2b y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos.
- **Lo propio no es novedad:** el aviso en vivo lleva también quién hizo el cambio (`actorUserId`), y su propia aplicación lo ignora. Las versiones ya
  instaladas no leen ese campo y siguen como hasta ahora. Una aplicación nueva con un servidor anterior, también.
- **R43 y H42** (Media y Baja): mirar una sección la da por vista hasta el último cambio ya guardado, no hasta la hora actual. Así, lo que otra persona esté guardando
  en ese momento sigue saliendo como novedad. La hora de la actividad siempre avanza, aunque el reloj del servidor retroceda.
- **R44** (Baja): dos dispositivos de la misma persona ya no pueden hacer retroceder lo visto.
- **R31** (Alta): los pasos, ingredientes, productos y fotos que comparten posición se ordenan además por su identificador, igual en el servidor y en Android. También al
  pedirlos por páginas. El escritorio enseña el orden que le da el servidor. No se renumeran las posiciones: dos personas que añaden un paso a la vez lo siguen viendo en la misma posición.
- **Pruebas que pidieron los revisores del 2.4:** la subida de una persona y el cambio directo de otra a la vez (R45), y los borrados y el fallo del aviso en vivo (H44).
- **Sin migración de la base** y sin cambios en Room. Para volver atrás basta desplegar la versión anterior.
- **Validado sobre `6160e48`:** 301 pruebas del servidor, 178 del escritorio (1 omitida) y 415 de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. Con los fallos introducidos a propósito fallan las pruebas en los 19 casos probados (9 en Android, 2 en el escritorio y 8 en el servidor); se probaron antes de unir la rama con la PR #48. Sin probar en el emulador ni en un móvil real.
- **Residuos de los avisos:** si, mientras se guarda un cambio propio, la misma persona mira esa sección en otro dispositivo, el cambio le puede salir como
  novedad (**R170**, Media). Una hora de visita adelantada que dejara el servidor anterior puede tapar novedades hasta que el reloj la pase (**R171**, Baja).
- **Residuos conocidos de la sincronización** (sprint 2.2, ya en `main`):
  - Si un envío no llegó y otra persona guarda justo lo mismo sobre la misma versión, pasa por propio: el servidor no dice quién lo hizo.
  - Si el favorito que el servidor recupera no se conocía aquí, se comparan la hora del móvil y la del servidor.
  - Si dos personas marcan por primera vez la misma receta entre la descarga previa y la subida, se pierde la respuesta y la otra la quita, puede
    volver a quedar marcada.
  - Si una marca de aquí no llegó, se quitó, y otra persona marca la receta después, se quita también la suya: el servidor queda igual que si la de aquí
    hubiera llegado. Hay que volver a marcarla.
  - Si se quita y se vuelve a marcar sin red, el envío no llega y otra persona quita la receta entretanto, el reintento la vuelve a marcar.
  - Si una marca se queda por el camino, aquí se quita, y el servidor recibe esa retirada antes que la marca, la receta queda marcada.
  - Lo mismo, y anterior a esta tarea, con una receta, un artículo o una nota creados y borrados enseguida: si el alta llega al servidor después que el
    borrado, reaparecen (**R142**, Media, sin sprint).
  - Si se confirma la retirada de un favorito y la conexión se corta justo antes de la descarga siguiente, una marca anterior que no llegó puede quitar la
    que ponga después otra persona (**H141**, Baja).
  - Si la sincronización trae el favorito de otra persona en el instante en que se toca el corazón, se quita en vez de marcarse.
  - **R92** (anterior): una lista que llega tarde puede volver a llenar Room tras cerrar la sesión (sprint 6.2).
  - La 1.5.0 no apunta lo que envía. Si allí se perdió la respuesta de una edición, o de un alta enviada más de una vez, lo que se cambie después sobre
    esa misma fila pierde contra lo que ya había llegado, aunque nadie más la tocara.
  - Cerrar la sesión o cambiar de familia sin red, o antes de que acabe la subida, sigue dejando atrás lo pendiente (sprint 6.2).
  - Si dos personas cambian lo mismo, gana la que llegó antes al servidor, ahora también en despensa y notas, y sin aviso (sprint 2.3b).
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
  - **R112** (Media): al cambiar un campo de un ingrediente se escriben también los demás, y se pierde lo que otra persona cambiara en ellos (sprint 2.3b).
- **Revisión:** aprobada con reservas en la ronda 1 por [Codex](docs/operations/validation/fix-2026-12-23-avisos-y-orden/codex.md) (R170 a R175) y por
  [Antigravity](docs/operations/validation/fix-2026-12-23-avisos-y-orden/antigravity.md) (H160 a H162), sin bloqueantes. El destino de cada reserva está en la
  hoja de ruta. H162 está corregido.
- **Siguiente paso:** fusionar la PR con la CI en verde y comprobar `/api/v1/health`, porque despliega el servidor. Después, el sprint 2.3b.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
