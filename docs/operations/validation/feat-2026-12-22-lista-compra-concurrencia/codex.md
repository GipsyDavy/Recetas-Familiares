Commit: f1e47467739bda3f86b4b0c1f4b857717f045859
Evidencia-SHA256: 78dde0e6ea991f803f8415c427c0dcde1b507db065b131c87098c5aa284eb8c9
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-22-lista-compra-concurrencia`  
**Ronda:** 1  
**Ámbito:** corrección, persistencia y sincronización.  
**Modalidad:** revisión estática independiente, exclusivamente en lectura.

## 1. Resumen ejecutivo

La corrección mejora sustancialmente la protección de las modificaciones locales y la serialización de escrituras del servidor. H10 y H11 quedan resueltos para las secuencias originales.

**H12 y H13 requieren todavía cambios.** He identificado dos secuencias en las que pueden perderse modificaciones locales durante la sincronización y una ventana de concurrencia que queda fuera del bloqueo inicial del servidor.

Además, persisten dos problemas heredados que afectan a la continuidad de la sincronización.

| Hallazgo | Severidad | Resultado |
|---|---|---|
| H10. Reintroducción de la marca de migración | Alta | Resuelto |
| H11. Fecha antigua en borrados offline | Media | Resuelto |
| H12. ACK que sobrescribe cambios posteriores | Alta | Parcialmente resuelto |
| H13. Escrituras concurrentes del servidor | Alta | Parcialmente resuelto |
| H14. ACK de receta anterior a su versión definitiva | Alta | Bloqueante |
| H15. Pérdida de una versión base posterior pendiente | Alta | Bloqueante |
| H16. Reactivación offline de favoritos con otro identificador | Alta | Bloqueante heredado |
| H17. Orden de bloqueo de varias listas de compra | Media | Reserva heredada |
| H18. Filas creadas después del bloqueo inicial | Alta | Bloqueante residual de H13 |

Los hallazgos nuevos se fundamentan en el seguimiento estático de las operaciones. **No he ejecutado reproducciones adicionales** debido a la restricción expresa de solo lectura.

## 2. Estado de los hallazgos anteriores

### H10. Alta — Reintroducción de marcas de migración

**Resuelto para la secuencia original.**

Archivos comprobados:

- `Repositories.kt:230-257,549-556,560-575`
- `Repositories.kt:603-604,641-663`
- `Repositories.kt:1291-1304,1356-1381`
- `Daos.kt:29-34,128-130,265-275`
- `AppContainer.kt:80-88`

Las modificaciones offline releen la entidad vigente dentro de la transacción que realiza la escritura. La versión pendiente se calcula a partir de esa entidad.

`deleteRow` también distingue correctamente entre una entidad nueva todavía almacenada con versión cero y otra cuya subida ya se confirmó mientras permanecía abierta la pantalla.

Esto corrige las secuencias anteriores en las que una copia retenida por la interfaz podía:

- Reintroducir `UNRESOLVED_SYNC_VERSION`.
- Eliminar físicamente una fila que ya había sido confirmada.
- Recuperar una entidad cuyo borrado ya figuraba en Room.

La configuración de `AppContainer` proporciona el mismo `RoomTransactor` a los repositorios afectados.

Las pruebas de `ConcurrentEditSyncTest.kt:86-153` cubren las secuencias principales.

La conclusión se limita a estas rutas. Las respuestas satisfactorias de algunas operaciones REST continúan escribiéndose directamente, como se indica en el apartado de residuos.

### H11. Media — Fechas antiguas de borrado

**Resuelto.**

Archivos comprobados:

- `Repositories.kt:192-194,245-252`
- `ConcurrentEditSyncTest.kt:166-198`

El borrado offline registra `Instant.now().toString()` y conserva la versión base vigente.

La comparación realizada por `serverWinsWithoutBase` puede utilizar ahora la fecha de la operación de borrado.

Se conserva la prioridad del borrado remoto.

Permanece la limitación conocida de comparar relojes de dispositivos diferentes. No considero que impida cerrar H11 dentro de la política de resolución elegida.

### H12. Alta — ACK que sobrescribe cambios posteriores

**Parcialmente resuelto.**

Archivos comprobados:

- `Repositories.kt:204-223`
- `Repositories.kt:862-875`
- `Repositories.kt:1014-1076`
- `ConcurrentEditSyncTest.kt:203-293`

La extracción de `reconcileAcks` y la lectura transaccional de `readPendingBatch` son adecuadas.

El caso original de despensa, con una modificación posterior durante el envío y sin otra escritura intermedia, queda corregido.

También mejora el tratamiento de entidades eliminadas durante su primera subida.

Sin embargo, la reconciliación depende de dos condiciones que no siempre se cumplen:

1. Que la versión del ACK corresponda al estado definitivo de la transacción del servidor.
2. Que una versión local posterior pueda reconocerse mediante una comparación numérica directa de `syncVersion`.

H14 y H15 detallan ambos casos.

### H13. Alta — Escrituras concurrentes del servidor

**Parcialmente resuelto.**

Archivos comprobados:

- `SyncService.java:262-269,338-369`
- `RecipeRepository.java:28-37`
- `StockItemRepository.java:24-33`
- `FavoriteRecipeRepository.java:24-36`
- `FamilyNoteRepository.java:24-33`
- `RecipeService.java:106-133`
- `RecipeContentService.java:49-65,87-102`
- `RecipePhotoService.java:154-163`
- `StockItemService.java:80-106`
- `FamilyNoteService.java:86-104`
- `FavoriteRecipeService.java:55-65,74-82`

Para las filas existentes cuando se ejecuta la consulta inicial, la solución es coherente.

El servidor obtiene los bloqueos en un orden fijo de tablas y ordena los identificadores dentro de cada consulta. Las escrituras REST pertinentes utilizan la consulta con bloqueo antes de modificar la entidad.

Los ingredientes, pasos y fotos quedan protegidos mediante su receta.

La secuencia original de borrado concurrente sobre una fila existente queda cubierta.

Persisten dos límites:

- Las listas de compra conservan un orden de adquisición dependiente de la petición, descrito en H17.
- Una fila ausente durante el bloqueo inicial puede aparecer antes de la lectura posterior sin bloqueo, descrito en H18.

## 3. Hallazgos de la ronda 1

### H14. Alta — El ACK de receta contiene una versión anterior a la definitiva

**Bloqueante. Defecto del servidor anterior a esta corrección que impide completar H12.**

Archivos:

- `SyncService.java:271-283,318-325`
- `SyncService.java:454-456,495-497,1007-1009`
- `RecipeEntity.java:234-236,258-260`
- `Repositories.kt:162-185,990-994,1015-1020`
- `SyncControllerTest.java:100-155`
- `ConcurrentEditSyncTest.kt:248-265`

#### Causa

`SyncService.push` construye la respuesta de cada receta inmediatamente después de `upsertRecipe`.

```java
upsertRecipe(family, pushUser, item)
    .ifPresent(recipe -> recipes.add(toRecipeResponse(recipe)));
```

Después procesa ingredientes, pasos y fotos.

Estas operaciones ejecutan `recipe.markContentChanged()`, que termina incrementando `syncVersion`.

El DTO de receta ya construido conserva la versión anterior.

La propia prueba `SyncControllerTest.java:144` espera una versión 1 para una receta enviada junto con un ingrediente y un paso. La descarga posterior comprueba los identificadores, pero no comprueba que la versión de la receta coincida con la del ACK.

#### Secuencia de pérdida

| Operación | Versión |
|---|---:|
| Android crea una receta offline con un ingrediente y un paso | 0 |
| El servidor guarda la receta y construye su ACK | 1 |
| El servidor guarda el ingrediente | 2 |
| El servidor guarda el paso | 3 |
| El usuario borra la receta local mientras espera la respuesta | Fila ausente |
| `reconcileAcks` reconstruye el borrado pendiente usando el ACK | -1 |
| El servidor recibe el siguiente borrado con versión base 1 | 409 |
| La recuperación descarga la receta activa en versión 3 | 3 |

El borrado local puede desaparecer y la receta reaparecer.

La misma causa afecta a una edición posterior de los metadatos de la receta.

**No hace falta que otro miembro modifique la receta.** El propio lote produjo la diferencia de versiones.

#### Insuficiencia de la prueba actual

`ConcurrentEditSyncTest.kt:248-265` reproduce la desaparición local durante el envío, pero simula un ACK con versión 1 y posteriormente comprueba que se envía un borrado con base 1.

No simula la versión definitiva del servidor ni el rechazo de ese segundo envío.

La prueba puede quedar verde mientras la operación real continúa fallando.

#### Propuesta mínima

- Conservar las entidades de receta devueltas por `upsertRecipe`.
- Construir los `RecipeResponse` después de procesar todas las operaciones que modifican su versión, incluidas las fotos.
- Aplicar el mismo criterio de construcción tardía que ya utiliza la compra en `SyncService.java:296-306`.
- Actualizar la prueba del servidor para exigir igualdad entre la versión del ACK y la versión de la descarga inmediata.
- Añadir una prueba de Android que complete el segundo envío y compruebe el resultado definitivo del borrado y de la edición.

No modificaría la política general de resolución de conflictos para solucionar este caso.

### H15. Alta — Una versión base posterior pendiente puede retroceder al recibir un ACK antiguo

**Bloqueante. Deficiencia de la nueva reconciliación generalizada.**

Archivos:

- `Repositories.kt:92-112,136-141`
- `Repositories.kt:204-223`
- `Repositories.kt:627-647`
- `Repositories.kt:1034-1039`
- `ConcurrentEditSyncTest.kt:269-281`

#### Causa

La comprobación actual es:

```kotlin
now.syncVersion > ack.syncVersion -> null
```

La representación de las entidades pendientes utiliza valores negativos. Una fila con `syncVersion = -5` conserva una versión base 5, aunque numéricamente sea inferior a un ACK de versión 4.

#### Secuencia de pérdida

1. Android envía una modificación de despensa basada en la versión 3.
2. El servidor confirma esa modificación en la versión 4, pero su respuesta todavía no ha llegado al repositorio.
3. Una edición REST posterior se confirma en versión 5 y se guarda en Room.
4. El usuario realiza otra modificación y falla la conexión.
5. Room conserva correctamente esta última modificación con versión `-5`.
6. Llega el ACK antiguo de versión 4.
7. La comparación `-5 > 4` devuelve falso.
8. `reconcileAcks` conserva los campos editados, pero sustituye su versión por `-4`.
9. El siguiente envío utiliza base 4, aunque el servidor ya está en versión 5.
10. El 409 y su recuperación pueden descartar la última modificación.

La prueba existente cubre la versión positiva 5. Falta la variante en la que esa versión ya ha vuelto a quedar pendiente.

#### Propuesta mínima

Comparar la versión base conocida mediante `pushBaseVersion(now.syncVersion)`, preservando las excepciones de versión cero y las marcas de migración.

Una base real posterior al ACK debe conservarse intacta.

La comprobación debe considerar también el orden respecto a `ack.deleted`, especialmente para entidades que admiten restauración explícita, como favoritos.

Añadir pruebas de Room para:

- ACK activo de versión 4 frente a edición pendiente `-5`.
- ACK activo de versión 4 frente a borrado pendiente `-5`.
- ACK de borrado anterior frente a una restauración confirmada posterior.
- Marcas de migración positivas y negativas, evitando tratarlas como versiones reales extremadamente altas.

### H16. Alta — Reactivar un favorito offline puede bloquear el lote completo

**Bloqueante heredado. Existía antes de `6e16e80` y también en la base del rango revisado.**

Archivos:

- `Daos.kt:265-272`
- `Repositories.kt:1291-1316`
- `Repositories.kt:958-962,985-1004`
- `SyncService.java:867-894`
- `FavoriteRecipeService.java:55-65`
- `V7__create_favorites_schema.sql:13`

#### Causa

PostgreSQL mantiene una restricción de unicidad para el par familiar y receta:

```sql
UNIQUE (family_id, recipe_id)
```

Esta restricción incluye las filas borradas mediante soft delete.

El alta REST busca el favorito anterior por familia y receta y lo restaura.

La ruta offline de Android busca únicamente favoritos activos. Cuando no encuentra ninguno, crea una entidad con un UUID nuevo.

El servidor de sincronización busca el favorito por su identificador y familia. Cuando no encuentra ese UUID, intenta crear una entidad nueva.

#### Secuencia

1. Existe un favorito confirmado con identificador F1.
2. El usuario lo elimina y el servidor conserva F1 como borrado.
3. Posteriormente, sin conexión, vuelve a marcar la misma receta como favorita.
4. Android crea F2.
5. El servidor intenta insertar F2 para la misma familia y receta.
6. La restricción de unicidad impide la inserción.

Como el envío es transaccional, pueden quedar sin confirmar también la despensa, las notas y las modificaciones de compra incluidas en el mismo lote.

El problema puede repetirse en los reintentos mientras permanezca F2 pendiente.

No he verificado mediante ejecución el código HTTP exacto que devuelve el manejador de excepciones.

#### Propuesta mínima

- Consultar el favorito por familia y receta incluyendo las filas borradas.
- Reutilizar su identificador y versión base cuando se reactive offline.
- Realizar la lectura y la restauración local dentro de la misma transacción.
- Resolver explícitamente las altas pendientes con identificador diferente que ya puedan existir en dispositivos actualizados.
- Mantener la protección del servidor frente a reenvíos antiguos sin intención explícita de restaurar.

Añadir una prueba de eliminación confirmada, reactivación offline y sincronización conjunta con una modificación de compra.

### H17. Media — Dos envíos que afectan a varias listas todavía pueden interbloquearse

**Reserva heredada del desarrollo de la compra. No introducida por esta corrección.**

Archivos:

- `SyncService.java:296-304,723-725,762-771`
- `ShoppingListRepository.java:23-30`
- `Daos.kt:170-175,201-215`
- `Repositories.kt:870-871,930-956`

El bloqueo de recetas, despensa, favoritos y notas sigue un orden determinado.

Las listas de compra todavía se bloquean al procesar cada lista o producto. El orden depende del contenido de la petición.

Las consultas de pendientes de Android tampoco establecen un orden común por identificador de lista.

#### Secuencia posible

| Transacción A | Transacción B |
|---|---|
| Bloquea lista L1 | Bloquea lista L2 |
| Solicita L2 | Solicita L1 |
| Espera a B | Espera a A |

PostgreSQL puede abortar una de las transacciones para resolver el interbloqueo.

También existe este orden cruzado cuando una operación modifica los metadatos de una lista y contiene productos de otra.

La prueba `SyncControllerTest.java:867-890` comprueba el orden de despensa. No cubre esta combinación de listas.

#### Propuesta mínima

Recopilar los identificadores de listas afectadas tanto por `shoppingLists` como por `shoppingListItems` y bloquear las listas existentes en orden de identificador antes de realizar las modificaciones.

Mantener las comprobaciones actuales de familia, pertenencia y borrado.

Añadir una prueba PostgreSQL con dos listas y dos lotes de orden inverso.

Lo clasifico como Media porque la transacción abortada debería poder reintentarse y la cola local permanece disponible. No he identificado una pérdida directa de datos causada exclusivamente por este interbloqueo.

### H18. Alta — Una fila ausente durante el bloqueo inicial puede aparecer después sin quedar protegida

**Bloqueante residual de H13. La ventana pertenece al nuevo mecanismo de bloqueo en dos fases.**

Archivos:

- `SyncService.java:344-369`
- `SyncService.java:371-373,617-633`
- `StockItemRepository.java:22,31-33`
- `StockItemEntity.java:167-196`
- `application.yml:12`

#### Causa

`lockPushedRows` ejecuta consultas con bloqueo sobre los identificadores presentes y descarta las colecciones devueltas.

Posteriormente, los métodos `upsert` vuelven a consultar esos identificadores mediante métodos ordinarios sin bloqueo.

Para una fila existente y cargada durante la primera consulta, el contexto de persistencia conserva la entidad bloqueada.

Una fila que todavía no existe de forma visible durante esa consulta no obtiene esa protección.

#### Secuencia posible

Bajo el aislamiento habitual `READ COMMITTED` de PostgreSQL:

1. Una primera subida está creando una fila de despensa X y todavía no ha confirmado.
2. Llega un reenvío del mismo identificador.
3. La consulta inicial de bloqueo del reenvío no obtiene X.
4. El reenvío continúa con las demás consultas del lote.
5. La primera subida confirma X.
6. Otra operación comienza a borrar X.
7. El reenvío ejecuta `findByIdAndFamily_Id`, sin bloqueo, y puede leer la última versión confirmada activa.
8. El borrado confirma.
9. El reenvío escribe la entidad activa que leyó anteriormente.

`StockItemEntity.update` establece expresamente `deleted = false`.

Por tanto, el mecanismo inicial no garantiza por sí solo que toda entidad utilizada posteriormente para escribir haya quedado bloqueada.

No he observado una configuración explícita de aislamiento superior que elimine esta secuencia. Tampoco he ejecutado la reproducción.

#### Propuesta mínima

Conservar la información de cuáles fueron las filas realmente bloqueadas y evitar modificar una entidad encontrada posteriormente sin adquirir protección sobre su estado vigente.

La solución debe mantener el orden global de adquisición. Si aparece una fila concurrente que no estaba en el conjunto bloqueado, una opción conservadora es abortar y reintentar la transacción completa con una nueva lectura ordenada.

Añadir una prueba que retenga un alta inicial y permita que el reenvío avance entre la consulta de bloqueo y la consulta de escritura.

## 4. Matriz de comprobación de `reconcileAcks`

| Estado al recibir el ACK | Evaluación |
|---|---|
| Fila idéntica a la enviada | Correcto. Se aplica el ACK |
| Edición posterior sobre la misma base | Correcto si el ACK contiene la versión definitiva |
| Borrado posterior sobre la misma base | Correcto con la misma condición |
| Alta de despensa eliminada físicamente durante el envío | Correcto. Se genera un borrado pendiente |
| Alta de receta eliminada durante el envío, sin contenido | Correcto para la secuencia examinada |
| Alta de receta eliminada durante el envío, con contenido | Incorrecto. H14 |
| Ingrediente o paso desaparecido junto con su receta | Es razonable omitir su ACK si se garantiza el borrado posterior de la receta |
| Versión positiva posterior a un ACK activo | Correcto |
| Versión negativa con base posterior al ACK | Incorrecto. H15 |
| ACK borrado frente a un reenvío antiguo sin base | Correcto |
| ACK borrado frente a una restauración posterior confirmada | La prioridad incondicional del ACK requiere corrección |
| Marca pendiente de migración negativa | Se conserva la modificación sobre la versión confirmada cuando procede |
| Marca positiva de migración de compra | No debe interpretarse como una versión real al ampliar la comparación |
| Lista cuyo borrado ha sido confirmado | Correcta la liquidación de sus productos pendientes |

### Lectura de las colas

`Repositories.kt:862-875` reúne las ocho categorías de pendientes en una única transacción.

Esta modificación evita construir una petición mezclando el estado de una receta o lista anterior a su borrado con el estado posterior de sus hijos.

La considero correcta.

## 5. Bloqueos, contexto de persistencia y aislamiento familiar

### Orden de adquisición

El orden incorporado por `lockPushedRows` es consistente:

1. Recetas, incluidas las asociadas al contenido enviado.
2. Despensa.
3. Favoritos.
4. Notas.
5. Listas de compra durante su procesamiento.

Las cuatro primeras categorías utilizan consultas ordenadas por identificador.

No he identificado un orden inverso entre esas cuatro categorías en las escrituras REST examinadas que produzca por sí mismo un interbloqueo equivalente al de H17.

### Lecturas anteriores al bloqueo

Antes de `lockPushedRows`, `SyncService.push` comprueba permisos y obtiene familia y usuario.

La consulta adicional de fotos devuelve identificadores de receta mediante una proyección escalar:

- `RecipePhotoRepository.java:63-64`

No he identificado en esa consulta una carga anticipada de la entidad mutable de receta que invalide la lectura posterior bloqueada.

En el alta REST de favoritos se consulta previamente la receta asociada y posteriormente se bloquea el favorito. Esa operación modifica el favorito.

La ventana descrita en H18 permanece para aquellas entidades que todavía no eran visibles durante la adquisición inicial.

### Bloqueos de claves ajenas

`SyncControllerTest.java:892-919` aporta una prueba específica sobre la convivencia de las escrituras de receta con `FOR KEY SHARE`.

La considero una comprobación pertinente para las referencias desde notas, favoritos y menús.

La afirmación de que Hibernate emite `FOR NO KEY UPDATE` procede del contexto y de la evidencia aportada. No he capturado personalmente el SQL generado.

### Aislamiento entre familias

En las rutas examinadas se mantienen los filtros familiares de las nuevas consultas con bloqueo, las comprobaciones de permisos y la validación de pertenencia de las entidades relacionadas.

La proyección de identificadores de receta de las fotos también incorpora el filtro familiar.

En Android, las colas se seleccionan por familia y las consultas de productos e ingredientes utilizan sus entidades padre.

Las consultas auxiliares `findByIds` de reconciliación dependen de la unicidad global de los identificadores y de que los ACK correspondan al lote familiar solicitado. No he constatado una regresión concreta de aislamiento familiar en esta corrección.

Esta conclusión corresponde a la revisión funcional del ámbito solicitado. No constituye una certificación integral de seguridad.

## 6. Evaluación de los residuos declarados

| Residuo | Evaluación |
|---|---|
| Menús sin bloqueo | **Aceptable con reservas** mientras los clientes no los editen offline y se mantenga documentado el límite de concurrencia |
| Alta offline cuya respuesta se pierde y que se borra posteriormente | **No aceptable como garantía general de conservación de borrados.** Existe pérdida de intención del usuario |
| Listado REST antiguo recibido después de una subida | **Aceptable únicamente si existe recuperación efectiva.** La siguiente sincronización no garantiza siempre recuperar la fila si su modificación ya quedó detrás del cursor |
| Subida de foto que retiene la receta | **Aceptable con reservas.** Es un coste de concurrencia razonable si existen tiempos de espera y límites operativos adecuados |
| Versiones antiguas ya publicadas | **Aceptable como transición limitada.** Conviene reducir el periodo de convivencia |
| Descarte silencioso tras un 409 real | **Aceptable con reservas** bajo la política actual de servidor ganador, pendiente de información al usuario |

### Alta con respuesta perdida

`Repositories.kt:237-242` olvida físicamente una entidad cuya versión sigue siendo cero.

Si la petición anterior llegó al servidor y únicamente se perdió la respuesta, esa versión cero no demuestra que la entidad sea exclusivamente local.

La compra ya aplica un tratamiento más conservador para este supuesto en:

- `Repositories.kt:1081-1104`
- `Repositories.kt:1180-1194`

Recomiendo extender ese criterio a las demás entidades cuando resulte aplicable.

Este residuo es distinto de H14. En H14 la respuesta sí llega y aun así el borrado puede terminar descartado.

### Listados REST tardíos

`Repositories.kt:476-479,594-600` protege las filas pendientes de subida.

Una vez aplicado el ACK, una fila deja de estar pendiente y una respuesta REST anterior puede volver a escribir una versión inferior.

El margen de treinta segundos de `SyncService.java:73,130` reduce la probabilidad de permanencia, pero no demuestra que una descarga incremental posterior vaya a incluir la fila.

La propuesta mínima es impedir el retroceso de versiones conocidas al aplicar listados REST, contemplando expresamente las marcas de migración.

### Conflictos 409

La aceptación de la política de servidor ganador debe limitarse a conflictos reales.

H14 y H15 producen conflictos derivados de una versión base incorrecta del propio cliente o de una respuesta incompleta del servidor. No quedan cubiertos por esa aceptación.

## 7. Validación ejecutada

### Integridad de los artefactos

| Comprobación | Resultado |
|---|---|
| Commit revisado frente al JSON | Coincide |
| Commit base frente al JSON | Coincide |
| SHA-256 de `evidencia.json` suministrado | Coincide |
| SHA-256 del JSON versionado | Coincide |
| Parche completo frente al diff Git del rango solicitado, en las rutas suministradas | Coincide |
| Parche de corrección frente al diff desde `54f80fd` | Coincide |
| Cambios funcionales desde `6e16e80` incluidos en el parche de corrección | Comprobados |
| Diferencias funcionales entre el commit revisado y el árbol local de Android, backend y escritorio | Ninguna observada |
| `git diff --check` del ámbito funcional completo | Salida 0 |
| Consultas `--pending` de los tres agentes | Ejecutadas |

El `HEAD` local durante la revisión es:

`cef01f207c4f4f4706eb81aff5d9db00a53fecfa`

Los cambios posteriores al commit revisado corresponden al registro, al relevo y a la evidencia de validación.

El parche prioritario coincide exactamente, tras normalizar los saltos de línea, con el rango desde `54f80fd`. La diferencia respecto a utilizar `6e16e80` como origen corresponde a la coordinación intermedia. El contenido funcional de Android y backend desde `6e16e80` está incluido.

### Revisión estática realizada

- Contraste del informe anterior propio de Codex.
- Revisión de las modificaciones de los repositorios Android y sus consultas Room.
- Seguimiento de las versiones cero, pendientes, confirmadas y de migración.
- Análisis de la composición transaccional del lote.
- Seguimiento del ACK, descarga protegida y recuperación de conflictos.
- Contraste entre las respuestas simuladas de Android y la construcción efectiva de respuestas del servidor.
- Revisión de las consultas con bloqueo y de su orden de adquisición.
- Comprobación de las rutas REST de escritura afectadas.
- Revisión de las restricciones de persistencia de favoritos.
- Comprobación de los filtros familiares pertinentes.
- Aplicación manual de los criterios relevantes de `owasp-security` sobre autorización, integridad de datos y tratamiento de errores.

### Evidencia aportada por el implementador

Los tres perfiles del JSON registran código de salida cero.

| Perfil | Resultado comunicado en `tests.txt` |
|---|---|
| Backend | 267 pruebas, 0 fallos |
| Escritorio | 174 pruebas, 0 fallos, 1 omitida |
| Android | 220 pruebas, 0 fallos |
| Android `assembleDebug` | Correcto |

La evidencia también documenta el rojo previo:

- `ConcurrentEditSyncTest`: 12 fallos de 13 pruebas.
- `SyncRepositoryTest`: un fallo en la lectura transaccional del lote.
- `SyncControllerTest`: 17 fallos y un error en 18 casos.

`scan.txt` comunica cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a ejemplos en pruebas y documentación.

He contrastado los archivos aportados. No he repetido esas ejecuciones.

## 8. Validación no ejecutada

- Compilaciones Maven y Gradle.
- Suites automatizadas de Android, backend y escritorio.
- `assembleDebug`.
- Reproducción ejecutada de H14 a H18.
- Ejecución de Room y Robolectric.
- Pruebas sobre PostgreSQL real.
- Captura del SQL de Hibernate y observación directa de bloqueos.
- Pruebas manuales en Android y JavaFX.
- Semgrep y TruffleHog.
- `owasp-compliance-checker`, no disponible entre las herramientas identificadas. No emito un PASS de cumplimiento OWASP.
- `--authorship` y `--gate`, cuyo recorrido del historial puede crear almacenamiento temporal para comprobar los merges.
- `git fetch` y `git pull`, incompatibles con la orden de solo lectura.
- iOS, excluido expresamente del encargo.

El entorno tampoco permite acreditar el modelo y esfuerzo efectivos. La declaración de ambos como `DESCONOCIDO` no acredita de forma independiente el cumplimiento del perfil mínimo H.

No he modificado archivos, creado commits, lanzado subagentes ni consultado informes de otros agentes sobre esta tarea.

## 9. Criterios para la siguiente ronda

Antes de emitir un veredicto favorable, considero necesario comprobar como mínimo:

1. Que el ACK de una receta con contenido devuelve la misma versión que una descarga inmediata.
2. Que una receta creada offline y borrada durante su subida permanece borrada después de completar el siguiente envío y la descarga.
3. Que una edición pendiente basada en versión 5 conserva esa base frente a un ACK anterior de versión 4.
4. Que la reactivación offline de un favorito previamente borrado no impide confirmar el resto del lote.
5. Que las filas aparecidas durante la adquisición de bloqueos no se modifican posteriormente a partir de una lectura desprotegida.

Recomiendo incluir también la prueba de orden inverso de dos listas de compra y la protección frente a respuestas REST antiguas.

La nueva evidencia debe quedar vinculada al commit que incorpore las correcciones.

## 10. Cierre de la ronda 1

**No recomiendo integrar en `main` con el estado actual.**

H10 y H11 están corregidos. H12 y H13 presentan mejoras reales, pero todavía existen secuencias que contradicen la garantía de conservar modificaciones simultáneas establecida en la especificación.

La prioridad inmediata es corregir H14 y H15. Ambos permiten perder cambios propios sin intervención de otro miembro de la familia.

**Revisiones pendientes según el registro consultado:**

- Codex, ronda 1, cuyo resultado se entrega en este informe.
- Google Antigravity, ronda 1, en su ámbito independiente.

El registro permanece sin modificar por la restricción de solo lectura.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
