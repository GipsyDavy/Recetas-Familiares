Commit: 5d2a2772b15d804d39e3ffa2bcc338eff1942e29
Evidencia-SHA256: 7ddd8f7e75766cc1267fbea2b3eb7954b4800d4a4850472a56f1df62a3706eba
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 3 de 3. Revisión independiente de corrección, exclusivamente en lectura.**

He identificado dos escenarios de pérdida de cambios en favoritos. R100 deja abierta una variante de R90. R101 afecta al mecanismo incorporado para corregirlo. Ambos impiden aprobar.

Los escenarios se fundamentan en el código del commit y en el comportamiento del servidor. No los he ejecutado contra Android ni contra el backend.

## 1. Hallazgos

### R100 — Alta — Una marca pendiente puede recuperar un favorito que otra persona quitó después, aunque la descarga previa conociera el favorito activo

**Ubicación**

- `Repositories.kt:895-901`, `939-945`, `972-978`, `1194-1202`.
- `Daos.kt:296-305`.
- `SyncService.java:910-959`.
- `FavoriteRecipeEntity.java:114-130`.

**Origen.** Variante de R90 que la corrección de esta ronda deja abierta. La descarga previa introduce un estado que `remarkedFavorites` no contempla.

**Escenario concreto**

1. Android conoce el favorito `F`, retirado en v2.
2. A marca la receta sin conexión. Android crea `G`, activo y con versión 0.
3. Antes de que Android sincronice, B vuelve a marcar esa receta. El servidor recupera `F` en v3.
4. La descarga previa de Android recibe `F` activo en v3.
5. `settledMarks` todavía no descarta `G`, porque nunca se ha enviado.
6. Room conserva temporalmente `F` activo en v3 y `G` activo en v0.
7. `remarkedFavorites` consulta `findRemoved`. Como `F` ahora está activo, la consulta no lo devuelve. Si no existen otros favoritos descartados de esa receta, no se registra ninguna versión esperada para `G`.
8. Android envía `G`.
9. El servidor encuentra `F` activo. Devuelve `F` en v3 y el descarte de `G`, sin incrementar la versión de `F`.
10. Se pierde la respuesta.
11. B quita el favorito. El servidor deja `F` borrado en v4.
12. Android vuelve a sincronizar. La descarga previa recibe `F` borrado en v4.
13. `settledMarks` encuentra `expected == null`, por lo que conserva `G`.
14. Android vuelve a enviar `G`. El servidor recupera `F` en v5.

**Resultado.** Se pierde la retirada posterior de B. El favorito termina marcado en ambos lados.

| Momento | Servidor | Room | Versión esperada para G |
|---|---|---|---|
| Antes de sincronizar | F activa v3 | F retirada v2, G activa v0 | Ninguna |
| Tras descarga previa | F activa v3 | F activa v3, G activa v0 | Ninguna |
| Respuesta perdida | F activa v3 | F activa v3, G activa v0 | Ninguna |
| B retira | F retirada v4 | F activa v3, G activa v0 | Ninguna |
| Reintento | F activa v5 | F activa v5 | — |

Este recorrido es distinto del residuo declarado en `HANDOFF.md:49-50`. El favorito ya existía y la marca de B ocurrió **antes de la descarga previa**. Android llegó a conocer la versión pertinente.

Tampoco requiere desfase de relojes ni una intervención simultánea durante el envío.

**Propuesta mínima**

Cuando una marca nueva encuentre un favorito activo y confirmado de la misma receta con otro identificador, reconciliarla con ese favorito antes de enviarla, siempre que no exista una retirada pendiente que deba procesarse primero.

Si se mantiene el envío, registrar como resultado esperado la versión activa conocida que devolverá el servidor sin incrementarla.

Preservar la distinción entre una marca ya satisfecha y una nueva marca deliberada posterior.

**Prueba necesaria**

Añadir el siguiente recorrido a `ConcurrentEditSyncTest.kt` o al modelo de secuencias.

```text
F retirada v2
A marca G sin conexión
B recupera F v3
Descarga previa de A recibe F activa v3
Subida de G aceptada, respuesta perdida
B retira F v4
A sincroniza dos veces
```

Comprobar que `F` permanece retirada en v4, sin pendientes y sin restauración a v5.

**Impide aprobar.**

### R101 — Alta — Una marca creada entre la comprobación previa y la lectura del lote puede descartarse sin haber llegado al servidor

**Ubicación**

- `Repositories.kt:939-945`, `957-978`, `1071-1088`, `1194-1202`, `1591-1606`.
- `Daos.kt:300-305`.
- `SyncRepositoryTest.kt:693-697`.

**Origen.** Regresión introducida por la corrección de la ronda 2. La fiabilidad de `settledMarks` depende de que exista una descarga previa para las marcas incluidas en el lote. Actualmente esa condición no está garantizada.

La comprobación y la captura del lote son operaciones independientes.

```kotlin
val marks = retry == null &&
    database.favoriteRecipeDao().findPendingCreate(familyId).isNotEmpty()

if (marks && !pullOnce(...)) return

val batch = retry ?: readPendingBatch(familyId)
```

`syncMutex` serializa sincronizaciones. Las modificaciones de `FavoriteRepository.toggle` pueden ejecutarse entre esas dos lecturas.

**Escenario concreto**

1. Android conserva `F` retirado en v2.
2. Mientras Android está desconectado, B marca y vuelve a quitar el favorito. El servidor queda en v4, retirado.
3. B ya no vuelve a modificarlo.
4. Comienza una sincronización de Android. `findPendingCreate` devuelve vacío.
5. Antes de que `readPendingBatch` capture el lote, A marca la receta. Se crea `G` en v0.
6. El lote incluye `G`, pero se ha omitido la descarga previa.
7. `remarkedFavorites` lee la copia antigua `F` v2 y registra v3 como resultado esperado de `G`.
8. La petición no llega al servidor por un fallo de transporte. La anotación permanece en `sent_changes`.
9. En la siguiente sincronización, la descarga previa recibe `F` retirado en v4.
10. `settledMarks` evalúa `4 >= 3` y descarta `G`, asignándole `deleted = true` y `syncVersion = 1`.
11. La limpieza elimina la anotación correspondiente.

**Resultado.** Se pierde la última marca de A aunque nunca llegó al servidor y nadie modificó el favorito después de ella. No queda ningún pendiente que permita recuperarla.

La versión esperada correcta, conocida mediante la descarga previa, habría sido v5. La retirada v4 no habría justificado descartar `G`.

**Propuesta mínima**

Tomar la decisión de descargar a partir de una captura transaccional del lote que se pretende enviar.

Si contiene marcas, realizar la descarga previa y volver a capturar el lote antes de subirlo. Si la primera captura no contiene marcas, enviar esa misma captura, dejando las incorporaciones posteriores para la sincronización siguiente.

Mantener las llamadas HTTP fuera de la transacción y conservar las comprobaciones de sesión.

**Prueba necesaria**

Intercalar de forma determinista `toggle` entre la consulta inicial y la captura del lote, con `F` local retirado en v2 y remoto retirado en v4. Simular que la petición no llega y comprobar que la siguiente sincronización conserva la marca hasta recuperar `F` en v5.

La adaptación de `SyncRepositoryTest.kt:693-697` confirma que la consulta inicial se ejecuta fuera de la transacción. No verifica esta intercalación.

**Impide aprobar.**

## 2. Estado de los hallazgos de la ronda 2

| Hallazgo | Estado | Comprobación |
|---|---|---|
| R90 — Alta | **Parcialmente resuelto** | Se corrige el recorrido original con `F` retirado en v2, recuperación v3 y retirada posterior v4. Queda R100 y aparece R101. |
| R91 — Media | **Resuelto** | La comparación de notas utiliza `toSend` y conserva la entidad original si sigue pendiente. |
| R92 — Media | **Pendiente, anterior a la tarea** | Persiste la posibilidad de repoblar Room mediante listados tardíos tras cerrar sesión. Aplazable al sprint 6.2. |
| H90 — Baja | **Resuelto en su escenario original** | Comparte el mecanismo de R90. Las variantes R100 y R101 siguen impidiendo aprobar el conjunto. |
| H91 — Baja | **Pendiente documental** | La hoja de ruta conserva las dos menciones desactualizadas. Está fuera de `owned_paths` y puede corregirse al cierre. |

### R90 y H90

Para el recorrido original, `remarkedFavorites` conoce `F` retirado en v2 y apunta v3. Si la respuesta se pierde y posteriormente llega `F` retirado en v4, `settledMarks` descarta la marca local y evita restaurarlo.

La utilización de la mayor versión esperada también resuelve el caso en que existen descartes históricos en v1 junto con una retirada efectiva de versión superior.

La condición sigue dependiendo de disponer de una versión esperada fiable. R100 y R101 muestran dos situaciones distintas en las que dicha premisa falla.

### R91

**Ubicación:** `Repositories.kt:902-910`, `1085-1093`; `ConcurrentEditSyncTest.kt:506-584`.

La corrección separa correctamente el contenido que se compara del contenido que se conserva en Room.

- Si la nota llega antes que el borrado, se compara sin la receta pendiente de borrar.
- Si coincide con lo enviado, se acepta la versión remota durante la recuperación.
- Si existe una edición posterior, se conserva la nota original con su asociación local y la nueva versión base.
- Cuando se confirma el borrado, `detachFromDeletedRecipes` elimina la asociación.

Las pruebas contemplan la llegada anticipada de la nota, la repetición en la segunda página, el orden inverso, la versión 0, la edición sobre v3 y una edición posterior al envío.

No he encontrado una reproducción residual de R91.

### R92

**Ubicación:** `Repositories.kt:547-565`, `689-693`; `RecetasViewModel.kt:239-265`.

He contrastado los listados con `aea0fb2`. La ausencia de una comprobación de generación al guardar respuestas tardías ya existía.

`unlessNewerHere` protege frente a versiones antiguas y cambios pendientes, pero una base recién vaciada carece de esas referencias.

Mantengo el aplazamiento al sprint 6.2. Conviene capturar usuario y generación antes de la petición y comprobarlos dentro de la transacción que guarda el listado.

No he demostrado una exposición efectiva de datos entre familias.

### H91

**Ubicación:** `docs/roadmap.md:19,21`.

En el árbol revisado, la segunda referencia está en la línea 21.

Continúan desactualizadas las menciones sobre las operaciones que Android realiza exclusivamente por sincronización y los formularios que permanecen abiertos hasta confirmar el guardado.

Puede corregirse mediante el cambio documental previsto.

## 3. Comprobaciones del rango completo

### Reconocimiento de cambios propios

**Ubicación:** `Repositories.kt:174-198`, `219-256`, `947-951`.

He comprobado los siguientes elementos.

- Los campos se serializan en un orden fijo por tipo de entidad.
- La longitud antepuesta diferencia los límites entre campos y el marcador de nulo.
- Las cantidades utilizan `BigDecimal.valueOf`, escala 3 y `HALF_UP`.
- La huella de las notas incluye `recipeId`.
- El recorte de extremos reproduce el criterio ordinario de `String.trim()` de Java.
- El reconocimiento exige coincidencia de identificador, versión y contenido.
- Las altas locales con versión 0 utilizan base 0 y se distinguen de las copias antiguas sin versión fiable.

Permanece el residuo declarado de dos ediciones idénticas sobre la misma versión cuando la petición propia nunca llegó. El contenido y la versión no permiten distinguir al autor en ese supuesto.

También continúa el caso de H83 relativo a cadenas compuestas exclusivamente por determinados espacios Unicode. `SyncService.java:1237-1241` aplica `isBlank()` antes del recorte, mientras que la huella Android utiliza el recorte de caracteres hasta U+0020.

Puede mantenerse aplazado con el alcance ya documentado.

### Ciclo de vida de `sent_changes`

**Ubicación:** `Repositories.kt:912`, `957-978`, `1217-1227`, `1274-1281`; `Daos.kt:405-431`.

| Situación | Comportamiento observado |
|---|---|
| Antes del envío | Se insertan los cambios reconocibles y las versiones esperadas de recuperaciones de favoritos. |
| Intento repetido | `IGNORE` conserva las anotaciones anteriores. |
| Rechazo HTTP 4xx | Se eliminan únicamente las anotaciones nuevas de ese intento. |
| Error de transporte o respuesta incierta | Se conservan las anotaciones. |
| ACK recibido | Se reconcilian las filas dentro de una transacción. |
| Descarga posterior | `forgetSettled` elimina las anotaciones de filas que han dejado de estar pendientes. |
| Cierre de la aplicación después del ACK y antes del pull | Pueden permanecer anotaciones hasta una descarga posterior. |

La limpieza diferida resulta coherente con la recuperación de respuestas perdidas. El defecto de R101 se produce antes de esa limpieza, cuando se da por resuelta una marca sobre una predicción incorrecta.

### Conflictos 409 y 400

**Ubicación:** `Repositories.kt:803-858`, `1194-1281`.

La recuperación tras 409 conserva los cambios cuyo servidor sigue en la versión base, permite reconocer determinadas respuestas perdidas y aplica la versión remota ante conflictos reales. Si la descarga incremental no explica el conflicto, existe una recuperación desde el principio.

El reintento está limitado a una segunda subida.

Tras un 400, se realiza una descarga protegida y se compara la nueva petición con la rechazada antes de reintentar. Esto evita repetir inmediatamente un lote idéntico.

Los avisos al usuario sobre cambios descartados continúan fuera del alcance acordado para esta tarea.

R100 puede producirse sin generar ningún 409. La comprobación de versión del servidor se realiza sobre `G`, mientras que la recuperación efectiva termina modificando `F`.

### Transacciones, sesión y cierre de la aplicación

**Ubicación:** `Repositories.kt:773-791`, `861-913`, `957-966`, `1071-1088`, `1212-1228`, `1293-1369`, `1591-1606`.

Son favorables las siguientes decisiones.

- El lote ordinario se captura dentro de una transacción.
- Las páginas de descarga comprueban la sesión dentro de la transacción que escribe.
- Los ACK se reconcilian contra el estado actual de Room.
- La sincronización conserva la familia capturada.
- Las modificaciones de favoritos agrupan lectura y escritura.
- La anotación, el envío y el tratamiento de la respuesta se ejecutan dentro de `NonCancellable`.

`NonCancellable` protege frente a cancelaciones de corrutinas. La persistencia de `sent_changes` proporciona la recuperación ante la terminación del proceso después de registrar el envío.

La ventana entre la comprobación inicial de marcas y la lectura del lote sigue abierta, como detalla R101.

La pérdida de pendientes al cerrar sesión y el tratamiento de cambios de familia ya están declarados para el sprint 6.2.

### Contenido de recetas borradas

**Ubicación:** `Repositories.kt:877-890`, `980-984`, `1298-1319`; `Daos.kt:57-89`.

La descarga obtiene ingredientes y pasos pendientes incluso cuando el borrado local de su receta todavía no está confirmado.

La retirada del contenido se realiza al confirmar el borrado, y las consultas globales de ingredientes excluyen las recetas borradas.

No he encontrado una reapertura de H27, R35, H37 o R81 en los recorridos examinados.

### Migración Room 4 → 5

**Ubicación**

- `AppContainer.kt:102,129-132`.
- `RecetasDatabase.kt:18-21,36`.
- `Entities.kt:155-156`.
- `UpgradeSyncTest.kt:199-233`.
- `android/app/schemas/org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase/5.json`.

He comparado directamente los esquemas exportados 4 y 5.

La diferencia estructural es la incorporación de `sent_changes`, además del cambio de versión y del hash de identidad.

| Columna | Tipo | Nulabilidad |
|---|---|---|
| `id` | TEXT | NOT NULL |
| `resultVersion` | INTEGER | NOT NULL |
| `content` | TEXT | NOT NULL |
| `familyId` | TEXT | NOT NULL |

La clave primaria compuesta es `(id, resultVersion, content)`.

El SQL de migración, la entidad y el esquema exportado coinciden. No se modifican las tablas anteriores.

`UpgradeSyncTest` reconstruye una base a partir del esquema exportado de la versión 4, introduce un cambio pendiente, abre la base mediante el código de producción y comprueba la conservación de una edición posterior a una respuesta perdida.

La prueba aporta cobertura útil de migración. Sigue pendiente comprobar una actualización real desde la aplicación 1.5.0 instalada.

### Rendimiento

**Ubicación:** `Repositories.kt:895-901`, `922-951`, `972-978`; `Daos.kt:300-302`, `415-431`.

Mantengo R66 como aplazable.

La nueva implementación de `settledMarks` recorre favoritos descargados, pendientes y anotaciones de envío. En el peor caso, su coste crece con el producto de esas tres cantidades. Además, calcula la versión esperada antes de descartar candidatos de otra receta.

También hay consultas por marca en `remarkedFavorites` y recorridos de varias tablas en `forgetSettled`.

Una mejora local posible sería calcular una vez por página las versiones máximas esperadas por identificador y agrupar los pendientes por receta.

No he realizado mediciones. No existe evidencia suficiente para exigir índices nuevos o una modificación adicional del esquema en esta ronda.

## 4. Valor de las pruebas aportadas

He sumado independientemente los resultados de `tests.txt`.

| Evidencia | Resultado |
|---|---:|
| Clases de prueba | 34 |
| Pruebas | 393 |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |

### Pruebas de secuencias de favoritos

**Ubicación:** `FavoriteSyncSequencesTest.kt:91-109`, `125-186`, `189-203`, `275-300`, `315-323`.

La generación de ocho operaciones y longitud tres produce efectivamente **512 secuencias por estado inicial**.

Los tres estados iniciales y los tres finales proporcionan una cobertura considerable. El servidor simulado reproduce los comportamientos relevantes de recuperación por receta, descarte de identificadores alternativos, rechazo por versión y pérdida de respuesta después del procesamiento.

Hay tres límites importantes para interpretar esas cifras.

1. `reset` sincroniza Android con el servidor antes de comenzar cada secuencia. R100 y R101 necesitan una divergencia previa que el generador no introduce de esa forma.
2. La actuación de otra persona se incorpora al final de las operaciones generadas. No se explora sistemáticamente su intervención antes de la descarga previa y entre sincronizaciones intermedias.
3. `REMOVED_BY_ANOTHER`, en las líneas 174-176, abandona anticipadamente las secuencias cuyo estado no permite esa retirada. Por tanto, las 512 secuencias generadas no equivalen a 512 comprobaciones completas de ese desenlace.

Además, la pérdida de respuesta simulada procesa la petición antes de lanzar `IOException`. R101 necesita precisamente que la petición nunca llegue, combinado con la intercalación entre las dos lecturas de Room.

La prueba específica de `ConcurrentEditSyncTest.kt:1299-1320` comprueba una marca que no llegó con una copia antigua. En ese caso sí se ejecuta la descarga previa correctamente. No cubre su omisión por concurrencia.

### Pruebas de notas

Las pruebas de `ConcurrentEditSyncTest.kt:506-584` comprueban adecuadamente los órdenes de paginación relevantes para R91.

La comprobación del número de subidas junto con la versión final y la ausencia de pendientes permite detectar la actualización redundante que motivó el hallazgo.

### Mutaciones y pruebas de integración

Los 63 errores detectados de 65 introducidos en la tarea actual son evidencia declarada favorable.

No he repetido las mutaciones ni verificado individualmente su equivalencia. Los 49 casos anteriores tampoco se han repetido según el encargo.

La prueba del emulador corresponde a `02c28a5`. No acredita directamente las modificaciones de favoritos y notas de la ronda actual.

## 5. Validación ejecutada

- Comprobación del commit solicitado y comparación con el árbol actual `a7991e6`. Los cambios posteriores afectan al registro, al relevo y a la evidencia. El código Android coincide.
- Inspección del rango `aea0fb2..5d2a277` y del incremento `f2431e4..5d2a277`.
- Verificación de las 21 rutas Android modificadas.
- Lectura de los informes anteriores y contraste de sus hallazgos con el código.
- Contraste del comportamiento de favoritos y notas con `SyncService.java` y `FavoriteRecipeEntity.java`.
- Comparación directa de los esquemas Room 4 y 5.
- Inspección de la migración y de sus pruebas.
- Recuento independiente de `tests.txt`.
- Cálculo local del SHA-256 de `evidencia.json`, coincidente con el solicitado.
- Comprobación de `validated_commit`, huella y ronda en el registro.
- `git diff --check` sobre el rango Android, sin incidencias notificadas.
- Simulación lógica independiente y simplificada en memoria de las transiciones de versiones de R100 y R101. No constituye una ejecución del código Kotlin.
- Lectura de `scan.txt`, que declara cero hallazgos de Semgrep y tres URI de prueba no verificadas en TruffleHog, sin bloqueantes.

## 6. Validación no ejecutada

- Gradle y las 393 pruebas Android, por instrucción expresa.
- Compilación del APK de depuración o release.
- Reproducción instrumental de R100 y R101.
- Emulador y dispositivo físico.
- Actualización sobre una instalación real de la 1.5.0.
- Backend y base de datos de pruebas.
- Mutaciones.
- Mediciones de rendimiento.
- Semgrep, TruffleHog y `owasp-compliance-checker`. No declaro un resultado propio de cumplimiento OWASP.
- Validación completa de gobernanza mediante sus scripts.
- iOS, excluido expresamente.

No he modificado archivos, realizado commits, actualizado ramas ni lanzado subagentes.

## 7. Decisión de cierre

| Hallazgo | Severidad | Impide aprobar |
|---|---|---|
| R100 — Recuperación indebida tras conocer un favorito activo | Alta | Sí |
| R101 — Descarte de una marca que nunca llegó | Alta | Sí |
| R92 — Listados tardíos tras cerrar sesión | Media, anterior | No |
| H91 — Hoja de ruta desactualizada | Baja, anterior | No |
| H83, punto 2 — Normalización Unicode | Baja | No |
| R66 — Coste con mucho pendiente | Baja, sin medición | No |

La corrección de R91 es satisfactoria. La migración y el esquema exportado son coherentes. Las pruebas aportadas mejoran significativamente la cobertura.

**No recomiendo integrar este commit en `main`.** R100 puede deshacer una retirada posterior de otra persona. R101 puede eliminar una marca propia que nunca llegó al servidor.

Al ser la tercera y última ronda, corresponde la escalada a `PENDIENTE_INTERVENCION_HUMANA` conforme a la gobernanza, una vez registrado este veredicto. Recomiendo corregir ambos escenarios mediante una tarea sucesora H y añadir las dos pruebas deterministas antes de generar nueva evidencia.

No se ha aceptado ningún riesgo en esta revisión.

**Revisión independiente pendiente:** Google Antigravity, ronda 3, según el registro consultado.

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**
