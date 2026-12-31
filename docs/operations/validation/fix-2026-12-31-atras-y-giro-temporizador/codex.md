Commit: fbc87cd737ecc1b19e20dc36abc64aec91fd3f4b
Evidencia-SHA256: 7ffe2e62dd2d1da8ed5f96c55ad1e359138ce9a37e345fc152b48cb3b33ab5f4
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-31-atras-y-giro-temporizador`. Ronda 2 de 3.

**Impiden aprobar R366 y R367.** Los escenarios concretos de R362 a R365 están corregidos. He encontrado otras dos secuencias en las que la cuenta pasa a un paso que nadie ha iniciado. R368 es una reserva aplazable.

## 1. Hallazgos

### R366 — Alta — Dos instrucciones repetidas que cambian de duración pueden intercambiar el temporizador

**Impide aprobar. Regresión introducida en la corrección de esta ronda.**

Archivos afectados

- `ui/CookingScreen.kt:257-269,273-282`
- `ui/CookingStepsTest.kt:147-190`

Cuando se renuevan todos los identificadores, `placeOf()` considera suficiente que se conserve el número de coincidencias exactas de texto y minutos del paso actual. Sin embargo, esa coincidencia puede pertenecer ahora a otro paso.

#### Escenario concreto

Una receta tiene dos reposos separados por un amasado. Se inicia el primero y transcurren diez segundos.

Otra persona edita las dos duraciones en el escritorio, sin mover ningún paso.

| Posición | Antes | Después |
|---|---|---|
| 1 | Reposar · 5 min, en marcha | Reposar · 8 min |
| 2 | Amasar | Amasar |
| 3 | Reposar · 30 min | Reposar · 5 min |

Los identificadores se renuevan al guardar.

1. `before.twins()` devuelve `[0]`.
2. `after.twins()` devuelve `[2]`.
3. Ambos conjuntos tienen tamaño uno.
4. La línea 280 devuelve el índice 2.
5. La línea 266 conserva directamente el temporizador porque los minutos coinciden.

**Resultado: el segundo reposo recibe la cuenta de `04:50` del primero y continúa en marcha.** El primero, al que le han asignado ocho minutos, queda abandonado.

También se traslada la cuenta si estaba en pausa. En ese caso, el segundo reposo hereda `04:50` y ofrece continuar una cuenta que no le corresponde.

La siguiente sincronización puede agravar el problema. Si ahora se conserva el identificador del segundo reposo y se cambia su duración a doce minutos, este empieza a contar `12:00` automáticamente.

#### Comparación entre versiones

| Versión | Resultado ante el primer cambio |
|---|---|
| Base `6a3c020` | Primer reposo parado en `08:00` |
| Ronda 1 `ab38c04` | Primer reposo en marcha en `08:00` |
| Ronda 2 `fbc87cd` | **Segundo reposo en marcha en `04:50`** |

El escenario es viable con el formulario existente de escritorio, que permite modificar las duraciones de las filas individualmente (`RecipeFormDialog.java:128-134,294-299,388-394`). `RecipeContentService.java:88-104,195-209` sustituye todas las entidades.

No hace falta insertar, eliminar ni reordenar ningún paso. Tampoco se trata del límite declarado de dos pasos idénticos. Las duraciones distinguen los dos reposos tanto antes como después.

#### Propuesta mínima

Cuando todos los identificadores sean nuevos y una instrucción esté repetida, comprobar también si se conserva el conjunto de duraciones de **todas** sus apariciones, incluidas las repeticiones.

Si ha cambiado, la coincidencia exacta individual puede ser accidental. Ante esa ambigüedad, dejar la cuenta parada.

Esta comprobación permite conservar el comportamiento actual en una reordenación pura de `Reposar 5` y `Reposar 30`.

Añadir pruebas para el escenario descrito, con temporizador en marcha, en pausa y con una segunda sincronización sobre el paso que habría heredado la cuenta.

---

### R367 — Alta — Sin ningún vecino reconocible, una lista parcial de un solo paso puede apropiarse de la cuenta

**Impide aprobar. Introducido en el rango completo y presente desde `ab38c04`.**

Archivos afectados

- `ui/CookingScreen.kt:257-269,284-287`
- `ui/CookingStepsTest.kt:265-277`
- `ui/BackAndRotationTest.kt:351-368`

La búsqueda por vecinos acepta una coincidencia incluso cuando no ha encontrado ningún vecino de la lista anterior.

```kotlin
val from = ... ?: -1
val to = ... ?: after.size
return (from + 1 until to).singleOrNull()?.takeIf { ... }
```

Cuando la lista recibida contiene un único paso nuevo, el intervalo contiene exactamente ese elemento. La ausencia de referencias anteriores acaba interpretándose como una corrección identificable.

#### Escenario concreto

Se está cocinando el segundo paso.

| Posición | Lista inicial |
|---|---|
| 1 | Pelar |
| 2 | Batir · 5 min, en marcha, quedan `04:50` |

Se reciben sucesivamente estas listas. Las letras representan identificadores nuevos.

| Emisión | Pasos recibidos | Resultado de `CookingSteps` |
|---|---|---|
| Inicial | Pelar, Batir 5 | Batir en marcha, `04:50` |
| Primera | X · Lavar 5 | **Lavar en marcha, `04:50`** |
| Segunda | X · Lavar 5, Y · Pelar, Z · Batir 5 | **Lavar sigue en marcha** |

En la primera emisión no coincide ningún identificador, ningún texto ni ningún vecino.

- `from = -1`.
- `to = 1`.
- El intervalo contiene únicamente el índice 0.
- «Lavar» no estaba antes.
- Coinciden los cinco minutos.

La línea 266 conserva la cuenta.

En la segunda emisión, X ya figura entre los identificadores conocidos. La línea 275 consolida la asociación equivocada aunque vuelva a estar disponible «Batir».

**Si se recibe directamente la lista completa, el mismo algoritmo sigue correctamente a «Batir» en el índice 2.**

La diferencia depende de las emisiones intermedias.

#### Alcanzabilidad

He comprobado las dependencias directas de la sincronización.

- `SyncService.java:163-165,217-260` pagina los pasos según su fecha de actualización.
- `Repositories.kt:893-919,940-945,975-981` aplica cada página en una transacción independiente.
- `Daos.kt:101-107` observa las filas activas de la receta, ordenadas por posición.
- `RecetasViewModel.kt:844-847` entrega ese flujo a la pantalla.

No existe en `CookingSteps` una indicación de que la lista recibida sea definitiva.

No he reproducido una distribución concreta de páginas contra el servidor. Sí he comprobado que esas emisiones producen la transferencia y que la arquitectura permite observar estados intermedios.

Hay, además, una vía que no necesita paginación. En Android se pueden eliminar todas las filas anteriores y añadir una nueva. El formulario permite añadir, eliminar y omitir instrucciones en blanco (`RecipeFormScreen.kt:246,290-291,315,329`). `Repositories.kt:353-387,698-715` asigna identificadores nuevos a las filas añadidas y marca las retiradas.

También se reproduce con esta secuencia de guardados independientes.

```text
[Pelar, Batir 5] → [] → [Lavar 5]
```

La lista vacía se ignora correctamente para R364, pero después «Lavar» recibe la cuenta de «Batir».

Por tanto, el límite de sustitución completa tampoco es exclusivo del escritorio.

#### Diferencia respecto al límite declarado

El paso original estaba en la segunda posición. El nuevo está en la primera, tiene otro texto y no conserva ninguno de los vecinos anteriores.

No se cumple siquiera la condición de un reemplazo en su mismo sitio.

La afirmación del encargo de que una actualización partida puede perder la cuenta, pero nunca trasladarla, queda contradicha por esta secuencia.

#### Propuesta mínima

No aceptar la identificación por vecinos cuando la lista anterior contenía varios pasos y no se ha reconocido ninguno de los vecinos que delimitaban al actual.

Por ejemplo, incorporar una condición equivalente a esta antes de aceptar el intervalo.

```kotlin
if (before.size > 1 && from == -1 && to == after.size) return null
```

La propuesta evita el caso demostrado y conserva la corrección de texto de una receta de un único paso, cuyo límite de identificación ya está declarado.

Añadir pruebas para las dos emisiones parciales, para el guardado con lista vacía intermedia y para la entrega directa de la lista completa. Comprobar expresamente que «Lavar» no recibe la cuenta ni en marcha ni en pausa.

---

### R368 — Media — Una pulsación durante una sincronización puede reiniciar el temporizador del mismo paso

**Aplazable. Riesgo introducido por la separación entre el estado de `CookingSteps` y los valores capturados por la composición.**

Archivo afectado

- `ui/CookingScreen.kt:129-135,145-152,176-178,252-255`

Los gestos ya calculan el desplazamiento mediante `cooking.index`. Sin embargo, `go()` sigue validando el destino contra `index` y `steps` obtenidos durante la composición anterior, y los botones también calculan su destino con esos valores.

`CookingSteps.go()` sustituye incondicionalmente el temporizador, incluso si el destino coincide con el índice actual del objeto.

#### Escenario concreto

1. La pantalla muestra `[Batir 5, Hornear 8]`. Se está batiendo y quedan `04:50`.
2. El flujo entrega `[Hornear 8, Batir 5]`. `CookingSteps.update()` mueve correctamente el índice a 1 y conserva la cuenta.
3. Antes de que la recomposición sustituya el controlador anterior, llega una pulsación de «Siguiente».
4. El controlador anterior calcula `go(1)` y lo admite porque su copia de `index` todavía vale 0.
5. `CookingSteps.go(1)` vuelve a seleccionar «Batir» y crea un temporizador parado de `05:00`.

La pérdida de la cuenta se deduce de los valores de ambas funciones. La existencia de esa ventana temporal es relevante porque la actualización del objeto y la sustitución de los controladores de la interfaz son operaciones distintas.

**No he reproducido la intercalación de eventos en Compose.** Por esa razón la clasifico como reserva y no la utilizo para impedir la aprobación.

#### Propuesta mínima

Centralizar en `CookingSteps.go()` la validación del índice vigente y evitar que seleccionar el mismo índice sustituya el temporizador.

```kotlin
if (to == index || to !in 0..list.size || list.isEmpty()) return
```

Conviene que los botones también calculen los desplazamientos sobre el estado vigente y que el sonido y la vibración solo se emitan cuando realmente se cambie de paso.

Una prueba unitaria de `update()` seguida de `go(cooking.index)` puede proteger la conservación de la cuenta independientemente de la planificación de Compose.

## 2. Dictamen de los hallazgos de la ronda 1

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R362 · Identificación con textos repetidos | **Cerrado el escenario original** | Cuando existe algún identificador compartido, se sigue al paso por su identificador y se evita transmitir la marcha si desaparece. R366 afecta a otra secuencia con identificadores renovados. |
| R363 · Deslizamientos consecutivos | **Cerrado** | El detector utiliza el desplazamiento relativo y consulta `cooking.index`. La prueba recorre los pasos en ambos sentidos, reordena y combina botón y gesto. |
| R364 · Lista vacía transitoria | **Cerrado** | `update()` regresa antes de sustituir la lista. El temporizador continúa siendo la clave del efecto que descuenta segundos. |
| R365 · Receta terminada | **Cerrado** | La condición de terminada se conserva al menguar y crecer la lista. Retirar el último paso activo deja visible el anterior, parado. |
| H291 · Gestos | **Cerrado** | Mismo defecto y corrección que R363. |
| H292 · Precisión documental | **Cerrado en su alcance original** | `CONTINUAR.md:7607` distingue lo probado en emulador de lo corregido posteriormente. |

La consecuencia aceptada de R364, mantener los pasos anteriores cuando se eliminan todos, está implementada.

También he comprobado que `RecipeBookScreen.kt:90-97` mantiene `selectedRecipe` y `cookingMode` vinculados a la familia activa, y que `RecetasApp.kt:148-169` abandona la pantalla principal al cerrar sesión.

No he encontrado una regresión demostrable de aislamiento familiar causada por esa conservación.

## 3. Evaluación de las pruebas nuevas

### Cobertura del temporizador

| Comportamiento | Evaluación |
|---|---|
| Reordenar instrucciones distintas | Cubierto |
| Insertar delante del paso actual | Cubierto |
| Seguir un identificador conservado aunque cambie la posición | Cubierto |
| Eliminar el paso activo entre identificadores conservados | Cubierto |
| Identificadores nuevos mezclados con anteriores | Cubierto en los escenarios incluidos |
| Reordenar instrucciones repetidas con distintas duraciones | Cubierto |
| Temporizador en pausa durante una reordenación | Cubierto |
| Dos pasos completamente idénticos conservando su orden relativo | Cubierto según el criterio declarado |
| Corrección de texto seguida de cambio de minutos | Cubierto |
| Retirar y recuperar el temporizador | Cubierto |
| Diez segundos transcurridos y conservación de la referencia | Cubierto |
| Gestos consecutivos, reordenación y botón | Cubierto |
| Lista vacía durante setenta segundos | Cubierto en pantalla |
| Receta terminada que disminuye y vuelve a crecer | Cubierto |
| Retirar el último paso activo | Cubierto |
| Dos instrucciones repetidas cuyas duraciones cambian simultáneamente | **Falta cobertura, R366** |
| Lista parcial no vacía sin vecinos reconocibles | **Falta cobertura, R367** |
| Sustituir todas las filas desde Android | **Falta cobertura, R367** |
| Seleccionar nuevamente el índice vigente tras una actualización | **Falta cobertura, R368** |

Las dos fábricas de identificadores han quedado corregidas. `CookingStepsTest.kt:18-26` permite distinguir entre identificadores conservados y renovados. `BackAndRotationTest.kt:555-557` genera identificadores distintos para cada entidad creada.

La prueba de los setenta segundos comprueba que se alcanza el intervalo de tres minutos restantes y que continúa apareciendo «Pausa». Es una comprobación válida de que el reloj sigue avanzando durante la ausencia de pasos. No mide la precisión exacta al segundo.

La prueba de gestos de `BackAndRotationTest.kt:370-391` demuestra el recorrido solicitado. Las teclas físicas de volumen comparten la función corregida, aunque esa prueba no inyecta eventos de volumen.

### Mutaciones

He contrastado los dieciséis cambios deliberados de cocina de `mutaciones/errores.mjs` con `mutaciones/resultados.txt`.

Destaco las siguientes comprobaciones.

| Mutación | Comportamiento detectado |
|---|---|
| `c3` | Atribuir a un paso nuevo la identidad de otro eliminado entre identificadores conocidos |
| `c5` | Ignorar el identificador |
| `c6` | Elegir arbitrariamente entre pasos idénticos |
| `c8` | Reabrir una receta terminada |
| `c11` | Arrancar el temporizador de otra instrucción repetida |
| `c13` | Elegir incorrectamente un vecino repetido |
| `c14` | Dar por terminada una receta al retirar el último paso activo |
| `c15` | Utilizar el índice antiguo en los gestos |
| `c16` | Detener la cuenta durante la lista vacía |

Los resultados aportados muestran fallos de pruebas coherentes con esas mutaciones.

Especialmente `c15` y `c16` respaldan las correcciones de R363 y R364. No he ejecutado personalmente la suite contra `ab38c04`, por lo que no certifico esa ejecución retrospectiva.

Las 61 mutaciones detectadas constituyen evidencia favorable sobre los comportamientos elegidos. Ninguna de las dieciséis de cocina reproduce R366 o R367.

## 4. Dictamen del rango completo

He revisado los cambios de producto comprendidos entre `6a3c020` y `fbc87cd`, incluida la tarea sustituida.

### Navegación y formularios

- La jerarquía de «Atrás» contempla búsqueda, pestañas, conversaciones, chats, detalles y formularios.
- El borrador del chat se protege también desde la flecha de navegación.
- La llegada de la confirmación de envío mientras está abierta la pregunta de salida cuenta con pruebas tanto para el borrador enviado como para el modificado posteriormente.
- El formulario de receta intercepta «Atrás» durante el guardado y deshabilita «Cancelar».
- La comparación de los valores iniciales incluye ingredientes y pasos con su orden.

No he identificado otro impedimento para aprobar en estos cambios.

### Giro, cabeceras y barras del sistema

- El manifiesto declara los nueve cambios de configuración comprobados por la prueba.
- `RecipeDetailScreen.kt` actualiza el cálculo dependiente de la densidad.
- Las barras del sistema vuelven a aplicar el estado correspondiente al tema.
- `HeaderAndList` mantiene la estructura de composición al variar la altura.
- La prueba de inercia de `FamilyChangeScreenTest.kt` contempla el lanzamiento con la cabecera parcialmente visible.

La prueba del manifiesto verifica las opciones declaradas. Por sí sola no acredita todos los comportamientos de una rotación física, del cambio de configuración del fabricante o de una recreación del proceso.

Mantengo como reserva previa a la publicación la comprobación de la inercia en emulador y dispositivo real.

### Avisos de cambios descartados

El cambio a `LazyColumn` conserva el filtrado por familia y el lote de avisos mostrado. Las pruebas comprueban el recuento, el acceso al último aviso entre mil elementos y la presentación con poca altura y letra grande.

No he encontrado una regresión nueva en este apartado.

### Seguridad y aislamiento

Revisión OWASP acotada a las superficies modificadas.

- [x] Identificación de entradas y límites de confianza afectados.
- [x] Consulta de las referencias aplicables.
- [x] Revisión de navegación, chat, configuración y datos familiares.
- [x] Contraste de posibles problemas con los controles existentes.
- [x] Clasificación y comunicación de los hallazgos.

No he encontrado un hallazgo nuevo de seguridad demostrable en el diff revisado. Las modificaciones no cambian el servidor, los contratos de API, las migraciones ni los mecanismos de autenticación.

`owasp-compliance-checker` no está disponible en esta sesión. No emito una certificación de cumplimiento OWASP.

### Documentación

La corrección de H292 es adecuada.

Queda por ajustar, junto con R366 y R367, el alcance real de la garantía del temporizador en `CONTINUAR.md:7603` y `HANDOFF.md:16-18`. La sustitución de todas las filas también puede producirse desde Android y una lista parcial puede transmitir la cuenta.

## 5. Problemas anteriores y reservas aplazables

No los contabilizo como regresiones nuevas de esta tarea.

| Problema | Tratamiento |
|---|---|
| H288 · Pérdida de formularios al cambiar de pestaña o abrir la búsqueda | Sprint 3.2 |
| R336 · Edición de mensajes enviados | Sprint 3.2 |
| Destrucción del proceso en segundo plano | Limitación anterior |
| Recreación por cambio de idioma o tamaño de letra | Limitación declarada |
| Sustitución indistinguible de una corrección en el mismo hueco y con la misma duración | Límite inherente cuando faltan identificadores estables |
| Orden relativo entre instrucciones completamente idénticas | Criterio declarado |
| Inercia de las cabeceras | Comprobación pendiente antes de publicar |
| R368 · Intercalación entre sincronización y pulsación | Reserva aplazable |

R366 y R367 son distintos de estos límites. Ambos admiten una protección conservadora localizada en Android.

## 6. Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Commit y base solicitados | Coinciden con el registro y la evidencia |
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia versionada | Coincide |
| `diff-tarea.patch` frente a Git sobre los `owned_paths` | Coincidente, 2.237 líneas normalizadas |
| `diff-correccion.patch` frente a Git sobre los `owned_paths` | Coincidente, 343 líneas normalizadas |
| Android del árbol de trabajo e índice frente al commit solicitado | Sin diferencias |
| `git diff --check` del rango Android completo | Salida 0 |
| `git diff --check` de la corrección Android | Salida 0 |
| Validación estructural del registro | Correcta, 37 tareas |
| Consulta de las tres colas | Ejecutada |
| Recuento independiente de `tests.txt` | 53 clases, 694 pruebas, 0 omitidas, 0 fallos y 0 errores declarados |
| Recuento de mutaciones | 61 identificadores distintos con detección registrada |
| Simulación independiente en memoria de las decisiones del temporizador | Confirma R366 y R367 |
| Simulación de la validación con un controlador anterior | Confirma la pérdida condicional de R368 |
| Revisión estática OWASP del cambio | Sin nuevos hallazgos demostrables |

El commit de coordinación posterior `7c6ba0a0` modifica únicamente el registro, el relevo y la evidencia. El código Android coincide con el commit solicitado.

La simulación independiente reproduce las condiciones de decisión de `CookingSteps`. No constituye una ejecución del código Kotlin ni de Compose.

El escaneo suministrado declara cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún bloqueante registrado.

### Validación no ejecutada o no completada

- Gradle, Maven, compilación y ejecución directa de las pruebas Android, por la restricción expresa de solo lectura.
- Reejecución de las mutaciones, Semgrep y TruffleHog.
- Robolectric, emulador, teléfono real, TalkBack y compilación release.
- Reproducción del corte de paginación contra un servidor real.
- Reproducción de la intercalación temporal de R368 en Compose.
- Inspección visual propia de las hojas de capturas de la tarea anterior.
- `--authorship` se intentó y terminó con `EPERM` al solicitar un directorio temporal `recetas-merge-tree-*`. La validación estructural sí terminó correctamente.
- `owasp-compliance-checker`, no disponible.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Decisión de revisión

| Hallazgo | Severidad | Decisión |
|---|---|---|
| R366 | Alta | Corregir antes de aprobar |
| R367 | Alta | Corregir antes de aprobar |
| R368 | Media | Aplazable |

**Revisión pendiente:** Google Antigravity, ronda 2, diseño, riesgo y coherencia documental, según el registro consultado.

Para la tercera ronda recomiendo mantener las pruebas actuales y añadir las dos secuencias bloqueantes, incluyendo sus variantes en pausa y con sincronizaciones consecutivas.

**No recomiendo integrar `fbc87cd` mientras permanezcan R366 y R367.** La corrección puede limitarse a `CookingSteps` y sus pruebas, sin migración ni cambio de contrato.
