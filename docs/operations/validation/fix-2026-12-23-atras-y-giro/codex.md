Commit: 6970fdbb9c2de55882bd725f812427ffc68da06d
Evidencia-SHA256: 90a855c2c418f7f656efa272401cdf1f97f5389ea69dc53efd9314d421fc3ecf
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-atras-y-giro`. Ronda 2 de 3.

**Impide aprobar R357.** La corrección del temporizador todavía permite transmitir la marcha a otro paso y detener una cuenta atrás legítima. R358 y R359 son aplazables.

## 1. Hallazgos

### R357 — Alta — El temporizador compara una instrucción desactualizada

**Introducido por la corrección de esta ronda. Impide aprobar. R351 permanece parcialmente abierto.**

Archivos afectados

- `ui/CookingScreen.kt:134-143,165-174,247-250`
- `ui/BackAndRotationTest.kt:329-361,381-403`

He comprobado que `RecipeContentService.java:88-103,195-209` crea entidades nuevas al reemplazar los pasos. Retiro la propuesta de utilizar exclusivamente `step.id` de la primera ronda.

El problema está en que la instrucción se guarda al construir `StepTimer`, pero la construcción depende únicamente de estas claves.

```kotlin
val timer = remember(index, step?.timerMinutes) {
```

Cuando cambia únicamente la instrucción, se conserva el objeto anterior, incluida su instrucción original e inmutable. La siguiente modificación de minutos compara contra ese texto antiguo.

**Escenario A. El temporizador se para solo.**

| Operación | Paso visible | Instrucción guardada | Marcha |
|---|---|---|---|
| Abrir receta | Batir, 5 min | Batir | Parado |
| Corregir únicamente el texto | Batir bien, 5 min | Batir | Parado |
| Pulsar «Empezar» | Batir bien, 5 min | Batir | En marcha |
| Cambiar únicamente los minutos | Batir bien, 8 min | Batir bien | **Parado** |

La última edición solo modifica los minutos del paso que el usuario acaba de iniciar. El temporizador debería continuar.

**Escenario B. Otro paso recibe una marcha que no le corresponde.**

1. Se muestra «Batir», cinco minutos, con el temporizador parado.
2. Una sincronización sustituye la instrucción por «Hornear», también cinco minutos.
3. El usuario inicia expresamente «Hornear».
4. Otra sincronización coloca «Batir», ocho minutos, en esa posición.
5. La comparación encuentra «Batir» en el temporizador antiguo. El nuevo temporizador comienza a contar automáticamente, aunque el usuario había iniciado «Hornear».

Este segundo escenario reproduce la clase de regresión que R351 pretendía eliminar.

No coincide con el límite declarado de corregir simultáneamente texto y minutos. Aquí hay dos actualizaciones independientes y una intervención del usuario entre ellas.

**Por qué las pruebas actuales no lo detectan**

- La prueba de las líneas 331-344 modifica la instrucción manteniendo los minutos, pero termina antes de la siguiente edición.
- La prueba de las líneas 348-361 cambia los minutos sin una modificación previa del texto.
- Las pruebas de las líneas 381-403 cubren correctamente la sustitución directa con distinta duración y la retirada del temporizador.
- Ninguna combina las dos transiciones que provocan el defecto.

He contrastado ambas secuencias mediante inspección del código y una simulación independiente de sus condiciones de conservación y reconstrucción del estado. No he ejecutado Compose.

**Propuesta mínima.** Conservar en el temporizador la instrucción vigente después de cada composición confirmada, incluso cuando se mantienen el índice y los minutos. Puede hacerse actualizando esa referencia mediante `SideEffect`, manteniendo el comportamiento actual de la cuenta atrás cuando solo cambia el texto.

Añadir dos pruebas independientes que reproduzcan los escenarios A y B, dejando que se procese cada actualización antes de emitir la siguiente.

No bastaría con añadir la instrucción a las claves de `remember` sin contemplar la conservación de la cuenta atrás. Eso rompería el comportamiento que ya exige la prueba de las líneas 331-344.

Queda además una limitación de la identificación por texto. Dos pasos distintos con instrucciones literalmente idénticas resultan indistinguibles para esta heurística. No la contabilizo como otro bloqueante independiente, pero conviene documentarla.

### R358 — Media — La confirmación de salida puede permanecer abierta después de enviarse el mensaje

**Introducido por la nueva confirmación del chat. Aplazable.**

Archivos afectados

- `ui/ChatSheet.kt:186-188,196-200,257-265`
- `ui/SharedComposables.kt:153-168`
- `ui/RecetasViewModel.kt:1677-1683,1865-1871`
- `ui/ChatSheetScreenTest.kt:45-54,98-112`

Escenario concreto en cualquiera de los dos chats.

1. Se escribe un mensaje y se pulsa «Enviar».
2. Mientras se espera la respuesta, se pulsa «Atrás» o la flecha.
3. Se muestra «¿Salir sin enviar?».
4. El servidor confirma el envío. El callback vacía `draft`.
5. El diálogo continúa afirmando que se perderán cambios, aunque el mensaje ya se ha enviado y el borrador está vacío.

`LeaveFormOnBack` decide abrir el diálogo mediante `asking = true`, pero posteriormente solo consulta `asking`. No vuelve a comprobar si sigue existiendo algo que perder.

La confirmación también puede inducir a pensar que «Salir sin enviar» cancela una petición ya iniciada. El envío pertenece a `viewModelScope` y cerrar el chat no supone esa cancelación.

No he encontrado pérdida del mensaje ya confirmado, bloqueo permanente de la navegación ni paso de información a otra familia por esta causa.

**Propuesta mínima.** Retirar la confirmación pendiente cuando el borrador vuelva a estar vacío tras el envío, sin borrar un mensaje nuevo escrito mientras llegaba la respuesta. Evitar presentar la salida como una cancelación garantizada del envío en curso.

`ChatSheetScreenTest` ya dispone de un callback diferido, `answer`, adecuado para probar esta secuencia. Añadir también el caso de respuesta satisfactoria con un segundo borrador diferente.

La edición de mensajes enviados sigue perteneciendo a R336 y queda fuera de este hallazgo.

### R359 — Baja — Las pruebas de desplazamiento no acreditan toda la prioridad del gesto ni la conservación de la posición

**Limitación de las pruebas nuevas. Aplazable.**

Archivos afectados

- `ui/FamilyChangeScreenTest.kt:499-538,558-576`
- `ui/SharedComposables.kt:132-147`

La prueba de ida y vuelta mejora sustancialmente la cobertura. La mutación `f4` confirma que detecta la eliminación completa del desplazamiento prioritario.

Sin embargo, la aserción posterior al primer arrastre es:

```kotlin
compose.onNodeWithText(item).assertIsDisplayed()
```

Que la primera fila siga visible no demuestra que su desplazamiento interno permanezca exactamente en cero. Una implementación que consumiera parcialmente el gesto en la lista podría satisfacer esa comprobación.

Además:

- Los arrastres de vuelta comprueban que reaparece la cabecera, pero no verifican cuántas veces se solicitó actualizar.
- No se comprueba la transferencia de inercia mediante un lanzamiento rápido.
- Compra participa en la prueba de acceso con letra grande, pero no en la prueba de ida y vuelta desde una fila.
- La prueba del umbral utiliza `remember { created++ }` como contenido de la lista. Demuestra que permanece el punto de composición, pero no conserva ni comprueba una posición real de `LazyColumn`.
- La prueba anterior de conservación del texto y foco de una nota ha sido sustituida por la de Compra. Ahora el formulario de nota ya no está dentro de `HeaderAndList`, lo que reduce el riesgo correspondiente.

**Propuesta mínima.** Añadir una prueba específica del componente con `LazyListState` observable, una lista suficientemente larga y un contador de actualizaciones. Comprobar el índice y desplazamiento de la lista durante el primer arrastre, la recuperación de la cabecera antes de actualizar y la conservación de una posición desplazada al pasar de 600 a 200 dp y volver.

Mantendría las pruebas actuales. No he demostrado una regresión funcional de inercia o actualización que exija bloquear esta ronda.

## 2. Estado de los hallazgos de la ronda 1

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R351 — Temporizador | **Parcialmente abierto** | Corregidos los escenarios directos. R357 demuestra una secuencia adicional que transmite incorrectamente la marcha. |
| R352 — Borrador del chat | **Cerrado** | Ambos chats protegen el borrador y la flecha utiliza el mismo recorrido. R358 es una consecuencia nueva y separable. |
| R353 — Barras del sistema | **Cerrado** | Ambos efectos reaccionan al modo efectivo y se separa la gestión de los bordes de la restauración del color. |
| R354 — Densidad | **Cerrado** | `remember(density)` invalida el cálculo del umbral. La prueba modifica la densidad y comprueba el resultado visible. |
| R355 — Recuperación de la cabecera | **Cerrado** | `PullToRefreshBox` queda fuera del conjunto desplazable. La prueba ejercita la recuperación desde la lista. |
| R356 — Alcance de las pruebas de giro | **Cerrado con reserva** | Nombre corregido y cobertura de texto, foco, visibilidad y continuidad de composición en Compra. Persisten los límites de R359. |

## 3. Comprobaciones adicionales del alcance

### Chat, navegación y aislamiento familiar

- `RecetasApp.kt:410-414` conserva la familia activa como clave de apertura de ambos chats. El cambio de familia desmonta la conversación y su confirmación.
- `ConversationsScreen.kt:62-75` devuelve el control antes de componer el manejador de la lista cuando existe una conversación privada abierta.
- `ChatSheet.kt:187` registra la protección del borrador antes del contenido del chat.
- Los diálogos de edición, eliminación y visualización mantienen sus propios recorridos de cierre.
- El borrador vacío o compuesto exclusivamente por espacios permite salir sin confirmación.
- Tras un envío confirmado y sin confirmación de salida previamente abierta, el borrador vacío permite salir normalmente.

No he identificado un nuevo recorrido de acceso entre familias ni un chat del que resulte imposible salir. La interacción efectiva entre selección de texto, teclado, diálogos y gesto predictivo de Android no está acreditada por las pruebas suministradas.

### Barras del sistema y configuración

`SystemBarsTest.kt:62-92` constituye una prueba útil. Utiliza `RecetasTheme`, mantiene una personalización de navegación activa, efectúa tres cambios de modo y comprueba la restauración de la barra superior al abandonar el contenido superpuesto.

Las mutaciones `g1`, `g2` y `g3` detectan la retirada de las correspondientes correcciones.

No he encontrado una regresión adicional demostrable de color al cambiar entre claro y oscuro. La prueba no reproduce todas las transiciones reales entre cocina, detalle, navegación principal y chat, ni acredita el comportamiento de Android 15 o posterior.

### Cabeceras, listas y formularios

La estructura revisada es coherente con la corrección de H284 y H285.

- Familia integra `FamilyChats` y la búsqueda en la misma cabecera.
- El botón de nueva nota permanece fuera de la columna desplazable.
- Los chats desaparecen al abrir una nota o su formulario.
- Familia, Despensa y Compra sitúan la actualización por fuera del conjunto desplazable.
- El desplazamiento ascendente iniciado en la lista ofrece primero el movimiento a la cabecera.
- Los puntos de composición de cabecera y lista se mantienen al cruzar el umbral.

He inspeccionado las tres hojas de capturas. Las primeras filas son visibles después de apartar la cabecera también en Compra con letra al doble.

En `hoja-Grande.png`, el botón «+ Producto» tapa parcialmente el filtro «Queda poco» en la posición inicial. La cabecera puede desplazarse para despejarlo. No he acreditado que el filtro resulte inalcanzable ni que la superposición sea una regresión de esta ronda.

### Otras correcciones

| Corrección | Resultado |
|---|---|
| H286 | El título participa en el desplazamiento del diálogo. La prueba comprueba la altura visible de un aviso a 568 × 320 con escala 2. |
| H287 | «Cancelar» queda deshabilitado durante el guardado. Confirmada la asignación conjunta de ingredientes y pasos en `RecipeBookScreen.kt:171-172`. |
| H288 | La documentación recoge las limitaciones anteriores y la validación pendiente. La afirmación relativa al temporizador deberá ajustarse si R357 permanece sin resolver. |
| R350 | La prueba sigue distinguiendo los intentos de acceso de Bea y Ana. |

## 4. Problemas anteriores que no bloquean esta revisión

- Pérdida de formularios al cambiar de pestaña o sustituir el contenido por una búsqueda.
- Edición de mensajes enviados, correspondiente a R336.
- Pérdida del estado transitorio tras la destrucción del proceso.
- Recreación de la actividad por cambios de configuración que el manifiesto deja fuera, incluidos idioma y escala de letra.
- Limitaciones anteriores de los formularios y las sugerencias de Compra cuando su contenido supera el espacio disponible.

No los he contabilizado como regresiones introducidas por esta tarea.

## 5. Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Modelo recomendado, relevo, registro y contexto operativo | Consultados |
| Rango completo desde `6a3c020` | Revisado |
| Corrección desde `5bd17ac` | Revisada |
| `diff-tarea.patch` frente a Git en las rutas suministradas | Coincidente |
| `diff-correccion.patch` frente a Git en las rutas suministradas | Coincidente |
| Android del árbol de trabajo e índice frente al commit solicitado | Idénticos |
| SHA-256 de `evidencia.json` | Coincidente |
| SHA-256 de la evidencia versionada | Coincidente |
| `git diff --check` del rango Android | Sin errores |
| Recuento independiente de `tests.txt` | 52 clases, 667 pruebas, 0 omitidas, 0 fallos y 0 errores declarados |
| Resultados de mutaciones | 44 identificadores distintos con detección registrada |
| Inspección de capturas | Tres hojas revisadas |
| Simulación lógica independiente de las transiciones del temporizador | Confirma ambos escenarios de R357 |
| Validación estructural del registro | Correcta, 36 tareas |
| Consulta de las tres colas | Ejecutada |

El commit de coordinación posterior, `ce3fd1a`, modifica el registro, el relevo y la evidencia. No modifica Android respecto al commit revisado.

El escaneo suministrado declara cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún bloqueante registrado.

En la revisión acotada de aislamiento familiar no he identificado una vulnerabilidad nueva. No emito una certificación general de cumplimiento OWASP.

**Las 667 pruebas, las 44 mutaciones y los escaneos son evidencia aportada por el implementador. No son ejecuciones independientes de esta revisión.**

## 6. Validación no ejecutada

- Gradle, Maven, compilaciones y repetición de mutaciones, conforme al encargo.
- Emulador, teléfono físico, TalkBack y compilación release.
- Reproducción dinámica en Android de R357 y R358.
- Pruebas independientes de inercia, teclado real, selección de texto y navegación predictiva.
- Semgrep, TruffleHog y auditoría OWASP completa.
- `--authorship`, porque su comprobación histórica de fusiones crea un directorio temporal mediante `mkdtemp`.
- `--gate`, al no corresponder a una tarea aprobada.

Sin modificaciones de archivos, commits ni subagentes.

## 7. Condiciones para la tercera ronda

1. **Resolver R357**, manteniendo la instrucción utilizada para decidir la continuidad de la marcha sincronizada con la última instrucción mostrada.
2. Incorporar las dos pruebas de regresión con actualizaciones consecutivas descritas en R357.
3. Mantener verdes las pruebas actuales de edición de minutos, sincronización, sustitución y retirada del temporizador.
4. Regenerar la evidencia sobre el commit corregido.

R358 y R359 pueden quedar registrados para una tarea posterior. Recomiendo aprovechar la corrección para cubrir R358 mediante el callback diferido que ya existe en las pruebas.

**Revisión independiente pendiente según el registro consultado:** Google Antigravity, ronda 2, diseño y riesgo.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

**No recomiendo aprobar esta ronda hasta resolver R357.**
