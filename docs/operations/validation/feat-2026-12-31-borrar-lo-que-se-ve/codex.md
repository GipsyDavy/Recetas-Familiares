Commit: 726d925089c65c4edf34f63b83e89f12b68d1572
Evidencia-SHA256: 7fbea8bbdc6fd564b91d726cb72c19674ba6ce4b312cbe7f94c5953e8af0d583
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-31-borrar-lo-que-se-ve` · Ronda 1 de 3.

**Impiden aprobar R388 y R389.** El primero permite perder un borrador nuevo al terminar un borrado anterior. El segundo permite confirmar la eliminación de contenido que ha cambiado desde que se presentó la pregunta.

R390 y R391 son aplazables.

## 1. Dictamen sobre las correcciones anteriores

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R384 | Cerrado | `remember(myRating)` invalida la pregunta cuando cambia la valoración, incluido un cambio de versión con el mismo identificador. |
| R385 | Corregido en su escenario original | El fallo conserva el formulario y explica el motivo. Queda una variante de concurrencia nueva en R388. |
| R386 | Cerrado | `Sending.leave` comunica tanto el fallo pendiente como el recibido antes de abandonar la pantalla. |
| R387 | Cerrado | «Editar» permanece deshabilitado mientras el formulario está abierto. |
| H304 | Cerrado | El fallo recibido fuera de la zona visible se comunica al salir. |
| H305 | Cerrado en el alcance revisado | `teller()` comprueba usuario, generación de caché y sesión. El éxito tardío de `deleteRating` también comprueba la cuenta. |

La repetición de un fallo al abandonar un formulario que sigue sin guardarse es coherente con la decisión comunicada. No la considero una duplicación accidental.

## 2. Hallazgos

### R388 — Alta · Un borrado pendiente puede cerrar una valoración nueva y perder lo escrito

**Introducido por esta tarea. Impide aprobar.**

**Ubicaciones**

- `RecipeScreens.kt:91-95,103-106,130,136-138,152`
- `RecipeDetailScreen.kt:201-204,313-322`
- `RecipeBookScreen.kt:106-109,139-145`
- `RecetasViewModel.kt:1272-1282,1312-1323`

**Escenario concreto**

1. La persona tiene una valoración y confirma su eliminación sin abrir el formulario de edición.
2. El servidor procesa el borrado, pero su respuesta todavía no ha llegado al cliente.
3. La persona entra en «Cocinar» y vuelve al detalle. Se conserva `Preparation`, incluida la instancia de `RatingForm`.
4. Al volver se ejecuta otra vez `loadRatings`. La consulta puede responder antes que la petición anterior y devolver una lista sin la valoración eliminada.
5. Aparece «Añadir valoración». Este botón permanece habilitado aunque el borrado siga en curso.
6. La persona pulsa el botón y escribe una valoración nueva.
7. Llega el éxito del borrado anterior y ejecuta `form.close()`. Desaparece el formulario nuevo.

La causa está en la combinación de estas dos instrucciones.

```kotlin
sending.send(onDone = form::close) { onDone, onError ->
    onDelete(myRating.id, onDone, onError)
}
```

```kotlin
OutlinedButton(
    onClick = { form.start(null) },
    modifier = Modifier.fillMaxWidth()
)
```

`start()` sustituye la instancia de `Sending`, pero la respuesta anterior conserva una referencia a `form::close`, que actúa sobre el formulario actual.

Además, mientras la lista está vacía y el formulario cerrado, tampoco se representa `FormProblem` para ese borrado. Si la petición termina fallando después de haberse sustituido `Sending`, su error puede quedar sin destinatario visible.

**Propuesta mínima**

- Deshabilitar «Añadir valoración» también con `sending.inProgress`.
- Representar el estado y el fallo del borrado cuando el formulario está cerrado, independientemente de que siga existiendo `myRating`.
- Como protección adicional, comprobar que el envío que termina sigue siendo el del formulario antes de cerrarlo.

**Prueba necesaria**

Usar una lista mutable de valoraciones y la respuesta diferida `Answer` que ya existe en `DetailsAndDialogsTest`. Confirmar el borrado, retirar la valoración de la lista antes de contestar y comprobar que no se puede iniciar otro formulario. Probar tanto éxito como fallo.

Las pruebas actuales de borrado utilizan una lista constante en `DetailsAndDialogsTest.kt:868-873`. No ejercitan esta combinación.

### R389 — Alta · La confirmación de receta, nota y despensa puede referirse a contenido anterior al que se elimina

**La relectura de la versión actual en los repositorios es anterior. Las nuevas confirmaciones del detalle no protegen frente a ella. Impide aprobar.**

**Ubicaciones**

| Elemento | Confirmación | Operación efectiva |
|---|---|---|
| Receta | `RecipeDetailScreen.kt:325-330`, `RecipeBookScreen.kt:178` | `Repositories.kt:723-730` |
| Nota | `NotesScreens.kt:128,204-217` | `Repositories.kt:1839-1846` |
| Despensa | `StockScreens.kt:135,214-227` | `Repositories.kt:810-817` |

**Escenario concreto**

1. Se abre la ficha del producto «Arroz» y se solicita su eliminación.
2. El diálogo pregunta si se quiere quitar «Arroz».
3. En otro dispositivo se modifica ese mismo registro, que pasa a llamarse «Leche». La sincronización incorpora el cambio a Room mientras sigue abierta la pregunta.
4. El diálogo continúa mostrando «Arroz».
5. Al confirmar, la operación de borrado recupera el registro actual y marca como eliminado «Leche» utilizando su versión actual.

En despensa, la operación efectiva es:

```kotlin
val current = liveItem(item.id, familyId) ?: return@run
stockDao.upsertAll(listOf(current.copy(
    deleted = true,
    updatedAt = Instant.now().toString(),
    syncVersion = dirtyVersion(current.syncVersion)
)))
```

El mismo patrón existe en notas y recetas.

**El identificador permanece igual.** No he encontrado una sustitución de identificador equivalente a la de R384 en estas tres confirmaciones. El problema es que puede haber cambiado el contenido que la persona cree estar eliminando.

La diferencia es relevante porque la corrección de R384 protege expresamente también las modificaciones de una misma valoración.

He comprobado además que `ConcurrentEditSyncTest.kt:124-151` contempla deliberadamente borrar utilizando la versión actual desde una copia antigua. Por tanto, conservar el objeto original en la interfaz no garantiza que el repositorio elimine exclusivamente el contenido confirmado.

**Propuesta mínima**

Invalidar la confirmación cuando la entidad vigente desaparezca o cambie su contenido relevante respecto al mostrado. Exigir una nueva confirmación con los datos actuales.

Conviene mantener el comportamiento existente cuando únicamente cambia la versión por haberse confirmado en el servidor una creación local cuyo contenido sigue siendo idéntico.

Para garantizar completamente la condición ante una escritura concurrente entre la comprobación y el borrado, la comparación tendría que realizarse también dentro de la transacción local. Esto ampliaría las rutas actuales de la tarea, sin exigir necesariamente cambiar el contrato del servidor.

**Prueba necesaria**

Actualizar la lista de entrada mientras está abierto cada diálogo, conservando el identificador y modificando el título, nombre o contenido. Verificar que la confirmación antigua no puede ejecutar el borrado.

Las pruebas de `DetailsAndDialogsTest.kt:112-158` demuestran que se pregunta, se puede cancelar y se elimina una sola vez. Utilizan entidades constantes y repositorios simulados.

La confirmación mediante deslizamiento de nota y despensa ya tenía este riesgo antes del rango. Las confirmaciones del detalle son nuevas.

### R390 — Media · El fallo de una invitación o edición de miembro puede desaparecer al cambiar automáticamente de familia

**Introducido por el cambio del aviso global al error local. Aplazable.**

**Ubicaciones**

- `ProfileScreen.kt:109-119,164-168,202-219,362-369,941,1268`
- `RecetasViewModel.kt:489-503,671-677,744-751`
- `SharedComposables.kt:166-176`

**Escenario concreto**

1. Se abre Perfil y empieza la actualización de las familias.
2. Antes de recibir esa actualización, se envía una invitación o una modificación de miembro.
3. La actualización comunica que la persona ya no pertenece a la familia activa y se selecciona otra.
4. `remember(activeFamilyId)` descarta el diálogo anterior, como corresponde.
5. La petición pendiente falla, por ejemplo, porque se han perdido los permisos.
6. `onError` actualiza un `Sending` que ya no tiene representación en pantalla.

El aviso de cambio de familia explica el cambio de contexto, pero no comunica el resultado de la operación pendiente.

En el código anterior ambos fallos utilizaban `_userMessage.emit`. Ahora solo se comunican mediante el callback del diálogo. A diferencia del cambio de nombre y de la valoración, estos dos diálogos no llaman a `Sending.leave`.

**Propuesta mínima**

Enlazar el envío de ambos diálogos con `teller()` cuando se desmonten por un cambio de contexto, respetando la cancelación explícita y evitando avisar a otra cuenta.

**Prueba necesaria**

Ampliar `FamilyChangeScreenTest.kt:139-169` para enviar antes de cambiar de familia y completar posteriormente la petición con error. Verificar que la misma persona recibe un único aviso y que una cuenta distinta no lo recibe.

Las pruebas existentes verifican el cierre de los diálogos al cambiar de familia, pero no el destino de sus respuestas pendientes.

### R391 — Baja · La prueba de R384 no fuerza una recomposición al descargar una valoración idéntica

**Introducido en las pruebas de esta tarea. Aplazable.**

**Ubicación:** `DetailsAndDialogsTest.kt:841-855`.

La prueba contiene:

```kotlin
var mine by mutableStateOf(myRating)
```

Y posteriormente:

```kotlin
mine = mine.copy()
```

Con la política de igualdad estructural predeterminada de `mutableStateOf`, esa asignación equivalente puede no producir ninguna recomposición.

Por tanto, comprobar que la pregunta sigue abierta después de la asignación demuestra que permanece abierta sin un cambio observable de estado. No demuestra por separado que sobreviva a una recomposición causada por una descarga equivalente.

La implementación de `remember(myRating)` es correcta por inspección. La reserva afecta a la fuerza de la prueba.

**Propuesta mínima**

Forzar una recomposición mediante otra entrada observable o utilizar una política de estado que notifique la sustitución por una instancia estructuralmente igual.

Añadiría también un caso que cambie exclusivamente `syncVersion`, manteniendo las estrellas y el comentario. El caso actual modifica simultáneamente las estrellas y la versión.

## 3. Revisión del resto del rango

| Área | Resultado de la inspección |
|---|---|
| Confirmación de fotografía | Favorable. El elemento de `LazyRow` tiene la clave `photo.id` en `RecipeDetailScreen.kt:290`. |
| Valoración sustituida con el diálogo abierto | Favorable. La pregunta queda vinculada a la valoración completa. |
| Cancelación tras deslizar | Favorable. Se captura el estado antes de poner a `null` las referencias pendientes. |
| Búsqueda global | Favorable para la apertura por identificador, los filtros y la conservación del contenido cubierto. |
| Salida de formularios | Favorable para la intervención de `LocalUnfinished`, la confirmación de descarte y el bloqueo durante el guardado de recetas. |
| Edición de mensajes | Favorable. El éxito y el fallo contestan antes de esperar espacio para el aviso. Se conserva el texto añadido durante el guardado. |
| Formulario del nombre | Favorable para el fallo recibido detrás de la búsqueda, la salida posterior y la cancelación explícita. |
| Creación de familia y verificación de correo | Sin otra regresión demostrada en las rutas modificadas. |
| Compra y pérdida de permisos | Favorable para el cierre de las acciones protegidas mediante `canEdit`. |
| Memoria de pruebas | El cambio de `maxHeapSize` está limitado a las pruebas unitarias. |
| Aislamiento familiar | No he identificado una nueva operación que permita modificar datos de otra familia en el alcance revisado. |

No he encontrado otro recorrido ordinario demostrado que deje permanentemente visible «Enviando…» ni una duplicación adicional de avisos distinta de la repetición deliberada al abandonar un fallo sin resolver.

## 4. Valoración de las pruebas nuevas

### Cobertura de las correcciones

| Corrección | Pruebas | Valoración |
|---|---|---|
| R384 | `DetailsAndDialogsTest.kt:841-855` | Detecta la sustitución de identificador y una modificación de la misma valoración. Reserva R391. |
| R385 | `DetailsAndDialogsTest.kt:810-837` | Demuestra conservación del borrador, error, reintento y cierre tras el éxito. Falta R388. |
| R386 y H304 | `DetailsAndDialogsTest.kt:696-782` | Adecuada para errores anteriores y posteriores al desmontaje, desplazamiento, búsqueda y cancelación. |
| R387 | `DetailsAndDialogsTest.kt:860-866` | Adecuada para la disponibilidad de «Editar». |
| H305 | `RecetasViewModelTest.kt:770-800` | Adecuada para el cambio de usuario y el éxito tardío del borrado. |
| Respuestas de formularios | `RecetasViewModelTest.kt:716-768` | Comprueba los callbacks, los errores esperados y la ausencia de aviso global cuando corresponde. |
| Despensa y notas | `RecetasViewModelTest.kt:822-839` | Comprueba que el rechazo conserva el formulario y devuelve el motivo. |

### Mutaciones

He contrastado estáticamente `mutaciones/errores.mjs` con el código revisado y `mutaciones/resultados.txt`.

- 122 casos definidos.
- 122 nombres distintos registrados como detectados.
- Los 122 patrones originales existen en los archivos correspondientes.
- Para cada caso he encontrado al menos una prueba fallida consignada cuyo nombre existe en la clase correspondiente.
- No aparecen casos consignados como `ESCAPA` o `NO COMPILA` en el resultado definitivo.

Hay una precisión sobre el recuento. Son **122 ejecuciones de casos de mutación y 121 modificaciones de código distintas**. Los dos casos de `errores.mjs:43` eliminan exactamente la misma protección `busy -> Unit`, comprobándola mediante dos clases de pruebas diferentes.

Esto es válido como comprobación independiente de ambos recorridos.

El resultado respalda la sensibilidad de las pruebas frente a los errores seleccionados. No demuestra cobertura de todas las combinaciones entre recarga de datos, respuesta tardía y desmontaje.

También he comprobado el tramo `1ceadbde..726d9250`. Los únicos cambios Android posteriores son la memoria de las pruebas y la captura de `told` sin retener la instancia completa de `DetailsAndDialogsTest`. No cambia el código Android de producción.

## 5. Validación ejecutada

He realizado directamente, en solo lectura:

- Verificación de los identificadores completos de ambos extremos del rango.
- Comparación de `diff-tarea.patch` con Git para sus 28 archivos y de `diff-correccion.patch` para sus 10 archivos. Ambos coinciden.
- Comprobación de que los parches incluyen todos los archivos Android modificados en sus respectivos rangos.
- Comprobación de que el código Android del árbol de trabajo coincide con el commit revisado.
- `git diff --check` sobre Android, con salida 0.
- Cálculo independiente del SHA-256 de `evidencia.json` y comparación con el archivo registrado. Coinciden con la huella solicitada.
- Lectura del registro, relevo, informes anteriores, cambios de producción, pruebas y dependencias directas relevantes.
- Consulta de las tres colas de revisión mediante Node 24.
- Recuento independiente de los resultados de `tests.txt` y contraste estático de las mutaciones.

### Evidencia aportada por el implementador

| Comprobación | Resultado documentado |
|---|---|
| Piloto Android | Salida 0 sobre `726d9250` |
| Clases de prueba | 54 |
| Pruebas | 761 |
| Omitidas | 0 |
| Fallos y errores | 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas en ejemplos, 0 verificadas |
| Mutaciones | 122/122 casos detectados |

El recuento independiente de `tests.txt` coincide con el total comunicado.

## 6. Validación no ejecutada

- Gradle y Maven, por la restricción expresa del encargo.
- Reejecución dinámica de las mutaciones.
- Reproducción dinámica de R388 a R391. Los hallazgos proceden de la inspección del código y del seguimiento de estados y callbacks.
- Emulador, teléfono real, TalkBack, Android 15 o posterior y compilación release.
- Reejecución de Semgrep y TruffleHog.
- `validate-review-ledger.mjs --authorship` no pudo terminar. El entorno de solo lectura rechazó la creación del directorio temporal de comprobación de fusiones con `EPERM`.
- Auditoría completa de cumplimiento OWASP mediante `owasp-compliance-checker`, no disponible en esta sesión. He aplicado `owasp-security` al ámbito revisado. No declaro un PASS de cumplimiento.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Cierre de la ronda

**Impiden aprobar**

- **R388.** Una respuesta de borrado anterior puede cerrar el formulario de una valoración nueva.
- **R389.** Una confirmación puede eliminar contenido actualizado que la persona no ha confirmado.

**Pueden pasar a una tarea posterior**

- **R390.** Comunicación del fallo pendiente de invitación o edición de miembro al cambiar de familia.
- **R391.** Refuerzo de la prueba de igualdad y cambio exclusivo de versión.

Las correcciones de R384 a R387 resuelven los escenarios originales. Solicito otra ronda por los dos recorridos adicionales identificados en el rango completo.

**Revisión pendiente:** Google Antigravity, ronda 1, según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
