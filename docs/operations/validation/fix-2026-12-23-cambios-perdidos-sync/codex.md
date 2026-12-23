Commit: f1d659a442abc43535c22572d69f7dff70b7fc44
Evidencia-SHA256: d4972f7c09a7461a39e9a7c87e251eb5482528e4d61bd634413f6b09de261ea3
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 2 de 3.** Revisión independiente de corrección, exclusivamente en lectura.

La segunda ronda corrige varios defectos importantes. Persisten escenarios de pérdida de cambios en despensa, notas y favoritos, además de una ventana de cancelación que invalida parcialmente la corrección de R50.

Los escenarios nuevos de este informe proceden del seguimiento estático de las transiciones de estado. No los he ejecutado en Android.

## 1. Hallazgos que impiden aprobar

### R60 — Bloqueante — Dos ediciones REST consecutivas con respuesta perdida hacen perder el borrado posterior

**Ubicación:** `Repositories.kt:109-110, 179-180, 214-219, 697-731, 904-907, 1563-1595`; `StockItemService.java:79-95`; `FamilyNoteService.java:87-93`; `SyncService.java:1122-1125`.

**Origen:** Corrección incompleta de R52 y H51. La edición REST sin control de versión es anterior. El cambio de los borrados a sincronización con versión base introduce la regresión del borrado.

El registro de una edición REST supone que la versión resultante será la versión base local más uno. Esa predicción solo es válida si el servidor sigue en la versión que conoce Room.

Los `PUT` de despensa y notas no comprueban esa condición.

**Escenario reproducible por inspección:**

| Paso | Room | Servidor | `sent_changes` |
|---|---|---|---|
| Estado inicial | 2, v3 | 2, v3 | Vacío |
| Editar a 5, llega el PUT y se pierde la respuesta | 5, −3 | 5, v4 | 5, v4 |
| Editar a 7, llega el PUT y vuelve a perderse la respuesta | 7, −3 | 7, v5 | 5, v4 y 7, v4 |
| Borrar antes de sincronizar | Borrado, −3 | 7, v5 | Sin cambios |
| Subir | Base 3 | 409 | Sin coincidencia con v5 |
| Recuperar el conflicto | 7, v5, activo | 7, v5 | Se limpia |

La segunda edición conserva `-3` mediante `dirtyVersion`. Su huella se registra para v4, aunque el servidor acaba de guardar v5.

Durante la recuperación del 409, `sentFromHere` devuelve `false` y `mergePulled` acepta la fila activa remota. El borrado desaparece sin que haya intervenido otra persona.

El mismo problema aparece cuando Room conoce v3, otra persona ya dejó v4 y el primer PUT propio escribe v5 sin devolver respuesta.

**Propuesta mínima:** impedir un segundo PUT sin control de versión sobre una fila que ya tiene una edición de resultado incierto. Guardar esa modificación en Room y resolverla por la vía de sincronización con versión base. Para el primer PUT sobre una copia desactualizada, revisar igualmente cómo se obtiene una base fiable.

Añadir pruebas separadas para despensa y notas con dos PUT aceptados sin respuesta, seguidos de edición y de borrado. No ampliar indiscriminadamente las versiones aceptadas por la huella, porque reabriría R51.

### R61 — Alta — Una respuesta REST tardía sobrescribe un borrado posterior guardado en Room

**Ubicación:** `Repositories.kt:703-718, 724-732, 1566-1578, 1587-1595`; `RecetasViewModel.kt:1021-1040, 1052-1066`; `StockScreens.kt:120-132`; `NotesScreens.kt:106-119`.

**Origen:** La escritura incondicional del resultado REST ya existía. La pérdida del nuevo borrado pendiente es una regresión de su interacción con esta tarea.

La respuesta satisfactoria de `api.updateStockItem` o `api.updateNote` se escribe directamente con `upsertAll`, sin reconciliarla con el estado actual de Room.

La pantalla cierra el formulario nada más lanzar la actualización. El usuario puede volver a seleccionar la fila y borrarla mientras la petición anterior sigue en vuelo.

**Escenario concreto:**

1. El usuario edita una nota de v3. El servidor guarda v4 y se retrasa la respuesta.
2. El usuario borra la nota. Room conserva `deleted=true, syncVersion=-3`.
3. Llega la respuesta del PUT antes de que `syncSoon` lea el lote, por ejemplo, mientras otra sincronización mantiene ocupado el mutex.
4. `upsertAll(dto.toEntity())` sustituye el borrado por la nota activa v4.
5. La sincronización ya no encuentra el borrado pendiente.

Existe una segunda variante si el borrado se intenta subir antes de la respuesta REST. El servidor contesta 409 y todavía no existe la huella, porque la edición REST solo se registra en el `catch`.

La comprobación de sesión que protege `applyAcks` tampoco se aplica a estas respuestas REST.

**Propuesta mínima:** registrar la intención de edición antes de enviar el PUT y reconciliar su respuesta dentro de una transacción, comprobando la sesión y la fila actual. Si entretanto se ha borrado, conservar el borrado sobre la versión confirmada. Coordinar también esta operación con la recuperación de conflictos.

Añadir pruebas deterministas que controlen la llegada del PUT, el borrado y la lectura del lote en ambos órdenes.

### R62 — Alta — La cancelación puede conservar la huella de un envío rechazado

**Ubicación:** `Repositories.kt:1152-1169`; `Daos.kt:390-396`.

**Origen:** Introducido por la gestión de huellas de esta tarea. Corrección incompleta de R50.

El orden actual es:

1. `rememberSent` inserta las huellas.
2. Se comprueba `ensureActive()`.
3. Se ejecuta la llamada HTTP dentro de `NonCancellable`.
4. Si falla, se vuelve a comprobar `ensureActive()`.
5. Después se eliminan las huellas de un rechazo 4xx.

Hay dos ventanas relevantes:

- Cancelación después de registrar las huellas y antes de enviar la petición.
- Cancelación durante la llamada HTTP que finalmente devuelve un 400, 403 o 409. Al entrar en el `catch`, `ensureActive()` lanza la cancelación antes de ejecutar `forget(remembered)`.

En la segunda ventana se conoce el rechazo del servidor, pero queda registrado como envío incierto.

**Escenario concreto:**

1. Se intenta marcar un producto de la compra sobre v3.
2. WorkManager cancela el trabajo durante la petición.
3. El servidor rechaza el lote con 400.
4. La huella correspondiente a marcado/v4 permanece en Room.
5. Otra persona marca realmente el producto, dejándolo en v4.
6. El usuario local lo desmarca antes de recuperar el conflicto.
7. La descarga puede reconocer el marcado ajeno como propio y permitir que la desmarcación local lo sobrescriba.

La coincidencia ya no pertenece al residuo inevitable de una petición cuyo resultado se desconoce. En este caso sí se recibió el rechazo.

**Propuesta mínima:** realizar la limpieza de las inserciones de este intento dentro de la sección no cancelable, antes de propagar la cancelación. Cubrir también la cancelación anterior al envío sin eliminar huellas de intentos anteriores.

Añadir pruebas de cancelación antes del envío y durante una respuesta 400/409, incluyendo una huella anterior que deba sobrevivir.

### R63 — Alta — La comparación horaria sigue pudiendo borrar un favorito posterior de otra persona aunque se conozca la versión esperada

**Ubicación:** `Repositories.kt:892-900, 928-934`; `ConcurrentEditSyncTest.kt:602-632`.

**Origen:** Introducido por la reconciliación de favoritos de esta tarea. La corrección de R53 resuelve el caso original, pero mantiene una vía alternativa incorrecta.

`unmarkedAfterwards` admite la retirada si coincide la versión esperada **o** si la hora local de retirada es posterior a la hora remota.

La comparación horaria también se ejecuta cuando existe una huella para ese favorito y la versión recibida contradice expresamente la predicción.

**Escenario concreto:**

1. El favorito conocido está quitado en v2.
2. El usuario vuelve a marcarlo y lo quita durante la subida.
3. Se registra v3 como resultado esperado. La subida llega y se pierde su respuesta.
4. Otra persona lo quita y vuelve a marcar, dejando v5.
5. El reloj del móvil local está adelantado respecto al servidor.
6. La descarga trae v5 con una hora inferior a la retirada local.
7. La comparación de versión falla correctamente, pero la comparación horaria devuelve `true`. Se genera un borrado pendiente sobre v5.

La sincronización siguiente puede borrar el favorito que acaba de recuperar otra persona.

El residuo declarado limita la dependencia de los relojes a favoritos desconocidos localmente. La condición implementada tiene un alcance mayor.

La prueba de las líneas 614-620 proporciona una fecha remota posterior. Por ello no descubre esta variante.

**Propuesta mínima:** cuando haya una predicción aplicable al favorito local, resolver mediante la versión. Reservar la comparación horaria para cuando no exista esa información. Añadir una prueba con v3 esperada, v5 recibida y reloj local adelantado.

### R64 — Alta — La huella de una nota omite su asociación con la receta

**Ubicación:** `Repositories.kt:156-175, 217-219, 1081-1086, 1566-1578`; `ApiDtos.kt:449-457, 472-477`; `FamilyNoteEntity.java:138-145`; `SyncService.java:1002-1019`.

**Origen:** El tratamiento diferente de `recipeId` entre REST y sincronización es anterior. Su omisión en el nuevo reconocimiento de escrituras propias se introduce en esta tarea.

La huella de `FamilyNoteEntity` incluye únicamente título, cuerpo y estado fijado. El contrato de sincronización también envía `recipeId`, y el servidor permite actualizarlo.

**Escenario concreto:**

1. Una nota v3 está asociada a la receta A.
2. Se intenta enviar una edición que conserva la asociación A, pero la petición no llega.
3. Otra persona guarda en v4 el mismo título, cuerpo y estado fijado, asociando la nota a la receta B.
4. Localmente se modifica después el cuerpo o se elimina la nota.
5. La descarga de v4 coincide con la huella guardada, aunque la asociación es distinta.
6. `mergePulled` conserva el cambio local sobre v4. El reintento puede restaurar A o borrar la nota modificada por la otra persona.

No se trata de contenido idéntico. Existe una diferencia comprobable en un campo que el servidor admite y devuelve.

Además, el PUT de `FamilyNoteRepository.update` construye `UpdateNoteRequestDto` sin `recipeId`, cuyo valor predeterminado es `null`. El estado local del `catch` conserva la asociación anterior. Añadir simplemente `recipeId` al resumen sin corregir esta divergencia produciría falsos negativos.

**Propuesta mínima:** incluir la asociación en la representación canónica de la nota y calcular la huella a partir de los valores efectivamente enviados por cada vía. Definir explícitamente si editar una nota conserva su asociación y aplicar esa decisión en REST y sincronización.

Añadir pruebas con dos recetas distintas y con una asociación que pasa a `null`.

## 2. Hallazgos que pueden pasar a una tarea posterior

### R65 — Media — La prueba denominada cierre de aplicación mantiene abierta la misma base en memoria

**Ubicación:** `RecipeSaveTest.kt:55-58, 174-186`.

**Origen:** Evidencia de esta tarea.

La prueba `lo editado tras una respuesta perdida no se pierde aunque se cierre la aplicacion` crea otro `SyncRepository` utilizando la misma instancia de Room, construida con `inMemoryDatabaseBuilder`.

Demuestra que la recuperación no depende de campos en memoria del repositorio. No demuestra el cierre y reapertura de la base ni la terminación de la aplicación.

El diseño persiste las huellas en Room, lo cual es favorable. No he encontrado un defecto de persistencia en la definición de la tabla.

**Propuesta mínima:** ajustar el nombre y la descripción de la prueba o utilizar una base en disco, cerrarla y volver a abrirla después de la respuesta perdida. Añadir posteriormente una comprobación de terminación real del proceso.

### R66 — Baja — El coste de las consultas y de la búsqueda de huellas sigue creciendo con el volumen pendiente

**Ubicación:** `Daos.kt:79-84, 119-124, 290-292, 398-414`; `Repositories.kt:851-883, 895-906, 928-939, 1285-1286`.

**Origen:** Introducido por esta tarea. Continúa parte de R55.

La comprobación `sent.isNotEmpty()` evita ejecutar `forgetSettled` cuando no hay huellas en la familia. Es una mejora válida.

Quedan los siguientes costes:

- `forgetSettled` consulta ocho tablas mediante `UNION ALL`, sin limitar las subconsultas por familia.
- `sentFromHere` filtra la lista completa de huellas para cada fila candidata.
- Cada receta borrada ejecuta cuatro operaciones sobre ingredientes y pasos.
- `remarkedFavorites` consulta los favoritos retirados por cada alta local.
- El esquema exportado no incorpora índices para los nuevos recorridos por `recipeId` y `familyId`.

No he medido latencia ni planes de ejecución. No considero justificado añadir índices sin medición.

**Propuesta mínima:** agrupar las huellas en memoria por identificador y versión, agrupar la limpieza de contenido por lotes y medir con una base representativa.

## 3. Estado individual de los hallazgos de la ronda 1

| ID | Estado | Comprobación |
|---|---|---|
| **R50** | **Parcialmente resuelto** | `INSERT IGNORE` y el resultado de inserción permiten retirar únicamente las huellas nuevas del intento rechazado. Persiste la cancelación de R62. |
| **R51** | **Resuelto** | La clave incluye `resultVersion` y `sentFromHere` exige coincidencia de versión. Una huella de v4 no reconoce por sí sola el mismo contenido en v6. |
| **R52** | **Parcialmente resuelto** | El PUT aceptado sin respuesta sobre una base actual queda cubierto si el `catch` termina antes del siguiente cambio. Persisten R60 y R61. |
| **R53** | **Resuelto en el escenario original** | Una retirada anterior a la recepción de la subida reconoce la recuperación esperada del favorito. R63 afecta al tratamiento de versiones posteriores. |
| **R54** | **Resuelto** | Tres estados iniciales, siete acciones y longitud tres producen 1.029 secuencias. Existe la acción combinada de retirada y respuesta perdida. |
| **R55** | **Parcialmente resuelto** | Se evita la limpieza cuando no hay huellas. El procesamiento por lotes y los costes restantes quedan pendientes en R66. |
| **H50** | **Resuelto en el alcance solicitado** | Las cuatro acciones llaman a `syncSoon` y tienen tratamiento de 403. Sigue existiendo la ventana de cierre de sesión previamente declarada. |
| **H51** | **Parcialmente resuelto** | Coincide con R52. La primera edición REST incierta se registra, con las limitaciones de R60 y R61. |
| **H52** | **Resuelto** | La versión esperada forma parte de la clave y de la comprobación de procedencia. |
| **H53** | **Resuelto** | El recuento actual y el generador coinciden. El servidor simulado utiliza la hora real con avance mínimo monotónico. |

## 4. Comprobaciones favorables y riesgos residuales

### Migración de Room 4 a 5

He comparado las entidades exportadas en `4.json` y `5.json`. La única entidad añadida es `sent_changes`. Las definiciones de las tablas anteriores se conservan.

Existe correspondencia entre:

- `AppContainer.kt:99-102, 128-132`.
- `Entities.kt:155-156`.
- `RecetasDatabase.kt:18-21, 36`.
- La definición exportada en `5.json`.

La clave primaria es `(id, resultVersion, content)`. Las cuatro columnas son obligatorias y sus tipos son coherentes.

`UpgradeSyncTest.kt:199-234` construye una base de versión 4 desde el esquema exportado y la abre mediante `AppContainer.openDatabase`. Comprueba la conservación de una fila pendiente y su recuperación sobre otra versión.

La corrección de la migración existente resulta coherente con la premisa de que Room 5 todavía no se ha publicado.

**Sin hallazgo bloqueante en la migración por inspección estática.** No he ejecutado la migración.

### Transacciones y contenido de recetas

`readPendingBatch` obtiene las colas dentro de una misma transacción. `applyPullPage` y `applyAcks` realizan conjuntamente la lectura del estado actual y la escritura reconciliada.

La retirada de contenido de recetas borradas se aplica después de escribir los ingredientes y pasos recibidos en la misma respuesta. Los elementos con versión cero se eliminan y los confirmados quedan marcados como borrados.

`Daos.kt:60-73` excluye de las sugerencias y de los pendientes los ingredientes de recetas borradas. Los pasos mantienen el mismo criterio para los pendientes.

La separación entre contenido activo y borrados pendientes es coherente con el tratamiento del servidor. No he identificado una regresión adicional demostrable en H27, R35 o H37 dentro de las rutas revisadas.

### Normalización y reconocimiento del contenido

`Repositories.kt:156-175` utiliza un orden explícito por tipo de entidad y codifica la longitud de los campos, evitando ambigüedades por concatenación.

La prueba `ConcurrentEditSyncTest.kt:198-219` cubre espacios ordinarios, texto opcional vacío y redondeo de `1.23456` a `1.235`.

Persisten dos límites:

- Kotlin `trim()` y Java `String.trim()` no eliminan exactamente el mismo conjunto de caracteres. No he verificado exhaustivamente los espacios Unicode frente a la persistencia real.
- La asociación de las notas sí constituye una diferencia funcional comprobable, recogida en R64.

El caso declarado de dos escrituras realmente idénticas sobre la misma versión sigue siendo indistinguible sin información adicional del servidor.

### Cuándo se eliminan las huellas

La estrategia actual conserva correctamente una huella anterior cuando un intento posterior idéntico recibe un rechazo, siempre que se complete la limpieza.

Después de una confirmación, las huellas permanecen hasta una descarga que ejecute `forgetSettled`. Si la fila sigue pendiente, pueden permanecer huellas de versiones antiguas. La comprobación de `resultVersion` impide su reutilización ordinaria sobre versiones posteriores.

El problema de cancelación se recoge en R62.

### Sesión, familia y cierre de la aplicación

La sincronización captura la familia y comprueba usuario y generación de caché dentro de las transacciones principales. La limpieza mediante `clearAllTables()` comprende la nueva tabla.

El cambio de familia mantiene el cursor separado y no he encontrado en las nuevas consultas una ruta demostrada de escritura de datos de una familia en otra.

Quedan riesgos conocidos:

- `syncSoon` inicia trabajo asíncrono. El mensaje de eliminación puede mostrarse antes de la confirmación del servidor.
- `RecetasViewModel.kt:234-260` elimina la caché al cerrar sesión, incluidos los cambios todavía pendientes.
- Un cambio de familia puede aplazar la subida de la familia anterior.
- La vía REST de edición conserva escrituras tardías sin las comprobaciones de generación utilizadas por la sincronización.
- Una terminación del proceso después de que llegue el PUT y antes de registrar su fallo impide que se ejecute el `catch` correspondiente.

El tratamiento general de pendientes al cambiar de sesión o familia puede continuar en 6.2. La coordinación de las ediciones REST con los borrados de esta tarea debe resolverse antes de aprobar.

### Rechazos 400 y conflictos 409

La recuperación mantiene un reintento limitado y evita repetir inmediatamente un lote idéntico rechazado con 400.

La comprobación de versiones sigue evitando que un conflicto ordinario sobrescriba automáticamente cambios remotos con contenido distinto. R60, R61, R62 y R64 describen excepciones concretas a las garantías pretendidas.

El bloqueo de todo el lote por una fila inválida es anterior y permanece fuera de la corrección actual.

## 5. Validación ejecutada

- Comprobación de los identificadores de Git y del rango solicitado.
- Comparación de `diff-tarea.patch` con `git diff aea0fb2 f1d659a -- android`. Coinciden tras normalizar los finales de línea.
- Comparación de `diff-ronda2.patch` con `git diff 1762825 f1d659a -- android`. Coinciden con la misma normalización.
- Comprobación de que el HEAD local `834eda0` conserva el código Android y backend del commit revisado.
- Verificación SHA-256 de `evidencia.json` y de la evidencia versionada. Ambas coinciden con la huella solicitada.
- Comparación estructural de los esquemas exportados de Room 4 y 5.
- Inspección de las rutas de edición, borrado, favoritos, registro de envíos, recuperación de conflictos, sesión y migración.
- Contraste con la implementación del servidor de versiones, actualización REST, recuperación de favoritos y asociaciones de notas.
- Revisión de las pruebas relevantes y del generador de secuencias.
- Consulta de las tres colas de revisión con Node `v24.24.0`.

### Evidencia aportada por el implementador

| Evidencia | Resultado documentado |
|---|---|
| `evidencia.json` | Perfil Android, código de salida 0, 140.492 ms |
| `tests.txt` | 339 pruebas, 0 omitidas, 0 fallos, 0 errores |
| `scan.txt` | Semgrep sin hallazgos. TruffleHog con tres coincidencias no verificadas y sin bloqueantes |
| Secuencias incluidas en la suite | 1.029, coherentes con el generador |
| Secuencias de longitud cuatro | 7.203 declaradas fuera de la suite |
| APK de depuración | Compilación declarada por el implementador |
| Mutaciones deliberadas | 34 declaradas por el implementador |

Las dos últimas ejecuciones extraordinarias de pruebas y mutaciones no se pueden reconstruir individualmente a partir de `tests.txt`.

### Validación de gobernanza incompleta

`validate-review-ledger.mjs --authorship` terminó con `EPERM` al intentar crear un directorio temporal `recetas-merge-tree-*`.

No considero ejecutada satisfactoriamente esa validación. Las consultas `--pending` sí terminaron.

## 6. Validación no ejecutada

- Gradle, por instrucción expresa.
- Compilación de APK de depuración o release.
- Reproducción dinámica de R60 a R64.
- Ejecución independiente de las 339 pruebas, las 7.203 secuencias extraordinarias o las mutaciones.
- Emulador con el código de la segunda ronda.
- Actualización desde una instalación publicada de 1.5.0.
- Móvil real, cierre efectivo del proceso y reapertura de la base.
- Medición de consultas y planes de ejecución SQLite.
- Ejecución independiente de Semgrep y TruffleHog.
- `owasp-compliance-checker`, no disponible en este entorno. He aplicado los criterios pertinentes de `owasp-security` al tratamiento de sesión, familia y datos locales. No emito certificación de cumplimiento OWASP.
- iOS, excluido expresamente.

No he modificado archivos, realizado commits, actualizado el registro ni lanzado subagentes.

## 7. Decisión de cierre

**Impiden aprobar R60, R61, R62, R63 y R64.**

Recomiendo resolverlos antes de solicitar la tercera ronda, con pruebas que reproduzcan cada orden de ejecución descrito. R60 y R61 merecen especial prioridad porque permiten perder un borrado sin intervención de otro miembro de la familia.

**Pueden aplazarse** R65, R66, el aviso general de conflictos de R31 y R33, la gestión de pendientes al cerrar sesión o cambiar de familia de 6.2 y los defectos anteriores declarados de creación REST y rechazo de lotes inválidos.

**Revisiones pendientes:** Google Antigravity, ronda 2, diseño y riesgo según el registro consultado. Codex, ronda 3 de corrección, después de resolver los hallazgos y generar evidencia vigente.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

La tarea H permanece sin aprobación. No recomiendo integrarla en `main` en su estado actual.
