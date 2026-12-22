Commit: 696ec8b16811cca97b5bcf30601087973e52dc8e
Evidencia-SHA256: b6cb55ee15ed567771f2224dc2b6088753e5388dc07e48ef40dd89fd3fe97f63
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-subida-al-reconectar`  
**Ronda:** 1  
**Ámbito:** Android, corrección y sincronización.  
**Restricción:** solo lectura.

El host no me permite confirmar el identificador efectivo del modelo ni el esfuerzo. No puedo certificar el cumplimiento del mínimo H.

## 1. Resumen ejecutivo

La solución corrige el caso ordinario de reconexión y la repetición inmediata del lote tras un conflicto. La consulta de pendientes coincide con las consultas de subida en las comprobaciones que he ejecutado.

Sin embargo, encuentro dos defectos de severidad alta que impiden mi aprobación.

| ID | Severidad | Hallazgo | Origen |
|---|---|---|---|
| R1 | Alta | La segunda subida puede ejecutarse sobre una familia o sesión distinta de la que originó el 409. | Nuevo |
| R2 | Alta | Un trabajo anterior en reintento puede retrasar las nuevas subidas incluso más de 30 minutos. | Nuevo |
| R3 | Media | El observador puede perder la programación al cambiar entre familias con pendientes. | Nuevo |
| R4 | Media | Un 400 permanente puede provocar reintentos indefinidos. | Nuevo en el trabajo inmediato |
| R5 | Media | Un fallo durante la recuperación de un 403 puede convertirlo en reintento. | Interacción con código anterior |
| R6 | Media | Existe una ventana entre guardar en Room y persistir el trabajo de reconexión. | Limitación de la solución nueva |
| R7 | Baja | Las pruebas no acreditan todas las garantías que sugieren sus nombres y comentarios. | Nuevo |

**R1 y R2 requieren corrección antes de aprobar.**

No he demostrado una pérdida ni una duplicación nueva de datos en la secuencia ordinaria de resolución del 409. Tampoco he demostrado una filtración efectiva entre familias.

Los escenarios de concurrencia descritos a continuación proceden del seguimiento estático del código, salvo las comprobaciones SQL que identifico expresamente como ejecutadas.

## 2. Hallazgos

### R1 — Alta — La segunda subida vuelve a capturar la sesión después de comprobarla

**Archivos afectados**

- `data/repository/Repositories.kt:889-894`
- `data/repository/Repositories.kt:998-1009`
- `data/remote/AuthInterceptor.kt:15-24`

**Introducido por este cambio.**

Después de resolver el conflicto se ejecuta:

```kotlin
val sameSession = sessionStore.familyId == familyId &&
    sessionStore.userId == ownerUserId
if (sameSession) pushThenPullLocked(afterConflict = true)
```

La llamada recursiva vuelve a obtener ambos identificadores:

```kotlin
val familyId = sessionStore.familyId ?: return
val ownerUserId = sessionStore.userId ?: return
```

La comprobación y la captura de la segunda subida son operaciones independientes. `syncMutex` serializa las sincronizaciones, pero los cambios de familia y de sesión no adquieren ese mutex.

**Escenario concreto**

1. La familia A tiene dos modificaciones pendientes.
2. El primer envío recibe un 409.
3. La recuperación resuelve el conflicto y conserva una modificación de A.
4. La comprobación de familia y usuario devuelve `true`.
5. Otro hilo cambia la familia activa a B.
6. La llamada recursiva obtiene B y construye su lote.
7. Si B tiene pendientes, la segunda subida corresponde a B. La modificación conservada de A sigue pendiente.

Existe además otra ventana después de capturar los identificadores, durante las operaciones suspendidas de Room y antes de enviar la petición.

El interceptor obtiene el token vigente al procesar la petición. El control de usuario posterior al envío, en `Repositories.kt:1024`, evita aplicar determinados ACK de una sesión anterior, pero llega demasiado tarde para impedir esa petición.

Esta última debilidad ya existía para una subida ordinaria. La llamada recursiva añade una ruta que pretende garantizar expresamente la continuidad de familia y persona, y no la garantiza.

**Impacto**

- La repetición puede afectar a una familia diferente.
- El lote que motivó la recuperación puede quedarse pendiente.
- Una petición puede realizarse bajo una identidad distinta de la prevista si cambia la cuenta durante su preparación.

Esto no demuestra que el servidor acepte operaciones de una persona sin permisos. El control de autorización del servidor sigue siendo relevante.

**Propuesta mínima**

- Capturar una sola vez la pareja `familyId` y `ownerUserId` para toda la operación.
- Pasarla explícitamente al método que realiza cada intento.
- No volver a seleccionar la familia activa al entrar en el segundo intento.
- Verificar la continuidad de la sesión después de las operaciones suspendidas y antes de enviar.
- Para garantizar también la identidad de la petición HTTP, vincularla a la sesión esperada y cancelar su envío si ha cambiado.

Añadir una prueba determinista que cambie de familia entre la comprobación favorable y la preparación del segundo lote, y otra que cambie de usuario durante esa preparación.

### R2 — Alta — Una cadena en espera bloquea las nuevas solicitudes de reconexión

**Archivos afectados**

- `ui/RecetasViewModel.kt:707-713`
- `sync/SyncWorker.kt:38-42`
- `sync/SyncWorker.kt:48-59`

**Introducido por este cambio.**

Todos los trabajos inmediatos comparten el nombre `sync-pending` y emplean `APPEND_OR_REPLACE`.

Esta política conserva los trabajos pendientes que todavía no han terminado y añade la nueva solicitud como dependiente. Un trabajo en `Result.retry()` continúa pendiente.

La documentación oficial confirma este comportamiento y la espera exponencial predeterminada de 30 segundos. Véanse [ExistingWorkPolicy](https://developer.android.com/reference/androidx/work/ExistingWorkPolicy) y [Retry and backoff policy](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work#retries_backoff).

**Escenario concreto**

1. El teléfono tiene conectividad, pero el servidor permanece inaccesible.
2. El trabajo inmediato acumula varios reintentos.
3. Tras siete fallos consecutivos, la espera exponencial correspondiente puede alcanzar 32 minutos.
4. Una sincronización manual posterior consigue vaciar la cola local mientras el trabajo anterior sigue programado.
5. La familia guarda una modificación nueva sin conexión.
6. Room emite de nuevo `true` y se añade otra solicitud mediante `APPEND_OR_REPLACE`.
7. Vuelve la conexión y el servidor funciona.
8. La nueva solicitud depende del trabajo anterior, que sigue esperando.

Los diez segundos de la nueva solicitud no eliminan la espera acumulada por su predecesora.

La misma situación puede trasladarse entre familias o cuentas porque el nombre del trabajo es global.

**Impacto**

El mecanismo nuevo puede volver a depender del trabajo periódico de 30 minutos precisamente en el caso que pretende corregir.

Un fallo persistente anterior también puede mantener solicitudes posteriores bloqueadas durante un tiempo indefinido.

**Propuesta mínima**

Distinguir entre un trabajo efectivamente en ejecución y otro pendiente de una espera prolongada.

- Si está ejecutándose, conservar una vía para recoger las modificaciones posteriores.
- Si está esperando un reintento antiguo y aparece una nueva transición a pendientes, permitir una solicitud independiente con espera inicial nueva.
- Evitar que una cuenta o familia herede la espera acumulada por otra.
- Mantener la serialización efectiva mediante `syncMutex`.

No recomiendo sustituir directamente `APPEND_OR_REPLACE` por `KEEP`. Se perdería la garantía que se busca cuando una edición llega al final de una ejecución.

Tampoco recomiendo aplicar `REPLACE` indiscriminadamente sin comprobar el efecto de cancelar una petición en vuelo.

La regresión debe comprobarse con WorkManager real o su infraestructura de pruebas, incluyendo un trabajo existente en espera exponencial.

### R3 — Media — `distinctUntilChanged()` elimina la identidad de la familia

**Archivo afectado**

`ui/RecetasViewModel.kt:702-709`

**Introducido por este cambio.**

El flujo cambia de consulta mediante `flatMapLatest`, pero aplica `distinctUntilChanged()` sobre el resultado booleano global.

```kotlin
.flatMapLatest { familyId ->
    if (familyId.isNullOrBlank()) flowOf(false)
    else container.database.pendingSyncDao().observeAny(familyId)
}
.distinctUntilChanged()
.filter { it }
```

**Escenario concreto**

1. A tiene pendientes y el observador emite `true`.
2. El trabajo de A termina con 403 y conserva pendientes.
3. La persona cambia directamente a B, que también tiene pendientes.
4. La primera emisión de B es `true`.
5. `distinctUntilChanged()` descarta esa emisión porque la anterior también era `true`.
6. Si el `refresh()` del cambio de familia falla antes de alcanzar la sincronización, B se queda sin trabajo inmediato nuevo.

En `RecetasViewModel.kt:659-665`, el refresco de recetas y despensa precede a la llamada a `syncUntilComplete()`. Por tanto, el refresco asociado al cambio de familia no constituye una garantía suficiente cuando no hay red.

**Impacto**

Una familia activa con trabajo pendiente puede quedarse esperando al periódico o a una nueva transición del booleano.

**Propuesta mínima**

Aplicar `distinctUntilChanged()` dentro del flujo de cada familia o conservar la pareja `(familyId, hasPending)` hasta después de eliminar duplicados.

Añadir una prueba de transición directa `A(true) → B(true)` con el trabajo anterior terminado.

### R4 — Media — Un 400 permanente mantiene el trabajo inmediato en reintento indefinido

**Archivos afectados**

- `sync/SyncWorker.kt:56-59`
- `data/repository/Repositories.kt:1012-1020`

**Clasificación:** la recuperación mediante descarga tras un 400 es anterior. El reintento indefinido de la nueva solicitud inmediata amplía su impacto.

El tratamiento actual convierte en reintento todos los errores HTTP salvo 401 y 403.

El 400 tiene un caso recuperable legítimo. Una lista eliminada remotamente puede desaparecer del siguiente lote después de descargar su estado.

Sin embargo, la recuperación no garantiza que el lote rechazado haya cambiado.

**Escenario concreto**

1. El servidor rechaza con 400 un lote que contiene una fila inválida.
2. El pull protegido no obtiene ningún cambio que permita corregirla.
3. La fila continúa pendiente.
4. El trabajo vuelve a enviar el mismo lote.
5. El servidor vuelve a rechazarlo.
6. El ciclo se repite con espera creciente.

Las consultas de creación de despensa y notas, por ejemplo, conservan localmente determinadas operaciones fallidas en `Repositories.kt:621-629` y `1367-1375`.

No he reproducido una entrada concreta rechazada por el servidor en esta revisión de Android. El defecto comprobable es la ausencia de una condición de salida ante un rechazo permanente.

**Impacto**

- Peticiones y descargas repetidas sin progreso.
- Consumo adicional de batería y datos.
- Bloqueo de trabajos posteriores por R2.

**Propuesta mínima**

Permitir el reintento que puede resultar útil tras la recuperación del 400 y limitar las repeticiones cuando el lote sigue rechazándose sin progreso.

Mantener las filas locales pendientes para su corrección o sincronización posterior. No descartarlas para vaciar la cola.

Distinguir también los errores HTTP transitorios de los rechazos permanentes restantes.

### R5 — Media — Un error durante el pull de recuperación oculta el 403 original

**Archivos afectados**

- `data/repository/Repositories.kt:1012-1020`
- `sync/SyncWorker.kt:54-59`

**Clasificación:** interacción entre la recuperación anterior y la nueva política de reintentos.

El repositorio ejecuta una descarga antes de propagar el 403:

```kotlin
pullOnce(familyId, ownerUserId, protectPending = e.code() == 400)
throw e
```

Si la descarga lanza otra excepción, nunca se ejecuta `throw e`.

**Escenario concreto**

1. Un miembro sin permiso de escritura intenta subir su lote.
2. El servidor devuelve 403.
3. El repositorio intenta descargar el estado actual.
4. La conexión se interrumpe durante la descarga.
5. `pullOnce()` lanza una `IOException`.
6. `runPending()` recibe esa excepción y devuelve `Result.retry()`.

La siguiente ejecución vuelve a intentar un envío que ya fue rechazado por falta de permisos.

**Impacto**

La garantía de terminar el trabajo inmediato ante un 403 solo se cumple cuando la recuperación termina correctamente o vuelve a producir un error clasificado como definitivo.

**Propuesta mínima**

Conservar el resultado de autorización original aunque falle la descarga auxiliar. Propagar siempre la cancelación de corrutinas y dejar la recuperación incompleta para el mecanismo periódico cuando corresponda.

Añadir una prueba integrada de repositorio y ejecutor con `push=403` seguido de `pull=IOException`.

### R6 — Media — La persistencia del trabajo no es atómica respecto a la escritura en Room

**Archivos afectados**

- `ui/RecetasViewModel.kt:699-715`
- `ui/RecetasApp.kt:126-134`

**Introducido como limitación del mecanismo nuevo.**

La programación depende de un observador que vive en `viewModelScope`.

**Escenario concreto**

1. Se confirma en Room una modificación sin conexión.
2. El proceso termina antes de que el observador procese la invalidación, o antes de que WorkManager persista la solicitud.
3. Vuelve la red sin abrir la aplicación.
4. No existe todavía una solicitud inmediata persistida para esa modificación.

El trabajo periódico sigue siendo una vía de recuperación. Al volver a abrir la aplicación, la lectura inicial de Room también puede recuperarla.

**Impacto**

No he identificado pérdida de la fila por esta causa. Sí existe una ventana en la que la reconexión inmediata no está garantizada con el proceso muerto.

La prueba manual aportada acredita una reconexión después de cerrar la aplicación con el trabajo ya programado. No cubre necesariamente esta ventana.

**Propuesta mínima**

Vincular la programación al camino de escritura confirmada y esperar a que WorkManager acepte la solicitud antes de considerar terminada la operación cuando se necesite esa garantía.

Conservar la reconciliación al iniciar la aplicación y el periódico como recuperación.

Incluso así, Room y WorkManager mantienen bases independientes. Si se exige una garantía absoluta ante muerte en cualquier instrucción, hace falta definir explícitamente esa garantía y su mecanismo de recuperación.

### R7 — Baja — Las pruebas actuales dejan sin demostrar varias propiedades

**Archivos afectados**

- `data/repository/SyncRepositoryRoomTest.kt:91-155`
- `sync/SyncWorkerRunnerTest.kt:39-65`
- `ui/RecetasViewModelTest.kt:99-127`

**Introducido por este cambio.**

Las pruebas aportan cobertura útil, con estas limitaciones concretas.

| Prueba | Qué acredita | Qué falta |
|---|---|---|
| `tras un 409 lo que no chocaba se sube en la misma sincronizacion` | Dos peticiones y selección de identificadores del segundo lote. | ACK reales, valores enviados, versiones base, estado final de Room y cursor posterior. |
| `un segundo 409 seguido no entra en bucle` | Dos pushes y un pull en el escenario preparado. | Recuperación posterior del segundo conflicto. |
| `tras un 409 no se repite la subida con la sesion de otra persona` | Cambio de usuario durante el primer pull. | Cambio posterior a la comprobación favorable y durante la lectura del segundo lote. |
| `se sabe si queda algo sin subir de la familia` | Algunos casos de compra, aislamiento y borrado de nota. | Todas las entidades y transición desde 1.4.1. |
| `lo guardado sin subir programa su subida para cuando haya red` | Solicitud creada con red obligatoria y política esperada. | Ejecución real, espera inicial, cadena anterior y cambio directo de familia. |
| `lo editado durante la subida se sube despues sin esperar al trabajo periodico` | Resultado de `runPending()` ante booleanos simulados. | Edición real durante un envío, segunda ejecución y persistencia del cambio. |

En particular, `SyncWorkerRunnerTest.kt:60-65` no ejecuta una edición concurrente. Simula que todavía hay pendientes y después que dejan de existir.

En `SyncRepositoryRoomTest.kt:94-98`, el segundo push devuelve una respuesta vacía de ACK. La prueba puede pasar aunque las filas sigan pendientes después del supuesto éxito.

**Propuesta mínima**

Ampliar las pruebas existentes con los escenarios de R1, R2 y R3, y completar la prueba positiva del 409 con ACK de despensa y nota, comprobando que una sincronización posterior no vuelve a enviarlas.

## 3. Aspectos revisados sin hallazgo bloqueante adicional

### 3.1. Repetición del lote tras un 409

`Repositories.kt:873-885, 976-1010`

La segunda subida reconstruye el lote a partir del estado actual de Room.

Esto es adecuado para excluir las filas que ganó el servidor e incorporar las modificaciones locales todavía pendientes.

La condición `afterConflict` limita la repetición a un segundo intento. Un segundo 409 termina sin una tercera subida recursiva ni una nueva descarga de recuperación.

No he encontrado un mecanismo nuevo de duplicación por reutilizar el lote original. Los identificadores proceden de las filas persistidas y el lote se vuelve a leer.

La reserva importante es R1.

### 3.2. Cursor del pull

`Repositories.kt:703-757, 1026-1030, 1103`

Se mantienen las propiedades siguientes:

- El cursor pertenece a la familia capturada.
- La respuesta del push no adelanta el cursor de descarga.
- El pull protegido conserva el cursor si mantiene conflictos pendientes.
- La recuperación puede buscar desde el principio cuando la descarga incremental no explica el 409.
- La segunda subida con éxito realiza el pull posterior.
- Si después de la recuperación no queda nada que subir, se evita repetir innecesariamente la descarga.

El segundo 409 deja pendientes para una sincronización posterior. No he encontrado un avance nuevo del cursor causado directamente por ese segundo rechazo.

Existe una limitación de disponibilidad. Si el push termina correctamente y el pull posterior falla cuando ya no quedan filas pendientes, la siguiente ejecución de `only-pending` puede finalizar sin completar la descarga. El periódico y el refresco manual siguen siendo las vías de recuperación.

### 3.3. Coincidencia entre pendientes y lote enviado

`Daos.kt:343-354` y `Repositories.kt:873-885`

**Comprobación propia ejecutada.**

He extraído del commit revisado la consulta de `PendingSyncDao` y las doce consultas DAO que seleccionan altas, modificaciones y borrados.

Las he ejecutado en SQLite en memoria con tablas mínimas y datos sintéticos.

| Dimensión | Casos incluidos |
|---|---|
| Entidades | Recetas, despensa, favoritos, notas, listas y productos |
| Familia | Activa y distinta |
| Versión | `-Long.MAX_VALUE`, `-2`, `0`, `2`, `Long.MAX_VALUE` |
| Borrado | Activo y borrado |
| Lista padre de producto | Activa, borrada y ausente |

**Resultado: 160 casos, 12 consultas de selección y ninguna discrepancia.**

La consulta considera correctamente los productos pendientes de listas activas y excluye los pertenecientes a listas borradas.

Los ingredientes y pasos se seleccionan mediante su receta pendiente. No he encontrado una discrepancia nueva que obligue a observarlos como una cola independiente.

La comprobación cubre los predicados SQL. No sustituye una ejecución de Room, sus invalidaciones o la migración real.

### 3.4. Actualización desde 1.4.1

`core/AppContainer.kt:111-125`  
`Repositories.kt:106-109, 849-855, 892`  
`Daos.kt:357-413`

`UNRESOLVED_SYNC_VERSION` es negativo y activa la consulta de pendientes en las tablas principales afectadas.

Antes de construir el lote se ejecuta `resolveLegacyCopies()`, que intenta distinguir las copias anteriores de las modificaciones propias mediante descarga completa.

Las listas y productos migrados a `LEGACY_SYNC_VERSION`, positivo, quedan fuera de la programación hasta que se modifican.

La consulta nueva no incluye ingredientes ni pasos sin resolver cuando solo permanecen ellos con el marcador. Es una diferencia respecto a `LegacyCopyDao.exist()`, pero esos elementos tampoco se suben independientemente mediante `readPendingBatch()`.

No he demostrado una pérdida nueva derivada de esa diferencia. Recomiendo incluir una prueba específica con una receta ya resuelta y contenido todavía marcado.

### 3.5. Carreras con «Actualizar» y el periódico

`Repositories.kt:690-697, 821-843`  
`core/AppContainer.kt:80-84`

La instancia compartida de `SyncRepository` mantiene `syncMutex` durante la primera subida, la recuperación y la segunda subida.

La llamada interna a `pushThenPullLocked()` evita volver a adquirir el mutex y, por tanto, no introduce un interbloqueo recursivo.

La consulta `hasPending()` queda fuera del mutex. Puede suceder que detecte pendientes y que otra sincronización los vacíe antes de adquirirlo. En ese caso, el trabajo inmediato puede realizar un pull redundante.

Es una carrera de eficiencia. No he encontrado una doble subida simultánea por esa secuencia.

### 3.6. Cierre de sesión con trabajo programado

`Repositories.kt:824-827, 890-891`  
`RecetasViewModel.kt:228-253`  
`SessionStore.kt:112-122`

Sin familia activa, `hasPending()` devuelve `false` y la ejecución inmediata termina sin llamar al servidor.

El trabajo programado no contiene directamente recetas, notas, tokens ni identificadores familiares en sus datos de entrada.

Si otra persona inicia sesión antes de ejecutarse, el trabajo selecciona el estado vigente. La caché se limpia en los caminos existentes de cierre y cambio de usuario.

Las reservas son la continuidad de identidad durante una operación ya iniciada, descrita en R1, y la espera global heredada de R2.

La eliminación de modificaciones locales no sincronizadas al cerrar sesión es un comportamiento anterior, documentado expresamente en `RecetasViewModel.kt:243-247`. No lo atribuyo a esta modificación.

## 4. Riesgos anteriores y exclusiones

He respetado las exclusiones solicitadas.

- **H25:** carrera al retirar un favorito durante la sustitución de su identificador.
- **H27:** contenido antiguo de recetas conservado después de determinados reemplazos REST.
- **iOS:** fuera de ámbito.
- **Escritorio y documentación M:** excluidos del veredicto.

No utilizo H25 ni H27 como motivo para solicitar cambios en esta ronda.

Tampoco atribuyo al parche los problemas anteriores de las escrituras REST que pueden perder su respuesta antes de guardar localmente el resultado.

## 5. Validación

### Ejecutada directamente

| Comprobación | Resultado |
|---|---|
| Existencia del commit solicitado | Correcta |
| Comparación del parche aportado con `git diff` del rango Android | Coincide tras normalizar saltos de línea |
| Alcance Android | 8 archivos, 240 inserciones y 7 eliminaciones |
| `git diff --check` del rango Android | Salida 0 |
| Comparación de Android entre el commit revisado y el `HEAD` local | Sin diferencias |
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia versionada | Coincide |
| Correspondencia con `base_commit`, `validated_commit` y `owned_paths` del registro | Correcta |
| Consultas de pendientes de los tres agentes | Ejecutadas |
| Comparación SQL en SQLite en memoria | 160 casos sin discrepancias |
| Revisión estática de sincronización, sesión, migración, DAO y pruebas | Ejecutada |
| Consulta de documentación oficial de WorkManager | Ejecutada |
| `validate-review-ledger.mjs --authorship` | Bloqueada por permisos |

El validador de autoría terminó con salida 1 al intentar crear un directorio temporal mediante `mkdtemp`. El entorno es de solo lectura. No considero esta incidencia un defecto del parche ni doy el validador por superado.

### Evidencia aportada por el implementador

He leído `log.txt`, `tests.txt`, `scan.txt` y `evidencia.json`.

Constan los siguientes resultados declarados:

- `gradle testDebugUnitTest --rerun-tasks`, salida 0.
- Duración registrada de 107.706 ms.
- `assembleDebug`, salida 0 según `tests.txt`.
- Reconexión manual con la aplicación cerrada y subida a los ocho segundos.
- Recuperación manual de conflicto con subida del elemento no conflictivo.
- Semgrep sin hallazgos.
- TruffleHog con tres coincidencias no verificadas y sin bloqueantes.

La huella y el ámbito de la evidencia son coherentes con el commit revisado. No he repetido esas ejecuciones.

### No ejecutada directamente

- Compilación Android.
- Suite Gradle, Room y Robolectric.
- Pruebas instrumentadas con WorkManager.
- Emulador y dispositivo físico.
- Migración real desde 1.4.1.
- Muerte del proceso inmediatamente después de confirmar una escritura.
- Reintentos prolongados y restricciones de batería.
- Reproducción concurrente de R1.
- Reproducción integrada de R2 a R5.
- Pruebas de una cuenta `MEMBER`.
- Compilación release y R8.
- Semgrep y TruffleHog.
- Comprobador independiente `owasp-compliance-checker`, no disponible en esta sesión.

No declaro una certificación OWASP. He aplicado revisión estática de los controles de sesión, autorización y tratamiento de errores pertinentes al alcance.

No he modificado archivos del repositorio, creado commits, lanzado subagentes ni consultado informes de otros revisores sobre esta tarea.

## 6. Condiciones para la siguiente ronda

Solicito como mínimo:

1. **R1.** Fijar la identidad de la operación durante los dos intentos y comprobar el cambio de sesión en los puntos de suspensión relevantes.
2. **R2.** Evitar que un reintento antiguo impida programar una reconexión efectiva para modificaciones nuevas.
3. Incorporar regresiones deterministas de ambos escenarios.
4. Corregir la transición directa entre familias de R3.
5. Documentar o corregir la política de rechazos permanentes de R4 y R5.
6. Aportar evidencia nueva vinculada al commit corregido.

**Revisión pendiente:** Codex, ronda siguiente sobre las correcciones. Google Antigravity figura pendiente en el registro consultado.

**Cierre:** la dirección técnica es adecuada para el caso ordinario, pero la continuidad de sesión y la espera heredada por las solicitudes nuevas impiden aprobar la implementación actual.
