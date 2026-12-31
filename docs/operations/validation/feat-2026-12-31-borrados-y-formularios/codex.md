Commit: 23e58409dd9f686909f2dbeb9f4aa90eb4ea2f24
Evidencia-SHA256: a323b541948a4bc88f10a23d0b76e1869ab16eef5be1c70d7ddc7110ed72ea47
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-31-borrados-y-formularios` · Ronda 2 de 3.

**Impiden aprobar R379 y R380.** Ambos afectan a la conservación de una valoración mientras se espera al servidor. R381, R382 y R383 pueden resolverse posteriormente.

Los seis hallazgos de la ronda anterior quedan corregidos en sus escenarios originales. No he identificado una vulneración del aislamiento familiar introducida por el rango.

## 1. Hallazgos que impiden aprobar

### R379 — Alta · Una carga tardía puede sustituir la valoración que se está enviando

**Ubicación:** `RecipeScreens.kt:86-91,120-133`, `RecipeDetailScreen.kt:189,200-203,293-302`, `RecetasViewModel.kt:1266-1276,1280-1302`.

**Escenario concreto**

1. Abrir una receta que ya tiene una valoración propia.
2. La consulta de valoraciones tarda en responder. Entretanto, la colección está vacía y se ofrece «Añadir valoración».
3. Escribir un comentario nuevo, seleccionar estrellas y guardar.
4. Mientras aparece «Enviando…», llega la consulta inicial con la valoración anterior.
5. La creación falla porque ya existe una valoración de esa persona.

`selectedStars` y `commentText` se inicializan mediante `remember(myRating)`. Cuando llega la valoración anterior, cambia la clave y Compose sustituye ambos valores por los recibidos del servidor.

El formulario permanece abierto y muestra el error, pero ha perdido lo que intentaba guardar la persona.

El rechazo de la creación duplicada está contemplado en `RecipeRatingService.java:57-61`. He consultado ese código únicamente para confirmar el comportamiento del contrato existente.

**Origen:** la inicialización mediante `remember(myRating)` es anterior al rango. La nueva conservación del formulario durante el envío deja abierta esta vía para perder el borrador, incluso con todos los controles correctamente deshabilitados.

**Propuesta mínima:** inicializar el borrador al comenzar explícitamente la edición o el alta y mantenerlo independiente de las actualizaciones de `myRating` mientras el formulario esté abierto.

Añadir una prueba que retenga las dos respuestas, entregue primero la valoración anterior y después el error de guardado, y compruebe que permanecen las estrellas y el comentario introducidos.

### R380 — Alta · Desplazar una receta puede perder el formulario y el estado del envío

**Ubicación:** `RecipeDetailScreen.kt:215,293-304`, `RecipeScreens.kt:86-91,120-133`, `SharedComposables.kt:159-170`.

**Escenario concreto**

1. Abrir una receta suficientemente larga.
2. Desplazarse hasta las valoraciones, editar una y guardar con la respuesta retenida.
3. Volver hasta la cabecera de la receta, alejando el elemento de valoraciones lo suficiente para que la lista deje de componerlo.
4. Recibir un error del servidor.
5. Volver al final de la receta.

`RatingsSection` vive dentro de un elemento de `LazyColumn`. Tanto el borrador como `showForm` y `Sending` pertenecen a esa composición mediante `remember`.

Cuando el elemento sale de composición, la petición continúa en el `ViewModel`. Su respuesta modifica el estado de la instancia anterior. Al volver a componer el elemento se crean estados nuevos, sin el borrador, el error ni el bloqueo del envío anterior.

Esto también permite iniciar otro envío si se vuelve antes de que termine el primero.

**Origen:** la pérdida del borrador al abandonar el elemento de la lista era posible anteriormente. La pérdida del nuevo estado de envío y de su respuesta afecta directamente a la funcionalidad incorporada en esta tarea.

**Propuesta mínima:** mantener el estado de edición y el objeto `Sending` en `RecipeDetail`, fuera del elemento de la lista, asociados a la receta y al usuario. Pasarlos a `RatingsSection`.

La prueba debe utilizar el detalle real con una receta larga, desplazar la lista, comprobar el bloqueo mientras la respuesta esté pendiente y verificar la conservación del comentario después del error.

`DetailsAndDialogsTest.kt:586-598` monta `RatingsSection` directamente. Por eso su resultado favorable no cubre este recorrido.

## 2. Hallazgos aplazables

### R381 — Media · Dos recetas consecutivas pueden interferir en la restauración de las barras

**Ubicación:** `RecetasApp.kt:677-685,694-704`, `RecipeBookScreen.kt:102-115,140-175`, `RecipeDetailScreen.kt:141-167,212`.

**Escenario concreto**

1. Abrir la receta A y entrar en «Editar».
2. Abrir la búsqueda global.
3. Seleccionar una receta B diferente.
4. Esperar a que termine la transición y volver al recetario.

Al cerrar la búsqueda, A recupera `covered = false`. La selección de B se aplica mediante `LaunchedEffect`. `AnimatedContent` mantiene temporalmente los dos detalles durante la transición.

Cada detalle puede instalar su propio `BehindSystemBars` sobre la misma ventana. Al salir A, su `onDispose` restaura los márgenes y el color anteriores, aunque B siga abierta. B puede haber guardado como color anterior el transparente que instaló A.

En Android anterior a 15 también interviene la restauración de `setDecorFitsSystemWindows` y el consumo de los márgenes.

**Origen:** los efectos independientes de las barras ya existían. La conservación del detalle tapado y la apertura directa de otra receta introducen este recorrido.

**Propuesta mínima:** conceder el control de las barras exclusivamente al detalle seleccionado, excluyendo al detalle saliente de la animación.

Añadir una prueba A → búsqueda → B → recetario, comprobando los márgenes y colores al terminar cada transición.

Lo considero un riesgo de presentación deducido del ciclo de vida de los efectos. No he reproducido la manifestación visual en un dispositivo.

### R382 — Media · El fallo al guardar el nombre puede quedar completamente oculto

**Ubicación:** `ProfileScreen.kt:99-101,323-353`, `RecetasViewModel.kt:712-720`, `RecetasApp.kt:621-629,685-692`.

**Escenario concreto**

1. Modificar el nombre en Perfil y pulsar «Guardar».
2. Cambiar a Despensa antes de recibir respuesta.
3. Esperar a que termine la transición.
4. Recibir un error del servidor y volver a Perfil.

El fallo se comunica exclusivamente mediante `onError`, que actualiza el `Sending` de la pantalla anterior. La nueva instancia de Perfil desconoce el resultado.

Antes del rango, `updateDisplayName` emitía el error mediante `_userMessage`. Ahora puede desaparecer toda indicación de que la operación solicitada ha fallado.

**Origen:** la posibilidad de abandonar Perfil con una edición abierta es anterior y está declarada como residuo. La desaparición del aviso de error tras enviar es una regresión del rango.

**Propuesta mínima:** conservar el aviso global como alternativa cuando la instancia que inició el guardado ya haya salido de composición. Evitar duplicarlo cuando el formulario siga visible.

Puede aplazarse porque el nombre anterior permanece guardado y la operación se puede repetir.

### R383 — Baja · La afirmación de que todas las pruebas nuevas fallan sobre `dff8166` es demasiado amplia

**Ubicación:** `DetailsAndDialogsTest.kt:465-473`, `SharedComposables.kt:165-169`, `mutaciones/resultados.txt:98`.

La prueba `elMotivoDeAntesSeVaAlVolverAEnviar` comprueba que un nuevo envío limpia el error anterior.

En `dff8166`, `SharedComposables.kt:165-168` ya ejecutaba `problem = null` antes de llamar a `ask`. La modificación de esta ronda en ese método añade la protección contra el segundo envío.

Por inspección, esa prueba concreta ya satisfacía sus condiciones sobre el código anterior. Sí detecta la mutación que elimina `problem = null`, como indica el registro.

**Propuesta mínima:** distinguir las pruebas que reproducen las regresiones de la ronda 1 de la prueba adicional incorporada para detectar la mutación que escapaba.

No cuestiono el resultado acumulado de 98/98. No he ejecutado la prueba contra `dff8166`.

## 3. Dictamen de R373 a R378

| Hallazgo | Dictamen | Comprobación |
|---|---|---|
| R373 | **Cerrado** | Ambos chats llaman a `onEnd` antes del aviso de éxito o error. La prueba retiene el colector y ocupa el búfer. |
| R374 | **Cerrado** | La búsqueda tapa el contenido desde la consulta vacía. El escenario original ya no permite iniciar el formulario inferior. |
| R375 | **Cerrado en su escenario original** | Campos, selectores, estrellas, lápiz y acciones de valoración se deshabilitan. `Sending.send` rechaza el segundo envío. Quedan R379 y R380. |
| R376 | **Cerrado** | `DisposableEffect` invalida la instancia anterior de Perfil. La prueba espera a que termine la transición antes de volver. |
| R377 | **Cerrado** | El editor conserva el último texto guardado correctamente y permite guardar la secuencia A → B → A. |
| R378 | **Cerrado** | Cada raíz de `RecetasApp` proporciona su propio `Unfinished`. La prueba utiliza dos raíces simultáneas. |

La protección de R378 queda acreditada para el registro de formularios. La prueba no equivale a ejecutar dos actividades independientes en un dispositivo real.

## 4. Revisión específica de `Modifier.covered`

| Aspecto | Resultado |
|---|---|
| Composición y colocación | La medida se conserva y el bloque de colocación queda vacío. El contenido inferior permanece compuesto. |
| Semántica | `clearAndSetSemantics {}` elimina la exposición semántica inferior en el árbol utilizado por las pruebas. |
| Foco | El buscador solicita el foco al entrar. Existe una prueba de foco inicial. |
| Teclado | La entrada de texto está cubierta en Robolectric. Falta comprobar la interacción con un teclado real y la navegación mediante teclado físico. |
| `BackHandler` | Favorable en los recorridos comprobados de nota abierta y edición de nota abandonada. |
| Diálogos | Ocultar el diseño no constituye por sí solo una barrera para diálogos en otra ventana. No he identificado un nuevo recorrido ordinario que abra automáticamente un diálogo inferior con consecuencias destructivas. |
| Avisos | Los avisos generales y `DiscardedChanges` permanecen fuera del contenido tapado. Es coherente con su función global. |
| Efectos activos | Las consultas y los colectores continúan. La apertura tardía del chat queda protegida. Los efectos de las barras requieren la consideración de R381. |
| Cambio de familia | Las colecciones de búsqueda continúan filtradas mediante `collectOf`. Las selecciones de detalle conservan sus claves familiares. |
| Pérdida de permiso | Los cuatro estados afectados de Compra dependen de `canEdit`. La pérdida de permiso los invalida aunque el contenido permanezca compuesto. |
| Apertura de otro resultado | Los identificadores seleccionan el detalle solicitado. Falta cubrir expresamente la transición entre dos recetas de R381. |

### Alcance real de las pruebas de búsqueda

`DetailsAndDialogsTest.kt:356-415` acredita la conservación de la nota, la prioridad de Atrás y la recuperación de las barras al regresar a la receta anterior.

Hay tres límites concretos:

- `assertDoesNotExist()` comprueba el árbol semántico. No demuestra por separado que un toque físico sobre las coordenadas del control inferior resulte inocuo.
- La mutación de `errores.mjs:48` elimina conjuntamente la protección de colocación y la semántica. Que se detecte no demuestra cuál de las dos protecciones provocó el fallo.
- La prueba comprueba la consulta vacía y después introduce `"arr"`. No comprueba expresamente el estado intermedio de exactamente un carácter.

Como ampliación posterior, añadiría una mutación que conserve `clearAndSetSemantics` pero vuelva a colocar el contenido, acompañada de una prueba de toque por coordenadas. También probaría el cambio de familia y de permiso con la búsqueda efectivamente abierta.

Estos límites de cobertura no reabren por sí solos R374.

## 5. Dictamen del rango completo

| Ámbito | Resultado |
|---|---|
| Confirmación de los cinco borrados | Favorable. Se comprueba cancelación, ausencia de borrado previo y una única llamada al confirmar. |
| Cancelación tras deslizar | Favorable. Se captura el estado antes de lanzar su restablecimiento. |
| Apertura desde búsqueda y filtros | Favorable para el resultado seleccionado, con la reserva R381. |
| H288 | Favorable para los formularios independientes y la navegación protegida durante el guardado de recetas. |
| H150 y H152 | Favorable en desplazamiento, mensajes locales y estructura semántica. Pendiente TalkBack real. |
| R329 | Favorable. Se conserva la barra de Compra al consultar Menú y se distingue la lista mediante su identificador. |
| R336 | Favorable. Se conservan las modificaciones posteriores al envío y se permite reintentar. |
| R337 | Favorable. Se comprueba la vigencia de la instancia de Perfil y la presencia de búsqueda o apariencia. |
| R349 | Favorable para los cuatro estados de Compra, incluida la recuperación del permiso. |
| H295 | Favorable. Los mensajes de invitación evitan afirmar si existe la cuenta. |
| H299 | Favorable. Los cuatro diálogos tienen desplazamiento y existe una prueba de visibilidad del error con escala de letra 1,5. |
| R371 y R372 | Favorable. Se respeta la decisión sobre los pasos vacíos y el recuento de 1.870.176 combinaciones es coherente. |
| Formularios de valoración | **Pendiente R379 y R380.** |
| Guardado del nombre | Favorable mientras permanece la pantalla, con R382 aplazable. |

No he encontrado cambios de servidor, migraciones, contratos compartidos, dependencias, firma ni publicación. Los cambios funcionales del rango corresponden a Android.

En materia de seguridad, he revisado las transiciones afectadas de autorización, pertenencia familiar, tratamiento de errores y respuestas asíncronas. No he acreditado acceso cruzado entre familias ni exposición de credenciales introducidos por esta tarea.

## 6. Validación

### Ejecutada directamente

- Revisión estática del rango completo `e0291bdd9b3b0b02593c86b65c30682bd1779d4b..23e58409dd9f686909f2dbeb9f4aa90eb4ea2f24`.
- Comparación con `dff8166` y lectura de los informes de la ronda anterior.
- Comprobación de los 32 archivos del rango, incluidos 25 archivos Android.
- Comparación de ambos parches suministrados con los diffs de Git correspondientes a Android, `CONTINUAR.md` y `docs/roadmap.md`. Coinciden tras normalizar los finales de línea.
- Verificación de la huella SHA-256 de `evidencia.json` y del JSON versionado en `032e9b21`. Coinciden con la solicitada.
- Comprobación de la correspondencia entre `owned_paths` y las rutas funcionales y documentales revisadas.
- `git diff --check` del rango completo y de la corrección, ambos con salida 0.
- Consulta de las tres colas con Node 24.24.0.
- Recuento independiente de pruebas y correspondencia individual entre las 98 mutaciones declaradas y sus resultados.
- Comprobación de que `032e9b21` no modifica Android respecto al commit revisado.

### Evidencia aportada y contrastada

| Comprobación | Resultado registrado |
|---|---:|
| Clases de prueba Android distintas | 54 |
| Pruebas | 745 |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Mutaciones distintas declaradas | 98 |
| Mutaciones con fallo de prueba registrado | 98 |
| Semgrep | 0 hallazgos |
| TruffleHog verificados | 0 |
| TruffleHog no verificados | 3 |
| Bloqueantes del escaneo | 0 |

Los tres resultados no verificados de TruffleHog corresponden a URI de ejemplo en archivos ajenos al cambio funcional.

La evidencia oficial registra la ejecución de `testDebugUnitTest --rerun-tasks` con salida 0 sobre `23e58409`. El recuento de mutaciones es acumulado e incluye la repetición posterior a la incorporación de la prueba indicada en R383.

### No ejecutada

- Gradle, Maven, compilaciones, piloto oficial, mutaciones y escáneres. He revisado la evidencia aportada.
- `--authorship`, porque su implementación necesita crear un directorio temporal para comprobar las fusiones y el encargo exige solo lectura.
- `--gate`, integración, publicación y despliegue.
- Emulador, teléfono real, TalkBack, Android 15 o posterior y compilación release.
- Reproducción dinámica de R379–R382. Los hallazgos proceden del análisis del código y de sus transiciones de estado.
- `owasp-compliance-checker` no está disponible entre las skills instaladas. No declaro conformidad automática.

## 7. Cierre de ronda

**Revisiones pendientes:** corrección de R379 y R380 por el implementador, evidencia actualizada y tercera ronda de Codex. Google Antigravity continúa pendiente de su segunda ronda según el registro consultado.

Recomiendo limitar la corrección obligatoria al ciclo de vida del borrador y del envío de la valoración. R381–R383 pueden registrarse para una tarea posterior.

**No recomiendo integrar el commit revisado mientras permanezcan abiertos R379 y R380.**

No he modificado archivos, creado commits ni lanzado subagentes.
