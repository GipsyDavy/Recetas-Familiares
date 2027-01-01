Commit: 800114accdbee9bda784cb422a45794d346be102
Evidencia-SHA256: 2fc170cdc33ef5aa57714995d47c7a84520bd6fa1861a5fc7092785b96c303f3
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-31-compra-desde-el-menu` · Ronda 3 de 3.

**Ningún hallazgo impide aprobar. R409 queda corregido en los escenarios que motivaron la ronda 2.** Quedan dos riesgos de concurrencia y una limitación de las pruebas que considero aplazables.

## 1. Dictamen sobre R409

La corrección se encuentra en `RecetasViewModel.kt:1002-1013` y `Repositories.kt:1163-1169`.

He contrastado la consulta de pendientes con las consultas que construyen el lote de sincronización.

| Comprobación | Resultado |
|---|---|
| Ingrediente pendiente después de un 409 | Impide generar la lista. |
| Borrado pendiente de la lista semanal | Impide generar otra inadvertidamente mientras permanece pendiente. |
| Cambio de familia durante la recuperación | Se consulta la familia solicitada originalmente. |
| Segundo 409 | La finalización normal de `syncUntilComplete` ya no basta para autorizar el POST. |
| Recuperación y subida posterior | Permite volver a solicitar la generación. |
| «Crear otra» | Pasa por la misma comprobación de pendientes. |
| Apertura de una lista existente | Se permite aunque existan cambios pendientes. |
| Cambio de cuenta | Se conserva la vinculación a la sesión original. |

La consulta de `Daos.kt:387-402` incluye los ingredientes pendientes de recetas activas, los borrados de listas y las demás categorías que consume `readPendingBatch` en `Repositories.kt:1220-1238`.

La exclusión del contenido de recetas y listas borradas es coherente con la construcción del lote. Los platos del menú se escriben directamente mediante la API, con el matiz de R415.

### Posibilidad de bloqueo permanente

**No he identificado un bloqueo permanente introducido por la comprobación nueva.**

- `hasPending(family)` obtiene la primera emisión de Room. No espera hasta que desaparezcan los pendientes.
- El botón vuelve a habilitarse mediante el `finally` de `RecetasViewModel.kt:1029-1031`.
- Cada solicitud nueva intenta sincronizar otra vez.
- Se conserva el comportamiento anterior de los consumidores de `hasPending()` sin familia explícita.

Existe una limitación deliberada. Un pendiente persistente de otra categoría, por ejemplo una nota, puede impedir generar la compra aunque los ingredientes estén actualizados. Si la sincronización nunca consigue resolverlo, la generación seguirá indisponible.

La causa sería el pendiente irresoluble y la política conservadora de exigir una cola vacía. No he encontrado una categoría contabilizada por la consulta nueva que, por construcción, quede excluida permanentemente del lote correspondiente.

## 2. Hallazgos nuevos

### R414 — Media · Las comprobaciones de lista existente y cambios pendientes pueden observar estados distintos de Room

**Localización**

- `RecetasViewModel.kt:1004-1010`
- `Repositories.kt:843-852,1116-1135,1166-1169,1389-1396,1624-1626`
- `Daos.kt:195-206,387-402`
- `SyncWorker.kt:27-32`

**Escenario concreto**

1. Existe una lista semanal cuyo borrado local permanece pendiente después de un segundo 409.
2. La sincronización solicitada por el ViewModel termina y libera `syncMutex`.
3. `listOfWeek` devuelve `null` porque la lista está marcada como borrada.
4. Otra sincronización del mismo teléfono, por ejemplo la del trabajador en segundo plano, recupera entretanto la versión activa que otro miembro modificó en el servidor.
5. La recuperación descarta el borrado local y restaura la lista activa con una versión positiva.
6. `hasPending(family)` devuelve `false`.
7. El ViewModel conserva el `null` obtenido anteriormente y puede solicitar una segunda lista sin preguntar.

El servidor comprueba la versión antes de aplicar el borrado en `SyncService.java:761-778`. La recuperación puede restaurar la fila activa mediante `mergePulled` en `Repositories.kt:295-298`.

**Comprobación propia.** Ejecuté en SQLite en memoria las dos consultas SQL extraídas de `Daos.kt`, intercalando la restauración de la fila. El resultado fue el siguiente.

| Estado | Lista semanal | Pendientes |
|---|---|---|
| Antes de restaurarla | Ausente | `L` |
| Después de restaurarla | `L` | Ninguno |
| Decisión combinando ambas lecturas | Ausente | Ninguno |

La combinación permite el POST. He comprobado el resultado de las consultas y la posibilidad de intercalación mediante lectura del código. No he reproducido la carrera completa con Room y WorkManager.

**Origen.** La sincronización concurrente y la recuperación de borrados son anteriores. La decisión mediante dos lecturas independientes pertenece al flujo nuevo.

**Propuesta mínima.** Obtener la lista semanal y la existencia de pendientes dentro de una misma transacción de lectura de Room. Mantener la llamada HTTP fuera de la transacción. Añadir una prueba que fuerce la restauración entre las lecturas.

**Clasificación.** Aplazable. Requiere una recuperación concurrente en una ventana reducida y circunstancias adicionales al escenario original de R409. Puede producir una lista redundante dentro de la misma familia. No he identificado pérdida de la lista original ni escritura entre familias.

### R415 — Media · Una modificación del menú todavía en vuelo puede quedar fuera de la lista

**Localización**

- `MenuScreen.kt:149-153,173-177,201-209`
- `RecetasViewModel.kt:987-1011,1412-1425`
- `Repositories.kt:1873-1890`
- `WeeklyMenuView.java:464-502,518-547`

**Escenario concreto**

Una semana ya tiene una receta. La persona añade otra y pulsa inmediatamente «Generar lista de la compra» mientras la petición de asignación sigue en curso.

En Android, el selector se cierra al lanzar la operación. El botón continúa disponible porque ya había una receta y la modificación del menú no forma parte de la cola de Room.

Si la generación llega al servidor antes de confirmarse la asignación, la lista puede contener únicamente los ingredientes de la primera receta. La asignación puede terminar correctamente después.

Existe el caso inverso al quitar un plato. En escritorio, `change()` también ejecuta la modificación independientemente del trabajo de generación.

**Origen.** Las modificaciones asíncronas del menú son anteriores al sprint. La posibilidad de solicitar inmediatamente una lista calculada con ese menú aparece con esta funcionalidad.

**Propuesta mínima.** Mantener un contador de modificaciones del menú en curso y deshabilitar temporalmente la generación mientras quede alguna correspondiente a la familia y semana solicitadas. Comprobar también la condición al ejecutar la acción.

Añadir una prueba con una asignación retenida y otra con una retirada retenida.

**Clasificación.** Aplazable. Afecta a operaciones que todavía no se han confirmado ni incorporado al menú visible. R409 protege correctamente los cambios ya guardados en la cola local. No he reproducido dinámicamente esta intercalación.

### R416 — Baja · Las pruebas de recuperación acreditan el POST y la apertura solicitada, pero no la descarga efectiva de la lista recién creada

**Localización**

- `MenuListAfterConflictTest.kt:66-81,153-186,197-204`
- `MenuShoppingListTest.kt:99-112,255-264`
- `MenuShoppingScreenTest.kt:180-221`

**Escenario concreto**

El servidor fingido devuelve el identificador `nueva` al generar la lista. Sin embargo, su `pullSync` devuelve siempre la página con el producto de despensa.

Las pruebas de recuperación pueden terminar satisfactoriamente con `opened == ["nueva"]` aunque la lista generada no haya llegado a Room.

Esto no invalida las comprobaciones negativas de R409. Sí limita la interpretación de las pruebas positivas como demostración de un recorrido completo.

La llegada posterior de una lista a la interfaz está cubierta separadamente por las pruebas de Compose.

**Origen.** Pruebas nuevas de esta ronda.

**Propuesta mínima.** Hacer que el servidor fingido incluya la lista generada en la descarga posterior y comprobar su presencia en `ShoppingListDao`, además de su identificador, familia y fechas. Comprobar también el borrado confirmado y la ausencia de pendientes después de recuperarse del segundo 409.

**Clasificación.** Aplazable. Es una mejora de cobertura.

## 3. Identidad, familia y duplicados en el rango completo

### Android

He seguido la llamada desde `makeShoppingListFromMenu` hasta la preparación y autenticación de la petición HTTP.

- `RecetasViewModel.kt:993-1004` captura la familia y establece `asOneSession`.
- `SessionCallFactory.kt:15-23` conserva la sesión exterior durante las operaciones anidadas.
- `AuthInterceptor.kt:20-24` exige las credenciales de esa sesión.
- `TokenRefreshAuthenticator.kt:37-55` mantiene la identidad al renovar.
- `Repositories.kt:846-852,1177-1187` conserva la familia explícita durante la espera y las distintas rondas.
- `ShoppingListRepository.generateFromMenu`, en `Repositories.kt:1629-1632`, utiliza directamente la familia recibida.

**No he encontrado una ruta nueva que envíe el POST con las credenciales de otra persona o dirigido a otra familia.**

El cambio exclusivo de familia puede permitir que la operación termine en la familia original. Ese comportamiento está declarado y resulta coherente con H324 corregido documentalmente.

### Escritorio

`ShoppingListRepository.java:145-176` conserva la cuenta, la familia y la generación de caché. Tanto el alta manual como la generación utilizan `api.as(scope.account())`.

`ApiClient.java:280-288,298-325` comprueba la identidad de la sesión también durante la renovación. `AppSession.java:110-125` impide recuperar los tokens de una entrada distinta.

La comprobación de listas existentes en `ShoppingListRepository.java:66-100` pagina, contrasta identificadores únicos y totales, reintenta hasta tres veces y rechaza una lectura que continúa siendo inconsistente.

Mantengo H322 sobre la lectura preliminar de `MenuRepository.loadForWeek`. No he encontrado que esa lectura permita generar una lista con la identidad equivocada.

Las demás escrituras del escritorio que ya utilizaban la sesión disponible al ejecutarse siguen fuera del alcance de este sprint.

### Límites de la prevención de duplicados

Continúan existiendo los riesgos ya aceptados en la ronda anterior.

- Dos dispositivos que solicitan simultáneamente la misma semana.
- Cambios concurrentes durante la paginación que conservan los totales y el número de identificadores únicos.
- Una petición cuya respuesta se pierde después de haber sido procesada.

El servidor existente genera una lista nueva y no proporciona una garantía general de idempotencia para esta operación. R414 identifica además una mejora posible exclusivamente en el cliente Android.

## 4. Estado de los hallazgos anteriores

| Hallazgo | Dictamen de ronda 3 |
|---|---|
| R396 | Corregido con la limitación declarada de la descarga inicial de fotos. |
| R397 | Corregido. Se compara también la identidad de la imagen. |
| R398 | Corregido. Se comprueba la existencia de la receta y la primera lectura de ingredientes y pasos. |
| R399 | Corregido. La comparación de productos conserva su identificador. |
| R400 | Corregido. Las altas de escritorio conservan la cuenta original. |
| R401 | Corregido. La familia solicitada se mantiene durante la sincronización. |
| R402 | Corregido en los escenarios revisados de paginación. |
| R403 | Corregido en los escenarios revisados de navegación Android. |
| R404 | Corregido respecto al inicio del cambio de apartado. |
| R405 | Corregido. El botón se libera antes de esperar el aviso. |
| R406 | Corregido. La generación continúa al abandonar el menú de escritorio. |
| R407 | Corregido funcionalmente. Se vuelve a consultar la receta antes del aviso. |
| R408 | Evidencia auxiliar suficiente con las aclaraciones de R413. |
| **R409** | **Corregido en sus escenarios originales.** |
| R410 | Aplazable al 6.2. No he revisado la corrección de otra rama. |
| R411 | Aplazable al 6.2. No he revisado la corrección de otra rama. |
| R412 | Aplazable al 6.2. |
| R413 | Subsanada la carencia documental y de diagnóstico. |

Sobre R413, he localizado `MemPrefs.java`, `envb.sh`, `paralelo.gradle`, las instrucciones para reconstruir el classpath y los diagnósticos completos.

Los dos resultados `ERROR!` quedan explicados. Uno corresponde al agotamiento de la espera de una petición que no debía salir a la red. El otro corresponde al rechazo de una lectura de listas que debía reintentarse.

Son detecciones justificadas de las mutaciones, aunque no equivalen a dos aserciones funcionales fallidas. El clasificador del arnés continúa agrupándolas como pruebas en rojo.

Las reservas H322, H323 y H325 siguen siendo aplazables. H324 queda aclarada en el relevo.

## 5. Evaluación de las pruebas nuevas

Las cuatro pruebas de `MenuListAfterConflictTest` utilizan Room en memoria, `RoomTransactor`, `SyncRepository`, los repositorios implicados y el ViewModel reales. La sesión, el contenedor y la API están simulados.

| Caso | Qué demuestra |
|---|---|
| Ingrediente pendiente y cambio de familia | No se invoca la generación y se conserva la versión pendiente. |
| Borrado pendiente y cambio de familia | No se invoca la generación y el borrado continúa en la cola. |
| Segundo 409 y solicitud posterior | Se realizan dos intentos, se bloquea la primera generación, se informa y se permite la siguiente. |
| Recuperación automática | Se reenvía el ingrediente, desaparecen los pendientes y se solicita una sola generación. |

La prueba adicional de `MenuShoppingListTest.kt:197-216` cubre el aviso, la oferta de la lista existente y el bloqueo de «Crear otra».

### Mutaciones de R409

He contrastado `mutaciones/r409-definiciones.txt` con `mutaciones/r409.txt`.

| Variante | Pruebas | Fallos | Errores |
|---|---:|---:|---:|
| Sin la comprobación | 20 | 4 | 0 |
| Con `hasPending()` sobre la familia activa | 20 | 3 | 0 |
| Con la corrección | 20 | 0 | 0 |

Los resultados registrados respaldan la sensibilidad de las pruebas.

Precisión sobre la primera variante: tres diagnósticos muestran explícitamente la invocación prohibida de `generateShoppingList`. El cuarto falla en la comprobación del mensaje esperado antes de alcanzar la verificación posterior del POST.

Las pruebas demuestran suficientemente la corrección solicitada en R409, con la limitación descrita en R416.

## 6. Validación ejecutada

### Comprobaciones propias

- Verificación del commit solicitado y de su base mediante Git.
- Confirmación de que el escritorio permanece idéntico desde `752b2ff`.
- Confirmación de que el `HEAD` posterior, `d2b76cc7`, no modifica Android ni escritorio respecto al commit revisado.
- Comparación de los dos parches entregados con los diffs correspondientes de Git. Coinciden en las rutas incluidas.
- Revisión de las cinco rutas de coordinación y evidencia excluidas de los parches de producto.
- Cotejo de las 46 fuentes Java y Kotlin entregadas con el contenido del commit.
- `git diff --check` sobre Android y escritorio, sin incidencias.
- Cálculo del SHA-256 de `evidencia.json` y del JSON oficial registrado. Ambos coinciden con la huella solicitada.
- Comprobación de las tres colas de revisión con Node 24.24.0.
- Recuento independiente de resultados por clase en `tests.txt`.
- Inspección de los diagnósticos de mutaciones, incluidas las dos variantes de R409 y los dos errores de ejecución anteriores.
- Comprobación SQL en SQLite en memoria del escenario de R414.
- Revisión manual de autorización, aislamiento familiar, vinculación de sesión, integridad de sincronización y tratamiento de errores mediante `owasp-security`.

**Limitación de gobernanza.** Ejecuté `validate-review-ledger.mjs --authorship`, pero terminó con `EPERM` al intentar crear un directorio temporal para comprobar los merges. No lo considero superado en esta revisión.

`owasp-compliance-checker` no está disponible en este entorno. No atribuyo un PASS automatizado de cumplimiento OWASP.

### Evidencia aportada y contrastada

| Perfil | Pruebas | Omitidas | Fallos | Errores |
|---|---:|---:|---:|---:|
| Android | 821 | 0 | 0 | 0 |
| Escritorio | 349 | 1 | 0 | 0 |
| **Total** | **1.170** | **1** | **0** | **0** |

La omitida pertenece a `TokenVaultTest`. El JSON oficial registra código de salida cero para ambos perfiles.

El informe de seguridad aportado registra cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a ejemplos conocidos. No registra bloqueantes.

He contado 108 entradas `cazado` en los resultados de mutaciones anteriores. Las 650 comprobaciones generales y las 95 específicas de compra con ventana real pertenecen igualmente a la ronda 2.

## 7. Validación no ejecutada

- Gradle, Maven, compilaciones y suites de pruebas, conforme al encargo.
- Reejecución de las mutaciones y de los escáneres de seguridad.
- Reproducción completa de R414 con Room y WorkManager o de R415 con peticiones HTTP retenidas.
- Recorridos con ventana real sobre el nuevo commit.
- Teléfono físico, Android 15 o posterior y TalkBack.
- Versión de publicación, instalador y servidor de producción.
- Revisión de la rama independiente del sprint 6.2.
- Gate de integración.

El recorrido de Android 13 del 24 de diciembre es evidencia histórica anterior a los últimos arreglos.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 8. Cierre

**Bloqueantes de Codex: ninguno.**

**Reservas aplazables:** R410, R411, R412, R414, R415 y R416. Recomiendo priorizar R414 entre las nuevas por afectar a la prevención de duplicados.

**Revisión independiente pendiente:** Google Antigravity, ronda 3, sobre el mismo commit y evidencia, según el registro consultado.

Mi dictamen favorable con reservas cubre el rango completo solicitado. La aprobación global de la tarea H queda sujeta al segundo dictamen independiente y a las comprobaciones de gobernanza correspondientes. No implica autorización de integración.
