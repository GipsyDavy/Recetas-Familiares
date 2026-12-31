Commit: c3d5168764eaceff834c092c9ffab29696de4505
Evidencia-SHA256: 9c8bf4bda652e0d5e9d0465fe0a5c12be4f45c1d3f48e89961acd8e9bb7e84e6
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-31-atras-y-giro-temporizador`. Ronda 3 de 3.

**Impide aprobar únicamente R369.** Los escenarios concretos de R366, R367 y R368 están corregidos. La nueva regla introduce una excepción de ejecución alcanzable con datos válidos al sincronizar instrucciones repetidas.

## 1. Hallazgos

### R369 — Alta — Excepción al cambiar entre minutos vacíos y cero en instrucciones repetidas

**Impide aprobar. Regresión introducida en esta ronda.**

Archivos afectados

- `ui/CookingScreen.kt:258-267,279-286`
- `ui/CookingStepsTest.kt:147-267`

La comparación de duraciones y la identificación de pasos idénticos utilizan dos criterios distintos.

En la línea 279 se equiparan `null` y `0`.

```kotlin
.map { it.timerMinutes ?: 0 }.sorted()
```

En la línea 285 se comparan directamente los valores originales.

```kotlin
this[it].timerMinutes == step.timerMinutes
```

La línea 286 presupone que ambas comprobaciones garantizan el mismo número de coincidencias.

```kotlin
return after.twins()[before.twins().indexOf(index)]
```

Esa garantía es falsa.

#### Escenario concreto

Una persona abre el modo cocina y permanece en el primer paso. Otra edita la receta en el escritorio, escribe `0` en un campo de minutos anteriormente vacío y guarda.

| Posición | Antes | Después |
|---|---|---|
| 1, paso actual | Reposar · sin minutos | Reposar · 0 min |
| 2 | Reposar · 5 min | Reposar · 5 min |

Todos los identificadores se renuevan.

| Operación | Resultado |
|---|---|
| `before.times("Reposar")` | `[0, 5]` |
| `after.times("Reposar")` | `[0, 5]` |
| `before.twins()` | `[0]` |
| `after.twins()` | `[]` |
| `before.twins().indexOf(index)` | `0` |
| Acceso final | `emptyList()[0]` |

**Resultado determinista de la operación: `IndexOutOfBoundsException`.**

También ocurre en sentido inverso, al borrar el cero y dejar vacío el campo.

La excepción se produce dentro de `update()`, invocado desde la recogida del flujo en `CookingScreen.kt:130`. No hay tratamiento local de la excepción. Puede provocar el cierre de la aplicación y la pérdida del estado de cocina.

No hace falta que el paso actual tenga una cuenta activa, una descarga partida, una reordenación ni una receta especialmente grande.

#### Alcanzabilidad

He comprobado las dependencias directas que permiten producir y recibir estos valores.

| Archivo | Evidencia |
|---|---|
| `RecipeFormDialog.java:294-298,345-349,410-421` | El escritorio acepta el campo vacío como `null` y `0` como entero. |
| `RecipeStepRequest.java:12-13` | `@Min(0)` permite cero y el tipo `Integer` admite ausencia de valor. |
| `RecipeContentService.java:96-104,195-209` | Sustituye los pasos y conserva el valor recibido. |
| `RecipeStepEntity.java:55-59,73-80` | Conserva los minutos y genera identificadores nuevos. |
| `SyncService.java:636-646` | Devuelve los minutos almacenados. |
| `Repositories.kt:1944-1946` | Android conserva los minutos recibidos. |
| `Entities.kt:49-54` | La entidad admite `Int?`. |
| `RecipeFormScreen.kt:315-329`, `RecipeInput.kt:52` | Android también admite ambos valores. |

El escenario se puede producir mediante las interfaces existentes y con datos familiares legítimos.

#### Comparación entre versiones

| Versión | Comportamiento ante este escenario |
|---|---|
| Base `6a3c020` | No realiza esta indexación. |
| Ronda 2 `fbc87cd` | Comprueba las coincidencias exactas antes de indexar. |
| Ronda 3 `c3d5168` | Equipara las duraciones y después accede a una coincidencia inexistente. |

He contrastado también el bytecode de `CookingSteps.class` disponible en el directorio de compilación. Contiene la normalización a cero, la comparación de los valores originales y el acceso mediante `List.get()` sin comprobación adicional.

No he ejecutado el escenario en la JVM de Android.

#### ¿Es un límite declarado?

No. La lista recibida contiene los valores necesarios para detectar la diferencia. El problema procede de utilizar dos relaciones de igualdad incompatibles dentro de la misma decisión.

#### Propuesta mínima

Utilizar el mismo criterio para comparar las duraciones y buscar sus coincidencias.

Recomiendo conservar la distinción entre ausencia de duración y cero, comparando el multiconjunto de valores originales mediante una ordenación que admita nulos.

```kotlin
fun List<RecipeStepEntity>.times(text: String) =
    filter { it.instruction == text }
        .map { it.timerMinutes }
        .sortedWith(nullsFirst<Int>())
```

Como protección adicional, sustituir el acceso directo por `getOrNull()`.

```kotlin
return after.twins().getOrNull(before.twins().indexOf(index))
```

Añadir pruebas de regresión para:

- `[Reposar null, Reposar 5] → [Reposar 0, Reposar 5]`.
- La transformación inversa.
- El mismo escenario con el segundo reposo seleccionado y su temporizador en marcha.
- Una aparición entre varias idénticas que pierde su coincidencia exacta.

La solución queda limitada a Android. No necesita migración ni cambios de servidor.

### R370 — Baja — Las pruebas de emisiones sucesivas renuevan identificadores que deberían conservarse

**Aplazable. Introducido en las pruebas de esta ronda.**

Archivo afectado `ui/CookingStepsTest.kt:22-26,194-228`.

El auxiliar `receive()` genera identificadores nuevos en cada llamada.

En la prueba de R367, la secuencia ejecutada representa aproximadamente lo siguiente:

```text
[Pelar A, Batir B]
[Lavar C]
[Lavar D]
[Lavar E, Pelar F, Batir G]
```

En una descarga paginada donde las filas anteriores permanecen en Room, la secuencia relevante sería:

```text
[Pelar A, Batir B]
[Lavar C]
[Lavar C, Pelar D, Batir E]
```

La diferencia importa porque la segunda secuencia entra en la rama de identificadores conservados de `CookingScreen.kt:276`.

Sucede algo equivalente con la segunda sincronización de R366. La prueba vuelve a renovar todos los identificadores.

**Esto limita lo que demuestran esas pruebas.** La inspección del código confirma que la rama de identificadores conservados mantiene detenido el temporizador en ambos escenarios concretos.

Además, R367 se prueba comenzando con la cuenta en marcha, pero falta la variante comenzando con la cuenta en pausa solicitada en la revisión anterior.

**Propuesta mínima:** utilizar el auxiliar existente `receiveSame()` para las emisiones que conservan las filas ya descargadas y repetir R367 con ambos estados iniciales.

No considero que esta carencia impida aprobar por sí sola.

## 2. Dictamen sobre R366–R368

| Hallazgo | Estado | Motivo |
|---|---|---|
| R366 · Duraciones intercambiadas | **Cerrado** | La comparación de todas las duraciones impide que `[5, 30] → [8, 5]` transfiera la cuenta. |
| R367 · Lista parcial sin vecinos | **Cerrado** | Los vecinos inmediatos deben coincidir y conservar su número de apariciones. |
| R368 · Pulsación posterior al movimiento | **Cerrado** | `go()` comprueba el estado vigente y rechaza el destino actual o inválido. |
| H293 · Comentario anticuado | **Cerrado** | Eliminado de `BackAndRotationTest.kt`. |

### R366

`CookingScreen.kt:279-286` y `CookingStepsTest.kt:194-205`.

La nueva comparación detecta correctamente el escenario de la ronda anterior.

| Emisión | Resultado |
|---|---|
| Reposar 5, Amasar, Reposar 30 | Primer reposo comenzado |
| Reposar 8, Amasar, Reposar 5 | Primer reposo parado en `08:00` |
| Reposar 8, Amasar, Reposar 12 | Primer reposo sigue parado en `08:00` |

La prueba comprueba tanto la marcha como la pausa y verifica los segundos restantes.

La mutación `c7` aporta evidencia adicional de que la prueba detecta la eliminación de la comparación de duraciones.

R369 es una regresión diferente, originada por la implementación de esta comparación.

### R367

`CookingScreen.kt:289-293` y `CookingStepsTest.kt:207-239`.

El paso «Batir» tenía como vecinos «Pelar» y el final. El único «Lavar» recibido tiene como vecinos el principio y el final.

La comparación falla correctamente y la cuenta queda parada.

| Secuencia | Resultado |
|---|---|
| `[Pelar, Batir] → [Lavar]` | Lavar parado |
| `[Pelar, Batir] → [] → [Lavar]` | Lavar parado |
| `[Pelar, Batir] → [Lavar, Pelar, Batir]` | Se conserva la cuenta de Batir |
| `[Batir] → [Batir bien]`, mismos minutos | Se conserva la cuenta |

La comprobación de vecinos repetidos también está presente.

Queda la reserva de cobertura R370.

### R368

`CookingScreen.kt:145-150,175,182-201,250-255` y `CookingStepsTest.kt:241-254`.

La decisión se ha trasladado correctamente al objeto que contiene el estado actual.

- Los botones utilizan `stepBy`.
- Los gestos utilizan `stepBy`.
- Las teclas de volumen utilizan `stepBy`.
- El destino se calcula con `cooking.index`.
- `go()` rechaza el índice actual y los destinos inválidos.
- El sonido y la vibración dependen del cambio efectivo.

La prueba comprueba la conservación de la instancia del temporizador y el rechazo de los destinos inválidos. Las mutaciones `c18` y `c19` respaldan esas comprobaciones.

No reproduce directamente la intercalación temporal de una pulsación con una recomposición de Compose. La corrección de esa ruta queda respaldada por la inspección estática.

## 3. Dictamen sobre la regla nueva

### Identificadores conservados

La línea 276 da prioridad al identificador cuando existe alguna coincidencia entre ambas listas.

Si desaparece el identificador del paso seleccionado, no intenta recuperar su cuenta mediante semejanza textual.

Correcto conforme al criterio solicitado.

### Todos los identificadores nuevos

| Regla | Dictamen |
|---|---|
| Texto único antes y después | Correcta. Admite movimiento y cambio de minutos. |
| Texto repetido | Correcta para duraciones positivas. R369 impide considerarla correcta para todo el dominio admitido. |
| Orden entre coincidencias idénticas | Correcto cuando las dos comparaciones de duración son compatibles. |
| Texto desaparecido y sustitución entre vecinos | Correcta conforme a la definición solicitada. |
| Cambio simultáneo de texto y minutos | La nueva cuenta queda parada. |
| Destino no identificable | La cuenta queda parada. |
| Lista vacía transitoria | Conserva el estado anterior. |
| Receta terminada | Permanece terminada. |

### Búsqueda independiente de transferencias

Ejecuté `mutaciones/huecos.mjs`. Reproduje sus **165.476 casos**.

También realicé una enumeración independiente en memoria, sin utilizar ese script como implementación, incluyendo duraciones `null`, `0`, `5` y `8`.

| Comprobación | Resultado |
|---|---:|
| Transiciones con paso actual de duración positiva, listas de uno a tres pasos | 5.165.928 |
| Continuaciones con temporizador positivo | 627.840 |
| Continuaciones fuera de las dos categorías solicitadas | **0** |
| Transiciones adicionales examinadas con listas de uno o dos pasos, incluyendo pasos sin temporizador | 46.800 |
| Accesos sin coincidencia disponible en esa segunda enumeración | **84** |

Las dos enumeraciones se solapan. No deben sumarse como casos independientes.

Son simulaciones de la lógica de decisión. No constituyen una ejecución de Kotlin ni de Compose.

### Límites de `huecos.mjs`

El resultado aportado es reproducible, con estas precisiones:

- La línea 10 únicamente utiliza duraciones de 5 y 8 minutos.
- La línea 22 genera secuencias de dos operaciones para listas iniciales de menos de tres pasos.
- La línea 27 examina descargas parciales para secuencias de una operación.
- La línea 2 conserva directamente las duraciones, mientras que Kotlin transforma `null` en cero.
- Una indexación inexistente en JavaScript devuelve `undefined`. La indexación equivalente en Kotlin puede lanzar una excepción.

Por tanto, el resultado de los 165.476 casos es válido dentro de su dominio. No cubre R369.

### Ambigüedades que pueden quedar para después

No he encontrado otra transferencia de una cuenta positiva que incumpla las categorías declaradas.

Continúan siendo relevantes los límites conocidos.

**Sustitución visualmente indistinguible**

```text
[Batir 5] → [Lavar 5]
```

Puede representar una corrección del texto o la sustitución completa del paso. Con identificadores renovados y los mismos vecinos, ambas interpretaciones son compatibles.

**Descarga parcial**

```text
[Batir 5] → [Lavar 5] → [Lavar 5, Batir 5]
```

En la emisión intermedia puede producirse la misma apariencia que en una corrección legítima. Cuando llega la lista completa, el identificador de «Lavar» puede consolidar la asociación.

Es un límite declarado de la heurística.

**Instrucciones repetidas**

```text
[Reposar 5, Reposar 8] → [Reposar 8, Reposar 5]
```

Puede ser una reordenación o un intercambio de duraciones. La política elegida sigue la coincidencia de texto y duración. Sin identidad estable, la lista por sí sola no determina cuál de las dos operaciones ha ocurrido.

No considero estos tres casos nuevos bloqueantes dentro del contrato solicitado.

La mejora estructural sería conservar identificadores estables en las ediciones del escritorio. Queda fuera del alcance actual.

## 4. Revisión del rango completo

He contrastado el rango `6a3c0209..c3d51687`, incluida la tarea heredada.

| Superficie | Dictamen |
|---|---|
| Navegación general | Favorable |
| Chats familiar y privado | Favorable |
| Confirmación de formularios | Favorable |
| Giro y configuración | Favorable con las limitaciones de prueba declaradas |
| Cabeceras desplazables | Favorable con reserva de comprobación en dispositivo |
| Barras del sistema | Favorable |
| Cambios descartados | Favorable |
| Temporizador y sincronización | **Cambios requeridos por R369** |
| Aislamiento familiar | Sin regresión demostrada en el cambio |
| Servidor, contratos y migraciones | Sin modificaciones |

### Navegación y formularios

- `RecetasApp.kt:498-499` establece el retorno desde otros apartados y la búsqueda.
- `ChatSheet.kt:187-192,233` comparte la protección entre la flecha y «Atrás».
- `ConversationsScreen.kt:75` permite volver desde el listado de conversaciones.
- `NotesScreens.kt:98,287` y `StockScreens.kt:108,316` manejan la salida de detalles y formularios.
- `RecipeFormScreen.kt:96-105,338` protege los campos modificados y bloquea la salida durante el guardado.
- `SharedComposables.kt:154-180` contempla la confirmación de mensajes que llegan mientras está abierta la pregunta de salida.

No he identificado un nuevo bloqueante en estas rutas.

### Giro, configuración y disposición

- `AndroidManifest.xml:22` declara los nueve cambios de configuración solicitados.
- `RecipeDetailScreen.kt:142-167,209` separa la gestión de las barras y actualiza el cálculo dependiente de densidad.
- `Pizarra.kt:129-145` vuelve a aplicar el tratamiento de la barra al cambiar el tema.
- `SharedComposables.kt:133-150` conserva la estructura de composición y desplaza prioritariamente la cabecera con poca altura.

La prueba del manifiesto verifica las declaraciones de configuración. No demuestra por sí sola el comportamiento completo de una actividad real sometida a rotaciones.

Mantengo la recomendación de comprobar la inercia de las cabeceras antes de publicar.

### Cambios descartados

`DiscardedChangesDialog.kt:30-45,49-71`.

Se mantiene el tratamiento del lote y de la familia activa. La lista utiliza composición diferida, muestra el recuento y permite desplazar el título junto con los avisos.

La comprobación con numerosos avisos respalda el cambio de presentación.

### Seguridad

Revisión OWASP limitada a las superficies modificadas.

- [x] Identificación de entradas y límites de confianza afectados.
- [x] Consulta de referencias aplicables.
- [x] Revisión de navegación, chat, configuración y datos sincronizados.
- [x] Contraste de los hallazgos con los controles existentes.
- [x] Clasificación y comunicación de resultados.

R369 es un problema de robustez ante datos válidos sincronizados, relacionado con el tratamiento de condiciones excepcionales.

No he encontrado una nueva fuga entre familias ni una modificación de los mecanismos de autenticación o autorización.

`owasp-compliance-checker` no está disponible en esta sesión. No emito una certificación de cumplimiento OWASP.

## 5. Qué impide aprobar y qué puede aplazarse

| Asunto | Decisión |
|---|---|
| **R369 · Excepción con minutos vacíos y cero** | **Impide aprobar** |
| R370 · Fidelidad de las emisiones sucesivas en las pruebas | Aplazable |
| R366 | Cerrado |
| R367 | Cerrado |
| R368 | Cerrado |
| H293 | Cerrado |
| H288 · Pérdida de formularios al cambiar de pestaña o buscar | Anterior, sprint 3.2 |
| R336 · Edición de mensajes enviados | Anterior, sprint 3.2 |
| Pérdida de estado tras destrucción del proceso | Anterior |
| Recreación por cambio de idioma o tamaño de letra | Limitación declarada |
| Sustituciones indistinguibles y repetición de instrucciones | Límite declarado |
| Identificadores estables al guardar en escritorio | Mejora posterior |
| Inercia de las cabeceras | Comprobar antes de publicar |

## 6. Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Existencia del commit solicitado | Confirmada |
| Correspondencia de base, commit y registro | Confirmada |
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia versionada | Coincide |
| `diff-tarea.patch` frente a Git sobre los `owned_paths` | Coincidente, 2.325 líneas normalizadas |
| `diff-correccion.patch` frente a Git sobre los `owned_paths` | Coincidente, 178 líneas normalizadas |
| Android del árbol de trabajo frente al commit solicitado | Sin diferencias |
| Android entre el commit solicitado y `HEAD` | Sin diferencias |
| `git diff --check` del rango completo | Salida 0 |
| `git diff --check` de la corrección Android | Salida 0 |
| Validación estructural del registro | Correcta, 37 tareas |
| Consulta de las tres colas | Ejecutada |
| Validación histórica `--authorship` | Bloqueada por `EPERM` al crear un directorio temporal |
| Recuento independiente de `tests.txt` | 53 clases, 698 pruebas, 0 omitidas, 0 fallos y 0 errores declarados |
| Recuento de mutaciones | 64 identificadores distintos con detección registrada |
| Ejecución de `huecos.mjs` | 165.476 casos |
| Enumeración independiente de transiciones | Confirma R369 |
| Inspección del bytecode disponible mediante `javap` | Confirma las operaciones relevantes de R369 |
| Revisión estática OWASP | Ejecutada sobre el alcance modificado |

El commit de coordinación posterior `f749f8df` modifica el registro, el relevo y la evidencia. No modifica Android.

El escaneo suministrado declara cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI ficticias de pruebas y documentación.

### Validación no ejecutada

- Gradle y Maven, por instrucción expresa.
- Compilación independiente y ejecución de las 698 pruebas.
- Ejecución independiente de las 64 mutaciones.
- Reproducción de R369 en Kotlin, Robolectric, emulador o dispositivo.
- Semgrep y TruffleHog independientes.
- Pruebas en teléfono real, TalkBack y compilación release.
- Comprobación en emulador de las correcciones posteriores a la primera revisión.
- Validación histórica completa de autoría y gate de integración.

Las cifras del piloto, las mutaciones y el escaneo corresponden a evidencia aportada por el implementador. He comprobado su contenido y recuentos en los términos indicados.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Decisión de ronda 3

**Un hallazgo de severidad alta que impide aprobar y una reserva de severidad baja.**

La corrección de R366–R368 es satisfactoria para los escenarios previamente comunicados. El acceso fuera de límites introducido en esta última corrección exige resolver R369 antes de recomendar la integración.

Al haberse agotado la tercera ronda, corresponde aplicar el procedimiento de escalada de `AGENTS.md §4`.

**Recomiendo corregir mediante una sucesora H.** La modificación necesaria es localizada, verificable con pruebas unitarias y no requiere ampliar el alcance al servidor.

Revisión independiente pendiente según el registro consultado: Google Antigravity, ronda 3, diseño y riesgo del rango completo.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
