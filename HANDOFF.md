# Relevo operativo

**Tarea activa:** `feat-2026-12-31-borrar-lo-que-se-ve`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-31

## Retomar aquí

Rama `feat/borrados-y-formularios`, en el worktree `C:\tmp\w32`, desde `main` (`e0291bd`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 3.2 de la [hoja de ruta](docs/roadmap.md). Solo Android, sin migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `fix-2026-12-31-cocina-sigue-el-paso`, está en `main` (PR 64); su relevo completo, en `git show e0291bdd:HANDOFF.md`.

- **Borrar:** una receta, una foto, una valoración, un producto o una nota preguntan siempre antes. Al cancelar tras deslizar, la tarjeta vuelve a su sitio.
- **Buscar:** se abre lo que se pulsa, aunque un filtro lo oculte en su lista. Al abrir la búsqueda ya se puede escribir. Tapa el apartado, pero lo de debajo sigue montado (`Modifier.covered`): ni se ve, ni se toca, ni lo lee TalkBack, y al cerrarla está como estaba.
- **Formularios que esperan al servidor** (perfil y valoración): siguen abiertos hasta que responde, con «Enviando…» y los campos bloqueados, y, si falla, dicen por qué junto al botón (`Sending`, `FormProblem`). Despensa y notas dicen también ahí el motivo (H150, H152).
- **Lo escrito no se pierde:**
  - En un formulario a medias, tocar otro apartado, el perfil o la búsqueda pregunta igual que «Atrás» (H288). Mientras se guarda una receta no se sale. Lo lleva `LeaveFormOnBack`, que se apunta en `LocalUnfinished`.
  - En Compra, al mirar el Menú (R329). En un mensaje que se está editando, si se escribe más mientras se guarda (R336). En Perfil, si un chat tarda en abrirse (R337).
- **Compra sin permiso:** si se deja de administrar la familia, se cierran las preguntas de borrar y renombrar una lista, la ficha de un producto y los habituales (R349): el servidor lo rechazaría.
- **Invitar** ya no afirma que la persona esté en la familia, porque el servidor no lo dice a propósito. El error tampoco dice que no exista, y junto al correo se avisa de que hace falta tener cuenta.
- **R371, decidido así:** si otra persona quita todos los pasos de la receta que se está cocinando, quien cocina acaba con los que tenía; al salir del modo cocina ya no están. Quitárselos a medio cocinar sería peor, y no se distingue de una descarga a medias.
- **R372:** la prueba que recorre las recetas de hasta tres pasos dice ahora lo que cubre, y mezcla los tres textos (1.870.176 cambios, sin repetidos).
- **Tarea sucesora.** `feat-2026-12-31-borrados-y-formularios` agotó sus tres rondas, sobre `047776c` ([Codex](docs/operations/validation/feat-2026-12-31-borrados-y-formularios/codex.md) pide cambios por R384 y [Antigravity](docs/operations/validation/feat-2026-12-31-borrados-y-formularios/antigravity.md) aprueba con reservas). Claude Code decide corregir. Los informes de las rondas 1 y 2, en el historial de Git de esos archivos. En ella se corrigió:
  - **Ronda 1:** R373 a R378 y H295 a H302. Lo principal: la búsqueda tapa el apartado sin desmontarlo (R374), y los formularios se bloquean mientras se envían (R375).
  - **Ronda 2:** R379 y R380 (Altas), lo escrito al valorar se perdía si la valoración de antes llegaba tarde o al desplazar la receta: ahora va con la receta abierta (`RatingForm`, en `Preparation`). También R381, R382, R383 y H303.
- **Corregido en esta:**
  - **R384 (Alta):** con la pregunta de borrar la valoración abierta, si llegaba otra puesta desde otro dispositivo, se borraba esa. Ahora la pregunta se cierra si la valoración cambia.
  - **R385:** borrar la valoración espera la respuesta, como guardarla: si falla, dice por qué y lo que se estaba escribiendo sigue ahí.
  - **R386 y H304:** si el fallo del nombre o de la valoración llegaba detrás de la búsqueda, o lejos del formulario, y se salía sin volver, no se decía. Ahora, al salir con un fallo sin resolver, lo dice el aviso de siempre. Si ya se había visto junto al botón, se repite al salir, a propósito: no se ha guardado.
  - **R387:** «Editar» no se puede pulsar con el formulario abierto: borraba lo escrito. **H305:** ese aviso no sale si entretanto ha entrado otra persona (`teller`).
  - **Memoria de las pruebas:** la suite de Android acababa con 485 MB ocupados de 512, también antes de esta tarea. El límite pasa a 1 GB (`maxHeapSize`). Si vuelve a faltar, buscar dobles de MockK cuya respuesta guarde la prueba entera.
- **Ronda 1**, sobre `726d925`: [Codex](docs/operations/validation/feat-2026-12-31-borrar-lo-que-se-ve/codex.md) pide cambios (R388 y R389 impiden) y [Antigravity](docs/operations/validation/feat-2026-12-31-borrar-lo-que-se-ve/antigravity.md) aprueba con reservas. Corregido todo salvo lo que se dice:
  - **R388 (Alta, y H308):** mientras se borra mi valoración no se puede empezar otra, porque la respuesta cerraría la nueva. El estado y el fallo se ven aunque la lista ya haya llegado sin ella.
  - **R389 (Alta):** la pregunta de borrar una receta, una nota o un producto se cierra si entretanto otra persona lo cambia; en la receta cuentan también ingredientes y pasos. También en la lista de la compra y en un mensaje propio, que tenían lo mismo. Que el servidor confirme lo que ya se veía no la cierra (`seen`). Además, lo abierto se ve y se edita como está ahora, no como se abrió.
    Se compara en la pantalla, no en la base de datos: un cambio que llegue justo al tocar «Eliminar», antes de volver a dibujarse, se borraría. Es el mismo comportamiento que borrar sin red, aceptado por el usuario el 2026-12-22 (H26). Si otra persona ya lo ha borrado, la pregunta sigue: confirmar no hace nada.
  - **R390:** si la familia cambia sola con una invitación o una edición de miembro en camino, el diálogo se quita, pero el fallo se dice en el aviso de siempre. Tras cancelar no se repite.
  - **R391:** la prueba de la valoración obliga a redibujar, y cubre que cambie solo la versión.
  - **H306:** al borrar dice «Eliminando…». Que el fallo se repita al salir sigue así, a propósito (R386). **H307:** el lápiz del nombre no se puede pulsar con el nombre abierto.
  - Los errores a propósito eran 121 distintos, no 122: dos casos hacían el mismo cambio. Ya no se repite.
- **Ronda 2**, sobre `5d6c0a3`: [Codex](docs/operations/validation/feat-2026-12-31-borrar-lo-que-se-ve/codex.md) pide cambios (R392 impide) y [Antigravity](docs/operations/validation/feat-2026-12-31-borrar-lo-que-se-ve/antigravity.md) aprueba con reservas. Corregido todo salvo lo que se dice:
  - **R392 (Alta):** la pregunta de borrar una lista de la compra se cierra también si cambian sus productos, que se borran con ella. No sale hasta haberlos leído. No cuentan fechas, versión ni identificador, que cambian al confirmarse en el servidor.
  - **R393:** mientras se guarda una nota o un producto no se cambia nada ni se sale, y dice «Guardando…»; así el fallo siempre tiene dónde salir. Si ya había otro guardado en marcha, se contesta en vez de callar.
  - **R394 y H311:** el modo cocina enseña el título de ahora. **R395 y H310:** la prueba buscaba el nombre de otra receta.
  - **H309:** al cerrarse sola una pregunta por un cambio ajeno, se dice: «Ha cambiado mientras tanto. Revísalo antes de borrar.» No al cancelar, al cambiar de familia ni si lo preguntado ya no está.
  - **H311, las fotos:** no se cuentan, a propósito. Se descargan al abrir la receta y la pregunta se cerraría sin que nadie la hubiera cambiado; una prueba lo fija. A cambio, una foto añadida por otra persona mientras se pregunta se borra con la receta.
- **Validado sobre `2a19f8d`:** piloto oficial con 777 pruebas de Android, 0 fallos; 197 errores a propósito de 197 detectados; escaneo con salida 0.
- **Residuos:** lo escrito en la barra de añadir de la compra se pierde al cambiar de apartado, no al mirar el Menú ni al buscar. Tampoco preguntan el nombre que se está cambiando en Perfil ni, al salir de la receta, la valoración a medias: son campos dentro de la pantalla, no formularios aparte (anterior). Si otra persona cambia las raciones de la receta abierta, el selector sigue contando desde las de antes hasta volver a abrirla (anterior). Si Android cierra la aplicación en segundo plano se pierde lo que hubiera a medias (anterior).
- **Para mirar en el emulador antes de publicar** (de la tarea anterior): un tirón que empieza con la cabecera a la vista lleva la lista unas tres veces más lejos que sin cabecera.
- **Sin probar:** teléfono real, Android 15 o posterior, TalkBack y versión de publicación. El recorrido en el emulador (Android 13) es del 24-12, antes de unirlo con el 3.1 y de H288, R329, R336, R337, R349 y lo corregido en la revisión.
- **Ronda 3**, sobre `2a19f8d`: aprobada con reservas por [Codex](docs/operations/validation/feat-2026-12-31-borrar-lo-que-se-ve/codex.md) y por [Antigravity](docs/operations/validation/feat-2026-12-31-borrar-lo-que-se-ve/antigravity.md). Ningún bloqueante. Quedan, y pasan a la tarea siguiente:
  - **R396 (Media):** una foto que añade otra persona mientras se pregunta por borrar la receta se borra con ella. Hay que distinguir la primera descarga de fotos de un cambio posterior.
  - **R397 (Baja):** la pregunta de borrar una foto suelta sigue si su imagen cambia con el mismo identificador. Ningún cliente actual hace ese cambio.
  - **R398 y H312 (Bajas):** si otra persona borra la receta mientras se pregunta, el aviso dice que ha cambiado, no que ya no está. Tampoco se distingue una primera lectura tardía de los ingredientes. No borra nada indebido.
  - **R399 (Baja):** un producto creado sin conexión conserva su identificador al confirmarse: la explicación de por qué no se compara, y su prueba, dicen lo contrario.
- **Siguiente paso:** fusionar la PR con la CI en verde. No despliega nada. Después, el sprint 6: la compra desde el menú (`C:\tmp\w5a`, `prep/sprint-6`).
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
