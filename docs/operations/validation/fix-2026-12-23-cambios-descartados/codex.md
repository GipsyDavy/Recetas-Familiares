Commit: abc9da676c957c09bb99de10a695b0dafca4f92f
Evidencia-SHA256: 11ba96c6430514274b8c0aac0c6c1cbd68bf2e6424ef40535c6e8f51b4f5b052
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-cambios-descartados` · Ronda 2 de 3.

**Impiden aprobar R190 y R191.** Las correcciones resuelven los escenarios principales de la ronda anterior, pero introducen dos caminos en los que puede desaparecer un aviso legítimo. Ambos se pueden corregir dentro de Android.

## 1. Hallazgos

### R190 — Alta — Un cambio nuevo realizado entre páginas puede perderse sin aviso

**Impide aprobar. Introducido por la corrección de R183.**

Ubicación en `data/repository/Repositories.kt:858,965-966,998,1094-1096,1124-1125`.

El conjunto `restored` conserva los identificadores de las recetas y listas cuyo borrado local fue rechazado durante la descarga. Las páginas posteriores utilizan ese conjunto para suprimir los avisos de su contenido.

El problema es que identifica al padre durante toda la descarga, sin distinguir cuándo se hizo el cambio del hijo.

**Escenario concreto**

1. Se borra localmente una lista que otra persona ha modificado.
2. El servidor rechaza la subida con un 409.
3. La primera página de recuperación devuelve la lista activa. Room la recupera y se registra `DELETE`.
4. La persona pulsa «Entendido» o «Más tarde».
5. Mientras llega otra página, marca un producto de esa lista que todavía conserva localmente la versión 3.
6. La siguiente página devuelve la versión 4 del producto, con un cambio diferente realizado por otra persona.
7. `mergePulled` sustituye el producto pendiente porque está recuperando el conflicto.
8. `items.discarded` contiene el descarte, pero el filtro de la línea 1124 lo elimina porque la lista pertenece a `restored`.

La marca recién realizada desaparece sin aviso. El aviso anterior de que la lista no se borró tampoco informa de esta pérdida.

Existe el mismo problema para ingredientes y pasos en las líneas 965-966.

La escritura entre páginas es posible porque cada página tiene su propia transacción y las operaciones del formulario y de los productos no están bloqueadas durante las llamadas HTTP.

**Propuesta mínima**

Limitar la supresión al contenido pendiente que pertenecía al borrado rechazado. Conservar durante la descarga la identidad y el estado de esas filas en el momento de recuperar el padre. Si una fila se modifica después, debe volver a ser elegible para aviso.

Añadir pruebas de recuperación paginada que introduzcan una escritura local entre las dos respuestas, tanto para una lista como para una receta. Comprobar también el caso sin escritura posterior, que debe seguir produciendo únicamente `DELETE`.

### R191 — Alta — El borrado posterior de una lista puede eliminar avisos pendientes de otra sincronización

**Impide aprobar. Introducido por la corrección de R183.**

Ubicación en `data/repository/Repositories.kt:1106-1115,1461,1529-1535` y `data/local/Daos.kt:256-257,414-419`.

Al recibir una lista borrada, se recuperan todos sus productos, incluidos los que ya estaban borrados. Después se buscan sus avisos `EDIT_OF_DELETED` y se eliminan por `occurrence`.

La eliminación ocurre antes de comprobar si corresponde generar un aviso sustitutivo de la lista. Tampoco se comprueba que esos avisos procedan de la descarga actual.

**Escenario concreto**

1. Se modifica localmente el producto «Pan».
2. Otra persona borra únicamente ese producto.
3. La sincronización genera el aviso `EDIT_OF_DELETED` de «Pan».
4. Se pulsa «Más tarde». El aviso sigue pendiente en Room.
5. Posteriormente, la propia persona borra la lista.
6. El servidor acepta el borrado. El ACK deja la lista borrada y conserva el producto confirmado como borrado.
7. El siguiente pull recibe la lista borrada.
8. `findByList` encuentra «Pan» y `noticeDao.forget` elimina su aviso pendiente.
9. `knownLists.any { it.id == list.id && !it.deleted }` es falso, por lo que tampoco se genera un aviso de lista.

El aviso aplazado desaparece sin que la persona haya pulsado «Entendido».

La prueba `borrar la lista no cambia el aviso de un producto que ya habia perdido` cubre un aviso anterior de tipo `EDIT`. El filtro problemático selecciona precisamente el otro tipo, `EDIT_OF_DELETED`.

**Propuesta mínima**

Consolidar únicamente las incidencias de productos generadas por la descarga que se está reconciliando y que pertenecen al borrado de la lista. Conservar sus `occurrence` durante esa descarga y evitar eliminar indiscriminadamente los avisos históricos del mismo tipo.

Añadir una prueba con dos sincronizaciones independientes, un aviso previo `EDIT_OF_DELETED` aplazado y un borrado posterior de la lista aceptado por el servidor. El aviso anterior debe conservarse con su misma identidad.

Aplicar el mismo criterio de procedencia a `Repositories.kt:959`, donde un `EDIT` histórico de receta puede convertirse en `EDIT_OF_DELETED` al recibir un borrado posterior independiente.

### R192 — Media — Quitar el primer ingrediente o paso puede provocar un aviso falso de edición

**Aplazable. La renumeración es anterior a esta tarea. La interpretación como descarte es nueva.**

Ubicación en `data/repository/Repositories.kt:232-233,356-363,954-963` y `data/repository/RecipeSaveTest.kt:486-504`.

Al quitar una fila, `editedContent` vuelve a numerar las siguientes. Las que cambian de posición quedan pendientes con `deleted = false`.

Si otra persona borra la receta, `isLostWithParent` interpreta esas filas renumeradas como cambios propios perdidos.

**Escenario concreto**

- Una receta contiene «Harina» en posición 1 y «Huevos» en posición 2.
- Aquí se quita únicamente «Harina».
- «Huevos» pasa a posición 1 y queda pendiente.
- Otra persona borra la receta.
- Se genera `EDIT_OF_DELETED` por «Huevos», aunque la única acción solicitada fue quitar «Harina».

La prueba existente utiliza `take(1)`. Elimina el último ingrediente o paso y deja intacta la posición del primero. Por eso no detecta esta variante.

**Propuesta mínima**

Añadir los casos `drop(1)` y eliminación intermedia. Evitar que una renumeración derivada exclusivamente de una retirada se contabilice como edición perdida, conservando el aviso cuando exista una reordenación intencionada o una modificación real.

Puede abordarse después porque produce un aviso innecesario y no una pérdida adicional de datos.

### R193 — Baja — «Más tarde» no conserva el aplazamiento durante una recreación de la actividad

**Aplazable. Introducido en esta ronda.**

Ubicación en `ui/DiscardedChangesDialog.kt:32-35,41`.

`postponed` utiliza `remember`. Una recreación de la actividad destruye ese estado, aunque la persona continúe utilizando la aplicación.

**Escenario concreto**

La persona pulsa «Más tarde» y gira el dispositivo. Si Android recrea la actividad, los avisos permanecen en Room y vuelven a mostrarse inmediatamente.

**Propuesta mínima**

Mantener las incidencias aplazadas en un estado del `ViewModel` asociado a la sesión de uso, con el ciclo de vida adecuado para que vuelvan a mostrarse al abrir nuevamente la aplicación.

Añadir una prueba de recreación.

### R194 — Baja — La prueba de reversión acepta cualquier excepción

**Aplazable. Mejora de la prueba de R186.**

Ubicación en `data/repository/DiscardedChangeTest.kt:383-394`.

La prueba instala correctamente un disparador SQLite que aborta la inserción. Después utiliza `runCatching` sin examinar su resultado.

Si una regresión provoca una excepción antes de alcanzar el disparador, pueden seguir cumpliéndose las tres comprobaciones finales.

**Propuesta mínima**

Comprobar que la ejecución falla por el error provocado por el disparador, examinando la excepción o su causa. Mantener las comprobaciones actuales de pendientes, avisos y cursor.

La estructura transaccional del código es correcta. Esta reserva afecta a la capacidad de la prueba para demostrar el motivo concreto de la reversión.

## 2. Estado de los hallazgos de la ronda 1

| Hallazgo | Resultado de la ronda 2 |
|---|---|
| R180 | Resuelto. El diálogo filtra por la familia activa y reinicia el lote al cambiar de familia. |
| R181 | Resuelto. La acción captura el lote representado. |
| R182 | Resuelto para «Entendido». La identidad `occurrence` distingue incluso avisos posteriores idénticos. R191 afecta a otra operación de borrado. |
| R183 | Resueltos los órdenes de llegada originales en descargas sin nuevas escrituras. La corrección introduce R190 y R191. |
| R184 | Resuelto cuando se conoce la llegada del contenido. Permanece el residuo documentado del padre recibido antes que el alta sin confirmar. |
| R185 | Residuo anterior documentado. Fuera del cierre solicitado. |
| R186 | Resuelto en implementación y con prueba específica. Reserva R194. |

## 3. Comprobación de `mergePulled`

Referencia en `data/repository/Repositories.kt:219-278,286-288`.

| Rama | Evaluación |
|---|---|
| Sin pendiente local | Se aplica la fila remota sin aviso. Correcto. |
| Alta local intacta y borrado remoto | No avisa. Correcto según el criterio acordado. |
| Alta local modificada después de crearse y borrada remotamente | Genera `EDIT_OF_DELETED`. Correcto. |
| Alta local y contenido remoto equivalente | No avisa. Correcto. |
| Alta sin confirmar frente a versión remota 1 | Conserva la modificación posterior sobre la versión recibida. Correcto. |
| Servidor en la misma versión base | Conserva el pendiente sin aviso. Correcto. |
| Respuesta perdida reconocida mediante `sentFromHere` | Conserva la edición o retirada posterior. Correcto. |
| Conflicto durante descarga protegida | Conserva el pendiente y evita avanzar el cursor sobre el conflicto. Correcto. |
| Recuperación con contenidos diferentes | Genera `EDIT`. Correcto en la clasificación individual. |
| Recuperación con contenidos equivalentes | No avisa. Correcto. |
| Borrado local rechazado con fila remota activa | Genera `DELETE`. Correcto. |
| Borrado coincidente | No avisa. Correcto. |
| Favoritos | Sin avisos, conforme a la decisión de diseño. |
| Pendientes heredados sin versión base | Permanece R185. |

Los problemas que impiden aprobar aparecen después de clasificar los descartes, al agruparlos y reconciliarlos entre páginas.

## 4. Persistencia, familia y sesión

### Room 5→6

**Favorable.**

He comparado `5.json` y `6.json`. El cambio estructural se limita a añadir `discarded_changes`, además de actualizar la versión y la identidad de Room.

Coinciden la entidad, la migración y el esquema exportado.

- Seis columnas `TEXT NOT NULL`.
- Clave primaria `id`.
- Columna `occurrence` incluida.
- Migración registrada en `AppContainer.openDatabase`.
- Sin alteración de las tablas anteriores.

La prueba de migración reconstruye la versión 5 desde el esquema exportado, introduce un registro pendiente en `sent_changes` y comprueba su conservación al abrir la versión 6.

No demuestra por sí sola la actualización real desde la versión publicada con Room 4.

### Atomicidad

**Favorable.**

`Repositories.kt:801-803,917-1000` mantiene dentro de la misma transacción de Room la lectura de pendientes, la reconciliación, las escrituras y el registro de avisos.

El cursor se actualiza después de aplicar satisfactoriamente la página.

El cursor pertenece a `SessionStore`, por lo que no comparte una transacción SQLite con Room. El orden existente permite repetir páginas si la aplicación se interrumpe después de confirmar Room y antes de avanzar el cursor.

R186 cubre el fallo de inserción del aviso, con la reserva indicada en R194.

### Familia y cierre de sesión

**Favorable en el alcance revisado.**

- `Daos.kt:408-409` restringe la observación por familia.
- `Repositories.kt:828-832` utiliza el flujo asociado a la familia activa.
- `DiscardedChangesDialog.kt:30-35` vuelve a comprobar la familia antes de mostrar el lote.
- `Repositories.kt:919` valida la sesión dentro de la transacción.
- `RecetasViewModel.kt:243-269` mantiene el vaciado de Room al cerrar sesión y el mecanismo de reintento existente.

La incorporación de la entidad a `RecetasDatabase` incluye la tabla nueva en `clearAllTables()`.

No he identificado un camino nuevo que muestre avisos de otra familia en los escenarios revisados.

La prueba Compose utiliza flujos simulados. No constituye una prueba integral de cierre de sesión, vaciado de Room y acceso posterior con otra cuenta.

### Confirmación de avisos

**Favorable para la acción «Entendido».**

El lote capturado y el borrado por `occurrence` corrigen las dos carreras principales de la ronda anterior. Las pruebas incluyen la sustitución por una incidencia posterior con texto idéntico.

R191 pertenece a la consolidación automática durante la sincronización.

## 5. R112, R33, R160 y R161

**R112 — Favorable.** `Repositories.kt:648-690` conserva los campos actuales que la persona dejó intactos en el formulario. La cantidad y su unidad se tratan conjuntamente. Las pruebas nuevas comprueban cambios concurrentes de nombres, cantidades, unidades, notas, instrucciones y temporizadores.

**R33 — Sin cambio requerido.** Se mantiene la decisión anterior de conservar el contenido editado cuando el servidor rechaza el borrado de una receta.

**R160 — Resuelto.** Las expectativas de los mensajes de cantidad y umbral son literales independientes de las constantes de producción.

**R161 — Resuelto.** Se incorpora la secuencia específica de cinco operaciones desde `REMOVED` y se comprueba la identificación de la marca pendiente.

## 6. Validación

### Ejecutada personalmente

| Comprobación | Resultado |
|---|---|
| Inspección del rango completo solicitado | Realizada |
| Inspección de las correcciones y los informes de ronda 1 | Realizada |
| Correspondencia del código Android del árbol actual con `abc9da6` | Sin diferencias |
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia versionada | Coincide |
| Comparación de esquemas Room 5 y 6 | Favorable |
| `git diff --check` sobre Android | Sin incidencias |
| Suma independiente de `tests.txt` | 453 pruebas en 40 clases |
| Consulta de las tres colas de revisión | Realizada |
| Validador `--authorship` | No completado por `EPERM` al intentar crear un directorio temporal |

El `HEAD` del entorno es `774deea`. Las diferencias posteriores al commit solicitado afectan al registro, al relevo y a la evidencia. No afectan al código Android revisado.

Los hallazgos R190 a R194 proceden del análisis estático de las secuencias y las pruebas. No los he reproducido ejecutando Android.

### Evidencia aportada por el implementador

- Android, 453 pruebas, cero omitidas, cero fallos y cero errores.
- APK de depuración declarada.
- Semgrep sin hallazgos.
- TruffleHog con tres coincidencias no verificadas en ejemplos y pruebas, sin bloqueantes.
- 59 casos de fallos introducidos deliberadamente, según la declaración del implementador. No he reproducido esos ensayos.

### No ejecutada personalmente

- Gradle, pruebas Android y compilaciones.
- Robolectric y pruebas Compose.
- Emulador y dispositivo físico.
- Compilación release.
- Actualización desde la instalación publicada 1.5.0.
- Semgrep, TruffleHog y pruebas de mutación.
- `owasp-compliance-checker`, no disponible en esta sesión. No declaro un resultado de conformidad OWASP.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Condiciones para aprobar en la ronda 3

1. **R190.** Una edición nueva realizada entre páginas debe generar aviso si se descarta, aunque su receta o lista haya sido recuperada anteriormente durante la misma descarga.
2. **R191.** La consolidación de avisos de una cascada debe preservar las incidencias independientes de sincronizaciones anteriores.
3. Incorporar pruebas de regresión para ambos escenarios y renovar la evidencia sobre el commit corregido.

R192, R193 y R194 pueden pasar a una tarea posterior. No condiciono la aprobación a resolver R185, los demás residuos documentados, H174 ni el sprint 2.3c.

**Revisiones pendientes:** Codex, ronda 3 tras las correcciones. Google Antigravity, ronda 2 según el registro consultado.

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**
