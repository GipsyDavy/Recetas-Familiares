Commit: b47bf537556272f3a74b0d14b9de33924820729d
Evidencia-SHA256: 4d0562d5090ce0333aa75a00b8c3693427c037b42877e394caa2466b43e2252c
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-22-recetas-guardado`  
**Ronda:** 2 de 3.  
**Ámbito:** corrección y sincronización Android.

Los tres hallazgos que impedían mi aprobación en la primera ronda quedan resueltos. También queda corregido R32. Encuentro dos reservas nuevas, una funcional y otra de cobertura de pruebas, que pueden tratarse posteriormente.

## 1. Resolución de los hallazgos de la primera ronda

| ID | Severidad original | Resultado |
|---|---|---|
| R28 | Bloqueante | **Resuelto** |
| R29 | Bloqueante | **Resuelto** |
| R30 | Alta | **Resuelto** |
| R31 | Alta | Pendiente aceptado para el sprint 2.3 |
| R32 | Media | **Resuelto** |
| R33 | Media | Pendiente aceptado para el sprint 2.3 |
| R34 | Media | Parcialmente resuelto. Reserva de pruebas |

### R28 — Resuelto — Cambio de familia con el alta abierta

**Ubicación:** `RecipeFormScreen.kt:85,329-330`, `RecipeInput.kt:26-27`, `Repositories.kt:548-568`.

El formulario captura mediante `remember` un `RecipeOwner` que contiene familia, usuario y generación de caché.

La receta se construye con la familia capturada. Dentro de la transacción se vuelve a obtener el propietario actual y se rechaza la escritura si no coincide.

La comprobación cubre los cambios producidos mientras se espera para entrar en la transacción.

`RecipeSaveTest.kt:127-140` comprueba las tres dimensiones del propietario, tanto antes de guardar como inmediatamente antes de entrar en la transacción. `RecipeFormRenderTest.kt:51-60` comprueba que el formulario entrega al ViewModel el propietario original.

El formulario permanece abierto y explica el rechazo. Considero resuelto el riesgo de guardar el alta en la familia equivocada.

### R29 — Resuelto — Borrados de contenido inválido heredado

**Ubicación:** `Repositories.kt:1001-1012`, `RecipeSaveTest.kt:145-163`.

Los borrados de ingredientes y pasos conservan identificador, receta, versión base, posición y marca de borrado. Los campos opcionales de contenido quedan sin informar.

He contrastado la construcción de ambos DTO con `SyncIngredientPushItem.java:11-40` y `SyncStepPushItem.java:9-31`. El contrato permite omitir esos campos.

La prueba siembra Room con cantidad cero, unidad demasiado larga y minutos negativos. Comprueba el rechazo previo, elimina las filas inválidas y verifica que el resto se sincroniza.

Queda resuelto el escenario concreto de R29. Permanece el riesgo declarado de una fila activa inválida que nadie corrija.

### R30 — Resuelto — Pérdida de una reordenación ajena

**Ubicación:** `Repositories.kt:276-309`, `RecipeSaveTest.kt:339-398`.

`editedContent()` distingue ahora entre una modificación del orden relativo de las filas originales y una modificación de su contenido.

Cuando no hay movimiento propio, utiliza el orden actual de Room. Las incorporaciones se colocan delante de la siguiente fila conocida del formulario o al final.

Si no hay altas, bajas ni movimientos, conserva las posiciones existentes, incluidos los huecos.

Las pruebas cubren cambios exclusivos de título, posiciones discontinuas, inversión remota del orden, incorporaciones intermedias y reordenación propia.

No encuentro la sobrescritura descrita en R30.

### R31 — Pendiente — Posiciones coincidentes en incorporaciones concurrentes

**Ubicación:** `Repositories.kt:295-306`, `Daos.kt:45-54,88-97`.

Dos dispositivos todavía pueden añadir filas diferentes en la misma posición sin haber recibido la incorporación del otro.

La independencia de ingredientes y pasos permite incluso que ambas incorporaciones se acepten sin provocar un conflicto de la receta.

Room continúa ordenando únicamente por posición. La conservación de ambas filas no garantiza un orden determinista.

La hoja de ruta recoge expresamente el problema en el sprint 2.3. Mantengo la reserva y acepto su tratamiento posterior.

### R32 — Resuelto — Borrados desconocidos por el servidor

**Ubicación:** `Repositories.kt:1176-1190`, `Daos.kt:78-80,114-116`, `RecipeSaveTest.kt:165-178`.

Después de aplicar las confirmaciones, se identifican los borrados enviados que no tienen respuesta individual.

`forgetUnsentDeletes()` elimina exclusivamente las filas que continúan borradas y con versión cero.

La prueba comprueba directamente mediante `findByIds()` que desaparecen el ingrediente y el paso, además de comprobar que la cola queda vacía.

Considero resuelto el residuo del borrado individual descrito en la primera ronda.

### R33 — Pendiente — Contenido descartado al borrar una receta

**Ubicación:** `Repositories.kt:861-873,1111-1118`, `Daos.kt:63-69,99-105`.

El mecanismo ha cambiado, pero el resultado problemático sigue siendo posible.

Si se añade contenido sin sincronizar, se borra la receta y posteriormente un 409 devuelve la versión activa del servidor, el contenido local que seguía en Room puede volver a ser elegible para la subida al reactivarse la receta.

Ya no es necesario mantener artificialmente pendiente la receta para que esto ocurra.

El sprint 2.3 recoge expresamente esta decisión sobre conflictos y descartes. Mantengo la reserva sin exigir su resolución en este commit.

### R34 — Parcialmente resuelto — Fidelidad del servidor simulado

**Ubicación:** `RecipeSaveTest.kt:536-538,598-648,671-675`.

Se han corregido las diferencias necesarias para comprobar R29 y el borrado en cascada.

| Comportamiento | Estado |
|---|---|
| Límites de nombre, cantidad, unidad y nota | Incorporado |
| Límites de instrucción y minutos negativos | Incorporado |
| Validación de contenido en los borrados | Incorporada |
| Borrado en cascada de ingredientes y pasos | Incorporado |
| Validación UUID v4 | Pendiente |
| Descarga paginada | Pendiente |
| Reenvío de una fila ya borrada con receta borrada | Sigue existiendo una diferencia |

En particular, `RecipeSaveTest.kt:620-621` puede devolver un 400 antes de comprobar si la fila es un reenvío de un alta ya borrada. El servidor real realiza esa comprobación en `SyncService.java:429-430,474-475` antes de rechazar el contenido activo de una receta borrada.

El propio simulador documenta las limitaciones de UUID y paginación. No considero necesario reproducir todo el backend para aprobar esta tarea.

## 2. Hallazgos nuevos

### R35 — Media — El contenido nuevo de una receta borrada puede seguir activo en Room y aparecer en las sugerencias de compra

**Ubicación:**

- `Repositories.kt:860-873,1170-1190`.
- `Daos.kt:45-69,88-105,361-367`.
- `RecetasViewModel.kt:789-799`.
- `RecipeSaveTest.kt:257-269,307-319`.

**Origen:** la consulta que permite leer contenido de recetas borradas es anterior. El nuevo guardado incremental permite generar un caso adicional con contenido local que el servidor nunca llegó a conocer.

**Escenario concreto**

1. Existe una receta sincronizada.
2. Una persona añade sin red un ingrediente nuevo, por ejemplo, «Azúcar», y un paso nuevo.
3. Otra persona borra la receta en el servidor.
4. La subida del contenido nuevo recibe un 400.
5. La descarga guarda el borrado de la receta. El servidor puede devolver los borrados de las filas que conocía, pero desconoce los identificadores nuevos.
6. Las consultas de pendientes excluyen correctamente el contenido de la receta borrada.
7. El ingrediente y el paso nuevos permanecen en Room con `deleted=false` y `syncVersion=0`.

El mismo residuo puede producirse al borrar localmente una receta sincronizada después de haberle añadido contenido sin subir.

La consecuencia es observable. `observeAllIngredients()` comprueba la familia y el borrado del ingrediente, pero omite el estado de borrado de la receta. `RecetasViewModel.kt:789-799` utiliza esa consulta para construir el catálogo de sugerencias de compra. `ShoppingSuggestions.kt:63` admite el ingrediente porque continúa activo.

Por tanto, un ingrediente exclusivo de una receta eliminada puede seguir apareciendo como sugerencia.

Las pruebas actuales comprueban que desaparece la receta visible y que `hasPending()` devuelve `false`. Ambas condiciones pueden cumplirse mientras las filas siguen almacenadas y activas.

No he identificado un bucle autónomo de subida por este motivo. Tampoco una mezcla entre familias.

**Propuesta mínima**

- Añadir `r.deleted = 0` a las consultas de observación de ingredientes y pasos que requieren una receta activa.
- Al confirmar el borrado definitivo de una receta mediante ACK o descarga, reconciliar su contenido local pendiente. Existe un precedente en `settleItemsOfDeletedList()`, `Repositories.kt:1270-1282`.
- Ampliar las dos pruebas indicadas para consultar directamente las filas nuevas y el catálogo de ingredientes de la familia.

La limpieza debe distinguir un borrado confirmado de uno todavía pendiente de resolución, evitando decidir implícitamente la política de R33.

Puede tratarse posteriormente, preferiblemente junto con la limpieza del contenido antiguo del sprint 2.2. Es un escenario distinto del reemplazo REST registrado como H27.

### R36 — Media — La prueba del cambio remoto de título ya no ejercita la recuperación de un 409 con contenido independiente

**Ubicación:** `RecipeSaveTest.kt:274-287,291-305,613-621`, `Repositories.kt:592-596,834-843,1111-1118`.

**Origen:** pérdida de cobertura como consecuencia de la corrección de H28 en esta ronda.

La prueba `si otra persona cambia el titulo los ingredientes editados aqui suben igual` modifica localmente ingredientes y pasos, y cambia remotamente el título.

Con la implementación nueva, la receta local no cambia de versión porque sus metadatos permanecen intactos. La petición no incluye esa receta y el servidor simulado compara exclusivamente las versiones de las filas enviadas.

Por ello, el cambio remoto del título no produce un 409 en esta prueba.

La prueba sigue siendo válida para comprobar que una modificación independiente del contenido conserva el título remoto. Sin embargo, ya no acredita la recuperación de un conflicto real con ingredientes y pasos pendientes.

Las pruebas generales de 409 existentes cubren la recuperación, el segundo intento, el cambio de sesión y el avance del cursor, pero no he encontrado una prueba equivalente que combine el nuevo contenido independiente con un conflicto real de metadatos y una descarga repartida entre páginas.

**Propuesta mínima**

Añadir una prueba con esta secuencia:

1. Partir de una receta confirmada.
2. Cambiar localmente el título, añadir un ingrediente y eliminar un paso.
3. Cambiar remotamente el título sobre la misma versión base.
4. Comprobar que la primera petición recibe efectivamente un 409.
5. Entregar la receta y su contenido en páginas distintas.
6. Comprobar que el reintento conserva el título ganador, sube el ingrediente y el borrado del paso, y deja la cola vacía.
7. Verificar los identificadores y las versiones base de ambas peticiones.

Repetir invirtiendo el orden de llegada de las páginas aportaría cobertura adicional.

No he encontrado una pérdida funcional demostrable en ese recorrido mediante análisis estático. La reserva corresponde a la cobertura de regresión.

## 3. Comprobación de las demás correcciones

| Corrección | Resultado |
|---|---|
| H28, pérdida del título por cambios exclusivos de contenido | Resuelta en el escenario descrito. `Repositories.kt:592-596` evita marcar la receta cuando sus campos no cambian. |
| H29, restos de altas y bajas individuales | Resuelta junto con R32. |
| H30, título obligatorio | Resuelta. El mensaje se muestra junto al botón y se elimina al escribir. `RecipeFormRenderTest.kt:30-49`. |
| H32, aviso de novedades | Recogido en el sprint 2.4 de `docs/roadmap.md`, antes de la próxima versión Android. El arreglo funcional de servidor sigue pendiente. |
| Copia heredada con fecha idéntica | `Repositories.kt:196-198` acepta la copia del servidor cuando ambas fechas coinciden y la fila tiene la marca de migración sin resolver. |
| Edición anterior a la primera descarga | `UpgradeSyncTest.kt:102-118` comprueba que el cambio del ingrediente sobrevive al cambio remoto del título y se envía sin la receta. |

La modificación de `serverWinsWithoutBase()` afecta también a las demás entidades que utilizan esa función de reconciliación. Para una copia heredada con fecha idéntica, la regla es coherente con el objetivo de evitar una subida innecesaria.

## 4. Evaluación de sincronización y regresiones

| Escenario | Resultado de la revisión estática |
|---|---|
| Receta nueva con ingredientes y pasos | Los tres tipos de fila se guardan en la misma transacción y se leen en una misma instantánea para construir el lote. El servidor procesa primero las recetas. |
| Receta confirmada con contenido nuevo | Puede enviarse exclusivamente el contenido. El contrato de `SyncService` lo permite. |
| Receta borrada localmente | Sus ingredientes y pasos quedan excluidos del lote. Permanece R35. |
| Receta borrada remotamente | El 400 puede resolverse mediante descarga y reconstrucción del lote. Permanece R35. |
| Contenido sin receta local | El `INNER JOIN` de los DAO impide seleccionarlo para la subida. |
| Receta de otra familia | Las consultas de pendientes filtran por familia y la edición comprueba la familia de la receta. |
| Receta creada por otro miembro de la familia | El contrato de sincronización autoriza la escritura por rol familiar. No exige que el editor sea el creador original. |
| Receta desconocida para el servidor | Un alta local pendiente incluye la receta. El servidor rechaza contenido activo cuyo padre desconoce. No he encontrado un recorrido ordinario nuevo que produzca ese estado con una receta correctamente sincronizada. |
| 409 | Se mantiene la recuperación desde el cursor y, cuando procede, desde el principio. El segundo intento está limitado. Reserva R36. |
| 400 | Se conserva lo pendiente durante la descarga y solo se repite inmediatamente si cambia la petición. El riesgo de datos activos inválidos heredados sigue declarado. |
| 403 | Se intenta descargar, se conserva lo que corresponda según la reconciliación y se informa del rechazo. Los cambios sin permiso pueden continuar pendientes. |
| Edición durante una subida | La reconciliación compara la fila enviada con el estado actual dentro de la transacción. La prueba de `RecipeSaveTest.kt:240-255` cubre quitar una incorporación y añadir otra durante la subida. |
| Respuesta perdida sin edición posterior | Se mantienen los UUID y existe cobertura de reenvío sin duplicación. |
| Varias páginas | La lectura de pendientes se realiza por página. La independencia del contenido evita depender de que la receta continúe pendiente entre páginas. Falta la comprobación específica de R36. |
| Actualización desde 1.4.1 | La resolución de copias heredadas conserva la descarga completa previa a la subida. Existe cobertura de igualdad de fechas y contenido editado. |
| Actualización desde 1.5.0 | Los pendientes válidos de versión cero continúan siendo elegibles. Los borrados inválidos quedan cubiertos por R29. |
| Cambio de familia durante el alta | Resuelto mediante `RecipeOwner`. |
| Cambio de familia durante la sincronización | Se mantiene la familia capturada y se comprueba la familia activa antes del reintento. |
| Cambio de usuario o vaciado de caché | Se mantienen las comprobaciones de usuario y generación en la aplicación de páginas y confirmaciones. |
| Orden y posiciones | Resuelto el cambio involuntario de orden de R30. Permanece R31. |
| Bucle de sincronización | No encuentro recursión ilimitada nueva. Una fila inválida persistente o la falta de permisos todavía pueden provocar rechazos en sincronizaciones posteriores. |

## 5. Riesgos conocidos y alcance de la aprobación

Mantengo separados los riesgos registrados previamente de los hallazgos nuevos.

- **R6 y H34.** Respuesta aceptada cuya confirmación se pierde y edición posterior. Sprint 2.2.
- **R31 y R33.** Orden concurrente y resolución del contenido descartado al borrar. Sprint 2.3.
- **H25 y H27.** Riesgos aceptados expresamente para tareas independientes.
- **H31.** Disponibilidad del formulario para personas sin permisos suficientes.
- **H33.** Textos y presentación de cantidades.
- **Conflictos sobre una misma fila.** Puede prevalecer la copia del servidor sin avisar de la pérdida de un cambio local.
- **Datos activos inválidos heredados.** Una fila inválida sin corregir todavía puede provocar el rechazo del lote completo.
- **Actividad familiar.** El aviso de novedades requiere el trabajo de servidor del sprint 2.4 antes de publicar la próxima versión Android.

La aprobación de esta revisión no implica que estos riesgos hayan desaparecido ni autoriza la publicación.

## 6. Validación ejecutada

- Comprobación del commit solicitado y del rango desde `669ed1e806d0d625c78757e7c8a3eb1d0a481bc8`.
- Comparación de `diff-tarea.patch` con el diff Android obtenido directamente de Git. Coinciden las **1.986 líneas**.
- Comparación de `diff-ronda.patch` con el diff Android desde `2cd5803`. Coinciden las **1.096 líneas**.
- Comprobación de las 16 rutas Android modificadas en el rango de la tarea y su correspondencia con el ámbito declarado.
- Comprobación de que el `HEAD` local posterior al commit revisado no contiene diferencias adicionales en Android.
- Comprobación de que el rango no modifica el backend.
- `git diff --check` del rango completo Android y del rango de la segunda ronda, sin incidencias.
- Cálculo de la huella SHA-256 de `evidencia.json`. Coincide con la proporcionada y con el registro.
- Comprobación del commit, base, rutas y resultado del perfil Android declarados en la evidencia.
- Consulta de las tres colas de revisión con Node 24.24.0.
- Contraste estático con los DAO, la migración de Room, los DTO del servidor, el procesamiento de recetas y contenido, la paginación y la reconciliación de confirmaciones.
- Revisión de `tests.txt` y suma independiente de sus 32 grupos de pruebas.

**Resultados aportados por el implementador**

| Comprobación | Resultado registrado |
|---|---:|
| Pruebas Android | 315 |
| Fallos | 0 |
| Errores | 0 |
| Omitidas | 0 |
| Perfil Android de `evidencia.json` | Código de salida 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 resultados no verificados |
| Bloqueantes del escaneo | 0 |

Los resultados registrados concuerdan con la evidencia suministrada. Los escenarios R35 y R36 proceden del análisis estático y no los presento como reproducciones ejecutadas.

## 7. Validación no ejecutada

- No he ejecutado Gradle, compilaciones ni pruebas instrumentadas debido a la restricción de solo lectura.
- No he repetido las once comprobaciones previas al arreglo ni las dieciocho mutaciones deliberadas. Los archivos de resultados aportados no permiten reconstruir individualmente esas ejecuciones.
- No he repetido las comprobaciones del emulador API 33.
- No he probado un dispositivo real, una compilación release, dos móviles simultáneos, el cambio real de familia con el formulario abierto ni la reordenación interactiva.
- No he ejecutado nuevamente Semgrep, TruffleHog ni un comprobador independiente de cumplimiento OWASP.
- No he ejecutado `--authorship`, `--gate`, `git fetch` ni `git pull` para respetar la restricción de solo lectura.
- iOS queda fuera del ámbito solicitado.
- No he modificado archivos, realizado commits, lanzado subagentes ni consultado informes de otros agentes sobre esta tarea.

## 8. Cierre de la ronda

**Bloqueantes abiertos por esta revisión: 0.**

R28, R29 y R30 quedan resueltos. R32 también queda resuelto. R34 mejora suficientemente en los aspectos necesarios para comprobar los bloqueantes originales.

Pueden tratarse posteriormente:

- **R35, Media.** Reconciliación y exclusión del contenido local de recetas cuyo borrado ya está confirmado.
- **R36, Media.** Cobertura específica de un 409 real con contenido independiente y descarga paginada.
- Las reservas anteriores R31, R33 y las limitaciones restantes de R34.

No solicito una tercera ronda de Codex sobre este commit por estos motivos.

**Revisión independiente pendiente según el registro consultado:** Google Antigravity, ronda 2, ámbito de diseño, experiencia familiar y privacidad.

La tarea H permanece pendiente del cierre de gobernanza correspondiente.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
