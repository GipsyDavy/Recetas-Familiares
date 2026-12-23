Commit: a57d06969bc5ba0a517f6cf68d6a4d4722d18237
Evidencia-SHA256: f6c230e2909a7c50797d5f4781ecb3d9097c8d734a279f77795d77cda5d655fb
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-favoritos-cruzados`  
**Ronda:** 2 de 3.  
**Ámbito:** corrección de la sincronización Android, rango completo desde `aea0fb2`.

## 1. Resultado

R110, H110 y R111 están resueltos en los escenarios que motivaron los informes anteriores. R112 y R113 permanecen pendientes y son anteriores al rango.

He encontrado **una regresión de severidad Alta, R120**, introducida por la nueva regla de reconciliación de favoritos. Puede perderse la última marca del usuario cuando una retirada anterior todavía se está procesando en el servidor y el cliente ya ha dado por fallida su petición.

El escenario se deduce del código de Android y del backend. No lo he reproducido instrumentalmente.

## 2. Hallazgos

### R120 — Alta — Una descarga puede dar por satisfecha una marca mientras el servidor todavía está procesando su retirada anterior

**Impide aprobar.**

**Ubicación**

- `Repositories.kt:895-900`, `953-958`.
- `Repositories.kt:970-979`, `985-991`.
- `Repositories.kt:1207-1225`, `1234-1245`.
- `SyncService.java:131-139`, `178-180`, `269-278`, `910-929`.
- `ConcurrentEditSyncTest.kt:1160-1172`, `1441-1458`.
- `FavoriteSyncSequencesTest.kt:98-119`, `324-327`.

**Origen.** Regresión de la ronda 2, introducida en `a57d069` respecto de `57f2e1c`.

**Escenario concreto**

| Paso | Android | Servidor |
|---|---|---|
| 1 | Favorito `F` confirmado, versión 3. | `F` activo, versión 3. |
| 2 | El usuario lo quita. Queda `F` borrado con versión −3. | Sigue activo. |
| 3 | Comienza la subida del borrado con base 3. | Recibe la petición y empieza a procesarla. |
| 4 | El usuario vuelve a marcar la receta. Se crea `B`, activo, versión 0. | El borrado anterior todavía no ha confirmado su transacción. |
| 5 | La conexión se interrumpe. Android recibe una excepción de transporte y libera el mutex. | La petición anterior sigue procesándose. |
| 6 | La sincronización siguiente encuentra `B` pendiente y descarga antes de subir. | La descarga todavía devuelve `F` activo, versión 3. |
| 7 | `marksSatisfiedBy` considera cumplida `B`. Guarda `F` activo con versión 3 y descarta `B`. | El borrado continúa en curso. |
| 8 | El lote vuelve a leerse vacío y termina la sincronización. | El borrado original confirma `F` eliminado, versión 4. |
| 9 | Una descarga posterior aplica `F` eliminado, versión 4. | La receta está desmarcada. |

**Resultado:** la última acción del usuario era marcar la receta. Termina desmarcada en ambos lados, sin ningún cambio pendiente que permita recuperarla y sin intervención de otra persona.

### Fundamentación

La nueva implementación separa los favoritos antes de aplicar `mergePulled`:

```kotlin
val (alreadyMarked, otherFavorites) = pulledFavorites.partition {
    marksSatisfiedBy(it, pendingFavorites).isNotEmpty()
}
```

La función decide exclusivamente mediante el estado activo, la receta y la diferencia de identificadores.

```kotlin
if (remote.deleted) emptyList()
else pending.filter {
    !it.deleted && it.recipeId == remote.recipeId && it.id != remote.id
}
```

En el escenario descrito, `F` cumple la condición por la existencia de `B`. Por tanto, `F` evita la comprobación que habría conservado su retirada pendiente cuando la versión remota todavía coincide con su base.

Además, `rememberSent` no registra las retiradas de favoritos. `remarkedFavorites` únicamente registra las marcas nuevas que pueden recuperar otro identificador.

Android no conserva información suficiente para distinguir estos dos casos:

- Una retirada seguida de una marca, ambas realizadas sin haber enviado nada.
- Una retirada ya enviada cuyo resultado sigue siendo incierto, seguida de una marca.

La nueva optimización es correcta en el primer caso. En el segundo puede eliminar la única operación que compensaría el borrado en curso.

He comprobado también el comportamiento del servidor:

- `SyncService.push` adquiere un bloqueo de escritura por familia.
- `SyncService.pull` es una transacción de lectura que no adquiere ese mismo bloqueo.
- La consulta paginada de favoritos tampoco declara un bloqueo de escritura.
- El servidor aplica un solapamiento de 30 segundos al cursor, por lo que puede devolver de nuevo una versión activa ya conocida.

Una excepción de transporte no acredita que la transacción remota haya terminado. `NonCancellable` protege la ejecución local frente a la cancelación de la corrutina, pero no proporciona esa garantía ante una desconexión o el cierre del proceso.

### Diferencia respecto de la ronda 1

En `57f2e1c`, `alreadyMarked` se calculaba sobre el resultado de la fusión.

Con `F` pendiente de retirada y el servidor todavía en su versión base, `mergePulled` conservaba el pendiente. La marca `B` permanecía disponible para subir.

La nueva partición anterior a la fusión elimina esa protección.

No propongo revertir íntegramente la corrección de R110. Su tratamiento de los ACK satisfactorios es válido y debe conservarse.

### Propuesta mínima

Distinguir las retiradas nunca enviadas de las enviadas con resultado incierto.

1. Registrar de forma persistente el intento de retirada de un favorito confirmado antes del envío.
2. Si la descarga devuelve ese favorito todavía activo en la misma versión base y existe una retirada enviada sin resolver, conservar la retirada y la nueva marca pendientes.
3. Mantener el comportamiento actual cuando la retirada nunca salió del dispositivo o existe una confirmación suficiente del resultado.
4. Resolver y limpiar el intento cuando llegue el ACK, un rechazo definitivo o una versión que permita determinar el resultado.

Puede estudiarse reutilizar `sent_changes`, siempre que el registro de retiradas quede diferenciado de los reconocimientos de contenido y no produzca falsos positivos en `sentFromHere`, `settledMarks` o `unmarkedAfterwards`.

**Prueba de regresión necesaria**

Simular explícitamente una petición cuyo procesamiento remoto continúa después de que Android reciba la excepción:

- Primera subida de retirada con base 3.
- Nueva marca durante esa subida.
- Excepción de transporte antes de que el servidor confirme el borrado.
- Descarga previa que devuelve el favorito activo en versión 3.
- Confirmación tardía del borrado en versión 4.
- Resolución del posible 409 y sincronizaciones posteriores.

Comprobar que finalmente queda marcado en ambos lados y sin pendientes.

Conservar también las pruebas actuales de R110 y la prueba que evita subir una retirada y una marca realizadas íntegramente sin red.

---

### R121 — Media — Una cantidad no interpretable puede borrar silenciosamente la cantidad anterior de despensa

**Aplazable. Anterior al rango.**

**Ubicación**

- `StockScreens.kt:393-395`, `409-410`, `415-418`.
- `Repositories.kt:714-740`.
- En la base `aea0fb2`, `StockScreens.kt:424-425`.

**Escenario concreto**

1. El usuario abre un artículo que tiene cantidad `2`.
2. Introduce `1,5`, utilizando el separador decimal habitual en español.
3. El formulario ejecuta `quantity.toDoubleOrNull()`.
4. El resultado es `null`.
5. `validItemFields` admite ese valor porque la cantidad es opcional.
6. `edited` detecta una diferencia respecto de `2` y guarda `null`.
7. La sincronización envía la cantidad vacía.

La misma situación afecta a `lowStockThreshold`.

Una entrada no vacía pero inválida se interpreta como una petición de borrar el dato. Las comprobaciones nuevas del repositorio no pueden distinguir ambas intenciones porque reciben el valor ya convertido.

**Origen.** He comprobado que la conversión mediante `toDoubleOrNull()` ya existía en el commit base. La nueva validación mantiene ese comportamiento.

**Propuesta mínima**

Distinguir en el formulario tres estados:

- Campo vacío, que permite guardar `null`.
- Número válido, con tratamiento explícito del separador decimal admitido.
- Texto no vacío e inválido, que debe conservar el formulario y comunicar el error.

Añadir pruebas para `1,5`, `1.5`, texto inválido, campo vacío y umbral de stock.

Puede ir a una tarea posterior de validación de formularios. No condiciona la aprobación de esta corrección de favoritos.

## 3. Revisión de los hallazgos de la ronda 1

| Identificador | Severidad anterior | Estado en `a57d069` | Decisión |
|---|---|---|---|
| R110 | Alta | Resuelto | La respuesta satisfactoria descarta las marcas redundantes creadas durante la subida. |
| H110 | Baja | Resuelto | La misma corrección cubre el escenario comunicado por Antigravity. |
| R111 | Media | Resuelto | La prueba ya comprueba que los toques ocurren dentro de la sincronización. |
| R112 | Media | Pendiente | Anterior al rango. Aplazable al sprint 2.3. |
| R113 | Alta | Pendiente | Anterior al rango. Requiere su propia tarea H prioritaria. |

### R110 y H110

**Ubicación:** `Repositories.kt:1363-1382`; `ConcurrentEditSyncTest.kt:1521` y siguientes.

`applyAcks` obtiene las marcas pendientes dentro de la transacción que procesa la respuesta. Esto incluye las creadas después de leer el lote.

He comprobado las dos variantes:

- El servidor recupera un favorito previamente existente con otro identificador.
- El servidor confirma el identificador creado inicialmente en Android, que entretanto se había quitado y vuelto a marcar.

En ambos casos, si la respuesta confirma un favorito activo y existe otra marca pendiente para la misma receta, se conserva el favorito confirmado y se descarta la marca redundante.

La prueba dirigida incluye el fallo de la descarga posterior y la retirada realizada después por otra persona. También comprueba que solo se realizó una subida con una marca activa.

**Conclusión:** resueltos. R120 afecta a una retirada anterior sin respuesta concluyente y constituye una intercalación diferente.

### R111

**Ubicación:** `ConcurrentEditSyncTest.kt:76-86`, `1481-1515`.

He comprobado que el interceptor de transacciones se instala en `SyncRepository`, mientras que `FavoriteRepository` utiliza directamente el transactor de Room.

La prueba diferencia:

- Dos puntos de intercalación sin otra marca pendiente.
- Cuatro puntos con otra marca pendiente y descarga previa.

Se ha eliminado el toque de respaldo que se ejecutaba después de finalizar la sincronización. Las nuevas aserciones verifican que el punto solicitado se alcanza y que el último recorrido tiene el número esperado de transacciones.

**Conclusión:** resuelto respecto de la deficiencia denunciada.

La prueba sigue siendo específica para una petición que no llega al servidor. No acredita el comportamiento de una petición que continúa ejecutándose después de fallar la conexión.

### R112

**Ubicación:** `Repositories.kt:621-637`; `RecipeFormScreen.kt:323`.

Permanece la escritura conjunta de nombre, cantidad, unidad y nota del ingrediente. El formulario sigue transmitiendo `it.from?.note`.

Si otro cliente modifica la nota mientras el formulario está abierto y el usuario cambia únicamente la cantidad, puede recuperarse la nota antigua sobre la versión nueva de Room.

He comprobado que la escritura conjunta ya existía en `aea0fb2`, `Repositories.kt:613`.

**Conclusión:** pendiente, anterior al rango. Mantengo la propuesta de combinar los campos individualmente y conservar la nota actual cuando el formulario no permite editarla.

### R113

**Ubicación:** `NotesScreens.kt:79-81`, `98-103`; `StockScreens.kt:93-95`, `111-116`; `RecetasViewModel.kt:405-418`, `445-456`; `Repositories.kt:699-709`, `1641-1649`.

La creación de despensa y notas continúa tomando la familia activa en el momento de guardar. La selección automática de otra familia sigue existiendo y los formularios conservan estado local mediante `remember`.

No se ha incorporado una comprobación equivalente a `newRecipeOwner()`.

**Conclusión:** pendiente, anterior al rango. Debe mantenerse como tarea H independiente de aislamiento familiar. Su aplazamiento no equivale a aceptar el riesgo.

## 4. Revisión transversal del rango completo

### 4.1. Reconocimiento de cambios enviados

**Ubicación:** `Repositories.kt:148-201`, `219-256`, `960-979`.

He comprobado que:

- Las altas locales con versión 0 utilizan base 0.
- Las versiones negativas conservan su base mediante el cambio de signo.
- Las copias antiguas sin versión fiable mantienen su tratamiento diferenciado.
- El reconocimiento de una edición enviada exige identificador, versión esperada y contenido.
- La huella incorpora los campos en orden explícito.
- La representación distingue valores nulos y valores presentes mediante longitud.
- Los números se normalizan a tres decimales con `HALF_UP`.
- La huella de las notas incluye `recipeId`.

La comparación de contenido evita depender de la representación decimal original y del orden de serialización JSON.

El recorte de cadenas con caracteres hasta U+0020 reproduce `String.trim()` de Java. Permanece la diferencia ya documentada respecto de determinados espacios Unicode que el servidor considera vacíos.

**Residuo confirmado:** si un envío no llega y otra persona escribe exactamente el mismo contenido sobre la misma versión, puede reconocerse como propio. El contrato actual no proporciona atribución inequívoca de la escritura.

No he encontrado otro falso reconocimiento nuevo por orden de campos o normalización decimal en esta ronda.

### 4.2. Persistencia y limpieza de `sent_changes`

**Ubicación:** `Daos.kt:405-432`; `Repositories.kt:870-914`, `970-991`, `1234-1244`.

La inserción con `IGNORE` permite conservar intentos anteriores con la misma identidad. La lista devuelta por `rememberSent` distingue las filas realmente insertadas por el intento actual.

Ante un rechazo HTTP definitivo, la limpieza afecta a esas inserciones nuevas. Esto conserva la información de intentos anteriores cuya respuesta pudo perderse.

La limpieza general se ejecuta durante la aplicación de una página descargada, dentro de la transacción.

Consecuencias verificadas por inspección:

- Si llega un ACK satisfactorio y falla la descarga siguiente, pueden mantenerse registros hasta otra descarga.
- Si continúa una edición pendiente, pueden mantenerse huellas anteriores del mismo identificador.
- La coincidencia exacta de versión limita su efecto sobre versiones posteriores.
- El cierre del proceso conserva los intentos registrados en Room.
- Una operación rechazada de forma definitiva y un fallo de transporte siguen tratamientos diferentes.

La retención temporal descrita no constituye por sí misma una pérdida demostrada.

La carencia relevante para esta ronda es que no queda registrada la incertidumbre de una retirada de favorito en R120.

### 4.3. Conflictos 409 y rechazos 400

**Ubicación:** `Repositories.kt:849-858`, `1084-1106`, `1207-1289`.

La recuperación tras 409 descarga sin protección los cambios conflictivos, contempla una segunda búsqueda desde el principio cuando el cursor no explica el conflicto y vuelve a leer los pendientes.

La segunda subida está limitada. Si vuelve a recibir un 409, lo restante depende de sincronizaciones posteriores.

Ante un 400, se intenta descargar conservando pendientes y solo se repite inmediatamente si el lote resultante ha cambiado.

He comprobado también que las notas pendientes de recetas cuyo borrado todavía no está confirmado se transforman para el envío sin perder inmediatamente la relación local.

Las pruebas de notas contemplan distintas páginas y el rechazo del borrado de la receta.

**Límite:** un dato permanentemente inválido que no pueda corregirse mediante la descarga puede seguir provocando rechazos del lote completo. La validación local reduce ese riesgo. No he identificado una nueva entrada concreta de ese tipo introducida por la ronda 2.

### 4.4. Transacciones y orden de escritura

**Ubicación:** `Repositories.kt:861-916`, `1084-1101`, `1301-1391`, `1613-1629`.

Son favorables las siguientes decisiones:

- Lectura conjunta de las colas pendientes.
- Lectura y escritura del favorito dentro de una transacción.
- Reconciliación de los ACK sobre el estado actual de Room.
- Consulta de los ingredientes y pasos pendientes aunque la receta esté marcada localmente como borrada.
- Retirada del contenido local al confirmarse el borrado de la receta.
- Exclusión de ingredientes pertenecientes a recetas borradas en las sugerencias.
- Conservación de cambios posteriores a una subida cuando se reconoce su respuesta perdida.

`NonCancellable` cubre el tramo comprendido entre el registro del intento, el envío y la aplicación de la respuesta.

El mutex serializa las sincronizaciones de la instancia local. R120 demuestra el límite de esa serialización cuando el servidor conserva trabajo pendiente después de que la llamada local haya terminado con error.

### 4.5. Sesión, familia y cierre de la aplicación

**Ubicación:** `Repositories.kt:774-791`, `815-829`, `866-870`, `970-978`, `1312-1315`; `SessionStore.kt:80-90`, `126-146`.

La sincronización captura la persona y la generación de caché. Los controles dentro de las transacciones reducen el riesgo de repoblar Room con respuestas pertenecientes a una sesión anterior.

La familia se captura para cada sincronización y el cursor se mantiene por familia.

La aceptación de los ACK tras una caducidad de sesión está condicionada a que se conserve la generación de caché y no haya entrado otra persona.

Permanecen los riesgos declarados:

- Pérdida de pendientes al vaciar la caché antes de completar la subida.
- R92, relativo a respuestas tardías de listas solicitadas fuera de la sincronización.
- R113, relativo a la familia de origen de los formularios nuevos.
- Incertidumbre sobre una petición remota que sigue ejecutándose después del cierre local, relevante para R120.

No he confirmado una regresión adicional de aislamiento familiar introducida por los tres archivos modificados en esta ronda.

### 4.6. Migración de Room 4 a 5

**Ubicación:** `AppContainer.kt:99-103`, `128-133`; `RecetasDatabase.kt:14-20`; `Entities.kt:150-158`; `5.json:760-798`; `UpgradeSyncTest.kt:199-233`.

He comparado los esquemas exportados 4 y 5.

| Comprobación | Resultado |
|---|---|
| Versión de Room | 5 |
| Registro de `MIGRATION_4_5` | Correcto por inspección |
| Tabla nueva | `sent_changes` |
| Columnas | `id`, `resultVersion`, `content`, `familyId` |
| Afinidades | TEXT, INTEGER, TEXT, TEXT |
| Nulabilidad | Las cuatro columnas son `NOT NULL` |
| Clave primaria | `id`, `resultVersion`, `content` |
| Tablas anteriores | Sin modificaciones estructurales en el esquema comparado |
| Esquema exportado | Coherente con la entidad y el SQL de migración |

La prueba nueva construye una base a partir del esquema 4, introduce un artículo pendiente y abre la base mediante el mecanismo de la aplicación.

Comprueba además que una edición posterior queda pendiente sobre la versión recibida tras perderse la respuesta.

**Reserva:** la prueba termina comprobando la versión pendiente −4. No demuestra por sí sola la subida final de esa edición ni una actualización completa desde una instalación real de la 1.5.0.

No he encontrado una discrepancia estructural que justifique bloquear la migración.

### 4.7. Rendimiento

**Ubicación:** `Repositories.kt:870-900`, `924-965`, `985-991`, `1366-1382`; `Daos.kt:418-432`.

Persisten costes potenciales:

- Lectura de todos los intentos de la familia por página.
- Filtrados repetidos de pendientes y de `sent_changes`.
- Consultas por receta para favoritos recuperados.
- Comprobaciones de los identificadores pendientes mediante `UNION ALL`.
- Evaluación repetida de `marksSatisfiedBy` durante la partición y la construcción de los descartes.

La nueva comprobación de marcas dentro de `applyAcks` añade trabajo dentro de la transacción.

No dispongo de mediciones que acrediten un problema perceptible con los volúmenes normales de una familia. Mantengo R55 y R66 como aplazables.

No recomiendo incorporar índices o refactorizaciones adicionales sin medir primero.

## 5. Evaluación de las pruebas

### Pruebas dirigidas

| Prueba | Qué acredita | Limitación |
|---|---|---|
| `ConcurrentEditSyncTest.kt:1160` | Volver a marcar durante una retirada cuya respuesta llega | La retirada ya está confirmada cuando se procesa el ACK. |
| `ConcurrentEditSyncTest.kt:1443` | Quitar y volver a marcar sin red cuando la descarga trae el favorito activo | No hubo una retirada anterior enviada. |
| `ConcurrentEditSyncTest.kt:1462` | Conservación de ambas operaciones cuando la descarga no aporta el favorito | No contempla una transacción remota anterior en curso. |
| `ConcurrentEditSyncTest.kt:1481` | Intercalaciones de R101 durante la sincronización | La petición simulada no llega al servidor. |
| `ConcurrentEditSyncTest.kt:1521` | R110 con ambos identificadores y fallo de la última descarga | El servidor ya ha proporcionado un ACK satisfactorio. |

Las pruebas dirigidas son pertinentes para los escenarios declarados. Ninguna cubre R120.

### Pruebas de secuencias

**Ubicación:** `FavoriteSyncSequencesTest.kt:98-155`, `166-240`, `302-327`, `377-402`.

He comprobado los once tipos de paso, la profundidad tres y los cinco estados iniciales.

Esto representa **1.331 secuencias nominales por estado inicial y 6.655 en conjunto**.

El recorrido elimina estados equivalentes y contabiliza las continuaciones correspondientes. Por tanto, la cifra representa combinaciones contabilizadas por el algoritmo, no necesariamente 6.655 ejecuciones independientes desde una base inicial reconstruida.

Las exclusiones `looksLikeOurLostMark` y `knownAsMarked` limitan expresamente determinadas comprobaciones finales con intervención de otra persona. Coinciden con las reservas declaradas.

El límite determinante para R120 se encuentra en el servidor simulado:

```kotlin
if (neverArrives) throw IOException("no llegó")
val acks = call {
    server.push(...).also { received = included }
}
```

Y en `call`:

```kotlin
val result = action()
if (loseResponse) throw IOException("respuesta perdida")
return result
```

La simulación contempla dos posibilidades relevantes:

- La petición nunca llega.
- La petición se aplica completamente antes de perderse la respuesta.

Falta una tercera:

- La petición llega, el cliente detecta el fallo y una descarga posterior observa el estado anterior antes de que la petición confirme su transacción.

La cobertura combinatoria actual no puede descubrir R120, independientemente de cuántas secuencias se generen con esos mismos pasos.

### Pruebas de mutación

El implementador declara 28 mutaciones detectadas de 31.

No he ejecutado esas mutaciones. El resultado aportado es útil como evidencia complementaria, pero no demuestra la cobertura de intercalaciones ausentes del modelo de servidor simulado.

No atribuyo un defecto adicional a las tres mutaciones supervivientes sin una diferencia observable demostrada.

## 6. Validación ejecutada

He realizado las siguientes comprobaciones en solo lectura:

- Identificación del commit completo solicitado.
- Comparación del rango Android `aea0fb2..a57d069`, con 21 archivos modificados.
- Comparación de la corrección `57f2e1c..a57d069`, con tres archivos Android modificados.
- Comprobación de que `HEAD`, `80ac2f7`, conserva exactamente el mismo árbol Android que el commit revisado.
- `git diff --check` sobre el rango Android, sin incidencias.
- Cálculo independiente del SHA-256 de `evidencia.json`, coincidente con el solicitado y con el registro.
- Comprobación del commit, base, rutas, sucesoras y resultado del perfil Android de la evidencia.
- Revisión de los informes anteriores y del relevo.
- Inspección del código de sincronización, DAO, entidades, migración, formularios afectados y pruebas relevantes.
- Contraste con la implementación del servidor de sincronización, sus bloqueos y el tratamiento de favoritos.
- Comparación de los esquemas exportados 4 y 5.
- Suma independiente de los resultados recogidos en `tests.txt`.

### Evidencia aportada por el implementador

| Comprobación | Resultado aportado |
|---|---:|
| Clases de pruebas Android | 36 |
| Pruebas | 395 |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Código de salida del perfil Android | 0 |
| Duración registrada | 137.757 ms |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 detecciones no verificadas de URI de ejemplo |
| Bloqueantes del escaneo | 0 |

La evidencia de pruebas es coherente con el registro. La compilación de la APK de depuración figura declarada en el relevo. No la he ejecutado ni verificado mediante el artefacto binario.

## 7. Validación no ejecutada

- Gradle, por instrucción expresa.
- Compilación independiente de APK de depuración o release.
- Ejecución independiente de las 395 pruebas.
- Reproducción instrumental de R120 y R121.
- Pruebas de mutación.
- Emulador y dispositivo físico.
- Actualización desde una instalación real de la 1.5.0.
- Pruebas de carga y mediciones de rendimiento.
- Nuevas ejecuciones de Semgrep y TruffleHog.
- Comprobación automatizada completa de OWASP. El comprobador específico no está disponible en esta sesión. No emito un PASS de cumplimiento.
- Validación de integración mediante `--gate`.
- iOS, expresamente fuera de ámbito.

Las pruebas de emulador declaradas corresponden a `02c28a5`. No se consideran reproducción del commit actual.

El identificador exacto de la variante del modelo y el esfuerzo efectivo no son verificables desde esta sesión. Quedan declarados como desconocidos.

No he modificado archivos, creado commits, lanzado subagentes ni realizado operaciones de integración.

## 8. Decisión de cierre

| Identificador | Severidad | Decisión |
|---|---|---|
| **R120** | **Alta** | **Impide aprobar. Corregir y añadir prueba de confirmación remota tardía.** |
| R121 | Media | Aplazable. Validación de cantidades de despensa. Anterior al rango. |
| R110 y H110 | Resueltos | Conservar la reconciliación de ACK satisfactoria. |
| R111 | Resuelto | Conservar las comprobaciones de intercalaciones. |
| R112 | Media | Tarea posterior de edición concurrente de ingredientes. |
| R113 | Alta | Tarea H independiente y prioritaria de aislamiento familiar. |
| R55 y R66 | Rendimiento | Aplazables hasta disponer de mediciones. |
| R92 | Media | Mantener el tratamiento previsto en el sprint 6.2. |

**Revisiones pendientes**

- Codex, ronda 3, después de corregir R120 y renovar la evidencia.
- Google Antigravity, ronda 2, según el registro consultado.

No se ha aceptado ningún riesgo.

**No recomiendo integrar esta revisión en `main`.** La corrección de R110 funciona cuando el servidor proporciona una respuesta satisfactoria. La nueva reconciliación durante la descarga todavía puede eliminar una marca legítima cuando existe una retirada anterior cuyo resultado remoto sigue siendo incierto.

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**
