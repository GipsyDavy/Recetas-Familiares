# Relevo operativo

**Tarea activa:** `fix-2026-12-23-avisos-sin-tope`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/aviso-cambios-descartados`, en el worktree `C:\tmp\w23b`, desde `main` (`889fca9`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.3b de la [hoja de ruta](docs/roadmap.md). Solo Android: fusionarlo no despliega nada.

- **Anterior:** los sprints 2.1, 2.2, 2.2b, 2.3a y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos.
- **Aviso de cambios descartados:** si dos personas cambian lo mismo, sigue ganando la que llegó antes al servidor, pero ahora la otra lo sabe. En cuanto se
  sabe, un diálogo dice, sobre la pantalla que haya, qué receta, artículo de la despensa, nota, lista o producto no se guardó, o no se borró. «Entendido» lo olvida; «Más tarde»
  lo quita de en medio y vuelve a salir cuando la aplicación se cierra del todo y se abre otra vez. Los que llegan mientras se lee salen después.
  Si las dos hicieron lo mismo, o borraron lo mismo, no hay aviso, y tampoco si se había quitado algo de una receta o lista que otra persona borra. Un ingrediente o un paso se cuenta como un cambio de su receta. Los favoritos no avisan.
- **Dónde se guarda:** en la tabla nueva `discarded_changes` (Room 6, migración 5 a 6 que solo la crea), porque suele saberse con la aplicación cerrada. Cada aviso es de
  una familia y lleva el nombre de lo que cambió, no el contenido que se perdió: hay que volver a escribirlo.
- **R112** (Media): cambiar un dato de un ingrediente o de un paso solo escribe ese dato. La cantidad y su unidad van juntas.
- **R33** (Baja): sin código. Si el servidor rechaza el borrado de una receta, la receta vuelve con lo que la persona había editado en ella, que es lo que se decidió en el
  2.2: perderlo sería peor que volver a subirlo.
- **R160 y R161:** las pruebas que pidió Codex en el 2.2b.
- **Validado sobre `b7b187f`:** 459 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. Con los fallos introducidos a propósito fallan las pruebas en los 75 casos probados: 59 antes de la ronda 2, 10 al corregirla y 6 en esta tarea. Siete de ellos (tres, tres y uno) solo después de ampliar las pruebas. Sin probar en el emulador ni en un móvil real.
- **Ronda 1:** Codex pide cambios por cuatro bloqueantes: el diálogo podía enseñar un instante avisos de la familia anterior (**R180**, Alta), «Entendido» podía olvidar uno
  que aún no se había pintado (**R181**, Alta) u otro posterior de lo mismo (**R182**, Alta), y el resultado dependía de cómo repartiera el servidor la descarga en
  páginas (**R183**, Media). Antigravity aprueba con reservas (H170 a H174). Corregidos los cuatro y, de paso, R184, R186, H170, H171, H172 y casi todo H173.
- **Ronda 2:** Codex pide cambios por dos caminos que abrió la corrección anterior: lo que se cambiara mientras llegaba la página siguiente podía perderse sin aviso si su
  receta o su lista acababa de volver (**R190**, Alta), y el borrado posterior de una lista podía llevarse avisos de otra descarga aún sin leer (**R191**, Alta).
  Antigravity aprueba con reservas (H180 a H182). Corregidos los dos y, de paso, R194 y H181, que es el mismo caso que R191 en las recetas.
- **Ronda 3:** Codex da por resueltos los anteriores y pide cambios por uno nuevo, que entró al corregir la ronda 1: al borrar otra persona una lista por la que han pasado
  muchos productos, la consulta de sus avisos supera el tope de SQLite (999 hasta Android 11), la descarga falla y vuelve a fallar siempre (**R195**, Alta). «Entendido» tenía
  el mismo tope. Además, el aviso de un producto se perdía si se borraba aquí la lista mientras llegaba su borrado (**R196**, Media). Antigravity aprueba con reservas,
  sin hallazgos nuevos.
- **Decisión tras la ronda 3** (Claude Code, con la autorización de abajo): R195 es raro, pero quien lo sufriera se quedaría sin sincronizar y sin salida, así que no se
  acepta el riesgo. Se corrige, con R196, en esta tarea, que sustituye a
  `fix-2026-12-23-cambios-descartados` con rondas nuevas.
- **Corrección de R195 y R196:** los avisos de los productos de una lista se buscan por la lista, sin pasar un parámetro por producto; los avisos se olvidan por tramos de 999
  en una sola transacción; y el de un producto solo se quita cuando se pone el de su lista. Se prueba con 33 000 filas, porque el SQLite de las pruebas admite 32 766.
- **Residuos de estos avisos:**
  - Al quitar el primer ingrediente o paso, los siguientes cambian de número: si otra persona borra la receta, se avisa sin que se haya perdido nada (**R192**, Media).
  - «Más tarde» no sobrevive al giro de la pantalla, que arregla el sprint 3.1, y dura mientras la aplicación siga en memoria. El diálogo no dice cuántos avisos hay
    (**R193** y **H180**, Baja).
  - Un cambio hecho con la 1.4 o anterior y nunca subido no tiene versión de partida y puede perder sin aviso (**R185**, Media).
  - Si algo creado aquí llegó sin que se supiera, otra persona borró su lista o su receta, y el borrado llega en una página anterior, se avisa sin que se haya perdido nada.
  - Si la descarga se corta entre dos páginas, un producto o ingrediente puede avisarse aparte de su lista o su receta.
  - El aviso de un producto no dice en qué lista estaba (**H173**, Baja).
- **Residuos de los avisos del 2.3a:** si, mientras se guarda un cambio propio, la misma persona mira esa sección en otro dispositivo, el cambio le puede salir como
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
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada.
  - Publicada con Room 6, volver atrás exige una versión posterior.
- **Revisión:** aprobada con reservas en la ronda 1 por [Codex](docs/operations/validation/fix-2026-12-23-avisos-sin-tope/codex.md) (R200 y R201, Bajas) y por
  [Antigravity](docs/operations/validation/fix-2026-12-23-avisos-sin-tope/antigravity.md) (sin hallazgos nuevos), sin bloqueantes. El destino de cada reserva está en la hoja de ruta.
- **Siguiente paso:** fusionar la PR con la CI en verde. No despliega nada. Después, el sprint 2.3c.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
