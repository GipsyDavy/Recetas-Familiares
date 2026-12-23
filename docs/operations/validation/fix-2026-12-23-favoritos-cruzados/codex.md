Commit: 57f2e1c3f4156e5d471dbaafa1d280de9e445302
Evidencia-SHA256: acd5fa21dd05b3700efdd9851aae6bd8160e47a3e4c123f4122ae2f8f2b4777e
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-favoritos-cruzados` · Ronda 1 de 3 · Revisión independiente de corrección · Solo lectura.

Los cinco hallazgos de la ronda anterior quedan resueltos en sus escenarios originales. Sin embargo, **R110 impide aprobar**. La reconciliación de favoritos sigue permitiendo deshacer una retirada posterior de otra persona, incluso cuando Android recibió correctamente la confirmación de su primera subida.

Los escenarios siguientes proceden del análisis estático del código, del servidor y de las pruebas. No los he ejecutado contra Android.

## 1. Hallazgos

### R110 — Alta — Una segunda marca pendiente puede recuperar un favorito que otra persona retiró después de una subida confirmada

**Ubicación**

- `Repositories.kt:895-901`, `942-953`, `1358-1372`, `1603-1617`.
- `SyncService.java:945-959`.
- `FavoriteSyncSequencesTest.kt:196-215`.

**Origen.** Defecto heredado de la reconciliación de confirmaciones que la corrección actual de R100 deja abierto. La nueva función `alreadyMarked` se aplica en la descarga, pero existe otra vía por la que Android conoce que el favorito ya está activo. Esa vía es la respuesta de la subida.

**Escenario concreto**

1. Android y el servidor conocen `F`, favorito retirado en versión 2.
2. A marca la receta. Android crea `G`, activo en versión 0.
3. La descarga previa encuentra `F` retirado en versión 2. Android envía `G`.
4. Mientras la petición está en vuelo, A quita y vuelve a marcar la receta. `G` queda retirado y aparece `H`, activo en versión 0.
5. El servidor procesa la primera petición. Recupera `F` en versión 3 y devuelve `G` descartado en versión 1.
6. Android recibe correctamente la respuesta. Como `H` está activo, `unmarkedRecipes` no incluye la receta.
7. `applyAcks` guarda `F` activo en versión 3 y `G` descartado. `H` sigue activo y pendiente porque no formaba parte del lote enviado.
8. La aplicación se cierra después de confirmar la transacción de los ACK y antes de completar la descarga posterior. También basta con que falle esa descarga.
9. B retira el favorito. El servidor deja `F` retirado en versión 4.
10. Android vuelve a sincronizar. La descarga previa recibe `F` retirado en versión 4.
11. `settledMarks` no descarta `H`, porque nunca se envió y carece de versión esperada. `alreadyMarked` tampoco lo descarta, porque `F` llega retirado.
12. Android envía `H`. El servidor recupera `F` en versión 5.

| Momento | Servidor | Room |
|---|---|---|
| Estado inicial | F retirada v2 | F retirada v2 |
| Primera subida en vuelo | F retirada v2 | F retirada v2, G retirada v0, H activa v0 |
| ACK aplicado | F activa v3 | F activa v3, G retirada v1, H activa v0 |
| B retira el favorito | F retirada v4 | F activa v3, H activa v0 |
| Nueva descarga | F retirada v4 | F retirada v4, H activa v0 |
| Reintento | **F activa v5** | **F activa v5** |

**Impacto.** Se pierde la retirada posterior de B. La última intención de A ya estaba satisfecha y Android disponía de una confirmación persistida de ello.

Este escenario no necesita una respuesta de subida perdida, desfase de relojes ni dos primeras marcas simultáneas. Tampoco depende de la ambigüedad declarada en `looksLikeOurLostMark`.

La diferencia respecto a la prueba de `ConcurrentEditSyncTest.kt:1492-1511` es importante. En aquella prueba, la nueva marca se realiza después de perder la respuesta de la anterior. En este escenario, los dos toques adicionales ocurren antes de que Android reciba la confirmación activa correspondiente.

**Propuesta mínima**

Dentro de la transacción de `applyAcks`, después de reconciliar los favoritos del servidor, comprobar si alguna marca local pendiente de otro identificador ya queda satisfecha por el favorito activo confirmado.

Reutilizar la lógica de `alreadyMarked` cuando corresponda, respetando las retiradas locales pendientes. Evitar descartar indiscriminadamente marcas nuevas cuando la reconciliación haya decidido mantener retirado el favorito confirmado.

Añadir una prueba dirigida con esta secuencia:

```text
F retirada v2
A marca G
Empieza la subida
A quita G y marca H antes de recibir el ACK
ACK de F activa v3 y G descartada
Falla la descarga posterior
B retira F v4
Android sincroniza dos veces
```

Comprobar que `F` permanece retirada en versión 4, sin marcas pendientes ni recuperación a versión 5.

**Impide aprobar.**

---

### R111 — Media — La prueba de R101 no ejecuta necesariamente las seis intercalaciones anunciadas

**Ubicación**

- `ConcurrentEditSyncTest.kt:1460-1487`.
- `Repositories.kt:1202-1247`.

**Origen.** Introducido en las pruebas de esta tarea.

La prueba recorre `moment in 1..6`, pero contiene el siguiente mecanismo:

```kotlin
if (transactions < moment) favorites.toggle("r-1")
```

Cuando la sincronización termina antes de alcanzar la transacción solicitada, el toque se ejecuta después de finalizar la sincronización.

Con el estado inicial de esa prueba, si la primera lectura no encuentra marcas y la subida falla con `IOException`, el recorrido ordinario pasa por la lectura del lote y por `rememberSent`. No alcanza necesariamente las seis transacciones.

Además, en la preparación de la prueba, `FavoriteRepository` recibe el transactor original, mientras que el contador intercepta el transactor de `SyncRepository`. Los toques del usuario no incrementan ese contador.

**Impacto.** El bucle ejecuta seis iteraciones, pero varias pueden comprobar el mismo caso de edición posterior a la sincronización. No demuestra por sí solo que se hayan ejercitado seis puntos internos diferentes.

La prueba sigue teniendo valor como regresión de R101. El problema afecta al alcance de la evidencia que se le atribuye.

**Propuesta mínima**

Registrar en cada iteración si el toque se produjo realmente dentro de `beforeTransaction`, y comprobarlo explícitamente para las intercalaciones que se afirma cubrir.

Separar los escenarios de edición posterior en otra prueba. Si se quieren alcanzar las transacciones posteriores a la descarga previa, preparar un lote inicial que ya contenga una marca de otra receta.

**Puede corregirse junto con la prueba de R110. No impediría aprobar por sí solo.**

---

### R112 — Media — Guardar un ingrediente modificado puede sobrescribir campos que otra persona acaba de cambiar

**Ubicación**

- `Repositories.kt:307-315`, `621-637`.
- `RecipeFormScreen.kt:323`.
- `RecipeSaveTest.kt:343-351`, `601-615`.

**Origen.** Anterior al rango de la tarea. He comprobado que la escritura conjunta de los campos del ingrediente ya existía en `aea0fb2`.

**Escenario concreto**

1. A abre una receta con un ingrediente llamado «Harina», cantidad 1 y nota «tamizada».
2. B cambia la nota del ingrediente desde otro cliente.
3. Android descarga el cambio y Room ya contiene la nota nueva y la nueva versión del ingrediente.
4. A modifica únicamente la cantidad a 2.
5. El formulario conserva la nota antigua mediante `it.from?.note`.
6. `editedContent` detecta que el ingrediente ha cambiado y `write` sustituye conjuntamente nombre, cantidad, unidad y nota.
7. La subida utiliza la versión actual de Room, por lo que el servidor puede aceptar la operación sin conflicto 409.

**Impacto.** Se pierde silenciosamente la nota de B. Existe un problema equivalente al modificar campos distintos de un mismo ingrediente.

Las pruebas existentes verifican que una nota se conserva cuando nadie más la ha cambiado y que los ingredientes intactos respetan las modificaciones remotas. No cubren esta combinación de cambios sobre campos diferentes de la misma fila.

**Propuesta mínima**

Aplicar la comparación entre valor mostrado, escrito y actual también a los campos editables del ingrediente. En particular, conservar la nota actual cuando el formulario no permite editarla.

Añadir una prueba que cambie remotamente la nota mientras el formulario está abierto y modifique localmente solo la cantidad.

**Aplazable a una tarea independiente de edición concurrente de recetas.** No lo considero una regresión de esta sucesora.

---

### R113 — Alta — El alta de una nota o artículo no conserva la familia para la que se abrió el formulario

**Ubicación**

- `NotesScreens.kt:79-81`, `98-103`.
- `StockScreens.kt:93-95`, `111-116`.
- `RecetasApp.kt:126-130`, `648-666`.
- `RecetasViewModel.kt:405-418`, `442-459`, `1013-1018`, `1067-1068`.
- `Repositories.kt:699-709`, `1631-1639`.

**Origen.** Anterior a esta tarea en cuanto a la elección de familia al guardar. La nueva escritura directa en Room conserva esa dependencia.

**Escenario concreto**

1. El usuario pertenece a las familias A y B.
2. Abre un formulario de creación mientras A está activa.
3. Una actualización de las familias disponibles deja de encontrar A y selecciona automáticamente B mediante `families.firstOrNull()`.
4. El formulario conserva su estado local mientras sigue compuesta la misma pestaña. `clearFamilyScopedState` no controla ese estado del formulario.
5. Al guardar, `StockRepository.create` o `FamilyNoteRepository.create` obtiene la familia activa en ese instante.
6. El contenido escrito para A se guarda como perteneciente a B y puede sincronizarse con B si el usuario dispone de permisos.

**Impacto.** Existe una posibilidad de publicar contenido familiar en una familia distinta de la que estaba activa cuando comenzó la creación. El servidor puede autorizar legítimamente la operación porque el usuario también pertenece a B.

No he reproducido la transición en un dispositivo. La ruta descrita está sustentada por el cambio automático de familia y la ausencia de identificación del propietario original en ambos formularios.

**Propuesta mínima**

Aplicar el patrón que ya utiliza `RecipeRepository.newRecipeOwner()` en `Repositories.kt:568-588`.

Capturar familia, usuario y generación de caché al iniciar el formulario. Comprobarlos dentro de la transacción de creación y rechazar el guardado si han cambiado, conservando el contenido para que el usuario decida.

Añadir una prueba con el formulario iniciado para A y la familia activa cambiada a B antes de guardar.

**Requiere tratamiento prioritario de nivel H.** Puede separarse de la corrección de favoritos por ser anterior y tener un ámbito de aislamiento familiar propio. No lo daría por cubierto por R92, que trata de respuestas tardías de listados tras cerrar sesión.

## 2. Revisión de los hallazgos anteriores

| Hallazgo | Resultado | Evidencia |
|---|---|---|
| R100 — Recuperación indebida tras conocer un favorito activo | **Resuelto en el escenario original** | `Repositories.kt:895-901`, `951-953`. La descarga descarta la marca pendiente satisfecha por otro identificador. |
| R101 — Marca introducida entre la comprobación y la lectura del lote | **Resuelto en el escenario original** | `Repositories.kt:1205-1218`. La decisión se toma sobre el lote leído y se relee después de descargar. |
| H100 — Favorito activo que no liquida la marca local | **Resuelto** | `alreadyMarked` completa la reconciliación por versión esperada. |
| H101 — Ventana entre consulta de marcas y captura del lote | **Resuelto** | Desaparece la consulta independiente de `findPendingCreate` que originaba la ventana. |
| H102 — Reenvío de nota tras rechazarse el borrado de su receta | **Resuelto** | `Repositories.kt:903-913`. Se compara primero la nota con su receta y después, si corresponde, sin ella. |

### R100 y H100

La corrección funciona en los dos puntos de partida comprobados por `ConcurrentEditSyncTest.kt:1415-1439`, tanto si Android desconocía previamente el favorito como si conocía una versión retirada.

También se mantiene la distinción necesaria cuando existe una retirada pendiente que debe preceder a una nueva marca, cubierta en `ConcurrentEditSyncTest.kt:1441-1456`.

R110 identifica otra entrada al mismo estado problemático, a través de los ACK.

### R101 y H101

La separación anterior entre comprobar si había marcas y obtener el lote definitivo ha desaparecido.

Cuando el lote inicial no contiene marcas, se utiliza ese mismo lote. Una marca local posterior queda para la siguiente sincronización. Cuando contiene marcas, se descarga y se vuelve a leer.

El uso de `pulled` evita una descarga adicional cuando la anterior ya ha resuelto todo lo pendiente.

La implementación corrige el defecto original aunque la prueba tenga la limitación descrita en R111.

### H102

La nueva comparación considera la representación original de la nota y su posible representación sin receta.

La prueba de `ConcurrentEditSyncTest.kt:577-602` comprueba los dos órdenes relevantes:

- Nota y receta en la misma página.
- Nota en una página anterior a la receta.

También se conserva la comprobación de una edición posterior todavía pendiente en las líneas 607-620.

## 3. Revisión del rango completo

### 3.1. Reconocimiento de cambios propios

`Repositories.kt:174-198`, `219-247`, `955-985`.

La huella incluye los campos de negocio de cada tipo tratado y utiliza un orden fijo. La codificación con longitud de cada campo distingue los valores nulos y evita ambigüedades por concatenación.

He comprobado especialmente:

- La inclusión de `recipeId` en las notas.
- La exclusión de campos de presentación como `recipeTitle`.
- La normalización de decimales a tres posiciones mediante `HALF_UP`.
- La comparación conjunta de identificador, versión esperada y contenido.
- La conservación de cambios posteriores sobre una versión reconocida como propia.
- El uso de versión base 0 para las altas locales.

El servidor comprueba la versión cuando `baseSyncVersion` no es nula en `SyncService.java:1122-1126`.

Permanece el residuo conocido de dos personas escribiendo exactamente el mismo contenido sobre la misma versión después de una petición cuya entrega es incierta. El contrato actual carece de información suficiente para atribuir inequívocamente esa escritura.

También permanece la diferencia ya declarada entre `String.isBlank()` del servidor y la normalización de cadenas de la huella en determinados espacios Unicode. El servidor utiliza `isBlank()` antes de `trim()` en `SyncService.java:1237-1242`.

No he encontrado otro defecto concreto de orden de campos o redondeo que justifique un hallazgo adicional.

### 3.2. Persistencia y limpieza de `sent_changes`

`Repositories.kt:870-871`, `915`, `965-985`, `1224-1239`.

`Daos.kt:408-431`.

La conservación de intentos anteriores está correctamente diferenciada de los registros creados por la petición actual.

- Una respuesta HTTP de rechazo elimina las entradas recién insertadas para esa petición.
- Un intento anterior sin respuesta permanece registrado aunque coincida con el contenido del reintento rechazado.
- Un fallo de transporte conserva la incertidumbre.
- La limpieza posterior a la descarga elimina registros de filas que ya no tienen cambios pendientes.
- El registro y el tratamiento de la respuesta están protegidos frente a cancelaciones ordinarias mediante `NonCancellable`.

La limpieza es diferida. Si la aplicación termina después de guardar los ACK y antes de descargar, pueden permanecer registros hasta la siguiente descarga. No he identificado una pérdida adicional causada exclusivamente por esa demora en las entidades editables ordinarias.

En favoritos, el problema de R110 aparece porque la segunda marca nunca había sido enviada y, por tanto, no tiene entrada propia que permita reconocerla mediante `settledMarks`.

### 3.3. Conflictos 409 y 400

`Repositories.kt:849-858`, `1248-1284`.

El tratamiento conserva las propiedades principales esperadas:

- Un 409 recupera las filas que explican el conflicto.
- Si no aparecen desde el cursor actual, se intenta una descarga desde el principio.
- La nueva subida se construye con el estado pendiente después de la recuperación.
- El segundo conflicto no provoca recursión indefinida.
- Un 400 permite retirar del lote contenido que ya no puede subirse.
- La repetición inmediata del 400 exige que haya cambiado la petición.

La recuperación de ingredientes y pasos de recetas cuyo borrado todavía no está confirmado utiliza `findUnconfirmed`, mientras que la subida sigue excluyendo el contenido de recetas pendientes de borrado.

No he encontrado una regresión nueva y reproducible en esta parte de la corrección.

### 3.4. Transacciones y orden de escritura

`Repositories.kt:861-917`, `1079-1097`, `1305-1381`.

La lectura del lote, la aplicación de cada página y la reconciliación de las confirmaciones se realizan mediante transacciones de Room.

La gestión de favoritos evita que la sustitución de un identificador se interponga entre la lectura y la escritura de un mismo `toggle`.

La retirada del contenido de recetas confirmadas como borradas se aplica al recibir la respuesta del servidor y durante la descarga. Las consultas globales de ingredientes excluyen recetas eliminadas en `Daos.kt:57-62`.

La carencia principal es la descrita en R110. La transacción de confirmación puede terminar con dos marcas activas de la misma receta, una confirmada y otra pendiente cuya intención ya está satisfecha.

### 3.5. Sesión, familia y cierre de la aplicación

`Repositories.kt:780-791`, `866-868`, `965-973`, `1307-1309`.

La sincronización conserva la familia capturada al iniciarse y utiliza usuario y generación de caché para decidir si una respuesta todavía es aplicable.

He comprobado también la distinción entre sesión caducada y caché invalidada, así como el vaciado de Room al cambiar de usuario o servidor.

Persisten los residuos previamente declarados:

- R92, listados tardíos que pueden repoblar Room después del cierre de sesión.
- Pérdida de pendientes al vaciar la caché antes de completar su subida.
- Ausencia de histórico de envíos de la versión 1.5.0.

R113 corresponde a una situación diferente, porque afecta a la asignación inicial de una fila nueva.

Un cierre real del proceso puede interrumpir el trabajo aunque se utilice `NonCancellable`. La persistencia de `sent_changes` permite recuperar muchos de esos casos. No cubre la segunda marca de R110.

### 3.6. Migración de Room 4 a 5

**Coherente en la inspección estática.**

- `AppContainer.kt:99-103`, `128-133`.
- `Entities.kt:155-156`.
- `RecetasDatabase.kt:6-21`, `36`.
- `UpgradeSyncTest.kt:199-233`.
- `android/app/schemas/org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase/5.json`.

He comparado las entidades de los esquemas exportados 4 y 5. La única entidad añadida es `sent_changes`. No he encontrado alteraciones de las entidades existentes.

| Campo | Tipo SQLite | Nulabilidad |
|---|---|---|
| `id` | TEXT | NOT NULL |
| `resultVersion` | INTEGER | NOT NULL |
| `content` | TEXT | NOT NULL |
| `familyId` | TEXT | NOT NULL |

La clave primaria compuesta por `id`, `resultVersion` y `content` coincide entre entidad, migración y esquema exportado.

La migración está registrada en la apertura compartida de la base de datos. El test crea una base a partir del esquema de la versión 4 y la abre mediante `AppContainer.openDatabase`.

La prueba demuestra, según la evidencia aportada, que un pendiente de la versión anterior sobrevive a esa migración y puede reconocerse un envío realizado posteriormente con la versión nueva.

No demuestra que se pueda reconstruir el historial de peticiones que la 1.5.0 nunca registró. Ese límite está correctamente declarado.

### 3.7. Rendimiento

`Repositories.kt:870-915`, `925-958`, `980-985`.

`Daos.kt:301-302`, `415-431`.

Mantengo R66 como deuda técnica aplazable.

Existen recorridos repetidos sobre pendientes y cambios enviados para cada favorito descargado. `settledMarks` busca las versiones esperadas dentro del filtrado de marcas pendientes, y `remarkedFavorites` consulta los favoritos retirados por receta.

La nueva función `alreadyMarked` añade otro recorrido sobre las marcas pendientes.

Además, `forgetSettled` consulta varias tablas mediante `UNION ALL` y `sent_changes` carece de un índice específico por `familyId`.

No dispongo de mediciones representativas que justifiquen bloquear la tarea por rendimiento. Antes de introducir índices o estructuras adicionales, mediría una sincronización con numerosas marcas, múltiples intentos sin respuesta y varias páginas descargadas.

## 4. Valor de las pruebas aportadas

He revisado los cambios de las pruebas y el resumen de ejecución.

| Comprobación | Resultado |
|---|---|
| Suma independiente de las 36 entradas de `tests.txt` | 393 pruebas |
| Omitidas, fallos y errores declarados | 0 |
| `ConcurrentEditSyncTest` | 78 pruebas |
| `UpgradeSyncTest` | 9 pruebas |
| Clases de secuencias de favoritos | 5 |
| Pasos posibles del generador | 9 |
| Longitud de cada secuencia | 3 |
| Secuencias teóricas por estado inicial | 729 |
| Secuencias teóricas totales | 3.645 |

### Cobertura de favoritos

La ampliación de `FavoriteSyncSequencesTest` mejora sustancialmente la cobertura anterior. Incluye peticiones que nunca llegan y estados remotos desconocidos inicialmente para Android.

La deduplicación de estados considera las filas de favoritos, `sent_changes`, el estado del servidor, el cursor y las expectativas del test, normalizando identificadores y orden temporal.

El contador `played` incluye combinaciones omitidas por equivalencia. Por tanto, las 729 secuencias representan el espacio enumerado por estado inicial, con reutilización de estados equivalentes.

Existen tres límites relevantes:

1. Cada paso de sincronización admite un único toque intercalado mediante los callbacks preparados. R110 requiere dos toques durante una misma subida.
2. En `FavoriteSyncSequencesTest.kt:204-206`, la retirada posterior de otra persona puede omitirse cuando existen toques locales todavía pendientes de recepción.
3. La prueba dirigida de R101 tiene la limitación indicada en R111.

La exclusión mediante `looksLikeOurLostMark` está identificada expresamente. No considero que demuestre la resolución de ese residuo.

### Pruebas de mutación

El dato de 36 mutaciones detectadas de 40 procede del encargo y del relevo.

No he encontrado en las entradas aportadas un registro individual suficiente para verificar independientemente las 40 ejecuciones ni la equivalencia funcional de las cuatro supervivientes.

No cuestiono el resultado declarado. Tampoco lo contabilizo como una validación independiente realizada por esta revisión.

## 5. Validación ejecutada

- Consultado el perfil de modelos aplicable a la tarea H de sincronización.
- Consultados el relevo, el registro y las colas de los tres agentes.
- Comprobado Node `v24.24.0`.
- Inspeccionado el rango completo `aea0fb2..57f2e1c` y el diferencial desde `5d2a277`.
- Verificado que el `HEAD` local, `eabd0bee746875081c3106864e8c985248308f92`, solo añade cambios de coordinación respecto al commit revisado. Android y backend coinciden con `57f2e1c`.
- Calculado el SHA-256 de `.superpowers/revision-27/evidencia.json` y del fichero de evidencia registrado. Ambos coinciden exactamente con la huella solicitada.
- Comprobados el commit, la base, las tareas sustituidas, las rutas y el código de salida 0 del perfil Android registrado.
- Recalculado el total de pruebas a partir de las entradas individuales de `tests.txt`.
- Revisados los informes de la ronda anterior, el escaneo aportado y las pruebas de regresión.
- Comparadas las entidades de los esquemas Room 4 y 5.
- Ejecutado `git diff --check` sobre Android para el rango completo y para la última corrección, sin incidencias.
- Inspeccionadas las operaciones de sincronización del backend necesarias para contrastar versiones, confirmaciones, descartes, normalización y conflictos.
- Revisado el tratamiento de sesión y familia con los criterios aplicables de `owasp-security`.

El escaneo aportado indica cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI de ejemplo. No declara bloqueantes.

## 6. Validación no ejecutada

- Gradle, por instrucción expresa.
- Compilación de APK de depuración o release.
- Ejecución independiente de las 393 pruebas.
- Reproducción instrumental de R110 a R113.
- Repetición de las pruebas de mutación.
- Emulador y dispositivo físico.
- Actualización sobre una instalación real de la 1.5.0.
- Pruebas de rendimiento con grandes volúmenes pendientes.
- Nuevas ejecuciones de Semgrep y TruffleHog.
- Comprobación automatizada completa de OWASP. El comprobador específico no está disponible en esta sesión.
- iOS, fuera de ámbito.

El validador `--authorship` se intentó ejecutar, pero quedó interrumpido por el entorno de solo lectura al solicitar un directorio temporal:

```text
EPERM: operation not permitted, mkdtemp
```

No consta como validación superada en esta revisión.

No he modificado archivos, creado commits, lanzado subagentes ni realizado operaciones de integración.

## 7. Decisión de cierre

| Identificador | Severidad | Decisión |
|---|---|---|
| R110 | Alta | **Impide aprobar.** Corregir la reconciliación de ACK y añadir la prueba dirigida. |
| R111 | Media | Corregir la demostración de las intercalaciones de R101. |
| R112 | Media | Tarea posterior de edición concurrente de ingredientes. Anterior al rango. |
| R113 | Alta | Tarea H prioritaria de aislamiento familiar. Anterior al rango. |
| R55 y R66 | Rendimiento | Aplazables hasta disponer de mediciones. |
| R92 | Media | Mantener el tratamiento previsto en el sprint 6.2. |

**Revisiones pendientes**

- Codex, ronda 2, una vez corregido R110 y renovada la evidencia.
- Google Antigravity, ronda 1, según el registro consultado.

No se ha aceptado ningún riesgo.

**No recomiendo integrar el commit revisado en `main`.** Las correcciones solicitadas en la ronda anterior son válidas, pero la retirada posterior de un favorito sigue pudiendo perderse por una segunda marca pendiente que sobrevive a una confirmación satisfactoria.

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**
