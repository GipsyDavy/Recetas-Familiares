Commit: dff8166ef89dd30ddbdf5d3844ad64bbb2107a20
Evidencia-SHA256: 0c088575cebd7acde27e62b5dd2e8c33ef32d79c6b245de657c880f3d7a9571d
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-31-borrados-y-formularios` · Ronda 1 de 3.

**Impiden aprobar R373, R374, R375 y R376.** R377 y R378 pueden pasar a una tarea posterior. No he identificado una transferencia de datos entre familias introducida por el rango.

## Hallazgos

### R373 — Alta · Un aviso pendiente puede dejar bloqueada la edición de mensajes

**Ubicación:** `RecetasViewModel.kt:245,1743-1752,1933-1942`, `RecetasApp.kt:440-445,505-517`, `ChatSheet.kt:533-554`.

**Escenario:** se abre el chat mientras todavía se muestra un aviso de la pantalla principal. El `SnackbarHost` principal desaparece, pero su colector continúa suspendido en `showSnackbar`. El flujo compartido admite un único elemento adicional. Una vez ocupado, el siguiente `emit` puede quedar suspendido hasta salir del chat.

Tanto en el chat familiar como en el privado, `onEnd` se ejecuta después de ese `emit`, incluso cuando falla la petición. El servidor puede haber contestado y «Guardar» continuar deshabilitado.

**Origen:** la suspensión del colector es anterior. El rango introduce la dependencia del desbloqueo del editor respecto a la entrega del aviso.

**Propuesta mínima:** ejecutar `onEnd(true)` o `onEnd(false)` antes de emitir el aviso. Añadir una prueba con un colector suspendido y el búfer ocupado, para ambos chats y ambos resultados.

### R374 — Alta · H288 deja una vía para perder el formulario con la búsqueda abierta

**Ubicación:** `RecetasApp.kt:524-531,573,658-673,742`, `NotesScreens.kt:200-202`, `SharedComposables.kt:231-247`.

**Escenario:**

1. Entrar en Familia y abrir la búsqueda global.
2. Dejar la consulta vacía o con un carácter.
3. Pulsar «Nueva nota» y escribir.
4. Volver al buscador global e introducir dos caracteres.

Al alcanzar el umbral, `GlobalSearchScreen` sustituye al contenido del apartado. El formulario sale de composición y pierde su estado sin consultar `unfinished.leave`.

Además, si el formulario se abre después del buscador, registra su `BackHandler` posteriormente. La posición textual del manejador de búsqueda no garantiza entonces su prioridad.

**Origen:** la sustitución del contenido ya existía. La protección incorporada para H288 cubre la apertura del buscador, pero deja sin proteger la transición posterior a resultados.

**Propuesta mínima:** impedir que el contenido inferior abra formularios mientras la búsqueda esté activa, o someter la transición a resultados a la misma protección. Probar también el orden inverso al actual, abriendo primero la búsqueda y después el formulario.

### R375 — Alta · Los formularios permiten modificar datos que se descartan al recibir el éxito

**Ubicación:** `SharedComposables.kt:159-169`, `ProfileScreen.kt:322-348,670-699,932-958,1168-1193,1252-1312`, `RecipeScreens.kt:85-90,117-130`.

**Escenario:** se guarda una valoración con el comentario «Falta sal». Mientras tarda la respuesta, se cambia por «Falta sal y pimienta». Cuando llega el éxito de la primera petición, el formulario se cierra y se pierde la segunda modificación.

Sucede también con el nombre del perfil y los campos editables de los diálogos. En la invitación incluso se puede cambiar el correo o el rol mientras se procesa la solicitud anterior.

`Sending` deshabilita los botones, pero los campos siguen admitiendo cambios. La prueba `staysOpen` de `DetailsAndDialogsTest.kt:518-535` comprueba el reintento tras error, sin modificar los datos durante el envío.

**Origen:** regresión introducida al mantener abiertos los formularios hasta recibir respuesta. Antes se cerraban inmediatamente.

**Propuesta mínima:** deshabilitar todos los campos y selectores correspondientes mientras `inProgress` sea verdadero. En la valoración, incluir las estrellas y las acciones de editar y eliminar. Añadir pruebas que intenten modificar los datos con la respuesta retenida.

### R376 — Alta · R337 sigue perdiendo lo escrito al salir y volver a Perfil

**Ubicación:** `ProfileScreen.kt:98-119,467`, `RecetasApp.kt:725-734`, `RecetasViewModel.kt:1588-1599`.

**Escenario:**

1. Solicitar una conversación privada desde Perfil.
2. Cambiar a Despensa y esperar a que termine la transición.
3. Volver a Perfil y empezar a editar el nombre.
4. Recibir la respuesta de la conversación anterior.

La función `stillWanted` conserva el estado de la instancia anterior de `ProfileScreen`. Esa instancia ya salió de composición. La nueva tiene otro `editing`, que la función antigua desconoce.

El apartado vuelve a ser Perfil, no hay búsqueda ni selector de apariencia y `chatVisit` sigue siendo válido porque no se abrió otro chat. La respuesta puede abrir la conversación y destruir el formulario nuevo.

**Origen:** el problema de la respuesta tardía era anterior. La corrección de esta ronda cubre la permanencia en la misma instancia de Perfil, pero no su recreación.

**Propuesta mínima:** invalidar la solicitud al abandonar la composición de Perfil mediante una marca de vigencia asociada a esa instancia o un identificador de visita. Añadir el recorrido anterior a `FamilyChangeScreenTest.kt`, esperando expresamente a que termine la animación entre apartados.

## Hallazgos aplazables

### R377 — Media · R336 conserva el texto, pero puede impedir volver a guardarlo

**Ubicación:** `ChatSheet.kt:286,297-301,531-554`.

**Escenario:** el mensaje original dice «Pan». Se guarda «Pan y leche» y, antes de recibir respuesta, se vuelve a escribir «Pan». El servidor guarda «Pan y leche» y el diálogo permanece abierto correctamente.

Sin embargo, «Guardar» queda deshabilitado porque compara el borrador con `line.body`, que sigue conteniendo «Pan», aunque el servidor ya tenga «Pan y leche».

**Origen:** caso introducido por la nueva conservación del borrador durante el envío.

**Propuesta mínima:** mantener como referencia el último texto guardado correctamente y actualizarlo al recibir el éxito. Probar expresamente la secuencia A → B → A.

Es aplazable porque el texto permanece visible y se puede recuperar mediante una nueva edición.

### R378 — Media · `LocalUnfinished` comparte un registro mutable entre composiciones

**Ubicación:** `SharedComposables.kt:214-219,242-247`, `RecetasApp.kt:165-172,503`.

`LocalUnfinished` utiliza como valor predeterminado una instancia mutable de `Unfinished`. No hay un proveedor que cree una instancia propia para cada raíz de la aplicación.

**Escenario:** con dos composiciones principales vivas, registrar el formulario de la segunda sustituye al de la primera. Al cerrar el segundo, el registro queda vacío aunque el primero siga abierto. Una navegación desde la primera puede perder su protección.

La comprobación de identidad en `onDispose` evita borrar un registro posterior, pero no recupera el sustituido.

**Origen:** introducido en esta tarea.

**Propuesta mínima:** proporcionar `remember { Unfinished() }` mediante `CompositionLocalProvider` por cada instancia de `MainShell`, abarcando también los chats. Probar dos raíces independientes.

No he reproducido la coexistencia de dos actividades en un dispositivo. Lo califico como riesgo de aislamiento del estado de interfaz, sin afirmar una fuga de datos familiares.

## Dictamen sobre los puntos solicitados

| Punto | Resultado de la revisión |
|---|---|
| Confirmaciones de borrado | Favorable. Los cinco recorridos revisados requieren confirmación. |
| Cancelación tras deslizar | Favorable. Se conserva la referencia al estado antes de lanzar el restablecimiento. |
| Búsqueda y filtros | Favorable para abrir el resultado seleccionado. Pendiente R374. |
| H288 | Parcial. Pendientes R374 y R378. |
| R329 | Favorable. Se conserva el borrador al alternar Menú y Compra y se distingue la lista mediante su identificador. |
| R336 | Parcial. Pendientes R373 y R377. |
| R337 | Parcial. Pendiente R376. |
| R349 | Favorable para los cuatro elementos de Compra y la recuperación posterior del permiso. |
| H150 y H152 | Favorable en estructura y semántica. Falta validación real con TalkBack. |
| Invitación | Favorable. El mensaje condicional concuerda con el comportamiento de `FamilyService.java:289-306`. |
| R371 | Aceptable como decisión explícita de producto. |
| R372 | Favorable. El generador combina los tres textos y el recuento es correcto. |

**R371.** Acepto conservar los pasos de la sesión de cocina cuando llega una lista vacía. `CookingScreen.kt:129-130,258-260` mantiene el estado en memoria asociado a la receta y no vuelve a persistir los pasos eliminados. La decisión evita interrumpir una preparación y permite superar una carga transitoriamente vacía.

**R372.** He comprobado el cálculo de las combinaciones de `CookingStepsTest.kt:251-279`. Hay 1.288 combinaciones de receta inicial y posición, y 1.452 recetas posteriores. El producto es **1.870.176**. El comentario delimita correctamente que se comprueba la ausencia de continuaciones indebidas del temporizador.

## Aislamiento familiar y respuestas tardías

- Las selecciones de recetas, productos y notas mantienen las claves familiares. Las búsquedas trabajan sobre colecciones filtradas por familia.
- Las altas de notas y productos conservan el propietario original y los repositorios comprueban su correspondencia antes de escribir.
- En Compra, las nuevas claves de permiso descartan los cuatro estados afectados por R349.
- La respuesta de una valoración descartada por cambio de familia o cuenta sale de `RecetasViewModel.kt:1292` sin llamar a ninguno de los dos callbacks. Esa protección ya existía. En el recorrido normal, el detalle anterior sale de composición al cambiar de familia. No he acreditado un diálogo visible bloqueado por esa rama y no la considero un bloqueante adicional.
- Los diálogos administrativos de Perfil siguen vinculados a la familia, pero no todos se cierran al perder el permiso dentro de esa misma familia. Es comportamiento anterior al rango. El servidor mantiene la comprobación de autorización.

No he encontrado evidencia suficiente para afirmar que esta tarea permita escribir datos de una familia en otra.

## Validación

### Ejecutada directamente

- Revisión estática del rango completo `e0291bdd9b3b0b02593c86b65c30682bd1779d4b..dff8166ef89dd30ddbdf5d3844ad64bbb2107a20`.
- Comprobación de los 29 archivos modificados, incluidos los cambios documentales y de gobernanza.
- Comparación de `diff-tarea.patch` con el diff de Git de Android, `CONTINUAR.md` y `docs/roadmap.md`. Coinciden. El parche suministrado excluye `HANDOFF.md` y el registro, consultados por separado.
- Verificación de la huella SHA-256 de `evidencia.json` y del JSON versionado. Ambas coinciden con la solicitada.
- `git diff --check` del rango, con salida 0.
- Consulta de las tres colas de revisión con Node 24.24.0.
- Recuento independiente de `tests.txt` y de los resultados de mutación.
- Revisión con criterios OWASP de autorización, aislamiento familiar, tratamiento de errores y respuestas asíncronas.

### Evidencia aportada y contrastada

| Comprobación | Resultado registrado |
|---|---:|
| Clases de prueba Android | 54 |
| Pruebas | 735 |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Mutaciones detectadas inicialmente | 62/65 |
| Mutaciones detectadas en la repetición | 3/3 |
| Total de mutaciones distintas detectadas | 65/65 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 no verificados, 0 verificados |

El último commit añade exclusivamente las dos pruebas que cubren las tres mutaciones que escapaban. El código de aplicación permanece idéntico al de la primera pasada. Acepto el recuento acumulado de 65/65. No demuestra los recorridos adicionales descritos en este informe.

### No ejecutada o incompleta

- `--authorship` no terminó. El entorno de solo lectura rechazó la creación del directorio temporal `recetas-merge-tree-*` con `EPERM`.
- No ejecuté Gradle, Maven, compilaciones, mutaciones ni escáneres de seguridad. He revisado sus registros disponibles.
- No ejecuté pruebas en emulador, teléfono real, TalkBack, Android 15 o posterior ni compilación release.
- `owasp-compliance-checker` no está disponible entre las skills instaladas. No declaro un resultado de conformidad automática.
- Los escenarios de los hallazgos se deducen del código y de sus transiciones de estado. No los he reproducido dinámicamente.

**Revisiones pendientes:** corrección de R373–R376 por el implementador, nueva evidencia y siguiente ronda de Codex. Google Antigravity continúa pendiente según el registro consultado.

**Cierre de ronda:** solicito cambios. No recomiendo integrar este commit mientras permanezcan abiertas las cuatro incidencias que impiden aprobar. No he modificado archivos, creado commits ni lanzado subagentes.
