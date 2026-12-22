Commit: a6c446ff35644cbc6e0e9ae1675bb375d5c2e80e
Evidencia-SHA256: fd378d28c88c5049255d1401d54deaa498e2dfba0882f0a59832039b64f8e7ed
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H | Ronda: 1]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-22-lista-compra-main`  
**Ámbito:** corrección, persistencia, sincronización y compatibilidad entre clientes.  
**Modalidad:** revisión independiente en solo lectura.

## 1. Resumen ejecutivo

La corrección resuelve el caso ordinario del conflicto de compra que motivó el bloqueo anterior. También mejora sustancialmente las pruebas de concurrencia y completa las pruebas negativas de restauración.

Sin embargo, la recuperación generalizada del 409 y el margen temporal presentan problemas adicionales que impiden aprobar la integración.

| Severidad | Hallazgo | Bloqueante |
|---|---|---|
| Alta | Pérdida de pendientes con versión cero durante la recuperación de un 409 | Sí |
| Alta | Retención indefinida del cursor por ingredientes y pasos con versión cero | Sí |
| Alta | Posible pérdida de cambios durante descargas paginadas prolongadas | Sí |
| Media | Regresión de compatibilidad con Android publicado | No, condicionada al despliegue |
| Media | Acceso a la caché JavaFX desde un hilo de trabajo | No |
| Baja | Comprobaciones incompletas en las pruebas concurrentes de renombrado | No |

**Resultado de la revisión: tres bloqueantes.** Las secuencias descritas proceden del análisis estático del código. No las he reproducido mediante ejecución de las aplicaciones.

## 2. Estado de los hallazgos anteriores

### 2.1. Alta — Cursor adelantado y recuperación imposible del 409

**PARCIALMENTE RESUELTO.**

`SyncService.java:121-129` devuelve un cursor retrasado 30 segundos. `Repositories.kt:650-664,886-891` realiza una descarga incremental y, cuando ninguna versión recibida explica el conflicto, solicita una descarga desde el principio.

`SyncRepositoryTest.kt:429-506` comprueba tanto la recuperación incremental como la recuperación desde el principio y la conservación de pendientes con versiones base conocidas.

Para la secuencia concreta de la ronda anterior, una actualización de compra confirmada detrás del cursor puede recuperarse aunque la descarga incremental esté vacía.

Quedan abiertos los problemas de conservación de pendientes, progreso del cursor y paginación detallados en los hallazgos nuevos.

### 2.2. Media — Pruebas de concurrencia dependientes de temporizadores

**RESUELTO en su aspecto principal.**

`SyncControllerTest.java:662-699` sustituye la liberación programada a los 1.500 ms por una comprobación de los bloqueos efectivos mediante `pg_locks` y `pg_blocking_pids`.

La espera tiene límite y el resultado se comprueba explícitamente. Desaparece la posibilidad anterior de aprobar simplemente porque la primera transacción confirme antes de que llegue la segunda.

Mantengo una observación Baja sobre las comprobaciones finales de los renombrados.

### 2.3. Baja — Cobertura negativa de `restoreItem`

**RESUELTO.**

`ShoppingListRepositoryOfflineTest.kt:255-275` incorpora los tres casos solicitados:

- Lista de otra familia.
- Lista borrada.
- Cantidad negativa.

Comprueba además la ausencia de escrituras.

`Repositories.kt:1110-1123` mantiene la validación de campos, la comprobación de la lista activa dentro de la transacción y la creación con identificador nuevo.

## 3. Hallazgos nuevos

### H1. Alta — Un 409 puede descartar una edición pendiente con versión cero en el Android nuevo

**BLOQUEANTE.**

**Archivos afectados**

- `Repositories.kt:107-108,132-137,545-564,678-708,1240-1252`.
- `Daos.kt:104-111,270-277`.
- `StockItemEntity.java:56-57,68-108`.
- `StockItemService.java:53-69`.
- `FamilyNoteEntity.java:51,61-83`.
- `FamilyNoteService.java:68-76`.

La protección introducida en `withoutUnchangedPending` compara la versión base local con la versión recibida del servidor.

Existe una incompatibilidad en la representación de la versión cero:

- Una entidad creada mediante REST puede permanecer en el servidor con `syncVersion = 0`.
- Una edición local sin conexión sobre esa entidad conserva el cero mediante `dirtyVersion(0)`.
- `pushBaseVersion(0)` devuelve `null`.
- La recuperación compara `null` con la versión remota `0`. La comparación falla y la fila remota se escribe sobre la pendiente.

**Secuencia de pérdida**

1. El servidor crea un producto de despensa con versión cero.
2. Android recibe el producto y el usuario modifica su cantidad sin conexión.
3. Otro miembro modifica una lista de la compra sobre la que Android también tiene cambios.
4. El lote completo recibe un 409.
5. La recuperación recibe el producto de despensa original, bien por el margen de 30 segundos o bien por la descarga completa.
6. La cantidad local se sobrescribe aunque nadie hubiera modificado ese producto en el servidor.

La transacción del servidor revierte el lote rechazado. Por tanto, la edición descartada tampoco había quedado guardada allí.

La misma representación aparece en las notas familiares. La prueba nueva utiliza versiones negativas con base conocida y no cubre el cero.

Esto contradice la afirmación de `CONTINUAR.md` de que la versión nueva evita esa pérdida y la garantía documentada en `2026-12-17-lista-compra-manual-design.md`.

**Propuesta mínima**

Conservar los pendientes locales de versión cero cuando la fila remota correspondiente continúa en versión cero. Diferenciar expresamente esta situación de una base desconocida y de un alta confirmada cuya respuesta se perdió.

Añadir pruebas de recuperación incremental y completa que incluyan una edición local de despensa y una nota con versión cero, junto a un conflicto independiente de compra. Comprobar el siguiente envío y el contenido efectivamente conservado.

La normalización general de las versiones iniciales de otros dominios puede abordarse separadamente, pero la recuperación nueva debe preservar esos datos desde esta entrega.

### H2. Alta — El cursor puede quedar retenido indefinidamente por filas que nunca se enviarán

**BLOQUEANTE.**

**Archivos afectados**

- `Repositories.kt:622-646,671-676,694-703,783-807,865-868`.
- `Daos.kt:58-63,85-90`.
- `RecipeContentService.java:56-67,94-104,183-209`.
- `RecipeIngredientEntity.java:51,62-99`.
- `RecipeStepEntity.java:44,73-82`.
- `SyncService.java:541-568`.

El método `keep` activa `skippedPending` cuando encuentra cualquier identificador pendiente. El cursor queda retenido si se ha omitido al menos una fila.

Las consultas de ingredientes y pasos consideran pendiente toda fila con versión menor o igual a cero. Sin embargo, el envío solo incluye ingredientes y pasos asociados a recetas pendientes de creación o edición.

El servidor puede crear ingredientes y pasos mediante REST con versión cero y, al mismo tiempo, incrementar la versión de su receta mediante `markContentChanged()`.

**Secuencia de falta de progreso**

1. Una receta sincronizada tiene versión positiva.
2. Un ingrediente creado mediante REST tiene versión cero.
3. Android recibe ambos y los guarda en Room.
4. El margen temporal hace que vuelva a recibir el ingrediente.
5. `findPendingIds` lo considera pendiente y `keep` lo omite.
6. El cursor queda retenido.
7. La receta tiene versión positiva y no entra en `pendingRecipes`. El ingrediente tampoco se incorpora al envío.
8. Las sincronizaciones siguientes repiten la misma descarga y vuelven a omitir el ingrediente.

Este comportamiento puede prolongarse aunque el servidor deje de recibir escrituras. El margen desaparece como explicación temporal porque el cliente continúa utilizando el mismo cursor antiguo.

Si la situación aparece durante una descarga inicial paginada, puede provocar repeticiones desde el principio. Con suficientes páginas también puede impedir superar el límite defensivo de 50 páginas.

**Propuesta mínima**

Distinguir entre una fila realmente pendiente de envío y una copia sincronizada con versión inicial cero.

Para ingredientes y pasos, hacer coherente la protección del cursor con el conjunto que el cliente puede enviar efectivamente. Evitar que una repetición idéntica de una fila sincronizada retenga el cursor.

Añadir una prueba con dos o tres sincronizaciones consecutivas, una receta positiva, ingredientes y pasos remotos de versión cero y ausencia de modificaciones locales. Exigir avance del cursor y ausencia de descargas completas repetidas.

### H3. Alta — El margen temporal puede agotarse durante la propia paginación

**BLOQUEANTE.**

**Archivos afectados**

- `SyncService.java:121-129,132-204,217-249`.
- Android, `Repositories.kt:616-647`.
- Escritorio, `SyncRepository.java:52-95`.
- iOS, `SyncRepository.kt:20-45`.

El servidor calcula un `serverTime` diferente para cada petición. Los clientes persisten el valor de la última página completada.

El margen de 30 segundos cubre una escritura todavía pendiente de confirmación en una descarga corta. No cubre necesariamente la duración completa de una descarga paginada.

**Secuencia posible**

1. Una transacción asigna `updatedAt` en el instante T.
2. La primera página consulta la tabla antes de que confirme esa transacción.
3. Otras filas ya confirmadas permiten que `nextSince` avance por encima de T.
4. La transacción inicial confirma pocos segundos después.
5. Las páginas posteriores consultan desde un cursor posterior a T.
6. La descarga termina más de 30 segundos después de T.
7. El cliente guarda el `serverTime` de la última página menos esos 30 segundos, que sigue siendo posterior a T.

La actualización queda fuera tanto de la descarga actual como de las incrementales posteriores.

La escritura puede haber tardado menos de 30 segundos en confirmarse. Por tanto, el residuo documentado sobre transacciones largas no describe completamente el riesgo.

El mecanismo de recuperación del 409 puede rescatar posteriormente determinados conflictos en Android. Los cambios que el usuario únicamente consulta pueden permanecer desactualizados. Escritorio e iOS tampoco disponen de esa recuperación específica.

**Propuesta mínima**

Mantener una referencia temporal estable para toda la descarga lógica. Una opción compatible con el contrato actual consiste en conservar el primer `serverTime` recibido y utilizarlo como cursor final al completar todas las páginas.

Revisar también el avance parcial al alcanzar el máximo de páginas, para que la reanudación no invalide esa garantía.

Añadir una prueba con dos páginas, una confirmación entre ambas y una diferencia entre sus tiempos superior al margen. Comprobar que la sincronización posterior recupera la fila.

### H4. Media — El margen amplía el riesgo de pérdida en Android publicado

**RESERVA DE COMPATIBILIDAD.**

**Archivos afectados**

- `SyncService.java:127`.
- Android `v1.4.1`, `Repositories.kt:497-552,644-647`.
- `CONTINUAR.md`, apartado de residuos del 2026-12-22.

He contrastado la recuperación con el código de la etiqueta `v1.4.1`. Ante un 409 ejecuta una descarga sin protección de pendientes.

El nuevo servidor devuelve de nuevo filas recientes que el cliente anterior ya había recibido. Una edición local sobre cualquiera de esas filas puede perderse durante la recuperación de un conflicto distinto.

El riesgo está correctamente identificado para los clientes publicados. Es una regresión inducida por el cambio del comportamiento del servidor y no requiere que falle la migración V21.

**Propuesta mínima**

Preparar una transición controlada y documentar explícitamente el intervalo de exposición. Valorar habilitar el margen según la capacidad del cliente o coordinar la actualización antes de mantener el comportamiento nuevo de forma generalizada.

La recomendación de sincronizar antes de instalar el APK reduce el riesgo, pero no protege todas las ediciones realizadas entre el despliegue del servidor y la actualización de los teléfonos.

### H5. Media — `warmHistory` consulta una colección JavaFX desde un hilo virtual

**NO BLOQUEANTE.**

**Archivos afectados**

- `ShoppingListView.java:147,204,215-232`.
- `SimpleCache.java:17-25,29-52`.

La nueva carga de historial ejecuta en segundo plano:

```java
context.getStockRepository().getCache().getItems().isEmpty()
```

`SimpleCache` utiliza una `ObservableList`. Su contenido puede cambiar desde el hilo JavaFX mientras el hilo virtual consulta la colección.

La escritura posterior sí utiliza `Platform.runLater` y comprueba la generación de la caché. Esa parte está bien encaminada.

La lectura inicial introduce una carrera innecesaria y contradice el criterio aplicado anteriormente para separar las operaciones JavaFX de los hilos de trabajo.

**Propuesta mínima**

Consultar el estado de la caché desde el hilo JavaFX antes de iniciar la carga, o eliminar la comprobación inicial y conservar la comprobación final dentro de `Platform.runLater`.

Mantener la validación de generación antes de aplicar la respuesta.

### H6. Baja — Las pruebas de renombrado no comprueban el producto finalmente actualizado

**NO BLOQUEANTE.**

**Archivo afectado**

- `SyncControllerTest.java:553-569,593-616`.

Las dos pruebas de renombrado comprueban la respuesta HTTP, el nombre persistido de la lista y su versión.

Sigue faltando la comprobación del producto que originó la operación concurrente. Una implementación que mantuviera correctamente el nombre pero omitiera la modificación del producto podría satisfacer esas aserciones.

**Propuesta mínima**

Consultar el producto mediante JDBC después de ambas operaciones y comprobar su nombre, marcado y versión esperados.

## 4. Persistencia, transacciones y compatibilidad

### Backend y PostgreSQL

Se mantiene la valoración favorable de las correcciones anteriores sobre las escrituras concurrentes de compra.

- `ShoppingListRepository.java:24-30` utiliza bloqueo pesimista de escritura con filtro familiar.
- `SyncService.java:259-303,674-750` procesa las escrituras dentro de una transacción y adquiere el bloqueo de la lista antes de leer el producto.
- `ShoppingListService.java:141-167,191-211,221-253,278-281` conserva el mismo mecanismo en las escrituras REST.
- `ShoppingListEntity.java:153-171` separa la modificación temporal de la lista del incremento de versión de sus campos propios.
- El ACK de las listas se construye después de procesar los productos.

El orden incompatible de adquisición de bloqueos entre lotes sigue pudiendo provocar un interbloqueo. Mantengo la reserva anterior sobre reintentos, sin evidencia nueva de confirmaciones parciales en esa secuencia.

### Migraciones

**V21:** `V21__shopping_sync_version_starts_at_one.sql:4-5` actualiza las versiones cero de listas y productos y modifica `updated_at` para que vuelvan a aparecer en la sincronización incremental.

**Room v4:** `AppContainer.kt:110-121` transforma las versiones cero heredadas de compra en el marcador de versión desconocida sin reiniciar el cursor familiar.

Ambas medidas son coherentes para compra. No solucionan la ambigüedad de versión cero de otros dominios que ahora participan en la recuperación ampliada.

### Android

La aplicación conserva medidas positivas:

- Exclusión mediante `syncMutex`.
- Cursor separado por familia.
- Comprobación del usuario propietario después de las solicitudes.
- Aplicación transaccional de las páginas.
- Reconciliación específica de pendientes y ACK de compra.
- Recuperación incremental antes de recurrir al inicio de la descarga.

La recuperación desde el principio se aplica a todos los dominios. Esto aumenta el impacto de cualquier error de clasificación de pendientes y exige resolver H1 y H2.

### Escritorio

La creación de listas mantiene la captura de familia y generación en `ShoppingListRepository.java:105-123`.

La carga nueva de historial y despensa está conectada al alta de listas. `ShoppingListView.java:215-232` comprueba la generación antes de aplicar los datos de despensa.

`StockRepository.java:22-29` limita esta carga a los primeros 100 productos. Las sugerencias pueden ser parciales en despensas mayores.

La actualización de compra mediante `ShoppingListRepository.java:201-210` combina las filas por identificador. No he identificado una duplicación de productos causada exclusivamente por el margen temporal.

### iOS

`ios/composeApp/src/commonMain/kotlin/org/gipsybuho/recetasfamiliares/sync/SyncRepository.kt:20-45` conserva la paginación y persiste el `serverTime` final.

El código inspeccionado aplica recetas, ingredientes y despensa mediante sustitución por identificador. No he encontrado una implementación equivalente de la nueva edición manual de compra en ese método.

El contrato de respuesta sigue siendo compatible estructuralmente. Persiste el riesgo temporal descrito en H3 y el límite de 50 páginas sin guardar avance parcial.

No se ha compilado ni ejecutado iOS.

### Aislamiento familiar y convivencia con WebSocket

La comparación con el commit anteriormente revisado confirma que, antes de esta última corrección, las diferencias de código de los módulos examinados corresponden al cambio de sesiones WebSocket y expulsión de miembros incorporado desde `main`.

No he encontrado interferencias directas de esos cambios con las modificaciones de persistencia de compra.

Las consultas ordinarias revisadas conservan los filtros familiares y las comprobaciones de permisos. No he demostrado una transferencia de datos entre familias en los recorridos examinados.

## 5. Evaluación de los residuos declarados

| Residuo | Evaluación |
|---|---|
| Escrituras que tardan más de 30 segundos en confirmar | Aceptable con reservas únicamente después de resolver H3. El margen sigue siendo una mitigación temporal. |
| Pérdida de pendientes en Android publicado | Requiere una decisión de despliegue informada. Debe mantenerse documentada y minimizarse la exposición. |
| Ausencia de prueba automática de «Nueva lista» en escritorio | Aceptable con reservas si se corrige H5 y se realiza validación manual antes de distribuir. |
| Confirmación tardía de un alta cuyo borrado local se olvidó | Mantengo la reserva Media anterior. Puede reaparecer la lista y ser necesario repetir el borrado. |
| Marcados pendientes de la aplicación anterior | Mantengo la reserva anterior. La migración no puede reconstruir de forma fiable una intención que comparte representación con una copia limpia. |
| Interbloqueos de lotes con varias listas | Aceptable con reservas por la atomicidad transaccional y el reintento. |
| Última escritura en copias antiguas sin versión conocida | Aceptable con reservas bajo la política documentada. |
| Lote con 400 y borrado con versión antigua | Sigue siendo una limitación conocida. La recuperación nueva del 409 no garantiza resolver ese caso. |

La afirmación de que el Android nuevo conserva siempre los pendientes que nadie más modificó debe corregirse mientras permanezca H1.

## 6. Validación ejecutada

- Lectura del encargo, documentación operativa, tabla de modelos, registro y revisión anterior de Codex.
- Comprobación de la rama local `feat/lista-compra-main`.
- Comprobación de HEAD `12e26e4b2007f4d46b51e5a7c07d5f90180e2063`.
- Verificación del commit solicitado y del rango desde `e9bb55a48c6318f0291d2f5cda558bf6fab38279`.
- Comparación con `78a0f9b`, `dfa6c29`, `a581071`, `6aca131` y la etiqueta `v1.4.1` en los ámbitos relevantes.
- Revisión del parche prioritario, historial, equivalencia y diferencias efectivas mediante Git.
- Comprobación de que el commit posterior al revisado únicamente cambia el registro, el relevo y la evidencia.
- Cálculo SHA-256 del archivo suministrado y del objeto JSON versionado en HEAD. Ambas huellas coinciden con la solicitada.
- `git diff --check` del rango completo y del tramo de corrección, ambos con salida cero.
- Consulta de las tres colas con Node `v24.24.0`.
- Revisión estática de versiones, migraciones, ACK, pendientes, paginación, transacciones, recuperación de conflictos y cachés.
- Aplicación manual de los criterios pertinentes de `owasp-security` sobre integridad, autorización, aislamiento familiar y tratamiento de errores.

### Evidencia aportada por el implementador

El JSON acredita los tres perfiles con código de salida cero. `tests.txt` comunica los siguientes resultados:

| Perfil | Resultado comunicado |
|---|---|
| Backend | 244 pruebas, 0 fallos, 0 errores |
| Escritorio | 170 pruebas, 0 fallos, 0 errores, 1 omitida |
| Android | 193 pruebas, 0 fallos |
| Android `assembleDebug` | Correcto |

El mismo archivo documenta el fallo previo de la prueba de confirmación tardía y de las dos pruebas Android de recuperación.

`scan.txt` comunica cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a ejemplos de pruebas y documentación. Ninguna figura como bloqueante.

He comprobado estos resultados en los archivos suministrados. No he repetido su ejecución.

## 7. Validación no ejecutada

- Compilaciones Maven, Gradle y `assembleDebug`.
- Suites automatizadas de backend, escritorio y Android.
- PostgreSQL real, captura del SQL de Hibernate y observación directa de bloqueos.
- Reproducción ejecutada de H1, H2 y H3.
- Pruebas instrumentadas de Room, emulador Android e interfaz JavaFX.
- Compilación y pruebas de iOS en macOS.
- Semgrep, TruffleHog y comprobador automatizado de cumplimiento OWASP. No emito un PASS de seguridad.
- `--authorship` y `--gate`, porque `scripts/agents/governance/git.mjs:20-32` utiliza un directorio temporal y `merge-tree --write-tree`, incompatibles con la restricción expresa de solo lectura.
- `git fetch` y `git pull`. La rama consultada no muestra upstream y se ha respetado la modalidad de solo lectura.

El entorno no ha confirmado el identificador exacto del modelo efectivo ni el esfuerzo seleccionado. Conforme al encargo, ambos quedan declarados `DESCONOCIDO`. No puedo acreditar independientemente el cumplimiento del perfil mínimo H.

No he modificado, creado, borrado, preparado ni commiteado archivos. No he lanzado subagentes ni leído informes de otros agentes sobre esta tarea nueva.

## 8. Condiciones para una nueva revisión

1. Preservar las ediciones pendientes de versión cero durante la recuperación de conflictos independientes.
2. Garantizar el avance del cursor ante ingredientes y pasos sincronizados con versión cero.
3. Garantizar que una descarga paginada prolongada no deje atrás confirmaciones posteriores a una página ya consultada.
4. Incorporar pruebas de regresión que cubran esas tres secuencias y comprueben el progreso en sincronizaciones sucesivas.
5. Corregir el acceso a la caché JavaFX y completar las aserciones de concurrencia.
6. Regenerar evidencia vinculada al nuevo commit y actualizar los residuos documentados.

**Revisiones pendientes:** nueva ronda de Codex sobre las correcciones y revisión independiente de Google Antigravity según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H | Ronda: 1]**

**Cierre de la ronda:** no recomiendo integrar en `main`. La corrección mejora el comportamiento anterior, pero permanecen tres riesgos bloqueantes de integridad y progreso de la sincronización. La aceptación del riesgo de la tarea sustituida no cubre estos hallazgos ni la evidencia actual.
