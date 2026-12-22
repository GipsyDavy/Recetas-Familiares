Commit: 5a727b27881e5c22b5f75e3daf4b962fefbf967c
Evidencia-SHA256: e05e7f787915fe0bcfb6ba4693f36ac1b7f2cfe4b1e066bd7baedb3f753e4bb3
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-subida-y-sesion`  
**Ronda:** 2 de 3.  
**Ámbito:** corrección y sincronización Android.  
**Modalidad:** revisión estática independiente, exclusivamente en lectura.

El host identifica la familia GPT-6, pero no permite confirmar el identificador exacto del modelo ni el esfuerzo efectivo.

## 1. Resumen ejecutivo

La corrección principal de R17 funciona para la caducidad automática ordinaria, tanto si el ACK llega antes de volver a identificarse como si llega después.

R14 y R15 siguen corregidos en los escenarios que motivaron ambos hallazgos.

**Permanece un bloqueante.** El cambio de servidor sin sesión incrementa `cacheGeneration` aunque conserve Room. Si la persona vuelve al servidor original antes de recibir el ACK, puede perder una edición posterior mediante el mismo mecanismo de R17.

También persiste una carrera de severidad baja en R19. Se compara la petición reconstruida después del 400, pero la segunda subida vuelve a consultar Room. La petición comparada y la enviada pueden diferir.

La evidencia aportada coincide con el commit solicitado y registra 279 pruebas sin fallos.

## 2. Estado de los hallazgos anteriores

Las referencias de producción son relativas a `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`. Las pruebas pertenecen a la ruta equivalente de `src/test/java/`.

| ID | Estado | Prueba en el código |
|---|---|---|
| R1 | PARCIAL | `data/repository/Repositories.kt:702-713,788-790,1033-1042,1104-1106`. Se comprueban persona y generación, incluida la aplicación transaccional de respuestas. Persisten R10 y la variante de R17 descrita abajo. |
| R6 | ABIERTO | `ui/RecetasViewModel.kt:710-725`, `sync/SyncWorker.kt:47-55`, `Repositories.kt:176-187,1040-1043`. La escritura y el encolado siguen separados. La pérdida efectiva de una respuesta aceptada permanece pendiente del sprint 2.2. |
| R7 | PARCIAL | `SessionChangeSyncTest.kt:55-172`, `SyncRepositoryRoomTest.kt:192-395`, `PendingUploadQueueTest.kt:162-231`, `SyncWorkerTest.kt:26-56`. Mejora sustancial de cobertura. Faltan la variante de servidor, el agotamiento integrado y algunos cruces entre operaciones. |
| R10 | ABIERTO | `data/remote/AuthInterceptor.kt:15-24`, `TokenRefreshAuthenticator.kt:43-51`, `Repositories.kt:1033-1042`. La selección efectiva de credenciales sigue separada temporalmente de la comprobación del lote. Anterior a esta tarea. |
| R14 | CERRADO | `core/SessionStore.kt:116-141`, `ui/RecetasViewModel.kt:227-253`, `Repositories.kt:1104-1106`, `SessionChangeSyncTest.kt:115-127`. El cierre explícito invalida las respuestas anteriores antes del vaciado. |
| R15 | CERRADO | `Repositories.kt:1064-1083`, `SyncRepositoryRoomTest.kt:299-323`. La descarga que elimina el elemento inválido permite subir el resto inmediatamente, independientemente del contador previo de WorkManager. |
| R16 | PARCIAL | `PendingUploadQueueTest.kt:223-231,245-249,297-304`, `SyncWorkerTest.kt:35-56`. Se verifica el límite del trabajador y, separadamente, la cola después de un éxito simulado. |
| R17 | **PARCIAL** | `SessionStore.kt:116-141`, `Repositories.kt:711-713,1104-1106`, `SessionChangeSyncTest.kt:88-113`. Corregida la caducidad ordinaria. Queda la invalidación sin vaciado del hallazgo R20. |
| R18 | ABIERTO | `Repositories.kt:475-494,604-610`. Las descargas directas de recetas y despensa siguen escribiendo sin comprobar la generación dentro de la transacción. Preexistente y aplazado al sprint 6.2. |
| R19 | PARCIAL | `Repositories.kt:922-1014,1020-1034,1076-1079`, `SyncRepositoryRoomTest.kt:325-358`. Corregido el falso cambio por `updatedAt`. Persiste una segunda lectura independiente antes del envío. |

## 3. Hallazgos nuevos y residuales

### R20 — Bloqueante — Cambiar de servidor sin sesión puede reproducir la pérdida de R17

**Origen:** variante residual de R17 en la implementación de esta ronda.

**Archivos afectados**

- `ui/RecetasViewModel.kt:343-368,371-390`
- `core/SessionStore.kt:116-141`
- `data/repository/Repositories.kt:310-320,711-713,771-779,1104-1106`
- `ui/RecetasViewModelTest.kt:110-123`

#### Escenario concreto

Una persona tiene pendiente una modificación de despensa en el servidor A.

| Paso | Operación | Room | Generación |
|---|---|---|---|
| 1 | Se guarda cantidad 5 sobre versión 1. | 5, versión `-1` | G |
| 2 | El servidor acepta la subida y retiene la respuesta. | 5, versión `-1` | G |
| 3 | La persona modifica la cantidad a 7 durante la subida. | 7, versión `-1` | G |
| 4 | Caduca automáticamente la sesión. | 7, versión `-1` | G |
| 5 | Desde la pantalla de acceso cambia el servidor a B. | 7, versión `-1` | G+1 |
| 6 | Vuelve al servidor A sin haber iniciado sesión en B. | 7, versión `-1` | G+2 |
| 7 | Inicia sesión con la misma cuenta en A. | 7, versión `-1` | G+2 |
| 8 | Llega el ACK original, correspondiente a la versión 2. | Se descarta | G+2 |
| 9 | La siguiente subida envía cantidad 7 con base 1. | Conflicto 409 | G+2 |
| 10 | La recuperación aplica la versión remota. | **5, versión `2`** | G+2 |

Se pierde la cantidad 7 aunque el servidor haya entregado correctamente el ACK original.

La secuencia puede producirse, por ejemplo, al corregir una URL introducida equivocadamente en la pantalla de acceso.

#### A. La aplicación permite cambiar el servidor durante la caducidad

`RecetasViewModel.kt:125-138` devuelve la interfaz al estado sin sesión cuando el autenticador limpia las preferencias.

`RecetasApp.kt:225-258` permite guardar la URL desde la pantalla de acceso, incluyendo el flujo de recuperación de contraseña.

No hace falta completar un acceso al servidor intermedio.

#### B. Se invalida la generación conservando Room

`RecetasViewModel.kt:364-367`:

```kotlin
} else if (before != normalized) {
    container.sessionStore.invalidateCache()
}
```

La misma decisión aparece en `RecetasViewModel.kt:387-390`.

`SessionStore.kt:125-128` incrementa incondicionalmente el contador.

El comentario de `SessionStore.kt:116-119` define la generación como identidad del contenido de Room. Estas dos llamadas rompen esa correspondencia.

#### C. Volver a entrar conserva las filas anteriores

`Repositories.kt:312-317` solo fuerza el vaciado cuando existe `pendingWipe` o cambia la persona conocida.

En la secuencia descrita no ocurre ninguna de las dos circunstancias.

Se conserva, por tanto, la edición con base antigua.

#### D. La respuesta válida se descarta definitivamente

`Repositories.kt:712-713`:

```kotlin
private fun acceptsAcks(session: SyncSession): Boolean =
    sessionStore.cacheGeneration == session.cacheGeneration &&
        sessionStore.userId.let {
            it == null || it == session.userId
        }
```

En el paso 8 coincide la persona y Room conserva la edición. Sin embargo, la generación ha cambiado.

`Repositories.kt:1106` abandona la reconciliación.

#### E. El 409 elimina la edición posterior

`Repositories.kt:771-779` recupera el conflicto con `protectPending = false`.

En `Repositories.kt:178-187`, cuando la base local difiere de la versión remota, se selecciona la fila remota durante la recuperación:

```kotlin
base == remote.syncVersion -> null
recovering -> remote
```

Es el mismo mecanismo de pérdida documentado en R17.

#### Diferencia respecto a R6

En R6 la respuesta aceptada no llega al cliente.

En R20 la respuesta llega y el cliente decide descartarla, aunque se encuentre nuevamente ante la misma cuenta, el mismo servidor y el mismo contenido local.

La corrección pertenece al alcance de esta tarea.

#### Propuesta mínima

Separar explícitamente la identidad del contenido de Room de la selección temporal del servidor.

- Vincular el contenido conservado a su servidor de origen.
- Mantener la generación mientras se conserve efectivamente ese contenido.
- Permitir reconciliar el ACK correspondiente a ese contenido cuando se vuelva al origen válido.
- Impedir que el contenido conservado se utilice en otro servidor hasta resolver la transición de propietario y origen.
- Incrementar la generación cuando realmente se sustituya o invalide el contenido local.

Una alternativa de menor complejidad sería impedir el cambio efectivo de servidor mientras exista una subida pendiente de reconciliación, siempre que se gestione también su finalización por error.

Eliminar simplemente las dos llamadas a `invalidateCache()` dejaría incompleta la protección frente al cambio de servidor.

#### Prueba de regresión requerida

Extender `SessionChangeSyncTest` con la secuencia de respuesta retenida, edición concurrente, caducidad, cambio A → B → A y nueva entrada de la misma persona.

| Comprobación | Resultado esperado |
|---|---|
| Primera petición | Base 1, cantidad 5 |
| Contenido conservado al volver a A | Cantidad 7 |
| Fila después del ACK | Base pendiente `-2`, cantidad 7 |
| Segunda petición | Base 2, cantidad 7 |
| Estado confirmado | Versión 3, cantidad 7 |
| Borrados involuntarios | Ninguno |
| Pendientes finales | Ninguno |

Añadir también un caso en el que se complete realmente el acceso a otro servidor, verificando el tratamiento del contenido anterior.

**Decisión: impide aprobar.**

---

### R21 — Baja — La petición comparada tras el 400 puede diferir de la enviada

**Origen:** carrera residual de R19. La doble lectura ya existía en la ronda anterior.

**Archivo:** `data/repository/Repositories.kt:1020-1034,1076-1079`.

La corrección compara correctamente el DTO de envío:

```kotlin
pushRequestFor(readPendingBatch(familyId)) != pushRequest
```

Después invoca:

```kotlin
pushThenPullLocked(familyId, session, secondTry = true)
```

Esta segunda llamada vuelve a ejecutar:

```kotlin
val batch = readPendingBatch(familyId)
```

El mutex serializa las sincronizaciones, pero las ediciones locales pueden ejecutarse entre ambas transacciones.

#### Escenario concreto

1. El servidor rechaza la petición P mediante un 400.
2. Durante la recuperación se modifica una fila y se obtiene una petición Q.
3. La comparación confirma que Q es distinta de P.
4. Antes de la segunda lectura, otra edición devuelve la fila a su contenido inicial.
5. La segunda subida reconstruye P y vuelve a transmitirla.

También puede cambiar la familia activa durante la segunda lectura, después de la comprobación de `1076`.

El límite de `secondTry` evita una recursión ilimitada. No he encontrado evidencia de que esta circunstancia produzca por sí sola una pérdida de datos.

#### Propuesta mínima

Preparar una sola vez el lote candidato y su DTO tras la recuperación.

Utilizar esa misma pareja para comparar, enviar y reconciliar, manteniendo las comprobaciones de sesión y familia inmediatamente anteriores al envío.

Como alternativa, trasladar la comparación con la petición rechazada al punto donde se construye la petición definitiva de la segunda subida.

**Decisión:** aplazable. No bloquea por sí mismo.

---

### R22 — Baja — La prueba de cambio de servidor no representa una ida y vuelta real

**Origen:** prueba nueva de esta ronda.

**Archivo:** `ui/RecetasViewModelTest.kt:110-123`.

La prueba configura una lectura constante:

```kotlin
every { container.serverUrlStore.baseUrl } returns
    "https://antes.example.test/"
```

Después guarda otra URL y vuelve a guardar la inicial.

La segunda llamada sigue leyendo la URL inicial proporcionada por el mock. En consecuencia, la aserción de una sola invalidación verifica el caso de guardar un valor coincidente con el original simulado.

No demuestra el comportamiento de un almacén que haya persistido efectivamente ambos cambios.

Tampoco comprueba las consecuencias sobre los ACK, las versiones pendientes o la conservación de ediciones.

#### Propuesta mínima

Utilizar un `ServerUrlStore` real con preferencias de prueba o un mock con estado mutable que refleje las escrituras.

Separar los escenarios de:

- Guardar dos veces la misma URL.
- Cambiar de A a B sin sesión.
- Cambiar de A a B y regresar a A.
- Recibir una respuesta retenida durante esas transiciones.

**Decisión:** defecto de cobertura. La prueba de regresión asociada a R20 debe acompañar su corrección.

## 4. Comprobaciones específicas

### 4.1. R17 — Caducidad automática ordinaria

La nueva separación entre `clear()` e `invalidateCache()` corrige el escenario original.

`TokenRefreshAuthenticator.kt:36,53,68,73,80` limpia la sesión sin vaciar Room.

`SessionStore.kt:130-141` conserva la última persona conocida y el estado de vaciado pendiente, sin incrementar la generación.

`Repositories.kt:711-713` permite reconciliar la respuesta cuando la generación coincide y la persona sigue siendo la misma o todavía no existe sesión.

La reconciliación de `Repositories.kt:210-229` conserva una edición posterior aplicándole la nueva versión base.

| Momento de llegada del ACK | Evaluación |
|---|---|
| Antes de caducar | Correcto. |
| Después de caducar, sin nueva sesión | Correcto. |
| Después de volver a entrar la misma persona | Correcto. |
| Después de entrar otra persona y vaciar Room | Se descarta correctamente. |
| Después del cierre explícito y nueva entrada | Se descarta correctamente. |
| Después de cambiar de servidor sin sustituir Room y regresar | R20. |

Las dos primeras pruebas de `SessionChangeSyncTest.kt:88-113` comprueban las secuencias principales de caducidad.

La aserción de `SessionChangeSyncTest.kt:169-172` verifica expresamente las bases 1 y 2, la cantidad final 7, la versión 3 y la ausencia de pendientes.

Es evidencia adecuada para el defecto original.

### 4.2. R14 — Cierre explícito y vaciado de Room

He localizado las dos vías de vaciado de producción relevantes:

| Entrada | Invalidación | Vaciado |
|---|---|---|
| Cierre explícito, eliminación de cuenta y cambio de servidor con sesión | `RecetasViewModel.kt:248-249` | `RecetasViewModel.kt:250-253` |
| Cambio de persona o `pendingWipe` durante el acceso | `Repositories.kt:312-314` | `Repositories.kt:315`, `AppContainer.kt:75-79` |

En el flujo ordinario, ambas invalidan antes del vaciado.

Además, `RecetasViewModel.kt:210-213` espera la finalización del vaciado anterior antes de efectuar un nuevo acceso desde esa instancia del ViewModel.

La comprobación de `acceptsAcks()` se encuentra dentro de la transacción de Room, en `Repositories.kt:1104-1106`.

Esto mantiene la protección frente al borrado involuntario que motivó R14.

La prueba de `SessionChangeSyncTest.kt:115-127` verifica que no se genera una segunda petición de borrado y que Room queda vacía.

**R14 permanece cerrado para el escenario revisado.**

### 4.3. Aplicación de ACK sin sesión

En los flujos ordinarios examinados, aceptar la respuesta durante la caducidad automática conserva la edición y su base correcta.

Las condiciones que sustentan esta conclusión son:

- La generación continúa coincidiendo.
- El vaciado explícito la invalida antes de ejecutarse.
- El acceso de otra persona fuerza el vaciado antes de publicar la nueva sesión.
- La reconciliación se realiza dentro de una transacción.

No he encontrado otro bloqueante específico causado directamente por permitir `userId == null` en los escenarios ordinarios de esta ronda.

Esta conclusión está limitada a dichos flujos. No equivale a certificar todos los cruces posibles entre operaciones de autenticación concurrentes.

### 4.4. Descargas y cursor

`SessionStore.kt:87-91` protege la escritura del cursor mediante sincronización y comprueba la generación y la existencia de una persona identificada.

`SessionStore.kt:125-141` utiliza el mismo monitor para invalidar y limpiar.

`Repositories.kt:788-790` comprueba la sesión dentro de la transacción que aplica cada página.

El cursor continúa almacenándose por familia.

Hay una precisión importante respecto a la descripción del cambio. En `Repositories.kt:736-741`, `api.pullSync()` se ejecuta antes de comprobar la vigencia de la sesión dentro de `applyPullPage()`.

Por tanto, el código impide aplicar una página obsoleta en los escenarios cubiertos, pero no garantiza que nunca se llegue a solicitar esa página.

Lo mantengo dentro de las reservas de R1 y R10. No constituye un bloqueante nuevo independiente.

### 4.5. R15 y R19 — Recuperación del 400

| Secuencia | Comportamiento |
|---|---|
| 400 y descarga que retira el elemento inválido | Segunda subida con los elementos válidos. |
| 400 y cambio exclusivo de `updatedAt` | No se repite internamente. |
| 400 y descarga fallida | Se conserva el rechazo original. |
| 400 y cambio de familia durante la descarga | No se repite internamente. |
| 400 y ningún pendiente restante | La segunda llamada termina sin enviar. |
| 400 seguido de otro 400 | Sin tercera subida interna. |
| 409 seguido de otro 409 | Sin tercera subida interna. |
| 403 | Descarga de recuperación y propagación del rechazo. |
| Cambio concurrente entre comparación y segunda lectura | R21. |

La extracción de `pushRequestFor()` soluciona la diferencia basada exclusivamente en metadatos locales.

El DTO de envío es una `data class`, según `data/remote/dto/ApiDtos.kt:384`.

La comparación mantiene la sensibilidad al orden de las listas. Varias consultas DAO carecen de orden explícito, por ejemplo `Daos.kt:119-123`. Es una reserva adicional si se pretende garantizar equivalencia semántica independientemente del orden.

### 4.6. Cancelación

`Repositories.kt:1036-1048,1086-1087` mantiene el tramo de envío y aplicación del ACK bajo `NonCancellable`.

La comprobación `ensureActive()` se ejecuta tras el éxito y antes de procesar los errores ordinarios.

`SyncRepositoryRoomTest.kt:360-383` verifica la cancelación durante una subida que termina mediante:

- HTTP 409.
- HTTP 400.
- `IOException`.

Comprueba que se propaga `CancellationException` y que no se solicita ninguna descarga de recuperación.

La prueba es pertinente y cubre la omisión anterior.

La protección frente a la cancelación de la corrutina sigue sin resolver una respuesta efectivamente perdida, que corresponde a R6.

### 4.7. Cola, reintentos y duplicados

`SyncWorker.kt:47-55` mantiene la política de sustitución del trabajo pendiente y continuación detrás del trabajo en ejecución.

`SyncWorker.kt:81-99` limita los reintentos de la subida inmediata y diferencia los rechazos HTTP de los fallos transitorios.

`Repositories.kt:695-696` mantiene un mutex compartido por las sincronizaciones de la instancia.

`RecetasViewModel.kt:710-725` compara los pendientes mediante conjuntos de `PendingRow`.

No he encontrado una recursión ilimitada en las recuperaciones examinadas.

El límite de cinco reintentos está comprobado directamente en `SyncWorkerTest.kt:35-42`. El comportamiento posterior de la cola se comprueba mediante un trabajador sustituto en `PendingUploadQueueTest`.

Por ese motivo, R16 continúa parcial.

## 5. Evaluación de las pruebas nuevas

| Prueba | Qué demuestra | Límite |
|---|---|---|
| `SessionChangeSyncTest:90-100` | Caducidad y nueva entrada antes del ACK, conservando la edición posterior. | API simulada. |
| `SessionChangeSyncTest:103-113` | ACK recibido sin sesión y posterior nueva entrada. | No ejecuta el autenticador HTTP real. |
| `SessionChangeSyncTest:116-127` | El cierre y vaciado evitan el borrado involuntario posterior. | Reproduce manualmente la secuencia del ViewModel. |
| `SessionChangeSyncTest:131-141` | La respuesta anterior no repuebla Room tras cambiar de persona. | No cubre accesos simultáneos. |
| `SessionChangeSyncTest:145-158` | Rechazo de un cursor antiguo tras el cambio de generación. | La primera escritura sin sesión no se comprueba inmediatamente. |
| `SyncRepositoryRoomTest:327-335` | Un cambio exclusivo de fecha local no provoca una repetición interna. | No cubre cambios entre ambas lecturas. |
| `SyncRepositoryRoomTest:338-346` | Sin recuperación completada no hay una segunda subida interna. | Correcta para ese escenario. |
| `SyncRepositoryRoomTest:349-358` | Un cambio de familia durante el pull evita el reintento interno. | No cubre el cambio posterior a la comparación. |
| `SyncRepositoryRoomTest:361-383` | Cancelación durante errores de subida. | Correcta para los errores probados. |
| `RecetasViewModelTest:96-108` | Orden de cierre, invalidación y vaciado. | Verificación sobre mocks. |
| `RecetasViewModelTest:112-123` | Invocación de la invalidación al guardar otra URL. | R22. |
| `AuthRepositoryUserChangeTest:71-82` | Orden invalidación → vaciado → nueva sesión. | Verificación sobre mocks. |

### Precisión sobre el test del cursor

En `SessionChangeSyncTest.kt:149-153` se intenta escribir el cursor sin sesión y después se ejecuta `logOut()` antes de comprobar el resultado.

Ese cierre vuelve a limpiar las preferencias. Por tanto, la prueba podría continuar pasando si desapareciera exclusivamente la comprobación `userId == null` de `setLastSyncTime()`.

La mejora mínima sería añadir una aserción inmediatamente después de la línea 150.

Es una reserva de cobertura, sin defecto funcional demostrado en la implementación actual.

## 6. Validación

### 6.1. Ejecutada directamente

| Comprobación | Resultado |
|---|---|
| Lectura del commit solicitado | Correcta. |
| Comparación de `diff-tarea.patch` con Git | Coincide tras normalizar saltos de línea y extremos. |
| Comparación de `diff-ronda.patch` con Git | Coincide con la misma normalización. |
| Rango Android completo | 18 archivos, 1.385 inserciones y 68 eliminaciones. |
| Rango Android de esta ronda | 12 archivos, 399 inserciones y 53 eliminaciones. |
| `git diff --check` de ambos rangos Android | Código de salida 0 en ambos. |
| Comparación Android entre el commit solicitado y `HEAD` | Sin diferencias. |
| SHA-256 de `evidencia.json` | Coincide con la huella solicitada. |
| Identidad del objeto Git de la evidencia y la copia aportada | Coincide. |
| Base, commit validado y huella del registro | Coinciden. |
| Consulta de las tres colas | Ejecutada con Node 24.24.0. |
| Recuento independiente de `tests.txt` | 279 pruebas, 0 omitidas, 0 fallos y 0 errores. |
| Revisión estática de sincronización, generación, vaciado, cursor, recuperación y cancelación | Ejecutada. |
| Contraste con el informe anterior de Codex | Ejecutado. |

El `HEAD` disponible durante la revisión era `77c3a7ae0d7688835cb1c2d4995dc51255b87bf9`. La comparación confirma que sus fuentes Android coinciden con las del commit sometido a revisión.

No se ejecutaron `fetch` ni `pull` por la restricción expresa de solo lectura.

### 6.2. Evidencia aportada por el implementador

| Comprobación | Resultado aportado |
|---|---|
| `gradle testDebugUnitTest --rerun-tasks` | Salida 0. |
| Duración registrada | 116.671 ms. |
| Resultado del build de pruebas | `BUILD SUCCESSFUL`. |
| Pruebas totales | 279. |
| `SessionChangeSyncTest` | 5 pruebas. |
| `SyncRepositoryRoomTest` | 25 pruebas. |
| `PendingUploadQueueTest` | 11 pruebas. |
| `SyncWorkerRunnerTest` | 7 pruebas. |
| `SyncWorkerTest` | 3 pruebas. |
| `RecetasViewModelTest` | 28 pruebas. |
| Semgrep | 0 hallazgos. |
| TruffleHog | 3 coincidencias sin verificar, 0 bloqueantes según el informe. |

Las comprobaciones en emulador con respuesta retenida y los seis fallos previos a la corrección constan como evidencia comunicada en el encargo. No los he reproducido independientemente.

### 6.3. No ejecutada directamente

- Suite Gradle.
- Compilación limpia `assembleDebug`.
- Compilación release.
- Emulador y dispositivo físico.
- Reproducción dinámica de R20 y R21.
- Semgrep y TruffleHog.
- Comprobación completa de cumplimiento OWASP.
- Validación integrada del agotamiento de WorkManager.
- iOS, excluido expresamente.

No atribuyo un resultado favorable independiente a ninguna de estas comprobaciones.

## 7. Decisión de la segunda ronda

| Asunto | Decisión |
|---|---|
| R14 — Borrado involuntario tras cierre explícito | Corregido. |
| R15 — Recuperación del 400 con lote válido restante | Corregido. |
| R17 — Caducidad automática ordinaria | Corregida en los escenarios originales. |
| **R20 — Pérdida de edición al cambiar de servidor sin sustituir Room y regresar** | **Impide aprobar.** |
| R19/R21 — Diferencia entre petición comparada y enviada | Aplazable. |
| R22 — Simulación incompleta del cambio de servidor | Incorporar a la regresión de R20. |
| Comprobación inmediata del cursor sin sesión | Mejora de cobertura. |
| R16 — Agotamiento integrado | Reserva aplazable. |
| R6 — Respuesta efectivamente perdida | Sprint 2.2. |
| R10 y R18 | Sprint 6.2. |
| H25 y H27 | Exclusiones expresamente aceptadas. |

**Bloqueantes identificados en esta revisión: 1.**

**Siguiente acción recomendada:** corregir R20 y añadir su prueba de regresión antes de solicitar la tercera ronda. Conviene aprovechar esa corrección para eliminar la doble lectura de R21, aunque no constituye una condición independiente de aprobación.

Queda pendiente la revisión independiente de Google Antigravity según la cola consultada. No he leído sus informes.

No he modificado archivos, creado commits ni lanzado subagentes.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
