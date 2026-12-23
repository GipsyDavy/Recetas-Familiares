# Relevo operativo

**Tarea activa:** `fix-2026-12-23-favoritos-remarcados`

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
- **Tareas anteriores:** `fix-2026-12-23-cambios-perdidos-sync` ([Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/codex.md),
  [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/antigravity.md)),
  `fix-2026-12-23-cambios-perdidos-altas` ([Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-altas/codex.md),
  [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-altas/antigravity.md)) y
  `fix-2026-12-23-favoritos-cruzados` ([Codex](docs/operations/validation/fix-2026-12-23-favoritos-cruzados/codex.md),
  [Antigravity](docs/operations/validation/fix-2026-12-23-favoritos-cruzados/antigravity.md)) agotaron sus tres
  rondas. En la última de cada una, Antigravity aprobó con reservas y Codex pidió cambios. Sus correcciones siguen en la rama. No se ha aceptado ningún riesgo.
- **Qué corrige esta**, por orden del usuario del 2026-12-23 («Sí, corrige y envía», a corregir R130 en una tarea nueva, con pruebas más largas, y
  enviarla a revisión si todo sale bien):
  - **R130** (Alta): se quita y se vuelve a marcar un favorito y el envío no llega; se repite, llega y se pierde la respuesta. Las dos marcas esperaban la
    misma versión, la última se daba por hecha antes de que el favorito llegara a Room, y la app lo quitaba en el servidor. **H130** (Baja) es la misma causa
    con un solo envío: el corazón aparecía quitado hasta la sincronización siguiente. Ahora `settledMarks` solo actúa si el favorito del servidor está
    quitado; si está marcado, decide `marksSatisfiedBy` cuando ese favorito entra en Room.
  - **R131** (Media): la prueba de todos los órdenes se quedaba en tres pasos. Añade otro recorrido de cuatro, con quitar y volver a marcar como un solo
    paso, y comprueba la pantalla después de cada uno. Sin el arreglo falla en dos de los cinco puntos de partida.
  - Antes de validar se recorrieron una vez, en una copia, las secuencias de hasta seis pasos con esos nueve tipos de paso: ningún fallo al final. Las de siete no se acabaron.
- **Anteriores a esta tarea, sin corregir:**
  - **R113** (Alta): una nota o un artículo nuevos se guardan en la familia activa al guardar, no en la que lo estaba al abrir el formulario. Las recetas ya
    lo comprueban (`newRecipeOwner`). Necesita su propia tarea H, después del 2.2 y antes de publicar la próxima versión de Android.
  - **R112** (Media): al cambiar un campo de un ingrediente se escriben también los demás, y se pierde lo que otra persona cambiara en ellos. Propuesto para el 2.3.
  - **R121** (Media): en la despensa, un número que no se entiende, como «1,5» con coma, borra el que hubiera sin avisar. Va con R113.
- **Validado sobre `101de8a`:** 403 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. De 33 errores introducidos a propósito, uno a uno, en la lógica de los favoritos y en la descarga previa, 29 hacen fallar las pruebas. De los otros cuatro, uno sí puede notarse: Codex encontró el caso (R140), el código actual lo resuelve bien y le falta su prueba. En los otros tres no se ha encontrado diferencia.
- **Probado en el emulador:** API 33, contra el servidor y la base de pruebas, con el código de la ronda 1 (`02c28a5`). Un artículo creado con la respuesta perdida y cambiado
  después por otra persona: el servidor contesta 409 y queda lo de la otra persona en los dos lados. El mismo caso sin que nadie más lo toque, editado
  después en el móvil: queda la edición en los dos lados.
- **Residuos:**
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
  - Si dos personas cambian lo mismo, gana la que llegó antes al servidor, ahora también en despensa y notas, y sin aviso (sprint 2.3).
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
- **Revisión:** ronda 1 aprobada con reservas por [Codex](docs/operations/validation/fix-2026-12-23-favoritos-remarcados/codex.md) (R140 a R142) y
  [Antigravity](docs/operations/validation/fix-2026-12-23-favoritos-remarcados/antigravity.md) (H140 y H141), sin bloqueantes. Las pruebas que piden R140,
  R141 y H140 van en la tarea siguiente.
- **Siguiente paso:** abrir la PR y fusionar con la CI en verde. Después, el 2.2b, ya empezado en la rama `fix/familia-del-formulario`.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
