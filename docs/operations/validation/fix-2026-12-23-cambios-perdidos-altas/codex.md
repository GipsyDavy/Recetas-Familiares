Commit: f2431e45a37d61ceee431659ce4f0f265d66dab4
Evidencia-SHA256: 75c46dbcd9bc13d0564613bd0cfeb9f50b471b5be1d92b41730a6be2d4550ee3
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-cambios-perdidos-altas`  
**Ronda:** 2 de 3.  
**Ámbito:** corrección de Android, rango completo desde `aea0fb2`.

**Impiden aprobar R90 y R91.** Ambos permiten descartar cambios de otra persona después de una respuesta perdida. R92 es anterior a esta tarea y puede tratarse por separado.

Los hallazgos proceden de análisis estático del código y del orden de las operaciones. No he ejecutado reproducciones dinámicas.

## 1. Hallazgos

### R90 — Alta — Reenviar una marca cuya respuesta se perdió puede recuperar un favorito que otra persona quitó después

**Ubicación**

- `Repositories.kt:914-924`, `952-958`, `1148-1152`, `1562-1575`.
- `SyncService.java:912-919`, `945-956`.
- `FavoriteSyncSequencesTest.kt:100-116`, `147-154`.

**Origen.** La combinación de identificadores locales nuevos y recuperación del favorito existente ya era posible en la vía offline anterior. La nueva implementación generaliza esa vía y conserva una laguna en la reconciliación de respuestas perdidas.

**Escenario concreto**

1. El servidor y Android conocen el favorito `F`, retirado en v2.
2. A vuelve a marcar la receta. Android crea `G`, con versión 0.
3. `remarkedFavorites` registra que la operación sobre `G` puede producir la versión 3.
4. El servidor encuentra `F` por familia y receta, lo recupera en v3 y devuelve también el descarte de `G`.
5. Se pierde la respuesta. Android conserva `G` activo y pendiente.
6. B descarga el favorito y lo quita. El servidor conserva `F` borrado en v4.
7. A vuelve a sincronizar sin haber tocado el favorito.
8. Android reenvía `G` con `baseSyncVersion = 0`.
9. El servidor busca primero por `G`. Como ese identificador nunca se guardó, no aplica `requireNoConflict` sobre `F`.
10. La búsqueda posterior por receta encuentra `F` borrado en v4 y lo recupera en v5.

**Resultado:** desaparece la retirada posterior de B. El servidor y Android terminan con el favorito marcado.

No requiere desfase de relojes, una respuesta falsa ni una colisión de identificadores.

La versión base 0 corrige el caso de R80 con el mismo identificador. En este recorrido, el identificador comprobado y el que termina modificándose son distintos.

Además, `unmarkedAfterwards` solo interviene cuando existe una retirada local pendiente. Aquí `G` sigue activo, de modo que tampoco resuelve el caso una descarga previa por sí sola.

**Propuesta mínima**

Antes de reenviar una marca pendiente con una recuperación anterior de resultado incierto, reconciliarla con el favorito conocido de la misma receta y su versión esperada.

Cuando se conoce que la operación podía producir v3 y el servidor ya presenta la retirada v4, descartar la marca local correspondiente sin volver a restaurarla.

Conservar la distinción entre esa operación antigua y una nueva marca deliberada de A.

**Prueba necesaria**

Extender las secuencias de favoritos con el estado inicial `REMOVED` y una retirada posterior de otra persona:

```text
A marca → subida aceptada → respuesta perdida
→ B quita → A sincroniza dos veces
```

Comprobar el resultado borrado en v4, ausencia de pendientes y ausencia de una restauración adicional. Repetir con descarga previa al reintento.

La prueba generativa actual introduce `server.markAgain()` como intervención final de otra persona. No introduce la operación inversa.

**Impide aprobar.**

### R91 — Media — La corrección de H83 depende de que el borrado de la receta llegue antes que su nota

**Ubicación**

- `Repositories.kt:233-240`, `884-904`, `1051-1067`.
- `Daos.kt:341-346`.
- `SyncService.java:147-159`, `181-198`, `1003-1019`.
- `FamilyNoteEntity.java:138-145`, `156-159`.
- `ConcurrentEditSyncTest.kt:479-502`.

**Origen.** El mecanismo de reconocimiento mediante `sent_changes` pertenece al rango revisado. La corrección de esta ronda resuelve el caso en que la receta y la nota llegan juntas, pero deja abierta su variante paginada.

**Escenario concreto**

1. A tiene una receta en v3 y una nota asociada en v3.
2. A edita la nota y borra la receta.
3. El lote envía la nota sin receta. El servidor confirma ambos cambios en v4, pero se pierde la respuesta.
4. El reenvío recibe 409.
5. La descarga de recuperación contiene suficientes recetas modificadas anteriormente para que el borrado de esta receta quede en la segunda página. La nota v4, sin receta, llega en la primera.
6. En esa primera página, `detachFromDeletedRecipes` todavía no puede separar la nota local porque el borrado de la receta sigue pendiente.
7. `sentFromHere` reconoce correctamente la nota remota. Sin embargo, la comparación de contenido detecta una diferencia en `recipeId` y conserva la nota local como pendiente en −4.
8. La segunda página confirma el borrado de la receta. Ahora se separa la nota local.
9. Si la nota v4 vuelve a aparecer en esa página, `base == remote.syncVersion` conserva el pendiente. Si no reaparece, también sigue pendiente.
10. El reintento sube otra vez la misma nota y genera v5.

La paginación del servidor permite este orden. Limita las colecciones por separado y calcula después el cursor global.

**Impacto**

Se produce una escritura redundante incluso cuando A no realizó ninguna edición posterior. Si B descargó v4 y editó la nota sin conexión, su cambio puede perder contra esa v5 artificial.

Es el mismo tipo de consecuencia que motivó H81 en la compra.

**Propuesta mínima**

Al confirmar el borrado de la receta y separar una nota pendiente, comprobar si su contenido resultante coincide con la versión remota que ya se había reconocido como propia.

Si coincide, consolidarla sin generar otra edición pendiente. Si hay una edición posterior real, conservarla.

La solución debe mantener la protección de R71 cuando el servidor rechaza el borrado de la receta.

**Prueba necesaria**

Ampliar `ConcurrentEditSyncTest.kt:481` con dos páginas:

- Primera página con la nota v4 sin receta y el borrado de la receta todavía ausente.
- Segunda página con la receta borrada, repitiendo la nota v4 en una variante y omitiéndola en otra.

Exigir dos intentos de subida en total, nota confirmada en v4 y cola vacía.

**Impide aprobar** por la posibilidad de provocar un conflicto evitable que descarte una edición ajena.

### R92 — Media — Las respuestas tardías de los listados pueden repoblar Room después del cierre de sesión

**Ubicación**

- `Repositories.kt:547-565`, `689-693`.
- `RecetasViewModel.kt:239-265`, `674-699`.
- `SessionStore.kt:126-147`.

**Origen.** Anterior a esta tarea. He contrastado las implementaciones de `saveUnlessPending` y `StockRepository.refresh` de `aea0fb2`. La ausencia de comprobación de generación ya existía.

**Escenario concreto**

1. Una sesión inicia una petición de recetas o despensa.
2. El usuario cierra sesión mientras la respuesta está en vuelo.
3. `wipeLocalCaches` invalida la generación, vacía Room y termina correctamente.
4. Llega la respuesta anterior.
5. `saveUnlessNewer` o `StockRepository.refresh` encuentran la base vacía y guardan las filas anteriores.

`unlessNewerHere` protege versiones y cambios pendientes, pero no identifica la sesión que originó la petición.

Esto contradice la expectativa de privacidad expresada en `RecetasViewModel.kt:254-258`. No he demostrado que esas filas lleguen a mostrarse a otra familia ni afirmo que exista una exposición efectiva entre cuentas.

**Propuesta mínima**

Capturar usuario y generación de caché antes de la petición y comprobarlos dentro de la transacción que guarda el listado, siguiendo el criterio de `applyPullPage`.

Añadir una prueba de respuesta retenida hasta después del vaciado.

**Puede ir a una tarea posterior**, preferentemente dentro del trabajo de sesión y caché del sprint 6.2. No lo considero una regresión introducida por esta corrección.

## 2. Estado de los hallazgos de la ronda 1

| Hallazgo | Estado | Comprobación |
|---|---|---|
| R80 | **Resuelto en su escenario original** | Las altas y retiradas locales envían base 0. `mergePulled` elimina la excepción de favoritos y `unmarkedAfterwards` excluye el mismo identificador. R90 afecta al identificador sustituido y a la operación inversa. |
| R81 | **Resuelto** | `findUnconfirmed` incluye ingredientes y pasos de recetas cuyo borrado sigue pendiente. La selección de la subida continúa excluyéndolos hasta resolver el borrado. |
| R82 | **Resuelto** | `edited` y `asShown` reconocen la normalización introducida por los formularios. La prueba incluye U+00A0 y cambios remotos intermedios. |
| R83 | **Resuelto** | `renameList` conserva el nombre actual cuando el formulario no cambió y evita el `upsert` redundante. |
| R84 | **Resuelto** | La igualdad de contenido de un alta pendiente permite aceptar la copia remota sin una segunda escritura. |
| H80 | **Resuelto en su escenario original** | Coincide con R80. La corrección protege la marca posterior con el mismo identificador. |
| H81 | **Resuelto** | La compra acepta el alta idéntica confirmada sin generar v2. |
| H82 | **Parcialmente resuelto** | Corregidos `renameList` y las precisiones del relevo sobre favoritos y 1.5.0. Permanece el desfase documental de `docs/roadmap.md`, fuera de las rutas asignadas. |
| H83 | **Parcialmente resuelto** | Corregidos el recorte de formularios y la separación de notas cuando el borrado ya está disponible. Quedan la variante paginada de R91 y el residuo Unicode declarado. |

## 3. Comprobaciones del rango completo

### Reconocimiento de cambios propios

`Repositories.kt:174-198` construye la huella con orden explícito de campos, longitud prefijada y representación separada de valores nulos.

He comprobado que:

- La huella de las notas incluye `recipeId`.
- Las cantidades se redondean a tres decimales con `HALF_UP`.
- El recorte de caracteres hasta U+0020 reproduce `String.trim()` de Java.
- El orden de serialización JSON no interviene en la comparación.
- La separación por longitud evita que dos distribuciones distintas de texto entre campos produzcan la misma concatenación ordinaria.

Permanecen dos límites conocidos:

1. Una petición que nunca llegó y una escritura ajena idéntica sobre la misma versión son indistinguibles con el contrato actual.
2. Una cadena opcional formada exclusivamente por determinados espacios Unicode, como U+3000, puede convertirse en `null` mediante `String.isBlank()` del servidor y conservar otra representación en la huella local.

El segundo corresponde al residuo de H83. Puede abordarse posteriormente.

### Ciclo de vida de `sent_changes`

He contrastado `Repositories.kt:937-958`, `1183-1199`, `1250-1252` y `Daos.kt:405-431`.

- El registro se realiza antes de enviar.
- La inserción con `IGNORE` distingue registros nuevos de intentos anteriores.
- Ante un rechazo HTTP 4xx se retiran los registros nuevos de ese intento.
- Los registros anteriores cuya respuesta continúa siendo incierta se conservan.
- Una excepción de transporte mantiene la información necesaria para reconciliar.
- `forgetSettled` elimina registros de filas que han dejado de estar pendientes durante la aplicación de páginas.
- Los favoritos locales de versión 0 reciben tratamiento específico para permitir la reconciliación del identificador sustituido.

La limpieza puede demorarse hasta una descarga posterior cuando el ACK ya se guardó y la descarga se interrumpe. No he identificado una pérdida adicional causada exclusivamente por ese retraso.

R90 muestra que registrar la versión esperada de una marca resulta insuficiente mientras una marca activa pendiente pueda reenviarse sin consultar esa información.

### Conflictos 409 y 400

La recuperación tras 409 conserva los cambios para los que la versión remota sigue siendo la base conocida y reconoce las ediciones propias cuya respuesta se perdió.

También he comprobado:

- La búsqueda desde el principio cuando la descarga incremental no explica el 409.
- El segundo intento limitado después de recuperar el conflicto.
- La descarga protegida tras 400.
- El reintento tras 400 únicamente cuando cambia el lote.
- La separación temporal de las notas asociadas a recetas cuyo borrado aún puede rechazarse.

R81 queda corregido en este recorrido. R91 afecta a la recuperación paginada tras 409.

### Transacciones, sesión y cierre de la aplicación

La lectura del lote, la aplicación de páginas y la reconciliación de ACK utilizan transacciones. Las llamadas HTTP quedan fuera de ellas.

La lectura y modificación de favoritos dentro de la misma transacción elimina la ventana original de H25 entre identificar el favorito y retirarlo.

Las comprobaciones de usuario y generación protegen las respuestas de `SyncRepository`. Los listados independientes conservan la excepción descrita en R92.

`NonCancellable` protege frente a cancelaciones cooperativas durante el registro, envío y tratamiento de la respuesta. La terminación del proceso sigue dependiendo de la persistencia previa en Room y de la reconciliación posterior.

Permanece el riesgo declarado de dejar cambios pendientes al cerrar sesión o cambiar de familia antes de completar la subida.

### Migración Room 4 → 5

**Coherente en la inspección estática.**

He comparado directamente los esquemas exportados `4.json` y `5.json` con `AppContainer.kt:102,129-132` y `RecetasDatabase.kt:6-35`.

La única tabla añadida es `sent_changes`:

| Columna | Tipo SQLite | Nulabilidad |
|---|---|---|
| `id` | TEXT | NOT NULL |
| `resultVersion` | INTEGER | NOT NULL |
| `content` | TEXT | NOT NULL |
| `familyId` | TEXT | NOT NULL |

La clave primaria compuesta `(id, resultVersion, content)` coincide con la migración y el esquema exportado. No aparecen modificaciones destructivas de las tablas anteriores.

`UpgradeSyncTest.kt:201-233` construye una base desde el esquema exportado de la versión 4, la abre mediante `AppContainer.openDatabase` y comprueba la conservación de una edición pendiente ante una respuesta perdida posterior a la actualización.

Esta prueba aporta evidencia de migración desde el esquema anterior. Sigue pendiente verificar la actualización sobre una instalación real de la 1.5.0.

### Rendimiento

Mantengo R66 como mejora posterior.

- `sentFromHere` filtra los registros enviados para cada fila candidata.
- `unmarkedAfterwards` combina búsquedas sobre favoritos pendientes y registros enviados.
- `remarkedFavorites` consulta los favoritos retirados por cada nueva marca.
- `forgetSettled` consulta ocho conjuntos de identificadores pendientes.
- `findUnconfirmed` amplía las filas leídas durante cada página de descarga.

Hay margen para agrupar las huellas en memoria por identificador y versión. No dispongo de mediciones que justifiquen exigir índices adicionales o una nueva migración en esta ronda.

## 4. Valor de las pruebas aportadas

| Evidencia | Qué demuestra | Límite |
|---|---|---|
| `ConcurrentEditSyncTest.kt:1187-1209` | Protección de la marca posterior con el mismo identificador. | No cubre R90. |
| `FavoriteSyncSequencesTest.kt:100-154` | Siete operaciones, longitud tres, tres estados iniciales y dos modalidades de intervención. | La intervención ajena final siempre termina marcando. |
| `RecipeSaveTest.kt:435-457` | Conservación de ingredientes y pasos tras rechazar el borrado, con distintas modalidades de descarga. | Utiliza un servidor simulado. |
| `ConcurrentEditSyncTest.kt:604-622` | Recuperación de lista y producto idénticos en v1 sin una tercera subida. | No reproduce un servidor real. |
| `ConcurrentEditSyncTest.kt:721-756` | Renombrado sin cambios y normalización de formularios antiguos. | Cobertura dirigida a los casos concretos. |
| `ConcurrentEditSyncTest.kt:481-502` | Separación de la nota confirmada sin escritura redundante cuando llega junto al borrado. | Falta el orden paginado de R91. |
| `UpgradeSyncTest.kt:201-233` | Apertura del esquema 4 y conservación de pendientes. | No equivale a actualizar una instalación publicada. |

El generador representa **343 secuencias por estado inicial y modalidad**, para un total de **2.058 recorridos** distribuidos en seis pruebas.

La cifra es coherente con el código. Su cobertura no permite concluir que se hayan agotado los órdenes posibles de interacción entre dos personas.

## 5. Validación ejecutada

- Comprobación del commit solicitado y del rango mediante Git.
- Comparación con `02c28a5` y con la base `aea0fb2`.
- Comprobación de que el código de Android y backend del árbol consultado coincide con el commit revisado.
- Verificación SHA-256 de `evidencia.json`. Coincide con la huella solicitada.
- Lectura de la evidencia Android, con código de salida 0 y duración declarada de 157.452 ms.
- Recuento independiente de `tests.txt`: **381 pruebas en 34 clases**, sin omisiones, fallos ni errores declarados.
- Lectura de `scan.txt`: Semgrep sin hallazgos y TruffleHog con tres coincidencias no verificadas en ejemplos y pruebas.
- Comparación directa de los esquemas exportados de Room.
- `git diff --check` sobre Android sin incidencias.
- Consulta de las tres colas de revisión con Node 24.24.0.

El validador `--authorship` no terminó. El entorno rechazó la creación de su directorio temporal con `EPERM` en `mkdtemp`. No considero superada esa comprobación.

## 6. Validación no ejecutada

- Gradle, por la restricción expresa de solo lectura.
- Compilación de APK de depuración o release.
- Reproducción dinámica de R90, R91 y R92.
- Emulador con el commit de esta ronda.
- Actualización sobre una instalación real de la 1.5.0.
- Pruebas en móvil físico.
- Medición del rendimiento con grandes cantidades de pendientes.
- Repetición de las pruebas de mutación.
- Ejecución independiente de Semgrep, TruffleHog o un comprobador integral OWASP.

Los resultados declarados de 50 mutaciones detectadas entre 51 y de las ocho pruebas vistas fallar antes de la corrección no se pueden reconstruir independientemente con los resúmenes proporcionados. Los considero evidencia comunicada por el implementador.

iOS queda fuera del alcance por decisión expresa.

## 7. Decisión de cierre

**Antes de aprobar**

- **R90 — Alta.** Conservar la retirada posterior de otra persona cuando una marca anterior fue recuperada con otro identificador y se perdió su respuesta.
- **R91 — Media.** Evitar la escritura redundante de una nota cuando su descarga precede a la confirmación paginada del borrado de la receta.

**Pueden aplazarse**

- R92, respuestas tardías de listados tras invalidar la sesión.
- R55 y R66, rendimiento pendiente de medición.
- H83, diferencia residual de espacios Unicode completamente en blanco.
- H82/H70, actualización documental de la hoja de ruta.
- R31 y R33, comunicación de conflictos, según el alcance acordado.

**Revisiones pendientes.** Google Antigravity mantiene su ronda 2 de diseño y riesgo según el registro consultado. Codex requiere una ronda 3 sobre las correcciones y su evidencia renovada.

No he modificado archivos, realizado commits, ejecutado Gradle ni lanzado subagentes.

**La tarea H permanece sin aprobar.** No recomiendo su integración en `main` mientras sigan abiertos R90 y R91.
