Commit: 301a39341a61a0054aa89a906f5859788c5acfd1
Evidencia-SHA256: 362b942f650520ac1f7c748a590edad6000947738805168301ffd8e1fa315602
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-cambios-descartados` · Ronda 1 de 3.

**Impiden aprobar R180, R181, R182 y R183.** R184, R185 y R186 pueden quedar para una tarea posterior, con las limitaciones indicadas.

La migración 5→6 y la escritura campo a campo de R112 son correctas por inspección estática. La persistencia de los avisos comparte la transacción de cada página. Los problemas principales están en la identidad de los avisos, su presentación durante los cambios de familia y la dependencia del orden de las páginas.

## 1. Hallazgos

| ID | Severidad | Hallazgo | Impide aprobar |
|---|---|---|---|
| R180 | Alta | El diálogo puede conservar avisos de la familia anterior | Sí |
| R181 | Alta | «Entendido» puede confirmar una lista distinta de la representada | Sí |
| R182 | Alta | El DAO puede borrar un aviso posterior del mismo elemento | Sí |
| R183 | Media | La paginación puede producir avisos incorrectos al borrar listas | Sí |
| R184 | Media | El borrado en cascada puede avisar de altas que ya habían llegado | No |
| R185 | Media | Los cambios pendientes sin versión base pueden desaparecer sin aviso | No |
| R186 | Baja | Falta una prueba de reversión conjunta del aviso y la descarga | No |

Las rutas siguientes son relativas a `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`, salvo las pruebas, que pertenecen al directorio equivalente de `src/test/java/`.

### R180 — Alta — El diálogo puede conservar avisos de la familia anterior

**Ubicación**

- `data/repository/Repositories.kt:386-390,824-826`
- `ui/RecetasViewModel.kt:409-422,941-942`
- `ui/RecetasApp.kt:449-453`

**Introducido en este cambio.**

La consulta SQL restringe correctamente los avisos por `familyId`. Sin embargo, el flujo que alimenta la pantalla mantiene el último resultado hasta que la consulta de la familia nueva emite otro.

`flatMapLatest` cancela la observación anterior, pero al pasar directamente de una familia a otra no emite una lista vacía. El `StateFlow` conserva el valor anterior. `MainShell` tampoco comprueba que los avisos recibidos pertenezcan a la familia activa.

**Escenario concreto**

1. La familia A tiene un aviso pendiente con el título de una nota.
2. El ViewModel recibe esa lista.
3. Cambia la familia activa a B, por ejemplo durante la actualización de las familias disponibles.
4. Mientras Room resuelve la consulta de B, el estado publicado todavía contiene el aviso de A.
5. El diálogo puede mostrar el título de A dentro del contexto de B.

La ventana depende de la planificación de las corrutinas y de Compose. No he reproducido su duración en un dispositivo.

La prueba `DiscardedChangeTest.kt:148-154` consulta directamente el DAO de otra familia. Demuestra el filtro SQL, pero no la transición del estado que consume la pantalla.

**Propuesta mínima**

- Filtrar la lista que se representa contra el identificador de familia activo.
- Vaciar la emisión al cambiar de familia mientras llega la nueva consulta.
- Añadir una prueba A→B con la primera emisión de B retrasada y otra de cierre y reapertura de sesión.

El diálogo no debe representar ni confirmar avisos de A desde que B sea la familia activa.

### R181 — Alta — «Entendido» puede confirmar una lista distinta de la representada

**Ubicación**

- `ui/RecetasApp.kt:450-452`
- `ui/DiscardedChangesDialog.kt:18-29`
- `ui/RecetasViewModelTest.kt:463-485`

**Introducido en este cambio.**

La lista se obtiene mediante una propiedad delegada de Compose y se vuelve a leer dentro de la función de confirmación.

```kotlin
val discardedChanges by viewModel.discardedChanges.collectAsState()
if (discardedChanges.isNotEmpty()) {
    DiscardedChangesDialog(discardedChanges) {
        viewModel.acknowledgeDiscarded(discardedChanges)
    }
}
```

La lectura del delegado dentro de la función ocurre al ejecutarla. Puede devolver un valor posterior al utilizado para construir el diálogo.

**Escenario concreto**

1. El diálogo representa el aviso A.
2. La sincronización añade B.
3. El estado observado pasa a contener A y B antes de completarse la recomposición que representa B.
4. La persona pulsa el botón que veía con A.
5. La función puede entregar A y B al ViewModel.

La prueba nueva del ViewModel conserva explícitamente una variable `shown` antes de modificar el flujo. Ese comportamiento es precisamente el que falta garantizar en el punto de llamada de producción.

**Propuesta mínima**

Capturar una lista ordinaria durante la composición y utilizar esa misma referencia para el contenido y la confirmación.

```kotlin
val shown = discardedChanges
if (shown.isNotEmpty()) {
    DiscardedChangesDialog(shown) {
        viewModel.acknowledgeDiscarded(shown)
    }
}
```

Aplicar previamente el filtro de familia de R180.

Añadir una prueba que conserve la función de confirmación de la representación anterior, cambie el estado y compruebe qué lista recibe el ViewModel al invocar aquella función.

### R182 — Alta — El DAO puede borrar un aviso posterior del mismo elemento

**Ubicación**

- `data/local/Entities.kt:172-179`
- `data/local/Daos.kt:411-418`
- `data/repository/Repositories.kt:915-917,984`
- `data/repository/DiscardedChangeTest.kt:181-193`

**Introducido en este cambio.**

La clave primaria del aviso es el identificador del elemento. La operación de confirmación compara únicamente ese identificador y la clase de descarte.

```sql
DELETE FROM discarded_changes
WHERE id = :id AND `change` = :change
```

Dos descartes sucesivos del mismo elemento y de la misma clase resultan indistinguibles para esta operación.

**Escenario concreto**

1. Se muestra un aviso `EDIT` del artículo `s-1`, llamado «Leche».
2. Antes de ejecutarse el borrado correspondiente a esa confirmación, llega otro descarte de `s-1`, también `EDIT`, ahora llamado «Leche entera».
3. `upsertAll` sustituye el registro anterior.
4. La confirmación antigua encuentra el mismo `id` y `change`.
5. Borra el aviso nuevo, cuyo texto no se había confirmado.

También puede ocurrir cuando los dos avisos tienen exactamente el mismo nombre y motivo.

La prueba de `DiscardedChangeTest.kt:181-193` cambia `EDIT` por `EDIT_OF_DELETED`. Esa variante sí queda protegida por el SQL existente. Falta la variante con el mismo motivo.

Además, la consulta de borrado carece de `familyId` y `kind`, aunque la observación sí está restringida por familia.

**Propuesta mínima**

Dar a cada nueva incidencia una identidad o revisión propia, manteniendo la agrupación de avisos pendientes por elemento si se desea.

La confirmación debe comparar la familia, el elemento y la identidad de la incidencia representada. Un identificador de incidencia generado al registrar un descarte permite distinguir incluso dos avisos con idéntico texto.

Actualizar conjuntamente la entidad, la migración 5→6, `6.json` y las pruebas. Todavía no se ha publicado esta versión de Android.

Añadir pruebas de un segundo `EDIT` con nombre diferente y con nombre idéntico.

### R183 — Media — La paginación puede producir avisos incorrectos al borrar listas

**Ubicación**

- `data/repository/Repositories.kt:857-863,1077-1101`
- `data/repository/DiscardedChangeTest.kt:76-85,114-128,252-256`
- Referencia de contrato existente: `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:172-177,188-213`

**Introducido en este cambio en la generación de avisos.** La paginación independiente de las colecciones ya existía.

Si la lista y sus productos llegan juntos, primero se procesa el borrado de la lista y se resuelven sus productos pendientes. Así se evita generar avisos individuales por esos productos.

Esa propiedad desaparece cuando los productos llegan antes que su lista.

El servidor obtiene segmentos independientes de listas y productos. El cursor global toma el mínimo de los segmentos truncados. Por tanto, es posible recibir un producto borrado antes que la lista que provocó su borrado.

**Escenario concreto**

1. Hay un producto editado localmente.
2. Otra persona borra la lista completa y el servidor borra sus productos en cascada.
3. La recuperación de un conflicto recibe primero el producto borrado.
4. `mergePulled` descarta la edición y `items.discarded` registra un aviso individual de producto.
5. Una página posterior trae la lista borrada. El producto ya ha quedado confirmado como borrado y ha dejado de estar pendiente.
6. Puede quedar únicamente el aviso del producto, cuando con una sola página se habría generado el aviso de la lista.

Hay una variante especialmente problemática si también se borró la lista aquí después de editar el producto. Si llega primero el producto, se puede registrar un aviso aunque ambas personas hayan terminado borrando la lista. El procesamiento posterior de la lista no retira ese aviso.

Las pruebas específicas de `DiscardedChangeTest` construyen respuestas con `hasMore = false`. La prueba paginada de `RecipeSaveTest.kt:437-456` cubre otro escenario.

**Propuesta mínima**

Conservar la relación entre el aviso del producto y su lista durante la reconciliación.

- Comprobar el estado local de la lista antes de emitir un aviso individual.
- Al confirmar el borrado del padre, consolidar los avisos correspondientes a sus productos.
- Garantizar el mismo resultado final con padre e hijos juntos, separados y en orden inverso.
- Probar también el borrado coincidente en ambos dispositivos.

La solución debe mantener la atomicidad por página y tolerar interrupciones entre páginas.

### R184 — Media — El borrado en cascada puede avisar de altas que ya habían llegado

**Ubicación**

- `data/repository/Repositories.kt:224-228,944-950,1086-1090`
- `data/repository/DiscardedChangeTest.kt:100-110`

**Introducido en este cambio.**

`discardedBy` excluye correctamente un alta local con versión cero que no ha vuelto a editarse.

La detección de contenido perdido al borrar una receta o una lista utiliza un criterio más amplio. Basta con encontrar contenido pendiente, sin comprobar si el servidor también devuelve ese contenido borrado y si se había vuelto a editar.

**Escenario concreto**

1. Se crea un producto en una lista existente.
2. El servidor recibe el alta, pero se pierde la respuesta.
3. El producto conserva localmente `syncVersion = 0` y `createdAt == updatedAt`.
4. Otra persona borra la lista.
5. La descarga devuelve la lista y el producto borrados.
6. Se genera `EDIT_OF_DELETED` para la lista porque existe un producto pendiente.

El alta había llegado completa y no había una edición posterior. Aplicado directamente al producto, `discardedBy` habría descartado el aviso.

Lo mismo puede ocurrir con ingredientes y pasos.

**Propuesta mínima**

Distinguir entre contenido local que nunca llegó y contenido cuya presencia en la descarga demuestra que llegó sin modificaciones posteriores.

No excluir indiscriminadamente todas las altas de versión cero. Eso silenciaría la pérdida real de un producto o ingrediente creado sin red que nunca llegó al servidor.

Añadir ambos escenarios como pruebas contrapuestas.

**Puede aplazarse.** Es un falso positivo condicionado a la pérdida de respuesta y al borrado posterior. No provoca una pérdida adicional de contenido.

### R185 — Media — Los cambios pendientes sin versión base pueden desaparecer sin aviso

**Ubicación**

- `data/repository/Repositories.kt:97-109,159-164,260-264,282-284`
- `core/AppContainer.kt:118-125`
- `data/repository/UpgradeSyncTest.kt:167-180`

**Comportamiento de sincronización anterior. Cobertura incompleta del aviso nuevo.**

La rama que registra el descarte de un borrado remoto sin versión base se limita a `local.syncVersion == 0L`.

Las filas con `UNRESOLVED_SYNC_VERSION` también tienen una base nula. Pueden representar copias antiguas o ediciones propias pendientes. Cuando gana el servidor en la rama siguiente, se devuelve directamente `remote`, sin pasar por `replaced`.

**Escenario concreto**

El propio `UpgradeSyncTest.kt:169-180` prepara dos artículos con cantidad local modificada. Otra persona ha cambiado uno posteriormente y ha borrado el otro.

La prueba comprueba que gana el servidor y que no se vuelve a subir la copia local. No comprueba ningún aviso. En ambas ramas puede desaparecer la edición sin que se registre un descarte.

También merece una prueba específica la edición sin red de una lista o producto todavía marcado con `LEGACY_SYNC_VERSION`, que `dirtyVersion` convierte en su equivalente negativo.

**Propuesta mínima**

Documentar y probar el tratamiento de los pendientes heredados separadamente de las altas actuales. Registrar un descarte cuando pueda determinarse que existió una edición propia, sin convertir todas las copias antiguas en falsos positivos.

**Puede aplazarse** al trabajo específico de actualización y compatibilidad. Parte de la información necesaria para distinguir una copia de una edición ya faltaba en las versiones anteriores. No atribuyo esa pérdida de información a este commit.

### R186 — Baja — Falta una prueba de reversión conjunta del aviso y la descarga

**Ubicación**

- `data/repository/Repositories.kt:797-799,904-985`
- `data/repository/SyncRepositoryTest.kt:659-669`
- `data/repository/DiscardedChangeTest.kt:62-193`

**Reserva de cobertura del cambio nuevo.**

La implementación de producción utiliza `RoomTransactor` y ejecuta la escritura de los avisos dentro de la misma transacción que los datos descargados.

La prueba anterior de transacción comprueba la lectura y escritura de listas. Los nuevos tests con Room comprueban resultados satisfactorios. Ninguno de los que he localizado fuerza un fallo al persistir los avisos y comprueba la reversión de los cambios previos de esa página.

**Propuesta mínima**

Añadir una prueba con Room que provoque un fallo controlado al insertar en `discarded_changes` y comprobare que:

- permanece la versión local pendiente;
- no queda aplicada parcialmente la página;
- no se registra el aviso;
- no avanza el cursor.

**Puede aplazarse.** El límite transaccional actual es correcto por inspección.

## 2. Comprobación de las ramas de `mergePulled`

| Rama | Resultado de la revisión |
|---|---|
| Sin pendiente local | Correcta. No genera aviso. |
| Versión remota igual a la base | Correcta. Conserva el pendiente. |
| Alta local intacta y borrado remoto | Correcta en `discardedBy`. Reserva R184 en cascadas. |
| Alta local editada y borrado remoto | Correcta. Registra `EDIT_OF_DELETED`. |
| Borrado coincidente | Correcta para la misma fila. Reserva R183 en listas paginadas. |
| Contenido equivalente | Correcta mediante `contentDigest()`. |
| Alta local editada sobre versión remota 1 | Conserva la edición sobre la base conocida. |
| Respuesta propia perdida identificada por `sentFromHere` | Conserva la edición posterior. |
| Conflicto durante descarga protegida | Conserva el pendiente y evita adelantar el cursor. |
| Recuperación con contenido diferente | Registra el descarte. |
| Pendientes heredados sin base | Reserva R185. |
| Favoritos | Excluidos de los avisos conforme a la decisión de diseño. |

No he encontrado una regresión nueva en la decisión de qué versión de cada fila gana. Las reservas afectan principalmente a cómo se comunica el resultado.

## 3. Migración, sesión y edición por campos

### Room 5→6

**Favorable por inspección estática.**

La comparación entre `5.json` y `6.json` muestra únicamente la nueva tabla, el incremento de versión y los cambios de identidad de Room.

- Las cinco columnas son `TEXT NOT NULL`.
- La clave primaria coincide entre entidad, migración y esquema exportado.
- `AppContainer.kt:99-102` registra la migración en la apertura compartida.
- Se conserva la cadena de migraciones anteriores.
- La prueba de `DiscardedChangeTest.kt:197-217` crea la base desde el esquema 5, inserta un registro previo en `sent_changes`, abre la base mediante el código de producción y comprueba su conservación.

La prueba no representa una actualización completa desde una instalación real de la 1.5.0.

Si se corrige R182 mediante una nueva columna, habrá que volver a comprobar la correspondencia de los tres artefactos.

### Atomicidad y cierre de sesión

**Favorable en persistencia, con R180 pendiente en presentación.**

- `AppContainer.kt:80-83` entrega el transactor real al repositorio.
- `Repositories.kt:797-799` utiliza `database.withTransaction`.
- `Repositories.kt:909-911` comprueba la sesión dentro de la transacción.
- `Repositories.kt:984` inserta los avisos antes de salir de ella.
- `RecetasViewModel.kt:243-269` mantiene el mecanismo existente de invalidación y vaciado de Room.
- La tabla nueva pertenece a `RecetasDatabase`, por lo que queda incluida en `clearAllTables()`.

No he encontrado una ruta nueva que conserve deliberadamente los avisos en Room tras un vaciado satisfactorio.

La atomicidad es por página. Una página ya confirmada permanece si falla la siguiente, coherentemente con el diseño existente.

### R112 — Escritura de ingredientes y pasos

**Resuelto por inspección estática y respaldado por las pruebas aportadas.**

`Repositories.kt:325-359,645-685` separa la modificación del contenido del cambio de posición.

Los ingredientes conservan independientemente nombre y nota. Cantidad y unidad se comparan y escriben juntas. Los pasos conservan independientemente instrucción y temporizador.

La implementación mantiene el tratamiento anterior de filas añadidas, eliminadas, reordenadas y recibidas mientras el formulario estaba abierto.

Las pruebas de `RecipeSaveTest.kt:682-725` comprueban valores finales en el servidor simulado después de modificaciones concurrentes sobre campos diferentes. También cubren específicamente la combinación peligrosa de cantidad y unidad.

No he encontrado un hallazgo adicional en R112.

### R33, R160 y R161

- **R33:** se mantiene la decisión anterior de conservar el contenido editado cuando el servidor rechaza el borrado de la receta. No requiere cambio en esta ronda.
- **R160:** resuelto. `NewItemFormsRenderTest.kt:78-83` utiliza expectativas literales independientes de las constantes de producción.
- **R161:** resuelto. `FavoriteSyncSequencesTest.kt:145-154` reproduce la secuencia concreta de cinco pasos desde `REMOVED` y comprueba el resultado de la identificación de la marca pendiente.

## 4. Validación

### Ejecutada personalmente

| Comprobación | Resultado |
|---|---|
| Inspección del rango `889fca97..301a3934` | Realizada |
| Comparación de Android entre el commit revisado y `HEAD` | Sin diferencias |
| Verificación SHA-256 de `evidencia.json` | Coincide |
| Verificación SHA-256 de la evidencia versionada | Coincide |
| Correspondencia del commit, base y ámbito con el registro | Correcta |
| Comparación de esquemas Room 5 y 6 | Realizada |
| Revisión de código de producción y pruebas afectadas | Realizada |
| Contraste con la paginación existente del servidor | Realizado |
| Recuento independiente de `tests.txt` | 40 suites, 438 pruebas |
| `git diff --check 889fca97..301a3934` | Código de salida 0 |
| Consulta de las tres colas de revisión | Realizada |
| Validador `--authorship` | Inconcluso por `EPERM` al crear un directorio temporal |

### Evidencia aportada por el implementador

- `evidencia.json` registra `gradle testDebugUnitTest --rerun-tasks` con código de salida 0.
- `tests.txt` registra 438 pruebas, ninguna omitida y ningún fallo o error.
- `scan.txt` registra cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún bloqueante registrado.
- La compilación de depuración y las 38 pruebas de mutación constan en el encargo. No he reproducido esas ejecuciones.

Esos resultados son compatibles con los hallazgos de esta revisión. Las pruebas actuales no ejercitan todas las intercalaciones temporales descritas.

### No ejecutada personalmente

- Gradle, compilación y pruebas Android, conforme a la instrucción expresa.
- Robolectric, emulador y dispositivo físico.
- Actualización desde una instalación real de la 1.5.0.
- Compilación release.
- Semgrep, TruffleHog y mutaciones.
- Comprobación automatizada adicional de cumplimiento OWASP. El comprobador específico no está disponible en esta sesión. No declaro un PASS.
- Validación completa de autoría, por la restricción de escritura temporal indicada.

No se han modificado archivos, creado commits ni lanzado subagentes.

## 5. Condiciones para la ronda 2

Para emitir un veredicto favorable necesito comprobar:

1. **R180.** El diálogo deja de mostrar avisos de la familia anterior inmediatamente al cambiar de contexto.
2. **R181.** La confirmación utiliza la lista concreta empleada para representar el diálogo.
3. **R182.** Una confirmación anterior no elimina una incidencia posterior, incluso con el mismo identificador, nombre y motivo.
4. **R183.** El resultado de los avisos de listas y productos es independiente del reparto entre páginas.
5. Evidencia Android actualizada y vinculada al nuevo commit, incluyendo las regresiones anteriores y cualquier modificación del esquema.

R184, R185 y R186 quedan como reservas aplazables. No reabro los residuos de `HANDOFF.md`, el sprint 2.3c ni las decisiones sobre iOS.

**Revisiones pendientes:** nueva ronda de Codex tras las correcciones y revisión independiente de Google Antigravity según el registro consultado.

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

**Cierre de la ronda 1:** cuatro hallazgos que requieren corrección y tres reservas aplazables. La tarea permanece sin aprobar.
