Commit: 7a5b848c82c79252bc9b0af80e9a67fa37c7621f
Evidencia-SHA256: 69094f63b1680dac610e02f48684f7033ffbf57276f8f036048a92d71e91bcfd
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 3 de 3.** Revisión independiente de corrección, exclusivamente en lectura. El host identifica la familia GPT-6, pero no permite confirmar la variante exacta ni el esfuerzo efectivo.

**Impiden aprobar R70, R71 y R72.** Los dos primeros permiten perder datos sin que el usuario haya solicitado sobrescribirlos. El tercero deja una variante de R63 sin resolver.

## 1. Hallazgos

### R70 — Alta — El reenvío de un alta sin confirmar puede sobrescribir cambios posteriores de otra persona

**Ubicación**

- `Repositories.kt:139-144,182-183,217-220`
- `Repositories.kt:677-688,1064-1079,1131-1158,1545-1553`
- `SyncService.java:650-692,984-1019,1113-1126`

**Origen.** El comportamiento del servidor y el reenvío sin versión base ya existían. Esta ronda extiende el problema a todas las altas de despensa y notas, incluidas las realizadas con conexión, al sustituir las llamadas REST por la sincronización.

**Escenario concreto**

1. El móvil A crea una nota con texto «Comprar leche». Room guarda el identificador `N` con versión 0.
2. El servidor acepta el alta y guarda `N` en v1. A pierde la respuesta.
3. El móvil B descarga la nota, cambia el texto a «Comprar leche y pan» y consigue que el servidor guarde v2.
4. A vuelve a sincronizar antes de descargar esa modificación. Sigue teniendo `N` en versión 0.
5. `pushBaseVersion(0)` devuelve `null`. El servidor acepta el reenvío sobre la fila existente sin comprobar su versión y guarda otra vez «Comprar leche», ahora en v3.
6. A recibe la confirmación y desaparece el pendiente. La edición de B se ha perdido, aunque A ni siquiera volvió a editar la nota.

El mismo recorrido es posible con un artículo de despensa.

`sent_changes` no interviene porque `asSentChange` exige una versión base. Tampoco se llega a la recuperación de un 409. El propio servidor documenta en `SyncService.java:1113-1117` que sobre una fila viva sin versión base gana la última escritura.

Existe además una variante con borrado local posterior al alta incierta. El borrado también se envía sin base y puede eliminar una fila que otra persona ya modificó.

Esto contradice la consecuencia declarada para despensa y notas de que prevalece el cambio que llegó primero al servidor.

**Propuesta mínima**

Distinguir las altas nunca enviadas de las altas enviadas cuyo resultado es incierto. Antes de reenviar estas últimas sin control de versión, resolver si el servidor ya conoce el identificador y qué versión tiene.

Valorar el uso de una base explícita 0 para las altas nuevas, dado que el servidor actual compara las bases no nulas cuando la fila existe. Debe acompañarse de una adaptación de `mergePulled` que distinga el alta propia original de una modificación remota posterior. Cambiar únicamente el valor enviado no basta.

Añadir pruebas con dos clientes simulados y servidor con estado para altas de despensa y notas, tanto sin edición posterior en A como con edición y borrado en A.

**Impide aprobar.**

### R71 — Alta — Una nota pierde su asociación si el servidor rechaza el borrado de la receta

**Ubicación**

- `Daos.kt:325-329`
- `Repositories.kt:638-646,1017-1028,1073-1079,1168-1175`
- `SyncService.java:282-284,393,1002-1019`

**Origen.** Introducido en la ronda 3 por la corrección de R64.

`readPendingBatch` ejecuta `detachFromDeletedRecipes` antes de construir el lote. La consulta elimina definitivamente `recipeId` y `recipeTitle` de las notas pendientes cuya receta figura borrada en Room. No distingue entre un borrado confirmado y uno todavía pendiente.

**Escenario concreto**

1. Una receta R está en v3 y tiene asociada una nota N.
2. Sin conexión, A modifica el texto de N y borra R.
3. Entretanto, B modifica R en el servidor, que pasa a v4. N permanece intacta.
4. A prepara el lote. `detachFromDeletedRecipes` elimina la asociación de N en Room.
5. El servidor procesa primero R y rechaza el lote con 409 porque recibe base 3 sobre v4.
6. La recuperación descarga R activa en v4. El borrado local pierde el conflicto.
7. N conserva su edición pendiente, pero ya tiene `recipeId = null`.
8. El reintento guarda N sin asociación, aunque R sigue existiendo y nadie pidió desvincularla.

La transacción de lectura del lote termina antes de la llamada de red. El rechazo del servidor no revierte la modificación de Room.

La prueba `ConcurrentEditSyncTest.kt:424-437` cubre una receta realmente borrada que llega en una descarga tras un 400. No cubre el rechazo del borrado local.

**Propuesta mínima**

Conservar la asociación persistida mientras el borrado de la receta esté pendiente. Omitirla en la representación del lote únicamente cuando sea necesario y consolidar la desvinculación tras confirmar el borrado.

Otra alternativa acotada es aplazar la subida de las notas asociadas a recetas con borrado pendiente hasta resolver ese borrado. Esto evita también registrar una huella diferente del contenido realmente enviado.

Añadir una prueba con edición de nota, borrado local de receta, modificación remota de receta, 409 y reintento. Deben conservarse tanto el texto editado como la asociación original.

**Impide aprobar.**

### R72 — Alta — Una retirada anterior sin huella permite eludir la protección por versión de R63

**Ubicación**

- `Repositories.kt:881-890,918-923,1211-1213,1517-1530`
- `Daos.kt:280-300`
- `ConcurrentEditSyncTest.kt:744-764`

**Origen.** Corrección incompleta de R63. El reconocimiento por identificador local y versión procede de esta tarea.

La comparación horaria ahora se excluye correctamente para una retirada que tiene una predicción de versión. Sin embargo, `pending.any` evalúa por separado todas las retiradas locales de la misma receta. Una retirada antigua sin predicción puede decidir el resultado aunque otra sí disponga de ella.

**Escenario concreto**

1. El servidor y Room conocen el favorito F, retirado en v2.
2. Sin sincronizar, A marca la receta creando el identificador B y vuelve a quitarlo. B queda borrado con versión 0, sin huella de un alta enviada.
3. A vuelve a marcarla creando C.
4. Se inicia una subida que incluye el borrado desconocido de B y el alta de C. Para C se registra la versión esperada 3.
5. A quita C durante la subida. El servidor recupera F en v3 y se pierde la respuesta.
6. Otra persona quita F y vuelve a marcarlo, dejándolo activo en v5.
7. El reloj de A está suficientemente adelantado para que la retirada anterior de B tenga una fecha superior a la fecha remota de v5.
8. Una descarga trae F en v5. La comparación para C descarta correctamente la versión 5. La comparación para B encuentra `expected.isEmpty()` y acepta la retirada por hora.
9. Como no hay ningún favorito local activo, `unmarkedAfterwards` convierte F en un borrado pendiente con base 5.

El siguiente envío puede borrar el favorito posterior de otra persona.

La primera retirada sigue disponible porque la respuesta del lote se perdió antes de alcanzar `forgetUnsentDeletes`. La prueba actual de reloj adelantado solo prepara una retirada local pendiente.

**Propuesta mínima**

Resolver la intención de retirada por receta, teniendo en cuenta las predicciones aplicables a sus distintas filas locales. Una retirada anterior sin huella no debe recuperar la comparación horaria cuando la última operación relevante dispone de una versión que contradice la recibida.

Añadir una prueba que reproduzca la secuencia anterior, con B y C pendientes, reloj adelantado y F recibido en v5.

**Impide aprobar.**

### R73 — Media — Guardar desde un formulario antiguo puede sobrescribir campos remotos que el usuario no modificó

**Ubicación**

- `Repositories.kt:692-705,1556-1565`
- `StockScreens.kt:353-363,415-419`
- `NotesScreens.kt:297-317`

**Origen.** Comportamiento anterior de las ediciones completas mediante REST, conservado en la nueva vía de sincronización. No lo considero una regresión exclusiva de esta ronda.

**Escenario concreto**

1. A abre una nota en v3.
2. B modifica su texto. Una sincronización descarga v4 en A mientras el formulario permanece abierto.
3. A únicamente cambia la casilla de fijar la nota.
4. `update` obtiene correctamente la fila actual en v4, pero copia sobre ella el título y el cuerpo antiguos del formulario.
5. El envío parte de base 4, por lo que el servidor acepta la sobrescritura sin 409.

También ocurre al cambiar, por ejemplo, la cantidad de un artículo desde un formulario abierto antes de que otra persona modificara su fecha de caducidad.

La lectura y escritura transaccionales impiden que una escritura se intercalee dentro de la operación. No distinguen los campos intencionadamente editados de los que simplemente proceden de una ficha antigua.

**Propuesta mínima**

Aplicar el criterio que ya utiliza `RecipeRepository.update` en `Repositories.kt:585-603`. Para cada campo cuyo valor introducido coincida con el mostrado al abrir el formulario, conservar el valor actual de Room.

**Puede ir a una tarea posterior**, preferentemente junto con el tratamiento de conflictos del sprint 2.3. Conviene documentar que la regla de prevalencia del servidor no cubre actualmente este caso.

### R74 — Baja — La normalización de espacios de la huella no coincide exactamente con la del servidor

**Ubicación**

- `Repositories.kt:159-178`
- `SyncService.java:1230-1241`

**Origen.** Introducido por el reconocimiento de cambios mediante huella.

Kotlin utiliza `String.trim()` con su definición de espacios en blanco. El servidor Java comprueba `isBlank()` y después aplica `String.trim()`, que elimina un conjunto diferente de caracteres en los extremos.

**Escenario concreto**

Una edición enviada desde Android contiene `Pan`. Su respuesta se pierde sin que el servidor llegue a guardarla. Otro cliente escribe sobre la misma base `Pan` seguido de un espacio no separable U+00A0 que el servidor conserva.

Al descargarlo, la normalización Kotlin puede producir la misma representación que para `Pan`. Con una edición local posterior, la modificación remota podría reconocerse como propia.

Es un caso más acotado que la coincidencia inevitable de dos escrituras realmente idénticas. Aquí las cadenas almacenadas por el servidor son diferentes.

**Propuesta mínima**

Reproducir en la construcción de la huella las reglas concretas de normalización del servidor para campos obligatorios y opcionales. Añadir casos de prueba con espacio ordinario, tabulación y U+00A0.

**Puede ir a una tarea posterior.**

## 2. Resolución de los hallazgos de la ronda 2

| Hallazgo | Estado | Comprobación |
|---|---|---|
| R60 | **Resuelto en el escenario original** | Desaparecen las dos ediciones REST consecutivas sin control de versión. Las ediciones de filas confirmadas conservan la base negativa y pasan por `SyncRepository`. R70 afecta a las altas todavía sin confirmar. |
| R61 | **Resuelto** | Se retiran las respuestas REST tardías de creación y edición. `reconcileAcks` conserva una modificación o borrado posterior al envío. |
| R62 | **Resuelto** | Registro, envío, limpieza de rechazos y aplicación de ACK se encuentran dentro de `NonCancellable`. Se conservan las huellas anteriores no insertadas por el intento rechazado. |
| R63 | **Parcialmente resuelto** | La versión prevalece para cada retirada individual con predicción. R72 demuestra que otra retirada de la misma receta puede activar la comparación horaria. |
| R64 | **Resuelto en su escenario original** | La huella incluye `recipeId`, la edición conserva la asociación y la subida transmite el identificador. R71 es una regresión de la nueva desvinculación preventiva. |
| R65 | **Resuelto** | `RecipeSaveTest.kt:87-91,189-200` cierra la base, vuelve a abrir el archivo `cierre.db` y reconstruye los repositorios. |
| R66 | **Pendiente** | Continúan las búsquedas lineales de huellas, consultas por favorito y limpieza global de pendientes. Sin medición que justifique bloquear. |
| H60 | **Resuelto en el escenario original** | Las ediciones de filas confirmadas pasan por una operación que comprueba la versión base. Desaparece la discrepancia del antiguo PUT. |
| H61 | **Resuelto** | La limpieza tras rechazo se ejecuta dentro de la sección no cancelable y comprueba `acceptsAcks(session)`. |

## 3. Comprobaciones adicionales del rango completo

### 3.1. Reconocimiento y conservación de cambios enviados

`Repositories.kt:159-183,203-230,894-912,1144-1160`

He comprobado los siguientes comportamientos en el código:

- Los campos de cada tipo de entidad están enumerados en orden fijo.
- La codificación con longitud distingue campos concatenados y valores nulos.
- El redondeo decimal utiliza tres posiciones y `HALF_UP`, coherente con las cantidades almacenadas en `numeric(10,3)`.
- La asociación de las notas forma parte de la huella.
- El reconocimiento exige identificador, versión resultante y contenido.
- `INSERT IGNORE` permite distinguir las huellas de intentos anteriores de las insertadas en el intento actual.
- Un rechazo HTTP 400, 403 o 409 retira las inserciones del intento rechazado. Un fallo de transporte conserva las huellas porque el resultado es incierto.

La coincidencia de dos escrituras realmente idénticas sobre la misma versión sigue siendo indistinguible con la información disponible. Es una limitación declarada del mecanismo.

R70 afecta a las filas para las que todavía no existe versión base. R74 afecta a la equivalencia de determinadas cadenas que el servidor conserva diferentes.

### 3.2. Cuándo se olvida `sent_changes`

`Daos.kt:388-414` y `Repositories.kt:840-872,903-912,1149-1158`

La limpieza de huellas confirmadas se ejecuta al aplicar una página de descarga. No se realiza directamente al guardar los ACK.

Por tanto, si el servidor confirma la subida y falla la descarga posterior, pueden quedar huellas almacenadas hasta una sincronización posterior. Si la fila continúa pendiente, también pueden permanecer huellas correspondientes a versiones antiguas.

La comprobación de la versión resultante evita su reutilización ordinaria sobre versiones posteriores. No he identificado una pérdida adicional causada exclusivamente por ese retraso de limpieza en filas confirmadas normales.

La situación de favoritos con varios identificadores locales sí requiere resolver R72.

### 3.3. Transacciones, cancelación y cierre de la aplicación

`Repositories.kt:831-874,1017-1030,1131-1214,1216-1301`

La aplicación de descargas y la reconciliación de ACK leen el estado actual y escriben dentro de sus respectivas transacciones de Room.

El envío de red se mantiene fuera de la transacción de base de datos. El registro previo es persistente y permite recuperar envíos inciertos tras reabrir la aplicación.

`NonCancellable` protege frente a la cancelación cooperativa de la corrutina. No garantiza la ejecución completa ante la terminación del proceso. La persistencia previa es necesaria precisamente por ese motivo.

La prueba corregida de R65 demuestra reapertura de una base en disco entre una respuesta perdida y una edición posterior. No demuestra una terminación abrupta del proceso en todos los puntos posibles del protocolo.

R71 constituye una escritura local prematura que sobrevive al rechazo de la transacción del servidor.

### 3.4. Sesión y familia

`Repositories.kt:750-761,773-789,836-840,903-907,1216-1229`

Se conservan las comprobaciones de usuario y generación de caché al aplicar descargas, registrar envíos y reconciliar respuestas. La sincronización trabaja con la familia capturada inicialmente.

Siguen existiendo limitaciones anteriores:

- Cerrar sesión puede eliminar pendientes locales.
- Cambiar de familia puede aplazar la sincronización de la anterior.
- Las altas de notas y despensa no disponen de una comprobación equivalente a `RecipeOwner` dentro de la transacción de escritura.
- Las descargas independientes de recetas y despensa aplican protección de versión, pero no resuelven por sí mismas las respuestas tardías tras cerrar sesión.

Estos casos están relacionados con R10, R18 y R25 del sprint 6.2. No los contabilizo como nuevos bloqueantes de esta ronda.

### 3.5. Recetas borradas y contenido pendiente

`Daos.kt:54-89,101-125` y `Repositories.kt:847-861,927-930,1230-1251`

La retirada del contenido se ejecuta después de aplicar los ingredientes y pasos de la misma respuesta cuando el borrado de la receta está confirmado.

Las filas nunca confirmadas se eliminan y el resto queda marcado como borrado. Las consultas de pendientes y sugerencias excluyen el contenido de recetas borradas.

No he identificado una regresión adicional demostrable en H27, R35 o H37 dentro de estas rutas.

La desvinculación de notas requiere un tratamiento distinto porque actualmente se anticipa a la confirmación del borrado.

### 3.6. Migración Room 4 → 5

He comparado estructuralmente los dos esquemas exportados.

| Comprobación | Resultado |
|---|---|
| Versión de origen | 4 |
| Versión de destino | 5 |
| Entidades anteriores | 10 |
| Entidades nuevas totales | 11 |
| Entidades anteriores modificadas | Ninguna |
| Única entidad añadida | `sent_changes` |
| Clave primaria | `id`, `resultVersion`, `content` |
| Registro de la migración | Presente |

`AppContainer.kt:102,129-132` registra la migración y crea la tabla con las cuatro columnas obligatorias. La definición coincide con la entidad y el esquema exportado.

`UpgradeSyncTest.kt:199-234` construye una base de versión 4 desde el esquema exportado, la abre mediante la ruta de producción y comprueba la conservación de un cambio pendiente y su recuperación tras una respuesta perdida.

No he encontrado un defecto en el DDL revisado.

La prueba no equivale a actualizar una instalación real de la 1.5.0. Tampoco se ha probado aquí una vuelta a Room 4.

### 3.7. Rendimiento

R66 permanece abierto.

- `sentFromHere`, en `Repositories.kt:894-896`, filtra la colección completa de huellas para cada fila candidata.
- `unmarkedAfterwards`, en `Repositories.kt:884-889`, combina búsquedas sobre pendientes y huellas.
- `remarkedFavorites`, en `Repositories.kt:918-923`, consulta los retirados por cada alta local.
- `forgetSettled`, en `Daos.kt:402-414`, construye una unión sobre las ocho tablas de entidades pendientes.
- `detachFromDeletedRecipes`, en `Daos.kt:325-329`, añade una actualización al preparar cada lote.

El crecimiento del coste es verificable por inspección. No he medido latencia, consumo de memoria ni bloqueo perceptible en un dispositivo.

Mantendría R66 como mejora posterior. La primera optimización que estudiaría sería agrupar las huellas en memoria por identificador y versión, seguida de consultas agrupadas de favoritos, previa medición con cantidades representativas.

## 4. Valor de las pruebas aportadas

La cobertura añadida es relevante para las correcciones anteriores.

| Prueba | Qué acredita su implementación |
|---|---|
| `ConcurrentEditSyncTest.kt:327-351` | Dos ediciones sin respuesta sobre una fila confirmada y borrado posterior, con recuperación de la base mediante 409. |
| `ConcurrentEditSyncTest.kt:355-390` | Cancelación durante rechazos y conservación de huellas anteriores. |
| `ConcurrentEditSyncTest.kt:394-420` | Diferenciación de notas con distinta receta y conservación de la asociación al editar. |
| `ConcurrentEditSyncTest.kt:424-437` | Recuperación de una nota tras recibir una receta realmente borrada. |
| `ConcurrentEditSyncTest.kt:441-482` | Protección frente a listas antiguas y cambios pendientes locales. |
| `ConcurrentEditSyncTest.kt:744-764` | Reloj adelantado con una retirada y predicción de versión conocida. |
| `RecipeSaveTest.kt:189-200` | Persistencia de la información necesaria tras cerrar y reabrir Room. |
| `UpgradeSyncTest.kt:199-234` | Migración desde el esquema 4 con una fila pendiente. |
| `RecetasViewModelTest.kt:349-410` | Guardado local, comunicación de errores y exclusión de guardados simultáneos. |

Las pruebas generativas de favoritos mantienen siete operaciones posibles, tres estados iniciales y longitud tres en la suite versionada. Eso representa **1.029 secuencias**. No cubren exhaustivamente las combinaciones con modificaciones de otra persona y varios identificadores retirados del escenario R72.

Las pruebas que faltan para los bloqueantes son:

1. Alta aceptada sin respuesta, edición remota y reenvío del alta inicial.
2. Nota editada y receta borrada localmente cuyo borrado recibe un 409.
3. Dos retiradas locales de identificadores distintos, una sola predicción conocida, reloj adelantado y recuperación posterior del favorito por otra persona.

Las 49 mutaciones declaradas y los ensayos de emulador son evidencia complementaria aportada por el implementador. Los archivos disponibles no permiten reconstruir individualmente todas esas ejecuciones.

## 5. Validación ejecutada

- Comprobación del commit solicitado, la base y el historial de la tarea.
- Comprobación de que el árbol Android y backend consultado coincide con `7a5b848`.
- Comparación de `diff-tarea.patch` con el diff Android de Git desde `aea0fb2` hasta `7a5b848`. Coinciden las 4.083 líneas.
- Comparación de `diff-ronda3.patch` con el diff Android desde `f1d659a` hasta `7a5b848`. Coinciden las 1.410 líneas.
- Cálculo independiente del SHA-256 de `evidencia.json`. Coincide con la huella indicada.
- Contraste del alcance y commit de la evidencia con el registro.
- `git diff --check` sobre el rango Android, sin incidencias.
- Comparación estructural de los esquemas Room 4 y 5.
- Inspección de los repositorios, DAO, migración, formularios, ViewModel y pruebas relevantes.
- Contraste con el código del servidor que aplica versiones, conflictos, borrados, asociaciones y recuperación de favoritos.
- Consulta de las colas de revisión con Node 24.24.0.
- Lectura de `tests.txt`, `scan.txt` y los dos informes de la ronda anterior.

`validate-review-ledger.mjs --authorship` no pudo completar la comprobación. Recibió `EPERM` al intentar crear un directorio temporal `recetas-merge-tree-*` en el entorno de solo lectura.

### Evidencia aportada por el implementador

- 355 pruebas Android, sin omisiones, fallos ni errores según `tests.txt`.
- Perfil Android con código de salida 0 según `evidencia.json`.
- Semgrep sin hallazgos registrados.
- TruffleHog con tres coincidencias no verificadas en ejemplos y pruebas, sin bloqueantes según `scan.txt`.

## 6. Validación no ejecutada

- Gradle, por instrucción expresa.
- Compilación independiente del APK de depuración o release.
- Reproducción dinámica de R70 a R74.
- Ejecución independiente de las 355 pruebas y las 49 mutaciones.
- Emulador, dispositivo físico y actualización desde una instalación real de la 1.5.0.
- Medición de rendimiento con grandes volúmenes pendientes.
- Semgrep, TruffleHog o comprobación independiente de cumplimiento OWASP. Esta revisión es de corrección y no emite un resultado de conformidad de seguridad.
- iOS, expresamente excluido.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Decisión de cierre

**Impiden aprobar**

- **R70.** Sobrescritura remota por reenvío de altas sin versión base.
- **R71.** Pérdida de la asociación de una nota tras rechazarse el borrado de su receta.
- **R72.** Borrado de un favorito posterior de otra persona mediante una retirada antigua sin predicción.

**Pueden aplazarse**

- R73, edición desde formularios antiguos.
- R74, equivalencia de determinados espacios Unicode.
- R66, rendimiento pendiente de medición.
- Los residuos anteriores de sesión y familia del sprint 6.2.
- Los avisos y conflictos ya asignados al sprint 2.3.

La tercera ronda queda agotada con veredicto desfavorable. Conforme a la gobernanza, corresponde pasar la plaza de Codex a `PENDIENTE_INTERVENCION_HUMANA`, sin abrir una cuarta ronda.

Recomiendo corregir los tres bloqueantes mediante una tarea sucesora H. No recomiendo integrar este commit en `main` en su estado actual.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
