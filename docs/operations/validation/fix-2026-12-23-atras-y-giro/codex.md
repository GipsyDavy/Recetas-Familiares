Commit: 5a4ec670ab3b3332937fdc7a2b95aedf9445ee42
Evidencia-SHA256: 4644f7f6bc6803eb61d249956dfb213835d6b8bd108347d2b74d22701baf4f8d
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-atras-y-giro`. Ronda 3 de 3.

**Impide aprobar R360.** Los dos escenarios concretos de R357 están corregidos, pero existe otra secuencia que transmite la marcha a un paso distinto. R361 es aplazable.

## 1. Hallazgos

### R360 — Alta — Un paso reordenado puede recibir una cuenta atrás nueva sin haber sido iniciado

**Regresión introducida por la corrección de esta ronda. Impide aprobar.**

Archivos afectados

- `ui/CookingScreen.kt:135-146,168-177`
- `ui/BackAndRotationTest.kt:329-361,381-437`
- `CONTINUAR.md:7603`

El nuevo `SideEffect` actualiza correctamente la instrucción del temporizador. Sin embargo, también puede atribuir a otra instrucción una marcha que se inició en el paso anterior.

**Escenario concreto**

Una receta tiene dos pasos distintos, ambos de cinco minutos. Otra persona los reordena y posteriormente modifica la duración del primero.

| Operación | Paso 1 | Paso 2 | Temporizador visible |
|---|---|---|---|
| Abrir receta | Batir, 5 min | Hornear, 5 min | Parado |
| Iniciar «Batir» | Batir, 5 min | Hornear, 5 min | En marcha |
| Sincronizar la reordenación | Hornear, 5 min | Batir, 5 min | Conserva la marcha anterior |
| Sincronizar el cambio de duración | Hornear, 8 min | Batir, 5 min | **Empieza una cuenta nueva de ocho minutos** |

El usuario nunca ha iniciado «Hornear».

La secuencia se explica por tres operaciones.

1. En `CookingScreen.kt:138`, la reordenación mantiene el índice y la duración. `remember` conserva el mismo temporizador.
2. En `CookingScreen.kt:146`, `SideEffect` sustituye la instrucción «Batir» por «Hornear», conservando `running = true`.
3. En `CookingScreen.kt:140-141`, cambiar los minutos construye otro temporizador. La comparación encuentra «Hornear» en ambos objetos y transmite la marcha.

La reordenación es una operación disponible en `RecipeFormScreen.kt:118-121`. La consulta de `Daos.kt:101-107` devuelve los pasos ordenados por posición.

**Diferencia respecto al comportamiento anterior**

| Versión | Tras reordenar | Tras cambiar a ocho minutos |
|---|---|---|
| Base `6a3c020` | Conserva la marcha | Parado |
| Ronda 2 `6970fdb` | Conserva la marcha | Parado |
| Ronda 3 `5a4ec67` | Conserva la marcha | **En marcha** |

La confusión inicial entre pasos de igual duración ya existía. La regresión de esta ronda consiste en que ahora también se inicia automáticamente una cuenta nueva de distinta duración después de esa confusión.

He contrastado las tres versiones mediante inspección del código y una simulación independiente de las condiciones de conservación y reconstrucción del temporizador. No he ejecutado Compose.

El escenario tampoco coincide con los límites documentados en `HANDOFF.md`. Las instrucciones son diferentes, permanecen presentes en la receta y las dos actualizaciones llegan por separado.

**Propuesta mínima**

Conservar información suficiente de la lista anterior para reconocer una reordenación inequívoca. Por ejemplo, cuando la instrucción anterior sigue existiendo en otra posición y la nueva ya existía en otro índice, invalidar la marcha heredada y presentar el temporizador del nuevo paso parado.

Mantener la conservación de la cuenta cuando únicamente se corrige el texto del mismo paso. No utilizar exclusivamente `step.id`, puesto que el servidor regenera los identificadores.

Añadir una prueba con dos pasos de igual duración e instrucciones distintas, iniciar el primero antes de reordenar, procesar cada actualización por separado y comprobar que el segundo espera en `08:00` con «Empezar».

Conviene comprobar también el estado inmediatamente después de la reordenación.

### R361 — Baja — La prueba de inercia no aísla la transferencia desde la cabecera

**Limitación de la prueba nueva. Aplazable.**

Archivo afectado

- `ui/FamilyChangeScreenTest.kt:552-575`

La prueba configura una cabecera de 100 dp y realiza primero un arrastre de 60 dp. Después ejecuta un desplazamiento rápido de 300 dp.

El segundo gesto tiene recorrido suficiente para retirar la cabecera y desplazar directamente la lista antes de levantar el dedo.

La aserción:

```kotlin
assertTrue("La lista no se ha movido", list.firstVisibleItemIndex > 5)
```

aporta evidencia de desplazamiento considerable tras el gesto rápido. Sin embargo, no aísla el escenario en el que el dedo se levanta mientras todavía queda cabecera visible y únicamente la inercia restante debe alcanzar la lista.

Una implementación que perdiera la velocidad al terminar el desplazamiento de la cabecera podría superar la prueba si el dedo ya hubiera alcanzado la lista durante el arrastre.

**Propuesta mínima.** Añadir un lanzamiento suficientemente rápido cuyo recorrido directo sea inferior a la altura restante de la cabecera. Comprobar, tras estabilizarse el movimiento, que la cabecera ha desaparecido y que la lista tiene una posición positiva.

No he demostrado una regresión funcional del desplazamiento. Esta reserva afecta al alcance de la evidencia.

## 2. Dictamen sobre los hallazgos anteriores

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R357 | **Cerrado en sus dos escenarios** | La instrucción se actualiza tras la composición y las dos pruebas separan las emisiones. R360 identifica otra secuencia distinta. |
| R358 | **Cerrado** | La pregunta desaparece al vaciarse el borrador, se limpia el estado pendiente y se conserva la confirmación cuando queda otro texto. |
| R359 | **Cerrado con reserva** | Se comprueban posición real, prioridad del desplazamiento, cambio de altura, actualizaciones y Compra. Persiste la limitación específica de R361. |
| H289 | **Cerrado en el ámbito revisado** | La redacción describe la salida sin prometer la cancelación del envío en curso. |
| R351 | **Persistencia parcial del riesgo** | R360 permite transmitir la marcha a otro paso después de una reordenación. |

## 3. Revisión de las correcciones y sus pruebas

### Temporizador

Las pruebas de `BackAndRotationTest.kt:389-421` reproducen correctamente las dos secuencias solicitadas en R357.

- Corregir el texto, iniciar y modificar los minutos mantiene la cuenta.
- Sustituir la instrucción, iniciar la nueva y recuperar la anterior con distinta duración deja el temporizador parado.
- La mutación `c5`, que elimina el `SideEffect`, provoca el fallo de ambas pruebas según los resultados aportados.

También continúan cubiertos el cambio directo de duración, la sustitución directa por otro paso con duración diferente y la retirada temporal del temporizador.

La diferencia en R360 es el momento de pulsar «Empezar». Se pulsa **antes de la sustitución**, mientras que `startsAfter()` lo hace después.

### Chat y formularios

En `SharedComposables.kt:161-178`, la confirmación vuelve a evaluar el contenido cuando está abierta.

- Si se confirma el envío y el borrador queda vacío, se retira el diálogo.
- `LaunchedEffect(nothingToLose)` limpia `asking`, evitando que reaparezca al escribir posteriormente.
- Si permanece otro borrador, la pregunta continúa disponible.
- La acción de permanecer en el chat conserva el texto.
- La confirmación de salida utiliza la misma protección desde la flecha y desde «Atrás».

Las pruebas de `ChatSheetScreenTest.kt:111-144` emplean una respuesta diferida y comprueban las dos situaciones relevantes. Las mutaciones `a10`, `a11` y `a12` respaldan su capacidad de detección.

He revisado también los consumidores de `LeaveFormOnBack` en recetas, notas y despensa. Se mantienen los textos predeterminados y la comparación con el contenido inicial. El guardado de recetas conserva su manejador específico.

**No he identificado otra regresión demostrable en la aparición, permanencia o reaparición de la confirmación de salida dentro del alcance solicitado.**

### Cabecera y listas

La prueba nueva de `FamilyChangeScreenTest.kt:552-590` mejora sustancialmente la evidencia de R359.

| Comportamiento | Evidencia |
|---|---|
| La lista permanece inmóvil durante el primer arrastre | Comprobación explícita de índice y desplazamiento `(0, 0)` |
| Desplazamiento rápido | Cabecera oculta e índice superior a cinco, con la reserva R361 |
| Conservación de posición | Comparación de índice y desplazamiento al pasar de 200 a 600 dp y volver |
| Recuperación de la cabecera | Comprobación de visibilidad y cero actualizaciones |
| Actualización posterior | Contador exactamente igual a uno |
| Compra | Incorporada al recorrido desde una fila, línea 547 |

La mutación `f6` aporta evidencia adicional de que la prueba detecta el movimiento simultáneo indebido de cabecera y lista.

## 4. Problemas anteriores y límites conocidos

No los contabilizo como regresiones nuevas.

- H288, pérdida de formularios al cambiar de pestaña o abrir la búsqueda.
- R336, edición de mensajes enviados.
- Pérdida del estado transitorio tras la destrucción del proceso.
- Confusión inicial entre pasos de igual duración que ocupan el mismo índice.
- Limitaciones documentadas de identificación mediante instrucciones idénticas o cambios simultáneos de texto y minutos.

R360 distingue expresamente la parte anterior del comportamiento nuevo.

## 5. Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Relevo, tabla de modelos, registro y contexto operativo | Consultados |
| Commit solicitado y base de la tarea | Coincidentes con el registro |
| `diff-tarea.patch` frente a Git | Coincidente, normalizando finales de línea |
| `diff-correccion.patch` frente a Git | Coincidente, normalizando finales de línea |
| Android del árbol de trabajo e índice frente al commit solicitado | Sin diferencias |
| SHA-256 de `evidencia.json` | Coincidente |
| SHA-256 de la evidencia versionada | Coincidente |
| `git diff --check` del rango Android completo y de la corrección | Salida 0 en ambos |
| Recuento independiente de `tests.txt` | 52 clases, 672 pruebas, 0 omitidas, 0 fallos y 0 errores declarados |
| Resultados de mutaciones | 49 identificadores distintos con detección registrada |
| Simulación lógica independiente del temporizador | Confirma la corrección de R357 y la regresión R360 |
| Validación estructural del registro | Correcta, 36 tareas |
| Consulta de las tres colas | Ejecutada |
| Validación completa `--authorship` | Incompleta por `EPERM` al intentar crear un directorio temporal |

El commit de coordinación posterior `bf3286df` modifica el registro, el relevo y la evidencia. No modifica Android respecto al commit revisado.

El escaneo suministrado declara cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún bloqueante registrado.

**Las 672 pruebas, las 49 mutaciones y los escaneos son evidencia aportada por el implementador. No son ejecuciones independientes de esta revisión.**

## 6. Validación no ejecutada

- Gradle, Maven, compilaciones y repetición de mutaciones, conforme al encargo.
- Reproducción dinámica de R360 en Compose.
- Emulador, teléfono físico, TalkBack y compilación release.
- Comprobación dinámica independiente de inercia y navegación predictiva.
- Repetición de los escaneos de seguridad.
- Certificación general OWASP, fuera del alcance funcional de esta revisión.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Decisión de cierre

**Impide aprobar:** R360, severidad Alta.

**Puede aplazarse:** R361, severidad Baja.

**Revisión pendiente:** Google Antigravity, ronda 3, ámbito de diseño y riesgo, según el registro consultado.

Esta es la tercera y última ronda de Codex. Conforme a la gobernanza, corresponde escalar la decisión sobre R360 a intervención humana. Recomiendo corregirlo mediante una tarea sucesora H.

La revisión no autoriza la integración en `main`.
