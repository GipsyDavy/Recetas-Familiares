# Relevo operativo

**Tarea activa:** `feat-2026-12-31-compra-desde-el-menu`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-31

## Retomar aquí

Rama `feat/lista-desde-el-menu`, en el worktree `C:\tmp\w5a`, desde `main` (`f8ecd1f`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 5 de la [hoja de ruta](docs/roadmap.md). Android y escritorio, sin servidor ni migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-31-borrar-lo-que-se-ve`, está en `main` (PR 65); su relevo completo, en `git show f8ecd1f8:HANDOFF.md`.

- **Qué hace:** en el menú, «Generar lista de la compra» junta los ingredientes de las recetas de la semana que se ve y abre la lista en Compra. Solo lo ve quien administra la familia. El servidor ya lo admitía.
- **No repite listas:** antes de pedirla se sube lo pendiente y se descarga todo. Si la semana ya tiene una, se elige entre abrirla y crear otra. Si queda algo por descargar, no se hace, porque podría haber ya una. En Android tampoco si queda algo por subir, por ejemplo tras un conflicto con otra persona: el servidor la haría sin ese cambio. Lo dice y se puede volver a pedir; si la semana ya tiene lista, se ofrece igual (R409). Lo que se descarga es siempre de la familia en la que se pidió, aunque se cambie mientras se espera (R401). En el escritorio se miran todas las páginas de listas; si otra persona las mueve al leerlas, se leen otra vez, hasta tres, y si no se consigue no se hace (R402). Tampoco se hace si la semana se ha quedado sin recetas (H319).
- **De quién es:** la petición va con la sesión de quien la pide (`asOneSession` en Android; en el escritorio, `api.as` con la cuenta que guarda `ShoppingListRepository.Scope`, también al crear una lista vacía). Si entra otra persona a medias, falla sin salir en su nombre (R400). En el escritorio, las demás escrituras de la compra (renombrar, marcar, añadir) siguen usando la cuenta de cada momento: eso es del 6.2.
- **No interrumpe:** si al acabar se está en otra lista, en un formulario, eligiendo un plato, buscando, en un chat, en otro apartado o mirando otra semana, no se abre ni se pregunta nada: se avisa de que está en Compra. También si se sale del menú y se vuelve (R403, H314). En el escritorio, irse a otro apartado no deja la lista sin hacer (H313, R406), y se dice en la barra de abajo, también si falla; cuenta como haberse ido desde que se pulsa, no al acabar el fundido (R404). Al cambiar de familia o de sesión no se abre ni se dice nada. Si aún no se había pedido, no se hace; salvo en Android al cambiar solo de familia, que se termina en la primera (H324).
- **Planificar** recuerda si se estaba en Menú o en Compra; planificar una comida desde la pizarra de hoy abre siempre el menú.
- **Escritorio, además:** abrir una nota desde la búsqueda con otra a medio escribir fallaba si las animaciones estaban puestas (H260), y `DESIGN.md` queda al día (H261).
- **Reservas de la tarea anterior:**
  - **R396:** la pregunta de borrar una receta se cierra también si otra persona añade una foto. Las que trae la primera descarga, al abrir la receta, no cuentan; las que llegan después, sí. Que quiten una foto no la cierra.
  - **R397:** la de borrar una foto se cierra si cambia su imagen.
  - **R398 y H312:** si otra persona ya ha borrado la receta, no se dice que ha cambiado, tampoco si antes llega que ya no tiene pasos (R407); y no se pregunta hasta haber leído sus ingredientes y sus pasos.
  - **R399:** en los productos de una lista cuenta también el identificador: el servidor lo conserva.
- **Pequeños, de la ronda 1:** los botones de la pregunta no se parten con la letra grande (H316); el botón se suelta aunque haya otro aviso a la vista (R405); los fallos no hablan de guardar ni culpan a la conexión si la hay (H318); fechas y pruebas (H321). Los errores a propósito van con todo lo necesario para repetirlos, y solo cuenta el que caza una comprobación (R408).
- **Validado sobre `800114a`:** piloto oficial con Android 821 pruebas y escritorio 349 (1 omitida), sin fallos. Escaneo sin hallazgos bloqueantes. Los dos errores a propósito de R409, detectados. Lectura de seguridad del cambio: no toca identidad ni permisos. De la ronda 2, sobre 752b2ff y sin repetir, porque el escritorio no cambia: 650 comprobaciones generales y 95 de la compra con ventana real, y 108 errores a propósito de 108. Sin probar en teléfono real, con TalkBack, en Android 15 o posterior, la versión que se publica, el instalador ni el servidor de producción.
- **Reservas de Antigravity, ronda 2, para el 6.2:** en el escritorio, leer el menú de la semana también con la cuenta y la familia de quien pidió la lista (H322); que un aviso no se pierda detrás de un diálogo ni se quede fijo en la barra de abajo (H323). La captura del diálogo en modo oscuro no lo era (H325).
- **Reservas de Codex, ronda 2, para el 6.2:** un aviso de la lista ya encolado puede verse tras cambiar de familia (R410); si sale a la vez el diálogo de cambios descartados, se puede abrir Compra o preguntar por detrás (R411); en el escritorio, con un solo carácter escrito en el buscador todavía se abre (R412). Dos límites de la evidencia, clasificar los errores de una prueba y los arneses que faltaban, se corrigen en el paquete de la ronda 3 (R413).
- **Residuos:** dos dispositivos que la piden a la vez hacen dos listas: evitarlo del todo es cosa del servidor. En el escritorio, si se deja de administrar la familia con la pregunta delante, «Crear otra» se ve aún y el servidor la rechaza con su explicación (H320). si la descarga de fotos no acaba, porque la red es lenta, una foto añadida entretanto no se distingue de una de antes. Los de la tarea anterior que no se nombran arriba siguen igual.
- **Sin probar:** teléfono real, Android 15 o posterior, TalkBack, versión de publicación, instalador del escritorio y servidor de producción. El recorrido en el emulador (Android 13) contra el servidor local es del 24-12, anterior a los últimos arreglos.
- **Ronda 3**, sobre `800114a`: [Codex](docs/operations/validation/feat-2026-12-31-compra-desde-el-menu/codex.md), aprobada con reservas; [Antigravity](docs/operations/validation/feat-2026-12-31-compra-desde-el-menu/antigravity.md), aprobada con reservas. Ningún bloqueante. Las reservas pasan al 6.2:
  - **R414 (Media, Codex):** en Android, si entre mirar si la semana ya tiene lista y mirar si queda algo por subir otra sincronización recupera una lista que se iba a borrar, se puede hacer una segunda. Leer las dos cosas de una vez.
  - **R415 (Media, Codex):** si se pide la lista mientras aún se está guardando un plato añadido o quitado del menú, puede salir sin ese cambio. En Android y en el escritorio.
  - **R416 (Baja, Codex):** la prueba de la recuperación no comprueba que la lista recién hecha llegue al teléfono.
  - Siguen R410, R411, R412, H322 y H323, explicadas arriba. H325: falta mirar el diálogo del escritorio en modo oscuro.
- **Siguiente paso:** fusionar la PR con la CI en verde. No despliega nada. Después, el sprint 7: la reconexión (`C:\tmp\w61a`, `prep/reconexion-android-3`).
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2027-01-01.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
