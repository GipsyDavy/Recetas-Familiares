Commit: 101de8a9bb726a345178641abb371e678dd32dc6
Evidencia-SHA256: 85ea7e402edd89256df6c5abfdecd8da557d80131c6d70c52405a8800eb945df
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-favoritos-remarcados`  
**Ronda:** 1 de 3.  
**Ámbito:** corrección de la sincronización de Android, incluido el código heredado de las tres tareas sustituidas.

## 1. Decisión

R130, R131 y H130 quedan resueltos. No he identificado una regresión bloqueante introducida por la corrección actual.

He encontrado dos reservas sobre la cobertura de las pruebas y un riesgo de concurrencia anterior que conviene documentar con mayor alcance.

| Hallazgo | Severidad | Impide aprobar |
|---|---|---|
| R140. El simulador omite una transición real del servidor que distingue `>=` de `>` | Media | No |
| R141. La exclusión de marcas ambiguas omite también la comprobación de convergencia | Baja | No |
| R142. Un alta retrasada puede reaparecer después de borrarla, también fuera de favoritos | Media | No, anterior |

No exijo modificar el contrato, ampliar el esquema ni registrar las retiradas para aprobar esta corrección.

## 2. Hallazgos

### R140 — Media — La mutación de `>=` por `>` sí puede producir una diferencia observable

**Ubicación**

- `Repositories.kt:944-950`
- `FavoriteSyncSequencesTest.kt:408-416`
- `FavoriteRecipeService.java:56-66`
- `FavoriteRecipeEntity.java:114-130`

La interpretación de una de las cuatro mutaciones supervivientes necesita corregirse.

El servidor REST permite marcar un favorito que ya está activo. `FavoriteRecipeService.createFavorite()` recupera la fila existente y llama a `restore()` sin comprobar previamente si estaba borrada.

`restore()` incrementa la versión incluso cuando el favorito ya estaba activo.

En cambio, `Server.markAgain()` del simulador siempre retira primero el favorito activo y después lo recupera. Esto introduce una alternancia de estados que el servidor real no garantiza.

**Escenario concreto**

1. El favorito A está activo en versión 3.
2. Android lo quita y vuelve a marcarlo mediante otra fila C.
3. La subida no llega. Queda registrada para C la versión esperada 5.
4. Otro cliente realiza un POST REST para marcar A cuando ya estaba activo. A pasa a versión 4, todavía activo.
5. Ese cliente retira A. Queda borrado en versión 5.
6. Android descarga A.

El resultado depende de la comparación de `settledMarks`.

| Comparación | Resultado |
|---|---|
| `remote.syncVersion >= expected` | Descarta C y conserva la retirada remota en versión 5. |
| `remote.syncVersion > expected` | Conserva C pendiente y puede recuperar el favorito en versión 6 tras resolver el 409. |

He contrastado ambas transiciones mediante una simulación independiente en memoria, además de revisar el código del servidor.

**El código actual utiliza la comparación correcta.** El defecto está en considerar equivalente la mutación y en la representatividad del simulador.

**Propuesta mínima**

Añadir una prueba dirigida que reproduzca un POST REST sobre un favorito activo seguido de su retirada, con una marca local cuya versión esperada coincida exactamente con la versión remota borrada.

No es necesario incorporar esta transición a todas las secuencias combinatorias.

**Origen:** limitación del modelo de pruebas heredado. La justificación de equivalencia de la mutación corresponde a la validación actual.

**No impide aprobar.**

### R141 — Baja — `looksLikeOurLostMark` excluye más comprobaciones de las necesarias

**Ubicación:** `FavoriteSyncSequencesTest.kt:236-266`.

La ampliación aritmética de la exclusión resulta razonable. Si el favorito ya estaba activo, retirarlo y recuperarlo puede consumir dos versiones. Una operación ajena puede producir el mismo estado observable que la subida propia cuya respuesta se perdió.

El problema está en el alcance del `return`.

```kotlin
if (looksLikeOurLostMark()) return
```

Cuando se cumple la condición, tampoco se ejecutan las sincronizaciones finales ni las comprobaciones de los dos dispositivos y de la cola pendiente.

**Escenario concreto**

- Favorito activo en versión 3.
- Se quita, se vuelve a marcar y el envío no llega.
- Se retira también la nueva marca local.
- Otra persona retira y vuelve a marcar el favorito, dejándolo activo en versión 5.

La atribución de esa versión es ambigua. Sin embargo, todavía pueden verificarse propiedades independientes de quién realizó la última marca:

- Que Android y el servidor terminen mostrando el mismo estado.
- Que no queden operaciones pendientes después de la recuperación.
- Que sucesivas sincronizaciones estabilicen el resultado.

Actualmente, la exclusión también ocultaría una regresión que dejase los dos lados desincronizados o una cola que nunca se vaciase.

Además, la consulta busca cualquier `resultVersion` coincidente de la familia. En este simulador de una sola receta resulta suficiente, aunque convendría relacionarla con las marcas retiradas pendientes si se amplía el modelo.

**Propuesta mínima**

Ejecutar el final ambiguo y omitir únicamente la igualdad con la intención remota esperada. Mantener las comprobaciones de convergencia y ausencia de pendientes.

**Origen:** la exclusión existía anteriormente y esta tarea amplía los estados afectados.

**No impide aprobar.** No he demostrado una pérdida adicional causada por la ampliación.

### R142 — Media — El riesgo de altas retrasadas también afecta a despensa, notas y recetas

**Ubicación**

- `Repositories.kt:1324-1326, 1345, 1393`
- `Daos.kt:162-164, 337-339`
- `SyncService.java:394-396, 658-660, 988-990`

El riesgo documentado para una marca de favorito cuya petición llega después de su retirada tiene un equivalente en otras entidades.

**Escenario concreto**

1. Se crea un artículo de despensa S con versión local 0.
2. La subida sale del teléfono, pero se interrumpe la conexión antes de que el servidor procese la petición.
3. El usuario borra S.
4. La subida del borrado alcanza primero al servidor.
5. El servidor todavía desconoce S y devuelve una respuesta correcta sin ACK para esa fila.
6. Android ejecuta `forgetUnsentDeletes` y olvida el borrado.
7. La petición original llega después, crea S en versión 1 y una descarga posterior vuelve a mostrarlo.

El bloqueo por familia del servidor serializa las peticiones que ya han alcanzado el procesamiento correspondiente. No garantiza el orden de llegada de dos peticiones que han seguido caminos de red diferentes.

La misma limitación existe en otros tipos que olvidan borrados de altas desconocidas.

He comprobado que el código de `aea0fb2` ya olvidaba directamente las filas locales con versión 0 mediante `deleteRow`. Por tanto, el riesgo fundamental es anterior al rango revisado. La implementación actual mejora el caso habitual enviando el borrado.

**Propuesta mínima**

- Ampliar el residuo de `HANDOFF.md` para incluir estas entidades.
- Añadir una prueba dirigida de entrega invertida.
- Evaluar en una tarea posterior si merece la pena conservar temporalmente los borrados ambiguos o introducir una garantía de orden en el contrato.

**No impide aprobar esta tarea.** Resolver completamente este caso exige decidir cómo representar operaciones cuyo resultado y orden de llegada son desconocidos.

## 3. Resolución de los hallazgos anteriores

### R130 — Alta — Resuelto

**Ubicación:** `Repositories.kt:895-902, 944-961` y `ConcurrentEditSyncTest.kt:1511-1539`.

La modificación funcional desde `1b40d08` es la incorporación de `remote.deleted` a `settledMarks`.

He comprobado la secuencia original utilizando tres identificadores:

- A, favorito confirmado en versión 3.
- B, primera marca nueva cuyo envío no llega.
- C, segunda marca nueva cuyo envío llega y pierde la respuesta.

B y C pueden compartir la versión esperada 5.

Con el código actual:

1. La descarga protegida recibe A activo en versión 5.
2. La retirada local de A todavía impide incorporarlo directamente.
3. `settledMarks` conserva C porque A está activo.
4. La receta continúa marcada localmente.
5. La retirada con base antigua provoca el 409.
6. La recuperación incorpora A en versión 5.
7. `marksSatisfiedBy` descarta C dentro de la misma transacción.
8. La retirada de B no convierte A en un nuevo borrado.

| Estado | Código anterior | Commit revisado |
|---|---|---|
| Tras la descarga protegida | Desmarcado | Marcado |
| Tras recuperar el 409 | Retirada pendiente de A | A activo |
| Resultado remoto | Borrado, versión 6 | Activo, versión 5 |

La prueba dirigida comprueba el estado final del servidor, el identificador y la versión local, y la ausencia de pendientes.

La corrección es mínima y conserva el comportamiento necesario para R120.

### H130 — Baja — Resuelto

**Ubicación:** `ConcurrentEditSyncTest.kt:1541-1557`.

Cuando la sincronización siguiente se corta antes de completar la recuperación, la última marca local continúa activa.

La nueva prueba comprueba precisamente ese estado intermedio. El condicional añadido evita el descarte prematuro que provocaba la desaparición temporal del corazón.

### R131 — Media — Resuelto con reservas de cobertura

**Ubicación:** `FavoriteSyncSequencesTest.kt:47-51, 136-174, 177-234`.

El recorrido incorpora `TOGGLE_TWICE`, comprueba el estado visible después de cada paso y añade una segunda exploración de cuatro pasos.

| Recorrido | Tipos de paso | Secuencias por inicio | Cinco estados iniciales |
|---|---:|---:|---:|
| Tres pasos | 13 | 2.197 | 10.985 |
| Cuatro pasos | 9 | 6.561 | 32.805 |
| **Total lógico** | | **8.758** | **43.790** |

La cifra cuenta secuencias lógicas. La implementación comparte prefijos y reutiliza estados equivalentes mediante `seen`, por lo que no representa 43.790 ejecuciones completas e independientes desde cero.

Las pruebas dirigidas de R130 y H130 cubren el defecto que motivó R131 sin depender exclusivamente de esa reducción de estados.

La afirmación sobre la equivalencia de las cuatro mutaciones supervivientes necesita el matiz de R140. Esto no invalida la corrección de R131.

## 4. Revisión transversal del rango completo

### 4.1. Reconocimiento de cambios propios

**Ubicación:** `Repositories.kt:174-199, 219-247, 964-981`.

He comprobado los siguientes elementos:

- Orden fijo de campos por tipo de fila.
- Codificación con longitud explícita y representación diferenciada de `null`.
- Redondeo mediante `BigDecimal`, escala 3 y `HALF_UP`.
- Recorte ordinario compatible con `String.trim()` de Java.
- Inclusión de `recipeId` en la huella de las notas.
- Comparación de identificador, versión resultante y contenido.
- Tratamiento de las altas con base 0 frente a versiones remotas posteriores.

La estructura evita confundir contenidos por concatenaciones ambiguas o por diferencias habituales de representación decimal.

Sigue existiendo el residuo declarado cuando otra persona escribe exactamente el contenido esperado sobre la misma versión. El contrato actual no proporciona información suficiente para distinguir ambos autores.

También permanece H83, punto 2, respecto a textos opcionales constituidos exclusivamente por determinados espacios Unicode. El servidor emplea `isBlank()` antes de `trimToNull`, mientras que la huella utiliza el recorte de caracteres hasta U+0020.

No he encontrado una regresión adicional en esta parte.

### 4.2. Persistencia y limpieza de `sent_changes`

**Ubicación:** `Repositories.kt:916, 973-994, 1232-1248` y `Daos.kt:407-431`.

El comportamiento observado es coherente con la recuperación de respuestas perdidas:

| Situación | Tratamiento |
|---|---|
| Antes de subir | Registra las huellas en Room. |
| Corte de conexión o respuesta incierta | Conserva las huellas. |
| Rechazo HTTP explícito 4xx | Elimina únicamente las entradas incorporadas por ese intento. |
| Reintento de un envío anterior incierto | Conserva las entradas preexistentes. |
| Descarga con fila todavía pendiente | Mantiene la información necesaria para reconocerla. |
| Descarga con fila resuelta | `forgetSettled` permite eliminar la entrada. |

La inserción con `IGNORE` y la selección de los registros realmente insertados son importantes para evitar que un 409 posterior destruya la evidencia de una subida anterior cuya respuesta se perdió.

La limpieza normal se realiza durante la descarga. Si se guarda un ACK y falla la descarga posterior, pueden permanecer temporalmente huellas de filas ya confirmadas. No he demostrado que esto provoque una pérdida nueva con las versiones monotónicas revisadas.

### 4.3. Conflictos 409 y 400

**Ubicación:** `Repositories.kt:849-858, 1256-1291`.

En el 409:

- Se conserva el cursor cuando una descarga protegida ha omitido pendientes en conflicto.
- La recuperación contrasta las versiones enviadas con las descargadas.
- Se vuelve al principio si el cursor incremental no explica el conflicto.
- Se reconstruye el lote y se realiza un único reintento inmediato.

En el 400:

- Se descarga conservando los pendientes.
- Se reconstruye el lote tras retirar operaciones que ya no proceden.
- Solo se reintenta inmediatamente si la petición ha cambiado.

Las altas de versión 0 utilizan ahora una base explícita que permite distinguir el reenvío de una creación de una edición remota posterior.

El 403 sigue conservando los pendientes locales y permite descargar el estado remoto según las reglas existentes. La experiencia de usuario ante conflictos y operaciones definitivamente no autorizadas continúa siendo trabajo posterior.

### 4.4. Transacciones, sesión y cierre de la aplicación

**Ubicación:** `Repositories.kt:776-791, 861-918, 1087-1105, 1232-1248, 1315-1395, 1617-1633`.

He comprobado:

- Exclusión mutua de las sincronizaciones mediante `syncMutex`.
- Lectura conjunta de las colas en una transacción.
- Lectura y escritura del favorito dentro de la misma transacción.
- Registro persistente anterior a la subida.
- Reconciliación de ACK y lectura del estado actual en la misma transacción.
- Comprobación de sesión y generación de caché dentro de las operaciones relevantes.
- Conservación de la familia capturada durante la sincronización.
- Tratamiento de cancelación mediante `NonCancellable` en el tramo de envío y aplicación de la respuesta.

`NonCancellable` protege frente a la cancelación cooperativa. La terminación del proceso sigue dependiendo de lo que ya se haya confirmado en Room.

Permanecen los riesgos anteriores documentados:

- **R113, Alta.** Creación de notas y artículos sobre la familia activa al guardar. Debe resolverse antes de publicar Android.
- **R92.** Respuestas tardías de consultas independientes después del cierre de sesión.
- Pérdida de pendientes al abandonar una familia o cerrar sesión antes de completar la subida.

No considero estos riesgos corregidos ni aceptados por este veredicto.

### 4.5. Recetas borradas, contenido y notas

**Ubicación:** `Repositories.kt:877-916, 996-1000, 1087-1109, 1323-1339, 1387-1393`.

La separación entre `findPending` y `findUnconfirmed` mantiene el contenido pendiente de recetas cuyo borrado todavía puede rechazarse.

La liquidación de ingredientes y pasos se produce al confirmar el borrado de la receta, y la consulta de ingredientes para sugerencias excluye recetas borradas.

La reconciliación de notas compara la representación enviada sin receta cuando corresponde, conservando el vínculo local mientras el borrado permanece sin confirmar.

No he encontrado una regresión de H27, R35, H37, R71, R81, R91 o H102.

R112 continúa siendo un problema anterior de conservación individual de campos de ingredientes.

### 4.6. Migración Room 4 → 5

**Ubicación:** `AppContainer.kt:100-103, 128-134`, `RecetasDatabase.kt:14-20`, `UpgradeSyncTest.kt:199-231` y esquema `5.json`.

He comparado directamente los esquemas exportados.

| Comprobación | Resultado |
|---|---|
| Entidades en versión 4 | 10 |
| Entidades en versión 5 | 11 |
| Entidades anteriores modificadas | 0 |
| Nueva tabla | `sent_changes` |
| Columnas | `id`, `resultVersion`, `content`, `familyId` |
| Clave primaria | `id`, `resultVersion`, `content` |
| DDL y esquema exportado | Coinciden estructuralmente |
| Migración registrada en el constructor compartido | Sí |

La prueba de actualización utiliza el esquema histórico y conserva un artículo pendiente tras migrar y recuperar una respuesta perdida.

No he identificado un defecto de migración mediante inspección estática. Sigue pendiente comprobar una actualización real desde la aplicación 1.5.0 instalada.

### 4.7. Rendimiento

**Ubicación:** `Repositories.kt:929-949, 964-966, 988-994` y `Daos.kt:415-431`.

R66 continúa siendo pertinente.

`settledMarks` recorre las marcas pendientes para cada favorito descargado y, dentro de ese recorrido, filtra las entradas enviadas. En el peor caso, su coste depende del producto de las tres cantidades.

También permanecen las consultas por receta en `remarkedFavorites` y las búsquedas lineales de huellas.

La nueva condición `remote.deleted` se evalúa después de calcular `expected`, por lo que no evita ese trabajo para favoritos activos.

Como mejora posterior de bajo impacto, puede adelantarse la salida para favoritos activos y agrupar las versiones esperadas por identificador una vez por página.

No tengo mediciones que demuestren un problema perceptible con volúmenes familiares reales. **Considero razonable aplazar R66.**

## 5. Decisiones de diseño solicitadas

### No registrar las retiradas enviadas

La decisión sigue pareciéndome razonable para este alcance.

R130 queda corregido sin añadir estado persistente ni ampliar la migración. Registrar también retiradas aumentaría las combinaciones de recuperación, limpieza y rechazo que deben mantenerse.

El coste está documentado: una retirada ajena puede quedar anulada por el reintento de una marca local anterior que nunca llegó.

Mantendría ese residuo visible y reconsideraría la solución si se aborda conjuntamente el orden de entrega descrito en R142.

### Ampliación de `looksLikeOurLostMark`

La ampliación a dos versiones corresponde a una ambigüedad real cuando el favorito estaba inicialmente activo.

No he encontrado evidencia de que oculte otra pérdida determinada de la última intención local dentro del escenario declarado. Sí omite comprobaciones adicionales que pueden conservarse independientemente de la ambigüedad, como detalla R141.

### Mutaciones supervivientes

| Mutación | Valoración |
|---|---|
| `>=` por `>` en `settledMarks` | No equivalente en todos los comportamientos admitidos por el servidor. R140. |
| Incluir marcas retiradas en `settledMarks` | Sin diferencia adicional demostrada en esta revisión. |
| Incluir marcas retiradas en `marksSatisfiedBy` | Sin diferencia adicional demostrada en esta revisión. |
| Contar favoritos vivos pendientes en `unmarkedAfterwards` | Sin diferencia adicional demostrada en esta revisión. |

No considero demostrada la equivalencia universal de las otras tres mutaciones por el único hecho de que hayan sobrevivido.

## 6. Validación ejecutada

### Comprobaciones propias

- Inspección del rango Git `aea0fb2..101de8a` y de la corrección `1b40d08..101de8a`.
- Confirmación de que la corrección modifica un archivo de producción y dos archivos de pruebas.
- Comprobación de que el HEAD posterior `f8f2953` solo añade coordinación, relevo y evidencia respecto al commit revisado.
- Verificación independiente del SHA-256 de `evidencia.json` y de su correspondencia con el archivo versionado.
- Inspección de los flujos Android de persistencia, envío, descarga, recuperación, favoritos, contenido y formularios.
- Contraste con `SyncService`, `FavoriteRecipeService` y `FavoriteRecipeEntity` del backend.
- Comparación directa de los esquemas Room 4 y 5.
- Recuento independiente de `tests.txt`: **36 clases, 403 pruebas, 0 omitidas, 0 fallos y 0 errores**.
- Inspección de `scan.txt`.
- Simulación independiente en memoria de R130 y del contraejemplo de R140.
- `git diff --check` sobre el rango Android, sin incidencias.
- Consulta de las tres colas de revisión con Node 24.24.0.

### Evidencia aportada por el implementador

El archivo de evidencia identifica el commit solicitado, las 21 rutas Android y las tres tareas sustituidas.

| Validación | Evidencia disponible |
|---|---|
| `gradle testDebugUnitTest --rerun-tasks` | Código de salida 0, duración 212.618 ms |
| Pruebas Android | 403, sin fallos, errores ni omisiones |
| Semgrep | 0 hallazgos según `scan.txt` |
| TruffleHog | 3 URI de ejemplo sin verificar, 0 bloqueantes según `scan.txt` |
| APK de depuración | Declarada por el implementador |
| Mutaciones | 29 de 33 detectadas, según el implementador |
| Exploraciones de cinco y seis pasos | Declaradas por el implementador |
| Emulador API 33 | Evidencia anterior sobre `02c28a5` |

El resultado de las mutaciones requiere la precisión expuesta en R140.

### Limitación de gobernanza

`validate-review-ledger.mjs --authorship` se detuvo con `EPERM` al intentar crear un directorio temporal para comprobar el historial de fusiones. El entorno de solo lectura impide esa operación.

Las consultas de pendientes sí funcionaron. El registro mantiene esta tarea en `VALIDADA`, con Codex y Google Antigravity pendientes de revisión.

## 7. Validación no ejecutada

- Gradle, por restricción expresa del encargo.
- Compilación de APK de depuración o release.
- Ejecución propia de Robolectric, Room o las 403 pruebas.
- Ejecución de las mutaciones originales.
- Exploraciones combinatorias adicionales de cinco, seis o siete pasos.
- Pruebas sobre emulador, teléfono físico o servidor de pruebas.
- Actualización desde una instalación real de Android 1.5.0.
- Mediciones de rendimiento con grandes colas pendientes.
- Semgrep y TruffleHog propios.
- Comprobación automatizada completa de OWASP. `owasp-compliance-checker` no está disponible en este entorno. Se aplicaron los criterios pertinentes de `owasp-security` al análisis de sesión, familia, persistencia y entradas. No se declara un PASS automatizado.
- Gate de integración.
- iOS, excluido expresamente.

No he modificado archivos, creado commits ni lanzado subagentes.

## 8. Cierre

**No quedan bloqueantes de corrección identificados en esta revisión.**

Recomiendo conservar la implementación y registrar R140, R141 y R142 para seguimiento. R140 merece una prueba dirigida especialmente por su bajo coste y porque corrige una afirmación de equivalencia demasiado amplia.

R113 mantiene su prioridad previa a la publicación de Android. Los demás riesgos anteriores continúan sujetos a sus tareas correspondientes.

Queda pendiente la revisión independiente de Google Antigravity y el cumplimiento de las condiciones de gobernanza para la integración. Este informe no autoriza la fusión ni supone aceptación de los riesgos pendientes.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
