Commit: 5f246b297984db2422d656b56f6771b8d3604bc4
Evidencia-SHA256: 01f695b8e6a016bf5933fe6bd983e64b85aa6b62a871c26ffb07c53e1c7085f5
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 2 de 3.** Impiden aprobar R319, R320, R321 y R322. R323 es anterior a esta tarea y puede tratarse por separado.

Las correcciones resuelven los escenarios concretos de la primera ronda. Quedan variantes de concurrencia que las pruebas aportadas no contemplan.

## Estado de los hallazgos anteriores

| Hallazgo | Dictamen |
|---|---|
| R314 | Parcialmente corregido. Quedan R319 y R320. |
| R315 | Parcialmente corregido. Queda R321. |
| R316 | Corregido el caso de respuestas invertidas. Queda R322. |
| R317 | Cerrado. Se recupera el acceso a la eliminación de la última foto. |
| R318 | Cerrado para la carga inicial y la despensa vacía. La reutilización entre familias queda en R320. |

## Hallazgos

### R319 — Alta — Un aviso de compra puede mostrarse después de cambiar de familia

**Introducido por esta tarea.** El mecanismo general de avisos ya existía. Los mensajes con el ingrediente y el nombre de la lista proceden de la nueva función.

- `RecetasViewModel.kt:227-228,956,968-969`
- `RecetasApp.kt:428-437,456-466`

La comprobación de identidad se realiza antes de emitir el mensaje. El mensaje es un `String` sin información sobre su procedencia y el receptor permanece activo al cambiar de familia.

Además, `showSnackbar()` suspende mientras espera su turno. El propio código permite que otro aviso permanezca indefinidamente en pantalla.

**Escenario concreto**

1. En la familia A hay un aviso de actualización con duración indefinida.
2. Se pulsa «+ Lista» y la incorporación termina correctamente en A.
3. El receptor recoge el mensaje «Harina, en la lista «Compra de A»» y queda esperando para mostrarlo.
4. La persona cambia a B.
5. Se descarta el aviso de actualización.
6. El mensaje pendiente de A puede aparecer en B.

El mismo problema afecta a los mensajes de duplicados. No hace falta que falle la comprobación `sameOwner()`.

**Propuesta mínima**

Vincular la presentación de los avisos de compra a la identidad de origen y cancelar los que estén esperando o mostrándose cuando cambie. La solución más pequeña, si se quiere conservar el canal actual, es eliminar los nombres familiares de esos mensajes y evitar que una confirmación pendiente sobreviva al cambio de familia.

Añadir una prueba que mantenga ocupado el `SnackbarHostState`, incorpore un ingrediente, cambie de familia y libere el aviso anterior.

**Impide aprobar.** Existe una secuencia concreta de presentación de información de A en B.

### R320 — Alta — El detalle puede interpretar la despensa y la lista almacenadas de otra familia

**Introducido por esta tarea.**

- `RecetasViewModel.kt:146-148,925-928`
- `RecipeDetailScreen.kt:185-190,254-269,512-519`
- `RecipeKitchen.kt:41-49`

Los nuevos estados `pantry` y `openListNames` utilizan `stateIn` con `SharingStarted.WhileSubscribed(5_000)`. Conservan su último valor cuando termina la suscripción. El valor retenido carece de una identidad de familia que el detalle compruebe antes de utilizarlo.

La condición `here` demuestra que la receta pertenece a la familia activa. No demuestra que la despensa y los nombres de productos recibidos pertenezcan también a ella.

**Escenario concreto**

1. Se abre una receta de A. La despensa contiene harina y la lista contiene azúcar.
2. Se sale del detalle y transcurren más de cinco segundos sin suscriptores de esos dos estados.
3. Se cambia a B.
4. Se abre una receta de B que también lleva harina y azúcar.
5. Antes de que terminen las consultas de B, el detalle puede recibir los valores retenidos de A.
6. Puede presentar la harina como disponible o el azúcar como «En la lista», dejando deshabilitada la incorporación.

El estado `null` añadido para R318 únicamente garantiza el estado inicial del flujo. Tras haber recibido datos, no vuelve automáticamente a `null` al cambiar de familia.

El repositorio sí filtra sus consultas por familia. No he encontrado en este escenario una escritura directa del ingrediente de A en B.

**Propuesta mínima**

Asociar los resultados de despensa y lista a la familia consultada y consumirlos únicamente si coincide con la de la receta y la activa. Mientras no coincidan, representar la carga pendiente.

Añadir una prueba con suscripción en A, retirada de suscriptores, avance del reloj, cambio a B y primera emisión de B deliberadamente retenida.

**Impide aprobar.** El aislamiento debe alcanzar también a la información que se presenta y a los controles que se habilitan.

### R321 — Alta — La pérdida de permisos durante la escritura todavía permite guardar localmente

**Ruta nueva sobre un repositorio anterior.**

- `RecetasViewModel.kt:941-945,954-969`
- `Repositories.kt:1599-1607,1643-1655,1720-1721`
- `RecetasViewModelTest.kt:917-926`

La comprobación de permisos añadida protege la espera durante la consulta de listas y productos. Después de superarla, `createList()` y `addItem()` son operaciones suspendibles que pueden esperar a que Room les conceda una transacción.

`createList()` comprueba el propietario dentro de la transacción, pero no su rol. `addItem()` comprueba la pertenencia de la lista a la familia capturada, pero tampoco vuelve a comprobar el rol.

Además, después de `addItem()` el mensaje de éxito comprueba `sameOwner()`, que no incluye los permisos.

**Escenario concreto**

1. Una persona con rol `ADMIN` pulsa «+ Lista».
2. La consulta termina y `allowed()` devuelve `true`.
3. `addItem()` queda esperando una transacción de Room.
4. Una actualización de familias cambia su rol a `MEMBER`.
5. La transacción continúa. La lista sigue perteneciendo a la misma familia y se inserta el producto.
6. `sameOwner()` continúa siendo verdadero. Puede mostrarse la confirmación de éxito.
7. El servidor puede rechazar posteriormente la sincronización.

Cuando se necesita crear una lista, existe también la posibilidad de dejar una lista vacía creada después de perder los permisos.

La prueba actual introduce el cambio de rol durante `itemsFor()`, antes de la comprobación nueva. No alcanza esta segunda ventana.

**Propuesta mínima**

Comprobar el propietario esperado y el permiso vigente dentro de la transacción de escritura, inmediatamente antes de modificar los datos. Aplicarlo tanto a la creación como a la incorporación. Evitar la confirmación de éxito si se ha perdido el permiso.

Añadir una prueba con la entrada en la transacción bloqueada hasta después de cambiar el rol.

No he identificado una evasión de la autorización del servidor.

**Impide aprobar.** Persiste una variante de la escritura local no autorizada que motivó R315.

### R322 — Alta — Una segunda pulsación puede reactivar una confirmación de lectura ya enviada

**Introducido por esta tarea.** La corrección de la ronda 2 elimina el caso original de R316, pero queda una variante.

- `RecetasViewModel.kt:1417-1426,1438-1451`
- `RecetasApp.kt:585-594`
- `RecetasViewModelTest.kt:321-338`
- `FamilyActivityService.java:91-93`
- `UserSectionLastSeenRepository.java:37-44`

`openedUntold` vuelve a registrar una apertura cuando se pulsa una sección cuyo indicador ya está apagado. No conserva la información de que una apertura anterior ya confirmó las novedades correspondientes a una consulta pendiente.

**Escenario concreto**

1. Hay novedades de notas visibles.
2. Se solicita una consulta de actividad que obtiene `NOTE=true`. Su respuesta se retrasa.
3. Se pulsa Familia. El indicador se apaga y se envía la primera confirmación.
4. Se vuelve a pulsar Familia sin novedades visibles. Ahora `openedUntold["NOTE"]` recibe un valor posterior al de la consulta.
5. Se publica una nueva nota cuyo aviso en tiempo real no llega al móvil.
6. Llega la respuesta retrasada del paso 2.
7. `applyActivitySnapshot()` encuentra `news=true` y una apertura posterior pendiente. Envía una segunda confirmación.
8. `markLatestSeen` puede confirmar también la nota publicada en el paso 5, que nadie ha abierto.

La nueva protección `activityAnsweredAt` no interviene en esta secuencia, porque solo hay una consulta pendiente.

La prueba «lo que ya se dijo que se ha visto no se repite» comprueba una sola pulsación. Con una segunda pulsación antes de completar la respuesta atrasada falta la protección.

**Propuesta mínima**

Conservar por sección el orden de la última confirmación enviada. Una respuesta solicitada antes de esa confirmación no debe provocar otra escritura, aunque posteriormente se vuelva a pulsar la sección sin novedades visibles.

Añadir la segunda pulsación a una prueba equivalente a la existente y exigir exactamente una llamada a `markSectionSeen("NOTE")`.

La solución no requiere modificar el contrato del servidor.

**Impide aprobar.** Todavía puede perderse una novedad por una confirmación redundante originada en una respuesta anterior.

### R323 — Media — Una valoración guardada con retraso puede aparecer en otra receta

**Anterior a esta tarea. Aplazable.** Es una limitación del alcance de la corrección de H270.

- `RecetasViewModel.kt:1225-1254`
- `RecipeDetailScreen.kt:184,293-296`
- `RecipeScreens.kt:76-78,115-119`
- `RecetasViewModelTest.kt:938-955`

El nuevo `ratedRecipeId` protege las respuestas de `loadRatings()`. La respuesta de `submitRating()` sigue actualizando directamente la colección global de valoraciones.

**Escenario concreto**

1. Se envía una valoración de la receta A.
2. Mientras se espera la respuesta, se abre la receta B.
3. Se cargan correctamente las valoraciones de B.
4. Termina el guardado de A y su resultado se incorpora a la colección que utiliza B.

Si entre ambas operaciones cambia la familia, la limpieza de `_recipeRatings` tampoco evita que esa respuesta posterior vuelva a introducir el comentario anterior.

**Propuesta mínima**

Aplicar a la actualización posterior al guardado la comprobación de cuenta, familia y receta visible. Descartar la actualización de la colección cuando ya no corresponda.

Añadir una prueba que retrase `create()` o `update()`, abra otra receta y complete después el guardado.

He comprobado que la actualización incondicional de `submitRating()` ya existía en el commit base. La prueba nueva demuestra la corrección de las cargas cruzadas, sin cubrir los guardados pendientes.

**No lo considero motivo independiente para rechazar esta ronda.** Conviene registrarlo expresamente como residuo de H270.

## Valoración de las pruebas nuevas

| Área | Qué demuestran | Qué queda sin demostrar |
|---|---|---|
| Identidad de compra | Rechazo de otra familia, cambio de cuenta durante la consulta y espera del turno | Presentación diferida del aviso y cambio durante la escritura |
| Permisos | Rechazo de `MEMBER` y rol nulo, aceptación de `ADMIN` y `OWNER`, pérdida del rol durante la consulta | Pérdida del rol esperando la transacción |
| Duplicados | Dos pulsaciones del mismo ingrediente generan una incorporación en el repositorio simulado | Concurrencia con otros escritores del repositorio |
| Novedades | Descarte de respuestas superadas y ausencia de confirmación en el escenario original de R316 | Segunda apertura después de confirmar, con una consulta todavía pendiente |
| Despensa | Diferencia entre carga inicial pendiente y despensa vacía | Reutilización del estado retenido de otra familia |
| Fotografías | Transición de dos fotos a una y acceso a «Eliminar foto» | Ejecución efectiva del borrado desde esa prueba |
| Transición de receta | Desaparición de la semántica durante la salida, cierre del menú y bloqueo táctil del modificador aislado | Interacción táctil completa sobre el detalle real durante la transición |
| Accesibilidad | Estructura semántica, separación de controles y determinadas dimensiones con letra grande | Locución y navegación reales de TalkBack |
| Valoraciones | Descarte de cargas correspondientes a otra receta | Respuestas tardías de guardado y eliminación |

`SpokenOnceTest.kt` recorre las propiedades semánticas mediante una función propia. Es evidencia útil contra duplicaciones en el árbol, pero no reproduce el comportamiento completo de TalkBack.

`RecipeDetailScreenTest.kt:152-160` comprueba que la opción de eliminación existe. No pulsa «Eliminar foto» ni verifica la llamada al repositorio. La conexión con `onDelete()` sí está presente en el código revisado, por lo que considero cerrado R317.

Las mutaciones refuerzan la evidencia de las condiciones cubiertas. No sustituyen las pruebas de las secuencias anteriores.

## Validación ejecutada

- Revisión estática en solo lectura del rango solicitado y de las correcciones respecto de `de79490`.
- Comprobación de que el commit posterior `0e348fe` únicamente modifica el registro, el relevo y la evidencia.
- Verificación de la huella SHA-256 de `evidencia.json` y de su copia versionada. Ambas coinciden con la solicitada.
- Comparación de los parches Android con Git. Coinciden las 11.091 líneas del rango completo y las 1.733 líneas de la corrección.
- Comprobación de los 43 archivos Android del rango.
- `git diff --check` sin incidencias observadas.
- Recálculo de los resultados de las 50 clases de `tests.txt`. **578 pruebas, cero omitidas, cero fallos y cero errores.**
- Revisión de `mutaciones/resultados.txt`. Constan 45 identificadores distintos detectados en las pasadas y el fallo posterior de la prueba específica de `d8`, coherente con los 46 casos declarados.
- Revisión de `scan.txt`. Semgrep sin hallazgos y TruffleHog con tres URI de ejemplo no verificadas, sin bloqueantes.
- Consulta de las tres colas con Node 24.24.0.
- Revisión estática conforme a `owasp-security` de aislamiento, autorización y tratamiento de operaciones pendientes.

Los escenarios nuevos son conclusiones del análisis estático del flujo de ejecución. No los he reproducido instrumentalmente.

## Validación no ejecutada

- Gradle, Maven, compilación y repetición de pruebas o mutaciones.
- Repetición independiente de Semgrep y TruffleHog.
- Emulador, teléfono físico, TalkBack y Android 15 o posterior.
- Validación completa de autoría y del gate de integración.
- `owasp-compliance-checker`, no disponible en esta sesión. No declaro un cumplimiento automatizado.

No he modificado archivos, realizado commits, actualizado la rama ni lanzado subagentes.

## Cierre de ronda

Solicito corregir **R319–R322** y aportar las regresiones correspondientes antes de la tercera ronda. R323 puede quedar registrado para una tarea posterior, junto con los residuos anteriores ya identificados.

Mantengo fuera de este dictamen los cambios de escritorio, la reconexión, los formularios y las consultas anteriores sin numerar que no modifica esta tarea.

**Revisión independiente pendiente según el registro consultado:** Google Antigravity, ronda 2, diseño, accesibilidad y coherencia visual.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
