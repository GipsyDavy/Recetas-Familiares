Commit: 17628259cdb0e2403afa3d5af0d0cbb6624d543d
Evidencia-SHA256: f52333f7f57043a8e2d1d91cb633c47f8d01d2f155d8b72b0b4ec339d892b53c
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 1 de 3.** Revisión independiente de corrección, exclusivamente en lectura.

Hay cuatro escenarios de pérdida de cambios que impiden aprobar. Tres afectan directamente al mecanismo nuevo de reconocimiento y reconciliación. El cuarto afecta a las actualizaciones REST que siguen existiendo en despensa y notas.

## 1. Hallazgos que impiden aprobar

### R50 — Bloqueante — Un envío rechazado puede reconocerse como una escritura propia

**Archivo:** `Repositories.kt:211-212, 889-904, 1124-1156`.

**Origen:** Introducido por este cambio.

`rememberSent` registra el contenido antes de enviar el lote. Cuando el servidor responde 409 o 400, las huellas siguen disponibles durante la descarga de recuperación, aunque ya se sabe que ese lote fue rechazado.

El servidor procesa el lote dentro de una transacción en `SyncService.java:269-270`.

**Escenario concreto**

1. Un producto está desmarcado en la versión 3.
2. Otra persona lo marca en el servidor, que pasa a la versión 4.
3. Sin haber descargado ese cambio, Android también lo marca y envía el producto con base 3.
4. Mientras espera la respuesta, la persona de Android vuelve a desmarcarlo.
5. El servidor rechaza la subida con 409.
6. La descarga devuelve el producto marcado en versión 4.
7. Su contenido coincide con la huella registrada para la petición rechazada.
8. `mergePulled` conserva el producto desmarcado con versión `-4`. El reintento lo sube y sobrescribe el cambio de la otra persona.

No se perdió ninguna respuesta. El cliente conoce el rechazo y, aun así, atribuye la escritura remota a su propia petición.

El mismo problema existe cuando un 400 rechaza el lote por una fila distinta.

**Propuesta mínima:** distinguir las huellas anteriores de las incorporadas por el intento actual. Ante un rechazo inequívoco, retirar las incorporadas exclusivamente por ese intento antes de reconciliar. Conservar las correspondientes a intentos anteriores cuyo resultado siga siendo desconocido.

Añadir pruebas con 409 y 400, edición durante el envío y contenido remoto coincidente. Incluir un caso con una huella anterior legítima para comprobar que la limpieza no rompe R6.

### R51 — Alta — Una huella antigua puede atribuirse a una versión remota posterior

**Archivo:** `Entities.kt:150-155`, `Repositories.kt:205-213, 889-904`, `Daos.kt:393-405`.

**Origen:** Introducido por este cambio.

`sent_changes` conserva identificador, contenido y familia. Falta la versión base desde la que se hizo cada intento.

`sentFromHere` acepta cualquier versión remota cuyo contenido coincida con una huella pendiente. El problema es especialmente relevante en campos con pocos estados posibles, como `checked` o `pinned`.

**Escenario concreto**

1. Android edita una receta en versión 3 y envía el título «Tarta de manzana».
2. El servidor acepta la versión 4 y se pierde la respuesta.
3. Android cambia después el título a «Tarta de pera».
4. Otra persona modifica la receta en versión 5 y posteriormente vuelve a dejar «Tarta de manzana» en versión 6.
5. Android intenta subir «Tarta de pera» con base 3 y recibe un 409.
6. La descarga de la versión 6 coincide con la huella de la versión 4.
7. Android atribuye la versión 6 a su envío original y sobrescribe el cambio posterior.

El servidor incrementa la versión de la receta al actualizarla en `RecipeEntity.java:259-264`. Una escritura enviada sobre la versión 3 no explica por sí sola la versión 6.

La prueba `ConcurrentEditSyncTest.kt:252-265` cubre una variante en la que sí llegó la confirmación y ya se habían eliminado las huellas. No cubre este escenario.

**Propuesta mínima:** guardar la versión base junto a cada huella y exigir una transición de versión compatible con la operación enviada. Invalidar las huellas que quedan obsoletas al establecer una nueva base.

Esto reduce los falsos reconocimientos. Sigue existiendo una ambigüedad cuando otra persona escribe exactamente el mismo contenido sobre la misma base y se desconoce el resultado del envío propio. Resolverla completamente exigiría información adicional del servidor.

### R52 — Alta — Se pierde un borrado posterior a una actualización REST aceptada cuya respuesta se perdió

**Archivo:** `Repositories.kt:689-724, 898-904, 1534-1565`.

**Origen:** Comportamiento anterior en las actualizaciones REST, agravado por el traslado de los borrados a la sincronización.

Las actualizaciones de despensa y notas siguen intentando primero `api.updateStockItem` y `api.updateNote`. Si se pierde la respuesta, guardan la edición en Room con la versión base anterior.

Estas peticiones REST no pasan por `rememberSent`.

**Escenario concreto**

1. Un artículo de despensa tiene cantidad 3 y versión 7.
2. Android envía mediante REST una actualización a cantidad 5.
3. El servidor la acepta y pasa a versión 8. Se pierde la respuesta.
4. El tratamiento de la excepción guarda cantidad 5 con versión `-7`.
5. La persona borra el artículo antes de otra sincronización.
6. Room conserva el borrado con versión `-7`.
7. La subida del borrado recibe un 409.
8. La descarga devuelve cantidad 5 en versión 8. No existe ninguna huella de la actualización REST.
9. `mergePulled` aplica la fila activa del servidor. El artículo reaparece.

El mismo recorrido es posible con una nota.

La prueba `ConcurrentEditSyncTest.kt:176-195` comienza directamente con filas pendientes y simula la respuesta perdida de `pushSync`. No reproduce una actualización REST aceptada cuya respuesta se pierde.

Este caso es distinto del duplicado de altas REST ya declarado.

**Propuesta mínima:** registrar también las actualizaciones REST susceptibles de quedar sin confirmación, o guardar las ediciones de despensa y notas primero en Room y subirlas mediante el mecanismo común. La segunda opción evita mantener dos mecanismos de reconciliación.

Añadir pruebas que comiencen llamando a los métodos públicos `StockRepository.update` y `FamilyNoteRepository.update`, seguidas de respuesta perdida, borrado y recuperación del 409.

### R53 — Alta — Quitar un favorito antes de que llegue la subida puede perderse incluso con los relojes sincronizados

**Archivo:** `Repositories.kt:881-885, 1089-1093, 1182-1185, 1490-1504`.

**Origen:** Caso pendiente de H25 en la solución nueva.

`unmarkedAfterwards` exige que la hora del borrado local sea posterior a la hora de actualización remota. Existe un fallo independiente del desfase entre relojes.

**Escenario concreto**

1. El servidor conserva un favorito anteriormente quitado con identificador `F1`.
2. Android vuelve a marcar la receta y crea `F2` en Room.
3. Comienza la subida de `F2`.
4. Antes de que la petición llegue al servidor, la persona quita el favorito. `F2` queda borrado con versión 0.
5. El servidor recibe la petición anterior y restaura `F1`. Su hora de actualización es posterior al borrado local.
6. Se pierde la respuesta que comunicaba la sustitución de identificador.
7. La siguiente subida intenta borrar `F2`, que el servidor desconoce.
8. La descarga devuelve `F1` activo.
9. `unmarkedAfterwards` devuelve falso por el orden de las horas. Después se elimina el borrado pendiente de `F2`.

El favorito queda marcado tanto en el móvil como en el servidor. Solo ha intervenido una persona.

El comportamiento del servidor se corresponde con `SyncService.java:917-918, 945-956`.

**Propuesta mínima:** conservar información persistente del alta de favorito en vuelo y de la acción local posterior sobre esa receta. La hora de procesamiento del servidor no permite determinar por sí sola el orden de las acciones del usuario.

Añadir una prueba que combine en la misma subida la retirada anterior a la recepción de la petición y la pérdida de la respuesta, partiendo de un favorito previamente quitado.

La distinción respecto a una nueva marca legítima de otra persona debe quedar explícita en el diseño. Si el contrato actual no permite resolver todos los casos, es necesario delimitar y documentar esa ambigüedad.

## 2. Hallazgos de validación y rendimiento

### R54 — Media — La cobertura declarada de 3.888 secuencias no coincide con el código revisado

**Archivo:** `FavoriteSyncSequencesTest.kt:43-47, 98-109, 120-135, 250-262`.

**Origen:** Discrepancia de la evidencia declarada para esta tarea.

El generador contiene seis acciones, tres estados iniciales y longitud de secuencia 3.

| Parámetro | Valor |
|---|---:|
| Acciones posibles | 6 |
| Longitud | 3 |
| Estados iniciales | 3 |
| Secuencias por estado | 216 |
| **Total** | **648** |

Las 3.888 secuencias corresponderían a longitud 4.

Las dos sincronizaciones finales de comprobación son fijas y no multiplican las combinaciones generadas.

Además, en las líneas 123-129 la pérdida de respuesta y la retirada anterior a la recepción de la petición son acciones separadas. El generador no las combina dentro de una misma petición, como requiere R53.

El servidor simulado utiliza una fecha inicial fija en `FavoriteSyncSequencesTest.kt:195, 253`, mientras que el repositorio utiliza `Instant.now()`. Esa diferencia también limita la capacidad de comprobar el orden temporal real.

**Propuesta mínima:** corregir la cifra declarada o aumentar la longitud a 4 y aportar evidencia nueva. Añadir una prueba específica de R53 con tiempos controlados, independientemente de la longitud elegida.

Debe corregirse la evidencia antes de aprobar. No considero obligatorio alcanzar exactamente 3.888 combinaciones si se documenta la cobertura real y se prueban los escenarios relevantes.

### R55 — Baja — Limpieza de huellas y contenido con coste creciente dentro de la transacción

**Archivo:** `Daos.kt:76-81, 115-120, 387-405`, `Repositories.kt:862, 873, 909-912`.

**Origen:** Introducido por este cambio.

`forgetSettled` comprueba las versiones pendientes de siete tablas mediante un `UNION ALL` que no limita las subconsultas por familia.

Además, por cada receta borrada se ejecutan cuatro operaciones sobre ingredientes y pasos. El esquema exportado no declara índices sobre `recipeId` en esas tablas.

En una descarga con muchas recetas borradas, el trabajo puede crecer considerablemente dentro de la transacción de Room. No he medido su duración ni comprobado el plan de ejecución en un dispositivo.

**Propuesta mínima:** evitar la limpieza cuando no existan huellas para la familia y agrupar el tratamiento de recetas borradas por identificadores. Medir antes de incorporar índices adicionales.

Puede pasar a una tarea posterior.

## 3. Comprobaciones favorables

### Migración de Room

La migración 4 → 5 es coherente en la revisión estática.

- `AppContainer.kt:100-103, 129-133` registra y crea la tabla nueva.
- `RecetasDatabase.kt` incluye la entidad y declara versión 5.
- `Entities.kt` y `5.json` coinciden en columnas, nulabilidad y clave primaria compuesta.
- La comparación de `4.json` con `5.json` muestra únicamente la tabla adicional y los cambios de versión e identidad del esquema.
- El punto común de apertura de la aplicación y los widgets incluye la migración.

`UpgradeSyncTest.kt:201-212, 218-233` construye una base desde el esquema exportado anterior y comprueba la conservación de una fila pendiente. Es una prueba útil de migración, aunque termina con la fila pendiente sobre la nueva base y no demuestra su confirmación final en el servidor.

No encuentro un defecto estructural en la migración actual. Las correcciones de R50 y R51 pueden requerir modificar el esquema nuevo.

### Transacciones y contenido de recetas

La lectura y escritura del favorito dentro de una misma transacción elimina la ventana concreta en la que cambiaba el identificador entre ambas operaciones.

La lectura conjunta del lote y la aplicación transaccional de las confirmaciones son apropiadas para evitar que una edición concurrente quede pisada entre la lectura de Room y su escritura.

También considero correctas las siguientes medidas revisadas:

- Excluir ingredientes de recetas borradas en `Daos.kt:57-61`.
- Retirar ingredientes y pasos al confirmar el borrado de su receta.
- Conservar los borrados de altas sin confirmar hasta conocer la respuesta del servidor.
- Excluir el contenido de recetas pendientes de borrado de las consultas de subida.

No he identificado un nuevo bloqueante específico en la corrección de H27, R35 o H37.

### Familia, sesión y cierre de la aplicación

Las nuevas operaciones de sincronización utilizan la familia capturada y conservan las comprobaciones de usuario y generación de caché dentro de las transacciones.

`sent_changes` se almacena en Room y queda incluida en `clearAllTables()`. El cierre voluntario de sesión sigue descartando los cambios pendientes, comportamiento anterior advertido en `ProfileScreen.kt:1104-1106`.

La prueba de cierre de aplicación en `RecipeSaveTest.kt:176-187` reconstruye `SyncRepository` reutilizando la misma instancia de base de datos. Demuestra que el recuerdo no depende exclusivamente de la instancia del repositorio. No equivale a matar el proceso y volver a abrir una base persistente.

No he encontrado evidencia suficiente para afirmar que este cambio introduzca una mezcla de datos entre familias. Los problemas anteriores de respuestas tardías y sustitución de sesión que constan en el sprint 6.2 mantienen su alcance independiente.

### Normalización del contenido

El orden explícito de los campos y la codificación con longitudes evitan ambigüedades ordinarias de concatenación. El redondeo a tres decimales coincide con las columnas `DECIMAL(10,3)` examinadas en el servidor.

La normalización de espacios merece una prueba adicional de caracteres Unicode, porque Kotlin `trim()` y Java `String.trim()` no tienen exactamente el mismo criterio. No he establecido un escenario ordinario de pérdida atribuible a esa diferencia que justifique otro bloqueante.

El problema principal de reconocimiento es la procedencia y vigencia de las huellas, descrito en R50 y R51.

## 4. Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Identificación del commit y rango solicitados | Correcta |
| SHA-256 de `evidencia.json` | Coincide con la huella solicitada |
| Commit y base declarados en la evidencia | Coinciden |
| Comparación del parche Android con el rango Git | 2.650 líneas en ambos y referencias de objetos coincidentes |
| Diferencias Android y backend entre el commit revisado y el `HEAD` local | Ninguna |
| `git diff --check` del rango Android | Sin incidencias |
| Recuento independiente de `tests.txt` | 331 pruebas distribuidas en 34 clases |
| Inspección de `scan.txt` | Sin bloqueantes declarados, tres URI de prueba no verificadas |
| Comparación de esquemas Room 4 y 5 | Coherente |
| Revisión de repositorios, DAO, pruebas y comportamiento del servidor | Ejecutada mediante análisis estático |

El `HEAD` local es `10f9a33`, correspondiente a la coordinación posterior. El código evaluado es el del commit solicitado.

El rango completo contiene también cambios de coordinación en `HANDOFF.md` y `.agents/review-ledger.yaml`. Los cambios de producto se limitan a Android.

## 5. Validación no ejecutada

Por la restricción expresa de solo lectura y las condiciones del encargo:

- No ejecuté Gradle, pruebas unitarias ni compilaciones.
- No reproduje los escenarios R50-R53 en un emulador. Son recorridos derivados del código revisado.
- No repetí las 22 mutaciones declaradas.
- No ejecuté Semgrep, TruffleHog ni un comprobador independiente de conformidad OWASP. Revisé la evidencia aportada, sin atribuirle una certificación adicional.
- No ejecuté pruebas en móvil real, instalación de la versión publicada 1.5.0, compilación release ni mediciones de rendimiento.
- No modifiqué archivos, ejecuté commits, lancé subagentes ni consulté informes de otros revisores de esta tarea.

## 6. Decisión de cierre

| Hallazgo | Severidad | Decisión |
|---|---|---|
| R50 | Bloqueante | Corregir antes de aprobar |
| R51 | Alta | Corregir antes de aprobar |
| R52 | Alta | Corregir antes de aprobar |
| R53 | Alta | Corregir antes de aprobar |
| R54 | Media | Corregir evidencia y cobertura antes de aprobar |
| R55 | Baja | Admisible en una tarea posterior |

Mantendría fuera de esta tarea los avisos de conflictos, R31, R33, los duplicados anteriores de altas REST, el tratamiento general de lotes inválidos e iOS, conforme al alcance indicado.

**Revisión pendiente:** segunda ronda de Codex sobre las correcciones y su evidencia actualizada. La revisión de Google Antigravity sigue siendo independiente.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

La migración y el tratamiento del contenido borrado son coherentes. La reconciliación todavía puede perder cambios propios y sobrescribir cambios ajenos. No recomiendo integrar este commit.
