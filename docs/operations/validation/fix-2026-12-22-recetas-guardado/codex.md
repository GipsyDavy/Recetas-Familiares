Commit: 2cd58030d51507e20602cf6ccf75929c627f3519
Evidencia-SHA256: 327da6694ef24b5b247b0a93866e12d938a64e8bd52713fbbb1a9f5918e58fef
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-recetas-guardado`  
**Ronda:** 1 de 3.  
**Ámbito:** corrección y sincronización Android.

La escritura transaccional en Room con identificadores propios corrige el mecanismo original de duplicación. Sin embargo, encuentro tres problemas que impiden aprobar esta ronda y otros cuatro que admiten tratamiento posterior.

## Hallazgos que impiden aprobar

### R28 — Bloqueante — Un alta puede guardarse en una familia distinta de aquella en la que se abrió el formulario

**Ubicación:** `RecipeFormScreen.kt:66-82,321`, `Repositories.kt:540-549`, `RecetasViewModel.kt:433-449`.

**Origen:** anterior al cambio. Sigue presente en el nuevo recorrido de guardado.

**Escenario**

1. La aplicación arranca con la familia A almacenada localmente.
2. La persona abre el formulario de alta mientras sigue pendiente `loadFamilyInfo()`.
3. La respuesta indica que A ya no está disponible. `refreshFamiliesFromServer()` selecciona la familia B.
4. El formulario conserva lo escrito. `create()` obtiene la familia activa en el momento de guardar y asigna B a la receta.
5. Si la persona tiene permisos en B, la sincronización puede publicar allí la receta y su contenido.

`RecipeList` conserva `showCreateForm` mediante `remember` sin vincularlo a la familia (`RecipeScreens.kt:134-138`). La edición sí comprueba `recipe.familyId` en `Repositories.kt:560`. El alta carece de una comprobación equivalente.

Además, la transacción de escritura no comprueba que continúen vigentes la persona y la generación de caché capturadas al iniciar el guardado.

**Propuesta mínima:** capturar familia, usuario y generación de caché al abrir el formulario. Comprobarlos dentro de la transacción antes de escribir. Si han cambiado, rechazar el guardado y explicar el motivo. Invalidar también el formulario al cambiar de contexto.

**Prueba exigida:** abrir un alta en A, cambiar a B antes de guardar y comprobar que ninguna receta ni contenido termina en B. Repetir con cambio de usuario y con una escritura que espere a entrar en la transacción.

No duplico aquí R25. El escenario principal ocurre con una sesión válida y un cambio de familia anterior a pulsar Guardar.

### R29 — Bloqueante — Eliminar contenido inválido heredado de la 1.5.0 puede bloquear permanentemente las subidas

**Ubicación:** `Repositories.kt:297,596,608,965-966,994-1003`. Contrato en `SyncIngredientPushItem.java:27-37`, `SyncStepPushItem.java:24-28` y `SyncController.java:37-43`.

**Origen:** introducido por el envío de borrados de contenido con todos sus campos originales. La posibilidad de almacenar datos inválidos ya existía.

**Escenario**

1. En la 1.5.0 se crea sin red una receta con un ingrediente de cantidad `0`. El formulario anterior admitía ese valor.
2. Se actualiza la aplicación con la receta todavía pendiente.
3. La persona elimina ese ingrediente desde el formulario nuevo.
4. `RecipeInput.problem()` acepta correctamente el contenido restante.
5. `editedContent()` conserva el ingrediente eliminado con `deleted=true`, versión cero y cantidad `0`.
6. `pushRequestFor()` envía igualmente `quantity=0`.
7. La validación del servidor rechaza la petición completa mediante `@DecimalMin("0.001")`, antes de que `SyncService` pueda descartar el borrado de una fila desconocida.

La descarga posterior al 400 no puede corregir una fila que nunca estuvo en el servidor. El ingrediente ha desaparecido del formulario, por lo que tampoco se puede editar allí para corregirlo.

El mismo problema se produce con un paso de minutos negativos o con textos heredados que excedan los límites.

Este caso pertenece a la propia receta que se está corrigiendo. Es distinto del residuo declarado sobre una fila inválida de otra sección.

**Propuesta mínima:** construir los DTO de borrado de ingredientes y pasos con identificador, receta, versión base, posición válida y `deleted=true`. Omitir los campos opcionales de contenido. El contrato actual lo permite.

**Prueba exigida:** sembrar Room con una receta pendiente de la 1.5.0 y contenido inválido, eliminarlo, sincronizar con validación equivalente a la real y comprobar que se guarda el resto del lote y desaparece el bloqueo.

### R30 — Alta — Guardar únicamente el título puede deshacer una reordenación ajena ya descargada

**Ubicación:** `Repositories.kt:279-298,593-595,605-607`.

**Origen:** introducido por la nueva comparación a tres bandas.

**Escenario**

| Momento | Orden de los pasos |
|---|---|
| Apertura del formulario | A, B |
| Otra persona los reordena y llega la descarga | B, A |
| Edición local | Solo se modifica el título |
| Resultado del guardado | A, B |

`untouched` compara el contenido neutralizando la posición. Después, `changed(current, current)` vuelve a asignar posiciones siguiendo el orden antiguo de `typed`.

Las filas se marcan como pendientes aunque la persona no haya cambiado su orden. Como se utilizan las versiones actuales de Room, el servidor puede aceptar la sobrescritura sin producir un 409.

También afecta a ingredientes.

**Propuesta mínima:** distinguir explícitamente si la persona ha modificado el orden relativo de las filas originales. Cuando no lo haya hecho, conservar el orden relativo vigente en Room y aplicar únicamente las altas, bajas y modificaciones solicitadas.

**Prueba exigida:** abrir el formulario, descargar una inversión del orden, modificar exclusivamente el título y verificar que se conserva el orden descargado y que no se envían cambios de posición innecesarios.

Este escenario no corresponde al conflicto aceptado de dos personas modificando la misma fila. Solo una ha cambiado el orden.

## Hallazgos que pueden tratarse posteriormente

### R31 — Alta — Dos incorporaciones concurrentes pueden terminar en la misma posición

**Ubicación:** `Repositories.kt:281-295,849-858,1103-1109`, `Daos.kt:45-54,84-93`.

**Origen:** limitación del nuevo recorrido de edición incremental.

Dos dispositivos parten de los pasos A y B. Uno añade C y otro añade D sin haber recibido C. Ambos asignan la posición 3.

Tras el conflicto de receta, la recuperación conserva el paso local y descarga el remoto. El reintento envía D con su posición original. El servidor permite posiciones repetidas y Room ordena únicamente por `position`.

Se conservan los dos pasos, pero su orden relativo queda indeterminado. En instrucciones de cocina, ese orden puede ser significativo.

**Propuesta mínima:** definir una regla determinista para las incorporaciones concurrentes y resolver las posiciones coincidentes antes del reenvío. Añadir una prueba con dos altas independientes y comprobar el orden tras una descarga completa en otro cliente.

Puede incorporarse al tratamiento de concurrencia del sprint 2.3 si se acepta expresamente esta limitación.

### R32 — Media — Los borrados de contenido desconocido por el servidor quedan almacenados como pendientes invisibles

**Ubicación:** `Repositories.kt:1168-1180,1204-1208`, `Daos.kt:64-69,96-101,346-357`. Servidor en `SyncService.java:426-428,471-473`.

**Origen:** introducido al conservar y enviar borrados de versión cero.

Se crea una receta sin red, se añade un ingrediente y se elimina antes de la primera subida. El servidor recibe su borrado, desconoce el identificador y devuelve `Optional.empty()`.

`applyAcks()` únicamente reconcilia las filas presentes en la respuesta. El ingrediente eliminado permanece en Room con versión cero. Cuando se confirma la receta, `findPending()` deja de encontrarlo porque exige que la receta también esté pendiente.

La siguiente edición de esa receta vuelve a incluir el mismo borrado.

No he encontrado un bucle autónomo de sincronización por este motivo. Sí queda un residuo persistente que se reenvía innecesariamente y que puede influir en la decisión de conservar la receta pendiente durante un conflicto.

**Propuesta mínima:** extender a ingredientes y pasos el tratamiento de borrados desconocidos que ya existe para la compra, comprobando que la fila actual sigue correspondiendo al borrado enviado.

**Prueba:** comprobar directamente las filas de Room después del ACK y verificar que una edición posterior del título no reenvía el borrado.

### R33 — Media — Una edición descartada mediante el borrado de la receta puede volver a subirse después de un 409

**Ubicación:** `Repositories.kt:612-629,842-854,959-966`.

**Origen:** interacción nueva entre el contenido pendiente y la recuperación de conflictos. La política de victoria del servidor es anterior.

La persona añade un ingrediente sin red y después elimina la receta completa. Mientras tanto, otra persona cambia el título en el servidor.

El borrado local recibe un 409. `editedRecipeIds` incluye también recetas pendientes de borrado, porque parte de la unión de altas, ediciones y eliminaciones. La versión activa que llega del servidor vuelve a quedar pendiente por tener contenido local pendiente. El siguiente intento puede publicar el ingrediente que se había añadido antes de eliminar la receta.

**Propuesta mínima:** diferenciar una edición pendiente de un borrado pendiente al decidir qué contenido se conserva y se vuelve a subir. Determinar explícitamente qué debe ocurrir con los cambios locales descartados cuando pierde el borrado.

**Prueba:** edición sin red, borrado local, modificación remota del título y recuperación del 409. Comprobar el contenido final, además del estado de la receta.

Puede resolverse junto con la política de conflictos del sprint 2.3.

### R34 — Media — `FakeRecipeServer` no reproduce varias condiciones relevantes del servidor

**Ubicación:** `RecipeSaveTest.kt:374-377,399-437,455-459`.

**Origen:** introducido por las pruebas nuevas.

El simulador reproduce correctamente varios aspectos importantes, entre ellos la comprobación de versiones base, el reenvío de identificadores y la omisión de determinados borrados desconocidos. Sin embargo, presenta diferencias relevantes.

| Comportamiento | Simulador | Servidor |
|---|---|---|
| Validación de campos y UUID | No la ejecuta | `@Valid` y restricciones de los DTO |
| Borrado de receta mediante push | No elimina en cascada todo el contenido | `SyncService.java:389-393,532-539` |
| Borrado ajeno mediante `removeRecipe()` | Elimina ingredientes, conserva pasos | Elimina ambos |
| Descarga paginada | Siempre `hasMore=false` | Páginas independientes por entidad |
| Reenvío de contenido ya borrado con receta borrada | Puede devolver 400 anticipadamente | Comprueba antes si es un reenvío de una fila borrada |

Por tanto, el simulador no permite detectar R29 ni demuestra el comportamiento de las nuevas ramas de recuperación cuando receta y contenido llegan en páginas diferentes.

**Propuesta mínima:** incorporar la validación relevante de los DTO, reproducir los borrados en cascada y permitir respuestas distribuidas en varias páginas. No hace falta duplicar todo el backend.

La ampliación general del simulador puede quedar para otra tarea. La prueba de R29 debe acompañar a su corrección.

## Evaluación de los demás escenarios solicitados

| Escenario | Resultado de la revisión estática |
|---|---|
| Alta con respuesta perdida y reenvío sin modificaciones | El UUID permanece estable. No encuentro el mecanismo anterior de duplicación. |
| Edición sin red de ingredientes y pasos | Se escribe junto con la receta en una transacción. |
| Edición durante una subida aceptada | La reconciliación compara la fila enviada con la actual y conserva los cambios posteriores sobre la versión confirmada. |
| 409 por modificación remota de la receta | La conservación de la receta pendiente permite reenviar contenido propio independiente. Quedan las reservas de R31 y R33. |
| 400 | El reintento está limitado, pero R29 permite que las sincronizaciones posteriores repitan indefinidamente una petición inválida. |
| 403 | Se intenta descargar y se comunica el rechazo. El cambio local sigue condicionado a los permisos. |
| Borrado remoto de la receta antes de guardar | `findByIdForFamily()` excluye recetas borradas. El guardado devuelve un error. |
| Descarga en varias páginas | No encuentro una pérdida adicional demostrable en el recorrido ordinario con versión base. Falta cobertura específica del nuevo comportamiento. |
| Cambio de familia | La edición comprueba la familia de la receta. El alta presenta R28. |
| Actualización desde 1.5.0 | El contenido pendiente válido de versión cero puede seguir subiendo. R29 afecta al contenido inválido eliminado. |
| Nota del ingrediente y coma decimal | El formulario conserva `from?.note` y utiliza `parseQuantity()`. |
| Doble pulsación | Existe una guarda explícita además de deshabilitar el botón. |

### Riesgos anteriores y decisiones pendientes

- **H25 y H27:** fuera de esta revisión por decisión expresa.
- **R6:** permanece el riesgo conocido de una respuesta perdida seguida de otra modificación. No lo contabilizo como hallazgo nuevo.
- **Conflictos simultáneos sobre los mismos datos:** mantienen la política de victoria del servidor y el aviso pendiente del sprint 2.3.
- **Actividad familiar:** confirmo la diferencia funcional. `RecipeService.java:96,119` registra actividad y `SyncService.push()` no realiza la operación equivalente. El cambio de Android deja de generar ese aviso mediante el recorrido nuevo. Recomiendo resolverlo antes de publicar, en una tarea H de servidor independiente, pendiente de decisión del usuario.
- **Usuarios sin permisos de escritura:** el mensaje del 403 mejora la explicación, aunque la sincronización de esos cambios continúa sin estar garantizada.

## Validación ejecutada

- Comprobación del commit solicitado y del rango desde `669ed1e806d0d625c78757e7c8a3eb1d0a481bc8`.
- Comparación de `diff-tarea.patch` con el diff Android obtenido directamente de Git. Coinciden las 1.400 líneas.
- Revisión de las once rutas Android modificadas y contraste de los recorridos relevantes con los DAO y el contrato existente del servidor.
- Comprobación de la huella SHA-256 de `evidencia.json`. Coincide con la proporcionada y con el registro.
- Comprobación de que el `HEAD` local posterior al commit revisado no contiene diferencias adicionales en Android.
- `git diff --check` del rango Android sin incidencias.
- Consulta de las tres colas de revisión con Node 24.24.0.
- Revisión de `tests.txt`. La suma es de **299 pruebas, cero fallos, cero errores y cero omitidas**, según el informe aportado.
- Revisión de `scan.txt`. Semgrep sin hallazgos y TruffleHog con tres resultados no verificados, sin bloqueantes según el informe aportado.

La evidencia ejecutada por el implementador concuerda con el commit y el ámbito declarados. Los escenarios de los hallazgos proceden de análisis estático del código. No los presento como reproducciones ejecutadas.

## Validación no ejecutada

- No he ejecutado Gradle, compilaciones ni pruebas instrumentadas debido a la restricción de solo lectura.
- No he repetido las pruebas del emulador, las mutaciones deliberadas ni las ejecuciones anteriores al arreglo.
- No he probado dos dispositivos, dispositivo físico, compilación release ni reordenación interactiva.
- No he ejecutado nuevamente Semgrep, TruffleHog ni un comprobador independiente de cumplimiento OWASP.
- `--authorship` no pudo finalizar. El entorno rechazó la creación de su directorio temporal con `EPERM`. No consta como superado.
- No he modificado archivos, realizado commits, lanzado subagentes ni consultado informes de otros agentes sobre esta tarea.

## Cierre de la ronda

**Impiden aprobar R28, R29 y R30.** Solicito correcciones acotadas y pruebas de regresión para los tres.

R31–R34 pueden gestionarse posteriormente con las condiciones indicadas. La decisión sobre actividad familiar sigue pendiente del usuario.

**Revisiones pendientes:** nueva ronda de Codex sobre las correcciones y revisión independiente de Google Antigravity según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
