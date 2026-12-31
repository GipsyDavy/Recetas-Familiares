Commit: ab38c0449fdf3e3eaded277a8fe768f5bdbb31ec
Evidencia-SHA256: fdde63209ed2411d648cccef812c5e6a51f6b909d7aee330d283036e40e88823
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-31-atras-y-giro-temporizador`. Ronda 1 de 3.

**Impiden aprobar R362 y R363.** Las secuencias concretas de R360 y R361 están corregidas. Quedan dos regresiones funcionales en el modo cocina y dos reservas aplazables.

## 1. Hallazgos

### R362 — Alta — Un paso con texto repetido puede arrancar sin haber sido iniciado

**Impide aprobar. Regresión respecto a la base.**

Archivos afectados

- `ui/CookingScreen.kt:257-281`
- `ui/CookingStepsTest.kt:18-22,143-151`
- `CONTINUAR.md:7603`

La identificación del paso da prioridad al texto que ocupa el índice anterior, incluso cuando existen varias instrucciones iguales y los identificadores permiten distinguirlas.

**Escenario concreto**

Una receta tiene estos tres pasos. Las letras representan sus identificadores.

| Posición | Antes | Después de reordenar |
|---|---|---|
| 1 | A · Reposar · 5 min | B · Reposar · 30 min |
| 2 | C · Amasar | C · Amasar |
| 3 | B · Reposar · 30 min | A · Reposar · 5 min |

1. Se inicia A y transcurren diez segundos. Quedan `04:50`.
2. Otra persona intercambia los dos pasos «Reposar».
3. `placeOf()` devuelve inmediatamente el índice 0 porque coincide la instrucción.
4. Los minutos han cambiado y `goesOn` resulta verdadero.
5. **B empieza una cuenta de treinta minutos sin que nadie lo haya iniciado.** Se pierde la cuenta de A.

También ocurre al eliminar A y recibir `[C, B]`. En ese caso, `moved.singleOrNull()` identifica B como la única coincidencia restante y transmite la marcha.

La simulación independiente de las condiciones del código produce estos resultados.

| Secuencia | Base `6a3c020` | Commit revisado |
|---|---|---|
| Intercambiar A y B | B parado en `30:00` | B en marcha en `30:00` |
| Eliminar A | C sin temporizador | B en marcha en `30:00` |
| Insertar otro «Reposar» de 8 minutos delante de A, estando A en pausa | Nuevo paso parado | Nuevo paso parado, se pierde la cuenta pausada de A |

**Los identificadores sí aportan información en una vía de sincronización existente.**

He comprobado las dependencias directas para determinar si el escenario es alcanzable.

- `RecipeFormScreen.kt:90-93,118-121,329` conserva la entidad original al editar y reordenar pasos.
- `Repositories.kt:353-387,698-715` conserva los identificadores de las filas existentes.
- `Repositories.kt:1266-1269` envía esos identificadores.
- `SyncService.java:488-530,636-646` actualiza la entidad existente y devuelve su identificador.
- `Repositories.kt:1944-1948` conserva el identificador recibido.

La sustitución completa mediante `RecipeContentService.java:88-99,195-209` sí genera entidades nuevas. Ambas vías existen.

Por tanto, la afirmación de que el servidor siempre regenera todos los identificadores es demasiado amplia. El fallo descrito puede corregirse en Android sin modificar el servidor ni el contrato.

**Propuesta mínima**

1. Buscar primero el identificador del paso actual cuando siga presente.
2. Si el identificador ha desaparecido, evitar atribuir su marcha a otro identificador que ya pertenecía a un paso distinto.
3. Mantener la heurística textual para las sustituciones completas con identificadores regenerados. Ante coincidencias ambiguas, dejar el temporizador parado.
4. Añadir pruebas de intercambio, eliminación e inserción con instrucciones repetidas, identificadores conservados y temporizador tanto en marcha como en pausa.

`CookingStepsTest` regenera todos los identificadores en cada llamada a `receive()`. Su prueba de duplicados cubre dos coincidencias desplazadas, pero omite la coincidencia en el índice original y la desaparición de uno de dos pasos previamente iguales.

### R363 — Alta — Los deslizamientos consecutivos pueden utilizar un índice antiguo

**Impide aprobar. Regresión introducida en `ab38c044`.**

Archivo afectado

- `ui/CookingScreen.kt:129-132,145-151,183-191`

Antes, `index` era una propiedad delegada sobre `mutableIntStateOf`. El detector de gestos podía consultar el valor vigente.

Ahora se obtiene una copia del entero durante la composición:

```kotlin
val index = cooking.index
```

El detector sigue instalado mediante `pointerInput(Unit)` y calcula el destino con ese entero capturado.

```kotlin
if (drag < -SwipeThreshold.toPx() / 2) goTo(index + 1)
else if (drag > SwipeThreshold.toPx() / 2) goTo(index - 1)
```

`rememberUpdatedState(::go)` mantiene actualizada la función receptora. El argumento se calcula antes de invocarla, utilizando el índice capturado por el detector.

El comportamiento de las claves y los valores capturados está documentado en el [código oficial de AndroidX Compose](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/input/pointer/SuspendingPointerInputFilter.kt).

**Escenario concreto**

Con tres pasos y el detector iniciado en el primero:

1. Deslizar hacia la izquierda solicita el índice 1. Se muestra el segundo paso.
2. Deslizar nuevamente hacia la izquierda puede volver a solicitar el índice 1.
3. `go()` descarta la petición porque ya está en ese índice.
4. Deslizar hacia la derecha puede solicitar `-1`, que también se descarta.

Una reordenación recibida durante la sesión puede producir igualmente destinos incorrectos y provocar que `cooking.go()` sustituya el temporizador del paso que se estaba cocinando.

**Propuesta mínima**

Leer `cooking.index` dentro de `onDragEnd`, o utilizar una clave de `pointerInput` que reinicie el detector cuando cambie el índice.

Añadir una prueba de pantalla con tres pasos y gestos consecutivos que recorra `1 → 2 → 3 → 2 → 1`, además de un desplazamiento después de una reordenación sincronizada.

La regresión se fundamenta en la inspección del código y el comportamiento documentado de Compose. No he ejecutado el gesto en un dispositivo.

### R364 — Media — Una lista vacía transitoria suspende la cuenta atrás

**Aplazable. Corrección parcial de un problema anterior.**

Archivos afectados

- `ui/CookingScreen.kt:131-135,157-166,257-259`
- `ui/CookingStepsTest.kt:165-176`

`CookingSteps.update()` conserva el objeto `StepTimer` cuando recibe una lista vacía. Sin embargo, antes de regresar asigna esa lista a `list`.

La pantalla obtiene entonces un paso nulo y también un temporizador nulo:

```kotlin
val timer = cooking.timer.takeIf { step != null }
```

Esto cambia la clave de `LaunchedEffect` y cancela la corrutina que descuenta segundos.

**Escenario concreto**

- Quedan `04:50` en un temporizador en marcha.
- La sincronización entrega una lista vacía que permanece cinco segundos.
- Vuelve el mismo paso con idéntica duración.

Si Compose ha procesado el estado vacío, durante ese intervalo la cuenta no avanza. El temporizador reaparece aproximadamente en `04:50`, cuando debería quedar aproximadamente `04:45`.

La versión anterior podía perder completamente el temporizador. El cambio actual mejora ese comportamiento, aunque sigue existiendo una interrupción temporal.

**Propuesta mínima**

Separar el temporizador que mantiene la cuenta del que se muestra en pantalla. Añadir una prueba Compose con reloj controlado que mantenga la emisión vacía durante varios segundos y compruebe el tiempo restante tras recuperarse.

La prueba unitaria actual demuestra que se conserva la referencia al objeto. No demuestra que siga descontando segundos.

### R365 — Baja — Una receta terminada puede volver a quedar abierta tras dos sincronizaciones

**Aplazable. Regresión acotada introducida por el nuevo ajuste del índice.**

Archivos afectados

- `ui/CookingScreen.kt:134,257-269`
- `ui/CookingStepsTest.kt:178-188`

**Escenario concreto**

1. Se termina una receta de dos pasos. El índice vale 2.
2. Otra persona elimina el segundo paso. El índice se ajusta a 1 y continúa apareciendo «¡Buen provecho!».
3. Otra sincronización vuelve a entregar dos pasos.
4. El índice sigue valiendo 1, que vuelve a ser una posición válida. La pantalla abandona el estado de receta terminada y muestra el segundo paso.

El temporizador reaparece parado. No se transmite una marcha indebida.

En la base, para esta secuencia concreta el índice permanecía en 2 y la receta seguía terminada después de recuperar los dos pasos.

**Propuesta mínima**

Si la intención es conservar la finalización, detectar que el índice anterior representaba el final de una lista conocida y trasladarlo al tamaño de la lista nueva. Extender la prueba existente con una segunda actualización que vuelva a aumentar el número de pasos.

## 2. Dictamen sobre los hallazgos anteriores

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R360 | **Cerrado en su escenario original** | Al intercambiar «Batir» y «Hornear», se sigue a «Batir» y se conserva su cuenta. Cambiar después los minutos de «Hornear» no lo pone en marcha. |
| H290 | **Cerrado en su escenario original** | Al eliminar «Batir», «Hornear» ya figuraba en la lista anterior y queda parado, aunque coincidan los minutos. |
| R361 | **Cerrado** | El nuevo gesto corto y la mutación `f7` aportan evidencia específica de transferencia de la inercia. |
| R358 | **Se mantiene corregido** | El diálogo desaparece cuando se confirma el envío y permanece cuando existe otro borrador. |
| R350 | **Se mantiene corregido** | El segundo y tercer acceso utilizan usuarios distintos y permiten identificar cuál llega a ejecutarse. |

R362 identifica otra secuencia de transmisión indebida de la marcha. El cierre del ejemplo original de R360 no permite dar por satisfecha todavía la garantía general del temporizador.

## 3. Revisión del rango completo

### «Atrás», formularios y chats

He revisado los manejadores y sus consumidores en `RecetasApp.kt`, `ConversationsScreen.kt`, `ChatSheet.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeFormScreen.kt` y `SharedComposables.kt`.

- La búsqueda dispone de su propio retorno y limpia la consulta.
- Desde otros apartados se vuelve a Recetas.
- Los detalles de nota y producto tienen retorno específico.
- Los formularios comparan los valores presentes con los iniciales, incluidos ingredientes y pasos.
- Mientras se guarda una receta, se intercepta «Atrás» y se desactiva «Cancelar».
- Ambos chats protegen el borrador y la flecha utiliza el mismo mecanismo de retorno.
- La confirmación de un envío pendiente retira la pregunta cuando ya no queda texto por perder.
- Se mantienen las claves de familia y conversación relevantes para la separación de los chats.

No he identificado otra regresión demostrable en estos cambios ni una nueva vía de acceso entre familias.

### Giro, configuración y barras

El manifiesto declara los nueve cambios de configuración que comprueba `BackAndRotationTest.kt:463-476`.

`RecipeDetailScreen.kt:142-167,206-210` y `theme/Pizarra.kt:129-145` incorporan la actualización de las barras al cambiar el modo visual y la reevaluación del umbral de desplazamiento cuando cambia la densidad.

Las pruebas de `SystemBarsTest` comprueban el cambio sucesivo de modo y la restauración de la barra superior al abandonar la pantalla.

**Límite de la evidencia.** La comprobación de los indicadores del manifiesto demuestra su declaración. Por sí sola no demuestra la conservación de todos los estados durante una rotación física, con todas las versiones de Android y combinaciones de configuración.

### Cabeceras, listas y cambios descartados

`SharedComposables.kt:133-150` conserva la composición de cabecera y lista al cambiar la altura disponible. La conexión de desplazamiento consume primero el recorrido necesario para apartar la cabecera.

La prueba `FamilyChangeScreenTest.kt:552-593` comprueba:

- Posición inicial de la lista mientras se aparta la cabecera.
- Transferencia de la inercia mediante el gesto corto de 30 dp en 48 ms.
- Desplazamiento posterior de la lista.
- Conservación de la posición al cambiar la altura.
- Recuperación de la cabecera antes de activar la actualización.

La mutación `f7`, que consume la velocidad disponible en `onPreFling`, hace fallar precisamente esta prueba según los resultados aportados. Considero resuelta R361.

También he inspeccionado las tres hojas de capturas. Respaldan que las listas pueden recuperarse al desplazar la cabecera y que los chats dejan sitio al formulario de nota. Son representaciones de prueba con datos ficticios.

El diálogo de cambios descartados emplea una lista diferida, incluye el título dentro del contenido desplazable y conserva el filtrado por familia. Las pruebas aportan evidencia del recuento y del acceso al último aviso entre mil elementos.

La diferencia de recorrido por inercia registrada en el relevo continúa pendiente de comprobación en emulador. No dispongo de evidencia de una pérdida funcional que la convierta en impedimento para esta revisión.

## 4. Alcance real de las pruebas nuevas

| Comportamiento | Evaluación |
|---|---|
| Reordenar dos instrucciones distintas | Cubierto en lógica y pantalla |
| Insertar delante del paso actual | Cubierto en lógica |
| Corregir texto y posteriormente cambiar minutos | Cubierto |
| Eliminar un paso y dejar otro conocido | Cubierto |
| Retirar y recuperar el temporizador | Cubierto |
| Dos coincidencias textuales fuera del índice original | Cubierto |
| Instrucción repetida en el índice original | **Falta cobertura, R362** |
| Identificadores conservados durante la sincronización | **Falta cobertura, R362** |
| Pausa durante una reordenación ambigua | **Falta cobertura** |
| Deslizamientos consecutivos en cocina | **Falta cobertura, R363** |
| Tiempo transcurrido durante una lista vacía | **Falta cobertura, R364** |
| Receta terminada que disminuye y vuelve a crecer | **Falta cobertura, R365** |
| Transferencia de inercia de cabecera a lista | Cubierto, incluida la mutación `f7` |

Hay además una diferencia entre los datos de las dos suites del temporizador. `BackAndRotationTest.kt:509` construye el identificador a partir de los minutos, por lo que dos pasos de cinco minutos pueden compartir identificador en la prueba. `CookingStepsTest.kt:19-22` genera identificadores distintos, pero siempre nuevos en cada emisión.

Conviene corregir ambas fábricas al incorporar las pruebas de R362.

## 5. Límites conocidos y problemas anteriores

No los contabilizo como regresiones nuevas.

- H288, pérdida de formularios al cambiar de pestaña o abrir la búsqueda.
- R336, edición de mensajes enviados.
- Destrucción del proceso en segundo plano.
- Recreación al cambiar idioma o tamaño de letra.
- Imposibilidad de distinguir con certeza una corrección de texto de una sustitución completa cuando desaparecen todos los identificadores y coinciden las demás características observables.

Este último límite es real para las sustituciones completas. No justifica ignorar identificadores que continúan presentes en la sincronización ordinaria.

La afirmación absoluta de `CONTINUAR.md:7603` sobre los pasos que nunca arrancan solos debe ajustarse a las garantías que realmente proporcione la corrección.

## 6. Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Base y commit solicitados | Coinciden con el registro y la evidencia |
| `diff-tarea.patch` frente a Git | Coincidente, normalizando finales de línea |
| `diff-correccion.patch` frente a Git | Coincidente, normalizando finales de línea |
| Android del árbol de trabajo e índice frente al commit revisado | Sin diferencias |
| `git diff --check` del rango Android completo | Salida 0 |
| `git diff --check` desde `5a4ec67` para Android | Salida 0 |
| SHA-256 de la evidencia entregada y versionada | Ambas coinciden con la huella solicitada |
| Validación estructural del registro | Correcta, 37 tareas |
| Consulta de las tres colas | Ejecutada |
| Recuento independiente de `tests.txt` | 53 clases, 685 pruebas, 0 omitidas, 0 fallos y 0 errores declarados |
| Recuento de mutaciones | 55 identificadores distintos con detección registrada |
| Comparación lógica independiente del temporizador | Confirma el cierre de R360 y H290, además de R362 y R365 |
| Inspección de capturas | Tres hojas revisadas |
| Revisión OWASP acotada a los cambios | Sin nuevos hallazgos de seguridad demostrables |

El commit de coordinación posterior `8dcd7893` modifica el registro, el relevo y la evidencia. Android coincide con el commit solicitado.

El escaneo suministrado declara cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún bloqueante registrado.

### Validación no ejecutada o no confirmada

- Gradle, Maven, compilación y ejecución de las pruebas Android, por la restricción expresa de solo lectura.
- Reejecución de las mutaciones, Semgrep y TruffleHog.
- Robolectric, emulador, teléfono real, TalkBack y compilación release.
- Validación completa de `--authorship`, cuyo resultado final no he podido confirmar.
- `owasp-compliance-checker`, no disponible en esta sesión. No emito una certificación de cumplimiento OWASP.

La simulación independiente reproduce las condiciones de decisión del temporizador. No constituye una ejecución del código Kotlin ni de Compose.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Decisión de revisión

| Hallazgo | Severidad | Decisión |
|---|---|---|
| R362 | Alta | Corregir antes de aprobar |
| R363 | Alta | Corregir antes de aprobar |
| R364 | Media | Aplazable |
| R365 | Baja | Aplazable |

**Revisión pendiente:** Google Antigravity, ronda 1, diseño, riesgo y coherencia documental de la tarea sucesora, según el registro consultado.

La siguiente ronda de Codex debe comprobar especialmente los identificadores conservados y regenerados, las instrucciones repetidas, la cuenta pausada y los gestos consecutivos.

**No recomiendo integrar este commit mientras permanezcan R362 y R363.** Ambos admiten una corrección limitada a Android, sin migración ni cambio de contrato.
