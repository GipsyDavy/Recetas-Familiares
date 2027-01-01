# Roadmap

## Plan vigente (2026-12-22)

Orden aprobado por el usuario el 2026-12-22. Prioridad: Android y escritorio. iOS queda aplazado hasta que el usuario decida
generarlo. El estado del trabajo en curso está en `HANDOFF.md`; este apartado solo fija el orden y el alcance.

Cada fila se cierra por separado. El nivel (L, M o H) se confirma al abrirla según `AGENTS.md`. Subir, fusionar, desplegar y
publicar necesitan una orden del usuario. El 2026-12-22 la dio para seguir en su ausencia, y el 2026-12-23 la repitió, hasta que avise de que vuelve. Pidió
no compilar la 1.6.0 ni la 1.7.0 hasta tener la interfaz nueva o hasta que él lo indique. La firma sigue siendo suya.

| Sprint | Alcance | Plataforma | Nivel previsto |
|---|---|---|---|
| 0 | Cerrar `fix-2026-12-22-subida-y-sesion`, sucesora de `fix-2026-12-22-subida-al-reconectar`: revisión, PR y fusión | Android, escritorio | H |
| 1 | Publicar la **1.5.0** con la lista de la compra y sus arreglos. Cerrar la PR #37, sustituida por la #42 | Android, escritorio | H |
| 2.1 | Recetas: no duplicar si el guardado falla a medias; no perder ingredientes ni pasos al editar sin red | Android | H |
| 2.2 | H25 (quitar un favorito mientras se sincroniza) y H27 (contenido antiguo que sigue activo en Room); y no perder una edición hecha después de una subida aceptada cuya respuesta no llegó (R6, y H34 en recetas); y retirar del teléfono lo que quedó de una receta borrada, que salía en las sugerencias de la compra (R35, H37). Despensa y notas pasan a guardarse primero en el teléfono, como recetas y compra | Android | H |
| 2.2b | Que lo nuevo en despensa y notas se guarde en la familia en la que se abrió el formulario, como ya hacen las recetas (R113), y que una cantidad con coma no borre la que hubiera (R121). **Antes de la próxima versión de Android** | Android | H |
| 2.3a | Que un cambio propio no encienda el aviso de novedades de quien lo hace; que mirar una sección mientras otra persona guarda no apague su aviso (R43, R44, H42); y un orden fijo cuando dos personas añaden pasos, ingredientes, productos o fotos a la vez (R31) | Servidor, Android, escritorio | H |
| 2.3b | Avisar cuando un conflicto descarta un cambio propio; y que cambiar un dato de un ingrediente o de un paso no pise los demás, con la cantidad y su unidad juntas (R112). R33 se cierra sin código: si se rechaza el borrado de una receta, vuelve con lo que se había editado en ella | Android | H |
| 2.3c | Que invitar, cambiar roles o datos de miembros, expulsar, abrir una conversación privada, la foto del grupo y el chat actúen siempre en la familia que se ve, aunque la activa cambie sola (H151, C1). **Antes de la próxima versión de Android** | Android | H |
| 2.4 | Que las recetas, la despensa y las notas subidas por la sincronización enciendan el aviso de novedades en el resto de la familia, como ya hace el alta directa. **Antes de la próxima versión de Android**, que solo sube así recetas, despensa y notas | Servidor | H |
| 3.1 | «Atrás» en recetas, formulario, modo cocina y chats; conservar paso y temporizador al girar, y los formularios abiertos; que «Más tarde» en el aviso de cambios perdidos aguante el giro, y que diga cuántos hay (R193, H180) sin cargar todos a la vez (R201); que con el móvil girado y la letra grande se llegue a las notas, la despensa y la compra (R348) | Android | H |
| 3.2 | Confirmar los borrados desde el detalle; abrir el resultado pulsado en la búsqueda; no cerrar los formularios antes de guardar (los de recetas, despensa y notas ya lo hacen); que el de despensa se desplace en pantallas bajas (el de notas ya lo hace) y que los dos digan junto al botón por qué no se han guardado y den un solo aviso al lector de pantalla (H150, H152); no perder lo escrito en Compra al mirar el Menú, al guardar un mensaje editado ni al abrirse tarde un chat (R329, R336, R337); no perder un formulario a medias al cambiar de pestaña o abrir la búsqueda (H288); y cerrar las preguntas de borrar o renombrar una lista si se pierde el permiso (R349) | Android | H |
| 4.1 | Contraste, tablas claras con tema oscuro, errores técnicos en inglés, ortografía, y una búsqueda que abra lo elegido | Escritorio | M |
| 4.2 | Lo mismo, errores y ortografía, en los chats, los miembros de la familia y la dirección del servidor. La **1.6.0** queda en espera | Escritorio | H |
| 5 | Generar la lista de la compra desde el menú: el servidor ya lo admite y la ayuda ya lo anuncia. Con ella van las reservas del 3.2 sobre las preguntas de borrar (R396 a R399) | Android, escritorio | H |
| 6.1 | Reconexión en bucle del chat tras el cierre 1008 o el rechazo de sus suscripciones. Al recibirlos se vuelve a mirar en qué familias se está, y lo que se estaba escribiendo se enseña para copiarlo | Android, escritorio | H |
| 6.2 | Cortar el chat al borrar una cuenta; revocar la sesión al salir en escritorio; en Android, (que una petición preparada para una persona no salga con la sesión de otra, R10, ya está: se adelantó con las pantallas de Pizarra) que una descarga de recetas o despensa que llegue tarde no guarde nada tras cerrar sesión (R18), tampoco lo creado sin red (R25); que un vaciado fallido no descarte respuestas válidas (R23); y un solo acceso a la vez (R26; en Android, dentro de la pantalla de entrada, ya está). Que guardar en el teléfono una imagen del chat no use la cuenta de quien entre después (R340); que la respuesta tardía de una foto de receta no vuelva a escribir en el teléfono ya vaciado (R345); que los avisos de foto subida no salgan en otra familia (R346); que, si Android cierra la aplicación mientras se entra, el acceso siguiente no lleve el token de la persona anterior (R347); y que una dirección de servidor mal escrita anule el acceso que estuviera a medias (H283). La **1.7.0** queda en espera | Servidor, escritorio, Android | H |
| 7 | Pizarra de Obrador, base: `DESIGN.md`, colores, tipografía y componentes | Android, escritorio | M |
| 8.0a | Pizarra: el menú lateral pasa de catorce entradas a los cinco apartados de la maqueta (nota abajo) | Escritorio | H |
| 8.0b | Pizarra: los mismos cinco apartados en la barra de pestañas. Va antes del 3.1, que se rehace encima | Android | H |
| 8.1 | Pizarra: «Hoy», tarjeta y listado de recetas | Android, escritorio | M |
| 8.2 | Pizarra: detalle de receta | Android, escritorio | M |
| 8.3 | Pizarra: modo cocina, con los ingredientes a la vista | Android, escritorio | M |
| 9.1 | Pizarra: compra y despensa | Android, escritorio | M |
| 9.2 | Pizarra: menú y notas | Android, escritorio | M |
| 9.3 | Pizarra: chats, privados y miembros | Android, escritorio | H |
| 9.4 | Pizarra: perfil, ajustes, ayuda y entrada. Publicar la **2.0** | Android, escritorio | M |

Notas:

- **Los cinco apartados (8.0).** Pedido por el usuario el 2026-12-23: el menú lateral enseñaba demasiadas funciones. *Recetas* («Hoy», que sustituye a Inicio, y el
  recetario), *Planificar* (menú y compra), *Despensa*, *Familia* (chat familiar, privados, notas y, en el escritorio, miembros, con un solo aviso de novedades) y *Perfil* (datos, ajustes,
  ayuda y cerrar sesión). Planificar y Familia llevan pestañas arriba. Sincronizar pasa a una línea abajo que dice cuándo fue la última vez; Salir se quita, porque ya
  cierra la ventana. La búsqueda sigue a la vista y no se pierde ninguna función.
- **Pizarra (7 a 9.4).** Cada pantalla se compara con su [maqueta](propuestas-interfaz-2026-12-17/README.md) antes de darla por hecha. El 7 deja la paleta, las letras, las barras de navegación y `DESIGN.md`. Cada pieza propia (ficha de receta, etiqueta con ojal, trazo de
  tiza, «Pizarra de hoy») se hace en el primer sprint que la usa; la tabla está en `DESIGN.md` §7. En el escritorio, las versiones anteriores guardaban el tema Bosque
  al arrancar aunque nadie lo eligiera, así que a esas personas no les sale Pizarra sola: desde el 9.4 se les ofrece una vez, al entrar, y si no la quieren
  conservan el suyo. En el escritorio están hechas todas. En Android, del 8.0b al 9.3 y el perfil; faltan la entrada, la ayuda, la bienvenida, el selector de tema y la búsqueda en todo, y Miembros sigue en Perfil.
- **Nivel de los cinco apartados y de las pantallas de Android.** Tocan la sesión, la familia y los chats, así que van como H aunque la tabla diga M.
- **Antes de corregir, reproducir.** El 2026-12-22 se comprobó en el código que siguen abiertos: «atrás» (solo resuelto en la
  compra), la pérdida al girar, la lista desde el menú sin cliente, «Ano» por «Año» y el color de texto de bajo contraste en
  escritorio. El resto procede de la [auditoría del 2026-12-17](auditoria-2026-12-17/README.md) y de las revisiones, y puede haber cambiado.
- **H25 y H27** están descritos en el [informe de Codex](operations/validation/feat-2026-12-22-lista-compra-concurrencia/codex.md).
- **R18, R23, R25 y R26**, con los avisos leves R27, H13 y H14, están en los informes de
  [Codex](operations/validation/fix-2026-12-22-subida-y-sesion/codex.md) y
  [Antigravity](operations/validation/fix-2026-12-22-subida-y-sesion/antigravity.md). Si el 6.2 resulta largo al abrirlo, se parte.
- **R31, R33, R35, R36, H34, H35 y H37** están en los informes de
  [Codex](operations/validation/fix-2026-12-22-recetas-guardado/codex.md) y
  [Antigravity](operations/validation/fix-2026-12-22-recetas-guardado/antigravity.md) del 2.1; H31, H33 y H34,
  en los de su primera ronda. R36 (probar un choque real con contenido pendiente) va con el 2.2. Sin sprint todavía: ocultar el
  formulario a quien no puede editar (H31), los textos y el formato de las cantidades (H33) y el aviso al editar tras cambiar de familia (H35).
- **R40, R43 a R45 y H42 a H44** están en los informes de
  [Codex](operations/validation/fix-2026-12-23-aviso-novedades-sync/codex.md) y
  [Antigravity](operations/validation/fix-2026-12-23-aviso-novedades-sync/antigravity.md) del 2.4. Las pruebas que piden R45 y H44 van con el 2.3a. Sin sprint todavía: un
  alta idéntica reenviada vuelve a avisar (R40), y copiar una receta a otra familia no avisa en ella.
- **R112, R113, R121 y R140 a R142, con H140 y H141,** están en los informes de
  [Codex](operations/validation/fix-2026-12-23-favoritos-remarcados/codex.md) y
  [Antigravity](operations/validation/fix-2026-12-23-favoritos-remarcados/antigravity.md) del 2.2. Las pruebas que piden R140, R141 y H140 van con el
  2.2b. Sin sprint todavía: que algo creado y borrado enseguida pueda reaparecer si las dos subidas llegan al servidor en orden inverso (R142).
- **R160, R161, H150 a H153 y C1** están en los informes de
  [Codex](operations/validation/fix-2026-12-23-familia-formulario/codex.md) y
  [Antigravity](operations/validation/fix-2026-12-23-familia-formulario/antigravity.md) del 2.2b. Las pruebas que piden R160 y R161 van con el 2.3b. C1 es el
  chat de la familia: toma la familia al enviar, y el chat abierto no se cierra si la familia activa cambia sola. El servidor corta la conexión de quien
  deja la familia, así que solo cabe en el instante entre las dos cosas.
- **R170 a R175 y H160 a H162** están en los informes de
  [Codex](operations/validation/fix-2026-12-23-avisos-y-orden/codex.md) y
  [Antigravity](operations/validation/fix-2026-12-23-avisos-y-orden/antigravity.md) del 2.3a. Las pruebas que piden R173, R174, R175 y H160 van con el
  6.2, que vuelve a tocar el servidor. Sin sprint todavía: un cambio propio puede salir como novedad si, mientras se guarda, la misma persona mira esa
  sección en otro dispositivo (R170); una hora de visita adelantada por el servidor anterior puede tapar novedades hasta que el reloj la pase (R171);
  los identificadores con mayúsculas, que ninguna aplicación genera, podrían ordenarse distinto en el servidor y en el teléfono (R172); y al copiar una receta
  con dos pasos en la misma posición, esos dos pueden cambiar de orden (H161).
- **R185, R192, R200, R201 y H173** están en los informes de
  [Codex](operations/validation/fix-2026-12-23-avisos-sin-tope/codex.md) y
  [Antigravity](operations/validation/fix-2026-12-23-avisos-sin-tope/antigravity.md) del 2.3b, y en los de
  [la tarea que sustituye](operations/validation/fix-2026-12-23-cambios-descartados/codex.md). Sin sprint todavía: al quitar el primer ingrediente o paso, un aviso
  de más si otra persona borra la receta (R192); un cambio de la 1.4 o anterior que nunca se subió puede perderse sin aviso (R185); el aviso de un producto
  no dice de qué lista era (H173); y una página de descarga con más de 999 listas o recetas distintas a la misma hora superaría el tope de SQLite hasta
  Android 11 (R200). Antes de publicar Android hay que probar la actualización desde la 1.5.0 instalada (Room 4 a 6).
- **Del 2.3c quedan para el 6.2** (Android, todos de severidad baja salvo los dos anteriores a él, sin valorar): si la persona se queda sin familia con un chat
  abierto, el chat no se cierra (H205.1); el aviso de error de la bandeja sale aunque ya se haya cerrado (R222); el de cambio de familia se repite si se
  abre un chat antes de que se quite (H209); si la primera carga del chat falla y lo recupera la consulta de respaldo, no se pueden pedir los mensajes
  anteriores hasta reabrirlo (R225), y sin conexión pone «Aún no hay mensajes» en vez de decir que no se pudo cargar y dejar repetirlo (H211); y una prueba del vaciado no asegura que la petición haya salido antes de cerrar (R226). Anteriores: el nombre o la foto del perfil guardados justo
  antes de cerrar sesión pueden quedar puestos a la cuenta siguiente (`UserRepository` y `RecetasViewModel`), y un mensaje de camino al vaciar un chat, o editado después por otra persona,
  vuelve a verse. Detalle en los informes de [Codex](operations/validation/fix-2026-12-23-vaciar-y-cerrar-chat/codex.md) y [Antigravity](operations/validation/fix-2026-12-23-vaciar-y-cerrar-chat/antigravity.md),
  y en los de [la tarea que sustituye](operations/validation/fix-2026-12-23-familia-miembros-chat/codex.md).
- **El 3.1 es H** porque cambia el manifiesto de Android, y **el 4 se parte en dos** porque los chats, los miembros y la conexión son rutas H.
- **Guardar una receta en el escritorio** se hace en tres pasos (datos, ingredientes y pasos). Si falla a medias, reintentar un alta puede duplicar la receta;
  y quitar todos los ingredientes o todos los pasos no se guarda. Hallado en el 4.1, sin sprint todavía.
- **Despliegue:** fusionar cambios de `backend/` en `main` despliega en producción. Afecta al 2.3a, al 2.4, al 6.2 y a cualquier otro que toque el
  servidor.
- **Interfaz:** dirección A, elegida por el usuario. Ver las [propuestas](propuestas-interfaz-2026-12-17/README.md).
- **Orden alternativo** ofrecido al usuario: pasar los sprints 5 y 6 detrás del 9. El 2 no se mueve, porque evita perder datos.

## Fases originales

Plan inicial del proyecto. Se conserva como referencia histórica.

### Fase 0 - Base del repositorio

- Monorepo limpio.
- Git y GitHub configurados.
- `.gitignore` global.
- Documentacion inicial.

### Fase 1 - Backend base

- Proyecto Spring Boot.
- MySQL y Flyway.
- Autenticacion JWT.
- Usuarios y familias.
- OpenAPI.

### Fase 2 - Recetas MVP

- CRUD de recetas.
- Ingredientes y pasos.
- Favoritos.
- Busqueda simple.
- Paginacion.

### Fase 3 - Desktop MVP

- Proyecto JavaFX real.
- Login.
- Dashboard.
- Listado y detalle de recetas.
- Crear y editar recetas.

### Fase 4 - Android MVP

- Proyecto Android real.
- Login.
- Recetas.
- Cache Room inicial.
- Sincronizacion basica.

### Fase 5 - Sincronizacion

- Pull incremental.
- Push de cambios locales.
- Soft delete.
- Last Write Wins inicial.

### Fase 6 - Experiencia premium

- Modo cocina.
- Menus semanales.
- Lista de compra.
- Stock familiar.
- Fotos.
- Dark mode.

### Fase 7 - Ayuda integrada y documentacion de usuario

- Centro de ayuda dentro de la aplicacion.
- Manual de usuario integrado.
- Ayuda contextual por pantalla.
- Guias paso a paso y onboarding.
- Tooltips avanzados.
- Ejemplos, FAQ y glosario.
- Documentacion offline.
- Buscador de ayuda.
- Enlaces desde errores a soluciones.
- Modo principiante / avanzado.

### Fase 8 - Chat familiar

- Chat por familia como modulo independiente de notas.
- Backend con mensajes paginados, autor, fecha, familia y validacion estricta de ownership.
- REST para historial paginado y WebSocket/STOMP o equivalente para tiempo real.
- Fase 8.1: texto, emojis, historial paginado, estados basicos de lectura y fallback por polling.
- Fase 8.2: imagenes con storage protegido, validacion de tipo/tamano y miniaturas.
- Fase 8.3: videos con limites estrictos, previews, control de progreso y politica de limpieza.
- Fase 8.4: push notifications para Android/iOS y mejoras avanzadas.
- Primera pantalla candidata en Android; segunda implantacion en Desktop; iOS despues de estabilizar contrato y paridad basica.
- Reacciones, audio, edicion avanzada, borrado complejo y chats privados quedan para iteraciones posteriores.
- Requisitos de seguridad: no exponer mensajes entre familias, proteger adjuntos, validar MIME/extension/tamano, aplicar rate limiting y minimizar datos sensibles en logs.
