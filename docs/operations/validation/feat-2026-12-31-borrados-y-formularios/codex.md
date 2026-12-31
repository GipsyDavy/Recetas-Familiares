Commit: 047776c64f2d946190b05ee56af2ed25bcc21a38
Evidencia-SHA256: b06812ce89be0d4f7f40ceae17b081953c0a94133ccf55865c62501c03873bef
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-31-borrados-y-formularios` · Ronda 3 de 3.

**Impide aprobar R384.** La confirmación de eliminación puede terminar borrando una valoración distinta de aquella sobre la que se abrió el diálogo.

R379 y R380 quedan corregidos. R381 y R383 quedan cerrados. R382 queda corregido en su escenario original, aunque persiste una variante descrita en R386.

No he identificado una vulneración del aislamiento entre familias introducida por el rango ni otro recorrido ordinario que deje indefinidamente en «Enviando…» un formulario que siga visible.

## 1. Hallazgo que impide aprobar

### R384 — Alta · La confirmación de borrado puede cambiar de valoración mientras está abierta

**Ubicación:** `RecipeScreens.kt:114-125,137-138`, `RecipeDetailScreen.kt:190,201-204,297-302`, `RecetasViewModel.kt:1270-1280,1310-1318`.

**Escenario concreto**

1. La persona consulta una receta cuya valoración propia tiene identificador `v1`.
2. Sale de la receta. Desde otro dispositivo de la misma cuenta elimina esa valoración y crea otra, `v2`.
3. Vuelve a abrir la misma receta en el primer dispositivo, con una conexión lenta.
4. Mientras llega la consulta actualizada, sigue apareciendo `v1`. Pulsa «Eliminar».
5. Con el diálogo de confirmación abierto, llega la respuesta que contiene `v2`.
6. Confirma la eliminación.

El estado del diálogo consiste únicamente en un booleano.

```kotlin
var confirming by remember { mutableStateOf(false) }
```

La acción de confirmación utiliza la valoración que exista en la composición actual.

```kotlin
onConfirm = {
    confirming = false
    form.close()
    onDelete(myRating.id)
}
```

Al sustituirse `v1` por `v2`, `confirming` permanece verdadero y la acción pasa a utilizar `v2`. El diálogo tampoco muestra las estrellas ni el comentario que permitirían advertir el cambio.

La secuencia es alcanzable por tres razones comprobadas en el código.

- `RecetasViewModel.kt:1272` únicamente vacía las valoraciones al cambiar de identificador de receta. Al reabrir la misma conserva las anteriores durante la consulta.
- `RecipeRatingService.java:57-65,81-83` permite crear otra valoración después de eliminar la anterior.
- `RecipeRatingEntity.java:62` asigna un identificador nuevo a cada creación.

He consultado estas dos clases del servidor exclusivamente para comprobar el contrato existente.

**Impacto:** eliminación de una valoración propia distinta de la seleccionada originalmente, sin una nueva confirmación. La comprobación de propiedad del servidor no evita este caso porque ambas pertenecen a la misma persona.

**Origen:** la conservación temporal de las valoraciones anteriores ya existía. La confirmación diferida mediante un booleano y la resolución posterior del identificador pertenecen a este rango. Antes de la tarea, la acción enviaba directamente el identificador seleccionado.

**Propuesta mínima:** vincular la confirmación al identificador de la valoración seleccionada y cancelar la pregunta si desaparece o cambia. Conviene incluir también `syncVersion`, disponible en `RecipeRatingDto`, para invalidar la confirmación si se recibe una edición de la misma valoración.

Añadir una prueba que abra la confirmación sobre `v1`, sustituya la colección por `v2` antes de confirmar y compruebe que ninguna eliminación de `v2` puede producirse sin una nueva acción explícita sobre ella.

`DetailsAndDialogsTest.kt:129-135,182-195` comprueba correctamente la confirmación ordinaria, pero utiliza una colección constante durante todo el recorrido.

**Confianza:** alta por inspección estática. No he reproducido la secuencia ejecutando Compose.

## 2. Hallazgos aplazables

### R385 — Media · Si falla el borrado de una valoración, se pierde el borrador abierto sin recibir explicación

**Ubicación:** `RecipeScreens.kt:91-103,119-125`, `RecetasViewModel.kt:1310-1318`, `DetailsAndDialogsTest.kt:746-753`.

**Escenario concreto**

1. Editar una valoración existente y escribir un comentario diferente.
2. Pulsar «Eliminar» y confirmar.
3. La solicitud de eliminación falla por pérdida de conexión.
4. Volver a pulsar «Editar».

La confirmación ejecuta `form.close()` antes de conocer el resultado. `deleteRating` únicamente trata el éxito. Si falla, la valoración anterior permanece y el formulario queda cerrado sin explicación.

Al volver a editar, `form.start(myRating)` sustituye el borrador por la valoración almacenada.

**Origen:** la ausencia de tratamiento del fallo de eliminación es anterior al rango. El cierre inmediato del formulario al confirmar se introduce en `047776c`. En `23e5840`, un fallo de eliminación que dejara intacta la colección tampoco cerraba automáticamente la edición.

La prueba nueva comprueba precisamente que se cierre el formulario, incluso con `onDelete = {}`. No acredita que se haya eliminado nada ni cubre el rechazo del servidor.

**Propuesta mínima:** comunicar el resultado del borrado mediante callbacks, impedir solicitudes simultáneas sobre esa valoración y cerrar la edición al recibir el éxito. Ante un fallo, mantener el borrador y explicar lo ocurrido.

Lo considero aplazable porque la persona ha confirmado expresamente una eliminación. El riesgo es menor que el de R384, donde puede cambiar el objeto eliminado.

### R386 — Media · El fallo del nombre todavía puede quedar oculto si Perfil sigue compuesto detrás de la búsqueda

**Ubicación:** `ProfileScreen.kt:99-102,324-349`, `RecetasApp.kt:669-692,739-751`, `SharedComposables.kt:164-173`.

**Escenario concreto**

1. Cambiar el nombre en Perfil y pulsar «Guardar».
2. Antes de recibir respuesta, abrir la búsqueda global.
3. Recibir el error mientras la búsqueda permanece abierta.
4. Elegir un resultado de Despensa sin regresar a Perfil.

`Modifier.covered` mantiene compuesto Perfil, por lo que todavía no se ha ejecutado `sendingName.leave(...)`.

Cuando llega el fallo, `Sending` guarda el problema localmente. El formulario que lo muestra permanece oculto. Posteriormente, al cambiar de apartado, `leave` registra el destinatario de errores futuros, pero el error ya recibido no se comunica.

También existe una ventana más breve durante la animación de salida de Perfil, antes de su eliminación de la composición.

**Origen:** combinación introducida por el rango entre la conservación del contenido tapado y la comunicación local de errores. Antes, el fallo del nombre se emitía mediante `_userMessage`.

**Propuesta mínima:** distinguir si el formulario está efectivamente visible cuando llega el fallo. Si está tapado o pertenece al apartado saliente, comunicarlo mediante el aviso general una sola vez.

Añadir una prueba con `MainShell` real que retenga la respuesta, abra la búsqueda, entregue el error y navegue directamente a otro resultado.

`DetailsAndDialogsTest.kt:704-719` acredita correctamente el caso de una instancia ya desmontada. No reproduce este otro recorrido.

Puede aplazarse porque el nombre anterior permanece guardado y la operación se puede repetir.

### R387 — Baja · Pulsar de nuevo «Editar» sustituye el borrador de valoración

**Ubicación:** `RecipeScreens.kt:91-96,137,146-159`.

**Escenario concreto**

1. Editar una valoración propia.
2. Cambiar las estrellas y el comentario.
3. Recibir un error al guardar o simplemente continuar con el formulario abierto.
4. Volver a pulsar el botón superior «Editar».

El botón está habilitado siempre que no haya un envío en curso. `form.start(myRating)` vuelve a inicializar las estrellas, el comentario y el objeto `Sending`. Se pierden el borrador y, si existía, el motivo del fallo.

**Origen:** comportamiento anterior a la tarea. En `e0291bd` el mismo botón ya restablecía las estrellas y el comentario. La nueva implementación conserva esa posibilidad.

**Propuesta mínima:** ocultar o deshabilitar «Editar» mientras `form.open` sea verdadero. «Cancelar» ya permite abandonar expresamente la edición.

Es una mejora posterior y no condiciona el veredicto.

## 3. Dictamen de R379 a R383

| Hallazgo | Dictamen | Comprobación |
|---|---|---|
| R379 | **Cerrado** | `RatingForm.fill` no sustituye un borrador con estrellas o comentario. El reintento utiliza el identificador recibido de la valoración anterior. |
| R380 | **Cerrado** | `Preparation` conserva `RatingForm` fuera del elemento de `LazyColumn`. El desplazamiento conserva el borrador, el bloqueo y el error. |
| R381 | **Cerrado** | El detalle saliente deja de controlar las barras cuando existe otra receta seleccionada. |
| R382 | **Cerrado en su escenario original** | Una instancia desmontada antes del fallo lo comunica mediante `showMessage`. Persiste R386. |
| R383 | **Cerrado** | La rectificación de `HANDOFF.md` es correcta. He comprobado que `dff8166` ya limpiaba `problem` al volver a enviar. |
| H303 | **Cerrado en el ámbito revisado** | El recetario saliente recibe `covered = true` al cambiar de apartado. La prueba inspecciona veinte fotogramas. |

### R379 y R380

La modificación de `RecipeDetailScreen.kt:129-133` y `RecipeBookScreen.kt:106-107` resuelve la causa común de los dos hallazgos de severidad alta.

La propiedad del borrador corresponde ahora a la receta abierta. La lista puede abandonar la composición de su elemento de valoraciones sin destruirlo.

Además, la condición de `fill` es compatible con los requisitos de envío. Una valoración que se está enviando necesariamente tiene estrellas seleccionadas, de modo que la llegada tardía de datos no reinicializa su `Sending`.

Las pruebas de `DetailsAndDialogsTest.kt:652-690` aportan evidencia específica de ambos escenarios.

### R381 y H303

La solución adoptada resulta técnicamente suficiente para los recorridos revisados.

`RecetasApp.kt:410-413` mide el contenido tapado y omite su colocación. No considero necesario añadir el cambio de orden Z propuesto en la ronda anterior.

La reserva restante es de validación visual. Las pruebas comprueban el color de la barra de estado y la presencia de la navegación, pero no todos los márgenes, los iconos y las condiciones de presentación de Android 15 o posterior.

## 4. Secuencias adicionales de valoración y envío

| Secuencia | Resultado |
|---|---|
| Escribir antes de recibir la valoración anterior | Se conserva lo escrito. |
| Recibir la valoración anterior durante el envío | Se conserva el borrador y el objeto de envío. |
| Reintentar tras el rechazo y la llegada de la valoración anterior | Se utiliza su identificador para actualizarla. |
| Desplazarse hasta la cabecera y regresar | Se conserva la edición. |
| Entrar en modo cocina y volver | Se reutiliza `Preparation`. Favorable por inspección. |
| Entrar en «Editar receta» y cancelar | Se mantiene la selección y se reutiliza `Preparation`. Favorable por inspección. |
| Guardar la edición de la receta | Se cierra el detalle y se descarta la preparación. Comportamiento de navegación anterior y comprendido en los residuos declarados. |
| Borrar la valoración durante un envío | El botón está deshabilitado. |
| Confirmar el borrado con una edición abierta | Quedan R384 y R385. |
| Cambiar de familia | Se invalida la receta seleccionada y desaparece su preparación. No he identificado traslado del borrador a la nueva familia. |
| Intentar valorar sin familia | Se llama a `onError` inmediatamente. |
| Pulsar dos veces «Guardar» | `Sending.send` rechaza la segunda solicitud mientras continúa la primera. |
| Recibir un fallo después de abandonar la receta | Se comunica mediante el aviso general cuando ya se ha ejecutado `leave`. |

### Respuestas correspondientes a otra familia o cuenta

`RecetasViewModel.kt:1296` conserva un retorno anticipado cuando la familia o la cuenta ya no corresponden a la solicitud.

En ese camino no se llama a `onDone` ni a `onError`. Sin embargo, la selección de receta depende de `activeFamilyId` y el cierre de sesión desmonta `MainShell`.

No he encontrado un recorrido ordinario demostrado en el que ese retorno deje visible y bloqueado el mismo formulario de valoración. No lo clasifico como hallazgo.

La prueba de `RecetasViewModelTest.kt:1182-1211` demuestra que las respuestas tardías no contaminan otra receta o familia. No demuestra por sí sola el ciclo completo de vida del formulario.

## 5. Dictamen del rango completo

| Ámbito | Resultado |
|---|---|
| Confirmación de borrado de receta, foto, producto y nota | Favorable. |
| Confirmación de borrado de valoración | **Pendiente R384.** |
| Cancelación del borrado tras deslizar | Favorable. El estado se captura antes de lanzar su restablecimiento. |
| Búsqueda global y apertura del resultado seleccionado | Favorable. Se comprueban los identificadores y los resultados ocultos por filtros. |
| Conservación del contenido detrás de la búsqueda | Favorable para colocación, interacción y semántica comprobadas. Reserva R386 para errores recibidos mientras está tapado. |
| H288 | Favorable para los formularios independientes y la protección durante el guardado de recetas. |
| H150 y H152 | Favorable para desplazamiento y presentación local de los errores. Pendiente TalkBack real. |
| R329 | Favorable para Compra → Menú → Compra y para la separación por identificador de lista. |
| R336 y R377 | Favorable. Se conserva el texto añadido durante el guardado de mensajes y se permite volver a guardar el texto original. |
| R337 y R376 | Favorable. Se comprueba la vigencia de la instancia de Perfil antes de abrir un chat tardío. |
| R349 | Favorable para los cuatro estados afectados por la pérdida de permiso. |
| H295 | Favorable. La invitación evita afirmar que la cuenta existe o que se ha incorporado necesariamente. |
| H298 y H299 | Favorable para el bloqueo de los controles durante el envío, el desplazamiento y los errores con letra grande. |
| R371 y R372 | Favorable. Se mantiene la decisión sobre los pasos vacíos y se precisa el alcance de la prueba combinatoria. |
| Aislamiento familiar y sesión | Sin regresión identificada en el código modificado. |
| Servidor, migraciones y contratos compartidos | Sin modificaciones funcionales en el rango. |

Los hallazgos R373 a R378 permanecen corregidos en sus escenarios originales.

## 6. Qué demuestran realmente las pruebas nuevas

### Cobertura de esta ronda

| Prueba | Valoración |
|---|---|
| `laValoracionDeAntesNoPisaLaQueSeEstaEnviando` | Adecuada. Verifica el comentario y el reintento con dos estrellas, el texto escrito y `v1`. |
| `laValoracionDeAntesSeCopiaSiNoSeHaEscritoNada` | Adecuada para el comentario. No comprueba separadamente las estrellas copiadas. |
| `alDesplazarLaRecetaNoSePierdeLaValoracion` | Adecuada. Utiliza `RecipeList`, el detalle real y cuarenta pasos. Comprueba desaparición del elemento, bloqueo, error, comentario y una única solicitud. |
| `deUnaRecetaAOtraLasBarrasSonDeLaQueLlega` | Adecuada para el color de la barra de estado al abrir la segunda receta y regresar. |
| `alIrseDeLaBusquedaAOtroApartadoNoParpadeanLasBarras` | Adecuada para los veinte fotogramas inspeccionados y las propiedades comprobadas. |
| `siSeSaleDeLaRecetaElFalloAlValorarSeDiceIgual` | Adecuada para el fallo posterior a la salida. |
| `siSeSaleDelPerfilElFalloAlCambiarElNombreSeDiceIgual` | Adecuada para distinguir formulario presente y formulario desmontado. No cubre R386. |
| `alBorrarMiValoracionSeCierraElFormulario` | Demuestra el cierre inmediato. No demuestra que el servidor haya aceptado el borrado. |

### Búsqueda y contenido tapado

Se han atendido los límites específicos señalados en la ronda anterior.

- `DetailsAndDialogsTest.kt:368-376` pasa por una consulta de exactamente una letra.
- Guarda las coordenadas de «Editar» antes de abrir la búsqueda y realiza un toque físico sobre ellas.
- Comprueba que al cerrar la búsqueda se recupera el detalle de la nota.
- `mutaciones/errores.mjs:89` vuelve a colocar el contenido sin eliminar la protección semántica.
- El registro aportado indica que esa mutación fue detectada.

La prueba aporta ahora evidencia diferenciada sobre la interacción física. Sigue pendiente la comprobación con el servicio de accesibilidad real.

### Mutaciones

He examinado el generador y el registro de resultados.

Hay **110 entradas distintas marcadas como detectadas**, todas con al menos una prueba fallida registrada. El resumen `110/110` concuerda con esas entradas.

No he ejecutado el generador. El resultado demuestra la detección de las mutaciones elegidas. No cubre automáticamente sustituciones de identificador durante una confirmación, errores de borrado ni respuestas recibidas mientras una pantalla permanece compuesta detrás de otra.

## 7. Validación ejecutada

- Comprobación del commit solicitado y del rango mediante Git.
- Comparación de `diff-tarea.patch` con el diff generado desde `e0291bd`. Coinciden los 27 archivos incluidos en el parche.
- Comparación de `diff-correccion.patch` con el diff generado desde `23e5840`. Coinciden los 10 archivos incluidos.
- Comprobación de los 25 archivos Android modificados en el rango completo, incluidos los nueve modificados desde la segunda ronda.
- Comparación de las copias Kotlin suministradas con los archivos del commit revisado. Coinciden.
- Comprobación de que las diferencias de la copia de `CONTINUAR.md` afectan a líneas anteriores al apartado modificado en esta tarea.
- Comprobación de que entre `047776c` y el `HEAD` local `4c6c055f` únicamente cambian el registro, el relevo y la evidencia.
- Cálculo SHA-256 de `evidencia.json` y del JSON oficial versionado. Ambos coinciden con la huella solicitada.
- `git diff --check` sobre el rango completo. Código de salida 0.
- Consulta de las tres colas de revisión con Node 24.24.0.
- Inspección de los informes de la ronda 2, el relevo, las pruebas, las mutaciones y el escaneo aportado.
- Revisión estática de los cambios y de sus dependencias directas, con atención al aislamiento familiar, la propiedad de las operaciones y el tratamiento de errores.

### Evidencia aportada por el implementador

| Comprobación | Resultado registrado |
|---|---:|
| Suites Android | 54 |
| Pruebas | 753 |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Mutaciones detectadas | 110/110 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 sin verificar, 0 verificados |

He recalculado los totales de `tests.txt`. Coinciden con el resumen.

El JSON oficial registra la ejecución de `gradle testDebugUnitTest --rerun-tasks` con código de salida 0. Los tres resultados de TruffleHog corresponden en el informe a URI de ejemplo de pruebas y documentación.

## 8. Validación no ejecutada

- Gradle, Maven, compilación Android y pruebas Robolectric propias, por la restricción expresa de solo lectura.
- Ejecución independiente de Semgrep, TruffleHog y las 110 mutaciones.
- Reproducción dinámica de R384 a R387.
- Ejecución comparativa de las pruebas nuevas sobre `23e5840`.
- Emulador, teléfono físico, TalkBack, Android 15 o posterior y compilación release.
- `--authorship` y `--gate`. La comprobación histórica de fusiones utiliza un almacén temporal con escritura, incompatible con el encargo de solo lectura.
- Validación OWASP completa mediante `owasp-compliance-checker`, herramienta no disponible en esta sesión. No declaro un PASS de cumplimiento.

La evidencia funcional del emulador del 24-12 corresponde a una versión anterior. No la considero validación de las correcciones de esta ronda.

## 9. Decisión de cierre de la revisión

**Impide aprobar:** R384.

**Pueden pasar a una tarea posterior:** R385, R386 y R387, además de las validaciones pendientes en dispositivos.

Los dos bloqueantes de la ronda anterior, R379 y R380, quedan resueltos. El motivo del veredicto actual es exclusivamente la posibilidad de confirmar el borrado de un registro diferente del seleccionado.

Al tratarse de la tercera ronda, corresponde aplicar el procedimiento de intervención humana previsto en la gobernanza si se mantiene este veredicto. No procede abrir una cuarta ronda sobre la misma tarea.

**Revisión independiente pendiente según el registro consultado:** Google Antigravity, ronda 3.

No he modificado archivos, creado commits, lanzado subagentes ni realizado operaciones de integración.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
