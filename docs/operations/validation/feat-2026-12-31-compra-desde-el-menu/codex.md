Commit: 752b2ffa9be1d8c055cd640cd33831b2d28b41f9
Evidencia-SHA256: 522da591dae2bb081b69b7e2043c1b0d77eb4c1e6bcd635f107a548db1be261e
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-31-compra-desde-el-menu` · Ronda 2 de 3.

**Impide aprobar R409.** Los bloqueantes originales R400 a R404 quedan corregidos en los escenarios que motivaron la primera revisión. He encontrado otro caso en Android que permite generar una lista con ingredientes desactualizados y, bajo determinadas condiciones, duplicarla.

R410 a R413 son aplazables.

## 1. Hallazgo que impide aprobar

### R409 — Alta · Android puede generar la lista después de una sincronización que dejó cambios pendientes

**Localización**

- `RecetasViewModel.kt:1001-1008`
- `Repositories.kt:1176-1185`
- `Repositories.kt:1388-1395`
- `Repositories.kt:1622-1631`
- `Daos.kt:195-206`

**Escenario concreto**

1. En la familia A se modifica sin conexión la cantidad de un ingrediente de una receta planificada. También queda pendiente otro cambio independiente, por ejemplo, en la despensa.
2. Otro dispositivo modifica ese producto de la despensa.
3. Se recupera la conexión y se solicita la lista del menú de A.
4. Mientras se sincroniza, el usuario cambia a la familia B.
5. El servidor rechaza el lote completo con un 409 por el conflicto de la despensa.
6. `recoverFromConflict` descarga los cambios de A y conserva correctamente el ingrediente pendiente que nadie más modificó.
7. `Repositories.kt:1394` omite el reintento porque la familia activa ya es B.
8. `syncUntilComplete("A")` devuelve `true`. El ViewModel solicita la generación en A, donde el servidor todavía conserva la cantidad anterior.

El resultado es una lista incorrecta. Una sincronización posterior puede subir el ingrediente pendiente, pero la lista ya generada no se recalcula.

Existe una variante que afecta directamente a la prevención de duplicados. Si entre los cambios conservados está el borrado pendiente de la lista anterior de esa semana, `observeShoppingLists` la excluye mediante `deleted = 0`, aunque el servidor todavía la mantiene activa. La generación puede crear una segunda lista sin preguntar. Hasta que se confirme el borrado, ambas existen en el servidor.

También puede quedar trabajo pendiente sin cambiar de familia. Un segundo 409 termina en `Repositories.kt:1391` mediante un retorno normal.

**Evidencia técnica**

- `SyncService.java:269-294` procesa el lote dentro de una transacción.
- `Repositories.kt:295` conserva el cambio local cuando el servidor sigue en su versión base.
- `SyncRepositoryTest.kt:596-620` comprueba precisamente esa conservación de cambios independientes.
- `Repositories.kt:1176-1185` interpreta como éxito cualquier finalización normal de `pushThenPull`.
- `ShoppingListService.java:85-133` calcula los ingredientes con los datos persistidos en el servidor.

**Origen.** La política de reintento tras conflictos es anterior al sprint. La dependencia nueva consiste en utilizar su resultado como garantía suficiente para generar una lista definitiva.

**Propuesta mínima**

Aprovechar `PendingSyncDao.observePending(familyId)`, existente en `Daos.kt:387-402`, para comprobar si quedan cambios pendientes en la familia solicitada antes del POST. Si quedan, detener la generación y explicar que todavía hay cambios por sincronizar.

Puede ampliarse `hasPending` para admitir la familia explícita, conservando el comportamiento actual de sus demás consumidores. No hace falta modificar el servidor, el esquema de Room ni la política general de resolución de conflictos.

Añadir pruebas que reproduzcan:

- 409 con un ingrediente independiente pendiente y cambio de familia.
- 409 con borrado pendiente de la lista de esa semana.
- Segundo 409 durante el reintento.
- Generación posterior correcta cuando ya se han confirmado los cambios.

En los tres primeros casos debe comprobarse expresamente que no sale el POST de generación mientras persistan los cambios relevantes.

## 2. Hallazgos aplazables

### R410 — Media · Un aviso de la lista puede aparecer en otra familia si ya estaba encolado

**Localización**

- `RecetasViewModel.kt:260-265,728-730,1030`
- `RecetasApp.kt:457-467,730-734`

**Escenario concreto**

La operación termina en A mientras otro aviso ocupa el `SnackbarHost`. El mensaje de la lista queda esperando. El usuario cambia a B antes de que se muestre.

La comprobación `stillHere()` ya se realizó. El mensaje viaja mediante `_userMessage`, cuyo consumidor permanece activo al cambiar de familia. Puede acabar apareciendo en B el aviso de que la lista está hecha o de que la semana no tiene recetas.

Esto afecta también a los avisos de éxito y de lista existente enviados mediante `teller()`.

Los textos son genéricos. No he identificado una exposición del nombre de la lista, sus ingredientes ni otros datos personales mediante esta ruta. El riesgo es inducir al usuario a buscar o repetir una operación en la familia equivocada.

**Origen.** El canal general de mensajes es anterior. Su utilización para estos resultados pertenece al sprint.

**Propuesta mínima.** Emitir los avisos de la operación por un canal asociado a la familia y cancelar su presentación al cambiarla. Ya existe `_familyMessage` y un consumidor con `LaunchedEffect(activeFamilyId)`. Conservar el comportamiento de los avisos cuando hay un chat abierto.

Añadir una prueba con el consumidor ocupado, resultado de A pendiente y cambio a B antes de liberar el consumidor.

### R411 — Media · Android puede abrir Compra o preguntar mientras se muestran cambios descartados

**Localización**

- `RecetasApp.kt:514-515,728-735`
- `MenuScreen.kt:117-120`
- `DiscardedChangesDialog.kt:30-44,49-52`

**Escenario concreto**

La sincronización previa descubre un conflicto y muestra el diálogo «Cambios que no se han guardado». El usuario se encuentra todavía en el menú semanal.

Cuando termina la operación, `waiting()` puede seguir devolviendo `true`. Comprueba el apartado, la búsqueda, la semana y las opciones locales del menú. El diálogo global de cambios descartados queda fuera de dichas comprobaciones.

Puede abrirse Compra por detrás del aviso o solicitarse la elección de una lista existente mientras se está atendiendo el conflicto.

**Origen.** El diálogo global es anterior. La nueva navegación automática introduce esta interacción.

**Propuesta mínima.** Incorporar la visibilidad efectiva del diálogo global a la condición que permite abrir o preguntar. Mientras esté visible, limitarse a comunicar el resultado sin cambiar de pantalla.

Lo considero aplazable porque el diálogo de conflictos permanece protegido y los cambios descartados conservan su registro.

### R412 — Baja · El escritorio puede interrumpir una búsqueda antes de introducir el segundo carácter

**Localización**

- `MainWindow.java:104-112,209-212,489-492`
- `WeeklyMenuView.java:571-579`
- `.superpowers/revision-70r2/mutaciones/Compra12.java:43`

**Escenario concreto**

Se pide la lista y, mientras se prepara, se empieza a escribir en el buscador global. Con un solo carácter, `MainWindow` todavía mantiene el menú en el centro y `activeView` sigue siendo `"menu"`.

Si llega entonces la respuesta, `watching()` devuelve `true`. La navegación a Compra ejecuta `globalSearch.clear()` y elimina lo que se estaba escribiendo. Si ya había lista, puede aparecer la pregunta durante la escritura.

El arnés comprueba una búsqueda con `"Pan"` mediante `showSearchResults`. Esa prueba cubre la pantalla de resultados ya abierta.

**Origen.** El umbral del buscador es anterior. La interrupción mediante la generación automática es nueva.

**Propuesta mínima.** Ampliar el `BooleanSupplier` entregado a `WeeklyMenuView` para excluir, como mínimo, una búsqueda con texto pendiente. Añadir al recorrido el primer carácter introducido en el campo real.

### R413 — Baja · La evidencia de mutaciones mejora, pero sigue teniendo limitaciones de clasificación y reproducción

**Localización**

- `.superpowers/revision-70r2/mutaciones/escritorio.mjs:48-52`
- `.superpowers/revision-70r2/mutaciones/resultados.txt:126,136`
- `.superpowers/revision-70r2/mutaciones/compra12.sh:3-6`
- `.superpowers/revision-70r2/mutaciones/s1-suite.sh:3-4`

La clasificación de escritorio ha mejorado. Una excepción aislada del arnés JavaFX ya no basta para considerar detectada una mutación.

Sin embargo, la expresión que reconoce resultados Maven admite tanto `FAILURE!` como `ERROR!`. En los resultados finales aparecen dos casos concretos:

| Mutación | Resultado registrado |
|---|---|
| `crea aunque cambie` | `ERROR!`, tras 30,07 segundos |
| `R402 no lo vuelve a leer` | `ERROR!`, tras 0,042 segundos |

Ambas variantes provocan una prueba en rojo, según el criterio declarado para esta ronda. El registro resumido no permite acreditar que en esas dos se alcanzara una aserción funcional concreta.

Además, aunque ahora se incluyen las definiciones y los arneses principales, los lanzadores todavía dependen de material externo como `MemPrefs.java`, `w4-cp.txt`, `envb.sh` y `paralelo.gradle`, que no he localizado en el paquete entregado.

**Origen.** Evidencia auxiliar del sprint. Residuo de R408.

**Propuesta mínima.** Distinguir en el resumen las aserciones fallidas de los errores de ejecución y conservar el diagnóstico completo de estos últimos. Adjuntar las dependencias auxiliares restantes o documentar cómo reconstruirlas.

No invalida la evidencia oficial asociada al commit.

## 3. Dictamen de R400 a R408

| Hallazgo | Estado | Comprobación |
|---|---|---|
| R400 | **Cerrado** | `Scope` conserva la cuenta. Las dos altas y la lectura decisoria usan `api.as(scope.account())`. La prueba fuerza el cambio de identidad después de comprobar la generación. |
| R401 | **Cerrado en su escenario original** | La familia explícita se conserva al esperar el mutex y entre rondas. R409 identifica otra condición durante la recuperación de conflictos. |
| R402 | **Cerrado** | La lectura decisoria contrasta los identificadores únicos con los totales de las páginas, reintenta y falla si no obtiene un conjunto consistente. |
| R403 | **Cerrado** | `DisposableEffect` invalida la instancia abandonada. También se comprueban la semana y los selectores de platos. |
| R404 | **Cerrado** | `activeView` se actualiza al comenzar la navegación. La condición cubre el fundido de salida. |
| R405 | **Cerrado** | El `finally` libera el botón antes de emitir el aviso que puede suspenderse. |
| R406 | **Cerrado** | Comprobación y generación forman un único trabajo en segundo plano. Cambiar de apartado conserva la operación. |
| R407 | **Cerrado funcionalmente** | El aviso consulta de nuevo la receta en Room antes de comunicar que ha cambiado. |
| R408 | **Parcialmente cerrado** | Se incluyen las mutaciones y los arneses principales. Persisten los límites descritos en R413. |

## 4. Aislamiento, sincronización y alcance

### Identidad y familia

En escritorio, `AppSession.isCurrent` compara la identidad de la sesión de entrada. `accessTokenOf` y `refreshTokenOf` impiden obtener las credenciales de una entrada posterior mediante el ámbito anterior.

En Android, el `asOneSession` exterior conserva su `RequestSession` durante las sincronizaciones anidadas. `SessionCallFactory` transmite esa identidad a las peticiones y `AuthInterceptor` rechaza la sesión terminada.

**No he encontrado una ruta nueva que envíe el POST de generación con las credenciales de otra persona o dirigido a otra familia.**

Comparto la reserva H322 de Antigravity sobre `MenuRepository.loadForWeek`. La lectura preliminar del escritorio todavía utiliza la sesión del momento. La generación conserva su ámbito original. Puede abordarse en el sprint 6.2.

### Room, cursores y avisos

He seguido la propagación de `familyId` desde `syncUntilComplete` hasta la lectura de pendientes, el envío, la descarga y la aplicación de resultados.

| Elemento | Dictamen |
|---|---|
| Exclusión mutua | Se conserva el mismo `syncMutex`. |
| Pendientes y ACK | Se utiliza la familia capturada y se mantienen las comprobaciones de sesión y generación de caché. |
| Cursor | `lastSyncTimeFor` y `setLastSyncTime` utilizan la familia solicitada. |
| Escritura en Room | No he encontrado contaminación nueva entre familias por sincronizar una familia inactiva. |
| Cambios descartados | Se registran con el identificador de la familia sincronizada y se filtran para su presentación. |
| Recuperación de conflictos | **Insuficiente para garantizar la generación correcta**, según R409. |
| Avisos propios de la generación | Queda la reserva R410. |

### Escrituras anteriores del escritorio

**Ninguna de las demás escrituras necesita incorporarse a este sprint.**

`renameList`, `checkItem`, `addItem`, `updateItem`, `deleteItem` y `deleteList` conservan el riesgo anterior de utilizar la sesión disponible al ejecutar la operación. Deben tratarse en el sprint 6.2, con sus respectivas pruebas de identidad.

No ampliaría esta corrección a todas ellas.

### Carreras residuales aceptables

Mantengo como aplazables:

- Dos dispositivos que comprueban simultáneamente que no existe lista y después generan una cada uno.
- La sustitución concurrente de listas durante la paginación cuando el conjunto observado conserva el mismo total y suficientes identificadores distintos.
- La pérdida del permiso de administración mientras permanece abierta la pregunta del escritorio, con rechazo posterior del servidor.

La garantía absoluta de unicidad concurrente requiere una decisión y un mecanismo en el servidor. R409 sí puede corregirse en el cliente actual.

## 5. Reservas del sprint anterior

| Reserva | Dictamen |
|---|---|
| R396 | Corregida dentro del límite documentado de la descarga inicial de fotos. |
| R397 | Corregida. Se compara la identidad de la foto y las URL de imagen y miniatura. |
| R398 y H312 | Corregidos para la espera inicial de ingredientes y pasos y para la comprobación de existencia antes del aviso. |
| R399 | Corregida. La comparación de productos conserva el identificador. |
| H260 | La corrección evita acceder a una escena inexistente al abrir una nota durante la transición. |
| H261 | La documentación visual se ha actualizado dentro del alcance previsto. |

Permanece la limitación conocida de las fotos añadidas mientras todavía se está realizando la descarga inicial.

## 6. Calidad de las pruebas nuevas

### Pruebas que respaldan suficientemente sus afirmaciones

- **R400.** `ShoppingListRepositoryHttpTest.java:133-159` provoca la sustitución de sesión dentro de `generation()`, verifica el 401 y comprueba que el servidor simulado no recibió solicitudes.
- **R401.** `SyncRepositoryTest.kt:924-952` fuerza la espera del mutex y el corte entre rondas. Comprueba 52 solicitudes, la familia utilizada y el cursor final.
- **R402.** `ShoppingListRepositoryHttpTest.java:161-207` cubre movimientos de página, cambios en el total, agotamiento de reintentos y ámbito de la lectura.
- **R403 y R404.** Las pruebas de Compose y el recorrido JavaFX cubren la salida del menú, el regreso, la selección de platos, otra semana y las transiciones.
- **R405.** Se bloquea deliberadamente el consumidor de mensajes y se verifica la liberación repetida del botón.
- **R396 a R399.** Hay pruebas específicas de retraso de las emisiones, incorporación de fotos, sustitución de imagen e identidad de productos.

### Límites de la demostración

`MenuShoppingListTest.kt` utiliza un `SyncRepository` simulado. Su prueba de orden confirma que se invoca la sincronización antes y después del POST. No demuestra que todos los cambios pertinentes se hayan confirmado en el servidor.

La nueva prueba del mutex utiliza un escenario sin pendientes. Por ello, ambas pruebas pueden pasar aunque exista R409.

La prueba Android de cambio de cuenta comprueba la etiqueta de sesión de la petición. La garantía de rechazo se completa mediante la inspección de `AuthInterceptor`. Su alcance es diferente al de la prueba HTTP del escritorio.

En R407, la prueba del ViewModel comprueba receta existente, borrada y ausente. La prueba de interfaz sigue utilizando la desaparición de la receta antes de vaciar los pasos. Añadiría el orden inverso como refuerzo de cobertura, sin exigirlo para esta ronda.

## 7. Validación ejecutada

Revisión exclusivamente de lectura.

- Comprobado el commit solicitado y el rango desde `f8ecd1f891d2911dc645fe0e8bd7213141d316cb`.
- Revisados los cambios funcionales, las correcciones desde `d4924b7` y las dependencias directas relevantes.
- Verificado que Android y escritorio del árbol consultado coinciden con el commit revisado. Los commits posteriores del checkout afectan a coordinación y evidencia.
- Verificada la huella SHA-256 tanto del `evidencia.json` entregado como de la evidencia oficial del repositorio. Ambas coinciden con la solicitada.
- `git diff --check` del rango completo con código de salida 0.
- Consultadas las tres colas con Node 24.24.0. La revisión de Codex figura pendiente.
- Revisados los resultados de pruebas, escaneo, mutaciones y recorrido de compra.
- Revisados los controles aplicables de OWASP sobre autorización, sesión, integridad de datos y tratamiento de errores.
- `git status --porcelain --untracked-files=no` sin modificaciones versionadas listadas.

### Evidencia aportada y contrastada

He recalculado los totales a partir de las entradas individuales de `tests.txt`.

| Módulo | Pruebas | Omitidas | Fallos y errores |
|---|---:|---:|---:|
| Android | 816 | 0 | 0 |
| Escritorio | 349 | 1 | 0 |
| Total | 1.165 | 1 | 0 |

La prueba omitida pertenece a `TokenVaultTest`.

El piloto registra código de salida 0 para ambos perfiles.

**Mutaciones**

| Grupo | Primera pasada | Repetición | Resultado registrado |
|---|---:|---:|---:|
| Android, generación | 53/56 | 3/3 | 56/56 |
| Android, reservas | 14/14 | — | 14/14 |
| Escritorio | 35/38 | 3/3 | 38/38 |
| Total | 102/108 | 6/6 | 108/108 |

He contado 108 entradas `cazado` y seis escapes iniciales. La cifra concuerda con el criterio de clasificación del arnés, con la reserva R413.

`recorridos-compra.txt` contiene 95 comprobaciones `BIEN`. No he encontrado resultados `MAL` en esa salida. Las 650 comprobaciones generales quedan como evidencia declarada por el implementador, sin recuento independiente de su salida completa.

**Escaneo aportado**

- Semgrep con cinco paquetes locales y cero hallazgos.
- TruffleHog con tres coincidencias no verificadas en ejemplos de prueba y documentación.
- Cero bloqueantes registrados.

## 8. Validación no ejecutada

- Gradle, Maven, compilaciones y pruebas dinámicas, por instrucción expresa.
- Reproducción dinámica de R409 a R412.
- Reejecución de mutaciones y recorridos JavaFX.
- Semgrep y TruffleHog independientes.
- Teléfono real, Android 15 o posterior, TalkBack, versión de publicación, instalador y servidor de producción.
- El recorrido de emulador del 24 de diciembre no acredita los últimos arreglos.
- El validador `--authorship` se intentó ejecutar, pero falló con `EPERM` al crear el directorio temporal `recetas-merge-tree-*`. No lo considero superado en esta revisión.
- No está disponible `owasp-compliance-checker`. No declaro un resultado de conformidad automática.

No he modificado archivos, creado commits ni lanzado subagentes.

## 9. Condición para la ronda 3

**Única corrección exigida para aprobar: R409.**

La tercera ronda debe acreditar que la generación queda bloqueada cuando la sincronización de la familia solicitada conserva cambios pendientes capaces de alterar los ingredientes o la existencia de la lista semanal.

R410 a R413 pueden registrarse para una tarea posterior, junto con las reservas H322, H323 y H325 de Antigravity.

**Revisiones pendientes:** nueva revisión de Codex sobre R409 y la evidencia actualizada. Al cambiar el código, deberán renovarse las revisiones que exija el registro para mantener vigente la aprobación independiente.

**Cierre de ronda 2.** No recomiendo integrar este commit. Las correcciones anteriores son sustanciales y están bien orientadas. El problema restante afecta a la exactitud de la compra y a la prevención de duplicados, dos garantías centrales del sprint.
