# Relevo operativo

**Tarea activa:** `feat-2026-12-26-pizarra-android-sesion`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-26

## Retomar aquí

Rama `feat/pizarra-android-pantallas`, en el worktree `C:\tmp\w7`, desde `main` (`53ca3d3`). Empezar por
[AGENTS.md §1](AGENTS.md). Son el 8.0b, del 8.1 al 9.3 y el perfil de Android en la [hoja de ruta](docs/roadmap.md). Solo Android: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-25-menu-escritorio-completo`, está en `main` (PR 62); su relevo completo, en `git show 53ca3d3:HANDOFF.md`.

- **Apartados:** Recetas, Planificar, Despensa, Familia y Perfil (`MainSections.kt`). Antes eran seis: Lista y Menú pasan a Planificar, y Notas a Familia. Miembros sigue en Perfil, a diferencia del escritorio. «Salir de la aplicación» se quita: Android ya la cierra. «Buscar en todo» está en los cinco.
- **Recetas:** el recetario con fichas y etiquetas (`RecipeBook*.kt`), el detalle con tachado, raciones y «+ Lista» (`RecipeDetailScreen.kt`, `RecipeKitchen.kt`) y el modo cocina en pizarra. «+ Lista» apunta en la última lista sin terminar y no repite lo que ya está. Solo la ve quien administra la familia, y va con la familia de la receta y la cuenta que tocó: si cambia alguna mientras espera, no se apunta ni se dice nada. El permiso se vuelve a mirar dentro de la transacción, y la lista nueva y su producto se guardan juntos o no se guardan.
- **Menú, despensa, compra, notas y perfil:** pizarra o papel como en la maqueta. Las piezas propias están en `PizarraPieces.kt`; lo escrito en una pizarra parece tiza.
- **Chats:** el familiar y el privado comparten `ChatSheet.kt`. Cada uno conserva su conexión y su carga en el `ViewModel`.
- **Avisos (la misma regla que en el escritorio):** el aviso de un privado no dice de qué familia es la conversación. Se comprueba con la lista de esta familia; mientras se pregunta no cuenta, y si no se ha podido saber, sí. La respuesta
  de las novedades no borra lo que llega después de pedirla ni devuelve lo que ya se ha abierto; si ya se ha aplicado otra posterior, no hace nada. Al servidor solo se le dice que algo se ha visto si se abre con el aviso a la vista; si la novedad se sabe después, el aviso se enciende y se apaga al volver a entrar. Una lista de conversaciones pedida antes no pisa a otra posterior.
- **Al cambiar de familia:** la receta, el modo cocina, la nota, el producto, la hoja del menú y las preguntas de borrar o renombrar se cierran. Lo que se está escribiendo en un formulario se conserva, porque guarda la familia en la que se empezó.
- **Validado sobre `67db824`:** suite oficial de Android, 633 pruebas y 0 fallos; 116 de 116 errores a propósito detectados; Semgrep y TruffleHog sin bloqueantes. Sin probar en un teléfono.
- **Lo que no cubre:** «atrás» y girar en los formularios (3.1), generar la lista de la compra desde el menú (5) y la nota media en el listado, que la da el servidor receta a receta.
- **Ronda 1, corregido:** R314 a R318 y H262 a H269. No se ha seguido: quitar el toque de oro de los dibujos de tiza (H268), porque está en la maqueta y en el escritorio; se ha corregido `DESIGN.md`.
  De H270 están las valoraciones de otra receta y abrir desde el menú con el filtro de la despensa puesto.
- **Ronda 2, corregido:** R319 (los avisos de «+ Lista» van por `familyMessage` y se retiran al cambiar de familia), R320 (la receta compara con `household`, que dice de qué familia es), R321 (permiso y transacción), R322 (no se confirma dos veces que se ha visto), R323, H271 y H272.
  Al probar H271 salió algo más: desde Android 14 la letra grande no crece en proporción, y el reloj de cocinar encogía. Ahora mide siempre lo mismo. H273 no se da: `targetSdk` es 36.
- **Aplazado:** que «Con lo que hay en casa» no tenga en cuenta tildes ni descarte lo caducado (H270, anterior a esta tarea), y los equivalentes de R311 en miembros, presencia, estadísticas y ranking.
- **Al 6.2:** R295 y R296, del escritorio.
- **Al sprint 5, que toca el escritorio** (de la ronda 1 de la tarea anterior; ninguna pierde datos guardados ni los cruza entre familias):
  - **R311 (Media):** en Notas y Despensa, una respuesta antigua que llega después de otra más nueva la sustituye, y en Notas puede cerrar la nota abierta. Hay que numerar las consultas, como ya hace Recetas.
  - **R312 (Media):** la novedad se da por vista aunque falle la carga de la lista. Hay que devolver el aviso si la primera carga falla.
  - **R313 (Baja):** falta un recorrido que escriba en la búsqueda y pulse la fila.
  - **H260 y H261 (Bajas):** ya corregidas en `prep/compra-escritorio` (`c3f2420`, `C:\tmp\w5`).
- **Por qué hay una tarea sucesora.** La anterior, `feat-2026-12-25-pizarra-android`, agotó las tres rondas de Codex sobre `e7d2e40` ([Codex](docs/operations/validation/feat-2026-12-25-pizarra-android/codex.md) pide cambios,
  [Antigravity](docs/operations/validation/feat-2026-12-25-pizarra-android/antigravity.md) aprueba con reservas). Claude Code decide corregir y repetir las dos revisiones desde la 1. Lo corregido aquí:
  - **R324 (Alta) y H274, el mismo fallo:** al apuntar un ingrediente sin ninguna lista abierta, la lista nueva volvía a preguntar cuál era la familia activa; si cambiaba en ese instante, acababa en la otra. Ahora todo va a la familia de la receta, y si algo cambia mientras se escribe, se deshace.
  - **R325 (Alta):** abrir un apartado sin aviso a la vista hacía que una respuesta antigua se lo confirmara después al servidor, y tapaba lo publicado entretanto. Se ha quitado esa confirmación tardía. A cambio, el aviso de algo ya leído puede volver a encenderse una vez.
  - **R326 (Media, anterior a la tarea):** al cambiar de apartado se cierra la búsqueda, que lo tapaba.
  - **H275 y H276 (Bajas):** el desayuno y la merienda aprovechan el ancho, y los botones del reloj caben con la letra al doble y el teléfono girado.
- **Ronda 1 de la primera sucesora** (`feat-2026-12-26-pizarra-android`) sobre `5a5f8a6` ([Codex](docs/operations/validation/feat-2026-12-26-pizarra-android/codex.md) pide cambios, [Antigravity](docs/operations/validation/feat-2026-12-26-pizarra-android/antigravity.md) aprueba con reservas). Corregido:
  - **R327 (Alta):** al cambiar de familia, las listas seguían siendo un instante las de la anterior, y la pizarra de hoy dejaba abrir una receta suya. Ahora cada pantalla enseña solo lo de la familia abierta (`collectOf`), y la receta no se despide con animación.
  - **R328 (Media):** el formulario de notas se desplaza; con la letra grande no se llegaba a «Guardar».
  - **H277 y H278 (Bajas):** la pizarra de hoy se lee entera con la letra al doble, y borrar en un chat no vibra si la vibración está desactivada (esto último, sin prueba propia).
- **Al 3.2 (formularios):** R329 (Media). Pasar de Compra a Menú y volver borra el producto que se estaba escribiendo y cierra la lista abierta.
- **Ronda 2** sobre `70443cc` ([Codex](docs/operations/validation/feat-2026-12-26-pizarra-android/codex.md) pide cambios, [Antigravity](docs/operations/validation/feat-2026-12-26-pizarra-android/antigravity.md) aprueba). Cierran R327, R328, H277 y H278. Corregido:
  - **R330 (Alta, anterior a la tarea):** al pedir dos chats privados seguidos, la respuesta tardía del primero cambiaba de conversación con una pregunta de borrar o un borrador a medias, que se aplicaban a la otra persona. Ahora solo abre la última petición, cada conversación tiene su propia pantalla y enviar, mandar una foto y vaciar dicen a cuál se refieren. Si mientras tanto se ha ido a otro apartado, el chat no se abre encima.
  - **R331 (Media, anterior):** guardar tarde un mensaje cerraba la edición de otro.
  - **R332 (Media):** con menos raciones, una cantidad muy pequeña se apuntaba como cero; ahora va con el mínimo que guarda el servidor (0,001).
  - **R333 y R334 (Bajas):** se puede volver a 100 raciones, y «Cocinar» sale también si la receta solo tiene ingredientes.
  - De las pruebas: la del privado que se aclara tarde cambia ahora de familia de verdad.
- **Límite de las pruebas:** a 411 dp, Robolectric no termina de colocar un diálogo con un campo de texto (tampoco uno de Material sin código nuestro). Editar un mensaje se prueba con la pantalla por defecto.
- **Segunda tarea sucesora.** `feat-2026-12-26-pizarra-android` agotó también sus tres rondas, sobre `7bd4a32` ([Codex](docs/operations/validation/feat-2026-12-26-pizarra-android/codex.md) cierra R330 a R334 y pide cambios por R335,
  [Antigravity](docs/operations/validation/feat-2026-12-26-pizarra-android/antigravity.md) aprueba con reservas). Claude Code decide corregir: en R335 algo de una persona podía salir a nombre de otra. Los informes de las rondas 1 y 2, en el historial de Git de esos archivos. Corregido:
  - **R335 (Alta, anterior a la tarea):** una foto tarda en prepararse; si entretanto salía una persona y entraba otra de la misma familia, se enviaba con la cuenta de la segunda. Ahora cada petición lleva apuntada la sesión en la que se preparó (`SessionCallFactory`) y, si esa sesión ha terminado, no sale (`AuthInterceptor`).
    Vale para las fotos de los dos chats, de una receta, del perfil y del grupo, y para la sincronización, que hace varias peticiones seguidas. A quien entra después tampoco se le dice que ha fallado. Al renovar el token se renueva, o se cierra, solo la sesión que lo pidió.
    Es la parte del 6.2 que hacía falta, adelantada (`0906561`); allí siguen el borrado de los datos, los accesos simultáneos y el cierre en el servidor.
  - **Con ella vienen dos cambios más:** quedarse sin red justo al renovar ya no cierra la sesión, y al elegir otro servidor se cierra la sesión antes de cambiar la dirección.
  - **H279 (Baja):** en una receta sin pasos, el modo cocina ya no dice cómo cambiar de paso.
- **Al 3.2, junto a R329:** R336 (Media, anterior), lo que se añade a un mensaje después de pulsar «Guardar» se pierde al llegar la respuesta; y R337 (Media, anterior), un chat privado que tarda en abrirse cierra un formulario abierto en Perfil.
- **Ronda 1 de esta tarea** sobre `6b45a32` ([Codex](docs/operations/validation/feat-2026-12-26-pizarra-android-sesion/codex.md) y [Antigravity](docs/operations/validation/feat-2026-12-26-pizarra-android-sesion/antigravity.md) piden cambios). Corregido:
  - **R338 (Alta) y H281, el mismo fallo:** las fotos de perfil y de grupo fijaban la sesión después de pasar a otro hilo, y si tardaba en empezar podía ser ya la de otra persona. Ahora la fija el `ViewModel` al tocar, como en las otras tres, y solo ahí.
  - **R339 (Alta):** al cambiar de servidor se anula el acceso que estuviera a medias. Si la sesión termina mientras se pregunta por la familia, no se ha entrado. Un segundo toque en «Entrar» anula el primero (completado en la ronda 2).
  - **H280 (Alta, introducido en `6b45a32`):** al cambiar de servidor con la sesión abierta, cerrarla avisaba en el acto a la pantalla y ya no se vaciaba el teléfono. Se mira antes de cerrarla.
  - **R341 (Media, anterior):** la foto de una receta va a su familia aunque se cambie mientras se prepara, y si no sale no se da por añadida.
  - **R342 (Media):** la prueba de las cinco fotos espera a que termine el trabajo, no un segundo, y cambia de persona también antes de que empiece. Las del acceso y la del vaciado usan la sesión y la red de verdad.
- **Al 6.2:** R340 (Media, anterior), guardar en el teléfono una imagen del chat puede pedirla con la cuenta de quien entre después; y H282 (Baja, anterior), el nombre del perfil que llega tarde, que ya estaba apuntado.
- **Ronda 2** sobre `02a04be` ([Codex](docs/operations/validation/feat-2026-12-26-pizarra-android-sesion/codex.md) pide cambios, [Antigravity](docs/operations/validation/feat-2026-12-26-pizarra-android-sesion/antigravity.md) aprueba con reservas). Cierran R338, R339, R342, H280 y H281. Corregido, los dos en el arreglo de R339:
  - **R343 (Alta):** si la consulta de la familia ya había fallado al tocar «Entrar» otra vez, el primer acceso no notaba que estaba anulado y entraba. Ahora lo comprueba antes de entrar, y uno anulado tampoco dice sus errores.
  - **R344 (Alta):** con tres intentos seguidos, el tercero podía empezar mientras el primero seguía vaciando el teléfono. Ahora van de uno en uno (`oneLogin`), incluido el vaciado.
- **Al 6.2, también:** R345 (Media, anterior), la respuesta de una foto de receta que llega tras cerrar sesión se escribe en el teléfono ya vaciado; y R346 (Media, anterior), «Foto añadida» o «Imagen del grupo actualizada» pueden salir al ver ya otra familia.
- **Ronda 3** sobre `67db824`: aprobada con reservas por [Codex](docs/operations/validation/feat-2026-12-26-pizarra-android-sesion/codex.md) y por [Antigravity](docs/operations/validation/feat-2026-12-26-pizarra-android-sesion/antigravity.md). Ningún bloqueante; cierran R343 y R344. Los dos informes de las rondas 1 y 2, en el historial de Git de esos archivos. Quedan, y pasan a `docs/roadmap.md` con la tarea siguiente:
  - **Al 3.1 (la siguiente), y siempre antes de publicar Android:** R348 (Media), con el teléfono girado y la letra al doble, los chats de Familia pueden dejar las notas sin sitio. Deducido, sin reproducir. Y R350 (Baja), la prueba de tres accesos seguidos no distingue el segundo del tercero.
  - **Al 3.2:** R349 (Media, anterior), en Compra, una pregunta de borrar o renombrar sigue abierta aunque se pierda el permiso, y el cambio se aplica en el teléfono. El servidor lo rechaza.
  - **Al 6.2:** R347 (Media, anterior), si Android cierra la aplicación mientras se entra, el acceso siguiente puede llevar el token de la persona anterior; no se ha visto que dé acceso a sus datos. Y H283 (Baja), una dirección de servidor mal escrita no anula el acceso que estuviera a medias.
- **Siguiente paso:** fusionar la PR con la CI en verde. No despliega nada. Después, el 3.1: «atrás» y girar (`C:\tmp\w31b`, `prep/atras-y-giro-2`).
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): `C:\Users\GipsyDavy\MAVEN\Recetas Familiares\.superpowers\encargos\RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
