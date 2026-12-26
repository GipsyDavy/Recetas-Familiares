Commit: e7d2e401bfa7b35bdd6d369d94e03dce6314b8ca
Evidencia-SHA256: 448692cdbe5773fcb8174b04db0155e24a96d1c079f111159cc6ddd5dc1ab3e7
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 3 de 3.** Impiden aprobar R324 y R325. Ambos presentan secuencias concretas que las pruebas aportadas no cubren. R326 es anterior a la tarea y puede tratarse por separado.

## 1. Estado de los hallazgos de la ronda 2

| Hallazgo | Dictamen |
|---|---|
| R319 | **Cerrado.** El aviso visible y el que espera turno se cancelan al cambiar de familia. El flujo no reproduce mensajes a suscriptores posteriores. |
| R320 | **Cerrado.** `Household` identifica la familia consultada y el detalle descarta los resultados de otra familia. |
| R321 | **Parcialmente corregido.** Se resuelven la espera de la transacción, la pérdida de permisos durante esa espera y la creación de listas vacías. Queda R324. |
| R322 | **Cerrado el escenario concreto de doble pulsación.** `toldAt` impide la confirmación redundante de aquella consulta. Queda otra modalidad de confirmación tardía en R325. |
| R323 | **Cerrado para el escenario solicitado.** La incorporación del resultado del guardado comprueba familia, cuenta y receta. |

## 2. Hallazgos

### R324 — Alta — La creación de una lista puede adoptar una familia distinta de la que superó la autorización

**Introducido por esta tarea. Impide aprobar.**

- `RecetasViewModel.kt:955-961,974-978`
- `Repositories.kt:133-135,1599-1607,1643-1655,1663-1670`
- `SessionStore.kt:93-100`
- `RecetasViewModel.kt:520-526`

La nueva transacción empieza comprobando `allowed()`. Sin embargo, cuando no existe una lista abierta, `createList()` obtiene nuevamente el propietario de `sessionStore.formOwner()` después de esa comprobación.

La transacción de Room protege las operaciones de base de datos. El cambio de familia se realiza mediante preferencias y flujos independientes de esa transacción.

**Escenario concreto**

1. Una persona administra A y B. En A no hay ninguna lista abierta.
2. Pulsa «+ Lista» para incorporar un ingrediente de una receta de A.
3. La consulta termina y `addToListOrNew(null, …)` obtiene la transacción.
4. `allowed()` comprueba correctamente A, la cuenta y el permiso.
5. Antes de que `createList()` capture el propietario, el hilo principal cambia la familia activa a B. También puede producirse mediante la actualización automática de familias.
6. `createList()` captura B. Su segunda comprobación compara B con B y permite crear la lista.
7. `addItem()` obtiene también B. La lista recién creada pertenece a B, por lo que supera `liveList()`.
8. La transacción confirma conjuntamente la lista y el ingrediente de A en B.
9. `say()` descarta la confirmación porque ya no está activa A. La escritura, sin embargo, ya se ha realizado.

No hace falta que haya un punto de suspensión explícito entre las líneas 1666 y 1667. La transacción y la modificación de las preferencias pueden ejecutarse en hilos distintos.

El caso de una lista existente tiene una protección adicional porque su identificador ya pertenece a la familia original. El caso especialmente problemático es la creación de una lista nueva.

**Propuesta mínima**

- Pasar a `addToListOrNew()` el propietario esperado, capturado al iniciar la operación.
- Crear la lista utilizando exclusivamente la familia de ese propietario.
- Comprobar la lista existente y escribir el producto contra esa misma familia.
- Revalidar propietario y permiso antes de confirmar la transacción, provocando su reversión si han cambiado.

La corrección debe impedir que una lectura posterior de la sesión determine un destino diferente.

Añadir una prueba determinista con Room que cambie A por B después de superar la primera autorización y antes de capturar el propietario de la nueva lista. Comprobar las filas pendientes de **ambas familias**.

**Evidencia insuficiente actualmente**

`ConcurrentEditSyncTest.kt:745-760` demuestra que se consulta el permiso después de obtener la transacción. No modifica la sesión después de superar esa consulta.

`ConcurrentEditSyncTest.kt:762-773` demuestra la reversión de una lista nueva cuando falla el producto y el funcionamiento normal de los dos caminos. Tampoco cambia el propietario durante la transacción.

La atomicidad conseguida es correcta. Falta asegurar que el destino de las dos escrituras coincide con el propietario autorizado originalmente.

### R325 — Alta — Una primera confirmación tardía puede dar por vista una novedad posterior a la apertura

**Introducido por esta tarea. Impide aprobar.**

- `RecetasViewModel.kt:1421-1443,1454-1468`
- `RecetasApp.kt:135,594-599`
- `ProfileScreen.kt:352-359`
- `RecetasViewModelTest.kt:279-297,338-356`
- `FamilyActivityService.java:90-93`
- `UserSectionLastSeenRepository.java:35-47`

`toldAt` resuelve la repetición de una confirmación ya enviada. Sin embargo, sigue existiendo una confirmación diferida cuando la persona abrió una sección sin indicador visible y posteriormente llega una respuesta antigua con novedades.

El servidor confirma hasta el último cambio disponible cuando ejecuta `markLatestSeen()`. La petición de confirmación no contiene la versión de la actividad que originó la consulta.

**Escenario concreto**

1. En Perfil se solicita la actividad familiar. El servidor obtiene `NOTE=true` por una nota anterior. La respuesta se retrasa.
2. El teléfono todavía no muestra el indicador de notas.
3. La persona abre Familia. `markSectionSeen("NOTE")` registra la apertura en `openedUntold`, sin enviar confirmación.
4. La persona abandona Familia y vuelve a Recetas.
5. Otro miembro publica una nota nueva. Su aviso en tiempo real no llega al teléfono.
6. Llega la respuesta retrasada del paso 1.
7. Se cumple la condición de `RecetasViewModel.kt:1439` porque la apertura es posterior a la consulta y todavía no se había enviado ninguna confirmación.
8. `tellSectionSeen("NOTE")` llama al servidor.
9. `markLatestSeen()` registra como vista también la nota del paso 5, publicada después de abandonar Familia.

La siguiente consulta puede devolver `NOTE=false`. La segunda nota sigue almacenada, pero se ha perdido su indicador de novedad sin que nadie la haya abierto.

La diferencia respecto a R322 es que **aquí basta una pulsación y una única confirmación**. No interviene ninguna confirmación redundante.

**Comprobación de la condición**

| Estado | Valor posible |
|---|---:|
| `asked` | 1 |
| `activityChangedAt["NOTE"]` | 2 |
| `openedUntold["NOTE"]` | 2 |
| `toldAt["NOTE"] ?: 0` | 0 |
| `news` | `true` |

Con estos valores se ejecuta la confirmación de la línea 1441. La publicación posterior que no produjo un aviso local no modifica ninguno de esos valores.

**Propuesta mínima**

Dentro del contrato actual, evitar que una respuesta atrasada provoque por sí sola una escritura de lectura en el servidor cuando la sección ya se abandonó.

La alternativa conservadora consiste en mantener pendiente la novedad y confirmarla en una apertura efectiva posterior. Puede reaparecer un indicador de algo ya consultado, pero se evita silenciar una publicación posterior que el dispositivo desconoce.

Si se quiere conservar la confirmación diferida con garantías completas, hará falta identificar la actividad concreta que se confirma. Eso corresponde a otro alcance contractual.

Añadir una regresión con respuesta retenida, apertura sin indicador, salida de la sección y publicación posterior sin aviso en tiempo real. Debe comprobarse que la respuesta antigua no confirma esa publicación.

**Origen**

En `53ca3d3`, `markSectionSeen()` retornaba cuando la sección no tenía indicador y `applyActivitySnapshot()` únicamente sustituía el conjunto local de novedades. La escritura diferida desde una respuesta se introduce en esta tarea.

La falta de recepción del aviso puede pertenecer al trabajo posterior de reconexión. La decisión de confirmar automáticamente desde una respuesta anterior pertenece al código revisado.

### R326 — Media — La barra inferior permite confirmar una sección mientras continúa visible la búsqueda global

**Anterior a esta tarea. Aplazable.**

- `RecetasApp.kt:513-534,590-599,638-653`
- `RecetasViewModel.kt:1454-1468`

Con una búsqueda global de dos o más caracteres, el contenido principal continúa mostrando `GlobalSearchScreen`. La barra inferior permanece disponible y su pulsación modifica `tab` y ejecuta `markSectionSeen()` sin cerrar la búsqueda.

**Escenario concreto**

1. Hay novedades de notas.
2. La persona abre la búsqueda global y escribe un término de dos o más caracteres que no devuelve esas notas.
3. Pulsa Familia en la barra inferior.
4. Se confirma la lectura de `NOTE`.
5. La búsqueda continúa visible. Las notas de Familia todavía no se han presentado.
6. La persona puede pulsar otra sección y cerrar la búsqueda sin haber visto las notas.

He comprobado que el commit base ya permitía este recorrido mediante la pestaña Notas. La tarea amplía el acceso a la búsqueda y reorganiza las pestañas, pero el defecto de navegación ya existía.

**Propuesta mínima**

Cerrar la búsqueda al seleccionar una pestaña inferior y vincular la confirmación a la presentación efectiva de su contenido.

Añadir una prueba de navegación con búsqueda activa que compruebe tanto la pantalla resultante como la llamada de confirmación.

**No lo considero motivo independiente para rechazar esta ronda.**

## 3. Dictamen sobre las pruebas nuevas

| Prueba | Qué demuestra | Límite |
|---|---|---|
| `FamilyChangeScreenTest.kt:329-363` | Retirada del aviso de compra visible y del que espera detrás del aviso de actualización. | Utiliza un repositorio simulado. Es suficiente para R319. |
| `RecetasViewModelTest.kt:970-994` | Conservación de la identidad de la familia tras retirar suscriptores durante seis segundos y retrasar la consulta siguiente. | Comprueba el estado del modelo. |
| `RecipeDetailScreenTest.kt:167-188` | El detalle no interpreta la despensa retenida de otra familia ni ofrece la incorporación prematuramente. | Complementa correctamente la prueba anterior. |
| `ConcurrentEditSyncTest.kt:745-760` | El permiso se consulta dentro de una transacción real de Room después de esperar otra escritura. | No cubre el cambio de propietario posterior a la autorización. |
| `ConcurrentEditSyncTest.kt:762-773` | Reversión de la lista nueva sin producto y persistencia correcta con lista nueva y existente. | Mantiene constante la identidad de la sesión. |
| `RecetasViewModelTest.kt:945-968` | Rechazo de escrituras simuladas cuando cambia el permiso o la familia durante la espera. | El doble de prueba ejecuta la autorización y la escritura simulada conjuntamente. |
| `RecetasViewModelTest.kt:338-356` | Una segunda pulsación no repite la confirmación ante la respuesta pendiente. | Cubre R322. No representa R325. |
| `RecetasViewModelTest.kt:279-297` | La respuesta retenida provoca una confirmación si se abrió la sección mientras se esperaba. | Precisamente admite la escritura que resulta problemática en R325. No representa actividad posterior en el servidor. |
| `RecetasViewModelTest.kt:996-1026` | El resultado tardío de crear una valoración no contamina otra receta, familia o cuenta. | No ejercita directamente `update()`, aunque ambos caminos comparten la comprobación posterior. |

Las dos pruebas nuevas de `ConcurrentEditSyncTest` utilizan efectivamente una base Room en memoria y `RoomTransactor`. La sesión está simulada. Es una distinción importante para interpretar su cobertura.

### H271, H272 y H273

- **H271:** la conversión mediante `dp.toSp()` y el interlineado en `em` son coherentes con el objetivo. `SpokenOnceTest.kt:91-122` comprueba la ausencia de desbordamiento de «Empezar» y la posición y altura del texto secundario. No demuestra por sí sola todas las combinaciones de tamaño, duración y dispositivo.
- **H272:** las modificaciones eliminan las duplicaciones identificadas en la representación semántica. Queda pendiente la comprobación auditiva real con TalkBack.
- **H273:** confirmado `targetSdk = 36` en `android/app/build.gradle.kts:27`. No mantengo la reserva basada en un supuesto `targetSdk < 35`.

No he identificado un nuevo bloqueo de accesibilidad o de acceso a funciones derivado de estas tres correcciones.

## 4. Validación

### Ejecutada directamente

- Lectura del relevo, registro, tabla de modelos y documentación operativa pertinente.
- Consulta de las colas de los tres agentes con Node `v24.24.0`.
- Comprobación de los identificadores completos de los commits base y revisado.
- Verificación SHA-256 de `evidencia.json` y del archivo de evidencia registrado. Ambos coinciden con la huella solicitada.
- Comparación del commit revisado con el árbol actual. El `HEAD` es `3fa9e76`, con cambios posteriores de coordinación y sin diferencias Android respecto a `e7d2e40`.
- `git diff --check 53ca3d3 e7d2e40 -- android`, código de salida 0.
- Revisión estática de las correcciones, sus dependencias directas, las pruebas y los escenarios de concurrencia.
- Contraste con el código anterior para distinguir defectos introducidos y preexistentes.
- Comprobación de la semántica del servidor de confirmación de actividad, exclusivamente para determinar el efecto de las llamadas Android.
- Revisión de aislamiento y autorización conforme a `owasp-security`.

### Evidencia aportada por el implementador

| Evidencia | Resultado registrado |
|---|---|
| Android | 589 pruebas, 0 omitidas, 0 fallos o errores |
| Ejecución registrada en `evidencia.json` | Código de salida 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas, 0 verificadas |
| Mutaciones | 62 de 62 detectadas en el resultado final |

He comprobado los 62 registros de detección y la explicación de los dos casos que escaparon inicialmente. Las mutaciones `f1` a `f6` respaldan las correcciones concretas de esta ronda. No representan las secuencias de R324 y R325.

### No ejecutada o no completada

- Gradle, Maven, compilación y repetición independiente de las pruebas, conforme al encargo.
- Repetición de Semgrep, TruffleHog o las mutaciones.
- Reproducción dinámica de R324 y R325. Son hallazgos de revisión estática con secuencias derivadas del código.
- Teléfono real, emulador, TalkBack, Android 15 o posterior e inspección de guiones automáticos.
- `validate-review-ledger.mjs --authorship` se intentó y terminó con `EPERM` al solicitar un directorio temporal `recetas-merge-tree-*`. No declaro validada la autoría completa.
- `owasp-compliance-checker` no está disponible en esta sesión. No declaro un resultado de conformidad automática.

No he modificado archivos del proyecto, realizado commits ni lanzado subagentes.

## 5. Decisión de cierre

| Hallazgo | Origen | Decisión |
|---|---|---|
| R324 | Tarea actual | **Bloquea.** Posible escritura de un ingrediente en otra familia. |
| R325 | Tarea actual | **Bloquea.** Posible pérdida definitiva del indicador de una novedad no abierta. |
| R326 | Anterior a la tarea | Aplazable. |

Los residuos ya identificados del escritorio, formularios, reconexión, chat y filtro de despensa mantienen su clasificación anterior. No los incorporo como bloqueantes adicionales.

**Revisión independiente pendiente según el registro consultado:** Google Antigravity, ronda 3, diseño, accesibilidad y coherencia visual.

Al haberse agotado la tercera ronda de Codex sin veredicto favorable, corresponde la escalada prevista en `AGENTS.md` §4. Recomiendo corregir R324 y R325 mediante una sucesora H. No recomiendo aceptar el riesgo de una escritura en otra familia.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

**Dos bloqueantes. Una reserva aplazable. No recomiendo integrar este commit.**
