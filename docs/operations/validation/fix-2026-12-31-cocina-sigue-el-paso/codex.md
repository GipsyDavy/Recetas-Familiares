Commit: 61ddde1c24ebf2bf0722a6a405188ccce84dbe16
Evidencia-SHA256: dc8ed6a54016c22a5b31ab951e87691cfaa188c42c48b9b2046c74f83d80227e
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-31-cocina-sigue-el-paso`. Ronda 1 de 3.

**Ningún hallazgo impide aprobar.** R369, H294 y R370 quedan cerrados. La garantía del acceso por posición es correcta. Quedan dos reservas aplazables, una funcional del rango heredado y otra sobre la precisión con la que se describe la cobertura de la nueva prueba.

## 1. Hallazgos

### R371 — Media — Una eliminación definitiva de todos los pasos conserva las instrucciones anteriores

**Ubicación:** `CookingScreen.kt:258-265`, `CookingScreen.kt:129-135`.

**Origen:** introducido en el rango completo respecto a `6a3c0209`. Ya estaba presente en `c3d5168`.

**Escenario concreto**

1. Una persona está cocinando una receta con dos pasos y un temporizador en marcha.
2. Otra persona edita la receta, elimina todas las instrucciones y conserva los ingredientes.
3. La sincronización termina y Room emite una lista vacía.
4. No llega posteriormente ninguna lista con pasos.

La implementación ejecuta:

```kotlin
if (steps.isEmpty()) return
```

Se conservan indefinidamente las instrucciones anteriores, la posición y el temporizador mientras permanezca abierta esa pantalla.

El escenario es admisible según el código existente:

- `RecipeFormScreen.kt:315,329` descarta las instrucciones en blanco.
- `RecipeInput.kt:36-53` permite una lista vacía de pasos.
- `Repositories.kt:386-387,698-716` marca como eliminados los pasos retirados.
- `Daos.kt:101-107` excluye los pasos eliminados de la consulta observada.
- `RecipeBookScreen.kt:91-108,137-140` mantiene abierta la receta seleccionada.

En la base `6a3c0209`, `CookingScreen.kt:129-133` utilizaba directamente la lista emitida. Una lista vacía dejaba de presentar las instrucciones anteriores y eliminaba el temporizador.

**Impacto**

La persona puede seguir viendo instrucciones que ya no forman parte de la receta sincronizada.

La conservación durante un vacío transitorio es deliberada y está justificada. La prueba `BackAndRotationTest.kt:351-368` comprueba precisamente que incluso una ausencia de 70 segundos conserva la cuenta.

No he encontrado una señal en `CookingSteps.update()` que permita distinguir una descarga incompleta de una eliminación definitiva.

**Propuesta mínima**

Distinguir ambos estados mediante una señal fiable de finalización de la sincronización. Mientras la descarga esté incompleta, conservar la cuenta. Si se confirma que la receta ya no tiene pasos, reflejar ese estado y evitar presentar las instrucciones eliminadas como vigentes.

Añadir una prueba específica de eliminación definitiva manteniendo la prueba del vacío transitorio.

**Clasificación:** aplazable. No provoca una excepción ni demuestra una transferencia de la cuenta a otro paso. Resolverlo correctamente exige distinguir dos estados que actualmente producen la misma entrada. No recomiendo introducir un tiempo de espera arbitrario.

### R372 — Baja — La prueba denominada exhaustiva tiene un dominio más reducido de lo que indica su comentario

**Ubicación:** `CookingStepsTest.kt:251-276`.

**Origen:** introducido en `61ddde1`.

La nueva prueba es útil y su contador es correcto. Su comentario y la descripción de la cobertura admiten una precisión.

Los generadores utilizan:

- Antes del cambio, textos `A` y `B`.
- Después del cambio, textos `A` y `N`, o `A` y `B`.
- Duraciones `null`, `0`, `5` y `8`, excluyendo `8` en la tercera posición.
- Identificadores completamente renovados.
- Temporizador en marcha únicamente cuando el paso dispone de uno.

Por ejemplo, una transición desde `[A, B]` hasta `[B, N, A]` no pertenece al conjunto generado.

Además, los dos conjuntos de destinos contienen recetas comunes formadas exclusivamente por `A`.

| Magnitud | Resultado comprobado |
|---|---:|
| Recetas iniciales | 456 |
| Combinaciones iniciales de receta y posición | 1.288 |
| Destinos generados | 912 |
| Destinos distintos por contenido | 844 |
| Iteraciones | 1.174.656 |
| Transiciones distintas por contenido y posición | 1.087.072 |
| Iteraciones con temporizador inicial positivo | 528.960 |

La aserción de la línea 274 comprueba una condición necesaria para continuar la cuenta. Una implementación que detuviera siempre el temporizador también superaría esa aserción concreta.

Las pruebas específicas restantes sí comprueban casos en los que es obligatorio conservar la cuenta.

**Propuesta mínima**

Precisar el comentario de la prueba, indicando el dominio generado y que se comprueba la ausencia de continuaciones indebidas. Mantener el contador actual como número de iteraciones.

Opcionalmente, incorporar destinos que combinen `A`, `B` y `N`.

**Clasificación:** aplazable. No invalida la corrección ni la evidencia de las pruebas ejecutadas.

## 2. Dictamen sobre R369 y H294

**Cerrados.**

`CookingScreen.kt:267,279-286,296-299` utiliza ahora el mismo criterio de duración en todas las decisiones relevantes.

```kotlin
private fun minutesOf(step: RecipeStepEntity) =
    step.timerMinutes?.takeIf { it > 0 } ?: 0
```

| Operación | Criterio actual |
|---|---|
| Comparación de duraciones | `minutesOf` |
| Localización de pasos idénticos | `minutesOf` |
| Conservación del temporizador existente | `minutesOf` |
| Creación del temporizador | `minutesOf` |

El escenario que provocaba R369 queda resuelto en ambos sentidos.

```text
[Reposar null, Reposar 5]
              ↓
[Reposar 0,    Reposar 5]
```

Las dos listas producen las duraciones normalizadas `[0, 5]`. El primer paso sigue careciendo de temporizador y el segundo conserva su cuenta.

La prueba `sinMinutosYConCeroEsLoMismo`, en `CookingStepsTest.kt:233-249`, cubre las dos direcciones y comprueba la identidad de la instancia del temporizador del segundo paso.

Las mutaciones aportadas respaldan la regresión:

- `c20` recupera la comparación directa de minutos anulables en `twins()`. Fallan la prueba específica y la exhaustiva.
- `c21` separa cero y vacío al comparar duraciones. Falla la prueba específica.

## 3. Garantía del acceso por posición

**La garantía se cumple para cualquier longitud de las listas dentro del modelo de ejecución revisado.**

La expresión examinada es `CookingScreen.kt:286`:

```kotlin
return after.twins()[before.twins().indexOf(index)]
```

La demostración requiere comprobar dos condiciones.

### 3.1. El índice buscado existe

En `CookingScreen.kt:260-263`, el argumento `step` de `placeOf()` procede de:

```kotlin
val current = before.getOrNull(index)
```

Solo se invoca `placeOf()` cuando `current` existe.

Por construcción, `before[index]` tiene la misma instrucción y la misma duración normalizada que `step`.

Por tanto, `index` pertenece a `before.twins()` y su `indexOf(index)` nunca devuelve `-1` en esa rama.

### 3.2. La posición existe en la lista de destino

Para alcanzar la línea 286 debe haberse superado esta comprobación:

```kotlin
if (timesNow != times) return null
```

`times()` filtra por instrucción, transforma las duraciones mediante `minutesOf()` y ordena la lista resultante.

La igualdad de ambas listas ordenadas garantiza que cada duración aparece exactamente el mismo número de veces en ambas. Se conservan las multiplicidades.

Como `twins()` filtra por la misma instrucción y la misma duración normalizada, se cumple:

```text
before.twins().size == after.twins().size
```

Si denominamos `k` a la posición del paso actual entre sus idénticos:

```text
0 ≤ k < before.twins().size
0 ≤ k < after.twins().size
```

El acceso es válido.

Esto incluye instrucciones repetidas, duraciones repetidas, combinaciones de cero y vacío y cualquier ordenación de los pasos.

`placeOf()` es privado y se ejecuta sin suspensiones entre la obtención del paso y el acceso. No he encontrado una modificación intermedia de las listas o del índice en esa ruta.

**No considero necesario añadir `getOrNull()` en la línea 286.** La corrección actual elimina la causa de la excepción y mantiene explícita la garantía.

## 4. Dictamen sobre R370

**Cerrado.**

| Escenario | Archivo y líneas | Resultado |
|---|---|---|
| R366, cambio de duraciones repetidas | `CookingStepsTest.kt:194-207` | La segunda emisión conserva los tres identificadores. |
| R367, descarga parcial | `CookingStepsTest.kt:209-223` | La lista completa conserva el identificador de la fila ya descargada. |
| R367, cuenta pausada | `CookingStepsTest.kt:212-216` | Se ejercitan marcha y pausa. |
| R367, vacío intermedio | `CookingStepsTest.kt:212-222` | Se ejercitan ambas variantes. |
| R367, descarga completa | `CookingStepsTest.kt:225-230` | Se exige conservar el temporizador original. |

`assertWaiting()`, en `CookingStepsTest.kt:39-43`, comprueba la instrucción, la posición, el estado detenido y el tiempo completo.

La segunda emisión ya recorre la rama de identificadores conocidos de `CookingScreen.kt:276`, que era la carencia señalada en R370.

## 5. Comprobación independiente de la prueba exhaustiva

Ejecuté en memoria una enumeración independiente de las reglas de selección y normalización. No utilicé Gradle ni ejecuté Kotlin.

Primero reproduje el dominio del generador aportado. Después lo amplié permitiendo `8` minutos también en la tercera posición y combinaciones de los tres textos en los destinos.

| Comprobación | Dominio aportado | Dominio ampliado |
|---|---:|---:|
| Transiciones examinadas | 1.174.656 | 3.150.048 |
| Transiciones con cuenta inicial positiva | 528.960 | 1.575.024 |
| Accesos por posición entre repetidos | 39.726 | 73.728 |
| Accesos inválidos con la comparación anterior de `twins()` | 10.980 | 18.968 |
| Accesos inválidos con la comparación corregida | **0** | **0** |
| Continuaciones de cuenta | 35.724 | 131.744 |
| Continuaciones fuera de las dos categorías declaradas | **0** | **0** |

Los dominios se solapan. Sus resultados no deben sumarse.

Las cifras de la implementación anterior representan posiciones inexistentes detectadas por el modelo independiente. No constituyen excepciones observadas ejecutando la aplicación.

### Qué demuestra la prueba Kotlin

Dentro del dominio generado, comprueba:

- Que las actualizaciones terminan sin lanzar excepciones.
- Que la posición resultante permite consultar el paso correspondiente.
- Que una cuenta en marcha procedía de un paso con temporizador.
- Que la cuenta únicamente continúa cuando coincide el texto o coinciden los vecinos inmediatos.

### Qué queda fuera de esa prueba concreta

- Identificadores parcialmente conservados.
- Listas vacías y recetas terminadas.
- Descargas sucesivas con identidad estable.
- Todos los estados de pausa y tiempo consumido.
- La conservación obligatoria del temporizador cuando corresponde.
- La identificación inequívoca de la intención de una edición.

Varias de estas condiciones están cubiertas por otras pruebas del mismo archivo.

La seguridad del acceso por posición para listas de cualquier tamaño queda respaldada por la demostración del apartado 3, independientemente de los límites de la enumeración.

## 6. Revisión del rango completo

He contrastado los cambios de `6a3c0209..61ddde1c`, incluidos los heredados de las dos tareas sustituidas.

| Superficie | Dictamen |
|---|---|
| Navegación general y búsqueda | Favorable |
| Chat familiar y privado | Favorable |
| Confirmación de salida de formularios | Favorable |
| Protección durante el guardado de recetas | Favorable |
| Giro y cambios de configuración | Favorable con las limitaciones de prueba declaradas |
| Cabeceras desplazables | Favorable, pendiente de comprobación física de la inercia |
| Barras del sistema | Favorable |
| Avisos de cambios descartados | Favorable |
| Seguimiento de pasos y temporizador | Favorable con R371 |
| Cobertura de regresión | Favorable con R372 |
| Aislamiento familiar | Sin regresión demostrada |
| Servidor, contratos y migraciones | Sin modificaciones |

### Navegación y formularios

- `RecetasApp.kt:498-499` incorpora el retorno desde otros apartados y la búsqueda.
- `ChatSheet.kt:187-192,233` comparte la protección entre la flecha y el botón del sistema.
- `ConversationsScreen.kt:75` permite volver desde el listado de conversaciones.
- `NotesScreens.kt:98,287` y `StockScreens.kt:108,316` protegen las rutas de detalle y edición.
- `RecipeFormScreen.kt:96-104,337` contempla los datos introducidos y el guardado en curso.
- `SharedComposables.kt:154-180` contempla la recepción de un mensaje mientras está abierta la confirmación.

No he identificado un nuevo bloqueante en estas rutas.

### Giro y disposición

`AndroidManifest.xml:22` declara los nueve cambios de configuración previstos. `BackAndRotationTest.kt:510-522` comprueba esas declaraciones.

`SharedComposables.kt:133-150` mantiene la estructura de composición y prioriza el desplazamiento de la cabecera cuando hay poca altura.

`RecipeDetailScreen.kt:142-167,209` y `Pizarra.kt:129-145` contemplan los cambios de tema y densidad.

Mantengo la recomendación de comprobar la inercia de las cabeceras antes de publicar. Las pruebas del manifiesto y de disposición no acreditan por sí solas el comportamiento completo de una actividad real sometida a rotaciones.

### Cambios descartados

`DiscardedChangesDialog.kt:30-71` conserva la selección del lote y el filtrado por familia activa. La presentación diferida, el recuento y el desplazamiento conjunto del título y los avisos son coherentes con el objetivo.

### Seguridad

Revisión OWASP limitada a las superficies modificadas.

- [x] Identificación de entradas y límites de confianza afectados.
- [x] Consulta de referencias aplicables.
- [x] Revisión de configuración, navegación, chat y datos sincronizados.
- [x] Contraste de los escenarios con los controles existentes.
- [x] Clasificación y comunicación de resultados.

No he encontrado una nueva fuga entre familias ni modificaciones de los mecanismos de autenticación o autorización.

`owasp-compliance-checker` no está disponible en esta sesión. No emito una certificación de cumplimiento OWASP.

## 7. Riesgos y trabajo posterior

| Asunto | Decisión |
|---|---|
| R369 / H294 | Cerrado |
| R370 | Cerrado |
| R371, eliminación definitiva de todos los pasos | Aplazable |
| R372, precisión del dominio de prueba | Aplazable |
| H288, pérdida de formularios al cambiar de pestaña o buscar | Anterior al rango, sprint 3.2 |
| R336, edición de mensajes enviados | Anterior al rango, sprint 3.2 |
| Pérdida de estado tras la terminación del proceso | Anterior, fuera del alcance |
| Ambigüedad entre pasos indistinguibles con identificadores renovados | Límite declarado |
| Sustitución entre los mismos vecinos durante una descarga parcial | Límite declarado |
| Inercia de las cabeceras | Comprobar antes de publicar |

Mantener identificadores estables en las ediciones del escritorio permitiría reducir las ambigüedades restantes. No lo exijo en esta revisión.

## 8. Validación

### Ejecutada directamente

| Comprobación | Resultado |
|---|---|
| Lectura del commit y comparación con la base solicitada | Conforme |
| Comparación de `diff-tarea.patch` con Git sobre las rutas declaradas | Coincidencia exacta de las 2.377 líneas |
| Comparación de `diff-correccion.patch` con Git | Coincidencia exacta de las 146 líneas |
| SHA-256 de `evidencia.json` | Coincide |
| Comparación del JSON aportado con el objeto Git registrado | Coincide |
| `git diff --check` del rango Android | Salida 0 |
| `git diff --check` de la corrección Android | Salida 0 |
| Consulta de las tres colas con Node 24.24.0 | Solo figura pendiente esta revisión de Codex |
| Recuento independiente de `tests.txt` | 53 clases, 700 pruebas, 0 omitidas, 0 fallos, 0 errores |
| Recuento de identificadores de mutación detectados | 66 distintos |
| Enumeración independiente del dominio aportado | 1.174.656 iteraciones |
| Enumeración independiente ampliada | 3.150.048 transiciones |
| Comparación del Android revisado con el HEAD actual | Sin diferencias |

El HEAD local es posterior al commit revisado. Los cambios posteriores corresponden al registro, relevo, evidencia e informe de Antigravity. El dictamen se vincula exclusivamente al commit solicitado.

### Evidencia aportada e inspeccionada

- `evidencia.json` registra `gradle testDebugUnitTest --rerun-tasks` con salida 0.
- `tests.txt` incluye 25 pruebas de `CookingStepsTest` y 31 de `BackAndRotationTest`.
- `mutaciones/resultados.txt` registra 66 de 66 mutaciones detectadas.
- `scan.txt` informa de cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog en ejemplos de prueba, sin bloqueantes.

### No ejecutada directamente

- Gradle, Maven, compilación Debug o Release.
- Pruebas Kotlin, Robolectric o Compose.
- Reproducción del fallo anterior sobre la JVM.
- Mutaciones, Semgrep o TruffleHog.
- Emulador, teléfono real o TalkBack.
- Validación completa de historial mediante `--authorship` o `--gate`, cuyo comprobador de fusiones utiliza almacenamiento temporal.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 9. Cierre

**Bloqueantes abiertos por esta revisión: 0.**

La corrección de R369 elimina la incompatibilidad entre las dos comparaciones de duración. R370 reproduce adecuadamente las emisiones sucesivas con identificadores conservados. La prueba exhaustiva aporta evidencia válida dentro de su dominio.

Recomiendo aprobar el rango completo con R371 y R372 registradas para seguimiento posterior. La integración continúa sujeta al procedimiento de gobernanza del proyecto.
