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
  [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-sync/antigravity.md)) y `fix-2026-12-23-cambios-perdidos-altas` ([Codex](docs/operations/validation/fix-2026-12-23-cambios-perdidos-altas/codex.md),
  [Antigravity](docs/operations/validation/fix-2026-12-23-cambios-perdidos-altas/antigravity.md)) agotaron sus tres rondas. En la última de cada una, Antigravity aprobó con reservas y
  Codex pidió cambios. Sus correcciones siguen en la rama. No se ha aceptado ningún riesgo.
- **Qué corrige esta**, por orden del usuario del 2026-12-23 («Sí, corrígelos», a corregir los tres casos en una tarea nueva y enviarla a revisión
  si la validación sale bien):
  - **R100 y H100:** si al descargar la receta ya está marcada en el servidor, la marca de aquí se da por hecha y no sube. Repetirla con la respuesta
    perdida volvía a marcar lo que otra persona había quitado después.
  - **R101 y H101:** la descarga previa se decide con el lote que se va a subir, leído en una transacción, y después se vuelve a leer. Una marca hecha
    entre la comprobación y la lectura podía perderse si el envío no llegaba.
  - **H102:** una nota pendiente se compara con su receta y, si no coincide, sin ella. No sube otra vez si se rechaza el borrado de su receta.
- **Validado sobre `1b40d08`:** 395 pruebas de Android, 0 fallos, y APK de depuración; escaneo del sprint sin bloqueantes. De 32 errores introducidos a propósito, uno a uno, en la lógica de los favoritos y en la descarga previa, 28 hacen fallar las pruebas; los otros cuatro no cambian nada observable.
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
  - Si la sincronización trae el favorito de otra persona en el instante en que se toca el corazón, se quita en vez de marcarse.
  - **R92** (anterior): una lista que llega tarde puede volver a llenar Room tras cerrar la sesión (sprint 6.2). **H91**: dos textos de la hoja de ruta, al cerrar.
  - La 1.5.0 no apunta lo que envía. Si allí se perdió la respuesta de una edición, o de un alta enviada más de una vez, lo que se cambie después sobre
    esa misma fila pierde contra lo que ya había llegado, aunque nadie más la tocara.
  - Cerrar la sesión o cambiar de familia sin red, o antes de que acabe la subida, sigue dejando atrás lo pendiente (sprint 6.2).
  - Si dos personas cambian lo mismo, gana la que llegó antes al servidor, ahora también en despensa y notas, y sin aviso (sprint 2.3).
  - R55 y R66, el coste de las consultas con mucho pendiente, quedan sin sprint.
  - No probado en un móvil real ni al actualizar desde la 1.5.0 instalada. Publicada con Room 5, volver atrás exige una versión posterior.
- **Ronda 1, sobre `57f2e1c`:** Codex (R110 a R113) pide cambios. Antigravity (H110) aprueba con reservas. R100, R101 y H100 a H102, resueltos.
  - **R110 y H110** (Alta y Baja): quitar y volver a marcar mientras la primera marca está subiendo deja la nueva pendiente aunque la respuesta diga que ya
    está marcada. Si la descarga siguiente falla y otra persona la quita, el reintento la vuelve a marcar. Es el único que impide aprobar.
    **Corregido:** al recibir la respuesta de una subida, si la receta está marcada en el servidor manda ese favorito y la marca pendiente se da por hecha,
    aunque aquí se quitara antes de volver a marcarla.
  - **R111** (Media): la prueba de R101 solo toca el corazón dentro de la sincronización en los dos primeros momentos; en los otros cuatro, después de acabar.
    **Corregido:** comprueba que cada toque cae dentro, en dos momentos sin otra marca pendiente y en cuatro con ella.
  - **R112** (Media, anterior, sin corregir): al cambiar un campo de un ingrediente se escriben también los demás, y se pierde lo que otra persona cambiara en ellos.
  - **R113** (Alta, anterior, sin corregir): una nota o un artículo nuevos se guardan en la familia activa al guardar, no en la que lo estaba al abrir el
    formulario. Las recetas ya lo comprueban (`newRecipeOwner`). Necesita su propia tarea H.
- **Ronda 2, sobre `a57d069`:** Codex (R120 y R121) pide cambios. Antigravity aprueba, sin hallazgos nuevos. R110, H110 y R111, resueltos.
  - **R120** (Alta, introducido por la corrección de R110): si se corta la conexión mientras el servidor procesa la retirada de un favorito y se vuelve a
    marcar, la descarga previa aún lo trae marcado, la marca nueva se da por hecha y el favorito queda quitado al acabar aquella petición. Impide aprobar.
    **Corregido:** al descargar se decide otra vez después de fusionar, como en `57f2e1c`: un favorito quitado aquí sin confirmar no cuenta como marcado, y
    suben la retirada y la marca.
  - **R121** (Media, anterior, sin corregir): en la despensa, un número que no se entiende, como «1,5» con coma, borra el que hubiera sin avisar.
- **Ronda 3, sobre `1b40d08`:** Codex (R130 y R131) pide cambios. Antigravity (H130) aprueba con reservas. R120, resuelto. Rondas agotadas; no se ha
  aceptado ningún riesgo.
  - **R130** (Alta; anterior a la ronda 2, que lo tapaba en parte): se quita y se vuelve a marcar un favorito y el envío no llega; se repite, llega y se
    pierde la respuesta. Las dos marcas esperaban la misma versión, así que la última se da por hecha antes de tiempo y la app quita el favorito en el
    servidor. Reproducido con una prueba en una copia de la rama.
  - **H130** (Baja): la misma causa con un solo envío. El corazón aparece quitado hasta la sincronización siguiente. El servidor no cambia.
  - **R131** (Media): la prueba de todos los órdenes no llega a R130, que necesita seis pasos. Uno de los cuatro errores a propósito dados por no
    observables, >= por > en settledMarks, sí se nota ahí.
  - **Arreglo probado en la copia, sin aplicar aquí:** que settledMarks solo actúe si el favorito del servidor está quitado. Con él pasan 396 pruebas,
    incluida la de R130.
- **Decisión del usuario del 2026-12-23:** «Sí, corrige y envía», en respuesta a corregir R130 en una tarea nueva, con pruebas más largas, y, si sale bien,
  enviarla a Codex y Antigravity. Esta tarea sustituye a `fix-2026-12-23-favoritos-cruzados`, con rondas nuevas.
- **Siguiente paso:** corregir R130, H130 y R131, validar y pedir la ronda 1.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando avisó de que había vuelto. Ese día autorizó
  validar la corrección anterior y enviar su ronda 3, y después corregir, validar y enviar las tres rondas de esta. Subir, fusionar, desplegar, firmar y aceptar riesgos necesitan su permiso.
