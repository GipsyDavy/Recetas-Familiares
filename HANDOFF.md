# Relevo operativo

**Tarea activa:** `fix-2026-12-25-escritorio-salida-limpia`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-25

## Retomar aquí

Rama `fix/escritorio-chats-y-familia`, en el worktree `C:\tmp\w4`, desde `main` (`d50196c`). Empezar por
[AGENTS.md §1](AGENTS.md). Sucede a `fix-2026-12-25-escritorio-entrada-y-avisos`, y esta a `fix-2026-12-24-escritorio-chats-y-familia`: las dos agotaron las tres rondas. Cubre todo su rango. Es el sprint 4.2 de la [hoja de ruta](docs/roadmap.md). Solo escritorio: fusionarlo no despliega nada ni saca versión.

- **Errores:** ninguna pantalla enseña ya el mensaje de una excepción (lo vigila `StylesTest`). El motivo sale del código de respuesta. La dirección del servidor dice qué hay
  que corregir; lo que se acepta no cambia.
- **Miembros:** nombre de la familia activa, roles en español, y una lista que llega tarde no se pinta en otra familia. Los botones vuelven tras un fallo.
- **Chats:** `ChatLog` decide qué se ve y qué es nuevo. Lo vaciado no vuelve, lo que llega mientras carga no se pierde, y una carga fallida se repite sola. Cerrar un chat es
  definitivo. Al abrir otra conversación, no se puede escribir hasta que está abierta, y lo escrito a medias se guarda en la suya.
- **Servidor y cuenta de cada petición:** toda petición con sesión toma, por este orden, la cuenta, la dirección y el token. El servidor solo cambia con la sesión ya cerrada, así que nada de una cuenta sale hacia
  otro servidor ni con el token de otra persona, tampoco al renovarlo, en las imágenes ni en las fotos de recetas. Sin sesión no se envía. Entrar no hereda nada de quien estuviera antes.
- **Entrar y salir:** empezar a entrar cierra lo que hubiera y anula el intento anterior antes de elegir el servidor; la respuesta de un intento sustituido no abre nada. Acabar de salir o de borrar la cuenta
  solo lleva a la entrada si la ventana sigue siendo la de esa persona. Si la sesión caduca, el chat, el perfil, los miembros, el selector de familias y la entrada lo dicen; lo que acaba tras salir, no.
- **De quién es la ventana (`MainWindow.visit`):** hay una estancia por entrada, que sigue al cambiar de familia y no existe mientras se ve la entrada. Sin ella no responden los atajos de teclado ni se abre Ajustes, aunque la
  sesión ya exista. La barra de estado se vacía al salir y al entrar, y un aviso o un error de sincronizar que llega tarde no se le enseña a otra persona.
- **Quién lo pidió (`AppSession.Scope`):** los chats, el perfil, el rol, marcar novedades como vistas, salir, borrar la cuenta y los cambios de miembros y de familia se hacen con la cuenta de cuando se pidieron, aunque el hilo empiece
  o el diálogo se acepte más tarde. Los chats y los cambios de miembros, además, en la familia de entonces. Si esa persona ya ha salido, la petición falla sin enviarse.
- **Lo que no cubre:** los demás repositorios (recetas, compra, notas, menú, despensa, favoritos y sincronización), las lecturas de familia (la lista de familias del selector, miembros, presencia, actividad, estadísticas y clasificación de recetas) y las imágenes
  usan la cuenta y la familia de cuando empieza la petición, no las de cuando se pidió en la pantalla.
- **Al salir:** desde que se pulsa «Cerrar sesión» se retiran la pantalla y el menú, y se cierran los diálogos, el modo cocina y los avisos, sin aceptar nada de lo que tuvieran; mientras contesta el servidor se lee «Cerrando sesión…».
  Lo mismo pasa al acabar de borrar la cuenta y al cambiar de servidor. Conteste lo que conteste el servidor, se llega a la entrada.
  Nada de lo que llegue después rehace la ventana ni abre otra: lo que se pidió de una receta (editarla o copiarla a otra familia) solo abre su diálogo si se sigue en ella. El aviso de versión nueva también se cierra: vuelve a salir al abrir la aplicación.
- **De quién es cada pantalla:** los chats, las conversaciones, los miembros y el perfil son de la cuenta y la familia con que se crearon (`scope`), y no cambian. Al cambiar de familia, la pantalla anterior se retira en el acto, sin
  fundido. Lo que llega por la conexión en tiempo real de otra cuenta o familia no cuenta en la de ahora. Si la aplicación tiene que cambiar sola de familia porque ya no se está en ella, espera a que se cierre el diálogo abierto
  y usa la lista de familias que ya tenía, sin volver a pedirla, salvo que entretanto haya llegado otra más nueva.
- **Cambio de rol:** con la misma cuenta y familia no se rehace la ventana, así que no se pierde lo que se estaba escribiendo.
- **Fotos de recetas:** se puede elegir WebP y se envía con su tipo.
- **Antecedentes.** Este trabajo se hizo en una rama local, `fix/escritorio-chats-y-miembros`, que no se ha subido. Tuvo tres tareas seguidas: `fix-2026-12-23-escritorio-chats-miembros`,
  `fix-2026-12-23-escritorio-cerrar-chats` y `fix-2026-12-24-escritorio-chat-desde-miembros`. En la última, Codex aprobó con reservas en la ronda 3 (R263 a R266, aplazables) sin dictaminar R253 ni R254, la cuenta y la
  familia de cada operación. Antigravity solo revisó las dos primeras rondas de la primera tarea; después se quedó sin cuota.
- **Por qué se rehace.** El registro de aquella rama no pasa el validador: Claude Code anotó la ronda 3 a Antigravity cuando iba por la 1, y una unión de `main` tocó rutas de una tarea ya aprobada. La historia
  no se puede corregir con otro commit. Aquellas revisiones no cuentan para esta tarea: se piden las dos de nuevo, desde la ronda 1.
- **Nuevo respecto a lo que aprobó Codex:** la unión con el perfil y los ajustes nuevos (PR #60) y la corrección de sus cuatro reservas: el rol de Miembros se actualiza (R263), lo que trae el historial tras vaciar
  cuenta como sin leer (R264), la lista de conversaciones se pide una vez (R265) y un cambio de rol solo rehace Ajustes si cambia quién administra (R266).
- **Validado sobre `e0833cc`:** suite del escritorio en verde (317 pruebas, 1 omitida), 444 comprobaciones con la ventana principal y 68 con las vistas, 300 000 secuencias contra un servidor modelo, 100 de 100 errores a propósito detectados y escaneo sin bloqueantes. Sin probar con el servidor real ni en el instalador.
- **Validado antes sobre `6bc5fb9`, ronda 3 de la tarea anterior:** suite del escritorio en verde (316 pruebas, 1 omitida), 410 comprobaciones con la ventana principal y 68 con las vistas, 300 000 secuencias contra un servidor modelo, 93 de 93 errores a propósito detectados y escaneo sin bloqueantes. Sin probar con el servidor real ni en el instalador.
- **Validado antes sobre `607c785`, ronda 2:** suite del escritorio en verde (316 pruebas, 1 omitida), 382 comprobaciones con la ventana principal y 68 con las vistas, 300 000 secuencias contra un servidor modelo, 80 de 80 errores a propósito detectados y escaneo sin bloqueantes. Sin probar con el servidor real ni en el instalador.
- **Validado antes sobre `6f6462f`, ronda 1:** suite del escritorio en verde (313 pruebas, 1 omitida), 324 comprobaciones con la ventana principal y 68 con las vistas, 300 000 secuencias contra un servidor modelo, 69 errores a propósito detectados y escaneo sin bloqueantes. Sin probar con el servidor real ni en el instalador.
- **Validado antes sobre `7e51daa`, ronda 3 de la tarea anterior:** 312 pruebas del escritorio, 0 fallos, 1 omitida; escaneo sin bloqueantes; 328 comprobaciones con ventanas reales contra servidores simulados (260 con la principal y 68 con las vistas), incluidos 25 cambios de servidor con seis hilos pidiendo a la vez y las salidas tardías con tres servidores; contraste con el servidor modelo, 300 000 secuencias, ninguna mal; 50 de 50 errores a propósito detectados. Sin probar con el servidor real ni en el instalador.
- **Validado antes sobre `0b98032`, ronda 2:** 310 pruebas del escritorio, 0 fallos, 1 omitida; escaneo sin bloqueantes; 298 comprobaciones con ventanas reales contra un servidor simulado (230 con la principal y 68 con las vistas), incluidos 25 cambios de servidor con seis hilos pidiendo a la vez; contraste con el servidor modelo, 300 000 secuencias, ninguna mal; 35 de 35 errores a propósito detectados. Sin probar con el servidor real ni en el instalador.
- **Validado antes sobre `8fa8746`, ronda 1:** 294 pruebas del escritorio, 0 fallos, 1 omitida; escaneo sin bloqueantes; 204 recorridos con la ventana principal real y 68 con las vistas, contra un servidor simulado; contraste con el servidor modelo, 300 000 secuencias, ninguna mal; 21 de 21 errores a propósito detectados. Sin probar con el servidor real ni en el instalador.
- **Residuos:** vaciar un chat desde otro dispositivo no lo vacía aquí hasta volver a abrirlo. El guardado de recetas del escritorio sigue sin ser de una sola vez. Las fotos de una receta
  no renuevan el token: si caduca justo entonces, fallan y hay que repetir. Era así antes.
- **Ronda 1 sobre `8fa8746`:** Codex aprueba con reservas y da por cerrados R263 a R266. No dictamina la cuenta y la familia de cada operación ni la renovación del token: queda para Antigravity.
  Quedan aplazados, y se corrigen en la tarea del menú lateral, que rehace esas pantallas: un mensaje ya visto puede volver a contar si se estaba vaciando el chat (R267), cambiar de tema y pulsar enseguida otro apartado
  puede dejar a la vista Ajustes (R268), un aviso adelanta el reintento de una carga fallida (R269) y una conversación oculta puede pintar mensajes en segundo plano (R270).
  Antigravity pide cambios: el rol podía llegar de otra familia o de otra persona (H230), lo empezado sin sesión o al salir podía usar la cuenta siguiente (H231), al cambiar de servidor el token podía llegar al nuevo
  (H232) y este relevo prometía más de lo que hacía el código (H235). También señaló H233, H234, H236 y H237. Se corrigen todos, más un caso que encontró Claude Code: las fotos de recetas leían el token por su cuenta.
- **Ronda 2 sobre `0b98032`:** los dos piden cambios. Coinciden en uno: al acabar tarde de salir o de borrar la cuenta se volvía a la entrada aunque ya hubiera otra persona, y desde ahí su sesión podía acabar en otro
  servidor (R271 y H238). Antigravity añade que el chat y el perfil callaban que la sesión había caducado (H239). Se corrigen, y también lo que daban por aplazable: caducar mientras se entra o se cargan las familias
  (R272), el motivo al cambiar el correo y pedir la recuperación a la vez (R273 y parte de H241), cambiar de servidor con la sesión caducada (H240) y marcar novedades con la cuenta que las vio (H241).
- **Ronda 3 sobre `7e51daa`:** Antigravity aprueba con reservas (H242 y H243). Codex pide cambios: mientras una persona entraba, `Ctrl+,` abría los ajustes con el perfil y la familia de la anterior (R274, el mismo
  que H243). Con las rondas agotadas, Claude Code decidió corregir en esta sucesora, según la autorización de abajo. También se corrige lo aplazable: una salida antigua retiraba la ventana de otra persona ya caducada
  (R275), la barra de estado conservaba avisos de la cuenta anterior (R276), el selector y Miembros no decían que la sesión había caducado (R277 y H242), y un fallo de red del chat tapaba después la caducidad (R278).
- **Encontrado por Claude Code al buscar casos parecidos:** cambiar de tema y salir enseguida ponía Ajustes en lugar de la entrada; elegir familia con la sesión caducada guardaba esa familia sin nadie dentro; las novedades
  de una familia podían marcarse en otra al cambiar deprisa; y sincronizar que fallaba tras salir abría un aviso en la entrada.
- **Ronda 1 de `fix-2026-12-25-escritorio-entrada-y-avisos`, sobre `6f6462f`:** Antigravity aprueba con reservas (H244 y H245). Codex pide cambios: durante el fundido al cambiar de familia, los botones de la pantalla anterior ya actuaban en la nueva (R279).
  Se corrige, y también lo aplazable: comprobar la sesión y cambiar de familia es una sola operación (R280), el aviso del tema y el de actualizaciones no salen en la entrada (R281 y H244), las novedades en cola o de una
  conexión anterior no se marcan en otra familia (R282), Miembros no se queda en «Cargando» si la sesión caduca (R283 y H245) y un fallo de red repetido no tapa la caducidad (R284).
- **Encontrado por Claude Code al buscar casos parecidos:** si ya no se pertenece a la familia abierta, la aplicación cambiaba sola a otra aunque hubiera un formulario a medias, y al guardarlo iba a la familia nueva.
- **Identificadores de los commits:** tres mensajes de esta rama, que no se había subido, tenían mal separadas las etiquetas `Task` y `Agent` y el validador los rechazaba. Se han rehecho solo esos mensajes y, por la cadena, los
  identificadores siguientes; el código y los informes son los mismos. Los informes y este relevo citan los originales: `0b98032` es ahora `6c3df3d`; `7e51daa`, `be29732`; y `6f6462f`, `85d4ef2`. La rama local
  `respaldo/escritorio-chats-etiquetas` guarda la historia original.
- **Ronda 2 de `fix-2026-12-25-escritorio-entrada-y-avisos`, sobre `607c785`:** los dos dan por cerrados los hallazgos anteriores. Antigravity aprueba con reservas (H246). Codex pide cambios: si se pulsaba «Cerrar sesión» y el servidor tardaba, se podía
  abrir «Editar miembro», y el diálogo se quedaba encima de la entrada con el nombre y el correo de esa persona (R285). Se corrige, y también lo aplazable: quién estaba en línea se olvida al cambiar de familia (R286, el mismo que
  H246), si falla la red al cerrar un formulario la ventana ya no se queda en una familia que no es suya (R287) y la búsqueda de actualizaciones no abre su aviso tras salir (R288).
  Aplazado a la tarea del menú lateral, que rehace esa bandeja: el contador de mensajes privados suma los de otras familias de la misma persona (R289, era así antes).
- **Encontrado por Claude Code al buscar casos parecidos:** el modo cocina y el aviso de caducidades se quedaban abiertos al salir; con la salida en marcha, las familias o el rol que llegaban tarde rehacían la ventana o abrían Ajustes; y
  sincronizar justo antes de salir abría el aviso de caducidades.
- **Ronda 3 de `fix-2026-12-25-escritorio-entrada-y-avisos`, sobre `6bc5fb9`:** los dos piden cambios. Con las rondas agotadas, Claude Code decidió corregir en esta sucesora, según la autorización de abajo.
  Pedir «Copiar a otra familia» y salir antes de que contestara el servidor abría el diálogo sobre la entrada, o sobre la sesión de otra persona, con el título de la receta y las familias de quien salió (H247). Si el servidor
  contestaba algo que no se entiende al salir, la ventana se quedaba en «Cerrando sesión…» (R291 y H249). `UpdateNotificationService.java` se había cambiado sin estar en el alcance de la tarea (R290 y H248): se
  añade al de las dos, que es donde consta el commit. También se corrige que una lista de familias antigua podía imponerse a otra más nueva (R292). R293 era de los recorridos, que no están en el repositorio.
- **Encontrado por Claude Code al buscar casos parecidos:** un fallo antiguo al pedir las familias inutilizaba el selector aunque ya hubiera una lista buena. Se revisaron todos los sitios que abren una ventana tras una respuesta: no
  queda otro con datos de la familia. El de «Contraseña cambiada» puede salir después de cerrar su diálogo, y solo dice eso.
- **Revisión de esta tarea, ronda 1 sobre `e0833cc`:** aprobada por [Antigravity](docs/operations/validation/fix-2026-12-25-escritorio-salida-limpia/antigravity.md), sin hallazgos, y aprobada con reservas por [Codex](docs/operations/validation/fix-2026-12-25-escritorio-salida-limpia/codex.md). Las cuatro reservas
  son de antes de esta tarea y no la impiden:
  - **R295 (Alta) y R296 (Media), al sprint 6.2:** al cerrar sesión, el escritorio no manda el token de renovación que exige el servidor, así que se sale en este equipo pero el token no se anula allí; y si se cierra la ventana
    mientras se espera, la sesión puede seguir guardada al volver a abrir. Contrastado leyendo los dos lados. Hasta entonces, un token copiado de este equipo sirve hasta que caduca.
  - **R294 (Media) y R297 (Baja), al menú lateral:** la respuesta tardía de una familia creada por quien salió recarga el selector de quien entra, sin enseñarle nada ajeno; y una recarga que falla inutiliza una lista que valía.
- **Siguiente paso:** fusionar la PR con la CI en verde. No despliega nada. Después, el menú lateral.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo, y no se compilan la 1.6.0 ni la 1.7.0.
