Commit: 6e16e8000b930c2a3d60dc0d689493ade859add4
Evidencia-SHA256: 7b486d807ee4f83f8977c7bcc7f5b2bb8c3ac3071672e225241c83fbfd8929ec
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-22-lista-compra-main`  
**Ronda:** 3 de 3  
**Ámbito:** corrección, persistencia y sincronización.  
**Rango:** `e9bb55a48c6318f0291d2f5cda558bf6fab38279..6e16e8000b930c2a3d60dc0d689493ade859add4`

## 1. Resumen ejecutivo

Las correcciones resuelven las secuencias originales de H7, H8 y H9. La migración V22, la resolución de copias antiguas y el avance parcial de escritorio están bien orientados.

Sin embargo, la revisión de las escrituras concurrentes con la primera sincronización identifica dos situaciones en las que Android puede perder cambios locales. También permanece una carrera de escritura en el servidor que limita la garantía de protección frente a la restauración de borrados.

| Hallazgo | Severidad | Resultado |
|---|---|---|
| H7. Reenvío automático de copias antiguas | Alta | Resuelto para la secuencia original |
| H8. Cursor retenido para MEMBER | Alta | Resuelto para la secuencia original |
| H9. Progreso de escritorio | Media | Resuelto |
| H10. Reintroducción de la marca de migración desde la pantalla | Alta | **Bloqueante** |
| H11. Borrados sin fecha de modificación local | Media | Reserva |
| H12. ACK que sobrescribe una edición posterior | Alta | **Bloqueante heredado** |
| H13. Escrituras concurrentes sobre filas del servidor | Alta | **Bloqueante heredado** |

Los hallazgos nuevos proceden del recorrido estático del código. No afirmo haber reproducido las carreras mediante ejecución.

## 2. Estado de los hallazgos anteriores

| ID | Estado | Comprobación |
|---|---|---|
| H1 | Resuelta para el caso original | `mergePulled` conserva los cambios pendientes cuando coincide la versión base. |
| H2 | Resuelta | Los ingredientes y pasos solo cuentan como pendientes cuando también lo está su receta. |
| H3 | Resuelta | Ambos clientes conservan el primer `serverTime` de la descarga. |
| H4 | Reserva vigente | Los clientes publicados mantienen los comportamientos anteriores hasta actualizarse. |
| H5 | Resuelta | Se conserva la corrección del acceso a la caché desde JavaFX. |
| H6 | Resuelta | Se mantienen las aserciones adicionales sobre el producto durante el renombrado concurrente. |
| H7 | Resuelta para el caso original | V22 y la resolución previa al envío impiden el reenvío ordinario de una copia limpia. |
| H8 | Resuelta para el caso original | Una copia limpia deja de provocar un push. Tras un 403 se pueden aplicar los conflictos remotos. |
| H9 | Resuelta | Escritorio conserva un cursor parcial seguro al alcanzar las 50 páginas. |

### H7. Copias REST con versión cero

Archivos principales comprobados:

- `V22__sync_version_starts_at_one.sql:1-9`
- `AppContainer.kt:118-125`
- `Repositories.kt:162-194,767-778`
- `Daos.kt:315-369`
- `SyncService.java:335-342,374-385,423-430,581-592,831-842,875-880`

La migración modifica exclusivamente las versiones cero de las seis tablas correspondientes. No modifica `updated_at`.

Los seis tipos de entidad incorporan la inicialización de la versión en `@PrePersist`.

El servidor devuelve la fila borrada ante el reenvío activo sin versión base cuando el borrado ya consta en la lectura realizada por esa transacción.

La aplicación nueva distingue correctamente los casos ordinarios de copia sin tocar, edición local posterior y alta desconocida para el servidor.

La garantía tiene dos límites adicionales, detallados en H10 y H13.

### H8. Progreso con MEMBER

Archivos comprobados:

- `Repositories.kt:880-888,912-920`
- `SyncRepositoryRoomTest.kt:135-148`
- `UpgradeSyncTest.kt:61-84`
- `SyncService.java:122-129,260-261`

Una copia antigua limpia resuelta deja de formar parte del envío. Si no existen pendientes propios, se ejecuta directamente la descarga.

Cuando existe un envío rechazado con 403, la descarga permite aplicar los cambios remotos conflictivos. Los pendientes cuya base sigue coincidiendo se conservan.

Esto elimina la retención del cursor identificada en H8.

Persiste una diferencia operativa que conviene documentar. El 403 se vuelve a lanzar después de descargar. Una cuenta que conserve pendientes propios sin autorización para subirlos puede seguir intentando enviarlos en sincronizaciones posteriores, aunque la descarga avance.

No considero ese comportamiento una reapertura de H8.

### H9. Progreso parcial en escritorio

Archivos comprobados:

- `SyncRepository.java:52-69,79-109`
- `SyncRepositoryPagingTest.java:66-84`

Al alcanzar las 50 páginas se guarda el menor valor entre el último `nextSince` y el primer `serverTime`.

El cursor se aplica después de actualizar las cachés, dentro del hilo de JavaFX y comprobando la familia activa.

La corrección es adecuada para el problema comunicado.

Las dos pruebas nuevas verifican el cursor calculado. Queda fuera de esas pruebas la aplicación efectiva del cursor en JavaFX y su utilización por una segunda descarga real.

## 3. Hallazgos de la ronda 3

### H10. Alta — Una pantalla puede reintroducir una marca de migración ya resuelta

**Bloqueante.**

Archivos:

- `StockScreens.kt:93-94,120-132`
- `RecetasViewModel.kt:970-985`
- `Repositories.kt:555-575,578-592`
- `Repositories.kt:767-772`
- `Daos.kt:327-369`

La resolución presupone que cualquier fila que conserve `UNRESOLVED_SYNC_VERSION` al terminar la descarga era desconocida para el servidor.

Esa condición puede incumplirse porque otras rutas de escritura utilizan la entidad capturada anteriormente por la pantalla.

`StockScreens.kt` conserva `selectedItem` y `editingItem`. El repositorio utiliza después `item.copy(...)` y calcula `dirtyVersion(item.syncVersion)` sobre esa copia.

`dirtyVersion` conserva los valores negativos, incluido `UNRESOLVED_SYNC_VERSION`.

#### Secuencia de pérdida

1. Una despensa de la versión 1.4.1 contiene una copia en versión cero.
2. La migración le asigna `UNRESOLVED_SYNC_VERSION`.
3. El usuario abre el detalle y la pantalla conserva esa entidad.
4. La primera descarga recibe la fila del servidor y Room la guarda con una versión positiva.
5. Mientras continúa la descarga de otras páginas, el usuario solicita su borrado.
6. La petición REST falla. La ruta offline guarda una copia borrada utilizando la versión antigua capturada por la pantalla.
7. Termina la descarga.
8. `settleUnknownToServer` encuentra nuevamente la marca y `forgetStock` elimina físicamente la fila.
9. El borrado nunca forma parte del push, aunque la fila sí existe en el servidor.

La sincronización puede avanzar sin comunicar la pérdida del borrado. Una descarga posterior puede volver a mostrar el producto.

La misma causa permite que una edición reintroduzca la marca antigua y termine convertida en versión cero, perdiendo la versión base que ya había obtenido la descarga.

Existen rutas equivalentes en recetas y notas:

- `Repositories.kt:465-506`
- `Repositories.kt:1263-1292`

La transacción de `applyPullPage` protege su propia lectura y escritura. No protege una escritura posterior construida desde una entidad obsoleta.

#### Propuesta mínima

Releer la fila vigente por identificador y familia dentro de la transacción que registra la modificación offline. Calcular la versión pendiente desde esa fila vigente.

Aplicar el mismo criterio que ya utiliza `ShoppingListRepository` en `Repositories.kt:1084-1109,1148-1185`.

Añadir una prueba de actualización con Room que pause la descarga entre dos páginas, conserve la entidad anterior de la pantalla y ejecute tanto una edición como un borrado después de que la primera página haya resuelto su versión.

La prueba debe verificar que el borrado llega al siguiente envío y que la edición conserva la base remota obtenida.

### H11. Media — Los borrados offline sobre copias sin resolver mantienen una fecha antigua

**Reserva de integridad durante la actualización.**

Archivos:

- `Repositories.kt:192-194`
- `Repositories.kt:491-506`
- `Repositories.kt:578-592`
- `Repositories.kt:1206-1221`
- `Repositories.kt:1279-1293`
- `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md:183-188`

`serverWinsWithoutBase` compara las fechas de modificación para decidir qué escritura es posterior en las copias migradas.

Las ediciones offline actualizan `updatedAt`. Los borrados offline examinados conservan la fecha anterior de la entidad.

#### Secuencia

| Instante | Operación |
|---|---|
| T0 | El teléfono conserva una copia antigua. |
| T1 | Otro miembro modifica la fila en el servidor. |
| T2 | El teléfono ya actualizado, todavía sin completar la resolución, registra un borrado offline. |
| T3 | La descarga compara el cambio remoto de T1 con la fecha local conservada de T0. |

El servidor gana porque T1 es posterior a T0, aunque el borrado local se produjo en T2.

La regla documentada de última escritura no se aplica correctamente a este borrado.

Este caso es distinto del borrado físico que ya hubiera efectuado la versión 1.4.1 antes de actualizarse.

#### Propuesta mínima

Asignar `updatedAt = Instant.now().toString()` al registrar los borrados offline de las entidades afectadas.

Añadir pruebas con un cambio remoto anterior y otro posterior al borrado local. Mantener la prioridad del borrado remoto.

### H12. Alta — Un ACK puede sobrescribir una edición realizada durante el envío

**Bloqueante heredado.**

Archivos:

- `Repositories.kt:780-806`
- `Repositories.kt:901-903`
- `Repositories.kt:923-951`
- `Repositories.kt:988-1002,1019-1033`

La compra reconcilia las respuestas del servidor con el estado actual de Room y con las filas enviadas.

Recetas, ingredientes, pasos, despensa, favoritos y notas continúan aplicando directamente los ACK mediante `upsertAll`.

La nueva resolución de copias antiguas desemboca precisamente en esta ruta cuando encuentra una modificación propia que debe subir.

#### Secuencia de pérdida

1. La migración identifica una modificación offline de despensa.
2. Se resuelve la versión base y se prepara el push con cantidad 5.
3. Mientras la petición permanece en vuelo, el usuario modifica la cantidad a 7.
4. La modificación queda registrada localmente.
5. Llega el ACK correspondiente a la cantidad 5.
6. `Repositories.kt:934` escribe directamente la respuesta del servidor.
7. La cantidad 7 desaparece y la fila queda con versión positiva.

La descarga posterior no puede recuperar la modificación local perdida.

El `syncMutex` serializa las sincronizaciones entre sí. Las escrituras de `StockRepository`, `RecipeRepository` y `FamilyNoteRepository` no utilizan ese mismo mutex.

La transacción que aplica los ACK tampoco compara el contenido enviado con el contenido vigente para estas entidades.

La deficiencia es anterior a esta ronda. Afecta directamente a la garantía de preservar las modificaciones durante la actualización solicitada.

#### Propuesta mínima

Extender la reconciliación de ACK a las entidades editables afectadas.

- Conservar la instantánea enviada.
- Releer el estado actual dentro de la transacción de confirmación.
- Aplicar el ACK directamente cuando la fila siga coincidiendo con lo enviado.
- Conservar una modificación posterior como pendiente sobre la versión confirmada por el servidor.
- Tratar explícitamente los borrados concurrentes.

Añadir una prueba con Room que retenga la respuesta del push, modifique la fila y compruebe el contenido del siguiente envío.

### H13. Alta — La comprobación de borrados del servidor no cubre escrituras concurrentes

**Bloqueante heredado de persistencia.**

Archivos:

- `SyncService.java:259-261,580-617,996-1008`
- `StockItemRepository.java:17-19`
- `StockItemEntity.java:56-60,167-197`
- `StockItemService.java:100-106,126`
- `FamilyNoteRepository.java:17-19`
- `FamilyNoteEntity.java:138-158`

La protección nueva `isResentCreateOfDeleted` comprueba el estado leído antes de actualizar.

En despensa, la consulta utilizada por sincronización es `findByIdAndFamily_Id`. No consta un bloqueo de escritura en ese método. `syncVersion` es un campo ordinario de la entidad y no participa como `@Version` de JPA.

La implementación permite que dos transacciones hayan leído previamente la misma versión activa y continúen modificándola sin una comprobación atómica de esa versión al escribir.

#### Consecuencia

Un reenvío sin versión base puede haber leído una fila activa antes de que otra transacción confirme su borrado.

La comprobación nueva habrá considerado la fila activa. La actualización posterior establece `deleted = false` y utiliza una versión calculada desde la lectura anterior.

Bajo el comportamiento transaccional ordinario de PostgreSQL y la actualización de la entidad sin control optimista, existe riesgo de que la escritura posterior sobrescriba el borrado. También pueden producirse dos modificaciones distintas con la misma versión resultante.

El mismo patrón aparece en notas.

Las pruebas nuevas de `SyncControllerTest.java:552-673` comprueban reenvíos secuenciales después de confirmar el borrado. No establecen la garantía para esta concurrencia.

En la compra ya existe una estrategia distinta y más sólida mediante `findLockedByIdAndFamily_Id`, visible en `SyncService.java:686-738`.

#### Propuesta mínima

Garantizar que la comprobación de versión, la comprobación de borrado y la escritura estén serializadas para la misma fila, incluyendo las rutas REST y de sincronización que compiten entre sí.

Puede utilizarse el patrón de bloqueo ya aplicado a la compra o una actualización condicionada por la versión vigente que permita detectar el conflicto.

Validar con PostgreSQL real mediante dos transacciones coordinadas. Comprobar tanto el estado final de borrado como la monotonía de las versiones.

No he ejecutado esa prueba ni capturado el SQL generado. La clasificación deriva del código de persistencia examinado.

## 4. Matriz de actualización desde Android 1.4.1

| Escenario | Resultado de la revisión |
|---|---|
| Copia sin tocar | Correcto en el flujo ordinario. Gana la fila remota. |
| Copia limpia eliminada remotamente | Correcto. Se aplica el borrado remoto. |
| Edición offline sobre versión cero | Correcto cuando su fecha es posterior y no hay escrituras concurrentes. |
| Alta local nunca subida | Correcto. Tras la descarga completa pasa a versión cero y se incluye en el push. |
| Borrado desconocido para el servidor | Correcto si la marca corresponde realmente a una fila nunca recibida. |
| Borrado offline posterior a la migración | Afectado por H10 y H11. |
| Borrado físico anterior en 1.4.1 | Irrecuperable mediante esta migración si no queda registro local de la intención. |
| Descarga interrumpida antes de resolver los pendientes | Se interrumpe el envío. El siguiente intento vuelve a resolver las marcas restantes. |
| Descarga de más de 50 páginas | La resolución completa admite hasta 1.000 páginas. |
| MEMBER sin modificaciones propias | Correcto. No necesita enviar copias limpias. |
| MEMBER con pendientes y 403 | La descarga puede avanzar, aunque el error se propaga y los pendientes no conflictivos permanecen. |
| Varias familias | Las consultas de resolución y liquidación están delimitadas por familia. Los hijos se vinculan mediante su receta. |
| Edición desde una pantalla abierta durante la resolución | Afectada por H10. |
| Edición posterior al envío y anterior al ACK | Afectada por H12. |
| Apertura inicial desde un widget | Correcto. Los dos widgets utilizan la misma configuración de migraciones. |

### Descarga interrumpida

`UpgradeSyncTest.kt:106-119` comprueba una excepción en la primera petición.

La implementación escribe cada página en una transacción independiente. Si una página posterior falla, las anteriores permanecen aplicadas.

Esto es compatible con los reintentos ordinarios. No existe en esa prueba cobertura de una interrupción después de aplicar una primera página seguida de modificaciones locales concurrentes.

El límite de 1.000 páginas de `Repositories.kt:1042-1043` continúa siendo un techo para la resolución completa. Si permanecen marcas pendientes más allá de ese límite, el siguiente intento vuelve a comenzar desde el principio. Lo considero una limitación de escala de baja prioridad para el producto actual.

## 5. Revisión de `mergePulled` y de la compra

### Función compartida

`Repositories.kt:162-185` conserva las condiciones principales de la función anterior de la compra.

| Situación | Comportamiento |
|---|---|
| Sin pendiente local | Aplica la fila remota. |
| Sin base y borrado remoto | Aplica el borrado. |
| Sin base y fila viva | Conserva la modificación sobre la versión remota, salvo la política específica de copias. |
| Misma versión base | Conserva el pendiente sin retener el cursor. |
| Versión diferente durante descarga protegida | Conserva el pendiente y retiene el cursor. |
| Versión diferente durante recuperación | Aplica el servidor. |

La compra invoca la función sin `serverWinsWithoutBase`, por lo que conserva su política anterior para las altas pendientes y las copias antiguas.

La coincidencia numérica entre `UNRESOLVED_SYNC_VERSION` y el negativo de `LEGACY_SYNC_VERSION` no introduce por sí misma una regresión. Las consultas de `LegacyCopyDao` no incluyen las tablas de compra y la aplicación de la política adicional está separada.

### Listas y productos

Se mantienen las garantías examinadas en las rondas anteriores:

- Lectura conjunta de las cuatro colas de compra.
- Relectura transaccional antes de editar desde una pantalla.
- Reconciliación de ACK con modificaciones posteriores.
- Liquidación de productos cuando se confirma el borrado de su lista.
- Conservación de productos pendientes no afectados por un conflicto independiente.
- Tratamiento de las altas y borrados sin confirmación.
- Bloqueo de la lista en el servidor antes de modificar sus productos.

No he identificado una regresión específica de la compra causada por la extracción de `mergePulled`.

### Aplicación y widgets

Comprobado en:

- `AppContainer.kt:45,98-125`
- `RecipeWidget.kt:37`
- `StockWidget.kt:33`

Las tres rutas abren `recetas-familiares.db` mediante la misma función y registran las tres migraciones.

La corrección elimina la divergencia de configuración detectada anteriormente.

## 6. Evaluación de los residuos declarados

| Residuo | Evaluación |
|---|---|
| Confirmación de escrituras superior a 30 segundos | **Aceptable con reservas** para el alcance actual. El solapamiento reduce el riesgo, pero no garantiza una descarga sin pérdidas para transacciones arbitrariamente largas. |
| Android 1.4.1 y escritorio publicados | **Aceptable como transición limitada**, condicionado a distribuir las versiones actualizadas con prontitud. Sigue existiendo riesgo de sobrescritura de filas activas desde clientes antiguos. |
| Borrados físicos efectuados anteriormente en Android 1.4.1 | **Aceptable como limitación histórica documentada.** La intención eliminada físicamente no puede deducirse de forma fiable. |
| Descarte silencioso tras un 409 real | **Aceptable con reservas** si se mantiene la política de servidor ganador y se aborda el aviso al usuario en una tarea posterior. |
| Ausencia de prueba automática de la interfaz de escritorio | **Aceptable con reservas.** Recomiendo una comprobación manual de actualización, cambio de familia y continuación después de 50 páginas antes de distribuir. |

La recomendación de sincronizar con la versión antigua antes de instalar la nueva requiere cautela. Precisamente esa versión todavía puede reenviar copias antiguas y sobrescribir contenido activo que otra persona haya modificado.

Los hallazgos H10 y H12 no quedan cubiertos por el riesgo aceptado de un 409 real. En ambos puede desaparecer una operación local sin que exista un conflicto reconocido por el servidor.

## 7. Validación ejecutada

### Integridad de los artefactos

| Comprobación | Resultado |
|---|---|
| Commit revisado frente al JSON | Coincide |
| Commit base frente al JSON | Coincide |
| SHA-256 del JSON suministrado | Coincide |
| SHA-256 del JSON versionado | Coincide |
| Objeto Git de ambos JSON | Idéntico |
| Parche de corrección frente al diff Git correspondiente | Coincide, 1.453 líneas |
| Parche completo frente al diff Git correspondiente | Coincide, 9.563 líneas |
| Diferencias funcionales entre el commit revisado y el árbol local de Android, backend y escritorio | Ninguna observada |
| `git diff --check` del ámbito funcional | Salida 0 |

El `HEAD` local durante la revisión es `50f50fb39bf66b056f278e087f09cae929ae147e`.

Las diferencias posteriores al commit revisado corresponden al registro, al relevo y al JSON de evidencia.

### Revisión estática realizada

- Lectura del informe propio de Codex de la ronda 2.
- Contraste del parche prioritario y del parche completo con los objetos Git.
- Revisión de la migración V22 y de `MIGRATION_3_4`.
- Revisión de las consultas Room, resolución por familia y liquidación de versiones desconocidas.
- Revisión del flujo de descarga, recuperación de conflictos y tratamiento del 403.
- Seguimiento de las entidades conservadas por las pantallas y utilizadas por los repositorios.
- Comparación entre la reconciliación de ACK de la compra y el resto de entidades.
- Revisión del avance parcial de escritorio.
- Revisión de los cambios de persistencia relevantes para la concurrencia.
- Aplicación manual de criterios pertinentes de `owasp-security` sobre autorización, integridad de datos y tratamiento de errores.

### Evidencia aportada por el implementador

Los tres perfiles del JSON tienen código de salida cero.

| Perfil | Resultado comunicado |
|---|---|
| Backend | 248 pruebas, 0 fallos, 0 errores |
| Escritorio | 174 pruebas, 0 fallos, 0 errores, 1 omitida |
| Android | 207 pruebas, 0 fallos |
| Android `assembleDebug` | Correcto sobre el commit revisado, según `tests.txt` |

`tests.txt` también documenta fallos anteriores a las correcciones.

`scan.txt` comunica cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a ejemplos de pruebas y documentación.

He comprobado esta evidencia documental. No he repetido sus ejecuciones.

## 8. Validación no ejecutada

- Compilaciones Maven y Gradle.
- Suites automatizadas de Android, escritorio y backend.
- `assembleDebug`.
- Reproducción ejecutada de H10, H11, H12 y H13.
- Pruebas con PostgreSQL real, captura del SQL y observación de bloqueos.
- Ejecución de Room, Robolectric, emulador Android y JavaFX.
- Semgrep y TruffleHog.
- Comprobador automatizado `owasp-compliance-checker`, no disponible entre las herramientas identificadas. No emito un PASS de cumplimiento OWASP.
- Validadores de gobernanza que puedan producir escrituras temporales.
- `git fetch` y `git pull`, incompatibles con la orden expresa de solo lectura.
- Validación de iOS, excluida expresamente del encargo.

El entorno no confirma el identificador exacto del modelo efectivo ni el esfuerzo seleccionado. Ambos quedan declarados `DESCONOCIDO`. No puedo acreditar independientemente el cumplimiento del perfil mínimo H.

No he modificado archivos, creado commits, lanzado subagentes ni consultado informes de otros agentes sobre esta tarea.

## 9. Cierre de la ronda 3

**No recomiendo integrar en `main` con la evidencia actual.**

Las correcciones de H7, H8 y H9 son satisfactorias para sus secuencias originales. Las situaciones descritas en H10 y H12 impiden garantizar que la actualización conserve las modificaciones locales concurrentes. H13 limita la garantía de persistencia del servidor ante escrituras simultáneas.

Esta es la tercera y última ronda de Codex. Conforme a la gobernanza, procede registrar el resultado y escalar la plaza a `PENDIENTE_INTERVENCION_HUMANA`.

Recomiendo corregir los bloqueantes mediante una tarea sucesora H y vincular las nuevas pruebas a su evidencia. La aceptación del riesgo corresponde exclusivamente al usuario.

**Revisiones pendientes según el registro consultado:** Codex, ronda 3, cuyo resultado se entrega en este informe, y Google Antigravity, ronda 2, en su ámbito independiente.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
