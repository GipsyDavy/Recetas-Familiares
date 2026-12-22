Commit: 5193356de60ad736b48595827b4010eb1a5ac26a
Evidencia-SHA256: 6c799a329fbee865a3643cd44f1c60e2a0680f2bfb1d5e83eb4faa5d8a816dbb
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-22-lista-compra-concurrencia`  
**Ronda:** 2  
**Ámbito:** corrección, persistencia y sincronización.  
**Modalidad:** revisión estática independiente, exclusivamente en lectura.

## 1. Resumen ejecutivo

La corrección resuelve las secuencias originales de H14, H15, H17 y H18. También elimina el conflicto de unicidad que motivó H16 cuando el favorito ya existe en el servidor.

**Persisten cuatro secuencias de pérdida de cambios o bloqueo de la sincronización.** Dos afectan directamente a la nueva reutilización de favoritos. Las otras dos afectan a recetas y favoritos mediante rutas anteriores a esta ronda.

El bloqueo por familia me parece una solución proporcionada para H17 y H18. No considero necesario añadir ordenación entre listas ni reintentos generales de adquisición de filas para resolver aquellos escenarios concretos.

| Hallazgo | Severidad | Resultado |
|---|---|---|
| H10. Marcas de migración | Alta | Resuelto |
| H11. Fechas de borrados offline | Media | Resuelto |
| H12. ACK que sobrescribe cambios posteriores | Alta | Parcialmente resuelto |
| H13. Escrituras concurrentes del servidor | Alta | Resuelto para las secuencias originales, con reserva |
| H14. Versión definitiva de receta en el ACK | Alta | Resuelto |
| H15. Retroceso de la versión base pendiente | Alta | Resuelto |
| H16. Reactivación offline de favoritos | Alta | Parcialmente resuelto |
| H17. Interbloqueo de listas cruzadas | Media | Resuelto |
| H18. Filas aparecidas después del bloqueo inicial | Alta | Resuelto para las secuencias originales |
| H19. Reactivación offline durante el ACK de borrado | Alta | Nuevo bloqueante |
| H20. Reactivación tras un borrado REST confirmado | Alta | Nuevo bloqueante |
| H21. Favorito huérfano de una receta nunca subida | Alta | Bloqueante heredado |
| H22. Versión antigua tras guardar contenido por REST | Alta | Bloqueante heredado, agravado por el rango completo |
| H23. Reutilización de identificadores descartados | Media | Reserva nueva |
| H24. Alta simultánea de favorito por REST y sincronización | Media | Reserva residual |

Los hallazgos H19 a H24 proceden del seguimiento estático del código. No los he reproducido mediante ejecución.

## 2. Estado de los hallazgos anteriores

### H10. Reintroducción de marcas de migración

**Resuelto para las secuencias originales.**

Referencias:

- `Repositories.kt:105-112,136-141`
- `Repositories.kt:232-259,551-558,1324-1333`
- `AppContainer.kt:80-88`

Las operaciones offline releen la fila vigente dentro de la transacción. Las marcas especiales de migración se excluyen del cálculo de la versión base enviada al servidor.

La nueva comparación de versiones tampoco interpreta `Long.MAX_VALUE` como una versión real posterior al ACK.

### H11. Fechas antiguas de borrado

**Resuelto.**

`Repositories.kt:250-254` actualiza la fecha del borrado pendiente mediante `Instant.now()`.

La corrección evita que una eliminación offline conserve la fecha antigua utilizada al decidir entre cambios locales y remotos.

### H12. ACK que sobrescribe cambios posteriores

**Parcialmente resuelto.**

Referencias:

- `Repositories.kt:205-224`
- `Repositories.kt:1016-1086`
- `Repositories.kt:1324-1333`

La protección de cambios pendientes funciona para los ACK activos y para versiones base posteriores.

Continúa existiendo una excepción cuando se recibe un ACK borrado y el usuario ha reactivado sin red el mismo favorito mientras viajaba la petición.

La nueva reutilización del identificador hace alcanzable esa secuencia. Se desarrolla en H19.

### H13. Escrituras concurrentes del servidor

**Resuelto para las secuencias originales, con la reserva H24.**

Referencias:

- `SyncService.java:262-274,351-376`
- `FamilyRepository.java:19-20`
- `ShoppingListService.java:149,163,199,230,248,278-281`
- `FavoriteRecipeService.java:55-65,74-81`

La adquisición del bloqueo de familia antes de las filas del lote elimina el solapamiento entre dos subidas de la misma familia.

Los bloqueos de las entidades continúan siendo necesarios frente a las escrituras REST. La corrección los conserva.

No he encontrado otro ciclo concreto de espera entre las escrituras REST de compra examinadas y una subida que tenga adquirida la familia. Queda una carrera de creación de favoritos por su clave lógica, distinta del interbloqueo anterior.

### H14. ACK de receta anterior a su versión definitiva

**Resuelto en `push`.**

Referencias:

- `SyncService.java:274-278,323-329`
- `SyncService.java:523-527`
- `SyncControllerTest.java:660-682`

La respuesta conserva las entidades de receta hasta terminar de procesar su contenido. Los DTO se construyen después de los ingredientes, pasos y fotos.

La prueba nueva comprueba correctamente:

1. La versión devuelta por la subida.
2. Su igualdad con una descarga posterior.
3. La aceptación de un borrado basado en esa versión.

La corrección cubre el supuesto original. Existe una ruta REST independiente con un efecto equivalente, descrita en H22.

### H15. Retroceso de una versión base posterior pendiente

**Resuelto.**

`Repositories.kt:215-222` calcula la versión base antes de examinar `ack.deleted`.

Una fila pendiente con versión `-5` conserva su contenido y su base frente a un ACK de versión 4, independientemente de que el ACK sea activo o borrado.

Las pruebas de `ConcurrentEditSyncTest.kt:285-313` aportan cobertura del retroceso y de las marcas heredadas.

### H16. Reactivación offline de favoritos

**Resuelto el bloqueo original por duplicidad. Parcialmente resuelta la conservación de la intención del usuario.**

Referencias:

- `SyncService.java:311-318,879-931`
- `Repositories.kt:1064-1079,1324-1333`
- `Daos.kt:268-276`
- `V7__create_favorites_schema.sql:13`

La recuperación por familia y receta permite reutilizar un favorito existente aunque llegue otro identificador.

Procesar primero los borrados y acumular la respuesta por identificador permite resolver el lote habitual que genera Android 1.4.1 al quitar y volver a marcar sin conexión.

Los problemas restantes son H19, H20 y H23.

### H17. Interbloqueo de varias listas

**Resuelto.**

`SyncService.java:268-272,730-731,769-778`.

Las dos subidas que traigan las mismas listas en orden inverso deben adquirir primero el mismo bloqueo de familia. La segunda no puede retener una lista mientras espera otra retenida por la primera.

`SyncControllerTest.java:1073-1093` recoge una prueba dirigida de este escenario.

No considero necesario imponer adicionalmente un orden global de listas mientras se mantenga la serialización por familia y las operaciones REST sigan reteniendo una sola lista.

### H18. Fila creada durante la adquisición de bloqueos

**Resuelto para el escenario original.**

`FamilyRepository.java:19-20` y `SyncService.java:268-272`.

Un segundo envío del mismo identificador espera a que termine el primero antes de ejecutar `lockPushedRows`.

`SyncControllerTest.java:1047-1071` cubre reenvíos de recetas, despensa, favoritos, notas y listas.

La conclusión depende de que las rutas REST ordinarias continúen generando sus propios identificadores. La clave lógica de favoritos requiere una consideración adicional en H24.

## 3. Hallazgos bloqueantes

### H19. Alta — El ACK de un borrado elimina una reactivación offline posterior

**Introducido por la interacción entre la corrección de esta ronda y la prioridad del ACK borrado.**

Archivos:

- `Repositories.kt:215-222`
- `Repositories.kt:1064-1079`
- `Repositories.kt:1324-1333`
- `ConcurrentEditSyncTest.kt:318-345`

#### Secuencia

| Paso | Estado |
|---|---|
| 1 | Favorito F confirmado en versión 3. |
| 2 | El usuario lo quita sin red. Room conserva F borrado en `-3`. |
| 3 | Empieza la subida del borrado. |
| 4 | El usuario vuelve a marcarlo mientras viaja la subida. La llamada REST falla. |
| 5 | La nueva implementación reutiliza F y lo deja activo en `-3`. |
| 6 | Llega el ACK del borrado, F borrado en versión 4. |

En `reconcileAcks`:

```kotlin
base != null && base > ack.syncVersion -> null
ack.deleted -> ack
```

La versión base local es 3. El ACK tiene versión 4.

La primera condición es falsa y se aplica directamente el borrado, aunque la fila actual sea distinta de la enviada.

La reactivación desaparece de Room y de la cola de pendientes.

No ha intervenido ningún otro miembro de la familia.

#### Cobertura insuficiente

`ConcurrentEditSyncTest.kt:319-331` prueba la reactivación **con red**, que obtiene la versión 5 y queda protegida frente al ACK 4.

`ConcurrentEditSyncTest.kt:334-345` prueba reutilizar un favorito sin red, sin un ACK de borrado en vuelo.

Falta combinar ambos casos.

#### Propuesta mínima

Distinguir en la reconciliación de favoritos:

- El ACK borrado correspondiente a un alta reenviada que el servidor ya había eliminado.
- El ACK que confirma un borrado enviado por este cliente cuando la fila actual ha vuelto a estar activa.

En el segundo caso, conservar la reactivación pendiente sobre la versión confirmada por el ACK.

La prueba debe comprobar que queda F activo en `-4`, que el siguiente envío utiliza base 4 y que la descarga final mantiene el favorito activo.

No cambiar globalmente la prioridad de todos los ACK borrados sin distinguir ambos supuestos.

---

### H20. Alta — Volver a marcar offline después de un borrado REST confirmado utiliza una versión caducada

**Regresión introducida por la reutilización del favorito borrado en esta ronda.**

Archivos:

- `Repositories.kt:257-258,1305-1315,1328-1331`
- `FavoriteRecipeController.java:61-68`
- `FavoriteRecipeService.java:74-81`
- `FavoriteRecipeEntity.java:120-130`
- `SyncService.java:880-885,1080-1084`
- `Repositories.kt:173-179,746-754`

#### Causa

El borrado REST devuelve HTTP 204.

El servidor incrementa la versión mediante `softDelete()` y `touch()`.

Android conserva la versión anterior como positiva:

```kotlin
saveDeleted(it, it.updatedAt, kotlin.math.abs(it.syncVersion))
```

Esa versión no representa el estado confirmado tras el borrado.

#### Secuencia

1. F existe en versión 3.
2. El usuario lo elimina con conexión.
3. El servidor guarda F borrado en versión 4 y responde 204.
4. Room conserva F borrado en versión 3.
5. Antes de recibir una descarga, el usuario pierde la conexión y vuelve a marcarlo.
6. La nueva implementación reutiliza F en `-3`.
7. El siguiente `push` envía base 3.
8. El servidor compara con 4 y devuelve 409.
9. `recoverFromConflict` aplica la fila borrada de versión 4.

Se pierde la reactivación del mismo usuario.

Este 409 no representa una edición concurrente de otra persona.

#### Propuesta mínima

Conseguir y persistir la versión confirmada por el borrado REST antes de reutilizar el favorito.

La opción más fiable es devolver el estado borrado con su versión o recuperarlo mediante una operación que permita consultar la fila borrada y manejar expresamente la imposibilidad de obtenerla.

No asumir automáticamente que la versión anterior más uno siempre representa el estado real del servidor si no existe un contrato que lo garantice.

Añadir una prueba que ejecute el borrado REST satisfactorio, la pérdida de conexión antes del siguiente `pull` y la reactivación offline.

---

### H21. Alta — Un favorito huérfano de una receta creada y eliminada offline puede bloquear todas las subidas

**Problema heredado. Sigue presente después de la corrección de H16.**

Archivos:

- `Repositories.kt:507-530,562-577`
- `Repositories.kt:864-875,960-964,998-1006`
- `Repositories.kt:1317-1333`
- `Daos.kt:272-276`
- `Entities.kt:123-133`
- `SyncService.java:900-906`

#### Secuencia

1. El usuario crea una receta R sin conexión.
2. La marca como favorita sin conexión.
3. Android guarda un favorito F con versión cero asociado a R.
4. Antes de sincronizar, el usuario elimina R.
5. `RecipeRepository.delete` elimina físicamente ingredientes, pasos y receta.
6. El favorito F permanece en Room.
7. `findPendingCreate(familyId)` sigue seleccionando F porque la consulta no comprueba la existencia de R.
8. El servidor intenta recuperar R y devuelve 400.

La corrección nueva distingue una receta existente con `deleted = true`. Aquí la receta nunca existió en el servidor.

El `pull` protegido posterior al 400 tampoco puede descargar una receta que jamás llegó al servidor ni resolver por sí mismo el favorito local.

El siguiente envío puede contener de nuevo F y bloquear también cambios de compra, despensa y notas.

#### Propuesta mínima

Eliminar en la misma transacción los favoritos locales asociados cuando se olvida físicamente una receta nunca confirmada.

Contemplar, además, los favoritos huérfanos que puedan existir en bases locales anteriores.

La limpieza debe estar acotada a la familia correspondiente y distinguir los favoritos nunca confirmados de los borrados que realmente deban llegar al servidor.

Añadir una prueba con una modificación de compra independiente en el mismo lote y comprobar que la subida termina correctamente.

---

### H22. Alta — Guardar contenido de una receta por REST deja una versión base anterior a la definitiva

**Problema anterior a esta ronda. El cambio del rango completo que inicia las versiones en 1 agrava la ruta de creación.**

Archivos:

- `Repositories.kt:497-505,542-556,894-901`
- `RecipeService.java:79-97`
- `RecipeContentService.java:50-67,88-104`
- `RecipeEntity.java:142-145,234-235,258-260`
- `SyncService.java:379-380`
- `RecetasViewModel.kt:922-954`

#### Causa

Android guarda en Room la respuesta de creación o edición de los metadatos de la receta.

Después llama a `replaceIngredients` y `replaceSteps`.

Cada operación ejecuta `recipe.markContentChanged()`, que incrementa la versión de la receta. Android solamente guarda los DTO del contenido devueltos por estas operaciones.

La fila padre conserva la versión anterior.

#### Secuencia

| Operación | Versión en Room | Versión en servidor |
|---|---:|---:|
| Crear receta por REST | 1 | 1 |
| Guardar ingredientes | 1 | 2 |
| Guardar pasos | 1 | 3 |
| Editar metadatos sin conexión | -1 | 3 |
| Subir la edición | Base 1 | 409 |

La recuperación del conflicto puede descartar la edición local aunque todas las modificaciones anteriores pertenezcan al mismo usuario.

La creación REST y los reemplazos ya existían antes de esta ronda. El inicio de las versiones en 1 cambia el comportamiento de las creaciones que antes conservaban versión cero y subían sin base.

La modificación de H14 corrige la construcción de la respuesta de `SyncService.push`. No corrige estas llamadas REST encadenadas.

#### Propuesta mínima

Sincronizar la versión de la receta padre después de guardar su contenido por REST.

Puede obtenerse mediante un contrato que devuelva la versión definitiva o una lectura posterior que preserve cualquier cambio local producido entretanto.

Añadir pruebas para:

- Creación REST con ingredientes y pasos seguida de edición offline.
- Edición REST con reemplazo de contenido seguida de borrado offline.
- Fallo de la recuperación de la versión definitiva, evitando presentar como fiable una base antigua.

## 4. Reservas de severidad media

### H23. Media — Puede reutilizarse un identificador que el servidor descartó sin persistir

**Introducido por la combinación de las correcciones Android y servidor de esta ronda.**

Archivos:

- `SyncService.java:886-888,909-920,927-931`
- `Daos.kt:268-276`
- `Repositories.kt:1064-1079,1328-1331`

Cuando el servidor sustituye F2 por F1, devuelve F2 borrado con versión 1 y fechas nuevas, aunque nunca haya persistido F2.

Android conserva ese registro.

Posteriormente, `findDeletedByRecipeId` selecciona el borrado más reciente por `updatedAt`, sin distinguir entre un favorito real y una respuesta de descarte.

Puede ocurrir lo siguiente:

1. F1 es el favorito real y F2 queda descartado.
2. Se elimina F1 con conexión. Android conserva su fecha anterior en la ruta de éxito.
3. Una nueva reactivación offline recupera F2 por su fecha más reciente.
4. El usuario vuelve a quitar F2 sin conexión.
5. Android deja F2 borrado pendiente con versión negativa.
6. El servidor recibe el borrado de un identificador inexistente y devuelve una colección vacía.
7. Android no recibe ACK para retirar ese pendiente.

`forgetDeletesUnknownToServer` solamente se aplica a listas y productos.

El resultado posible es un borrado que se vuelve a enviar indefinidamente. No he identificado que este caso, por sí solo, provoque la transacción fallida de H21.

**Propuesta mínima:** retirar de Room el identificador descartado al reconocer una sustitución confirmada, siempre que no exista una modificación posterior que deba conservarse. Comprobar también la limpieza de borrados desconocidos para favoritos.

### H24. Media — La primera creación simultánea del mismo favorito por REST y `push` sigue pudiendo chocar

**Reserva de concurrencia heredada que la recuperación por receta no elimina completamente.**

Archivos:

- `FavoriteRecipeService.java:55-65`
- `FavoriteRecipeRepository.java:22-23`
- `SyncService.java:909-924`
- `V7__create_favorites_schema.sql:13`

REST y `push` pueden consultar simultáneamente un favorito aún inexistente para la misma familia y receta.

La consulta pesimista del favorito no encuentra una fila que bloquear. Ambas operaciones pueden intentar crear identificadores distintos para la misma clave `(family_id, recipe_id)`.

La restricción de unicidad impide que queden dos favoritos persistidos, pero una operación puede abortar.

El argumento de que REST genera sus propios identificadores es válido para H18 por identificador. No resuelve esta coincidencia por familia y receta.

No clasifico esta carrera como interbloqueo demostrado ni como pérdida permanente de datos. Una nueva subida puede recuperar el favorito ya creado.

**Propuesta mínima:** serializar la primera creación mediante una fila existente común a ambas rutas, respetando el orden de adquisición, o resolver de manera transaccional la concurrencia de inserción por la clave única. Añadir una prueba simultánea REST/`push`.

## 5. Matriz de comprobación de `reconcileAcks`

Referencias principales: `Repositories.kt:205-224,1016-1086`.

| Estado actual | ACK | Resultado observado en el código | Evaluación |
|---|---|---|---|
| Sin cambios desde el envío | Activo | Aplica ACK | Correcto |
| Edición pendiente en `-3` | Activo v4 | Conserva cambios en `-4` | Correcto |
| Borrado pendiente en `-3` | Activo v4 | Conserva borrado en `-4` | Correcto |
| Edición pendiente en `-5` | Activo v4 | Conserva `-5` | Correcto |
| Edición pendiente en `-5` | Borrado v4 | Conserva `-5` | Correcto |
| Confirmado v5 | Borrado v4 | Conserva v5 | Correcto |
| Marca positiva de migración | Activo v4 | Aplica v4 | Correcto |
| Marca negativa de migración | Activo v4 | Conserva pendiente sobre v4 | Correcto |
| Alta enviada y eliminada físicamente | Activo v4 | Genera borrado pendiente | Correcto |
| Identificador no enviado, ausente localmente | Activo v4 | Aplica ACK | Correcto |
| Favorito reactivado offline en `-3` durante su borrado | Borrado v4 | Aplica borrado | **H19** |
| Alta reenviada que otro eliminó | Borrado | Aplica borrado | Correcto según la política declarada |

La prioridad de la comparación de versiones es correcta. El problema restante es que `ack.deleted` no distingue la finalidad de la petición enviada.

## 6. Compatibilidad con Android 1.4.1

He consultado directamente el código de la etiqueta `v1.4.1`.

Referencias de esa versión:

- `Repositories.kt:623-628`, composición de favoritos enviados.
- `Repositories.kt:665`, aplicación directa del ACK.
- `Repositories.kt:726-748`, eliminación y creación offline.
- `Daos.kt`, consultas de favoritos pendientes.
- `Entities.kt`, clave primaria por identificador del favorito.

### Sustitución del identificador

La versión publicada aplica todos los favoritos recibidos mediante `upsertAll`.

La respuesta del servidor que contiene F1 activo y F2 borrado permite:

- Conservar el favorito canónico.
- Retirar F2 de las altas pendientes mediante su versión positiva.
- Mantener la compatibilidad con el formato de respuesta anterior.

La solución resulta adecuada para el supuesto original de H16.

### Quitar y volver a marcar en el mismo lote

Android 1.4.1 compone primero las altas y después los borrados.

La ordenación del servidor coloca primero los borrados. El mapa de respuestas conserva el estado final por identificador.

`SyncControllerTest.java:728-742` representa correctamente esa combinación.

### Limitaciones

La versión 1.4.1 sigue aplicando directamente los ACK. No obtiene las garantías de reconciliación del cliente nuevo.

Por tanto, el servidor puede desbloquear el conflicto de unicidad de la aplicación publicada, pero no puede garantizar por sí solo la conservación de todas las modificaciones realizadas mientras una respuesta estaba en vuelo.

Tampoco considero cubierto por esta compatibilidad el escenario del favorito huérfano H21.

## 7. Bloqueos, persistencia y aislamiento familiar

### Orden de adquisición

El orden principal observado en `SyncService.java` es:

1. Comprobación del permiso de editor.
2. Bloqueo de la familia.
3. Recuperación del usuario.
4. Recetas.
5. Despensa.
6. Favoritos.
7. Notas.
8. Procesamiento de las listas y productos conforme se encuentran en el lote.

Las subidas de una misma familia quedan serializadas antes de adquirir los bloqueos del contenido.

Las operaciones REST de compra examinadas utilizan `requireActiveShoppingListForUpdate` y retienen una única lista para modificarla o modificar sus productos.

No he encontrado una secuencia concreta que reproduzca H17 entre estas rutas.

### Contexto de persistencia

La serialización previa de los `push` evita que un reenvío ordinario observe como ausente una fila que otra subida de la misma familia todavía está creando.

La construcción diferida de los DTO de receta aprovecha las entidades gestionadas por la transacción y refleja los incrementos de versión del contenido.

### Bloqueos de claves ajenas

`FamilyRepository.findLockedById` utiliza `PESSIMISTIC_WRITE`.

La documentación del proyecto indica que el SQL empleado es `FOR NO KEY UPDATE`. No he capturado personalmente el SQL generado ni observado los bloqueos en PostgreSQL durante esta revisión.

Por ello, la conclusión sobre ausencia de ciclos se limita al orden estático de las operaciones examinadas y a las pruebas aportadas. No constituye una demostración general de ausencia de interbloqueos bajo cualquier escritura REST o configuración del proveedor.

### Aislamiento entre familias

He comprobado los criterios funcionales relevantes de aislamiento en las rutas revisadas.

- `SyncService.java:265-269` comprueba el rol y recupera la familia solicitada.
- `SyncService.java:351-376` acota las consultas de bloqueo a la familia.
- `SyncService.java:730-731,771-778` consulta listas y productos por su pertenencia familiar.
- `SyncService.java:880,901,911` consulta favoritos y recetas dentro de la familia.
- `Daos.kt:265-276` acota la recuperación y las colas de favoritos a la familia.
- `SyncRepository.java:48-68` de escritorio comprueba la familia activa antes de aplicar las cachés descargadas.

No he identificado en los cambios examinados una transferencia efectiva de datos persistidos de una familia a otra.

`SyncControllerTest.java:771-797` aporta una prueba de conservación de la fila completa ante la presentación de un identificador perteneciente a otra familia en diez secciones.

La prueba acepta cualquier estado HTTP igual o superior a 400. Acredita el rechazo y la conservación de la fila para los casos ejecutados. No acredita que todos se resuelvan mediante una respuesta controlada de cliente.

Mantengo el 500 declarado como deuda de manejo de errores.

## 8. Evaluación de los residuos declarados

| Residuo | Evaluación |
|---|---|
| Menús sin bloqueo | Aceptable provisionalmente mientras no existan escrituras offline de los clientes afectados. |
| Alta cuya respuesta se perdió y que se elimina después | Riesgo real de reaparición. Aceptable únicamente como limitación conocida y diferenciada de una eliminación realizada durante una subida con respuesta recibida. |
| Listado REST antiguo recibido después de una subida | Reserva. La recuperación en la siguiente sincronización no está garantizada si la fila queda detrás del cursor. |
| Subida de foto que retiene la receta | Aceptable como coste de consistencia. Conviene vigilar la duración de la transacción. |
| Versiones publicadas | Aceptable como limitación transitoria de compatibilidad. Persisten los riesgos documentados hasta actualizar los clientes. |
| 409 que descarta una modificación propia sin avisar | Aceptable como política declarada para conflictos reales. No justifica H20 ni H22. |
| Favorito reenviado tras perder la respuesta y eliminado entretanto por otro miembro | Riesgo declarado de reactivación. Requiere una decisión de producto si se quiere garantizar la intención más reciente entre dispositivos. |
| Nota ligada a una receta borrada | Reserva condicionada a que no existan clientes que produzcan esas notas pendientes. Puede bloquear el lote. |
| Identificador de otra familia rechazado con 500 | Reserva de tratamiento de errores. La prueba aportada protege la integridad de la fila en los casos comprobados. |

### Listados REST tardíos

`Repositories.kt:478-480` protege los identificadores pendientes, pero una fila que acaba de recibir un ACK deja de estar pendiente.

Una respuesta REST anterior todavía puede sobrescribirla con una versión inferior.

El margen temporal de treinta segundos reduce la probabilidad de permanencia del problema. No garantiza que la siguiente descarga incremental recupere el estado correcto.

Mantengo la recomendación de impedir retrocesos de versiones conocidas al aplicar listados REST, contemplando expresamente las marcas heredadas.

## 9. Validación ejecutada

### Integridad y procedencia

| Comprobación | Resultado |
|---|---|
| Identificador completo del commit solicitado | Coincide |
| Commit base | Coincide |
| Commit registrado en `evidencia.json` | Coincide |
| SHA-256 de la evidencia suministrada | Coincide |
| SHA-256 del JSON versionado | Coincide |
| Estado y huella del registro | Coinciden con la evidencia |
| Parche de ronda frente a Git desde `f1e4746` | Coinciden los 10 archivos funcionales |
| Parche de corrección frente a Git desde `54f80fd` | Coinciden los 25 archivos funcionales |
| Parche completo frente a Git desde `e9bb55a` | Coinciden los 74 archivos funcionales |
| Diferencias funcionales entre el commit revisado y el árbol local | Ninguna observada |
| `git diff --check` del ámbito funcional completo | Salida 0 |
| Consultas `--pending` de los tres agentes | Ejecutadas con Node 24.24.0 |
| Consulta del código de Android `v1.4.1` | Ejecutada |

La comparación de los parches funcionales se ha realizado en memoria, normalizando los saltos de línea.

El `HEAD` local durante la revisión es `f9d5b9453b3fe5f3b1aa5f3c58fcb5958797ea7d`.

Los cambios posteriores al commit revisado corresponden al registro, al relevo y al JSON de evidencia.

### Revisión estática realizada

- Contraste del informe propio de la ronda 1.
- Seguimiento de las versiones positivas, negativas, cero y especiales de migración.
- Análisis de la composición transaccional de los pendientes.
- Seguimiento de `reconcileAcks`, `mergePulled` y recuperación de conflictos.
- Contraste de las operaciones REST de creación, edición y borrado con las versiones persistidas.
- Revisión de la sustitución de favoritos en Android actual y Android 1.4.1.
- Revisión de la restricción de unicidad de favoritos.
- Análisis del orden de adquisición de bloqueos.
- Comprobación de las rutas de compra, cursores y aplicación de cachés de escritorio pertinentes.
- Comprobación manual de criterios de `owasp-security` relacionados con pertenencia familiar, integridad de datos y tratamiento de errores.

### Evidencia aportada por el implementador

Los tres perfiles de `evidencia.json` registran salida cero.

| Perfil | Resultado comunicado en `tests.txt` |
|---|---|
| Backend | 279 pruebas, 0 fallos |
| Escritorio | 174 pruebas, 0 fallos, 1 omitida |
| Android | 226 pruebas, 0 fallos |
| Android `assembleDebug` | Correcto |

La batería dirigida comunicada incluye:

- `SyncControllerTest`, 62 pruebas.
- `FavoriteRecipeControllerTest`, 3 pruebas.

El documento de rojo previo registra 22 fallos de servidor y 5 fallos de Android en las ejecuciones indicadas.

También documenta que la prueba de identificadores de otra familia esperaba inicialmente 400 y se adaptó al rechazo existente, y que la prueba de quitar un favorito durante la sustitución ya pasaba inicialmente.

`scan.txt` comunica cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a ejemplos de pruebas y documentación.

He contrastado los artefactos aportados. No he repetido esas ejecuciones.

## 10. Validación no ejecutada

Por la restricción expresa de solo lectura y las capacidades disponibles, no he ejecutado:

- Compilaciones Maven o Gradle.
- Suites automatizadas de Android, backend o escritorio.
- `assembleDebug`.
- Reproducciones ejecutadas de H19 a H24.
- Room o Robolectric.
- Pruebas sobre PostgreSQL real.
- Captura del SQL de Hibernate.
- Observación directa de bloqueos o interbloqueos.
- Pruebas manuales con Android 1.4.1 o la versión nueva.
- Semgrep o TruffleHog.
- `owasp-compliance-checker`, no disponible entre las herramientas identificadas. No emito un PASS de cumplimiento OWASP.
- `--authorship` y `--gate`, cuyo recorrido del historial puede necesitar almacenamiento temporal.
- `git fetch` y `git pull`, incompatibles con la orden de solo lectura.
- iOS, excluido expresamente del encargo.

El entorno no me permite acreditar el identificador exacto del modelo efectivo ni el esfuerzo. La declaración de ambos como `DESCONOCIDO` no acredita el cumplimiento independiente del perfil mínimo H.

No he modificado archivos, creado commits, lanzado subagentes ni consultado informes de otros agentes sobre esta tarea.

## 11. Criterios para la siguiente ronda

Antes de emitir un veredicto favorable considero necesario comprobar, como mínimo:

1. **H19.** Reactivar offline un favorito mientras se confirma su borrado conserva la reactivación sobre la nueva versión base.
2. **H20.** Borrar mediante REST y reactivar offline antes del siguiente `pull` no genera un conflicto causado por la propia operación anterior.
3. **H21.** Crear una receta offline, marcarla como favorita y eliminarla antes de subirla permite confirmar una modificación de compra independiente.
4. **H22.** Crear o editar una receta con contenido por REST conserva una versión válida para la siguiente modificación offline.

Recomiendo añadir también:

5. Una prueba de reutilización posterior a la sustitución de un identificador descartado.
6. Una prueba de alta simultánea del primer favorito por REST y `push`.
7. Una comprobación de que un listado REST tardío no rebaja una versión ya confirmada.

La nueva evidencia debe vincularse al commit que incorpore las correcciones.

## 12. Cierre de la ronda 2

**No recomiendo integrar en `main`.**

El bloqueo por familia y la construcción diferida de la respuesta de receta resuelven los problemas concretos que motivaron H14, H17 y H18. La comparación de versiones base resuelve H15.

La prioridad inmediata es corregir H19 a H22. Las cuatro secuencias pueden producirse sin una modificación concurrente de otro miembro de la familia y afectan a la conservación de cambios o a la continuidad de la sincronización.

**Revisiones pendientes según el registro consultado:**

- Codex, ronda 2, cuyo resultado se entrega en este informe.
- Google Antigravity, en su ámbito independiente.

El registro permanece sin modificar por la restricción de solo lectura.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
