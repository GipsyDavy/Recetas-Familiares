# Relevo operativo

**Tarea activa:** `fix-2026-12-23-familia-formulario`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/familia-del-formulario`, en el worktree `C:\Users\GipsyDavy\MAVEN\recetas-lista-compra`, desde `main` (`9da301a`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.2b de la [hoja de ruta](docs/roadmap.md). Solo Android.

- **Anterior:** los sprints 2.1, 2.2 y 2.4 están en `main`. No se ha publicado ninguna versión de Android con ellos, y no debe publicarse sin este.
- **R113** (Alta, anterior al 2.2): una nota o un artículo nuevos se guardaban en la familia activa al guardar. Si cambiaba con el formulario abierto, lo
  escrito para una familia lo veía otra. Ahora la pantalla apunta al abrir el formulario la familia, la persona y la sesión (`formOwner`, que ya usaban las recetas) y
  el guardado lo comprueba dentro de la transacción. Si algo ha cambiado no se guarda, se dice y lo escrito sigue en pantalla. Una lista de la compra
  se crea con un toque, sin formulario: solo se comprueba que la sesión no cambie antes de escribirla.
- **R121** (Media, anterior): en la despensa, una cantidad o un umbral que no se entendían, como «1,5» con coma, borraban el que hubiera. Ahora la coma vale, y lo que no es
  un número, o es negativo, se explica junto al botón, con un aviso para cada campo, y no se guarda.
- **Pruebas que pidieron los revisores del 2.2:** R140 (otra persona quita la receta justo en la versión que esperaba una marca de aquí), R141 (el final ambiguo
  se recorre, y solo se deja de exigir de quién es la marca) y H140 (solo cuentan las marcas quitadas que siguen pendientes).
- **Ronda 1:** Codex pidió cambios sin hallar defectos que bloqueen: dos Bajas, ya corregidas (R150, el aviso del umbral; R151, la prueba de R140), y no buscó
  otras vías por las que algo pase de una familia a otra. Antigravity no llegó a revisar, por un error 404 del servicio. Su ronda 1 va con el código corregido.
- **Búsqueda de otras vías, hecha por Claude Code leyendo el código de Android, y completada por Antigravity:** los productos, ingredientes, pasos, fotos, menús, valoraciones y favoritos se
  crean sobre una lista o receta, y los mensajes privados, en una conversación, que han de ser de la familia activa, aquí o en el servidor. Queda el chat de la familia, que toma la familia al enviar: si
  cambia sola (`refreshFamiliesFromServer`), el chat abierto no se cierra. El servidor corta la conexión de quien deja la familia y sin ella
  no se envía, así que solo cabe en el instante entre las dos cosas (**C1**, Baja). Y quedan invitar, cambiar roles o datos de miembros, expulsar,
  abrir una conversación privada y la foto del grupo, que también toman la familia al enviar (**H151**, Media). Todo es anterior, y va al sprint 2.3c, antes de publicar Android.
- **Visto y no corregido:** los formularios de despensa y notas no se desplazan. En una pantalla baja, el botón de guardar puede quedar fuera. Para el sprint 3.2.
- **Validado sobre `c0de4b0`:** 413 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. Se introdujeron a propósito 22 errores, uno a uno, en lo que cambia y en la comparación de R140, y todos hacen fallar las pruebas; dos no se detectaban al principio y se añadió su prueba. Sin probar en el emulador ni en un móvil real.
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
  - Si dos personas cambian lo mismo, gana la que llegó antes al servidor, ahora también en despensa y notas, y sin aviso (sprint 2.3).
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
  - **R112** (Media): al cambiar un campo de un ingrediente se escriben también los demás, y se pierde lo que otra persona cambiara en ellos (sprint 2.3b).
- **Revisión:** aprobada con reservas por [Codex](docs/operations/validation/fix-2026-12-23-familia-formulario/codex.md) (ronda 2; R160 y R161, Bajas, pruebas que van con el 2.3b) y por
  [Antigravity](docs/operations/validation/fix-2026-12-23-familia-formulario/antigravity.md) (ronda 1; H150 a H153), sin bloqueantes. H150 y H152, sobre cómo
  se muestran los avisos, van al 3.2; H151, al 2.3c; H153 está corregido en la hoja de ruta.
- **Siguiente paso:** fusionar la PR con la CI en verde. Después, el sprint 2.3a, que despliega el servidor.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
