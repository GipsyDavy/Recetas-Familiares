Commit: 946b72ce97908ec0cbbe23615c1c6a67049e3a7c
Evidencia-SHA256: e0c494b6bd3c767eac156315a9df64eb1e5a05c48ffbae5710e633565ff59e0f
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra, high]

## Hallazgos

- [Severidad: Alta] `RecetasViewModel.kt:654` — **BLOQUEANTE.** Sustituir `pullOnce()` por `pushThenPull()` impide actualizar las listas a los usuarios `MEMBER`. El push se ejecuta incluso sin pendientes (`Repositories.kt:685-686`) y `SyncService.java:254` exige permisos de edición antes de procesar el lote. El 403 impide llegar al pull y `runCatching` silencia el error. El worker también reintenta esta operación. Un miembro puede quedarse indefinidamente sin recibir listas ni productos. — Omitir el push cuando no haya cambios y permitir el pull protegido a miembros de solo lectura. Añadir una regresión con `MEMBER`, cola vacía y cambios remotos.

- [Severidad: Alta] `Repositories.kt:690-703` — **BLOQUEANTE.** El pull protegido posterior a un 400 puede adelantar el cursor sobre cambios necesarios para resolver un 409 posterior. Es reproducible conceptualmente con un producto nuevo de una lista A borrada remotamente y un producto editado con versión obsoleta de otra lista B, procesados en ese orden. El primero provoca 400, el pull descubre el borrado de A, protege el producto de B y avanza el cursor (`517-531`). El siguiente push recibe 409 por B, pero el pull incremental ya no recupera su versión remota. — El lote completo puede quedar bloqueado indefinidamente. Además, la rama 409 devuelve éxito al worker aunque el conflicto persista. Conservar el cursor anterior durante la recuperación de 400 o recuperar explícitamente las filas conflictivas mediante una reconciliación independiente del cursor. Probar dos ciclos consecutivos y verificar que desaparece el pendiente conflictivo.

- [Severidad: Alta] `Repositories.kt:804-818` — **BLOQUEANTE.** `settleItemsOfDeletedList` marca como borrados y sincronizados los productos antes de que el servidor confirme el borrado offline de su lista. Si el servidor rechaza ese borrado por conflicto, el pull incremental puede recuperar la lista y solamente los productos modificados desde el cursor. Los demás permanecen ocultos localmente con versión positiva y `deleted = true`. — Una lista recuperada puede reaparecer incompleta indefinidamente, aunque los productos sigan existiendo en el servidor. Conservar los productos hasta confirmar el borrado del padre, excluir ambas colas de productos de listas borradas y reconciliar los hijos cuando se rechace el borrado. Añadir una prueba con dos productos, uno intacto y otro modificado remotamente.

- [Severidad: Alta] `Repositories.kt:590-593,716-717` — **BLOQUEANTE.** El worker captura los pendientes y posteriormente aplica los ACK mediante `upsertAll` incondicional. La interfaz puede modificar o eliminar esas mismas filas mientras la petición está en vuelo. Por ejemplo, una lista con versión cero se envía, el usuario la renombra localmente y el ACK restaura el nombre anterior. Si la elimina, el ACK puede recrearla. El refresco manual introduce además otro ejecutor de `pushThenPull()` sin exclusión mutua. — Pérdida silenciosa de cambios y reaparición de filas eliminadas. Serializar las sincronizaciones por sesión y familia, y aplicar los ACK de forma condicional respecto a la instantánea enviada, conservando las modificaciones posteriores y su nueva versión base. Cubrir la carrera con una respuesta HTTP suspendida de forma controlada.

- [Severidad: Alta] `Repositories.kt:656-663` — **BLOQUEANTE.** El renombrado offline sin `baseSyncVersion` puede resucitar una lista eliminada por otro miembro. `SyncService.java:665-698` admite la actualización de la entidad existente y `ShoppingListEntity.java:137-145` establece `deleted = false`. También se reenvían las fechas, la nota y el estado de finalización antiguos. — Una modificación de nombre puede deshacer un borrado remoto y sobrescribir otros campos. Conservar la versión base para listas existentes y reservar `null` para altas. Si se desea mantener la última escritura del nombre, reconciliar primero el estado remoto y aplicar únicamente el nombre sobre una lista todavía activa.

- [Severidad: Alta] `ShoppingListView.java:187-197` — **BLOQUEANTE.** Una carga de detalle iniciada en la familia A puede terminar después de cambiar a B o cerrar sesión. El callback de `Platform.runLater` abre el diálogo con los productos de A sin comprobar la sesión vigente. `MainWindow.java:418-425` reconstruye las vistas, pero no cancela ese callback. La creación de listas (`ShoppingListView.java:139-144`) tiene el mismo problema. — Puede mostrarse información de la familia anterior después del cambio de contexto. Capturar usuario, familia y generación de sesión al iniciar cada operación y comprobarlos antes de aplicar sus resultados, abrir diálogos o presentar exportaciones. Probar el cambio de familia con una respuesta retrasada.

- [Severidad: Media] `ShoppingListRepository.java:99-107,153-165` — Los métodos `synchronized` protegen las operaciones individuales sobre las colecciones, pero `rememberItems` y `rememberItem` aceptan respuestas antiguas después de `clearCache()`. Además, las escrituras HTTP modifican `SimpleCache` desde hilos virtuales, incumpliendo el contrato de ejecución en el hilo FX declarado en `SimpleCache.java`. El filtro de `historyItems()` por listas vivas mitiga la exposición directa de productos huérfanos. — Puede reaparecer estado obsoleto y quedar incorrectamente marcada una lista como cargada. Utilizar colecciones privadas ordinarias bajo el mismo bloqueo o concentrar las mutaciones de `SimpleCache` en FX, comprobando siempre la generación de sesión antes de incorporarlas.

- [Severidad: Media] `Repositories.kt:106-112` y `ShoppingListRepository.java:200-206` — **BLOQUEANTE para la cola offline.** El límite exclusivo de 10.000.000 admite cantidades como `9999999.9999`, cuyo redondeo a tres decimales excede `DECIMAL(10,3)` (`V6__create_shopping_schema.sql:23`). — Una cantidad aceptada localmente puede impedir la persistencia del lote completo. Validar mediante representación decimal exacta, rechazando más de tres decimales o normalizando antes de comprobar el máximo `9999999.999`. Añadir pruebas de frontera en ambas plataformas.

- [Severidad: Media] `Repositories.kt:897-913` — `checkItem` intenta actualizar por HTTP incluso un producto con `syncVersion == 0`. Si vuelve la conectividad antes de que el worker suba el producto, el servidor todavía desconoce su identificador y puede responder 404. — No se conserva el cambio de marcado de un producto local. Aplicar el mismo tratamiento que en `updateItem`: modificar directamente en Room cuando la versión sea cero.

- [Severidad: Media] `Repositories.kt:799-802,889-893` — Tras un DELETE HTTP correcto se copia la versión local anterior. Si la fila estaba pendiente de edición con versión negativa, queda pendiente de borrado pese a que el servidor ya la eliminó. — El siguiente push puede provocar un 409 innecesario que afecte al lote completo. Resolver explícitamente el estado pendiente tras confirmar el DELETE y reconciliar la versión remota.

- [Severidad: Media] `RecetasViewModel.kt:796-813` y `RecetasApp.kt:809-816,859-865` — La interfaz descarta los resultados `false` de las validaciones, cierra el editor antes de conocer el resultado y anuncia que un producto se ha quitado antes de confirmar la operación. `parseQuantity` también convierte entradas inválidas en ausencia de cantidad. — El usuario puede creer que guardó un cambio rechazado o ejecutar «Deshacer» sobre un producto que nunca se eliminó. Propagar un resultado explícito, mantener el editor ante errores y ofrecer deshacer únicamente después de confirmar el borrado.

- [Severidad: Media] `ShoppingListRepository.java:53-61` — Escritorio solicita únicamente la primera página de 100 productos y marca la lista como cargada. El servidor utiliza paginación real (`ShoppingListService.java:178-181`). — Las listas superiores a 100 productos quedan incompletas en el detalle, las sugerencias y la exportación. Recorrer las páginas hasta terminar antes de marcar la carga como completa.

## Decisiones del implementador

1. **Renombrado sin versión base y borrado con versión base.** No apruebo el renombrado incondicional. El incremento de versión por cambios en productos justifica evitar conflictos innecesarios, pero el contrato actual también permite restaurar listas borradas. Mantener la versión base del borrado es correcto, condicionado a recuperar íntegramente la lista y sus productos cuando exista conflicto.

2. **Liquidación local de productos y ausencia del filtro `sl.deleted = 0`.** No apruebo la implementación actual. `abs(syncVersion)` conserva la versión base anterior y no representa una confirmación del servidor. Además, marcar la lista y liquidar sus productos son operaciones separadas, intercalables con el worker. Recomiendo excluir las listas borradas en `findPendingDelete` igual que en `findPendingUpsert`, conservar los hijos hasta recibir confirmación y realizar las transiciones locales relacionadas en una transacción Room.

3. **Secuencia 400 → 409.** El riesgo general es real y de gravedad alta. El ejemplo concreto del borrado de lista obsoleto requiere una precisión importante. Si el 400 procede de un producto de una lista eliminada, el servidor procesa primero los borrados de listas (`SyncService.java:285-292`). Un borrado ya obsoleto produciría antes el 409. La secuencia sí puede darse con un 400 anterior a las listas, con un conflicto de producto posterior al producto que provoca el 400 o con cambios concurrentes. El avance del cursor sobre filas protegidas sigue siendo incorrecto para esa recuperación.

4. **Guardar únicamente ante `IOException`.** Es correcto distinguir un fallo de transporte de un rechazo HTTP explícito. No obstante, un timeout después de que el servidor haya confirmado internamente un POST deja un resultado incierto. Generar después otro UUID local (`Repositories.kt:762,833`) puede duplicar la creación. Para garantizar idempotencia, generar el identificador antes del envío y reutilizarlo mediante el mecanismo de push existente. Los productos todavía locales deben gestionarse sin HTTP hasta sincronizarse.

## Validado

- Revisión estática de solo lectura en `feat/lista-compra-manual`, con HEAD `fb0f7ad71714461b986ccf26f2a997a23a27df8b`.
- Comprobados el rango solicitado, el registro, el relevo, la especificación, el plan y las diferencias posteriores al commit validado. HEAD añade evidencia, registro y actualización de `HANDOFF.md`.
- SHA-256 recalculado sobre los bytes del JSON mediante Node 24.24.0. Coincide con la huella solicitada. El JSON contiene el commit y la base esperados, con código de salida cero para Android y escritorio.
- Consultadas las tres colas con `--pending`. La revisión de Codex y la de Google Antigravity figuran pendientes en el registro examinado.
- Contrastados los filtros familiares de Room, la convención de versiones, los DTO, las operaciones de compra, el orden transaccional del push, la recuperación incremental, los permisos del servidor y el comportamiento del worker.
- Revisados los accesos a la caché de escritorio, el cambio de familia, los callbacks de JavaFX y la aplicación del pull en FX. `SyncRepository.java:80-88` sí comprueba la familia antes de aplicar el resultado.
- Comprobados los límites de nombre, unidad y nota, la generación de UUID mediante `UUID.randomUUID()` y el esquema decimal.
- Revisadas las pruebas de repositorio offline, sincronización, HTTP, sugerencias y actualización desde sync. Cubren operaciones individuales y algunos rechazos, pero no acreditan las secuencias concurrentes y de recuperación descritas.
- `git diff --check` sin incidencias observadas. No se identificaron nuevas llamadas explícitas de logging de datos familiares en las líneas de producción añadidas.

## No ejecutado

- No se ejecutaron builds, suites de Android o escritorio, pruebas de backend, emulador, JavaFX interactivo ni PostgreSQL. Los recuentos de pruebas comunicados por el implementador no se verificaron independientemente. El JSON acredita los códigos de salida.
- Los escenarios de carrera y recuperación se deducen del código. No se reprodujeron dinámicamente.
- No se ejecutaron `fetch`, `pull`, `--authorship` ni `--gate`. La restricción de solo lectura excluye las escrituras de Git y el validador histórico puede crear almacenamiento temporal para `merge-tree`.
- No se ejecutaron Semgrep, TruffleHog ni un comprobador automatizado de cumplimiento OWASP. No se emite un PASS de seguridad.
- El host no confirmó la variante exacta del modelo ni el esfuerzo efectivo. No puedo acreditar que la ejecución corresponda a `gpt-6.3-astra, high`.
- No se modificaron, prepararon ni commitearon archivos. La revisión de Google Antigravity permanece pendiente según el registro consultado.

**Cierre de ronda 1:** integración bloqueada hasta corregir los hallazgos bloqueantes, renovar la evidencia y realizar una nueva revisión independiente.

---
Canal: plugin de Codex de Claude Code (`codex-companion.mjs task` sin `--write`, con `--model gpt-6.3-astra --effort high`), lanzado por Claude Code desde PowerShell porque el subagente del plugin no pudo usar Bash en esta sesión. Texto literal del informe; lo commitea Claude Code en nombre de Codex.
