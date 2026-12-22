Commit: cacd2fc4f0c10c1c557f2ac0b70607511b13fd38
Evidencia-SHA256: 50f67d237430fca19f6c6338a1e01cc445a08438743466f06408d0826fccad8c
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-subida-y-sesion`  
**Ronda:** 3 de 3.  
**Ámbito:** corrección y sincronización Android, rango completo.  
**Modalidad:** revisión estática independiente, exclusivamente en lectura.

El host identifica la familia GPT-6, pero no permite confirmar el identificador exacto del modelo ni el esfuerzo efectivo.

## 1. Resumen ejecutivo

**R20, R21 y R22 están corregidos en los escenarios solicitados.** R14, R15 y R19 también quedan cerrados en sus escenarios originales.

La nueva implementación conserva correctamente los ACK cuando caduca la sesión y Room permanece intacta. También reutiliza el lote comparado tras un 400, evitando la segunda lectura que motivó R21.

Sin embargo, he encontrado **dos bloqueantes** en la gestión del propietario de Room y un riesgo adicional de severidad alta.

| ID | Severidad | Resultado |
|---|---|---|
| R23 | Bloqueante | Un vaciado fallido durante el acceso puede invalidar un ACK válido aunque Room conserve los datos anteriores. |
| R24 | Bloqueante | Una instalación actualizada con el servidor ya cambiado puede atribuir Room al servidor equivocado y perder pendientes o mezclarlos. |
| R25 | Alta | Una creación offline tardía puede repoblar Room después del cambio de propietario y quedar disponible para la nueva cola automática. |
| R26 | Media | Los accesos simultáneos permiten que diverjan el servidor seleccionado, la sesión publicada y el propietario registrado. |
| R27 | Baja | Las nuevas pruebas del segundo envío capturan indiscriminadamente las excepciones. |

Los escenarios nuevos son deducciones del código. No los he reproducido dinámicamente.

La evidencia facilitada coincide con el commit solicitado y registra **284 pruebas sin fallos**.

## 2. Estado de los hallazgos anteriores

Las referencias de producción son relativas a `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`. Las pruebas pertenecen a la ruta equivalente de `src/test/java/`.

| ID | Estado | Prueba en el código |
|---|---|---|
| R6 | ABIERTO | `data/repository/Repositories.kt:176-187,1041-1048`, `ui/RecetasViewModel.kt:709-725`. `NonCancellable` protege frente a cancelaciones de la corrutina. Una respuesta efectivamente perdida sigue dejando una versión base antigua. Pendiente del sprint 2.2. |
| R10 | ABIERTO | `data/remote/AuthInterceptor.kt:15-24`, `TokenRefreshAuthenticator.kt:43-51`, `Repositories.kt:1036-1047`. La comprobación de la sesión y la selección efectiva de credenciales siguen separadas. Preexistente. |
| R14 | CERRADO | `core/SessionStore.kt:125-147`, `ui/RecetasViewModel.kt:227-253`, `Repositories.kt:1111-1113`, `SessionChangeSyncTest.kt:122-134`. El cierre explícito invalida antes del vaciado y el ACK anterior no genera un borrado ficticio. |
| R15 | CERRADO | `Repositories.kt:1070-1088`, `SyncRepositoryRoomTest.kt:299-323`. Tras eliminar mediante descarga el elemento inválido, se sube inmediatamente el resto válido. |
| R16 | PARCIAL | `sync/SyncWorker.kt:81-116`, `SyncWorkerTest.kt:35-42`, `PendingUploadQueueTest.kt:162-197,221-231`. El límite del trabajador y la continuidad de la cola se verifican por separado. |
| R17 | CERRADO | `SessionStore.kt:121-147`, `Repositories.kt:707-718,1111-1113`, `SessionChangeSyncTest.kt:95-120`. La caducidad ordinaria conserva el ACK, tanto antes como después de volver a identificarse. R23 documenta una variante distinta con fallo de vaciado. |
| R18 | ABIERTO | `Repositories.kt:480-499,609-615`. Las descargas directas de recetas y despensa siguen escribiendo sin comprobar la generación dentro de la transacción. Preexistente, pendiente del sprint 6.2. |
| R19 | CERRADO | `Repositories.kt:927-1018,1025-1039,1082-1086`, `SyncRepositoryRoomTest.kt:325-373`. La comparación se hace sobre el DTO enviado y el reintento reutiliza el lote comparado. |
| R20 | CERRADO | `RecetasViewModel.kt:343-390`, `SessionStore.kt:116-147`, `SessionChangeSyncTest.kt:136-168`. Elegir otro servidor sin entrar y regresar conserva la generación y permite aplicar el ACK. |
| R21 | CERRADO | `Repositories.kt:1025-1029,1082-1086`, `SyncRepositoryRoomTest.kt:360-399`. El parámetro `retry` evita reconstruir el lote mediante otra consulta a Room. |
| R22 | CERRADO | `SessionChangeSyncTest.kt:136-168,214-230,258-266`. Hay ida y vuelta mediante el ViewModel real y comprobación inmediata e independiente del cursor sin sesión. |

**H12:** corregido para una sesión con `cacheServer` conocido y para la actualización simulada en la que todavía está seleccionado el servidor original. Queda una variante de migración sin cubrir, recogida en R24.

## 3. Hallazgos nuevos

### R23 — Bloqueante — Un vaciado fallido invalida la generación aunque Room siga intacta

**Origen:** introducido por la gestión de generación de esta tarea. La tercera ronda amplía su alcance al cambio de servidor con la misma identidad.

**Archivos afectados**

- `data/repository/Repositories.kt:311-325`
- `data/repository/Repositories.kt:716-718,1111-1113`
- `data/repository/Repositories.kt:176-187,776-784`
- `core/SessionStore.kt:125-147`
- `core/AppContainer.kt:75-79`
- `data/repository/AuthRepositoryUserChangeTest.kt:85-95`

#### Escenario

1. La persona A trabaja en el servidor S1 con una fila de despensa cuya versión base es 1.
2. Sube una cantidad de 5. El servidor acepta la operación y la respuesta queda retenida.
3. La persona modifica la cantidad a 7.
4. Caduca la sesión. Room conserva la edición.
5. Se intenta acceder a otra cuenta o a otro servidor.
6. La autenticación remota tiene éxito y `AuthRepository.login()` ejecuta esta secuencia.

```kotlin
sessionStore.invalidateCache()
clearLocalData()
sessionStore.pendingWipe = false
```

7. `clearLocalData()` falla antes de eliminar las filas, o la operación se cancela antes de efectuar el vaciado.
8. El acceso falla. Los datos originales continúan en Room, pero la generación ha cambiado.
9. Llega el ACK de la subida inicial. `acceptsAcks()` lo descarta por la diferencia de generación.
10. A vuelve a entrar en S1. La persona y `cacheServer` coinciden con los anteriores. Si `pendingWipe` era falso, permanece falso.
11. La cantidad 7 se intenta subir con base 1. El servidor ya tiene la versión 2.
12. La recuperación del 409 puede sustituir la cantidad 7 por la cantidad 5.

#### Impacto

Pérdida de una edición local cuya respuesta anterior **sí llegó al cliente**.

Este escenario se diferencia de R6 porque la aplicación recibe el ACK y decide descartarlo.

También se diferencia del límite aceptado sobre perder pendientes al entrar en otro servidor. En este caso, el segundo acceso no llega a completar el cambio de propietario y Room no se vacía.

#### Evidencia de la insuficiencia actual

`AuthRepositoryUserChangeTest.kt:85-95` comprueba que un vaciado fallido impide escribir el token nuevo. No comprueba qué sucede con la generación, el propietario anterior, los ACK pendientes ni el siguiente acceso.

La secuencia actual deja estados diferentes para el mismo contenido de Room.

| Momento | Room | Generación | Propietario registrado |
|---|---|---|---|
| Antes del intento | Datos de A | G | A/S1 |
| Tras invalidar | Datos de A | G+1 | A/S1 |
| Tras fallar el vaciado | Datos de A | G+1 | A/S1 |
| Tras volver a entrar en A/S1 | Datos de A | G+1 | A/S1 |

La respuesta que pertenece a esos mismos datos sigue identificada con G.

#### Propuesta mínima

Coordinar el vaciado y la invalidación con la aplicación de ACK mediante una operación serializada de sustitución de caché.

Debe garantizarse que un vaciado que no modifica Room permita conservar los ACK correspondientes al contenido anterior. Si el resultado del vaciado es incierto, el estado debe quedar explícitamente pendiente de recuperación.

No recomiendo simplemente mover `invalidateCache()` después de `clearLocalData()` sin serialización. Eso reabriría la ventana de R14.

**Prueba exigible:** ampliar `SessionChangeSyncTest` con un vaciado que lance una excepción antes de modificar Room, un ACK retenido y una nueva entrada en la cuenta original. Comprobar que la segunda edición se envía con base 2.

Añadir una variante de cancelación antes del vaciado efectivo.

**Impide aprobar.**

---

### R24 — Bloqueante — La migración puede asignar Room a un servidor que nunca fue su propietario

**Origen:** la posibilidad de cambiar la dirección sin sesión ya existía. La atribución automática de esa dirección como propietaria de Room y el posterior vaciado por comparación se introducen en esta ronda.

**Archivos afectados**

- `ui/RecetasViewModel.kt:343-367,371-390`
- `core/SessionStore.kt:116-119`
- `core/ServerUrlStore.kt:52-69`
- `data/repository/Repositories.kt:311-325`
- `data/repository/SessionChangeSyncTest.kt:186-198`

#### Escenario

La versión anterior permitía cambiar el servidor sin sesión, conservando Room. Se comprueba en `RecetasViewModel.kt:347-350` del commit base `48f58b8`.

Por tanto, es posible llegar a la actualización con este estado persistido.

| Dato | Valor |
|---|---|
| Propietario real de Room | A/S1 |
| Última persona conocida | A |
| Dirección seleccionada | S2 |
| `cacheServer` | Ausente |
| Sesión | Caducada |
| Pendientes en Room | Sí |

La persona había seleccionado S2 antes de actualizar, por ejemplo, por un error de escritura o por un intento de acceso fallido.

Existen dos desenlaces problemáticos.

**Caso A. Regresa al servidor original S1.**

1. El ViewModel observa que la dirección anterior era S2.
2. Como `cacheServer` es nulo, guarda S2 como propietario de Room.
3. La persona entra correctamente en S1.
4. `AuthRepository.login()` compara S2 con S1.
5. Vacía Room aunque sus datos pertenecían realmente a S1.

Resultado: pérdida de pendientes al regresar al servidor correcto.

**Caso B. Entra en S2 con una copia de la misma cuenta.**

1. La dirección ya es S2, por lo que guardar esa misma dirección no inicializa `cacheServer`.
2. El identificador de persona coincide.
3. La condición siguiente no fuerza el vaciado.

```kotlin
previousServer != null && previousServer != server
```

4. Se registra S2 como propietario.
5. Room conserva las filas de S1.

Si también coinciden los identificadores familiares, las filas pendientes de S1 pueden quedar disponibles para la sincronización de S2.

#### Impacto

El caso A introduce una pérdida por atribución incorrecta del propietario. El caso B conserva una variante de H12.

No requiere que cambie en el futuro la dirección predeterminada. Se puede producir con estados que ya admitía la versión anterior.

#### Cobertura existente

`SessionChangeSyncTest.kt:188-198` parte de una sesión iniciada en `HOME`, elimina `cacheServer` y cambia posteriormente a `OTHER`.

Ese escenario es válido y está corregido. No representa una instalación cuyo servidor seleccionado ya difería del propietario real antes de actualizar.

#### Propuesta mínima

Tratar el propietario desconocido como un estado de migración explícito.

Si no existe información persistida suficiente para determinar el servidor original, no es posible reconstruirlo de forma fiable a partir de la dirección actualmente seleccionada.

La solución debe impedir tanto la subida automática a un propietario sin confirmar como el borrado irreversible de pendientes deduciendo una propiedad que no está acreditada. Una opción es mantener esos pendientes separados hasta resolver su procedencia.

La decisión sobre la experiencia de recuperación corresponde al usuario y al responsable de producto, conforme al apartado 9 de la gobernanza.

**Pruebas exigibles**

- Actualización con Room de S1, dirección previamente guardada S2 y regreso a S1.
- Mismo estado inicial, acceso a una copia S2 con idénticos identificadores de persona y familia.
- Comprobación de las peticiones efectivamente enviadas y del contenido final de Room.

**Impide aprobar.**

---

### R25 — Alta — Una creación offline tardía puede repoblar Room después del cambio de propietario

**Origen:** las escrituras tardías de estas operaciones son preexistentes. La nueva observación automática de pendientes amplía sus consecuencias al programar una subida inmediata.

**Archivos afectados**

- `data/repository/Repositories.kt:501-536`
- `data/repository/Repositories.kt:621-639`
- `ui/RecetasViewModel.kt:709-725,958-969,993-1003`
- `data/local/Daos.kt:346-357`
- `sync/SyncWorker.kt:47-55`

#### Escenario

1. En S1 se solicita crear un artículo de despensa.
2. La petición permanece en vuelo.
3. Se cierra la sesión o se cambia el servidor.
4. Room se invalida y se vacía correctamente.
5. Se entra en S2, una copia con el mismo identificador familiar.
6. La petición original termina con un error de red.
7. El bloque de recuperación offline de `StockRepository.create()` guarda una fila nueva con `syncVersion = 0`, usando el identificador familiar capturado antes del cambio.
8. El observador de pendientes detecta esa fila y programa la subida en la sesión actual.

La escritura tardía no comprueba la generación de Room.

En recetas existe una recuperación equivalente dentro de una transacción, pero tampoco valida el propietario capturado.

#### Impacto

Una operación iniciada bajo el propietario anterior puede crear datos pendientes en la caché nueva.

La nueva protección de `applyAcks()` no interviene en estas escrituras, porque proceden de las operaciones directas de los repositorios.

R18 documenta las descargas tardías de recetas y despensa. Aquí se trata además de escrituras locales pendientes que pueden alimentar directamente la nueva cola automática.

#### Propuesta mínima

Capturar la identidad de la caché al comenzar estas operaciones y comprobarla dentro de la transacción que realiza la escritura final, incluida la recuperación offline.

La prueba debe retener la creación original, completar el cambio de propietario y provocar posteriormente el error de red.

**Decisión:** requiere tratamiento explícito antes de integrar la subida automática, o una decisión documentada que amplíe el alcance de la tarea de aislamiento pendiente. No lo considero cubierto suficientemente por la descripción actual de R18.

---

### R26 — Media — Los accesos simultáneos pueden descoordinar la dirección y el propietario registrado

**Origen:** concurrencia preexistente en el acceso. La persistencia de `cacheServer` añade un nuevo estado susceptible de quedar descoordinado.

**Archivos afectados**

- `ui/RecetasApp.kt:225-259`
- `ui/RecetasViewModel.kt:207-224,343-368`
- `data/repository/Repositories.kt:311-336`
- `data/remote/DynamicBaseUrlInterceptor.kt:15-28`

#### Escenario

1. Se inicia el acceso a S1.
2. Antes de que termine, la pantalla permite guardar S2 mediante otro intento o mediante la recuperación de contraseña.
3. El primer acceso puede recibir entretanto su respuesta de S1.
4. El repositorio conserva el argumento `server` de aquel intento y publica sus preferencias de sesión.
5. La dirección global puede seguir apuntando a S2.

También pueden solaparse dos llamadas a `login()`. La espera de `wipeJob` serializa el vaciado explícito anterior de esa instancia del ViewModel, pero no serializa los accesos entre sí.

Además, entre la escritura de los datos de sesión y `setActiveFamily()` existe la suspensión de `api.families()`.

#### Impacto

Puede quedar una combinación incoherente de propietario, dirección seleccionada y familia activa. La materialización exacta depende del orden de las respuestas y comparte parte de su riesgo con R10.

No he demostrado una pérdida adicional independiente de los bloqueantes anteriores mediante ejecución dinámica.

#### Propuesta mínima

Garantizar un único intento de acceso activo y evitar que un intento anterior publique su resultado cuando ya ha cambiado el servidor seleccionado.

Comprobar también la vigencia del intento después de `api.families()`.

**Decisión:** puede coordinarse con R10 en una tarea posterior, siempre que quede registrado el comportamiento concreto de los accesos solapados.

---

### R27 — Baja — Las pruebas nuevas de reintento pueden ocultar excepciones inesperadas

**Origen:** tercera ronda.

**Archivo afectado**

- `data/repository/SyncRepositoryRoomTest.kt:362-381`

Las dos pruebas emplean `runCatching` sin comprobar la excepción capturada.

```kotlin
runCatching { syncWithChangeAfterComparing(...) }
```

La primera prueba puede verificar correctamente las cantidades `[5.0, 7.0]` aunque posteriormente se produzca una excepción distinta del rechazo HTTP esperado.

La segunda puede observar una sola subida tanto por la comprobación de familia como por una excepción inesperada durante la preparación del reintento.

El mecanismo de inyección de la modificación en `:385-399` sí se corresponde con la ventana de concurrencia que se quiere probar.

#### Propuesta mínima

Comprobar explícitamente que la excepción final es `HttpException` con código 400 cuando ese sea el resultado esperado. Propagar cualquier otra excepción.

Añadir una comprobación de que la modificación inyectada llegó a ejecutarse.

**Decisión:** aplazable. No invalida por sí solo el cierre funcional de R21.

## 4. Comprobaciones específicas de sincronización

### 4.1. Generación y propietario de Room

He localizado las dos vías principales de vaciado de producción.

| Operación | Invalidación | Vaciado | Resultado |
|---|---|---|---|
| Cierre explícito | `RecetasViewModel.kt:249` | `:251` | Correcto en el flujo ordinario. |
| Cambio de usuario o servidor al entrar | `Repositories.kt:318` | `:319`, `AppContainer.kt:78` | Correcto si termina el vaciado. R23 si falla. |
| Caducidad automática | No incrementa | No vacía | Correcto. |
| Seleccionar servidor sin sesión | No incrementa | No vacía | Correcto con propietario conocido. |
| Regresar al servidor original | No incrementa si coincide | No vacía | Correcto con propietario conocido. |
| Actualización sin propietario registrado | Depende de la dirección inferida | Depende de esa inferencia | R24. |

El cambio de generación es coherente en los caminos ordinarios.

La principal insuficiencia es que `invalidateCache()` y la sustitución efectiva del contenido de Room son operaciones independientes, sin garantía de que ambas terminen juntas.

### 4.2. Aceptación de ACK sin sesión

`Repositories.kt:717-718` exige que coincida la generación y que la persona actual sea la original o no exista sesión.

La comprobación se realiza dentro de la transacción de aplicación en `:1111-1113`.

Esto protege correctamente los siguientes escenarios ordinarios.

- Caducidad con Room intacta.
- Respuesta antes de volver a entrar.
- Respuesta después de volver a entrar con la identidad original.
- Selección temporal de otra dirección sin entrar.
- Cierre explícito y posterior apertura con la misma persona.
- Entrada efectiva de otra persona o servidor tras un vaciado satisfactorio.

No he encontrado un camino adicional de mezcla causado exclusivamente por aceptar el ACK sin sesión cuando se conserva correctamente el propietario y la generación.

La garantía depende de que todas las escrituras y sustituciones respeten esa identidad, circunstancia que R23-R25 cuestionan.

### 4.3. Cursor y cambio de familia

`SessionStore.kt:87-90` sincroniza la comprobación de generación y la escritura del cursor respecto de `clear()` e `invalidateCache()`.

`Repositories.kt:788-795` comprueba la sesión dentro de la transacción que aplica la página.

El cursor se escribe bajo la familia capturada en `:755,761-764`.

El cambio de familia durante una sincronización no obliga a descartar automáticamente los resultados legítimos de la familia anterior. El código mantiene la separación por identificador familiar.

`SessionChangeSyncTest.kt:216-230` verifica separadamente los tres estados relevantes.

1. Sin sesión, no se escribe el cursor.
2. Con sesión nueva y generación anterior, tampoco se escribe.
3. Con la generación vigente, sí se escribe.

La mejora de cobertura solicitada queda satisfecha.

### 4.4. Reintento tras 400 y 409

`Repositories.kt:1025-1029` reutiliza el lote recibido mediante `retry`.

Para 400, el lote se lee una vez después de la descarga y se compara con el DTO rechazado en `:1082-1086`.

Para 409, se comprueba la sesión y la familia después de reconstruir el lote en `:1055-1062`.

La segunda llamada no vuelve a consultar Room para construir el mismo lote. `pushRequestFor()` vuelve a generar el DTO sobre los datos ya obtenidos, sin efectuar otra lectura.

No he encontrado una recursión ilimitada.

| Resultado | Comportamiento |
|---|---|
| Primer 400 con lote diferente | Una segunda subida. |
| Primer 400 con petición idéntica | Sin segunda subida interna. |
| Segundo 400 | Se propaga el rechazo después de la recuperación aplicable. |
| Primer 409 | Recuperación y una segunda subida si queda contenido aplicable. |
| Segundo 409 | Finaliza esa ronda. |
| 403 | Descarga de recuperación sin repetir inmediatamente la subida. |

R15, R19 y R21 quedan corregidos en el ámbito solicitado.

### 4.5. Cancelación

`Repositories.kt:1041-1053` conserva la protección `NonCancellable` durante el envío y la aplicación del ACK.

`SyncRepositoryRoomTest.kt:194-220` cancela el trabajo mientras espera su respuesta y comprueba la versión almacenada y la base de la siguiente edición.

`SyncRepositoryRoomTest.kt:402-445` cubre además la cancelación durante una subida que falla.

La cobertura es adecuada para esas rutas.

Quedan sin verificar dinámicamente los fallos y cancelaciones durante la sustitución de caché de `AuthRepository.login()`, especialmente antes de modificar Room y después de obtener la autenticación remota.

### 4.6. Cola automática, duplicados y agotamiento

`SyncWorker.kt:47-55` distingue entre una subida en ejecución y otra todavía en espera.

`RecetasViewModel.kt:709-725` evita programar trabajo por la mera retirada de filas pendientes.

El trabajador inmediato limita los reintentos mediante `MAX_RETRIES = 5`. El periódico limita los reintentos a descargas incompletas.

La exclusión mutua de `SyncRepository.kt` —clase situada en `Repositories.kt:700-701`— evita dos sincronizaciones simultáneas sobre la misma instancia compartida.

No he encontrado evidencia suficiente para afirmar que exista un bucle infinito o un doble envío sistemático causado por esta modificación.

Mantengo R16 como reserva. Las pruebas verifican los componentes del agotamiento, pero no recorren conjuntamente toda la secuencia real de WorkManager hasta agotar los reintentos y programar la edición posterior.

## 5. Evaluación de las pruebas nuevas

| Prueba | Qué demuestra | Limitación |
|---|---|---|
| `SessionChangeSyncTest.kt:97-107` | Caducidad y nueva entrada antes del ACK. | API simulada. |
| `:110-120` | ACK recibido sin sesión. | API simulada. |
| `:123-134` | Cierre y vaciado sin producir un borrado remoto ficticio. | Reproduce manualmente parte del cierre. |
| `:138-153` | Ida a otro servidor, intento fallido, vuelta y acceso antes del ACK. | El fallo se produce en `api.login()`, antes del vaciado. |
| `:156-168` | ACK recibido mientras está seleccionada otra dirección. | No hay acceso exitoso al servidor alternativo. |
| `:172-184` | Entrada efectiva en otra dirección con el mismo identificador de persona. | Vaciado satisfactorio. |
| `:188-198` | Actualización sin `cacheServer` conocido. | El servidor seleccionado todavía coincide inicialmente con el propietario real. |
| `:202-212` | Cambio de persona con una respuesta anterior pendiente. | Accesos secuenciales. |
| `:216-230` | Escritura del cursor sin sesión y con generación obsoleta. | Prueba directa del almacén. |
| `SyncRepositoryRoomTest.kt:362-373` | Se envía el lote que se comparó tras el 400. | Excepción final sin comprobar. |
| `:376-399` | Cambio de familia después de leer el lote. | Excepción final sin comprobar. |

`SessionChangeSyncTest` utiliza Room en memoria, `SessionStore`, `ServerUrlStore` y el método real del ViewModel para guardar la dirección. Sustituye el cifrado de las preferencias, la API y partes del contenedor.

Es una mejora sustancial respecto de la ronda anterior. No equivale a una prueba completa de la pila HTTP, del almacén de claves o de los cambios simultáneos en la interfaz.

## 6. Validación

### 6.1. Ejecutada independientemente

| Comprobación | Resultado |
|---|---|
| Identificación del commit revisado y del rango completo | Correcta. |
| Comparación de `diff-tarea.patch` con el diff Android obtenido directamente de Git | Coincide. |
| Comparación de `diff-ronda.patch` con el diff desde `5a727b2` | Coincide. |
| Comparación del Android del commit solicitado con el árbol actual | Sin diferencias observadas. |
| `git diff --check` sobre el rango Android | Sin incidencias. |
| SHA-256 de `evidencia.json` | Coincide exactamente con la huella solicitada. |
| Correspondencia del commit, base y ámbito de la evidencia con el registro | Correcta. |
| Recuento independiente de `tests.txt` | 30 suites, 284 pruebas, 0 omitidas, 0 fallos y 0 errores. |
| Consulta de las tres colas de revisión con Node 24.24.0 | Ejecutada. Codex y Google Antigravity pendientes para esta tarea. |
| Revisión estática de los seis archivos de producción modificados y dependencias relevantes | Ejecutada. |
| Contraste con el informe anterior de Codex | Ejecutado. |

El HEAD de la rama durante la revisión era `13855f620aec67dfded37a3d9f54f8868035ef1e`. El análisis se ha realizado sobre el commit solicitado mediante consultas directas a Git.

### 6.2. Evidencia aportada por el implementador

| Comprobación | Resultado aportado |
|---|---|
| `gradle testDebugUnitTest --rerun-tasks` | Salida 0. |
| Duración registrada | 119.144 ms. |
| Resultado del build de pruebas | `BUILD SUCCESSFUL`. |
| `SessionChangeSyncTest` | 9 pruebas. |
| `SyncRepositoryRoomTest` | 27 pruebas. |
| `PendingUploadQueueTest` | 11 pruebas. |
| `SyncWorkerRunnerTest` | 7 pruebas. |
| `SyncWorkerTest` | 3 pruebas. |
| `RecetasViewModelTest` | 27 pruebas. |
| Semgrep | 0 hallazgos. |
| TruffleHog | 3 coincidencias sin verificar, 0 verificadas y 0 bloqueantes según el informe. |

Las tres comprobaciones en emulador con respuesta retenida y las comprobaciones negativas comunicadas en el encargo constituyen evidencia aportada por el implementador. No las he reproducido independientemente.

La pasada en la que OkHttp rechazó la respuesta aceptada es compatible con el riesgo documentado de R6.

No considero demostrado que la versión anterior reprodujera R20 en emulador. La reproducción comunicada corresponde a la prueba automática.

### 6.3. No ejecutada directamente

- Compilación Android debug o release.
- Suite Gradle y pruebas instrumentadas.
- Pruebas sobre dispositivo físico.
- Emulador y servidor de pruebas.
- Reproducción dinámica de R23-R26.
- Semgrep y TruffleHog.
- Comprobación formal mediante `owasp-compliance-checker`, no disponible entre las herramientas de esta sesión. No emito un PASS de cumplimiento OWASP.
- Validación completa de autoría histórica, para respetar la restricción de no consultar informes ajenos.
- iOS, fuera de ámbito por decisión expresa.

No he modificado archivos, generado evidencia, realizado commits, lanzado subagentes ni consultado los informes de otros agentes sobre las tareas excluidas.

## 7. Decisión de la tercera ronda

| Asunto | Decisión |
|---|---|
| R14, R15, R17, R19, R20, R21 y R22 | Cerrados en sus escenarios originales. |
| R23 — Invalidación seguida de vaciado fallido | **Impide aprobar.** |
| R24 — Propietario desconocido en una actualización | **Impide aprobar.** |
| R25 — Escritura offline tardía tras sustituir Room | Requiere corrección o tratamiento explícito del riesgo antes de integrar. |
| R26 — Accesos solapados | Aplazable junto con R10, con alcance documentado. |
| R27 — Excepciones indiscriminadamente capturadas | Aplazable. |
| R16 — Agotamiento integrado | Reserva aplazable. |
| R6 | Sprint 2.2. |
| R10 y R18 | Sprint 6.2. |
| H25 y H27 | Exclusiones expresamente aceptadas. |

**No recomiendo integrar este commit en `main`.**

La corrección de R20 es válida. El problema restante es que la generación todavía puede cambiar sin que se haya sustituido el contenido de Room, y que la migración puede atribuir ese contenido a un servidor incorrecto.

Al tratarse de la tercera y última ronda, corresponde aplicar el procedimiento de `PENDIENTE_INTERVENCION_HUMANA` del apartado 4 de la gobernanza cuando se registre este veredicto. No procede una cuarta ronda ordinaria.

Recomiendo abrir una sucesora H para corregir R23 y R24, incorporar las regresiones correspondientes y resolver el alcance de R25. No he efectuado ninguna transición en el registro.

**Revisiones pendientes según el registro consultado:** esta revisión de Codex, todavía sin registrar, y la revisión independiente de Google Antigravity.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]
