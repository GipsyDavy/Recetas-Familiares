Commit: 9a4be4f8709d2e05e6e7ed7e64a9868d6f02a465
Evidencia-SHA256: ee92b6232a2d1c220d928a72e2eb69574699ea4a464a829bb6b103f64b49ba5c
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-subida-al-reconectar`  
**Ronda:** 2  
**Ámbito:** Android, corrección y sincronización.  
**Restricción:** solo lectura.

El host no permite confirmar el identificador efectivo del modelo ni el esfuerzo. No puedo certificar el cumplimiento del mínimo H.

## 1. Resumen ejecutivo

La segunda ronda mejora sustancialmente la implementación. Quedan corregidas la recaptura de familia después del 409, la espera heredada por una nueva transición a pendientes, el cambio directo entre familias y el ocultamiento ordinario del 403.

Sin embargo, encuentro **dos problemas de severidad alta que impiden aprobar**.

- Una edición nueva puede quedarse sin trabajo inmediato después de agotarse los reintentos, aunque posteriormente vuelva la red.
- La cancelación introducida por `REPLACE` puede provocar la pérdida de una edición posterior sobre una fila que ya tenía versión base. La recuperación de respuestas perdidas existente no cubre completamente ese escenario.

También permanece una limitación de continuidad de identidad en la capa HTTP y existe una discrepancia entre la política declarada y el tratamiento periódico de 401 y 403.

Los escenarios concurrentes descritos en el informe proceden de revisión estática. No los presento como reproducciones ejecutadas.

## 2. Estado de R1 a R7

Las rutas de producción se expresan respecto de `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`. Las pruebas utilizan el directorio equivalente de `src/test/java/`.

| ID | Severidad original | Estado | Evidencia |
|---|---|---|---|
| R1 | Alta | **PARCIAL** | `data/repository/Repositories.kt:821-825,896-899,1003-1007,1015-1017`. Los dos intentos reciben la misma familia y persona. Se comprueba el usuario antes del envío. Permanece la ventana entre esa comprobación y la selección efectiva del token HTTP. |
| R2 | Alta | **CERRADO** | `sync/SyncWorker.kt:46-54,74,106`. Una nueva transición a pendientes sustituye el trabajo que espera. `PendingUploadQueueTest.kt:89-98,169-182` comprueba la sustitución de una espera real superior a cuatro horas. La nueva limitación al agotar reintentos se registra como R8. |
| R3 | Media | **CERRADO** | `ui/RecetasViewModel.kt:704-713`. `distinctUntilChanged()` opera sobre la pareja familia y pendiente. `PendingUploadQueueTest.kt:144-156` cubre el cambio directo entre dos familias con pendientes. |
| R4 | Media | **CERRADO** | `sync/SyncWorker.kt:74,88-92,106`. Cada trabajo inmediato tiene una condición de salida. `SyncWorkerRunnerTest.kt:51-59` comprueba el límite con 400, 503 e `IOException`. Una fila inválida todavía puede bloquear el lote en ejecuciones posteriores. |
| R5 | Media | **CERRADO** | `data/repository/Repositories.kt:1020-1036`. Una excepción ordinaria de la descarga se incorpora como excepción suprimida y se conserva el rechazo original. `SyncRepositoryRoomTest.kt:148-156` comprueba 403 seguido de `IOException`. Se mantienen las excepciones explícitas de cancelación y descarga incompleta. |
| R6 | Media | **ABIERTO** | `ui/RecetasViewModel.kt:700-714`, `sync/SyncWorker.kt:46-55`. La escritura en Room y la persistencia del trabajo continúan siendo independientes. Está documentado en `CONTINUAR.md:7431-7433`. Lo considero un límite declarado y no lo utilizo como motivo adicional de rechazo. |
| R7 | Baja | **PARCIAL** | `SyncRepositoryRoomTest.kt:95-174,202-245`, `PendingUploadQueueTest.kt:53-167`. Mejora la cobertura de ACK, cursor, versiones, entidades, edición concurrente y cola real. Permanecen huecos concretos en las pruebas de edición concurrente, cancelación y agotamiento del presupuesto de reintentos. |

### R1. Continuidad de familia y persona

La corrección principal de R1 es válida.

Antes, el segundo intento volvía a obtener la identidad activa. Ahora recibe explícitamente la identidad capturada por `pushThenPull()`.

```kotlin
if (sameSession) pushThenPullLocked(familyId, ownerUserId, afterConflict = true)
```

Además, la comprobación de `Repositories.kt:1004` impide enviar el lote cuando el usuario cambia durante su preparación en Room.

He comprobado los siguientes comportamientos.

| Momento del cambio | Resultado |
|---|---|
| Cambio de familia durante el primer envío | La recuperación utiliza la familia original. |
| Cambio de familia antes de comprobar `sameSession` | Se omite la segunda subida. |
| Cambio de familia después de comprobar `sameSession` | La segunda subida conserva la familia original. |
| Cambio de persona durante la lectura del lote | La comprobación previa al envío lo detiene. |
| Cambio de persona antes de aplicar la respuesta | El guard de `Repositories.kt:1040` evita aplicar los ACK si detecta el cambio. |
| Cambio de persona después del control previo y antes de seleccionar las credenciales HTTP | No queda garantizada la continuidad de identidad. |

La parte pendiente se detalla en R10.

### R2. Sustitución de una espera anterior

El caso concreto de la primera ronda queda corregido.

La prueba prepara un trabajo real de WorkManager con una espera de cinco horas, comprueba su situación y verifica que una nueva transición a pendientes genera otro identificador con una planificación próxima.

La prueba también verifica que, ante un trabajo observado en `RUNNING`, se añade otro en estado `BLOCKED` y no se cancela el primero.

La selección de política sigue dependiendo de una lectura previa del estado. Esa diferencia es importante para R9.

### R4 y R5. Rechazos permanentes

El límite actual admite una ejecución inicial y cinco reintentos.

Con la espera exponencial predeterminada de WorkManager, los intervalos nominales son los siguientes.

| Reintento | Espera nominal |
|---|---:|
| 1 | 30 segundos |
| 2 | 1 minuto |
| 3 | 2 minutos |
| 4 | 4 minutos |
| 5 | 8 minutos |
| **Acumulado** | **15 minutos y 30 segundos** |

El cálculo coincide aproximadamente con la documentación del cambio. Android no garantiza tiempos exactos de ejecución. La [documentación oficial de WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work#retries_backoff) especifica que estas esperas son inexactas.

El tratamiento actualizado de un 403 seguido de un error ordinario de descarga conserva correctamente el 403.

Quedan dos excepciones relevantes.

- `IncompletePullException` continúa provocando reintentos, incluso si la subida fue rechazada con 403.
- El ejecutor periódico trata los errores HTTP de forma distinta al inmediato, como se explica en R11.

## 3. Hallazgos nuevos y riesgos residuales

### R8 — Alta — Una edición nueva puede quedarse sin trabajo inmediato al agotarse los reintentos

**Archivos afectados**

- `sync/SyncWorker.kt:74,80-92,106`
- `ui/RecetasViewModel.kt:700-713`
- `data/local/Daos.kt:343-354`
- `data/repository/Repositories.kt:611-629,1378-1391`

**Origen:** regresión introducida por el límite de reintentos de la ronda 2, en combinación con el observador booleano incorporado en la primera ronda.

El observador distingue estos dos estados para cada familia.

```text
Sin pendientes → Con pendientes
Con pendientes → Sin pendientes
```

No distingue entre una modificación pendiente y dos modificaciones pendientes.

Mientras el trabajo conserva reintentos, esta simplificación tiene una vía de recuperación. El problema aparece cuando se devuelve `success()` con filas todavía pendientes.

#### Escenario concreto

1. La familia A guarda una modificación sin conexión.
2. Room emite `(A, true)` y se programa `sync-pending`.
3. Android considera que hay conectividad, pero el servidor permanece inaccesible.
4. El trabajo inicial y sus cinco reintentos fallan.
5. `retryOrLeave(5)` devuelve `Result.success()`.
6. Room sigue conteniendo la modificación pendiente.
7. La persona guarda una nota nueva sin red.
8. `FamilyNoteRepository.create()` la conserva con `syncVersion = 0`.
9. La consulta de pendientes continúa devolviendo `(A, true)`.
10. `distinctUntilChanged()` descarta la emisión.
11. Vuelve la conexión y el servidor funciona.

En ese momento puede no existir ningún trabajo inmediato programado.

La nota queda para el periódico, una actualización manual, la reapertura de la aplicación o una transición posterior del observador.

La situación también puede producirse si la nueva edición llega durante el último intento y el resultado final sigue siendo `hasPending() == true`.

#### Por qué contradice el límite documentado

`CONTINUAR.md:7427-7429` indica que, si ya quedaba algo pendiente, lo nuevo se sube junto con ello en el siguiente reintento, a ocho minutos como máximo.

Después de agotar el presupuesto no existe necesariamente un siguiente reintento inmediato.

Esta diferencia es independiente de las imprecisiones temporales normales de Android.

#### Evidencia adicional

`SyncWorkerRunnerTest.kt:58` exige expresamente este resultado.

```kotlin
assertEquals(
    Result.success(),
    SyncWorkerRunner.runPending(5, { true }) { }
)
```

La condición terminal está probada. Falta comprobar qué ocurre cuando se guarda algo posteriormente sin que el indicador de pendientes haya vuelto a `false`.

Las altas de despensa y notas son especialmente representativas porque sus caminos de escritura, en `RecetasViewModel.kt:982-992,1015-1021`, no invocan la sincronización explícita que sí utiliza la compra.

#### Propuesta mínima

Reactivar la programación cuando se confirme una escritura local pendiente nueva y no exista trabajo inmediato capaz de recogerla.

Conservar la agrupación de modificaciones para evitar reiniciar continuamente la espera.

Es importante distinguir una edición nueva de una invalidación provocada por el propio proceso de sincronización. Eliminar sin más `distinctUntilChanged()` podría reintroducir los reintentos indefinidos de R4.

Añadir como mínimo dos regresiones.

- Agotar los cinco reintentos, conservar una fila pendiente, guardar otra y comprobar que existe trabajo inmediato nuevo.
- Guardar una modificación durante el último intento y comprobar que no queda relegada al periódico.

**Este hallazgo requiere corrección antes de aprobar.**

---

### R9 — Alta — `REPLACE` puede cancelar una subida cuya respuesta perdida provoca la pérdida de una edición posterior

**Archivos afectados**

- `sync/SyncWorker.kt:46-54`
- `data/repository/Repositories.kt:163-185,206-225`
- `data/repository/Repositories.kt:749-757,1006-1018,1039-1046`
- `data/repository/Repositories.kt:1209-1218,1273-1297`

**Origen:** la posibilidad de cancelar por sustitución se introduce en la ronda 2. La limitación de recuperación de modificaciones con versión base es anterior.

La decisión de sustitución se toma a partir de una instantánea.

```kotlin
val queue = workManager.getWorkInfosForUniqueWorkFlow(PENDING_QUEUE).first()
val running = queue.any { it.state == WorkInfo.State.RUNNING }
```

Posteriormente se solicita la operación de encolado.

```kotlin
if (running) ExistingWorkPolicy.APPEND_OR_REPLACE
else ExistingWorkPolicy.REPLACE
```

Ambas operaciones no constituyen una única transacción.

La [documentación de `ExistingWorkPolicy.REPLACE`](https://developer.android.com/reference/androidx/work/ExistingWorkPolicy) confirma que esta política cancela y elimina el trabajo anterior sin terminar. [`CoroutineWorker`](https://developer.android.com/develop/background-work/background-tasks/persistent/threading/coroutineworker) propaga la cancelación a la corrutina.

Por tanto, el trabajo puede empezar después de la consulta y ser cancelado por la sustitución.

#### Comprobación de la equivalencia con una respuesta perdida

La equivalencia es válida en cuanto al estado que observa el cliente si el servidor ya confirmó la operación y el ACK no llegó a persistirse.

La afirmación de que esa situación ya queda completamente resuelta por el código existente requiere una distinción.

| Situación | Tratamiento existente |
|---|---|
| Alta sin versión base cuya respuesta se perdió | Existe lógica para recuperar la versión del servidor y conservar modificaciones locales posteriores. |
| Modificación con ACK recibido y edición concurrente | `reconcileAcks()` puede conservar la nueva edición sobre la versión confirmada. |
| Modificación con versión base, ACK perdido y edición posterior | La recuperación de un 409 puede sobrescribir la edición posterior. |

El tercer escenario impide considerar inocua la cancelación.

#### Escenario concreto

Se parte de una lista ya sincronizada con versión `1`.

1. La persona cambia su nombre a `Compra semanal`. Room conserva `syncVersion = -1`.
2. El trabajo anterior aparece en estado `ENQUEUED` cuando se consulta la cola.
3. Antes de que se aplique `REPLACE`, el trabajo comienza y envía la modificación con `baseSyncVersion = 1`.
4. El servidor acepta el cambio y deja la lista en versión `2`.
5. `REPLACE` cancela el trabajo antes de que su ACK quede aplicado en Room.
6. La persona vuelve a modificar la lista y la llama `Compra del viernes`.
7. Room conserva la versión pendiente `-1`, porque todavía desconoce la confirmación de la versión `2`.
8. El siguiente envío utiliza la base `1`.
9. El servidor devuelve 409 por la versión desactualizada.
10. La recuperación descarga la versión `2`, cuyo nombre es `Compra semanal`.

En `mergePulled()`, el estado resultante es:

```text
base = 1
remote.syncVersion = 2
recovering = true
```

Se selecciona esta rama de `Repositories.kt:179`.

```kotlin
recovering -> remote
```

La versión remota sustituye a `Compra del viernes`.

La segunda subida reconstruye el lote desde Room. Esa edición ya no está pendiente y no se vuelve a enviar.

**La última modificación local puede perderse sin que otro miembro haya cambiado la lista.**

El mismo razonamiento se aplica a otras entidades con versión base y recuperación equivalente.

#### Diferencia respecto al comportamiento anterior

La pérdida de una respuesta HTTP ya podía ocurrir por problemas de red. La estrategia de resolución del conflicto también era anterior.

La ronda 2 añade una causa de cancelación controlada por la propia aplicación. La propuesta de aceptar esa ventana porque las respuestas perdidas ya están tratadas no queda justificada para modificaciones con versión base.

No he demostrado una duplicación nueva de filas por este camino.

#### Cobertura existente

- `SyncRepositoryTest.kt:595-609` cubre una lista **nueva**, sin versión base, cuyo ACK se perdió.
- `SyncRepositoryTest.kt:571-590` confirma que una fila con versión base distinta de la remota se sustituye durante la recuperación.
- `PendingUploadQueueTest.kt:101-118` comprueba que un trabajo que **ya figuraba en ejecución** conserva su ejecución.

Ninguna de estas pruebas reproduce la transición de espera a ejecución entre la consulta y la aplicación de `REPLACE`, seguida de una modificación posterior sobre una fila versionada.

#### Propuesta mínima

Evitar que la renovación de la espera pueda cancelar una operación que ya haya comenzado a enviar datos.

Una alternativa que merece evaluarse es separar la programación de la ejecución efectiva, de modo que únicamente pueda sustituirse la espera y la subida permanezca serializada y protegida.

Si se conserva `REPLACE`, debe demostrarse que existe una protección efectiva de la ejecución y que la recuperación conserva la edición posterior en el escenario descrito.

Añadir una regresión determinista con versión base positiva, confirmación remota, pérdida del ACK, nueva edición y 409.

**Este hallazgo requiere corrección antes de aprobar.**

---

### R10 — Alta — La identidad capturada todavía no queda vinculada a la petición HTTP

**Archivos afectados**

- `data/repository/Repositories.kt:1003-1007,1039-1040`
- `data/remote/AuthInterceptor.kt:15-24`
- `data/remote/TokenRefreshAuthenticator.kt:43-51`
- `core/SessionStore.kt:42-59`
- `core/AppContainer.kt:51-56`

**Origen:** riesgo anterior que permanece parcialmente abierto en R1. La nueva segunda subida también atraviesa este camino.

La comprobación previa al envío es correcta, pero no vincula las credenciales de la petición a la persona para la que se preparó el lote.

`AuthInterceptor` obtiene el token vigente cuando intercepta la petición.

```kotlin
val token = sessionStore.accessToken
```

El autenticador también puede repetir una petición utilizando el token vigente cuando difiere del utilizado originalmente.

#### Escenario concreto

1. Se prepara el lote para la persona A.
2. La comprobación de `Repositories.kt:1004` devuelve una identidad coincidente.
3. La sesión cambia antes de que la petición obtenga sus credenciales o mientras se procesa una respuesta 401.
4. La petición puede utilizar las credenciales vigentes de la persona B.

La comprobación posterior de identidad puede impedir que se apliquen los ACK de A. No impide por sí misma que la petición haya salido con otra identidad.

Si ambas personas pertenecen a la misma familia y tienen permiso de escritura, el control de pertenencia del servidor tampoco garantiza que la modificación quede atribuida a la persona prevista.

**No he demostrado una filtración efectiva entre familias ni la aceptación de una operación sin autorización por el servidor.**

#### Propuesta mínima

Vincular las peticiones de sincronización a la sesión que originó la operación y verificar esa continuidad al seleccionar las credenciales y al repetir una petición autenticada.

La renovación legítima de credenciales de una misma sesión debe seguir funcionando.

Añadir una prueba que cambie de persona después de preparar el lote y antes de aplicar las credenciales, además de otra durante la repetición de una petición.

Esta corrección puede exigir ampliar el ámbito registrado, porque los interceptores no pertenecen a los `owned_paths` actuales. No atribuyo esas clases preexistentes a la ronda 2.

---

### R11 — Media — El trabajo periódico continúa reintentando 401 y 403

**Archivos afectados**

- `sync/SyncWorker.kt:26-31`
- `sync/SyncWorker.kt:88-103`
- `sync/SyncWorkerRunnerTest.kt:37-66`
- `CONTINUAR.md:7430-7432`

**Origen:** comportamiento anterior del periódico, parcialmente modificado en esta ronda. Existe una discrepancia con la política declarada.

El ejecutor inmediato distingue los errores de autorización.

```kotlin
if (e.code() == 401 || e.code() == 403)
    Result.success()
else
    retryOrLeave(attempt)
```

El ejecutor periódico utiliza este tratamiento.

```kotlin
catch (_: Exception) {
    retryOrLeave(attempt)
}
```

Por tanto, los resultados efectivos son los siguientes.

| Error | Inmediato, intento 0 | Periódico, intento 0 |
|---|---|---|
| `IOException` | `retry()` | `retry()` |
| 400 | `retry()` | `retry()` |
| 401 | `success()` | `retry()` |
| 403 | `success()` | `retry()` |
| 503 | `retry()` | `retry()` |

#### Escenario concreto

Un miembro sin permiso de escritura conserva cambios locales que el servidor rechaza con 403.

El trabajo inmediato termina. Cuando se ejecuta el periódico, este puede realizar cinco reintentos adicionales si persisten los pendientes y el rechazo.

Los costes incluyen nuevas peticiones de subida y descargas de recuperación sin que hayan cambiado los permisos.

#### Propuesta mínima

Unificar la clasificación de errores HTTP de ambos ejecutores, conservando el tratamiento de `CancellationException`.

Si el comportamiento diferente del periódico es intencionado, documentarlo explícitamente y añadir pruebas que lo fijen.

La prueba actual del periódico únicamente comprueba el límite ante `IOException`.

---

### R12 — Media — La prueba de edición concurrente puede pasar aunque Room termine con el valor anterior

**Archivo afectado**

- `data/repository/SyncRepositoryRoomTest.kt:158-174,336-343`

**Origen:** prueba nueva de esta ronda.

La prueba realiza una modificación real en Room mientras se prepara la primera respuesta. Es una mejora respecto a los booleanos simulados de la primera ronda.

El escenario utiliza dos cantidades.

```text
Primera subida: 5.0
Edición concurrente: 7.0
Segunda subida: 7.0
```

Sin embargo, el auxiliar `uploaded()` devuelve siempre la cantidad `5.0`.

```kotlin
StockItemDto("s-1", FAMILY_ID, "Leche", 5.0, ...)
```

La segunda respuesta cambia la versión y conserva la cantidad anterior.

Cuando llega ese segundo ACK, `reconcileAcks()` encuentra que la fila actual coincide con la enviada y aplica el ACK.

La prueba termina comprobando:

```kotlin
assertEquals(listOf(5.0, 7.0), pushes.map {
    it.stockItems.orEmpty().single().quantity
})
assertEquals(false, repository.hasPending())
```

Ambas condiciones pueden cumplirse aunque la cantidad final almacenada sea `5.0`.

#### Impacto

La prueba demuestra que la segunda petición lleva `7.0`. No demuestra que la modificación se conserve después de procesar su respuesta.

No considero esto una pérdida demostrada en producción. La respuesta simulada del segundo envío es incoherente con la modificación que pretende confirmar.

#### Propuesta mínima

- Hacer que la segunda respuesta confirme `7.0`.
- Comprobar la cantidad final almacenada en Room.
- Comprobar la versión base del segundo envío y la versión positiva final.
- Ejecutar una sincronización adicional y verificar que no requiere una tercera subida.

También conviene que el auxiliar de respuesta devuelva únicamente los ACK correspondientes a las entidades realmente enviadas. Actualmente incluye producto y nota incluso cuando ya no forman parte del lote.

---

### R13 — Baja — La prueba de cola real no ejecuta el trabajador de producción

**Archivo afectado**

- `sync/PendingUploadQueueTest.kt:53-69,192-197,229-235`

**Origen:** cobertura nueva de esta ronda.

WorkManager y su almacenamiento son reales dentro de Robolectric. La fábrica de trabajadores sustituye cualquier clase solicitada por `PreviousUpload`.

```kotlin
override fun createWorker(
    appContext: Context,
    workerClassName: String,
    params: WorkerParameters
): ListenableWorker =
    PreviousUpload(appContext, params)
```

Esto permite comprobar correctamente la planificación y las dependencias, pero deja sin ejecutar el camino real de `SyncWorker.doWork()`.

| Propiedad | Cobertura |
|---|---|
| Restricción `CONNECTED` | Sí |
| Sustitución de trabajo esperando | Sí |
| Dependencia detrás de un trabajo en ejecución | Sí |
| Cambio directo de familia | Sí |
| Cancelación de un trabajo pendiente al cerrar sesión | Sí |
| Comportamiento real de `ONLY_PENDING` en `doWork()` | No |
| Recepción efectiva de `runAttemptCount` por el trabajador de producción | No |
| Cancelación durante una operación de sincronización real | No |
| Arranque real de la subida al recuperar la red | No en esta suite |
| Nueva edición tras agotar los reintentos | No |

Además, `assertStartsSoon()` comprueba únicamente que la espera calculada sea inferior o igual a diez segundos. Una espera inicial accidentalmente eliminada también cumpliría esa condición.

#### Propuesta mínima

Mantener estas pruebas de política de cola y añadir una prueba integrada del trabajador de producción con dependencias controladas.

Para la espera inicial, comprobar un intervalo razonable o directamente el valor configurado cuando resulte accesible de forma estable.

## 4. Otros aspectos revisados

### 4.1. Recuperación del 409

`data/repository/Repositories.kt:749-757,896-899,984-989,1011-1018`

La segunda subida reconstruye el lote desde Room, conserva los identificadores y utiliza la familia capturada inicialmente.

El control `afterConflict` limita la repetición a un segundo intento.

La prueba positiva de `SyncRepositoryRoomTest.kt:95-116` ahora comprueba:

- Dos peticiones de subida.
- La versión base y cantidad de despensa.
- El contenido de la nota.
- La exclusión del producto que ganó el servidor.
- La ausencia final de pendientes.
- El contenido final de despensa y compra.
- El avance del cursor hasta `T2`.

La deficiencia principal de la prueba positiva de la primera ronda queda corregida.

Cuando el segundo intento recibe otro 409, no existe una tercera llamada recursiva. El trabajo inmediato puede volver a intentarlo mientras conserve presupuesto.

No he encontrado un avance nuevo e indebido del cursor provocado directamente por ese segundo rechazo.

### 4.2. Coincidencia entre la consulta de pendientes y el lote

`data/local/Daos.kt:343-354`  
`data/repository/Repositories.kt:877-889`

La consulta de pendientes no ha cambiado desde `696ec8b`.

He comprobado que permanecen alineadas las categorías de recetas, despensa, favoritos, notas, listas y productos. Los productos de listas borradas siguen excluidos.

La ronda anterior documentó 160 casos SQL ejecutados sin discrepancias. En esta ronda he comprobado que las consultas relevantes permanecen sin cambios. **No he vuelto a ejecutar esos 160 casos.**

Las ampliaciones de `SyncRepositoryRoomTest.kt:202-245` aportan cobertura adicional sobre recetas, despensa, favoritos y el marcador heredado de la versión anterior.

### 4.3. Coincidencia con «Actualizar» y el periódico

`data/repository/Repositories.kt:690-697,821-825`  
`core/AppContainer.kt:80-84`

La instancia compartida conserva el mutex durante ambos intentos y la recuperación intermedia.

No he encontrado un interbloqueo recursivo nuevo ni una doble subida simultánea por adquirir dos veces ese mutex.

`hasPending()` queda fuera del mutex. Puede observar un estado que cambie antes de entrar en la sincronización. En el caso ordinario, esto permite una descarga redundante o una reevaluación de la familia vigente.

La serialización de las llamadas al repositorio no elimina la ventana de sustitución de WorkManager descrita en R9.

### 4.4. Cierre de sesión, invalidación y cambio de servidor

`ui/RecetasViewModel.kt:226-251,348-383,700-714`  
`core/SessionStore.kt:112-122`

La familia nula produce una solicitud de cancelación de la cola inmediata.

El observador único evita que una recreación de pantalla reinicie innecesariamente la espera mientras se conserva el mismo `ViewModel`.

La prueba de cierre de sesión verifica que desaparece el trabajo pendiente. No prueba la cancelación de una petición HTTP que ya está en ejecución.

La eliminación de modificaciones locales no sincronizadas durante el vaciado de cachés al cerrar sesión es anterior y está documentada en `RecetasViewModel.kt:241-245`. No la atribuyo a esta corrección.

### 4.5. Descarga incompleta después del 403

`data/repository/Repositories.kt:732-738,1026-1034`

El tratamiento de `IncompletePullException` es explícito y coincide con lo declarado en el encargo.

En esa situación, el trabajo puede repetir también la subida rechazada mientras intenta continuar la descarga.

El límite de cinco reintentos acota el coste por ejecución. No lo clasifico como un defecto independiente adicional, pero la afirmación de que nunca se insiste tras un 403 requiere esta excepción.

## 5. Riesgos anteriores y exclusiones

He respetado las exclusiones solicitadas.

- **H25:** carrera al retirar un favorito cuando cambia su identificador.
- **H27:** riesgo aceptado y pendiente en tarea independiente.
- **iOS:** fuera de ámbito.
- **Escritorio y documentación M:** excluidos del veredicto técnico.

No utilizo H25 ni H27 como motivos para solicitar cambios.

Distingo también los problemas anteriores de los introducidos por la tarea.

| Comportamiento | Clasificación |
|---|---|
| Respuesta HTTP perdida por un corte de red | Anterior |
| Resolución de conflictos versionados dando prioridad al servidor | Anterior |
| Cancelación adicional por `REPLACE` | Nuevo en ronda 2 |
| Selección del token vigente por el interceptor | Anterior |
| Segunda subida inmediata tras 409 | Nuevo en la tarea |
| Observación booleana de pendientes | Nuevo en la tarea |
| Finalización con pendientes después de cinco reintentos | Nuevo en ronda 2 |
| Pérdida de pendientes al vaciar cachés durante el cierre de sesión | Anterior |

No he identificado evidencia suficiente para atribuir al parche una duplicación nueva de altas ni una filtración efectiva entre familias.

## 6. Validación

### 6.1. Ejecutada directamente

| Comprobación | Resultado |
|---|---|
| Existencia y lectura del commit solicitado | Correcta |
| Comparación de `diff-tarea.patch` con el rango Android completo | Coincide tras normalizar saltos de línea y extremos |
| Comparación de `diff-ronda.patch` con el rango Android desde la primera ronda | Coincide tras la misma normalización |
| Alcance Android completo | 9 archivos, 617 inserciones y 17 eliminaciones |
| Alcance Android desde ronda 1 | 8 archivos, 457 inserciones y 90 eliminaciones |
| `git diff --check` del rango completo Android | Salida 0 |
| `git diff --check` del rango desde ronda 1 Android | Salida 0 |
| Comparación Android entre el commit revisado y `HEAD` local | Sin diferencias |
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia obtenida directamente de Git | Coincide |
| Correspondencia del commit base y validado con el registro | Correcta |
| Archivos Android modificados fuera de `owned_paths` | Ninguno |
| Consultas de pendientes de los tres agentes | Ejecutadas con Node 24.24.0 |
| Revisión de código de sincronización, observación, sesión y pruebas | Ejecutada |
| Consulta de documentación oficial de WorkManager | Ejecutada |

El `HEAD` local consultado es `0b89faed52f426817f4781a950a536af490634cf`. No contiene diferencias Android respecto al commit objeto de revisión.

### 6.2. Evidencia aportada por el implementador

He leído `log.txt`, `tests.txt`, `scan.txt` y `evidencia.json`.

La evidencia registra:

| Comprobación | Resultado aportado |
|---|---|
| `gradle testDebugUnitTest --rerun-tasks` | Salida 0 |
| Duración | 103.970 ms |
| Pruebas totales | 255 |
| Pruebas omitidas | 0 |
| Fallos | 0 |
| `SyncRepositoryRoomTest` | 15 pruebas |
| `PendingUploadQueueTest` | 7 pruebas |
| `SyncWorkerRunnerTest` | 7 pruebas |
| `ConcurrentEditSyncTest` | 22 pruebas |
| `SyncRepositoryTest` | 39 pruebas |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas, ninguna bloqueante |

La huella y el ámbito de la evidencia son coherentes con el commit revisado.

La documentación del producto recoge una reconexión manual con subida ocho segundos después de recuperar la red. No he repetido esa prueba ni he encontrado en la evidencia de esta ronda una reproducción manual específica de R8 o R9.

### 6.3. No ejecutada directamente

- Compilación Android y `assembleDebug`.
- Suite Gradle, Room y Robolectric.
- Pruebas instrumentadas, emulador o dispositivo físico.
- Migración real desde 1.4.1.
- Reproducción concurrente de la sustitución entre consulta y encolado.
- Reproducción de pérdida del ACK de una modificación versionada seguida de otra edición.
- Agotamiento temporal real de los cinco reintentos.
- Cambio de persona durante la selección efectiva de credenciales HTTP.
- Pruebas reales de cuenta `MEMBER`.
- Semgrep y TruffleHog.
- `--authorship`, cuyo recorrido del historial utiliza un directorio temporal incompatible con la restricción de solo lectura.
- `owasp-compliance-checker`, no disponible en esta sesión.

No declaro una certificación OWASP. He aplicado revisión estática de los controles de sesión, continuidad de identidad y tratamiento de errores pertinentes al alcance.

No he modificado archivos, creado commits, ejecutado subagentes ni consultado informes de otros revisores sobre esta tarea.

## 7. Condiciones para la siguiente ronda

Solicito como mínimo:

1. **R8.** Garantizar que una escritura nueva pueda recuperar la programación inmediata después de agotarse los reintentos, sin reintroducir ciclos indefinidos.
2. **R9.** Eliminar la posibilidad de cancelar una subida en ejecución por una decisión de sustitución basada en un estado anterior, o demostrar la conservación de la edición posterior cuando se pierde la confirmación de una fila versionada.
3. Incorporar regresiones deterministas de ambos escenarios.
4. **R10.** Resolver la continuidad efectiva de identidad o delimitar formalmente el riesgo anterior que queda fuera de las rutas asignadas.
5. **R11.** Corregir o justificar la política distinta de 401 y 403 del periódico.
6. **R12.** Corregir la respuesta simulada y comprobar el valor final persistido de la edición concurrente.
7. Aportar evidencia nueva vinculada al commit corregido.

**Revisiones pendientes según el registro consultado:** Codex y Google Antigravity, ronda 2. Este informe no modifica el registro.

**Cierre:** la corrección resuelve el caso ordinario de reconexión y gran parte de los hallazgos anteriores. La falta de reactivación después del último reintento y el riesgo de perder una modificación posterior a una cancelación impiden aprobar esta versión.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
