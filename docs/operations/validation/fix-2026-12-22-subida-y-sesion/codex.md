Commit: 077f07a9d1609df03563719b2d54ab97632e2056
Evidencia-SHA256: 2d9c61044ac2792464582b96702b9866491cad27de84e86eb932998ce50afde3
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-subida-y-sesion`  
**Ronda:** 1 de 3.  
**Ámbito:** Android, corrección y sincronización.  
**Modalidad:** revisión exclusivamente de lectura.

## 1. Resumen ejecutivo

**R14 queda corregido.** La generación de sesión y las comprobaciones dentro de las transacciones de Room impiden que una respuesta anterior convierta el vaciado de cachés del cierre de sesión en borrados remotos.

R15 también queda corregido para el escenario concreto identificado en la revisión anterior. R16 mejora, aunque la prueba sigue simulando parte del agotamiento de los reintentos.

Encuentro **un bloqueante, R17**, relacionado con el límite declarado sobre la caducidad automática de la sesión. La nueva comprobación de generación descarta un ACK efectivamente recibido incluso cuando Room conserva los datos y la misma persona ha vuelto a identificarse. Eso puede provocar la pérdida silenciosa de una edición posterior.

Considero que requiere corrección porque el cambio introduce ese comportamiento en una secuencia que la implementación anterior podía resolver correctamente. El riesgo comparte mecanismo con R6, pero su origen y su solución inmediata son diferentes.

No he encontrado otro bloqueante nuevo en la recuperación de errores, la cola de WorkManager o el tratamiento del cursor.

## 2. Estado de los hallazgos anteriores

Las referencias relativas de producción parten de `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`. Las pruebas parten del directorio equivalente de `src/test/java/`.

| ID | Severidad anterior | Estado | Prueba en el código |
|---|---|---|---|
| R1 | Alta | PARCIAL | `data/repository/Repositories.kt:701-713,842-845,1024-1034,1042-1045,1064-1066,1091-1093`. Se capturan generación, persona y familia. Las respuestas comprueban la sesión dentro de Room. Persiste la separación temporal entre esa comprobación y el uso de credenciales por los interceptores. |
| R6 | Media | ABIERTO | `ui/RecetasViewModel.kt:702-718`, `sync/SyncWorker.kt:47-55`, `data/repository/Repositories.kt:1027-1034,176-187`. La escritura local y el encolado siguen siendo independientes. La pérdida efectiva de una respuesta aceptada continúa pendiente del sprint 2.2. |
| R7 | Baja | PARCIAL | `SyncRepositoryRoomTest.kt:192-327`, `PendingUploadQueueTest.kt:160-231`, `SyncWorkerTest.kt:26-56`. Aumenta la cobertura de sesión, cancelación y recuperación. Falta la caducidad sin vaciado, la ejecución real del contrato de `SessionStore` y el agotamiento integrado. |
| R10 | Alta | ABIERTO | `data/remote/AuthInterceptor.kt:15-24`, `data/remote/TokenRefreshAuthenticator.kt:43-51`, `data/repository/Repositories.kt:1024-1033`. Las credenciales se obtienen durante la ejecución HTTP. Riesgo anterior, previsto en `docs/roadmap.md:23`, sprint 6.2. |
| R14 | Bloqueante | CERRADO | `core/SessionStore.kt:87-91,116-134`, `data/repository/Repositories.kt:703-708,783-785,1091-1093`, `SyncRepositoryRoomTest.kt:223-295`. La sesión anterior queda invalidada incluso tras volver a entrar la misma persona. El vaciado ya no genera borrados por reconciliación tardía. |
| R15 | Media | CERRADO | `data/repository/Repositories.kt:1047-1069`, `SyncRepositoryRoomTest.kt:299-321`, `SyncRepositoryTest.kt:401-419`. Si la recuperación del 400 retira el elemento inválido, se realiza una segunda subida sin depender del contador anterior de WorkManager. |
| R16 | Baja | PARCIAL | `PendingUploadQueueTest.kt:219-231,245-249,297-304`, `SyncWorkerTest.kt:35-56`. Se ejecuta un trabajo que termina en `SUCCEEDED` conservando pendientes. Sigue siendo un trabajador simulado que sustituye al original. |

R8, R9, R11, R12 y R13 conservan las mejoras reconocidas en la revisión anterior, con la salvedad de R17 respecto a la conservación de ACK cuando cambia la generación.

### Aclaración sobre R6

El informe anterior utilizaba R6 para dos límites relacionados.

- Muerte del proceso después de guardar en Room y antes de persistir el trabajo.
- Pérdida de la respuesta de una subida aceptada por el servidor.

Ambos permanecen abiertos. Mantengo su clasificación como trabajo posterior.

R17 se distingue del segundo porque el cliente **sí recibe la respuesta y dispone de la versión confirmada**, pero decide descartarla.

## 3. Hallazgos nuevos

### R17 — Bloqueante — La caducidad automática puede provocar la pérdida de una edición aunque llegue el ACK

**Archivos afectados**

- `core/SessionStore.kt:116-134`
- `data/remote/TokenRefreshAuthenticator.kt:35-37,52-54,60-81`
- `data/repository/Repositories.kt:176-187,210-228,310-330`
- `data/repository/Repositories.kt:701-708,766-775,1027-1034,1091-1093`
- `data/repository/Repositories.kt:1318-1343`
- `ui/RecetasViewModel.kt:133-135,207-223,824-835`

**Origen:** regresión introducida en este tramo sobre un mecanismo de resolución de conflictos anterior.

#### Escenario concreto

Utilizo un producto existente de una lista de la compra, con versión confirmada `1`, para evitar depender de H25, H27 o de una creación sin versión base.

| Paso | Operación | Estado local | Estado del servidor |
|---|---|---|---|
| 1 | La persona cambia la cantidad a 5 sin red. | Cantidad 5, versión `-1` | Versión `1` |
| 2 | Se envía la modificación al recuperar la red. | Cantidad 5, versión `-1` | Acepta cantidad 5, versión `2` |
| 3 | La respuesta queda retenida. La persona vuelve a modificar la cantidad a 7. | Cantidad 7, versión `-1` | Cantidad 5, versión `2` |
| 4 | Otra petición provoca la invalidación automática de la sesión. | Room conserva cantidad 7, versión `-1` | Cantidad 5, versión `2` |
| 5 | La misma persona vuelve a identificarse antes de recibir el ACK. | Cantidad 7, versión `-1` | Cantidad 5, versión `2` |
| 6 | Llega el ACK de la primera subida. La generación ha cambiado y se descarta. | Cantidad 7, versión `-1` | Cantidad 5, versión `2` |
| 7 | La siguiente sincronización envía cantidad 7 con base `1`. | Pendiente | Responde 409 |
| 8 | La recuperación del conflicto aplica la versión remota. | Cantidad 5, versión `2` | Cantidad 5, versión `2` |

**Resultado:** desaparece la modificación a 7, aunque ningún otro miembro haya cambiado el producto y la aplicación haya recibido la confirmación necesaria para conservarla.

La segunda edición puede realizarse mientras la primera petición sigue en vuelo. No hace falta que la persona consiga editar en el intervalo entre el nuevo inicio de sesión y la siguiente sincronización.

Esta secuencia se deduce del código. No la he reproducido dinámicamente.

#### A. La caducidad y el cierre explícito invalidan la misma generación

`core/SessionStore.kt:121-134`

```kotlin
@Synchronized
fun clear() {
    val lastUser = lastKnownUserId
    val wipePending = pendingWipe
    preferences.edit {
        clear()
        if (lastUser != null) putString("last_user_id", lastUser)
        if (wipePending) putBoolean("pending_wipe", true)
    }
    generation++
    _familyId.value = null
    _familyRole.value = null
}
```

`TokenRefreshAuthenticator` llama a `clear()` en varias rutas de error.

El cierre explícito de `RecetasViewModel.logout()` llama además a `wipeLocalCaches()`. La invalidación automática carece de ese segundo paso.

Por tanto, cambiar de generación puede representar dos estados diferentes de Room.

- Se ha invalidado o vaciado la caché que contenía las filas enviadas.
- La caché permanece intacta y conserva modificaciones posteriores.

#### B. Volver a entrar con la misma cuenta conserva Room tras la caducidad

`data/repository/Repositories.kt:310-316`

```kotlin
val previousUser = sessionStore.lastKnownUserId
if (sessionStore.pendingWipe ||
    (previousUser != null && previousUser != response.user.id)) {
    clearLocalData()
    sessionStore.pendingWipe = false
}
```

Con la misma persona y sin `pendingWipe`, la base conserva la modificación posterior a la subida.

#### C. El ACK recibido se descarta antes de reconciliarlo

`data/repository/Repositories.kt:1091-1093`

```kotlin
transactor.run {
    if (!isCurrent(session)) return@run
```

La comparación de generación falla aunque coincidan la persona y la familia y Room siga conteniendo la fila.

El reconciliador de `Repositories.kt:210-228` ya sabe conservar una edición posterior sobre la versión confirmada.

```kotlin
else -> withVersion(now, dirtyVersion(ack.syncVersion))
```

En este ejemplo habría conservado cantidad 7 con versión `-2`. La nueva comprobación impide llegar a esa operación.

#### D. La recuperación del 409 descarta la edición

`data/repository/Repositories.kt:176-187`

```kotlin
when {
    base == null && (remote.deleted || serverWins(local, remote)) -> remote
    base == null -> withVersion(local, dirtyVersion(remote.syncVersion))
    base == remote.syncVersion -> null
    recovering -> remote
    else -> {
        conflict = true
        null
    }
}
```

La base local continúa siendo `1` y la versión remota es `2`. Durante la recuperación gana el servidor.

La segunda subida tras el 409 tampoco recupera la modificación, porque ya ha desaparecido de los pendientes.

#### E. Diferencia respecto al commit anterior

En `70a3853c78b780bf2c47cdd3480cb44737e1a74b`, `Repositories.kt:1010-1018`, el control del ACK era:

```kotlin
if (sessionStore.userId == ownerUserId) {
    applyAcks(familyId, batch, response)
}
```

En la secuencia descrita, la persona ya se había identificado de nuevo y Room seguía intacta. La implementación anterior podía conservar la modificación mediante `reconcileAcks`.

Si la respuesta llegaba durante el intervalo sin usuario identificado, el problema ya podía producirse. Lo que añade este tramo es el descarte cuando la misma persona ha vuelto a entrar antes de recibirla.

#### Valoración

**No considero aceptable aplazar íntegramente este caso como R6.**

La diferencia técnica relevante es que aquí existe un ACK disponible y el cliente conserva la información necesaria para reconocer la edición concurrente.

La protección de R14 debe mantenerse. Volver a comprobar únicamente `userId` reabriría el borrado involuntario.

#### Propuesta mínima

Distinguir la invalidación de autenticación de la invalidación de la caché local.

1. Mantener la generación de sesión para controlar envíos, descargas, reintentos y cursor.
2. Identificar por separado si la caché correspondiente al lote enviado sigue siendo válida.
3. Invalidar esa identidad antes de cualquier vaciado, cambio de cuenta o cambio de servidor que invalide la caché.
4. Si cambia la generación de autenticación, permitir únicamente una reconciliación controlada de ACK cuando se haya restablecido la misma identidad y se pueda demostrar que la caché original continúa vigente.
5. En esa recuperación, una fila ausente nunca debe convertirse en un borrado remoto por la mera llegada de un ACK antiguo.

La comprobación debe permanecer dentro de la transacción de Room. La solución también debe contemplar el cambio de servidor, porque la coincidencia de identificadores por sí sola resulta insuficiente.

No considero necesario resolver en esta tarea toda la recuperación ante pérdida de respuestas por muerte del proceso o interrupción de red.

#### Prueba de regresión requerida

Añadir a `SyncRepositoryRoomTest` una secuencia determinista con Room real.

- Enviar una modificación versionada.
- Retener su ACK.
- Realizar una segunda edición sobre la misma fila.
- Simular caducidad incrementando la generación sin ejecutar `clearAllTables()`.
- Restablecer la misma persona y familia antes de liberar la respuesta.
- Liberar el ACK con versión `2`.
- Ejecutar la siguiente sincronización.

Comprobar:

| Comprobación | Resultado esperado |
|---|---|
| Primera petición | Base `1`, cantidad 5 |
| Fila local después del ACK | Base pendiente `-2`, cantidad 7 |
| Segunda petición | Base `2`, cantidad 7 |
| Estado confirmado final | Versión `3`, cantidad 7 |
| Borrados involuntarios | Ninguno |
| Pendientes finales | Ninguno |

Conservar además la regresión existente de R14 con vaciado real de Room.

---

### R18 — Media — Las descargas directas de recetas y stock pueden escribir respuestas anteriores después del vaciado

**Archivos afectados**

- `data/repository/Repositories.kt:474-492`
- `data/repository/Repositories.kt:603-609`
- `ui/RecetasViewModel.kt:227-252,655-680`

**Origen:** anterior al rango revisado. No lo atribuyo a la incorporación de `generation`.

#### Escenario concreto

1. Una actualización manual solicita la página de recetas.
2. La respuesta tarda en llegar.
3. La persona cierra sesión y finaliza el vaciado de Room.
4. Llega la respuesta anterior.
5. `saveUnlessPending()` guarda las recetas cuando ya ha terminado el vaciado.

En `RecipeRepository.refresh()` se comprueba la familia para actualizar `_totalPages`, pero el almacenamiento posterior se ejecuta independientemente de esa condición.

```kotlin
val page = api.recipes(familyId, page = 0, size = 30)
if (sessionStore.familyId == familyId) {
    _totalPages = page.totalPages.coerceAtLeast(1)
}
saveUnlessPending(familyId, page.items)
```

`StockRepository.refresh()` también escribe dentro de una transacción que protege los pendientes, pero carece de comprobación de generación.

Las escrituras directas de otras operaciones, entre ellas notas y fotos, presentan igualmente rutas de respuesta que no pasan por `SyncRepository.applyAcks()`.

#### Impacto

Una respuesta antigua puede volver a poblar la caché después de un cierre de sesión o introducir contenido desactualizado tras una nueva identificación.

No he demostrado que una familia diferente llegue a visualizar esas filas mediante las consultas actuales, ni que esta secuencia genere por sí sola un borrado remoto.

#### Propuesta mínima

Aplicar la captura de sesión antes de las peticiones directas y comprobar su vigencia dentro de la transacción que almacena la respuesta.

Añadir una prueba de descarga retenida, cierre de sesión, vaciado y liberación de la respuesta para recetas y stock.

**Decisión:** tarea H posterior. No bloquea independientemente esta sucesora, porque las rutas afectadas son anteriores y la corrección específica de R14 corresponde al flujo de sincronización.

Sí impide afirmar de manera general que ninguna respuesta antigua de la aplicación pueda modificar Room.

---

### R19 — Baja — La comparación del lote tras un 400 no garantiza que la petición HTTP sea diferente

**Archivos afectados**

- `data/repository/Repositories.kt:882-910`
- `data/repository/Repositories.kt:917-1022`
- `data/repository/Repositories.kt:1062-1066`
- `data/local/Daos.kt:19-24,269-273`

**Origen:** introducido en este tramo.

La decisión de repetir utiliza la igualdad estructural de `PendingBatch`.

```kotlin
if (e.code() == 400 && !secondTry &&
    isCurrent(session) && readPendingBatch(familyId) != batch) {
    pushThenPullLocked(familyId, session, secondTry = true)
    return
}
```

`PendingBatch` contiene entidades completas y listas ordenadas según los resultados de las consultas. La petición HTTP contiene una selección de sus propiedades.

Por ejemplo, `updatedAt` participa en la igualdad de las entidades y no se envía en los elementos de stock o productos del lote.

#### Escenario concreto

Durante la recuperación de un 400, una persona vuelve a guardar el mismo producto con los mismos valores. Cambia `updatedAt`, pero pueden permanecer idénticos los datos y la versión base enviados.

El lote local resulta distinto y se habilita otra subida de contenido equivalente.

Existe además una segunda lectura de Room dentro de `pushThenPullLocked()`, posterior a la utilizada para decidir si repetir.

#### Impacto

Puede producirse una petición adicional innecesaria.

No he encontrado un bucle recursivo ilimitado ni evidencia de que esta circunstancia produzca por sí misma altas duplicadas en el servidor.

#### Propuesta mínima

Si el requisito es impedir la repetición de una petición equivalente, comparar los elementos relevantes de la petición que realmente se enviará, evitando depender de metadatos locales y del orden incidental de las consultas.

Como alternativa de menor alcance, limitar la repetición a la retirada o modificación efectiva de elementos enviados y documentar esa condición.

**Decisión:** mejora posterior. No bloquea.

## 4. Comprobaciones específicas

### 4.1. R14 y orden de lectura de la generación

`Repositories.kt:703-708`

```kotlin
private fun currentSession(): SyncSession? {
    val generation = sessionStore.generation
    return sessionStore.userId?.let { SyncSession(it, generation) }
}
```

La lectura de generación antes de la persona es adecuada para evitar que una operación iniciada con una identidad anterior capture directamente la generación posterior al cierre junto con la persona antigua por invertir el orden.

`SessionStore.clear()` elimina primero las preferencias y después incrementa el contador `@Volatile`.

La captura no constituye una lectura atómica de ambos campos. Puede observar una combinación transitoria si el cierre ocurre entre las lecturas. Sin embargo, las comprobaciones posteriores permiten descartar esa captura cuando la generación ya ha cambiado.

He considerado especialmente la segunda comprobación, realizada dentro de Room.

| Orden de ejecución | Resultado |
|---|---|
| El ACK termina antes del cierre | El vaciado posterior elimina el estado anterior. |
| El ACK entra en la transacción antes del vaciado | El vaciado debe esperar a que finalice la escritura transaccional. |
| El vaciado termina antes de aplicar el ACK | La generación anterior queda invalidada. |
| Vuelve a entrar la misma persona antes del ACK | Coincide la persona, pero difiere la generación. |
| Cambia la persona durante la preparación del lote | La comprobación previa al envío descarta la operación. |

No he encontrado una secuencia dentro del flujo normal de cierre explícito y reentrada que reproduzca el borrado de R14 con el código actual.

La evidencia comunicada del emulador, con 28 segundos de retención, respalda esta conclusión.

### 4.2. Cursor y descargas

`SessionStore.kt:87-91` y `SessionStore.kt:121-134` utilizan el mismo monitor para escribir el cursor y limpiar la sesión.

Existen dos órdenes relevantes.

- Si se escribe primero el cursor, el cierre posterior lo elimina.
- Si se limpia primero la sesión, la generación antigua deja de ser válida para escribir el cursor.

En `Repositories.kt:745-754` se proporciona la generación tanto al terminar la descarga como al alcanzar el límite de páginas.

La comprobación de `applyPullPage()` ocurre dentro de la transacción, antes de leer pendientes o escribir filas.

**Resultado:** considero corregida la carrera del cursor de R14 en estas rutas.

Queda una reserva de cobertura. `SyncRepositoryRoomTest.kt:67-71` reproduce el contrato mediante MockK:

```kotlin
every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } answers {
    if (thirdArg<Int>() == generation) cursor = secondArg()
}
```

La prueba verifica el comportamiento del repositorio bajo ese contrato. No ejecuta la sincronización real de `SessionStore`, las preferencias cifradas ni la interacción entre sus métodos.

### 4.3. Descarga de recuperación de copias antiguas

En `Repositories.kt:874-879`, `resolveLegacyCopies()` ejecuta:

```kotlin
if (!pullOnce(familyId, session, protectPending = true,
        from = null, maxPages = MAX_FULL_PULL_PAGES)) return false
dao.settleUnknownToServer(familyId, UNRESOLVED_SYNC_VERSION)
```

Existe una separación entre la última comprobación de la descarga y `settleUnknownToServer()`.

El DAO ejecuta la resolución mediante `@Transaction` en `Daos.kt:373-386`, aunque no comprueba la generación.

No he encontrado una secuencia suficientemente sustentada que, tras el vaciado normal, vuelva a crear las filas de migración que esta operación necesita para modificar datos nuevos. Por eso no lo elevo a hallazgo de pérdida de datos.

Como endurecimiento posterior, conviene evitar que la resolución continúe cuando ya haya cambiado la sesión.

### 4.4. Segunda subida tras un 400

La corrección principal de R15 es válida.

En el escenario anterior:

1. El intento 0 falla por una excepción de red.
2. El intento 1 recibe un 400.
3. La descarga recupera una lista que otro miembro ha borrado.
4. Se retiran sus productos del lote.
5. El repositorio vuelve a enviar inmediatamente lo que permanece válido.

La nueva decisión se toma dentro de `SyncRepository`, antes de que `SyncWorkerRunner` interprete el contador global.

La prueba `SyncRepositoryRoomTest.kt:299-321` comprueba dos peticiones, la retirada del producto rechazado, la conservación del stock y la ausencia de pendientes.

`SyncRepositoryTest.kt:401-419` comprueba que un lote idéntico en la simulación genera una sola petición dentro de esa sincronización.

No se ejecuta la secuencia integrada `IOException → 400 → lote corregido` con el trabajador real. La considero una reserva de cobertura, porque la independencia respecto a `attempt` puede comprobarse directamente en el código.

#### Límites de repetición

| Secuencia | Comportamiento observado en el código |
|---|---|
| 400 y lote sin cambios | Se relanza el 400. |
| 400 y lote corregido | Segunda subida en la misma sincronización. |
| 400 y ningún pendiente restante | La segunda llamada termina sin enviar. |
| 400 seguido de otro 400 | Recuperación de descarga y propagación del rechazo, sin tercera subida interna. |
| 400 seguido de 409 | Termina la segunda subida sin recursión adicional. |
| 409 seguido de 400 | Se realiza la recuperación del 400, sin tercera subida interna. |
| 409 seguido de 409 | Termina la segunda subida. |
| 403 | Descarga de recuperación y propagación del rechazo. |

`secondTry` limita las subidas internas de esta operación a dos. WorkManager o una actualización posterior pueden iniciar otra operación independiente.

No he encontrado una recursión ilimitada por la combinación de 400 y 409.

Si el primer 400 llega después de un error transitorio y también falla su descarga de recuperación, el contador de WorkManager puede seguir dejando los pendientes para el periódico. El cambio corrige el caso en que la descarga consigue retirar el elemento inválido.

### 4.5. Cancelación y conservación del ACK

`Repositories.kt:1027-1036,1072-1077` conserva la protección mediante `NonCancellable` y añade `ensureActive()` antes de la descarga final.

`SyncRepositoryRoomTest.kt:192-218` comprueba:

- Cancelación después de comenzar el envío.
- Persistencia de la versión confirmada `2`.
- Ausencia de descarga adicional tras la cancelación.
- Segunda modificación enviada con base `2`.
- Conservación de la cantidad posterior.

Esta prueba respalda la cancelación cooperativa con respuesta disponible y sesión estable.

No representa una pérdida real de conectividad durante la petición ni la muerte del proceso. Tampoco cubre la invalidación automática de R17.

### 4.6. Cola de WorkManager y R16

La modificación de `PendingUploadQueueTest.kt:219-231` mejora el escenario anterior.

```kotlin
PreviousUpload.behaviour = { ListenableWorker.Result.success() }
val last = enqueuePrevious()
awaitQueue { it.isEmpty() }
assertEquals(State.SUCCEEDED, info(last).state)
```

El trabajo ejecutado termina efectivamente con éxito y deja pendientes en el flujo simulado.

Sin embargo, `enqueuePrevious()` utiliza `ExistingWorkPolicy.REPLACE` y crea una instancia de `PreviousUpload`. El trabajo inicial de producción es sustituido.

La prueba demuestra que:

- Después de un trabajo terminado con éxito quedan cambios pendientes.
- Añadir otra fila programa una nueva subida.
- Reeditar una fila anterior también programa otra subida.
- Retirar filas sin introducir ediciones nuevas no programa otra subida.
- Una edición durante un trabajo en ejecución puede dejar otro detrás.

La prueba no demuestra que:

- El mismo `SyncWorker` complete todos los intentos.
- WorkManager aplique sucesivamente las esperas reales hasta el límite.
- La transición integrada desde el quinto reintento hasta `SUCCEEDED` conserve exactamente el comportamiento simulado.

`SyncWorkerTest.kt:35-56` comprueba por separado los valores `4` y `5` de `runAttemptCount` del trabajador de producción.

**Resultado:** cobertura suficiente para mantener R16 como reserva no bloqueante.

### 4.7. Cambio de familia y credenciales

La segunda subida tras un 409 comprueba explícitamente la familia activa en `Repositories.kt:1043-1044`.

La recuperación del 400 comprueba la sesión y conserva el `familyId` original, aunque no realiza esa misma comparación adicional con la familia activa.

No he encontrado una sustitución del identificador de familia por el de la nueva pantalla dentro de la segunda subida.

Persiste R10. El comportamiento de `AuthInterceptor` y `TokenRefreshAuthenticator` permite que la selección efectiva de credenciales ocurra después de construir la operación.

Mantengo el tratamiento previsto en el sprint 6.2. No lo utilizo como bloqueante independiente en esta ronda.

## 5. Qué impide aprobar y qué puede aplazarse

| Asunto | Decisión |
|---|---|
| R14. Borrado involuntario después de vaciar Room | Corregido. |
| R15. Recuperación del 400 tras un error transitorio cuando cambia el lote | Corregido. |
| **R17. Descarte de ACK recibido tras caducidad automática con caché conservada y edición concurrente** | **Impide aprobar.** |
| R18. Respuestas antiguas en repositorios directos | Tarea H posterior, preexistente. |
| R19. Repetición de una petición equivalente por diferencias locales | Mejora posterior. |
| R16. Agotamiento integrado de WorkManager | Reserva de cobertura. |
| Prueba real de `SessionStore` con preferencias cifradas | Reserva de cobertura. |
| R6. Muerte del proceso o pérdida efectiva de respuesta | Trabajo posterior, sprint 2.2 para la respuesta perdida. |
| R10. Selección de credenciales durante la petición | Sprint 6.2. |
| H25 y H27 | Exclusiones expresamente aceptadas. |
| iOS | Fuera de ámbito. |

La corrección de R17 debe preservar R14, la cancelación protegida, la conservación de ediciones concurrentes y la separación de cuentas y servidores.

## 6. Validación

### 6.1. Ejecutada directamente

| Comprobación | Resultado |
|---|---|
| Lectura del commit solicitado | Correcta. |
| Comparación de `diff-tarea.patch` con el rango Android completo | Coincide tras normalizar saltos de línea y extremos. |
| Comparación de `diff-ronda.patch` con el rango Android desde `70a3853` | Coincide tras la misma normalización. |
| Rango Android completo | 15 archivos, 1.025 inserciones y 54 eliminaciones. |
| Rango Android de esta ronda | 11 archivos, 211 inserciones y 47 eliminaciones. |
| `git diff --check` de ambos rangos Android | Código de salida 0 en ambos. |
| Diferencias Android entre el commit revisado y `HEAD` | Ninguna. |
| SHA-256 de `evidencia.json` | Coincide con la huella solicitada. |
| SHA-256 de la evidencia obtenida directamente de Git | Coincide con la huella solicitada. |
| Identidad del objeto Git de la evidencia y la copia aportada | Coincide. |
| Base, commit validado y huella del registro | Coinciden. |
| Consulta de las tres colas con Node 24.24.0 | Ejecutada. |
| Recuento de los resultados incluidos en `tests.txt` | 268 pruebas, 0 omitidas, 0 fallos, 0 errores. |
| Revisión estática de generación, transacciones, cursor, recuperación, pendientes y cancelación | Ejecutada. |
| Contraste con el informe anterior de Codex | Ejecutado. |

El `HEAD` consultado es `0f87df94a94cf27f11861338c7f91a71a12374bb`. Su contenido Android coincide con el commit revisado.

La comparación de los dos parches y el recuento de pruebas se realizaron con Node después de que el entorno denegara la ejecución de Python.

### 6.2. Evidencia aportada por el implementador

He consultado `log.txt`, `tests.txt`, `scan.txt` y `evidencia.json`.

| Comprobación | Resultado aportado |
|---|---|
| `gradle testDebugUnitTest --rerun-tasks` | Salida 0. |
| Duración | 109.860 ms. |
| Pruebas totales | 268. |
| `SyncRepositoryRoomTest` | 21 pruebas. |
| `PendingUploadQueueTest` | 11 pruebas. |
| `SyncWorkerRunnerTest` | 7 pruebas. |
| `SyncWorkerTest` | 3 pruebas. |
| Semgrep | 0 hallazgos. |
| TruffleHog | 3 coincidencias sin verificar, ninguna bloqueante según el informe. |

La comprobación comunicada en emulador, reteniendo 28 segundos la respuesta, acredita según el implementador que el producto se borraba con la versión anterior y se conserva con el cambio actual.

Es evidencia relevante para R14. No reproduce R17, porque el cierre explícito sí vacía Room.

### 6.3. No ejecutada directamente

- Compilación Android, `assembleDebug` y release.
- Suite Gradle, Room y Robolectric.
- Emulador y dispositivo físico.
- Reproducción dinámica independiente de R14.
- Reproducción dinámica de R17.
- Corte real de una subida aceptada.
- Caducidad automática durante una subida con edición concurrente.
- Prueba integrada `IOException → 400 → lote corregido`.
- Agotamiento temporal completo de los cinco reintentos.
- Prueba instrumental de `EncryptedSharedPreferences`.
- Semgrep y TruffleHog.
- `--authorship`, cuyo recorrido del historial puede crear almacenamiento temporal incompatible con la restricción de solo lectura.
- `--gate`, fuera del cierre de integración solicitado.
- `owasp-compliance-checker`, no disponible en esta sesión.

No declaro una certificación OWASP.

No he ejecutado `git fetch` ni `git pull` para respetar la restricción de solo lectura y conservar las referencias locales.

No he modificado archivos, creado commits, lanzado subagentes ni consultado informes de otros revisores de estas dos tareas.

## 7. Decisión de la primera ronda

**Un bloqueante abierto, R17.**

La corrección de R14 está bien dirigida y la evidencia aportada respalda el escenario que motivó la sucesora. La recuperación del 400 también mejora de manera verificable.

Queda pendiente distinguir entre una sesión invalidada cuya caché se ha vaciado y una sesión caducada cuya caché conserva ediciones posteriores a una subida confirmada.

Recomiendo corregir exclusivamente esa diferencia, añadir la regresión determinista y conservar las pruebas actuales antes de solicitar la ronda 2.

**Revisiones pendientes según el registro consultado:** Codex y Google Antigravity, ronda 1. Este informe no modifica el registro.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
