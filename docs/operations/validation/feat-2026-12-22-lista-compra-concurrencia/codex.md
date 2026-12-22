Commit: 979a5e8141a038696d9e409258635a9ded94c7c2
Evidencia-SHA256: 4bdd9d10ce24b77379ec383d677f27df2d8fa4eb48927a2d4d31b3398fd19992
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

# Informe de revisión independiente — Ronda 3

**Tarea:** `feat-2026-12-22-lista-compra-concurrencia`  
**Rango:** `e9bb55a48c6318f0291d2f5cda558bf6fab38279..979a5e8141a038696d9e409258635a9ded94c7c2`  
**Referencia de la ronda anterior:** `5193356`  
**Ámbito:** corrección, persistencia, concurrencia y sincronización.  
**Exclusión expresa:** iOS.

## 1. Dictamen

**No recomiendo integrar en `main`.**

La corrección resuelve las secuencias originales de H16, H19, H20, H21, H23 y H24. También elimina la causa concreta de H22, la caducidad de la versión de la receta después de guardar contenido mediante REST.

Sin embargo, identifico dos problemas de severidad alta y una reserva media:

| ID | Severidad | Resultado |
|---|---|---|
| H25 | Alta | Se puede perder la acción de quitar un favorito durante la sustitución de su identificador por el ACK. |
| H26 | Alta | El cambio de versionado permite borrar sin advertencia contenido ajeno posterior a la última sincronización. |
| H27 | Media | Android conserva ingredientes y pasos sustituidos mediante REST y puede reenviarlos, provocando un 409 propio. |

H25 y H26 impiden mi aprobación. H27 es un problema heredado que afecta al alcance real de la solución de H22.

Los tres proceden del seguimiento estático del código. **No los he reproducido mediante ejecución.**

## 2. Estado de los hallazgos anteriores

| Hallazgo | Estado | Evaluación |
|---|---|---|
| H10 | Mantiene la corrección | Las escrituras examinadas releen el estado persistido. |
| H11 | Mantiene la corrección | Los borrados pendientes conservan su tratamiento diferenciado. |
| H12 | Parcial en el ámbito ampliado | `reconcileAcks` protege los cambios posteriores por identificador. Persiste la carrera de identidad lógica descrita en H25. |
| H13 | Mantiene la corrección | Se conserva el bloqueo previo de las filas examinadas. |
| H14 | Resuelto | La respuesta de receta se construye después de procesar su contenido. |
| H15 | Resuelto | Un ACK con versión inferior a la base actual se descarta. |
| H16 | Resuelto para la secuencia original | La reactivación offline utiliza un identificador nuevo y el servidor consolida por receta. |
| H17 | Resuelto para la secuencia original | Las subidas de la misma familia quedan serializadas. |
| H18 | Mantiene la corrección | No he identificado una regresión concreta en la secuencia corregida. |
| H19 | Resuelto | El ACK del borrado anterior no elimina el alta nueva con otro identificador. |
| H20 | Resuelto | La reactivación offline ya no utiliza la versión del favorito eliminado mediante REST. |
| H21 | Resuelto | Se limpia el favorito local y el servidor descarta altas huérfanas desconocidas para la familia. |
| H22 | Causa original resuelta con regresión | La versión padre permanece vigente, pero se pierde una protección del borrado concurrente. Véanse H26 y H27. |
| H23 | Resuelto | Android deja de reutilizar identificadores descartados. |
| H24 | Resuelto | REST y `push` bloquean la receta antes de crear el favorito. |

No he repetido íntegramente las reproducciones de las rondas anteriores. Las conclusiones de continuidad se basan en el contraste con mi informe anterior y en el código vigente.

## 3. Hallazgos bloqueantes

### H25 — Alta — Quitar un favorito puede perderse durante la sustitución de su identificador

**Clasificación:** carrera heredada del mecanismo de sustitución, con una ruta ordinaria nueva y más frecuente desde esta corrección.

**Archivos afectados**

- `Repositories.kt:1304-1319`
- `Repositories.kt:232-258`
- `Repositories.kt:1066-1081`
- `Daos.kt:265-283`
- `SyncService.java:916-931`
- `FavoriteSyncSequencesTest.kt:84-97,125-162`

#### Causa

`FavoriteRepository.toggle` obtiene las copias activas mediante:

```kotlin
val marked = favoriteDao.findAllByRecipeId(recipeId, familyId)
```

Después recorre los resultados y ejecuta `deleteRow` para cada identificador obtenido.

La lectura inicial queda fuera de las transacciones de `deleteRow`. Cuando comienza una de esas transacciones, se comprueba únicamente si sigue activa la fila con el identificador previamente leído.

```kotlin
current = {
    favoriteDao.findByIds(listOf(favorite.id))
        .firstOrNull { !it.deleted }
}
```

Entretanto, la sincronización puede haber sustituido ese identificador por el canónico del servidor.

#### Secuencia

Supongamos una receta `R` cuyo favorito canónico `A` estaba eliminado.

| Paso | Operación | Estado |
|---|---|---|
| 1 | La persona vuelve a marcar `R` sin red | Android crea `B`, activo, versión 0. |
| 2 | Comienza la subida de `B` | El servidor restaura `A` y prepara el descarte de `B`. |
| 3 | La persona pulsa para quitar el favorito | `findAllByRecipeId` devuelve `B`. |
| 4 | Antes de ejecutar `deleteRow`, se aplica el ACK | Room contiene `A` activo y `B` eliminado. |
| 5 | `deleteRow` busca `B` activo | No lo encuentra y termina. |
| 6 | Finaliza `toggle` | `A` continúa activo, sin borrado pendiente. |

La acción de quitar el favorito se pierde. No interviene otro miembro de la familia, no se pierde ninguna respuesta y no se necesita un conflicto 409.

El siguiente `pull` tampoco corrige el resultado, porque el servidor conserva legítimamente `A` activo.

#### Por qué no lo evita `reconcileAcks`

En el momento de calcular `unmarkedRecipes`, `B` todavía está activo. El ACK interpreta correctamente el estado que observa dentro de su transacción.

El problema aparece después, cuando `toggle` continúa trabajando con el identificador anterior.

La reconciliación por sí sola no puede proteger una intención que todavía no se ha registrado en Room.

#### Propuesta mínima

Registrar la intención de quitar el favorito por su identidad lógica `(familyId, recipeId)` dentro de una transacción.

Esa operación debe:

1. Releer todas las copias actualmente activas de la receta.
2. Eliminar las altas locales que corresponda olvidar.
3. Marcar los favoritos conocidos como borrados pendientes, conservando su versión base.
4. Dejar las llamadas REST fuera de la transacción.
5. Confirmar posteriormente solo los borrados que sigan correspondiendo a esa intención.

También sería válida una solución más acotada que vuelva a resolver la identidad canónica al detectar que la fila seleccionada ha sido sustituida, siempre que proteja una reactivación posterior.

**No basta con envolver la consulta inicial en otra transacción independiente.** La selección y el registro de la intención deben formar una operación coherente.

#### Prueba exigible

Añadir una prueba determinista con Room real que suspenda `toggle` inmediatamente después de obtener `B`, aplique el ACK de sustitución y reanude el borrado.

Debe comprobar:

- Ausencia de favoritos activos en el teléfono.
- Borrado del favorito canónico tras sincronizar.
- Ausencia de pendientes residuales.
- Ausencia de reaparición tras otro `pull`.

**Bloqueante.**

---

### H26 — Alta — Un borrado offline elimina contenido ajeno posterior sin detectar el conflicto

**Clasificación:** regresión introducida por la corrección de esta ronda. Consecuencia declarada en `CONTINUAR.md:7382-7383`.

**Archivos afectados**

- `RecipeEntity.java:234-240,262-265`
- `RecipeContentService.java:56-67,94-104`
- `RecipePhotoService.java:68,98,131,141`
- `SyncService.java:380-393,532-539`
- `Repositories.kt:562-578,896-903`
- `SyncControllerTest.java:788-833`

#### Causa

La modificación de `markContentChanged()` sustituye el incremento de versión por una actualización de fecha.

```java
public void markContentChanged() {
    updatedAt = Instant.now();
}
```

La edición de metadatos conserva así una base válida tras modificar ingredientes, pasos o fotos. Es una mejora para las ediciones independientes.

Sin embargo, el borrado de la receta sigue siendo una operación agregada. `SyncService.upsertRecipe` comprueba solamente la versión padre y después ejecuta:

```java
softDeleteRecipeContents(recipe.getId());
recipe.softDelete();
```

`softDeleteRecipeContents` elimina lógicamente todos los ingredientes, pasos y fotos activos sin comprobar las versiones que conocía el dispositivo que solicitó el borrado.

#### Secuencia

| Operación | Versión de receta | Contenido |
|---|---:|---|
| Android A descarga la receta | 5 | Contenido inicial. |
| A pierde la conexión | 5 | Conserva su copia. |
| Otro miembro sustituye ingredientes o añade una foto | 5 | Contenido nuevo. |
| A elimina la receta offline | Base 5 | Desconoce el cambio. |
| A sincroniza | 5 aceptada | Se eliminan también los datos nuevos. |

Antes de esta corrección, el cambio de contenido incrementaba la versión padre y el borrado con base anterior encontraba un conflicto.

Ahora se acepta silenciosamente.

#### Evaluación de la decisión

Considero razonable independizar las versiones para editar campos distintos. No considero suficiente esa independencia para una operación que elimina el conjunto completo.

La equivalencia con el borrado mediante REST no justifica automáticamente esta consecuencia. Un borrado offline puede haberse decidido sobre una copia de horas o días de antigüedad.

Existe una diferencia de impacto entre:

- Modificar el título de una receta mientras otra persona cambia sus ingredientes.
- Eliminar la receta completa mientras otra persona añade ingredientes, pasos o fotografías.

La primera operación admite una combinación natural. La segunda destruye la disponibilidad del contenido concurrente.

El borrado es lógico, por lo que no afirmo que los datos desaparezcan físicamente de PostgreSQL. Sí desaparecen del producto para la familia y no he acreditado una recuperación ordinaria que compense esa pérdida.

#### Propuesta mínima

Conservar la detección de modificaciones posteriores del conjunto al procesar un borrado offline.

La alternativa de menor cambio contractual consiste en recuperar el incremento de versión padre y actualizar en Android la versión definitiva después de guardar contenido mediante REST, preservando cualquier modificación local posterior.

Si se quiere mantener la independencia de versiones, hace falta una precondición específica para el borrado agregado que permita comprobar si cambió el contenido desde la copia conocida por el cliente.

No recomiendo utilizar sin más el reloj local del teléfono como precondición.

#### Validación necesaria

Cubrir, como mínimo:

1. Edición offline de metadatos y modificación remota de ingredientes. Deben conservarse ambos cambios compatibles.
2. Borrado offline y reemplazo remoto de ingredientes.
3. Borrado offline y reemplazo remoto de pasos.
4. Borrado offline y alta remota de fotografía.
5. Borrado offline posterior al guardado REST propio, sin modificaciones ajenas.

La prueba `anOfflineEditStillConflictsWithIngredientsSomeoneElseReplaced` protege una edición explícita de un ingrediente antiguo. No cubre el borrado agregado, cuyo payload carece de esas versiones individuales.

**Bloqueante mientras no exista una corrección o una decisión expresa del usuario que acepte esta política de pérdida concurrente conforme a la gobernanza.**

## 4. Reserva de severidad media

### H27 — Media — Un reemplazo REST deja contenido antiguo activo en Room y puede provocar un 409 propio

**Clasificación:** heredado, anterior a esta corrección. La solución de H22 no cubre esta secuencia.

**Archivos afectados**

- `Repositories.kt:542-547,866-872,905-915`
- `Repositories.kt:748-756,763-783,994-999`
- `Daos.kt:53-54,92-93`
- `RecipeContentService.java:56-67,94-104`
- `RecipeIngredientEntity.java:154-159`
- `RecipeStepEntity.java:128-133`
- `SyncService.java:419-435,468-480`

#### Causa

En el servidor, `replaceIngredients` y `replaceSteps` realizan un reemplazo completo:

1. Marcan como eliminadas las filas anteriores.
2. Crean nuevas filas.
3. Devuelven las filas nuevas.

En Android, `RecipeRepository.update` guarda las filas devueltas mediante `upsertAll`, pero no retira las filas anteriores ausentes de la respuesta.

Posteriormente, `readPendingBatch` recoge todos los ingredientes y pasos locales activos de las recetas pendientes. No se limita a hijos modificados offline.

#### Secuencia

1. Android tiene un ingrediente `I1`, versión 1.
2. El mismo usuario edita la receta mediante REST.
3. El servidor elimina lógicamente `I1`, incrementando su versión, y crea `I2`.
4. Android incorpora `I2` y conserva `I1` activo.
5. Antes del siguiente `pull`, el usuario modifica los metadatos offline.
6. La subida incluye `I1` e `I2`.
7. El servidor detecta que la versión enviada de `I1` está caducada y devuelve 409.

La nueva versión padre ya no es el motivo del conflicto. Lo provoca el contenido sustituido.

#### Impacto

- Posible presentación temporal de contenido duplicado o antiguo.
- Rechazo completo de una subida por cambios realizados por el mismo usuario.
- Retraso de operaciones independientes incluidas en ese lote.

En el cliente actual, la recuperación del conflicto puede conservar la modificación padre cuya versión sigue siendo válida y corregir las filas antiguas mediante el `pull`. Por ello no afirmo que esta secuencia produzca necesariamente una pérdida permanente.

#### Propuesta mínima

Al recibir correctamente el resultado de cada reemplazo REST, reconciliar transaccionalmente la colección local correspondiente con los identificadores devueltos.

Debe evitarse eliminar cambios posteriores o pendientes que no formen parte del reemplazo confirmado.

Añadir una prueba de Android que reemplace contenido existente mediante REST, edite metadatos offline antes del siguiente `pull` e inspeccione el lote enviado.

**Reserva media.**

## 5. Evaluación específica de favoritos

### H16, H19 y H20

La estrategia de crear una fila nueva en versión cero evita utilizar una base caducada y separa correctamente el alta posterior del borrado anterior.

La distinción entre `createdFavoriteIds` y todos los identificadores enviados también es correcta para la secuencia en la que un mismo lote contiene el borrado canónico y una nueva alta de la misma receta.

El servidor procesa primero los borrados y después las altas, consolidando sus respuestas por identificador en `SyncService.java:311-316`.

La reserva de esta estrategia es H25, relacionada con el intervalo entre la selección de las filas y su eliminación efectiva.

### H21

La combinación de ambas correcciones es adecuada:

- `Repositories.kt:568-573` elimina los favoritos al olvidar una receta nunca subida.
- `SyncService.java:905-908,935-939` permite descartar un alta huérfana cuando tampoco existe el favorito en la familia.

El servidor devuelve el identificador recibido, la familia de la operación, el identificador de receta proporcionado y un título nulo, junto con los datos técnicos del descarte.

`SyncControllerTest.java:763-786` cubre tanto una receta inexistente como una perteneciente a otra familia y verifica la aceptación de una operación independiente del lote.

### H23

La eliminación de `findDeletedByRecipeId` como mecanismo de reactivación evita reutilizar las filas sintéticas descartadas por el servidor.

Queda una consecuencia menor de persistencia. Los descartes confirmados pueden acumularse como filas eliminadas con versión positiva en Room. No he identificado un envío recurrente causado por ellas en la implementación actual.

No lo considero bloqueante.

### H24

La primera creación de un favorito requiere un recurso existente que permita serializar dos altas simultáneas. La receta cumple esa función.

- `FavoriteRecipeService.java:56-66` bloquea primero la receta.
- `SyncService.java:352-372` incorpora las recetas de favoritos al conjunto de recetas bloqueadas ordenadamente.
- `SyncService.java:916-931` resuelve la existencia del favorito canónico.

La prueba parametrizada de `SyncControllerTest.java:835-869` cubre `push/REST`, `REST/push` y `REST/REST`, incluyendo la comprobación de que la segunda transacción llega a esperar.

Considero resuelto el conflicto original.

## 6. Evaluación de `FavoriteSyncSequencesTest`

**La prueba aporta valor real y merece conservarse. Su cobertura tiene límites importantes.**

### Cobertura positiva

- Utiliza Room real en memoria con Robolectric.
- Ejecuta el repositorio de favoritos y el de sincronización.
- Parte de tres estados iniciales.
- Combina ocho acciones en secuencias de longitud tres.
- Comprueba estado local, estado simulado del servidor y ausencia de pendientes después de las sincronizaciones finales.
- Simula respuestas perdidas y operaciones durante la sincronización.

El tamaño nominal es correcto:

`3 × 8³ = 1.536 secuencias`

Según `tests.txt`:

| Resultado | Cantidad |
|---|---:|
| Secuencias generadas | 1.536 |
| Excluidas por el residuo declarado | 108 |
| Secuencias con comprobación final efectiva | 1.428 |
| Fallos comunicados antes de corregir | 93 |
| Fallos comunicados después de corregir | 0 |

No presentaría estas cifras como 1.536 comprobaciones finales satisfactorias. Las 108 exclusiones terminan sin ejecutar las aserciones finales de `FavoriteSyncSequencesTest.kt:155-161`.

### Fidelidad del servidor simulado

El modelo de `FavoriteSyncSequencesTest.kt:213-269` representa razonablemente las operaciones principales de un único favorito:

- Identificador canónico.
- Restauración.
- Eliminación.
- Incrementos de versión.
- Sustitución de identificadores.
- Conflicto de versión.
- Consolidación de ACK.
- Restauración del estado simulado al producirse un conflicto.

No reproduce todos los comportamientos del backend real, especialmente:

- Transacciones concurrentes independientes.
- Bloqueos y visibilidad de PostgreSQL.
- Recetas eliminadas o inexistentes.
- Otras familias.
- Otros tipos de entidades en el mismo lote.
- El solapamiento temporal real del cursor.
- La aplicación del ACK en Android 1.4.1.
- Interrupciones dentro de las operaciones locales de `toggle`.

### Limitación determinante para H25

Los puntos de suspensión de `FavoriteSyncSequencesTest.kt:84-97` permiten ejecutar una acción completa antes de que el servidor procese la petición o antes de entregar la respuesta.

No permiten aplicar el ACK entre la lectura de `findAllByRecipeId` y la transacción posterior de `deleteRow`.

Aumentar exclusivamente la longitud de las secuencias no cubrirá necesariamente esta carrera. Hace falta introducir ese punto de intercalación concreto.

### Residuo excluido

La exclusión de una creación que llegó al servidor, perdió la respuesta y se eliminó localmente antes de volver a sincronizar es coherente con la limitación declarada del protocolo.

La aceptaría como exclusión documentada de esta prueba. Recomiendo mantener una prueba separada que demuestre el comportamiento residual y contabilizar explícitamente las exclusiones para detectar ampliaciones accidentales.

## 7. Compatibilidad con Android 1.4.1

He contrastado el código del tag `v1.4.1`.

En esa versión:

- `Repositories.kt:623-626` compone las altas y borrados de favoritos.
- `Repositories.kt:641-650` recupera el conflicto mediante un `pull` sin protección.
- `Repositories.kt:657-669` aplica las respuestas directamente mediante `upsertAll`.
- `Repositories.kt:724-748` elimina por identificador y crea una fila nueva cuando marca sin conexión.

El DTO de favorito publicado admite `recipeTitle` nulo. Por tanto, el descarte de H21 es compatible con el contrato examinado.

Cuando el servidor devuelve un favorito canónico activo y otro descartado, la versión publicada puede guardar ambos, quedando visible el canónico. Esto permite desbloquear las secuencias originales de unicidad y favoritos huérfanos.

**La compatibilidad tiene límites.** La versión publicada sigue sin reconciliar el estado actual de Room frente al contenido enviado. Un cambio realizado durante el vuelo del ACK puede quedar sobrescrito o reaparecer.

Tampoco dispone de la recuperación selectiva de conflictos del cliente nuevo.

Por tanto:

- Acepto que la modificación del servidor desbloquea las rutas concretas identificadas.
- No considero acreditada una protección general frente a pérdidas concurrentes en 1.4.1.
- Mantengo la recomendación de reducir al mínimo el intervalo entre el despliegue del servidor y la actualización de Android.

No he ejecutado la aplicación publicada.

## 8. Persistencia, bloqueos y aislamiento familiar

### Orden de adquisición

El orden principal examinado en `SyncService.java:263-272,352-378` es:

1. Familia.
2. Recetas ordenadas por identificador.
3. Despensa.
4. Favoritos.
5. Notas.
6. Listas durante su procesamiento.

La creación REST de favoritos adquiere receta y después favorito. Es compatible con el orden relativo de la subida.

Las operaciones REST de contenido y fotografías examinadas bloquean la receta. No he encontrado un ciclo concreto nuevo entre esas operaciones y las subidas revisadas.

La serialización por familia mantiene la solución anterior al problema de las listas cruzadas.

**Límite de esta conclusión:** no he capturado el SQL generado por Hibernate ni observado los bloqueos efectivos de PostgreSQL. La conclusión es estática y no constituye una demostración general de ausencia de interbloqueos.

### Aislamiento familiar

En las rutas nuevas examinadas:

- Las recetas se buscan dentro de la familia de la operación.
- La búsqueda del favorito canónico utiliza familia y receta.
- El descarte de una receta desconocida no devuelve el título de una receta ajena.
- El bloqueo previo de recetas se encuentra restringido por familia.

No he observado una regresión funcional de aislamiento en esas operaciones.

La comprobación existente sobre identificadores ajenos que terminan rechazados por la base de datos queda como reserva de tratamiento de errores. Un 500 constituye una respuesta inadecuada aunque la escritura haya sido rechazada.

### Contenido de recetas y dependencias de versión

El cambio de `markContentChanged()` conserva la modificación de `updatedAt`, lo que permite continuar descubriendo recetas modificadas mediante las descargas basadas en fecha.

No he encontrado en el escritorio examinado una dependencia directa que exija incrementar la versión padre para refrescar una receta después de cambiar su contenido.

La dependencia funcional que sí resulta relevante es la comprobación del borrado agregado de H26.

## 9. Evaluación de residuos declarados

| Residuo | Evaluación |
|---|---|
| Menús sin bloqueo | Aceptable provisionalmente mientras los clientes no los editen offline. |
| Creación confirmada en servidor, respuesta perdida y borrado local posterior | Reserva aceptable para esta ronda, con riesgo explícito de reaparición. |
| Listado REST solicitado antes de la subida y recibido después | Reserva. Puede restaurar una copia antigua. La recuperación depende de que una descarga posterior vuelva a incluir la fila. |
| La subida de una foto retiene la receta | Aceptable como coste de serialización. Conviene vigilar duración y esperas. |
| Versiones publicadas | Riesgo operativo temporal. Requiere minimizar la coexistencia de versiones. |
| 409 que descarta una modificación propia sin avisar | Aceptable provisionalmente para conflictos reales declarados. No cubre conflictos artificiales ni pérdidas sin conflicto. |
| Favorito reenviado tras perder la respuesta y eliminado entretanto por otro miembro | Reserva aceptable y correctamente identificada como ambigüedad del reenvío. |
| Nota ligada a una receta borrada | Reserva condicionada. El 400 puede detener otros cambios del lote, aunque Android no cree actualmente esas notas. |
| Identificador de otra familia rechazado con 500 | Reserva de tratamiento de errores. Debe mantenerse el rechazo sin modificar la otra familia y normalizarse la respuesta. |
| Borrado offline de receta con contenido ajeno posterior | **No aceptable como simple residuo técnico. H26.** |

H25 queda fuera de las excepciones declaradas. No necesita una respuesta perdida ni una intervención concurrente de otro miembro.

## 10. Validación ejecutada

### Comprobaciones propias

- Lectura de la tabla vigente de modelos y esfuerzos.
- Consulta de las tres colas mediante Node `v24.24.0`.
- Contraste del registro de la tarea, commit validado y revisión pendiente.
- Lectura de mi informe de la ronda 2.
- Revisión del cambio desde `5193356` y contraste de los puntos relevantes del rango completo.
- Consulta del código del commit solicitado mediante Git.
- Contraste con el tag `v1.4.1`.
- Revisión estática de las transacciones de Room y de los caminos de ACK, borrado, recuperación y reenvío.
- Revisión de las pruebas nuevas y del servidor simulado.
- Comprobación de las dependencias de versión en las rutas examinadas.
- Revisión del orden de bloqueos y las condiciones de pertenencia familiar.
- `git diff --check` sobre los fuentes Android, backend y escritorio, tanto para el rango completo como para la última corrección. Ambos terminaron con código cero.
- Comprobación manual de aspectos aplicables de `owasp-security` relativos a integridad, pertenencia familiar y tratamiento de errores.

El árbol consultado tiene como `HEAD`:

`f8f3284e52d37edf3032e93db7ebfd96d6e51ae2`

Sus diferencias respecto del commit sometido a revisión corresponden al registro, al relevo y a la evidencia. No hay diferencias entre ambos commits en Android, backend ni escritorio.

### Integridad de la evidencia

He calculado la huella SHA-256 de:

- `.superpowers/revision-6/evidencia.json`
- `docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia.json`

Ambas coinciden con la huella solicitada y con la registrada en el ledger.

El JSON identifica correctamente el commit revisado y la base del rango.

### Evidencia aportada por el implementador

Los tres perfiles de `evidencia.json` registran salida cero.

| Perfil | Resultado comunicado en `tests.txt` |
|---|---|
| Backend | 288 pruebas, 0 fallos |
| Escritorio | 174 pruebas, 0 fallos, 1 omitida |
| Android | 232 pruebas, 0 fallos |
| Android `assembleDebug` | Correcto |

El rojo previo aportado incluye los fallos de favoritos huérfanos, caducidad de la receta, creación simultánea y las cuatro pruebas Android indicadas.

`scan.txt` comunica:

- Semgrep sin hallazgos.
- TruffleHog con tres coincidencias no verificadas en ejemplos de pruebas y documentación.
- Salida cero.

He comprobado los artefactos aportados. No he repetido esas ejecuciones.

## 11. Validación no ejecutada

Por la restricción expresa de solo lectura y las capacidades disponibles, no he ejecutado:

- Compilaciones Maven o Gradle.
- Suites automatizadas de Android, backend o escritorio.
- `assembleDebug`.
- Reproducciones ejecutadas de H25, H26 y H27.
- Room, Robolectric ni las 1.536 secuencias.
- Pruebas sobre PostgreSQL real.
- Captura del SQL de Hibernate.
- Observación directa de bloqueos o interbloqueos.
- Pruebas manuales con Android 1.4.1 o la versión nueva.
- Semgrep o TruffleHog.
- `owasp-compliance-checker`, no disponible entre las herramientas identificadas. No emito un PASS de cumplimiento OWASP.
- `--authorship` y `--gate`, cuyo recorrido del historial puede crear almacenamiento temporal para `merge-tree`.
- `git fetch` y `git pull`, incompatibles con la orden de solo lectura.
- iOS, excluido expresamente.

No puedo acreditar el identificador exacto del modelo efectivo ni el esfuerzo seleccionado por el host. La declaración de ambos como `DESCONOCIDO` no acredita por sí misma el cumplimiento del perfil mínimo H.

No he modificado archivos, creado commits, lanzado subagentes ni consultado informes de otros agentes sobre esta tarea.

## 12. Cierre y gobernanza

**Resultado de Codex en ronda 3: CAMBIOS_REQUERIDOS.**

Quedan dos bloqueantes según esta revisión:

1. **H25:** garantizar que quitar un favorito alcance al identificador canónico aunque el ACK sustituya la fila durante la operación.
2. **H26:** proteger el contenido concurrente frente al borrado agregado offline o resolver expresamente la política de producto correspondiente.

H27 queda como reserva media con una corrección acotada recomendada.

La huella y las pruebas aportadas son coherentes con el commit revisado. Los resultados favorables de las suites no cubren las dos secuencias bloqueantes descritas.

Al tratarse de la tercera ronda de Codex, corresponde aplicar el procedimiento de `PENDIENTE_INTERVENCION_HUMANA` establecido en `AGENTS.md` cuando se registre este veredicto. No procede abrir una cuarta ronda ordinaria sobre la misma tarea.

**Revisiones pendientes según el registro consultado:**

- Codex, ronda 3, cuyo resultado se entrega en este informe.
- Google Antigravity, ronda 2, en su ámbito independiente.

El registro permanece sin modificar por la orden de solo lectura.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
