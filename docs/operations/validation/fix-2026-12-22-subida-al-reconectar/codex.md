Commit: 70a3853c78b780bf2c47cdd3480cb44737e1a74b
Evidencia-SHA256: 0f563cda3106cdf432acf55b6725fedfc4b5d8287c36d0d7dc93bd9cfcabf287
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-subida-al-reconectar`  
**Ronda:** 3 de 3.  
**Ámbito:** Android, corrección y sincronización.  
**Modalidad:** revisión exclusivamente de lectura.

## 1. Resumen ejecutivo

Las correcciones de R8 y R9 resuelven los dos problemas principales de la ronda anterior cuando se mantiene la misma sesión.

La observación de pendientes permite volver a programar una subida después de agotar los reintentos. La protección mediante `NonCancellable` conserva una respuesta recibida aunque WorkManager cancele la corrutina.

**Queda un bloqueante nuevo, R14.** Una subida protegida contra cancelación puede sobrevivir al cierre de sesión, recibir su respuesta después de que la misma persona vuelva a entrar y convertir el vaciado de Room en una solicitud de borrado de datos del servidor.

La secuencia se deduce del código del commit revisado. No la he reproducido en ejecución. La distinción es importante porque implica un riesgo concreto de pérdida de datos, aunque desconozco su frecuencia real.

El problema de identidad de los interceptores, R10, permanece separado y puede mantenerse en el sprint 6.2. R14 puede producirse con la misma persona, la misma familia y las credenciales correctas.

## 2. Estado de los hallazgos de la ronda 2

Las referencias relativas de producción parten de `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`. Las de pruebas parten del directorio equivalente de `src/test/java/`.

| ID | Severidad anterior | Estado | Evidencia y valoración |
|---|---|---|---|
| R1 | Alta | PARCIAL | `data/repository/Repositories.kt:825-829,900-903,1007-1017,1025-1028`. Ambos intentos mantienen familia y persona capturadas. Se comprueba la persona antes del envío y del ACK. Sigue sin distinguirse entre dos sesiones sucesivas de la misma persona. Véanse R10 y R14. |
| R6 | Media | ABIERTO | `ui/RecetasViewModel.kt:702-718`, `sync/SyncWorker.kt:47-55`. La escritura en Room y la persistencia del trabajo siguen siendo independientes. La muerte del proceso entre ambas operaciones permanece como límite documentado. No bloquea por sí sola. |
| R7 | Baja | PARCIAL | `SyncRepositoryRoomTest.kt:95-238`, `PendingUploadQueueTest.kt:160-226`, `SyncWorkerTest.kt:26-56`. Mejora sustancialmente la cobertura. Queda sin probar la interacción entre cancelación, vaciado de Room y nueva sesión. Las pruebas de agotamiento simulan parte del estado final. |
| R8 | Alta | CERRADO | `data/local/Daos.kt:341-358`, `ui/RecetasViewModel.kt:705-716`. Se detectan nuevas parejas de identificador y fecha de modificación, incluso con pendientes anteriores. `PendingUploadQueueTest.kt:160-205` cubre una fila nueva, reedición, edición durante el último intento y retirada de pendientes. |
| R9 | Alta | CERRADO | `data/repository/Repositories.kt:1010-1018,1056-1138`. La cancelación de la corrutina ya no interrumpe el envío y la aplicación del ACK en una sesión estable. `SyncRepositoryRoomTest.kt:182-213` comprueba la versión confirmada y la edición posterior. Su efecto sobre el cierre de sesión origina R14. |
| R10 | Alta | ABIERTO | `data/remote/AuthInterceptor.kt:15-24`, `TokenRefreshAuthenticator.kt:43-51`, `data/repository/Repositories.kt:1007-1017`. La petición sigue obteniendo las credenciales vigentes. Riesgo anterior, delimitado en `docs/roadmap.md:23`, sprint 6.2. No lo utilizo como bloqueante independiente. |
| R11 | Media | CERRADO | `sync/SyncWorker.kt:102-116`. El periódico termina el ciclo ante 401, 403 y demás errores ordinarios. Solo reintenta `IncompletePullException`, con límite. `SyncWorkerRunnerTest.kt:29-44` verifica ambas políticas. |
| R12 | Media | CERRADO | `SyncRepositoryRoomTest.kt:160-180,375-383`. El servidor simulado confirma la cantidad enviada. Se comprueban las parejas de versión base y cantidad `(1,5)` y `(2,7)`, el estado final `(7,3)` y la ausencia de una tercera subida. |
| R13 | Baja | CERRADO | `SyncWorkerTest.kt:26-56` ejecuta el `doWork()` de producción y comprueba la marca de trabajo inmediato, los intentos 4 y 5 y la ejecución periódica. `PendingUploadQueueTest.kt:254-259` comprueba también los diez segundos configurados. La integración completa sigue siendo una reserva de cobertura. |

R2, R3, R4 y R5 estaban cerrados en la ronda anterior. No he encontrado una regresión suficiente para reabrirlos.

### Aclaración sobre R6

El informe anterior utilizaba R6 para la ventana entre el guardado local y la programación del trabajo. El encargo y `docs/roadmap.md:16` emplean también R6 para la pérdida de respuesta de una subida aceptada.

He considerado ambos casos.

- La muerte del proceso antes del encolado continúa documentada.
- La pérdida efectiva de la respuesta por caída de red o del proceso continúa pendiente del sprint 2.2.

`NonCancellable` resuelve la cancelación cooperativa mientras el proceso y la comunicación continúan disponibles. No garantiza la recepción de una respuesta perdida.

Ninguno de esos dos límites fundamenta mi veredicto.

## 3. Hallazgos nuevos

### R14 — Bloqueante — Un ACK posterior al cierre y reapertura de sesión puede generar un borrado remoto involuntario

**Archivos afectados**

- `data/repository/Repositories.kt:210-228`
- `data/repository/Repositories.kt:825-829`
- `data/repository/Repositories.kt:943-949`
- `data/repository/Repositories.kt:1010-1018`
- `data/repository/Repositories.kt:1067,1131-1136`
- `data/local/Daos.kt:297-308`
- `ui/RecetasViewModel.kt:207-230,247-252`
- `ui/RecetasViewModel.kt:655-665,705-716`
- `sync/SyncWorker.kt:58-60`

**Origen:** la interpretación de una fila ausente como borrado local y el control basado exclusivamente en `userId` son anteriores. La ronda 3 amplía el riesgo al impedir que la cancelación del trabajo inmediato interrumpa la petición y la aplicación de su respuesta.

#### Escenario concreto

Utilizo una nota familiar para evitar depender de la carrera de favoritos H25 o de las relaciones entre listas y productos.

1. La persona A modifica sin red una nota existente con versión de servidor `1`. Room conserva la modificación con `syncVersion = -1`.

2. Al recuperar la red, el trabajo inmediato envía la modificación.

3. El servidor acepta la nota y genera la versión `2`. La respuesta tarda en llegar.

4. A cierra sesión. `logout()` limpia la sesión y `wipeLocalCaches()` ejecuta `clearAllTables()`. El observador solicita la cancelación del trabajo inmediato.

5. La petición permanece activa porque está dentro de `withContext(NonCancellable)`.

6. A vuelve a iniciar sesión con la misma cuenta y familia antes de que llegue la respuesta. El inicio de sesión espera a `wipeJob`, pero no espera a la sincronización anterior.

7. Llega el ACK de la nota con versión `2`. La comprobación de `sessionStore.userId == ownerUserId` resulta verdadera.

8. La nota ya no existe en Room porque la eliminó el vaciado de cachés. El reconciliador interpreta su ausencia como un borrado realizado por el usuario durante la subida.

9. Se guarda una nota con `deleted = true` y `syncVersion = -2`.

10. La siguiente sincronización puede enviar un borrado con `baseSyncVersion = 2`, aunque nadie haya solicitado borrar esa nota.

El escenario requiere que la nota continúe ausente cuando se aplica el ACK. Es una secuencia admisible porque las sincronizaciones comparten el mutex y la nueva sesión puede establecerse mientras la anterior espera la respuesta.

#### Prueba en el código

**A. La protección continúa durante el cierre de sesión.**

`Repositories.kt:1010-1018`

```kotlin
currentCoroutineContext().ensureActive()
try {
    withContext(NonCancellable) {
        val response = api.pushSync(familyId, pushRequest)
        if (sessionStore.userId == ownerUserId) {
            applyAcks(familyId, batch, response)
        }
    }
```

La comprobación de actividad precede a la operación protegida. Una cancelación posterior no interrumpe ese bloque.

**B. El inicio de sesión espera al vaciado, pero no al trabajo anterior.**

`RecetasViewModel.kt:210-213`

```kotlin
wipeJob?.join()
container.authRepository.login(email, password)
```

`RecetasViewModel.kt:247-252` ejecuta el vaciado en otra corrutina, sin adquirir `syncMutex`.

**C. El reconciliador convierte una ausencia en la actuación definida por `missing`.**

`Repositories.kt:223-227`

```kotlin
ack.deleted -> ack
now == null -> if (ack.id in sentById) missing(ack) else ack
now == sentById[ack.id] || now.syncVersion > 0 -> ack
else -> withVersion(now, dirtyVersion(ack.syncVersion))
```

**D. Para las notas, `missing` genera un borrado pendiente.**

`Repositories.kt:1131-1136`

```kotlin
missing = {
    it.copy(
        deleted = true,
        syncVersion = dirtyVersion(it.syncVersion)
    )
}
```

`dirtyVersion(2)` devuelve `-2`, según `Repositories.kt:116-117`.

**E. El siguiente lote incluye ese borrado.**

`Daos.kt:297-298` selecciona las notas borradas con versión no positiva.

`Repositories.kt:947-949` convierte esas filas en elementos de subida con `deleted = true`.

`Repositories.kt:141-145` recupera la versión base positiva.

La descarga protegida tampoco elimina necesariamente el borrado generado. Si el servidor devuelve la misma versión `2`, `mergePulled()` conserva el pendiente local en `Repositories.kt:178-183`.

#### Relación con R10 y los riesgos aceptados

| Riesgo | Diferencia respecto a R14 |
|---|---|
| R10 | R14 puede ocurrir sin cambiar de persona ni utilizar credenciales ajenas. |
| R6, respuesta perdida | En R14 la respuesta llega y se aplica. |
| H25 | El ejemplo utiliza una nota familiar. |
| H27 | El borrado pendiente se genera al procesar un ACK posterior al vaciado. |
| Pérdida de pendientes al cerrar sesión | R14 puede borrar posteriormente un dato que el servidor ya había aceptado. |

Por tanto, no considero que R14 quede cubierto por las exclusiones del encargo.

#### Propuesta mínima

Coordinar el vaciado de Room con el mismo cerrojo que protege la sincronización.

Una solución acotada dentro de las rutas asignadas consiste en:

1. Invalidar la sesión inmediatamente, como ahora.
2. Esperar a que termine la operación protegida por `syncMutex` antes de vaciar Room.
3. Ejecutar el vaciado bajo esa exclusión mutua.
4. Mantener la espera existente de `wipeJob` antes del siguiente inicio de sesión.
5. Conservar `pendingWipe` si el vaciado falla o se cancela.

También sería válida una generación de sesión que permita descartar inequívocamente las respuestas de una sesión anterior, siempre que se garantice la coordinación con la transacción de escritura.

Comparar únicamente la familia y la persona no resuelve esta secuencia.

No recomiendo retirar sin más `NonCancellable`, porque reabriría R9.

#### Regresión necesaria

Añadir una prueba determinista con Room y una respuesta suspendida mediante `CompletableDeferred`.

| Paso | Resultado exigido |
|---|---|
| Subir una nota modificada con versión base 1 | El servidor recibe la modificación. |
| Retener el ACK de versión 2 | La operación permanece en vuelo. |
| Cerrar sesión y solicitar la cancelación | El vaciado queda coordinado con la sincronización. |
| Volver a entrar con la misma persona | No se confunde la sesión nueva con la anterior. |
| Liberar la respuesta y completar la secuencia | No aparece ningún borrado pendiente artificial. |
| Ejecutar otra sincronización | Ninguna petición contiene un borrado de esa nota. |

Debe mantenerse en verde la regresión existente de R9.

**Clasificación:** bloqueante por riesgo de pérdida de datos confirmado mediante análisis del flujo de código. Reproducción dinámica pendiente.

### R15 — Media — Un error transitorio anterior puede consumir la oportunidad de recuperación de un 400

**Archivos afectados**

- `sync/SyncWorker.kt:81-96`
- `data/repository/Repositories.kt:1031-1047`
- `sync/SyncWorkerRunnerTest.kt:48-71`

**Origen:** política introducida en la ronda 3.

El tratamiento actual utiliza el contador global del trabajador.

```kotlin
400 -> if (attempt == 0) Result.retry() else Result.success()
```

#### Escenario concreto

1. El primer intento falla por un corte de red.
2. WorkManager vuelve a ejecutar el trabajador con `attempt = 1`.
3. El servidor devuelve por primera vez un 400 porque el lote contiene productos de una lista eliminada por otro miembro.
4. La descarga de recuperación obtiene la lista borrada y retira los productos afectados del siguiente lote.
5. Quedan cambios válidos de otras entidades.
6. El trabajador termina con `success`, porque su contador ya vale `1`.

La retirada de las filas conflictivas no programa otra subida cuando el conjunto restante es un subconjunto del anterior.

Los cambios válidos pueden esperar al siguiente trabajo periódico o a una edición posterior.

#### Valoración

El código cumple literalmente la política indicada en el encargo de reintentar un 400 solo en el primer intento. Existe una diferencia respecto a interpretar esa política como una oportunidad de recuperación ante el primer 400 recibido.

No he identificado pérdida de datos en esta secuencia. El problema es una demora adicional.

#### Propuesta mínima

Permitir una repetición acotada cuando la recuperación de un 400 haya retirado elementos del lote y permanezcan cambios válidos. Añadir una regresión con la secuencia `IOException → 400 → lote corregido`.

Si se mantiene la política actual, documentar expresamente que cualquier intento anterior consume esa oportunidad.

**Puede pasar a una tarea posterior. No bloquea esta revisión.**

### R16 — Baja — Las pruebas de agotamiento verifican el estado posterior, pero no ejecutan el agotamiento completo

**Archivos afectados**

- `sync/PendingUploadQueueTest.kt:160-226`
- `sync/PendingUploadQueueTest.kt:292-299`
- `sync/SyncWorkerTest.kt:35-56`
- `sync/SyncWorkerRunnerTest.kt:63-71`

**Origen:** cobertura añadida en la ronda 3.

La función `givenExhaustedUploadOf()` simula el final del presupuesto de reintentos cancelando el trabajo.

```kotlin
workManager.cancelWorkById(upload.id).result.get()
```

La prueba denominada «lo que se guarda durante el ultimo intento espera detras» utiliza un trabajador auxiliar que devuelve `success` cuando se libera.

Estas pruebas demuestran correctamente que el observador vuelve a programar una edición y que una edición concurrente puede quedar detrás del trabajo activo. No ejecutan la secuencia completa de seis intentos del trabajador de producción dentro de WorkManager.

`SyncWorkerTest.kt:35-41` comprueba por separado la decisión real de `doWork()` para los intentos 4 y 5.

#### Propuesta mínima

Mantener las pruebas actuales y añadir posteriormente una integración que ejecute el trabajador de producción con parámetros controlados y compruebe el tránsito del último intento a la siguiente edición.

También conviene ajustar los nombres o comentarios de los métodos auxiliares para describir exactamente la simulación.

**No bloquea.** La combinación de las pruebas actuales aporta evidencia suficiente para cerrar R8 y R13 en sus respectivos ámbitos.

## 4. Otros aspectos revisados

### 4.1. Recuperación del 409

`Repositories.kt:753-761,900-903,1022-1029`

La segunda subida reconstruye el lote desde Room después de recuperar el conflicto.

Se mantienen los siguientes controles:

- Familia original.
- Persona capturada.
- Comprobación antes de repetir.
- Un único segundo intento mediante `afterConflict`.
- Conservación del mutex durante la operación completa.

`SyncRepositoryRoomTest.kt:95-118` comprueba dos peticiones, cantidad y versión base de despensa, contenido de la nota, exclusión del producto conflictivo, estado final de Room y avance del cursor.

`SyncRepositoryRoomTest.kt:215-225` comprueba que un segundo 409 no provoca una tercera petición recursiva.

No he encontrado un bucle nuevo en este tratamiento.

### 4.2. Observación de pendientes y reprogramación

`Daos.kt:341-358`, `RecetasViewModel.kt:702-718`

La condición relevante es:

```kotlin
else if (!known.containsAll(pending)) {
    SyncWorker.enqueuePending(workManager)
}
```

| Transición observada | Resultado |
|---|---|
| Sin pendientes → primera edición | Programa trabajo. |
| Pendiente anterior → nueva fila | Programa trabajo. |
| Misma fila → nueva fecha de modificación | Programa trabajo. |
| Dos pendientes → uno de ellos desaparece | No programa trabajo adicional. |
| Mismo conjunto repetido | No programa trabajo adicional. |
| Familia activa → sesión cerrada | Solicita cancelación. |

He contrastado las escrituras locales de recetas, despensa, compra, favoritos y notas con la utilización de `updatedAt`.

La consulta mantiene las seis categorías de pendientes y excluye productos pertenecientes a listas borradas.

La detección depende de que una edición cambie efectivamente la pareja `(id, updatedAt)`. No he encontrado una secuencia ordinaria reproducible que justifique otro hallazgo por esa dependencia.

### 4.3. Bucles y acumulación de trabajos

`SyncWorker.kt:47-55,81-116`

Se conserva la política de sustituir trabajos en espera y colocar un trabajo detrás del que ya está ejecutándose.

La consulta y el encolado siguen siendo operaciones separadas. Continúa existiendo la posibilidad de que cambie el estado entre ambas. R9 queda corregido respecto a la pérdida de una respuesta por cancelación dentro de una sesión estable.

La nueva observación tampoco vuelve a programar automáticamente una fila rechazada que conserva su identificador y fecha.

No he encontrado un ciclo indefinido nuevo de subidas provocado por una respuesta 413 o por la retirada ordinaria de pendientes.

El límite de cinco reintentos se aplica a cada trabajo. Una edición nueva puede iniciar otro presupuesto, comportamiento coherente con el objetivo de R8.

### 4.4. `NonCancellable` y cerrojo de sincronización

`Repositories.kt:694-700,825-829,1010-1018`

`AppContainer.kt:80-84` conserva una única instancia compartida del repositorio de sincronización.

No he encontrado una adquisición recursiva nueva del mutex. El segundo intento tras 409 llama al método interno que ya opera bajo el cerrojo.

Sí cambia el tiempo durante el que una operación cancelada puede mantenerlo ocupado.

Una petición lenta puede retrasar:

- Una sincronización manual.
- El trabajo periódico.
- Una nueva subida inmediata.
- Una sincronización iniciada después de volver a entrar.

`AppContainer.kt:51-56` configura tiempos de conexión y lectura de 10 y 30 segundos, respectivamente. No he verificado un límite global de duración de toda la llamada, incluyendo autenticación y reintentos internos.

La espera adicional es un coste razonable de conservar los ACK si se coordina correctamente el ciclo de sesión. El problema que impide aprobar es R14.

### 4.5. Política efectiva de reintentos

| Situación | Trabajo inmediato | Trabajo periódico |
|---|---|---|
| Sin pendientes | Termina sin sincronizar. | Ejecuta la sincronización. |
| 400 en intento 0 | Reintenta. | Termina el ciclo. |
| 400 en intento posterior | Termina. | Termina el ciclo. |
| 401, 403, 413 | Termina. | Termina el ciclo. |
| 408, 429 | Reintento limitado. | Termina el ciclo. |
| 503 o error de red | Reintento limitado. | Termina el ciclo. |
| Descarga incompleta | Reintento limitado. | Reintento limitado. |
| Segundo 409 con pendientes | Reintento limitado. | Termina el ciclo. |
| Cancelación propagada | Propaga la cancelación. | Propaga la cancelación. |

La excepción previamente documentada sigue vigente. Si la recuperación de un 400 o 403 lanza `IncompletePullException`, el trabajador puede repetir la sincronización para continuar la descarga.

Además, si una subida inmediata deja de tener pendientes y después se interrumpe la descarga, el siguiente intento puede finalizar en la comprobación inicial de `hasPending()`. La continuación queda entonces para el periódico o una actualización posterior. No atribuyo a esta ronda una pérdida de modificaciones por ese comportamiento.

### 4.6. Pérdida o duplicación de cambios

La nueva prueba de edición concurrente corrige el defecto de la respuesta simulada de la ronda anterior.

La prueba de cancelación conserva la versión confirmada y comprueba que la siguiente edición utiliza esa versión.

No he encontrado otra duplicación nueva de altas atribuible al parche ni evidencia suficiente para afirmar que se hayan mezclado datos entre familias.

La excepción relevante es la generación de borrados involuntarios descrita en R14.

## 5. Qué impide aprobar y qué puede aplazarse

| Asunto | Decisión |
|---|---|
| R14. ACK de una sesión anterior convertido en borrado tras vaciar Room | **Impide aprobar.** |
| R15. Primer 400 recibido después de un error transitorio | Tarea posterior. |
| R16. Integración completa del agotamiento de reintentos | Tarea posterior. |
| R6. Muerte del proceso antes de persistir el trabajo | Límite documentado. |
| Respuesta perdida tras aceptar una edición versionada | Sprint 2.2. |
| R10. Credenciales vigentes en interceptores | Sprint 6.2. |
| H25 y H27 | Exclusiones expresamente aceptadas. |
| iOS | Fuera de ámbito. |

La corrección de R14 debe preservar el comportamiento conseguido para R8, R9 y R12.

## 6. Validación

### 6.1. Ejecutada directamente

| Comprobación | Resultado |
|---|---|
| Lectura del commit solicitado | Correcta. |
| Comparación del parche completo con el rango Android | Coincide tras normalizar saltos de línea y extremos. |
| Comparación del parche de ronda con el rango Android desde `9a4be4f` | Coinciden los ocho archivos Android. El parche incluye además `CONTINUAR.md` y `docs/roadmap.md`. |
| Rango Android completo | 10 archivos, 834 inserciones y 27 eliminaciones. |
| Rango Android desde ronda 2 | 8 archivos, 277 inserciones y 70 eliminaciones. |
| `git diff --check` de ambos rangos Android | Correcto. |
| Diferencias Android entre el commit revisado y `HEAD` | Ninguna. |
| SHA-256 de `evidencia.json` | Coincide. |
| SHA-256 de la evidencia obtenida directamente de Git | Coincide. |
| Base, commit validado y huella del registro | Coinciden. |
| Archivos Android fuera de `owned_paths` | Ninguno. |
| Consultas de las tres colas con Node 24.24.0 | Ejecutadas. |
| Recuento de los resultados XML incluidos en `tests.txt` | 263 pruebas, 0 omitidas, 0 fallos, 0 errores. |
| Revisión estática de sincronización, recuperación, cola, sesión y ACK | Ejecutada. |

El `HEAD` consultado es `1612a30eb5d743a17f02c0f84e6e0ba37bbf3d5e`. Su contenido Android coincide con el commit revisado.

### 6.2. Evidencia aportada por el implementador

He consultado `log.txt`, `tests.txt`, `scan.txt` y `evidencia.json`.

| Comprobación | Resultado aportado |
|---|---|
| `gradle testDebugUnitTest --rerun-tasks` | Salida 0. |
| Duración | 108.923 ms. |
| Pruebas totales | 263. |
| `SyncRepositoryRoomTest` | 16 pruebas. |
| `PendingUploadQueueTest` | 11 pruebas. |
| `SyncWorkerRunnerTest` | 7 pruebas. |
| `SyncWorkerTest` | 3 pruebas. |
| `ConcurrentEditSyncTest` | 22 pruebas. |
| `SyncRepositoryTest` | 39 pruebas. |
| Semgrep | 0 hallazgos. |
| TruffleHog | 3 coincidencias sin verificar, ninguna bloqueante según el informe. |

La prueba comunicada de «Sal» y «Pan», con una subida siete segundos después de recuperar la red, respalda el caso ordinario de reactivación tras un rechazo permanente.

No demuestra el comportamiento de R14.

### 6.3. No ejecutada directamente

- Compilación Android y `assembleDebug`.
- Suite Gradle, Room y Robolectric.
- Emulador o dispositivo físico.
- Reproducción dinámica de R14.
- Secuencia de error transitorio seguida del primer 400.
- Agotamiento temporal completo de los cinco reintentos.
- Prueba del trabajo periódico con el servidor caído.
- Corte real de una subida ya aceptada.
- Cambio efectivo de credenciales durante una petición HTTP.
- Semgrep y TruffleHog.
- `--authorship`, por su utilización de almacenamiento temporal incompatible con la restricción de solo lectura.
- `owasp-compliance-checker`, no disponible en esta sesión.

No declaro una certificación OWASP ni he utilizado resultados de otros revisores para emitir el veredicto.

No he modificado archivos, creado commits, actualizado referencias remotas ni lanzado subagentes.

## 7. Decisión de la tercera ronda

**Un bloqueante abierto, R14.**

La tarea ha mejorado de forma sustancial. El funcionamiento ordinario de la reconexión, la recuperación del 409 y la conservación de respuestas ante una cancelación quedan suficientemente respaldados para esta revisión.

La posibilidad de transformar un vaciado de cachés en un borrado remoto involuntario impide emitir una aprobación con reservas.

Al ser la tercera ronda, corresponde registrar el veredicto y tramitar `PENDIENTE_INTERVENCION_HUMANA` conforme a `AGENTS.md §4`.

**Recomiendo corregir R14 mediante una sucesora H**, con autorización del usuario, y aportar la regresión determinista correspondiente. No recomiendo aceptar este riesgo de pérdida de datos.

**Revisiones pendientes según el registro consultado:** Codex y Google Antigravity, ronda 3. Este informe no modifica el registro.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
