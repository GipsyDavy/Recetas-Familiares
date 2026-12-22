Commit: 0127e94016598bf6f1e6abe2326d29cce65ba57e
Evidencia-SHA256: c5ff84ee043f9805a523e2ccce0821c832d4358bfa9c14c9529c3bbd461d5532
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-22-lista-compra-main`  
**Ronda:** 2  
**Ámbito:** corrección, persistencia y sincronización.  
**Rango:** `e9bb55a48c6318f0291d2f5cda558bf6fab38279..0127e94016598bf6f1e6abe2326d29cce65ba57e`

## 1. Resumen ejecutivo

Las cinco correcciones solicitadas resuelven las secuencias concretas identificadas en la ronda 1.

Sin embargo, la revisión ampliada de la versión cero identifica dos problemas de integridad y progreso que impiden emitir un veredicto favorable. Ambos proceden de una ambigüedad preexistente entre las copias sincronizadas y las modificaciones locales. La nueva recuperación de conflictos y la retención del cursor siguen expuestas a ella.

| Severidad | Hallazgo | Estado |
|---|---|---|
| Alta | H7. Una copia REST limpia con versión cero puede sobrescribir cambios ajenos y restaurar filas borradas | Bloqueante |
| Alta | H8. Un cliente `MEMBER` puede quedar retenido indefinidamente ante una copia REST de versión cero | Bloqueante |
| Media | H9. Escritorio sigue sin poder completar una descarga superior a 50 páginas | Reserva preexistente |
| Media | H4. Compatibilidad con Android publicado | Reserva documentada |

No atribuyo a esta corrección la introducción original de todos estos comportamientos. Distingo expresamente los problemas heredados de las consecuencias del mecanismo nuevo.

## 2. Estado de los hallazgos de la ronda 1

### H1. Alta — Pérdida de ediciones pendientes con versión cero

**RESUELTA para la secuencia comunicada.**

Archivos comprobados:

- `Repositories.kt:681-707`
- `SyncRepositoryRoomTest.kt:69-86,148-159`

La nueva comparación obtiene la versión base local mediante la negación de `syncVersion`. Una versión local cero conserva una base comparable con la versión remota cero.

Cuando ambas coinciden, `mergeable` conserva la edición local sin activar `skippedPending`. Esto funciona tanto en la recuperación incremental como en la recuperación desde el principio.

Las pruebas nuevas utilizan Room y comprueban el contenido del siguiente envío de despensa y notas.

La corrección es adecuada para el conflicto independiente que motivó H1. Persiste una limitación distinta, desarrollada en H7.

### H2. Alta — Retención indefinida por ingredientes y pasos con versión cero

**RESUELTA para ingredientes y pasos de recetas sincronizadas.**

Archivos comprobados:

- `Daos.kt:58-65,86-93`
- `Repositories.kt:688-701,781-806`
- `SyncRepositoryRoomTest.kt:89-118`

Las consultas nuevas exigen que la receta también tenga una versión pendiente.

Un ingrediente o paso con versión cero perteneciente a una receta con versión positiva deja de considerarse pendiente. Por tanto, su recepción repetida no retiene el cursor y su borrado remoto puede aplicarse.

La prueba realiza tres sincronizaciones consecutivas, comprueba los cursores solicitados y verifica que no se realiza ningún envío.

También existe una prueba específica del borrado remoto de un ingrediente.

La misma garantía todavía falla en otros dominios bajo determinadas condiciones de permisos, como explico en H8.

### H3. Alta — Pérdida de cambios durante descargas prolongadas

**RESUELTA en Android y escritorio para el problema temporal identificado.**

Archivos comprobados:

- `SyncService.java:121-129,181-204`
- Android `Repositories.kt:620-653`
- Escritorio `SyncRepository.java:78-104`
- `SyncRepositoryTest.kt:151-194`
- `SyncRepositoryPagingTest.java:47-64`

Ambos clientes conservan el primer `serverTime` de la descarga.

Android además limita el avance parcial al alcanzar el máximo de páginas mediante el menor de estos dos instantes:

- El último `nextSince` recibido.
- El `serverTime` de la primera página.

La comparación utiliza `Instant.parse`, evitando depender del orden lexicográfico de las fechas.

| Situación | Resultado Android | Evaluación |
|---|---|---|
| Descarga completa | Primer `serverTime` | Correcto |
| Corte con `nextSince` anterior | `nextSince` | Correcto |
| Corte con `nextSince` posterior | Primer `serverTime` | Correcto |
| Conflicto pendiente protegido | Conserva el cursor anterior | Correcto si el conflicto puede resolverse |
| Interrupción antes del corte | Conserva el cursor anterior | Correcto |

El riesgo residual de confirmaciones superiores al margen temporal permanece.

El problema de progreso de escritorio al alcanzar el límite se recoge separadamente en H9.

iOS queda expresamente fuera de esta revisión.

### H4. Media — Compatibilidad con Android publicado

**RESERVA VIGENTE Y DOCUMENTADA.**

`CONTINUAR.md:7356-7362` reconoce la exposición de los clientes anteriores.

El incremento de filas repetidas durante los 30 segundos afecta a versiones publicadas que todavía recuperan los conflictos sin conservar todos los pendientes. También permanece en los clientes publicados el problema del último cursor de una descarga paginada.

La corrección del código nuevo no modifica los binarios ya distribuidos.

### H5. Media — Consulta de la caché fuera del hilo JavaFX

**RESUELTA.**

Archivos comprobados:

- `ShoppingListView.java:138-150`
- `ShoppingListView.java:193-235`
- `ShoppingListView.java:577-587`

La consulta `stockLoaded()` se realiza antes de iniciar el hilo virtual, tanto al crear una lista como al abrir su detalle.

La creación utiliza el callback `setOnSucceeded` de JavaFX. La aplicación del resultado de la carga de despensa vuelve al hilo de JavaFX mediante `Platform.runLater`.

Se mantienen las comprobaciones de generación y de caché vacía antes de sustituir su contenido.

No he ejecutado la interfaz.

### H6. Baja — Aserciones incompletas en renombrados concurrentes

**RESUELTA.**

Archivo comprobado:

- `SyncControllerTest.java:569,617,660-668`

Las dos pruebas invocan `assertItemSaved(itemId)` después de comprobar el estado de la lista.

La comprobación consulta directamente el producto en la base de datos y exige:

- Nombre `Pan integral`.
- `checked = true`.
- `sync_version = 2`.

Esto cubre el defecto de las pruebas originales.

## 3. Hallazgos de la ronda 2

### H7. Alta — Una copia REST limpia con versión cero puede sobrescribir cambios ajenos y restaurar filas borradas

**BLOQUEANTE.**

**Archivos afectados**

- Android `Daos.kt:106-113,269-273`.
- Android `Repositories.kt:132-137,681-707,759-764,808-823,1372-1376,1401-1405`.
- Backend `StockItemService.java:53-69`.
- Backend `StockItemEntity.java:56-57,100-108,163-192`.
- Backend `FamilyNoteEntity.java:61-83,134-154`.
- Backend `SyncService.java:571-605,858-884,987-990`.

#### Causa

Android continúa utilizando la misma representación para dos estados diferentes:

1. Una fila creada o modificada localmente que debe subirse.
2. Una copia limpia del servidor creada mediante REST con versión inicial cero.

El servidor puede generar esa segunda situación en despensa y notas.

Los mapeadores conservan la versión cero. Las consultas `findPendingCreate` seleccionan todas las filas activas con `syncVersion <= 0`, incluso cuando el usuario nunca las ha modificado.

Posteriormente, `pushBaseVersion(0)` devuelve `null`.

En el servidor, `requireNoConflict` únicamente compara las versiones cuando la base recibida es distinta de `null`.

Además, `StockItemEntity.update()` y `FamilyNoteEntity.update()` eliminan la marca de borrado al actualizar una entidad existente.

#### Secuencia de pérdida

1. Un miembro crea mediante REST un producto de despensa con versión cero y cantidad 1.
2. Android descarga esa fila y la guarda sin modificarla.
3. Otro miembro cambia la cantidad a 5 o borra el producto. Su versión pasa a 1.
4. Android ejecuta `pushThenPull()`.
5. La copia limpia entra en `pendingStock` por conservar la versión cero.
6. Android envía la cantidad 1, con `baseSyncVersion = null` y `deleted = false`.
7. El servidor omite la comparación de versiones y actualiza la entidad.

El resultado puede ser la pérdida de la cantidad 5 o la restauración de un producto que otro miembro ya había borrado.

Existe una secuencia equivalente para notas familiares.

No hace falta que el usuario de Android haya realizado una edición local.

#### Relación con esta tarea

La representación ambigua y el envío sin base ya existían en el commit inicial del rango. Lo he comprobado comparando `Repositories.kt` y `SyncService.java` con `e9bb55a`.

La corrección de esta ronda protege adecuadamente el cero durante la recuperación de un 409 independiente. Sin embargo, la descarga completa de recuperación también incorpora copias REST de versión cero a Room y las deja expuestas al siguiente envío.

El problema excede la reserva genérica de que existen altas REST de despensa con versión cero. La consecuencia concreta es una escritura involuntaria capaz de deshacer modificaciones familiares.

Las pruebas nuevas verifican que sobreviva una edición auténtica. Falta comprobar que una copia limpia no termine convirtiéndose en una escritura.

#### Propuesta mínima

Diferenciar las copias sincronizadas de versión cero de las modificaciones locales reales en los dominios afectados.

La solución debe conservar estas propiedades:

- Una copia limpia recibida del servidor no entra en el siguiente envío.
- Una edición local sobre una copia remota de versión cero conserva una base conocida igual a cero.
- Un alta local genuina mantiene el tratamiento necesario para crearla.
- Una modificación o un borrado remoto posterior no puede sobrescribirse mediante el reenvío automático de una copia limpia.

Añadir pruebas con Room y servidor para las siguientes secuencias:

1. Descarga de una copia limpia de versión cero y nueva sincronización sin cambios locales.
2. Modificación remota entre ambas sincronizaciones.
3. Borrado remoto entre ambas sincronizaciones.
4. Recuperación completa por un 409 de compra seguida de una sincronización ordinaria.

No recomendaría resolverlo convirtiendo indiscriminadamente todas las versiones cero existentes en copias limpias. Eso podría eliminar pendientes auténticos.

### H8. Alta — El cursor puede quedar retenido indefinidamente para un `MEMBER`

**BLOQUEANTE.**

**Archivos afectados**

- Android `Daos.kt:106-113,269-273`.
- Android `Repositories.kt:632-650,681-707,759-764,859-866,884-898`.
- Android `SyncWorker.kt:23-32`.
- Backend `SyncService.java:121-129,259-261,460-467`.

#### Causa

La recuperación del cursor presupone que una fila pendiente en conflicto podrá provocar un 409 que permita resolverla.

Un `MEMBER` tiene permiso de lectura, pero el servidor exige `OWNER` o `ADMIN` para ejecutar el envío.

Las copias limpias de versión cero descritas en H7 provocan que `nothingToPush` sea falso, incluso para ese miembro de solo lectura.

El servidor responde 403. El cliente realiza entonces una descarga protegida y relanza la excepción.

Si la versión remota ya cambió, `mergeable` conserva la copia local y activa `skippedPending`. El cursor tampoco avanza.

#### Secuencia de falta de progreso

1. Un `MEMBER` descarga un producto de despensa REST con versión cero.
2. Otro miembro modifica o borra ese producto.
3. La siguiente sincronización intenta enviar la copia local sin que exista una modificación propia.
4. El servidor responde 403.
5. La descarga protegida recibe la versión remota 1.
6. La base local cero difiere de 1. El cliente conserva la copia anterior y retiene el cursor.
7. El worker devuelve `Result.retry()`.
8. La sincronización siguiente repite la misma secuencia.

El cliente carece de una vía ordinaria para alcanzar el 409 que resolvería ese supuesto conflicto.

El efecto puede mantenerse aunque no se produzca ninguna escritura adicional. Si la descarga supera el límite de páginas y la fila aparece antes del corte, tampoco se guarda avance parcial.

Esto puede bloquear la recepción de las páginas posteriores de otros dominios.

#### Relación con esta tarea

La consideración de las copias cero como pendientes es heredada. La nueva lógica de retención del cursor añade una consecuencia de progreso que afecta directamente al mecanismo revisado.

La corrección de H2 elimina esta situación para ingredientes y pasos de recetas sincronizadas. No la elimina para las copias REST limpias de despensa y notas.

La prueba `SyncRepositoryTest.kt:436` comprueba la descarga ante un 403 y la propagación del error, pero no demuestra progreso en sincronizaciones sucesivas con una base Room real y una copia de versión cero.

#### Propuesta mínima

Corregir la clasificación de pendientes de H7 y comprobar que las copias limpias del servidor no obligan a realizar un envío.

Añadir una prueba de integración con Room que reproduzca:

- Usuario `MEMBER`.
- Copia limpia de versión cero.
- Modificación y borrado remoto en sincronizaciones sucesivas.
- Ausencia de envíos innecesarios.
- Aplicación de la fila remota y avance del cursor.
- Continuación correcta al alcanzar el límite de páginas.

No recomiendo desactivar globalmente la protección de pendientes ante un 403. Una cuenta que perdió permisos puede conservar modificaciones locales auténticas cuya eliminación requeriría una decisión distinta.

### H9. Media — Escritorio no conserva avance parcial al superar 50 páginas

**RESERVA DE PROGRESO PREEXISTENTE.**

**Archivos afectados**

- Escritorio `SyncRepository.java:17-18,51-68,78-104`.
- Escritorio `SyncRepositoryPagingTest.java:58-64`.

El nuevo método `download()` conserva correctamente el primer `serverTime`, pero únicamente asigna `accumulator.cursor` cuando recibe `hasMore = false`.

Si la página 50 devuelve `hasMore = true` con un `nextSince` válido y progresivo, el bucle termina sin guardar ningún avance.

`pull()` aplica las filas acumuladas y conserva el cursor anterior.

La descarga siguiente comienza en el mismo sitio. Con un conjunto estable que necesite más de 50 páginas, puede repetirse indefinidamente la primera parte.

El comportamiento ya existía antes de esta corrección. La extracción de `download()` lo mantiene.

La prueba nueva `unaDescargaIncompletaNoTieneCursor` cubre una respuesta con cursor repetido. No cubre el agotamiento del límite con 50 cursores distintos y válidos.

#### Propuesta mínima

Distinguir entre dos situaciones:

- Cursor ausente, inválido o repetido. Conservar el comportamiento defensivo actual.
- Agotamiento del límite con avance válido. Conservar un punto de reanudación seguro, acotado por el primer `serverTime`, después de aplicar correctamente los datos.

Añadir una prueba con 51 páginas y una segunda descarga que alcance las filas restantes.

Lo clasifico como reserva Media porque requiere un volumen considerable, es anterior al cambio y la corrección temporal de H3 funciona para las descargas que sí terminan.

## 4. Persistencia y mezcla de pendientes

### Compra en Android

He revisado las rutas de `mergePulledShopping`, la reconciliación de ACK y las colas de borrado.

| Estado local | Estado remoto | Comportamiento observado |
|---|---|---|
| Pendiente con base conocida | Misma versión | Conserva la modificación sin retener el cursor |
| Pendiente con base conocida | Versión diferente, descarga protegida | Conserva el pendiente y retiene el cursor |
| Pendiente con base conocida | Versión diferente, recuperación 409 | Aplica el servidor |
| Alta sin confirmar | Fila remota activa | Conserva la intención local y adopta la base remota |
| Alta sin confirmar | Fila remota borrada | Aplica el borrado |
| Copia antigua modificada | Fila remota activa | Reasienta la modificación sobre la versión recibida |
| Copia antigua modificada | Fila remota borrada | Respeta el borrado |
| Lista borrada confirmada | Productos pendientes | Liquida los productos dependientes |

Referencias principales:

- `Repositories.kt:99-108,132-184`.
- `Repositories.kt:712-735,901-932`.
- `Repositories.kt:939-1011`.
- `Daos.kt:153-165,184-198`.

No he identificado una regresión nueva en esta matriz específica de compra.

El tratamiento de las copias antiguas continúa dependiendo de la política documentada de última escritura cuando se desconoce la versión real.

### Migraciones

La migración `V21__shopping_sync_version_starts_at_one.sql:4-5` convierte las versiones cero de listas y productos a 1 y actualiza su marca temporal.

`AppContainer.kt:110-123` mantiene la migración Room 3 → 4, que identifica las copias antiguas mediante `LEGACY_SYNC_VERSION`.

La separación es coherente con la necesidad de preservar las nuevas altas locales sin confirmar.

La migración continúa sin poder distinguir ciertos marcados pendientes de una copia limpia procedente de la versión anterior. Se mantiene la reserva documentada y la necesidad de sincronizar antes de actualizar la aplicación.

### Recuperación del 409

`Repositories.kt:661-669` conserva la recuperación incremental y recurre a una descarga desde el principio cuando aquella no explica el conflicto.

La protección de las versiones base conocidas resulta coherente con la política definida.

No he encontrado una regresión adicional en el avance parcial de Android cuando las páginas contienen cursores válidos, el conflicto ha sido resuelto y no quedan filas protegidas que impidan el progreso.

### Transacciones del servidor

Se conserva el procesamiento transaccional del lote y el tratamiento de listas antes de productos.

Las comprobaciones de pertenencia a la familia y el bloqueo de la lista antes de actualizar el producto permanecen en las rutas revisadas.

La modificación de los productos actualiza la marca temporal de su lista sin incrementar la versión destinada a proteger los campos propios de esta.

Las aserciones añadidas en esta ronda proporcionan mejor evidencia de la conservación simultánea del nombre de la lista y del producto.

## 5. Evaluación de los residuos declarados

| Residuo | Evaluación |
|---|---|
| Escrituras que tardan más de 30 segundos en confirmarse | Aceptable con reservas. El margen sigue siendo temporal y no constituye una garantía absoluta de entrega. |
| Android publicado con recuperación antigua del 409 | Aceptable con reservas únicamente con una transición coordinada y exposición mínima. |
| Android y escritorio publicados con cursor de la última página | Aceptable con reservas durante la actualización de clientes. |
| Ausencia de prueba automática de la interfaz de escritorio | Aceptable con reservas tras la corrección de H5. Recomiendo comprobación manual antes de distribuir. |
| Confirmación tardía de un alta cuyo borrado local se olvidó | Mantengo la reserva anterior. |
| Marcados pendientes de la aplicación anterior | Mantengo la reserva anterior y la sincronización previa a la actualización. |
| Interbloqueos de lotes con varias listas | Aceptable con reservas por el rollback transaccional y el reintento. |
| Copias antiguas sin versión conocida | Aceptable bajo la política documentada de última escritura. |
| Altas REST de despensa y notas con versión cero | Insuficiente como reserva genérica mientras permitan H7 y H8. |
| iOS | Excluido por decisión expresa del usuario. |

El riesgo de H7 y H8 no queda cubierto por la aceptación anterior del riesgo del cursor adelantado. Tampoco consta una aceptación explícita de estas consecuencias concretas sobre la evidencia actual.

## 6. Validación ejecutada

He realizado las siguientes comprobaciones en solo lectura:

- Consulta de la tabla de modelos y del relevo operativo.
- Consulta del registro y de las tres colas con Node `v24.24.0`.
- Lectura del informe propio de Codex de la ronda 1.
- Revisión del parche prioritario y contraste de ambos parches con los objetos Git.
- Comprobación del historial de correcciones.
- Comparación del comportamiento relevante con el commit inicial del rango.
- Revisión estática de las consultas Room, versiones base, versiones cero, copias antiguas, borrados, ACK, recuperación del 409 y paginación.
- Revisión estática de los permisos de envío y lectura y del tratamiento del 403.
- Comprobación de las rutas JavaFX modificadas y de las aserciones de concurrencia.
- Aplicación manual de los criterios pertinentes de `owasp-security` sobre integridad, autorización y tratamiento de errores.

### Integridad de los artefactos

| Comprobación | Resultado |
|---|---|
| Commit de evidencia | Coincide |
| Commit base | Coincide |
| SHA-256 del JSON suministrado | Coincide |
| SHA-256 del JSON versionado | Coincide |
| Objeto Git del JSON suministrado y versionado | Idéntico |
| Parche completo frente al diff Git del ámbito | Coincide, 8.493 líneas |
| Parche de corrección frente al diff desde `a6c446f` | Coincide, 896 líneas |
| Árbol Android de `a8f23f7` frente al commit revisado | Sin diferencias |
| `git diff --check` de Android, backend, escritorio y documentación funcional | Salida 0 |

El `HEAD` local durante la revisión es `d9549aa9ff1a04d2e6a07a3adad11b0ac7c43a65`.

La diferencia posterior al commit revisado afecta únicamente al registro, al relevo y al JSON de evidencia.

El `git diff --check` sin limitar rutas devuelve código 2 por dos espacios finales en `docs/operations/validation/feat-2026-12-22-lista-compra-main/codex.md:9-10`, correspondientes al informe anterior de Codex. No afecta al código funcional.

### Evidencia aportada por el implementador

Los tres perfiles del JSON tienen código de salida cero.

| Perfil | Resultado comunicado |
|---|---|
| Backend | 244 pruebas, 0 fallos, 0 errores |
| Escritorio | 172 pruebas, 0 fallos, 0 errores, 1 omitida |
| Android | 199 pruebas, 0 fallos |
| Android `assembleDebug` | Correcto sobre `a8f23f7`, con árbol Android idéntico |

`tests.txt` documenta además seis fallos Android y un fallo de escritorio antes de aplicar las correcciones.

`scan.txt` comunica cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a ejemplos de pruebas y documentación.

He comprobado esta evidencia documental. No he repetido las ejecuciones.

## 7. Validación no ejecutada

- Compilaciones Maven y Gradle.
- Suites automatizadas de backend, Android y escritorio.
- `assembleDebug`.
- Reproducción ejecutada de H7, H8 y H9.
- PostgreSQL real, captura del SQL y observación directa de bloqueos.
- Ejecución de Room, Robolectric, emulador Android e interfaz JavaFX.
- Semgrep, TruffleHog y comprobador automatizado de cumplimiento OWASP. No emito un PASS de seguridad.
- `--authorship` y `--gate`, porque su implementación puede crear almacenamiento temporal y ejecutar `merge-tree --write-tree`, incompatible con la restricción expresa de solo lectura.
- `git fetch` y `git pull`, por la misma restricción.
- Cualquier validación de iOS, expresamente excluido.

Los hallazgos nuevos se fundamentan en el recorrido estático del código. No afirmo haberlos reproducido mediante ejecución.

El entorno no confirma el identificador exacto del modelo efectivo ni el esfuerzo seleccionado. Ambos quedan declarados `DESCONOCIDO`. No puedo acreditar independientemente el cumplimiento del perfil mínimo H.

No he modificado archivos, creado commits, lanzado subagentes ni consultado informes de otros agentes sobre esta tarea.

## 8. Condiciones para una nueva revisión

1. Diferenciar las copias REST limpias de versión cero de los pendientes locales auténticos.
2. Impedir que el reenvío automático de una copia limpia sobrescriba cambios familiares o restaure borrados.
3. Garantizar el avance del cursor de una cuenta `MEMBER` sin modificaciones propias.
4. Incorporar pruebas de regresión de H7 y H8 con sincronizaciones sucesivas.
5. Resolver o registrar explícitamente la reserva de progreso de escritorio H9.
6. Regenerar la evidencia vinculada al commit corregido.

**Revisiones pendientes según el registro consultado:** Codex, ronda 2, cuyo resultado se entrega en este informe, y Google Antigravity, ronda 2, en su ámbito independiente.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

**Cierre de la ronda 2:** las cinco correcciones solicitadas son satisfactorias para sus casos originales. Permanecen dos bloqueantes de integridad y progreso de la sincronización. No recomiendo integrar en `main` con la evidencia actual.
