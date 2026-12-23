Commit: b7b187f9adaf428d11c640e5803aebb9a35ee13f
Evidencia-SHA256: 4570e3be79ab888c576e631a084c374d5d11a5d46af27b39765068bedb88dfb9
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-avisos-sin-tope`  
**Ronda:** 1 de 3.  
**Bloqueantes abiertos por esta revisión:** 0.

## 1. Conclusión

**R195 y R196 están resueltos.** La corrección elimina el límite de parámetros asociado al historial de productos y al reconocimiento de avisos. También conserva el aviso del producto cuando no corresponde sustituirlo por el de su lista.

No he identificado una regresión bloqueante en la corrección ni en el resto del rango revisado.

Mantengo dos reservas nuevas, ambas aplazables, además de los residuos ya documentados. No requieren otra ronda de esta tarea.

## 2. Hallazgos nuevos

### R200 — Baja — El tamaño solicitado de página no constituye un límite absoluto de identificadores

**Archivos y líneas**

- `data/repository/Repositories.kt:984-985`
- `data/repository/Repositories.kt:1114-1116`
- `data/local/Daos.kt:33-34,212-213`
- `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:221-259`

**Origen:** llamadas nuevas del sprint 2.3b a consultas DAO preexistentes. No introducido por la última corrección.

Android solicita páginas de 200 elementos. Sin embargo, `fetchSlice` permite devolver un grupo completo que comparta `updatedAt`, aunque supere el límite solicitado.

Dos llamadas nuevas utilizan colecciones de identificadores para consultar las recetas afectadas y las listas de los productos descargados.

**Escenario concreto**

Una página excepcionalmente grande de productos con la misma marca temporal, pertenecientes a más de 999 listas distintas, podría superar el límite de parámetros de un dispositivo sujeto a ese máximo. Existe una posibilidad equivalente para `changedInside` si se acumulan suficientes recetas distintas con contenido descartado.

He comprobado en SQLite en memoria que ambas consultas aceptan 999 parámetros y rechazan 33.000 con `too many SQL variables`.

No he demostrado que el uso ordinario de la aplicación produzca una página de esas características. Además, existen consultas anteriores que reciben los identificadores de los propios productos y presentan el mismo límite.

**Propuesta mínima:** dividir también las consultas de identificadores derivados de páginas en tramos de 999 cuando se aborde la eliminación general de estos límites.

**No impide aprobar.** Su alcance y probabilidad son distintos de R195, que podía producirse por el crecimiento normal del historial de una sola lista.

### R201 — Baja — El diálogo compone todos los avisos simultáneamente

**Archivo:** `ui/DiscardedChangesDialog.kt:33-35,54-57`.

**Origen:** introducido en el sprint 2.3b. Sin cambios en la última corrección.

El diálogo utiliza una `Column` desplazable con un `Text` por aviso. La selección del lote también realiza comprobaciones de pertenencia entre listas.

**Escenario concreto**

Si una persona acumula miles de avisos, abrir la aplicación requiere componer todos sus elementos simultáneamente. La prueba de 33.000 avisos comprueba su eliminación en Room, pero no el coste de presentar esa cantidad en Compose.

No he medido un bloqueo ni un agotamiento de memoria en dispositivo. El riesgo se deduce de la estructura de representación.

**Propuesta mínima:** utilizar una colección de representación diferida con altura acotada y mantener la semántica actual del lote, su identidad por `occurrence` y el comportamiento de «Entendido».

Puede abordarse junto con H180 y las mejoras del diálogo.

**No impide aprobar.**

## 3. Verificación de R195 y R196

### R195 — Alta — Resuelto

Referencias:

- `data/local/Daos.kt:405-432`
- `data/repository/Repositories.kt:978,1131-1137`
- `data/repository/DiscardedChangeTest.kt:454-473`

| Comprobación | Resultado |
|---|---|
| Consulta de avisos de productos por lista | Subconsulta con un único parámetro |
| Consulta individual del aviso de receta | `findById` |
| Eliminación de avisos | Tramos de 999 |
| Atomicidad entre tramos | Método DAO anotado con `@Transaction` |
| Lista con 33.000 productos históricos | Regresión específica incluida |
| Reconocimiento de 33.000 avisos | Regresión específica incluida |
| Conservación de un aviso posterior | Comprobada por la prueba |

`findByItemsOf` elimina la dependencia entre la cantidad de parámetros SQL y el historial acumulado de una lista.

`forget` mantiene el reconocimiento por incidencia y divide la entrada antes de ejecutar cada `DELETE`. Una colección vacía tampoco genera una consulta problemática.

He comprobado adicionalmente en SQLite en memoria la eliminación por tramos de 33.000 incidencias, conservando una adicional. También he comprobado que deshacer la transacción restaura las 33.001 filas.

Esta comprobación independiente valida el SQL y el comportamiento transaccional de SQLite. La integración generada por Room queda respaldada por la evidencia Android aportada.

### R196 — Media — Resuelto

Referencias:

- `data/repository/Repositories.kt:1129-1137`
- `data/repository/DiscardedChangeTest.kt:439-451`

La retirada de avisos de productos se ejecuta ahora dentro de la condición que genera el aviso sustitutivo de lista.

La regresión anteriormente denunciada queda cubierta.

1. Un producto pendiente pierde contra su borrado remoto.
2. La primera página genera el aviso del producto.
3. La persona borra localmente la lista.
4. La página siguiente trae el borrado remoto de la lista.
5. No corresponde generar un aviso nuevo de lista.
6. Se conserva el aviso existente del producto.

También se mantiene la distinción entre el aviso de un producto que perdió contra otra edición y el que perdió por borrado.

## 4. Revisión de `mergePulled`

Referencias: `data/repository/Repositories.kt:214-310`.

| Situación | Resultado revisado |
|---|---|
| Fila sin pendiente local | Se aplica sin aviso |
| Alta local sin modificaciones posteriores | Sin aviso cuando ya llegó al servidor |
| Alta local posteriormente editada y borrada remotamente | `EDIT_OF_DELETED` |
| Contenido coincidente | Sin aviso |
| Borrado en ambos lados | Sin aviso |
| Borrado propio rechazado por una edición remota | `DELETE` |
| Edición propia sustituida por otra | `EDIT` |
| Misma versión base | Se conserva el pendiente |
| Confirmación propia cuya respuesta se perdió | Se conserva la modificación posterior |
| Conflicto durante descarga protegida | Se conserva el pendiente y se señala el conflicto |
| Recuperación tras 409 | Se aplica la versión ganadora y se registra el descarte correspondiente |
| Contenido ya incluido en otro aviso | Se evita duplicarlo mediante la fila concreta |
| Favoritos | Sin aviso, conforme al diseño |
| Copias antiguas sin versión fiable | Permanece R185 |

`discardedBy` utiliza el resumen del contenido editable, con la normalización ya existente. La comparación evita considerar diferencias de versión o fecha como cambios de contenido.

No he identificado una rama nueva que descarte silenciosamente un cambio dentro de los escenarios exigidos, descontando los residuos expresamente aplazados.

## 5. Recetas, listas y descargas de varias páginas

Referencias: `data/repository/Repositories.kt:221-250,872-911,954-1019,1105-1149`.

### Recetas

- Ingredientes y pasos descartados se agrupan bajo la receta.
- La eliminación remota de una receta considera el contenido pendiente antes de resolverlo.
- Cuando también se eliminó localmente, se evita atribuir una pérdida inexistente.
- Una receta restaurada tras rechazarse su borrado conserva el tratamiento acordado para R33.
- Un aviso anterior de otra descarga no se transforma indebidamente en un aviso por borrado.

### Listas

- Los productos pendientes se consideran antes de resolver el borrado en cascada.
- La consolidación de avisos exige que la incidencia pertenezca a la descarga actual.
- Los avisos de ediciones independientes de productos se conservan.
- Una eliminación local entre páginas conserva el aviso previo si no hay sustitución.

### Identidad entre páginas

`DownloadNotices` conserva las filas pendientes concretas y las incidencias generadas durante una descarga.

Esto permite distinguir una edición efectuada entre páginas de la que ya quedó incluida en un aviso. También evita retirar avisos de descargas anteriores.

Se mantienen resueltos R190, R191 y H181.

Permanecen los escenarios residuales documentados sobre la llegada anticipada del borrado del padre y las interrupciones entre páginas.

## 6. Atomicidad, familia y sesión

| Comprobación | Resultado |
|---|---|
| Lectura de pendientes y aplicación de datos | Misma transacción Room |
| Inserción de avisos y descarga | Misma transacción |
| Consolidación de avisos de productos | Misma transacción |
| Reconocimiento dividido en tramos | Transacción DAO |
| Comprobación de sesión | Dentro de la transacción de descarga |
| Consulta de avisos | Filtrada por `familyId` |
| Presentación durante cambio de familia | Segundo filtro por familia activa |
| Cierre de sesión | Vaciado de las tablas de Room |
| Cambio de usuario | Vaciado de las tablas de Room |

Referencias principales:

- `data/repository/Repositories.kt:823-825,850-856,931-945,1015-1019`
- `data/local/Daos.kt:408-426`
- `core/AppContainer.kt:75-83`
- `ui/RecetasViewModel.kt:223-269,940-949`
- `ui/DiscardedChangesDialog.kt:29-43`

La prueba de `DiscardedChangeTest.kt:505-515` comprueba mediante un disparador SQLite que el fallo al insertar el aviso conserva el pendiente de despensa, deja vacía la tabla de avisos e impide avanzar el cursor.

La comprobación del mensaje `lleno` en la cadena de causas mantiene resuelto R194.

No he identificado una separación transaccional nueva ni una vía ordinaria que muestre avisos de otra familia.

La prueba del cambio de familia y la inspección del vaciado de Room respaldan el diseño. No he ejecutado una prueba integral de cierre de sesión con avisos reales y posterior entrada de otra persona.

## 7. Migración Room 5 → 6

**Correcta por inspección y comparación independiente de esquemas.**

Referencias:

- `core/AppContainer.kt:99-103,135-141`
- `data/local/RecetasDatabase.kt:15-22,38`
- `data/local/Entities.kt:158-182`
- `data/repository/DiscardedChangeTest.kt:519-539`

| Comprobación | Resultado |
|---|---|
| Entidades en versión 5 | 11 |
| Entidades en versión 6 | 12 |
| Definición de las 11 entidades anteriores | Idéntica |
| Vistas anteriores | Idénticas |
| Tabla añadida | `discarded_changes` |
| Columnas | Seis `TEXT NOT NULL` |
| Clave primaria | `id` |
| Coincidencia con el SQL de migración | Correcta |
| Registro en el constructor compartido | Correcto |

La prueba reconstruye la versión 5 utilizando el esquema exportado, introduce un registro en `sent_changes`, abre la base mediante el constructor de producción y comprueba la conservación del registro y la existencia de la tabla nueva vacía.

La prueba demuestra la migración específica 5 → 6 con conservación de ese dato representativo.

**Sigue pendiente la actualización real desde la versión publicada 1.5.0 con Room 4.** Recomiendo mantenerla como comprobación previa a la publicación.

## 8. Diálogo y reconocimiento de avisos

Referencias: `ui/DiscardedChangesDialog.kt:29-79` y `ui/DiscardedChangesDialogTest.kt`.

Se mantiene el comportamiento acordado.

- El lote presentado queda estable mientras se lee.
- «Entendido» conserva la referencia al lote mostrado.
- Una incidencia posterior del mismo elemento posee otra `occurrence`.
- El cambio de familia reinicia el lote.
- «Más tarde» conserva los registros en Room.
- El toque exterior y «Atrás» están deshabilitados.

Las pruebas de Compose cubren el cambio de familia, la llegada de nuevos avisos, la pulsación correspondiente a una representación anterior y el aplazamiento.

`DiscardedChangeTest.kt:191-217` verifica además la conservación de una incidencia posterior, incluso cuando coincide el elemento y el tipo de descarte.

Se mantienen resueltos R180, R181 y R182.

## 9. Edición campo a campo — R112

**Resuelto en el alcance revisado.**

Referencias: `data/repository/Repositories.kt:350-386,670-712`.

La escritura distingue los valores mostrados inicialmente, los introducidos por la persona y los actuales de Room.

| Elemento | Comportamiento |
|---|---|
| Nombre del ingrediente | Conserva el valor actual si no se modificó |
| Cantidad y unidad | Se tratan conjuntamente |
| Nota del ingrediente | Se conserva independientemente |
| Instrucción del paso | Edición independiente |
| Temporizador | Edición independiente |
| Posición | Tratamiento separado del contenido |
| Fila eliminada entretanto y sin editar | Permanece eliminada |
| Fila eliminada entretanto y editada | Se recupera como nueva |

Las ampliaciones de `RecipeSaveTest.kt` comprueban cambios concurrentes dentro de ingredientes y pasos, incluida la coherencia entre cantidad y unidad.

La renumeración de filas continúa siendo el residuo R192.

## 10. Adecuación de las pruebas

| Caso | Valoración |
|---|---|
| R195, historial de productos | Regresión pertinente |
| R195, reconocimiento masivo | Regresión pertinente |
| R196, eliminación local entre páginas | Regresión pertinente |
| Producto que perdió antes del borrado de lista | Ampliado a una misma descarga |
| Atomicidad de la página | Cubierta mediante fallo provocado |
| Reconocimiento de incidencia posterior idéntica | Cubierto |
| Orden de llegada de padres e hijos | Cubierto en las combinaciones principales |
| Edición concurrente de ingredientes y pasos | Cubierta |
| Migración 5 → 6 | Cubierta con Robolectric, según evidencia |
| Presentación masiva del diálogo | Sin cobertura específica identificada |
| Fallo en un tramo intermedio de `forget` mediante Room | Sin cobertura específica identificada |
| Actualización instalada desde Room 4 | Sin ejecutar |

Las tres regresiones nuevas comprueban las propiedades que motivaron la sucesora. No considero necesario ampliar sus pruebas para aprobar esta ronda.

La comprobación de los 75 errores introducidos deliberadamente queda como evidencia declarada por el implementador. No he reproducido esas mutaciones.

## 11. Residuos y decisión de cierre

| Referencia | Severidad | Decisión |
|---|---|---|
| R195 | Alta | Resuelto |
| R196 | Media | Resuelto |
| R200 | Baja | Aplazable |
| R201 | Baja | Aplazable |
| R192 | Media | Aplazado y documentado |
| R193 y H180 | Baja | Aplazados y documentados |
| R185 | Media | Residuo anterior documentado |
| H173 | Baja | Residuo documentado |
| H182 | Baja | Pendiente del commit de cierre anunciado |

No reabro R33 ni los escenarios expresamente excluidos del encargo.

## 12. Validación ejecutada

- Comprobación de los identificadores completos de ambos extremos del rango.
- Comparación del rango completo y de la corrección respecto a `c2ba0f1`.
- Comprobación de que los commits posteriores al revisado no modifican Android.
- Revisión de los cambios en las 17 rutas Android.
- Contraste con los informes anteriores, el registro y `HANDOFF.md`.
- Verificación independiente del SHA-256 de `evidencia.json` y del archivo de evidencia versionado. Ambos coinciden con la huella solicitada.
- Comparación estructural de los esquemas JSON de Room 5 y 6.
- Comprobaciones SQL en SQLite en memoria con 33.001 incidencias, eliminación por tramos, reversión y conservación de la incidencia adicional.
- Comprobación independiente de la suma de `tests.txt`.
- `git diff --check` sobre Android, sin incidencias.
- Consulta de las tres colas de revisión con Node 24.24.0.

### Evidencia aportada por el implementador

| Validación | Resultado registrado |
|---|---|
| Pruebas Android | 459 |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Perfil Android de `evidencia.json` | Código de salida 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 URI de ejemplo sin verificar |
| Bloqueantes del escaneo | 0 |

El recuento independiente coincide con el resumen aportado.

### Validación no ejecutada o incompleta

- Gradle, por la restricción expresa del encargo.
- Compilación independiente del APK de depuración o release.
- Emulador y dispositivo físico.
- Actualización instalada desde Android 1.5.0.
- Reproducción de las 75 mutaciones.
- Ejecución independiente de Semgrep y TruffleHog.
- `owasp-compliance-checker`, no disponible en esta sesión. Se ha aplicado revisión manual con `owasp-security`. No se emite un PASS OWASP automatizado.
- `--authorship` se intentó y terminó con `EPERM` al crear el directorio temporal `recetas-merge-tree-*`. No considero superada esa comprobación.
- Sin `fetch`, `pull`, modificaciones, commits ni subagentes, conforme al encargo de solo lectura.

## 13. Decisión final

**Nada de lo identificado en esta ronda impide aprobar.**

La corrección de R195 y R196 es proporcionada, mantiene la atomicidad y dispone de regresiones específicas. R200 y R201 pueden registrarse para una tarea posterior.

**Revisión independiente pendiente:** Google Antigravity, ronda 1, según el registro consultado.

Mi veredicto es favorable con reservas. La aprobación global de la tarea y su integración siguen sujetas a la gobernanza del proyecto y a la autorización del usuario.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
