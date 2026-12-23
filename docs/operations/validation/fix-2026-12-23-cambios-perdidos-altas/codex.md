Commit: 02c28a5d68498ec4418a0dc8a0c0b8c451cd26ab
Evidencia-SHA256: 65f17a5d9fa0e858a00a35a6ea21795e957a6ed1a7b03f5077e0b37211bc4f3f
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 1 de 3.** Revisión independiente de corrección, exclusivamente en lectura. El host identifica la familia GPT-6, pero no permite confirmar la variante exacta ni el esfuerzo efectivo.

**Impiden aprobar R80 y R81.** Ambos permiten perder cambios mediante secuencias válidas de sincronización. R82, R83 y R84 pueden abordarse posteriormente.

Los escenarios nuevos se han identificado mediante análisis estático del cliente, del servidor y de las pruebas. No los he reproducido dinámicamente.

## 1. Hallazgos

### R80 — Alta — El borrado de un favorito sin confirmar puede eliminar una marca posterior de otra persona cuando conserva el mismo identificador

**Ubicación**

- `Repositories.kt:144-155,229-231,1135-1139`
- `Repositories.kt:1546-1559`
- `SyncService.java:910-929,945-960,1122-1126`
- `ConcurrentEditSyncTest.kt:550-573,1098-1110`

**Origen.** El envío de favoritos sin versión base ya existía. La solución de R70 mantiene expresamente esta excepción, incluidos los borrados. La sustitución de la vía REST por Room amplía su exposición a operaciones realizadas con conexión.

**Escenario concreto**

1. A marca una receta que nunca tuvo favorito. Room crea `F` con versión 0.
2. El servidor guarda `F` en v1. A pierde la respuesta.
3. A quita el favorito sin haber recibido todavía una descarga. Room conserva `F` borrado con versión 0.
4. B descarga el favorito, lo quita y vuelve a marcarlo. El servidor conserva el identificador `F`, ahora activo en v3.
5. A sincroniza. El borrado de `F` se envía con `baseSyncVersion = null`.
6. `requireNoConflict` omite la comprobación de versión. El servidor ejecuta `softDelete()` y deja `F` borrado en v4.
7. A acepta el ACK y desaparece el pendiente.

La marca posterior de B se pierde.

La protección introducida para R72 no interviene. `unmarkedAfterwards` opera durante la descarga y este recorrido consigue borrar el favorito directamente durante la subida.

Existe además una segunda vía al mismo resultado. Si otra fila provoca un 409 antes de aplicar ese borrado, `mergePulled` acepta cualquier versión activa para un favorito local de versión 0. Puede convertir la v3 de B en un borrado pendiente con base 3.

La prueba `ConcurrentEditSyncTest.kt:1100-1110` espera precisamente ese reenvío sobre v3. Su escenario no distingue una recuperación legítima del favorito propio de una retirada y recuperación posterior por otra persona.

**Propuesta mínima**

- Separar la semántica de marcar de la de quitar un favorito sin confirmar.
- Proteger el borrado de versión 0 mediante una base explícita y resolver el conflicto por descarga.
- Para un alta propia con el mismo identificador, reconocer la versión inicial y distinguir las versiones posteriores que no puedan atribuirse a envíos propios.
- Mantener la resolución específica por receta cuando el servidor haya empleado otro identificador.

Añadir una prueba con servidor con estado y dos clientes, tanto con subida directa del borrado como con un 409 provocado por otra fila del lote.

**Impide aprobar.**

### R81 — Alta — Un borrado rechazado de receta puede hacer perder ediciones pendientes de ingredientes y pasos

**Ubicación**

- `Daos.kt:64-70,104-110`
- `Repositories.kt:649-657,866-880,1038-1047`
- `Repositories.kt:1194-1201`
- `SyncService.java:132-159,390-407`

**Origen.** La exclusión del contenido de recetas borradas en `findPending` y su reutilización durante la descarga ya estaban en la base. El problema permanece en el flujo que esta tarea modifica para conservar el contenido hasta confirmar el borrado.

**Escenario concreto**

1. Room y el servidor conocen una receta en v3 y un ingrediente en v2 llamado «Harina».
2. A cambia el ingrediente a «Harina integral» sin conexión. El ingrediente queda pendiente con versión −2.
3. A borra la receta. La receta queda pendiente con versión −3. El ingrediente sigue almacenado.
4. B modifica únicamente el título de la receta, que pasa a v4. El ingrediente permanece en v2.
5. A intenta subir el borrado de la receta. El servidor responde 409.
6. La descarga de recuperación incluye la receta v4 y el ingrediente v2. Es posible en una descarga completa o dentro del solapamiento temporal del cursor.
7. `applyPullPage` obtiene los pendientes antes de escribir la receta recuperada. En ese momento, `findPending` excluye el ingrediente porque su receta todavía figura borrada en Room.
8. `mergePulled` no encuentra pendiente local para el ingrediente y devuelve la fila remota v2.
9. Room recupera la receta y sustituye «Harina integral» por «Harina». El reintento ya no contiene la edición del ingrediente.

La misma secuencia afecta a los pasos.

El resultado depende de que la descarga incluya la fila hija. Si no la incluye, la edición sobrevive y puede subir durante el reintento. Esa dependencia del cursor es incorrecta.

El conflicto corresponde a la receta. Nadie había modificado remotamente el ingrediente.

**Propuesta mínima**

Separar las consultas de pendientes según su finalidad.

- En la subida, continuar excluyendo el contenido de recetas borradas.
- En la reconciliación de descargas, incluir también los ingredientes y pasos pendientes cuya receta tenga un borrado local todavía sin confirmar.
- Mantener `settleContentOfDeletedRecipe` cuando el borrado esté confirmado.

Añadir pruebas de 409 con recuperación de la receta y devolución, en la misma página, de ingredientes y pasos pendientes sin cambios remotos. Repetir con páginas separadas.

**Impide aprobar.**

### R82 — Media — La comparación de formularios antiguos puede seguir sobrescribiendo textos remotos por diferencias de normalización

**Ubicación**

- `Repositories.kt:139-141,712-719,1489-1492,1592-1595`
- `NotesScreens.kt:301-303,315-317`
- `StockScreens.kt:358-363,415-418`
- `SyncService.java:1230-1241`

**Origen.** La sobrescritura de campos completos ya existía. La corrección de R73 reduce el problema, pero compara valores mostrados sin normalizar con valores introducidos ya recortados.

**Escenario concreto**

1. Una nota descargada contiene `Pan` seguido de U+00A0. Java conserva ese carácter al aplicar `String.trim()`.
2. A abre la nota. El cuerpo mostrado conserva U+00A0.
3. B modifica el cuerpo a «Comprar pan integral». A descarga el cambio mientras mantiene abierto el formulario.
4. A únicamente cambia la casilla de fijar la nota.
5. `NoteForm` aplica `body.trim()` de Kotlin y entrega `Pan`.
6. `edited` compara el texto original con U+00A0 y el texto recortado sin ese carácter. Los considera distintos.
7. Se guarda `Pan` sobre la versión actual de Room y la siguiente subida puede sobrescribir el texto de B sin conflicto.

La prueba de R74 comprueba la huella de contenido. No cubre esta comparación del formulario.

**Propuesta mínima**

Comparar lo mostrado y lo introducido con la misma normalización de formulario, o conservar los valores originales hasta decidir qué campos se modificaron realmente.

Añadir una prueba con U+00A0, edición remota intermedia y cambio local exclusivo de `pinned`.

**Puede ir a una tarea posterior**, preferentemente junto con los conflictos del sprint 2.3.

### R83 — Media — El formulario de renombrar una lista sigue generando una escritura aunque el usuario no cambie el nombre

**Ubicación**

- `Repositories.kt:1417-1425`
- `ShoppingEditors.kt:195-203`
- `RecetasApp.kt:794-798`

**Origen.** Anterior a esta tarea. La corrección de formularios de compra modifica `updateItem`, pero deja fuera `renameList`.

**Escenario concreto**

1. A abre el diálogo de renombrar una lista llamada «Compra», en v3.
2. B cambia el nombre a «Compra del sábado».
3. La sincronización de A descarga v4.
4. A pulsa «Guardar» sin cambiar el texto inicial.
5. `renameList` relee la lista actual, copia «Compra» y marca la fila con versión −4.
6. El servidor acepta la escritura y se pierde el nombre elegido por B.

Incluso sin concurrencia, guardar el nombre intacto genera una escritura pendiente innecesaria.

**Propuesta mínima**

Aplicar el mismo criterio de `edited` empleado en los demás formularios y omitir el `upsert` cuando el resultado coincida con la fila actual.

**Puede ir a una tarea posterior.**

### R84 — Baja — Recuperar un alta de compra cuya respuesta se perdió puede provocar una actualización redundante

**Ubicación**

- `Repositories.kt:229-231,954-975,1198-1200`
- `SyncService.java:761-797,800-858`
- `ShoppingListItemEntity.java:147-156,167-169`

**Origen.** El tratamiento especial de la compra durante la descarga ya existía. La nueva base explícita 0 hace que el reenvío de estas altas pase normalmente por la recuperación de 409.

**Escenario concreto**

1. A crea un producto de compra. El servidor lo guarda en v1 y se pierde la respuesta.
2. A no vuelve a modificarlo.
3. El reenvío con base 0 recibe 409.
4. La descarga devuelve el mismo producto en v1.
5. `applyPulledShopping` llama a `mergePulled` sin `serverWinsWithoutBase`.
6. La fila idéntica queda pendiente con versión −1.
7. El reintento vuelve a escribirla y el servidor incrementa su versión.

No se duplica el registro, pero sí se produce una actualización innecesaria. Puede generar conflictos evitables para otro dispositivo que haya descargado v1.

**Propuesta mínima**

Cuando una fila local de versión 0 y la fila remota v1 tengan el mismo contenido normalizado y estado, aceptar directamente la fila remota. Conservar como pendiente únicamente la edición o el borrado posterior.

Añadir una prueba que compruebe el número de escrituras efectivas y la versión final del servidor.

**Puede ir a una tarea posterior.**

## 2. Resolución de la ronda anterior

| Hallazgo | Estado | Comprobación |
|---|---|---|
| R70 | **Resuelto en su escenario original** | Las altas y borrados de despensa y notas envían base 0. La descarga distingue v1 de versiones posteriores. R80 identifica el problema que permanece en favoritos. |
| R71 | **Resuelto** | `detachFromDeletedRecipes` exige borrado confirmado. La desvinculación preventiva se limita a la copia enviada y se conserva la asociación local ante el rechazo del borrado. |
| R72 | **Resuelto en su escenario original** | `unmarkedAfterwards` decide por receta y prescinde de la hora cuando existe alguna predicción aplicable. R80 afecta al mismo identificador, mediante otro recorrido. |
| R73 | **Parcialmente resuelto** | Los campos ordinarios sin modificar conservan la versión actual de Room. Permanece el caso de normalización de R82. |
| R74 | **Resuelto en su escenario original** | La huella recorta caracteres hasta U+0020 y distingue `Pan` de `Pan` seguido de U+00A0. |
| H71 | **Resuelto** | Despensa y notas recortan al guardar, los campos opcionales vacíos se convierten en `null` y desaparece `CreateNoteRequestDto`. |
| H72 | **Parcialmente resuelto** | La asociación de notas queda protegida y la fusión de campos ordinarios funciona. R82 conserva un caso límite de sobrescritura. |

## 3. Revisión transversal

### Reconocimiento de cambios propios

`Repositories.kt:170-194,215-242,915-933`

La huella incluye los campos editables de cada tipo, el identificador de receta de la nota y las posiciones de ingredientes, pasos y productos.

He comprobado los siguientes aspectos.

- El orden de campos es determinista.
- El prefijo de longitud diferencia las concatenaciones de campos.
- Los valores nulos tienen una representación diferenciada.
- Los decimales se normalizan mediante `BigDecimal.valueOf`, escala 3 y `HALF_UP`.
- La comparación de versión evita reconocer como propia una escritura idéntica de una versión posterior.
- Identificador, versión y contenido deben coincidir para las ediciones reconocidas mediante `sent_changes`.

Permanece el riesgo declarado de que otra persona escriba exactamente el mismo contenido sobre la misma base que un envío propio que nunca llegó. El contrato actual carece de identificador de operación que permita distinguir ambas situaciones.

No he encontrado otro fallo demostrable en el orden de campos o en el redondeo decimal del resumen.

### Conservación y limpieza de `sent_changes`

`Repositories.kt:859-891,924-944,1175-1185`

`Daos.kt:391-415`

La escritura anticipada es persistente y se realiza antes del envío. La inserción con `IGNORE` permite distinguir las huellas nuevas de las que ya existían.

Ante un rechazo HTTP, se eliminan únicamente las incorporadas para esa petición. Un rechazo posterior no destruye automáticamente una huella anterior cuya respuesta se perdió.

La limpieza general ocurre durante la aplicación de una página descargada. Un ACK seguido de una interrupción puede dejar huellas hasta la próxima descarga. La comparación de versión limita su efecto.

Los favoritos con versión 0 necesitan conservación especial hasta resolver su identificador remoto. R80 demuestra que esta protección sigue siendo insuficiente para el mismo identificador.

### Conflictos 409 y 400

`Repositories.kt:838-847,1157-1229`

Se conserva la recuperación incremental y la búsqueda desde el principio cuando la descarga incremental no explica el 409.

El reintento está limitado. Un segundo 409 puede dejar trabajo pendiente hasta otra sincronización, comportamiento ya previsto por el código.

El tratamiento de 400 descarga con protección y solo reintenta inmediatamente cuando cambia la petición. La separación provisional de notas evita que una receta pendiente de borrado invalide el lote por mantener la asociación.

R81 afecta a la selección de pendientes durante la recuperación y debe corregirse antes de considerar completo este comportamiento.

### Transacciones, sesión y cierre de la aplicación

`Repositories.kt:756-817,850-893,1038-1055,1170-1186,1242-1328`

`SessionStore.kt:120-148`

`AppContainer.kt:78`

La captura de sesión y generación de caché protege la aplicación de páginas y confirmaciones frente al vaciado de Room. La familia capturada determina el destino de las operaciones en vuelo.

La lectura y escritura de ACK, la aplicación de páginas y los cambios de favoritos están agrupados transaccionalmente. Las llamadas HTTP quedan fuera de las transacciones de Room.

`NonCancellable` protege frente a la cancelación cooperativa durante el envío y el tratamiento de la respuesta. Un proceso terminado por el sistema sigue dependiendo de la persistencia previa y de la reconciliación posterior.

La prueba de reapertura de la base de datos aporta evidencia para este último mecanismo.

Continúa el riesgo ya documentado de dejar atrás pendientes al cerrar sesión o cambiar de familia antes de completar la subida. Corresponde al sprint 6.2.

No he identificado una regresión adicional de aislamiento entre familias en los cambios revisados.

### Migración de Room 4 a 5

`AppContainer.kt:99-103,128-133`

`Entities.kt:155-160`

`RecetasDatabase.kt:14-22,33-36`

`UpgradeSyncTest.kt:199-234`

He comparado estructuralmente los esquemas exportados 4 y 5. La única entidad añadida es `sent_changes`. Las entidades anteriores coinciden.

| Columna | Tipo SQLite | Nulabilidad |
|---|---|---|
| `id` | TEXT | NOT NULL |
| `resultVersion` | INTEGER | NOT NULL |
| `content` | TEXT | NOT NULL |
| `familyId` | TEXT | NOT NULL |

La clave primaria compuesta es `(id, resultVersion, content)`. Coincide con la migración y la entidad.

La apertura común de la aplicación registra `MIGRATION_4_5`. No se introduce una migración destructiva.

`UpgradeSyncTest` reconstruye una base desde el esquema exportado de versión 4, introduce un pendiente, abre la base con el constructor real y comprueba su recuperación tras una respuesta perdida. Es evidencia relevante para la migración.

Queda pendiente la actualización desde una instalación real de la 1.5.0. No he encontrado una discrepancia estructural que justifique bloquear por la migración.

### Rendimiento

`Repositories.kt:901-918,939-945,1309-1310`

`Daos.kt:399-415`

Se mantiene R66.

- Se cargan las huellas de la familia por página.
- `sentFromHere` realiza búsquedas lineales.
- `unmarkedAfterwards` cruza retiradas y predicciones.
- `remarkedFavorites` consulta los favoritos retirados por cada nueva marca.
- `forgetSettled` recorre pendientes de varias tablas.

La clave primaria de `sent_changes` no empieza por `familyId`.

No dispongo de mediciones que justifiquen otro índice o una modificación del esquema. Mantendría R66 como tarea posterior. La primera mejora que evaluaría sería agrupar en memoria las huellas por identificador y versión.

## 4. Evaluación de las pruebas

La cobertura aportada es sustancial y mejora respecto a la ronda anterior.

| Prueba | Qué acredita |
|---|---|
| `ConcurrentEditSyncTest.kt:444-463` | Conservación de la asociación de una nota cuando se rechaza el borrado de la receta. |
| `ConcurrentEditSyncTest.kt:481-500` | Recuperación de una nota desvinculada tras perderse la respuesta. |
| `ConcurrentEditSyncTest.kt:507-589` | Conflictos de altas sin confirmar, altas editadas o borradas y bases enviadas. |
| `ConcurrentEditSyncTest.kt:644-717` | Conservación de campos ordinarios, recorte al guardar y ausencia de pendientes en formularios intactos. |
| `ConcurrentEditSyncTest.kt:719-729` | Distinción del espacio no separable en la huella. |
| `ConcurrentEditSyncTest.kt:1049-1069` | Corrección concreta de R72 con varias retiradas y reloj adelantado. |
| `RecipeSaveTest.kt:189-202` | Alta de receta sin respuesta seguida de cambios remotos. |
| `RecipeSaveTest.kt:206-218` | Persistencia de la información necesaria tras cerrar y reabrir la base. |
| `UpgradeSyncTest.kt:199-234` | Migración desde el esquema 4 y conservación de un pendiente. |

Las pruebas generativas de favoritos mantienen siete operaciones, tres estados iniciales y longitud tres. Representan **1.029 secuencias**, con una sola persona actuando.

Esa cobertura no demuestra la conservación de una marca posterior de otra persona con el mismo identificador. R80 exige introducir esa segunda persona en el escenario.

Tampoco he encontrado una prueba que reúna las cuatro condiciones de R81.

1. Edición pendiente de un ingrediente o paso existente.
2. Borrado local de su receta.
3. Rechazo del borrado por modificación remota exclusiva de la receta.
4. Descarga que incluye también la versión sin modificar del contenido pendiente.

La prueba de guardar sin cambios tampoco cubre el diálogo de renombrar listas ni la combinación de normalización Unicode y edición remota intermedia.

Los errores introducidos deliberadamente constituyen evidencia complementaria declarada por el implementador. No he repetido esas mutaciones.

## 5. Validación ejecutada

- Comprobación del commit solicitado y de las diferencias respecto al árbol actual. El commit posterior solo modifica archivos de coordinación y evidencia.
- Comparación de `diff-tarea.patch` con el diff de Android entre `aea0fb2` y `02c28a5`. Coinciden las 4.689 líneas.
- Comparación de `diff-correccion.patch` con el diff de Android entre `7a5b848` y `02c28a5`. Coinciden las 848 líneas.
- Cálculo del SHA-256 de `evidencia.json` y del archivo de evidencia versionado. Ambos coinciden con la huella solicitada.
- `git diff --check` del rango de Android, sin incidencias.
- Contraste del código de Android con `SyncService.java` y las operaciones de incremento de versión del servidor.
- Comparación estructural de los esquemas exportados de Room 4 y 5.
- Lectura de los informes anteriores, las pruebas relevantes, `HANDOFF.md`, el registro y la evidencia.
- Suma independiente de los resultados por clase de `tests.txt`. **372 pruebas, cero omitidas, fallos o errores**, según el archivo aportado.
- Revisión de `scan.txt`. Semgrep registra cero hallazgos y TruffleHog tres coincidencias no verificadas en ejemplos de prueba o documentación, sin bloqueantes.
- Consulta de las colas de revisión con Node 24.24.0.

La validación de autoría no pudo completarse. `--authorship` recibió `EPERM` al intentar crear un directorio temporal para comprobar una fusión. No otorgo un resultado favorable a esa comprobación.

## 6. Validación no ejecutada

- Gradle, por la restricción expresa de solo lectura.
- Compilación de APK de depuración o release.
- Reproducción dinámica de R80 a R84.
- Ejecución independiente de Semgrep, TruffleHog o las mutaciones.
- Emulador, servidor y base de pruebas.
- Móvil real y actualización desde una instalación de la 1.5.0.
- Mediciones de rendimiento con grandes cantidades de pendientes.
- Comprobador `owasp-compliance-checker`, no disponible en este entorno. Se aplicaron los criterios pertinentes de la guía `owasp-security` durante la revisión estática.
- iOS, excluido expresamente.

No se han modificado archivos, creado commits ni lanzado subagentes.

## 7. Decisión y siguiente ronda

**Correcciones necesarias antes de aprobar**

- **R80.** Proteger las retiradas de favoritos sin confirmar frente a versiones posteriores del mismo identificador.
- **R81.** Conservar los cambios pendientes de ingredientes y pasos cuando se rechaza el borrado de su receta.

**Pueden aplazarse**

- R82, normalización de campos de formularios antiguos.
- R83, renombrado de listas sin cambios efectivos.
- R84, actualización redundante de altas de compra recuperadas.
- R66 y R55, rendimiento pendiente de medición.
- R31 y R33, comunicación de conflictos, según el alcance acordado.

**Revisiones pendientes.** Google Antigravity conserva su revisión de diseño y riesgo según el registro consultado. Codex requiere una nueva ronda de corrección después de resolver R80 y R81 y renovar la evidencia.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**No recomiendo integrar el commit revisado.**
