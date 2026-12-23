Commit: c2ba0f182bea0143eae215a375e07585b655f959
Evidencia-SHA256: eef4aa53c070f99d1e58c584104388cf385596a36cf477587a85c42a94bbb832
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-23-cambios-descartados` · Ronda 3 de 3.

**R190 y R191 están resueltos en los escenarios denunciados. También R194 y H181.** La revisión del rango completo identifica un problema adicional que puede bloquear persistentemente la sincronización de una familia. Es R195 y constituye el motivo del veredicto.

## 1. Hallazgos

### R195 — Alta — El borrado de una lista con suficiente historial puede bloquear la sincronización

**Impide aprobar. Introducido en esta tarea durante la corrección de la ronda 1, en `abc9da6`. Sigue presente en la ronda 3.**

**Ubicación**

- `data/repository/Repositories.kt:1129-1138`
- `data/local/Daos.kt:256-257,414-419`
- `data/repository/Repositories.kt:854`
- `ui/RecetasViewModel.kt:943-945`

Al recibir el borrado de una lista, el código recupera todos sus productos y busca los avisos correspondientes mediante esta consulta:

```kotlin
noticeDao.findByIds(items.map { it.id })
```

El DAO utiliza:

```kotlin
@Query("SELECT * FROM discarded_changes WHERE id IN (:ids)")
```

`findByList` incluye los productos borrados anteriormente. Por tanto, el tamaño de la consulta depende del historial completo de la lista, aunque la descarga actual contenga una sola fila.

Room expande la colección en parámetros individuales. La [documentación oficial de Room](https://developer.android.com/reference/androidx/room/Query) advierte del límite de 999 parámetros en las implementaciones SQLite sujetas a ese límite.

**Escenario concreto**

1. Una familia reutiliza una lista de la compra durante meses.
2. Entre productos incorporados y posteriormente retirados, Room conserva 1.000 filas asociadas a esa lista. Pueden quedar muy pocos productos visibles.
3. Otra persona borra la lista.
4. Android descarga el borrado.
5. `findByList` devuelve las 1.000 filas.
6. `noticeDao.findByIds` construye una consulta con 1.000 parámetros.
7. En un dispositivo con el límite de 999, SQLite rechaza la consulta con `too many SQL variables`.
8. La transacción se deshace y el cursor no alcanza el final de la descarga.
9. El siguiente intento vuelve a encontrar la misma lista y el mismo historial.

El fallo puede producirse incluso sin ningún aviso pendiente. El filtro por `occurrence` se ejecuta después de la consulta problemática.

La consecuencia es que una lista concreta puede impedir que se apliquen también los cambios posteriores de recetas, despensa y notas de esa familia.

Existe además el mismo riesgo en `forget(occurrences)` cuando se acumulan suficientes avisos sin confirmar. En ese caso afecta a «Entendido».

**Comprobación ejecutada**

He reproducido en SQLite en memoria la expansión de la consulta con el límite de parámetros fijado explícitamente en 999.

| Parámetros | Resultado |
|---:|---|
| 999 | Consulta correcta |
| 1.000 | `too many SQL variables` |

La herramienta SQLite disponible tenía originalmente un límite de 32.766. La reproducción demuestra el fallo bajo el límite indicado. No constituye una ejecución en Android ni demuestra que todos los dispositivos compatibles tengan ese límite.

**Propuesta mínima**

- Dividir las consultas `findByIds` de avisos en grupos de, por ejemplo, 900 identificadores.
- Dividir también `forget` en grupos equivalentes.
- Mantener todos los grupos dentro de la misma transacción de Room. Para «Entendido», envolver la operación completa en una transacción.
- Conservar el filtrado por `occurrence` de esta ronda.
- Añadir una regresión con una lista que tenga más de 999 productos históricos, incluyendo productos borrados, y comprobar que la descarga finaliza.
- Añadir otra prueba que confirme más de 999 avisos y conserve las incidencias posteriores que todavía no se han mostrado.

El problema es adicional a las consultas preexistentes de sincronización. La consulta nueva sobre todo el historial de una lista introduce un camino de fallo que no existía en la base de esta tarea.

### R196 — Media — La consolidación puede retirar un aviso aplazado durante la propia descarga

**Aplazable. Caso residual de la agrupación introducida en esta tarea.**

**Ubicación**

- `data/repository/Repositories.kt:1113-1116,1129-1138,1634-1642`
- `data/repository/DiscardedChangeTest.kt:404-427`

La protección de R191 distingue correctamente las descargas mediante `occurrence`. Sin embargo, dentro de una misma descarga se eliminan los avisos de productos antes de comprobar si se va a generar un aviso sustitutivo de lista.

**Escenario concreto**

1. Aquí se modifica «Pan».
2. Otra persona borra el producto y posteriormente borra la lista.
3. Durante la recuperación, la primera página trae el producto borrado.
4. Se genera `EDIT_OF_DELETED` para «Pan».
5. La persona pulsa «Más tarde».
6. Antes de recibir la página siguiente, borra localmente la lista, que aún aparece disponible.
7. La página siguiente trae el borrado remoto de la lista.
8. `itemNotices` encuentra el aviso de «Pan», porque pertenece a esta descarga.
9. `noticeDao.forget` lo elimina.
10. `knownLists.any { it.id == list.id && !it.deleted }` es falso y no se genera un aviso sustitutivo.

El aviso aplazado desaparece sin «Entendido».

La prueba nueva cubre correctamente dos descargas independientes, pero no esta intercalación dentro de una sola descarga.

Lo considero aplazable porque la persona ha decidido borrar también la lista y el criterio de producto establece que los borrados coincidentes no necesitan aviso. Existe una ambigüedad entre ese criterio y conservar un aviso que ya se había presentado y aplazado.

**Propuesta mínima**

Eliminar los avisos de productos únicamente cuando se vaya a guardar efectivamente el aviso sustitutivo de lista. Añadir una prueba que ejecute el borrado local entre las dos respuestas.

Si se decide que borrar voluntariamente la lista equivale a descartar estos avisos de la misma descarga, documentar expresamente esa excepción.

## 2. Estado de las correcciones solicitadas

| Hallazgo | Resultado de la ronda 3 |
|---|---|
| R190 — Alta | **Resuelto.** La comparación utiliza la fila pendiente completa. Una edición posterior vuelve a ser elegible para aviso. |
| R191 — Alta | **Resuelto.** Los avisos de productos procedentes de descargas anteriores conservan su incidencia. |
| H181 | **Resuelto.** La comprobación de los avisos anteriores de receta exige que pertenezcan a la descarga actual. |
| R194 — Baja | **Resuelto.** La prueba comprueba que la excepción o alguna de sus causas contiene el mensaje del disparador. |
| R192 — Media | Aplazado y documentado. Sin agravamiento identificado en esta ronda. |
| R193 y H180 — Baja | Aplazados y documentados. |
| R185 — Media | Residuo anterior documentado. Fuera del cierre solicitado. |
| H182 — Baja | Pendiente del commit de cierre anunciado. |

### R190

En `Repositories.kt:220-239,278-280,1017-1018,1124-1127,1143-1146`, `DownloadNotices.content` conserva las filas que se tuvieron en cuenta al generar el aviso.

Las entidades son clases de datos. La comparación incluye contenido, versión, estado de borrado y marcas temporales.

La solución distingue correctamente:

- Contenido pendiente anterior que ya se había contado con su padre.
- Contenido que estaba confirmado y se modifica entre páginas.
- Contenido que ya estaba pendiente y se vuelve a modificar.
- Contenido perteneciente a otra receta.

Las pruebas de `DiscardedChangeTest.kt:358-402` ejercitan esas diferencias mediante escrituras entre respuestas simuladas.

### R191 y H181

En `Repositories.kt:880,978,1017,1132-1135`, la procedencia se comprueba mediante la identidad de cada incidencia.

Una nueva ejecución de `pullOnce` crea otro `DownloadNotices`. Los avisos persistidos de descargas anteriores no pertenecen a ese conjunto.

La prueba de `DiscardedChangeTest.kt:404-427` conserva la colección completa de entidades y comprueba su igualdad después del borrado posterior. Comprueba también la permanencia del `occurrence`, que era la parte relevante del problema.

R196 describe una intercalación diferente dentro de la descarga actual.

## 3. Comprobación de `mergePulled`

Referencia en `data/repository/Repositories.kt:242-251,267-310`.

| Rama | Evaluación |
|---|---|
| Sin pendiente local | Aplica la fila remota sin aviso. Correcto. |
| Alta local intacta y borrada remotamente | No avisa. Correcto según el criterio acordado. |
| Alta local editada posteriormente y borrada remotamente | Genera `EDIT_OF_DELETED`. Correcto. |
| Alta sin confirmar con contenido equivalente | No avisa. Correcto. |
| Alta modificada frente a versión remota 1 | Conserva la modificación posterior sobre la versión recibida. Correcto. |
| Versión remota igual a la base | Conserva el pendiente sin aviso. Correcto. |
| Envío propio reconocido y modificación posterior | Conserva la modificación o retirada posterior. Correcto. |
| Conflicto durante descarga protegida | Conserva el pendiente y evita avanzar el cursor sobre el conflicto. Correcto. |
| Recuperación con contenido diferente | Genera `EDIT`, salvo contenido ya contabilizado. Correcto. |
| Recuperación con contenido equivalente | No avisa. Correcto. |
| Borrado local rechazado con fila remota activa | Genera `DELETE`. Correcto. |
| Borrado en ambos dispositivos | No avisa. Correcto. |
| Fila pendiente ya contabilizada sin cambios posteriores | Evita duplicar el aviso. Correcto. |
| Fila pendiente contabilizada y modificada después | Vuelve a evaluar el descarte. Correcto. |
| Copias antiguas sin versión base | Permanece la excepción documentada en R185. |
| Favoritos | Sin aviso por decisión expresa de producto. |

No he identificado una regresión adicional en la selección individual de filas de `mergePulled`.

## 4. Recetas, listas y descargas paginadas

### Recetas

En `Repositories.kt:954-985` se capturan los ingredientes y pasos pendientes antes de escribir las recetas recibidas.

Esto permite detectar contenido pendiente aunque después el borrado de la receta deje esas filas fuera de las consultas habituales.

La agrupación funciona en los escenarios comprobados:

- Receta y contenido en la misma página.
- Receta antes que el contenido.
- Contenido antes que la receta.
- Borrado local y remoto coincidentes.
- Recuperación de una receta cuyo borrado local fue rechazado.
- Edición posterior entre páginas.
- Cambios independientes dentro de otras recetas.

Se mantienen los residuos reconocidos sobre renumeración y altas cuya llegada se desconoce cuando primero llega el borrado del padre.

### Listas

En `Repositories.kt:1105-1150` se distingue la lista previamente borrada aquí de la lista activa que otra persona elimina.

El contenido pendiente se agrupa correctamente en los órdenes ordinarios de llegada. También se conserva el aviso independiente cuando se pierden tanto una edición de la lista como una edición de un producto.

Las reservas son R195 y R196.

### Descargas interrumpidas

`DownloadNotices` vive durante una ejecución de `pullOnce`. Una interrupción y reinicio pierde ese estado auxiliar.

Puede producir avisos separados de un producto y su lista, o de contenido y receta. Es el residuo ya declarado en `HANDOFF.md`.

No he encontrado evidencia de que esta ronda introduzca una pérdida adicional de datos por guardar ese estado en memoria.

## 5. Atomicidad, familia y sesión

| Comprobación | Resultado |
|---|---|
| Transacción real de Room | `Repositories.kt:824,936` utiliza `database.withTransaction`. |
| Lectura de pendientes y aplicación de la página | Dentro de la misma transacción. |
| Escritura de avisos | `Repositories.kt:1016`, antes de finalizar la transacción. |
| Consolidación y retirada de avisos de productos | Dentro de la transacción de la página. |
| Avance del cursor | Posterior a la aplicación de la página y condicionado a los conflictos. |
| Sesión invalidada durante la descarga | Se comprueba dentro de la transacción en `Repositories.kt:938`. |
| Observación por familia | `Daos.kt:408-409` y `Repositories.kt:412-416,851-852`. |
| Cambio de familia con datos antiguos todavía emitidos | Segundo filtro de familia en `DiscardedChangesDialog.kt:29-35`. |
| Cierre de sesión | La entidad pertenece a Room y queda incluida en `clearAllTables()`. |
| Cambio de usuario | Se conserva el mecanismo existente de vaciado de Room. |

La prueba de `DiscardedChangeTest.kt:458-470` instala un disparador que aborta la inserción del aviso. Comprueba el motivo del fallo, la conservación del pendiente de despensa, la ausencia de avisos y que el cursor no se actualizó.

Es una prueba pertinente de la atomicidad. No verifica individualmente la reversión de todas las tablas de la página, aunque la estructura transaccional las comprende.

No he identificado un camino nuevo que muestre avisos de otra familia.

La eliminación efectiva durante un cierre de sesión real no se ha ejecutado en esta revisión. La conclusión sobre el vaciado procede de la inspección del código y del registro de entidades de Room.

## 6. Migración Room 5 → 6

**Correcta por inspección y comparación de esquemas.**

Referencias:

- `core/AppContainer.kt:99-103,135-141`
- `data/local/RecetasDatabase.kt:15-22,38`
- `data/local/Entities.kt:158-182`
- `data/repository/DiscardedChangeTest.kt:472-494`

He comparado directamente los esquemas JSON de las versiones 5 y 6 del commit revisado.

| Comprobación | Resultado |
|---|---|
| Entidades de Room 5 | 11 |
| Entidades de Room 6 | 12 |
| Definición de las 11 entidades anteriores | Idéntica |
| Tabla añadida | `discarded_changes` |
| Columnas | `id`, `familyId`, `kind`, `name`, `change`, `occurrence` |
| Tipos | Seis columnas `TEXT NOT NULL` |
| Clave primaria | `id` |
| Coincidencia con la migración SQL | Correcta |
| Registro de la migración en `openDatabase` | Correcto |

La prueba prepara una base mediante el esquema exportado de la versión 5, introduce una fila en `sent_changes`, abre la base con el constructor de producción y comprueba que conserva esa fila y que la nueva tabla está vacía.

Demuestra una actualización desde Room 5 con conservación de ese dato representativo.

**No demuestra una actualización desde la aplicación 1.5.0 instalada con Room 4.** La cadena de migraciones está registrada, pero esa actualización concreta sigue sin ejecutarse.

## 7. Diálogo y olvido de avisos

En `ui/DiscardedChangesDialog.kt:28-61`:

- El lote visible queda congelado mientras se lee.
- «Entendido» captura las entidades mostradas.
- Los nuevos avisos tienen una identidad de incidencia distinta.
- Una sustitución posterior del mismo elemento no queda confirmada por el botón anterior.
- El cambio de familia reinicia el lote.
- «Más tarde» conserva los registros en Room.
- El toque exterior y «Atrás» están deshabilitados como mecanismos de cierre.

Las pruebas de Compose cubren el cambio de familia, la llegada de nuevos avisos, la pulsación correspondiente a una representación anterior y el aplazamiento.

`DiscardedChangeTest.kt:188-216` añade una comprobación importante contra Room real en memoria. Distingue incluso una incidencia posterior con el mismo elemento y el mismo tipo de descarte.

Se mantienen las reservas documentadas sobre giro, duración en memoria y recuento. R195 afecta también a la confirmación de lotes excepcionalmente grandes.

## 8. Edición campo a campo — R112

**Resuelto.**

Referencias en `Repositories.kt:352-385,674-710` y `RecipeSaveTest.kt:689-730`.

La escritura distingue los valores mostrados inicialmente, los introducidos y los existentes al guardar.

| Campo | Comportamiento |
|---|---|
| Nombre del ingrediente | Conserva el valor actual si el usuario no lo modificó. |
| Cantidad y unidad | Se seleccionan conjuntamente. |
| Nota del ingrediente | Se conserva independientemente de los demás campos. |
| Instrucción del paso | Independiente del temporizador. |
| Temporizador | Independiente de la instrucción. |
| Posición | Se modifica mediante una operación separada. |

Las pruebas verifican el resultado final del servidor simulado después de sincronizar. También comprueban que no se combina la cantidad introducida por una persona con la unidad elegida por otra.

El problema previo de renumeración R192 sigue siendo independiente de esta corrección.

R33 conserva el comportamiento decidido en el sprint 2.2. No solicito modificarlo en esta tarea.

## 9. Calidad y alcance de las pruebas

La cobertura aportada es sustancial y se corresponde con la mayoría de los comportamientos declarados.

| Área | Evaluación |
|---|---|
| R190 | Pruebas específicas con y sin pendiente anterior y escritura entre respuestas. |
| R191 y H181 | Prueba de dos descargas y conservación de las incidencias originales. |
| R194 | Comprueba el fallo provocado por el disparador. |
| Orden de páginas | Combinaciones explícitas para recetas y listas. |
| Aislamiento familiar | Consulta filtrada y simulación de emisión antigua en Compose. |
| Confirmación selectiva | Pruebas de repositorio, ViewModel y Compose. |
| R112 | Resultado final comprobado después de sincronizar. |
| R160 | Textos literales independientes de las constantes de producción. |
| R161 | Se amplían las secuencias de favoritos. |
| Migración | Robolectric desde el esquema 5. |
| R195 | Sin cobertura específica identificada. |
| R196 | Sin cobertura de la intercalación descrita. |

Los resultados de las pruebas de mutación comunicados por el implementador no se han reproducido de manera independiente. Los archivos de evidencia aportados no permiten reconstruir individualmente las 69 ejecuciones y sus resultados.

## 10. Validación ejecutada

He realizado las siguientes comprobaciones en solo lectura:

- Inspección del rango completo y de la corrección de la ronda 3.
- Lectura de los informes anteriores de Codex y Antigravity.
- Comparación de los identificadores de los archivos del parche de corrección con Git.
- Confirmación de que el commit posterior `2868709` únicamente modifica coordinación, relevo y evidencia.
- Comprobación de las 17 rutas Android modificadas.
- Comprobación del SHA-256 de `evidencia.json` y del archivo de evidencia registrado.
- Comparación estructural de los esquemas Room 5 y 6.
- Recuento independiente de los resultados incluidos en `tests.txt`.
- `git diff --check` del rango Android y de la corrección final, sin errores.
- Consulta de las tres colas de revisión con Node 24.
- Reproducción del límite de parámetros con SQLite en memoria.

### Evidencia aportada por el implementador

| Comprobación | Resultado registrado |
|---|---|
| Android | 456 pruebas |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Ejecución Gradle registrada | Código de salida 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas en ejemplos y pruebas |
| Escaneo | Sin bloqueantes registrados |
| APK de depuración | Declarada por el implementador |

La huella de la evidencia coincide con la solicitada y con el registro de la tarea.

### Validación no ejecutada o incompleta

- Gradle, por la restricción expresa del encargo.
- Compilación independiente del APK.
- Pruebas Android propias en Robolectric, emulador o dispositivo físico.
- Actualización desde la instalación publicada 1.5.0.
- Compilación release.
- Repetición de Semgrep, TruffleHog y pruebas de mutación.
- Reproducción de R195 mediante Room en un dispositivo Android.
- Prueba dinámica de R196.
- `--authorship` no pudo finalizar. El entorno rechazó la creación del directorio temporal `recetas-merge-tree-*` con `EPERM`.
- `--gate` no ejecutado.
- iOS, por decisión expresa del usuario.

No he modificado archivos, realizado commits, iniciado subagentes ni ejecutado Gradle.

## 11. Decisión de cierre

| Hallazgo | Severidad | Impide aprobar | Origen |
|---|---|---|---|
| R195 | Alta | **Sí** | Introducido en el sprint 2.3b, antes de esta última corrección |
| R196 | Media | No | Caso residual de la consolidación introducida en el sprint 2.3b |

Las correcciones específicas de esta tercera ronda resuelven los dos bloqueantes anteriores. No he identificado una regresión nueva atribuible exclusivamente al último commit.

R195 impide mi aprobación del conjunto porque una operación válida sobre una lista con historial suficiente puede impedir indefinidamente que una familia siga descargando cambios. El fallo tiene una corrección local y acotada.

**Se ha agotado la tercera ronda de Codex.** Conforme a `AGENTS.md` §4, corresponde registrar el resultado y pasar esta plaza a `PENDIENTE_INTERVENCION_HUMANA`, sin iniciar una cuarta ronda.

Recomiendo corregir R195 mediante una tarea sucesora H. R196 puede incorporarse a esa misma corrección o quedar documentado para una tarea posterior.

**Revisión pendiente según el registro consultado:** Google Antigravity, ronda 3, ámbito de diseño y riesgo.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
