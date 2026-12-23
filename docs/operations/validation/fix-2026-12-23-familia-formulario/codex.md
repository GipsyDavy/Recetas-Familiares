Commit: c0de4b09d2ab3da0bf50731d40ccad38498f584d
Evidencia-SHA256: f6c0e9a00a834f05ac6dab56056baa59b65ad243009776383921e41da9ba4531
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-familia-formulario` · Ronda 2 de 3.

**Nada impide aprobar dentro del ámbito solicitado.** R150 y R151 están resueltos. R113 y R121 quedan corregidos en los escenarios examinados. No encuentro regresiones funcionales introducidas en recetas.

Quedan dos observaciones menores sobre la capacidad de las pruebas para detectar determinadas regresiones futuras.

## 1. Hallazgos

| ID | Severidad | Origen | Impide aprobar |
|---|---|---|---|
| R160 | Baja | Prueba modificada en la ronda 2 | No |
| R161 | Baja | Cobertura de H140 en 2.2b | No |

### R160 — Baja — La prueba de los avisos depende de las mismas constantes que producción

**Ubicación**

- `NewItemFormsRenderTest.kt:78-85`
- `RecetasViewModel.kt:99-100`
- `StockScreens.kt:423-432`

**Escenario concreto**

La prueba construye las expectativas utilizando `INVALID_STOCK_QUANTITY` e `INVALID_STOCK_THRESHOLD`, las mismas constantes que utiliza el formulario.

Si ambas constantes volvieran a contener el mismo mensaje genérico, la comparación `it == problem` sería verdadera para las dos entradas. La prueba podría seguir pasando con un único aviso visible, aunque hubiera reaparecido el problema de comunicación de R150.

También podría pasar si se eliminara de ambos textos la explicación sobre los números negativos.

Los mensajes actuales son correctos. La reserva afecta exclusivamente a la cobertura de regresión.

**Propuesta mínima**

Comprobar independientemente que el aviso correspondiente identifica el campo y expresa que el valor debe ser igual o mayor que cero. Puede hacerse mediante fragmentos de texto esperados en la prueba, manteniendo las comprobaciones actuales de visibilidad y ausencia del otro aviso.

**Aplazable.** No exige otra ronda de corrección.

### R161 — Baja — El escenario específico de H140 sigue sin una prueba dirigida comprometida

**Ubicación**

- `FavoriteSyncSequencesTest.kt:137-143`
- `FavoriteSyncSequencesTest.kt:268-273`

**Escenario concreto**

El filtro nuevo exige que la entrada de `sent_changes` corresponda al identificador de una retirada pendiente con `syncVersion == 0L`. La implementación es correcta para H140.

Sin embargo, las secuencias comprometidas siguen teniendo tres y cuatro pasos. El contraejemplo documentado en `anterior-antigravity.md`, apartado H140, necesita cinco.

Partiendo de `REMOVED`:

1. `TOGGLE`
2. `PUSH_NEVER_ARRIVES`
3. `TOGGLE`
4. `SYNC`
5. `TOGGLE_TWICE`

Puede quedar una entrada de envío anterior junto a una retirada pendiente de otro identificador. Es precisamente la distinción que introduce el nuevo filtro.

La suite comprometida no reproduce esa secuencia concreta. Por tanto, la corrección está respaldada por inspección estática, pero falta una prueba dirigida que conserve ese contraejemplo.

**Propuesta mínima**

Añadir una prueba específica con esos cinco pasos y comprobar que la situación no se clasifica como ambigua y que se conserva la marca posterior de la otra persona.

No hace falta ampliar todo el recorrido combinatorio a cinco pasos.

**Aplazable.** Afecta al simulador de pruebas. El código de producción de favoritos permanece intacto.

## 2. Correcciones de la ronda 1

### R150 — Resuelto

`RecetasViewModel.kt:99-100` define dos avisos diferenciados.

- Cantidad: «La cantidad debe ser un número igual o mayor que cero, por ejemplo 1,5».
- Umbral: «El umbral debe ser un número igual o mayor que cero, por ejemplo 1,5».

En `StockScreens.kt:403-441` he comprobado que:

- Cada campo mantiene su propio estado de error.
- Corregir un campo elimina su aviso.
- Un umbral inválido oculto vuelve a mostrarse.
- Los dos errores pueden coexistir.
- La validación fallida impide llamar a `onSave`.
- Los avisos mantienen la semántica de región activa para accesibilidad.

`NewItemFormsRenderTest.kt:73-110` cubre entradas mal formadas, negativas, corrección posterior, coma decimal y umbral oculto.

R160 es una mejora adicional de la prueba. No invalida la corrección funcional de R150.

### R151 — Resuelto

`ConcurrentEditSyncTest.kt:1435-1451` incorpora las dos comprobaciones solicitadas:

- La primera sincronización debe terminar con `IOException`.
- La marca local pendiente debe tener registrada exactamente la versión esperada `5L`, localizada mediante su propio identificador.

La descarga posterior introduce la retirada remota en versión 5 y comprueba que desaparecen tanto la marca visible como el alta pendiente.

La frontera de igualdad queda establecida explícitamente antes de comprobar el resultado.

## 3. Revisión funcional

### R113 — Familia de apertura de despensa y notas

**Resultado favorable.**

He seguido el recorrido completo desde la apertura del formulario hasta la escritura en Room.

| Punto | Comprobación |
|---|---|
| `RecipeInput.kt:26-27` | `FormOwner` contiene familia, persona y generación de caché. |
| `Repositories.kt:130-133` | La captura conserva el orden anterior de lectura de la generación y rechaza una identidad incompleta. |
| `NotesScreens.kt:97-105` | El propietario se captura mediante `remember` al abrir el alta. |
| `StockScreens.kt:115-123` | El propietario se captura del mismo modo. |
| `RecetasViewModel.kt:1017-1022,1071-1072` | Se transmite el propietario recibido del formulario. |
| `Repositories.kt:701-717,1654-1666` | La comparación se realiza dentro de la transacción y la entidad utiliza `owner.familyId`. |
| `Repositories.kt:766-768` | `RoomTransactor` ejecuta el bloque mediante `withTransaction`. |
| `AppContainer.kt:80-86` | Los repositorios comparten la sesión y el transactor de producción. |

El cambio de familia mientras se espera la transacción queda cubierto por la ubicación de la comprobación.

Además, la construcción de la entidad utiliza la familia capturada originalmente. Una modificación posterior de la familia activa no redirige esa entidad a la nueva familia.

Conviene precisar el límite técnico de esta garantía. Room y `SessionStore` no forman una única transacción atómica. Un cambio posterior a la última comparación todavía puede coincidir temporalmente con la escritura. En ese caso, la entidad sigue destinada a la familia original. No he identificado una vía introducida por este cambio que sustituya ese destino por la nueva familia.

`RecetasViewModel.kt:1032-1058` conserva el comportamiento esperado ante un rechazo: comunica el motivo y termina antes de ejecutar `onSaved()` y `syncSoon()`.

### Cobertura de R113

`FormOwnerTest.kt` comprueba:

- Cambio de familia.
- Cambio de persona.
- Cambio exclusivo de generación.
- Cambio previo al guardado.
- Cambio al entrar en el transactor.
- Ausencia de sesión al abrir.
- Guardado correcto cuando la identidad permanece estable.
- Rechazo de la creación de listas ante cambios equivalentes.

La intervención `beforeWriting()` está colocada antes de ejecutar la transacción real de Room. Esto permite distinguir una comprobación realizada fuera del transactor de la que se realiza dentro.

`NewItemFormsRenderTest.kt:45-70` comprueba la conservación del propietario de apertura en las dos pantallas.

`RecetasViewModelTest.kt:320-335,390-407` comprueba la transmisión del propietario y el comportamiento ante errores de guardado.

Las pruebas se complementan adecuadamente entre pantalla, ViewModel y persistencia.

### Listas de la compra

`Repositories.kt:1482-1492` captura el propietario al comenzar `createList`, lo comprueba nuevamente dentro de la transacción y escribe con la familia capturada.

Resulta proporcionado al flujo descrito de creación inmediata con nombre automático.

El cambio conserva el retorno `null` cuando no puede crearse la lista.

### R121 — Cantidades y umbrales de despensa

**Resultado favorable.**

`StockScreens.kt:435-441` utiliza el analizador compartido de `RecetasViewModel.kt:115-116`.

| Entrada | Comportamiento comprobado por inspección |
|---|---|
| `1,5` | Acepta `1.5`. |
| `1.5` | Acepta `1.5`. |
| `0` | Acepta cero. |
| Campo vacío | Conserva la posibilidad de eliminar voluntariamente el valor opcional. |
| `1,5,2` | Rechaza y muestra el aviso correspondiente. |
| `-1` | Rechaza y explica el límite inferior. |
| `NaN` o infinito | Rechaza por falta de finitud. |
| Umbral inválido oculto | Despliega la sección avanzada y bloquea el guardado. |

Se mantiene la validación adicional del repositorio sobre los límites admitidos por el servidor, en `Repositories.kt:115-127,745-747`.

La conversión silenciosa de una entrada inválida en un valor ausente queda corregida.

### Recetas — Regresiones por el cambio de nombre

No he encontrado cambios funcionales derivados de la sustitución de `RecipeOwner` por `FormOwner`.

- Se mantienen los tres componentes de la identidad.
- Se conserva el orden de captura.
- `RecipeFormScreen.kt:85` sigue utilizando `remember`.
- `Repositories.kt:580-591` mantiene la comprobación dentro de la transacción.
- Se conservan las excepciones y los mensajes propios de recetas.
- La instancia de `SessionStore` utilizada por el ViewModel coincide con la suministrada al repositorio.

Las adaptaciones de `RecipeSaveTest.kt` y `RecipeFormRenderTest.kt` son coherentes con el cambio.

## 4. Pruebas heredadas del sprint 2.2

### R140 — Igualdad de versiones

**Resuelto.**

La prueba dirigida representa el caso que distingue `>=` de `>` en `Repositories.kt:950-955`.

La marca inicial está en versión 3, la nueva marca local espera la versión 5 y la retirada remota llega exactamente en esa versión.

Con la comparación actual, `settledMarks` descarta la marca local que no debe repetirse. Con una comparación estricta, la igualdad dejaría de satisfacer la condición.

La prueba comprueba ahora explícitamente tanto la preparación del escenario como su resultado. La detección efectiva de la mutación ha sido comunicada por el implementador y no la he reproducido.

### R141 — Convergencia de marcas ambiguas

**Resuelto.**

`FavoriteSyncSequencesTest.kt:236-261` elimina el retorno anticipado asociado a `looksLikeOurLostMark()`.

En el caso ambiguo:

1. Se ejecuta la intervención de la otra persona.
2. Se realizan los dos intentos finales de sincronización.
3. Se exige que el estado visible coincida con el servidor.
4. Se exige que no queden altas ni retiradas pendientes.

La comparación del servidor consigo mismo en la rama ambigua es redundante, pero no elimina las comprobaciones importantes de convergencia y ausencia de pendientes.

En los casos no ambiguos se mantiene la exigencia de la intención esperada.

### H140 — Filtrado por pendientes

**Resuelto por inspección estática, con la reserva R161.**

`FavoriteSyncSequencesTest.kt:268-273`:

- Descarta la ambigüedad si existe una marca activa pendiente.
- Selecciona únicamente retiradas pendientes sin confirmar.
- Relaciona los identificadores seleccionados con `sent_changes`.
- Exige la versión esperada correspondiente.

Es coherente con la selección de retiradas de `unmarkedAfterwards` en `Repositories.kt:930-940`.

Una entrada huérfana de otro identificador deja de justificar por sí sola la clasificación ambigua.

## 5. Validación

### Ejecutada directamente en solo lectura

| Comprobación | Resultado |
|---|---|
| Base y ascendencia del commit revisado | Correctas |
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia versionada vigente | Coincide |
| Correspondencia entre `owned_paths` y archivos Android modificados | Coinciden los 16 |
| Diferencias Android entre el commit revisado y `HEAD` (`c6b05aa`) | Ninguna |
| `git diff --check` del rango completo | Código 0 |
| Recuento independiente de `tests.txt` | 38 clases, 413 pruebas |
| Omisiones, fallos y errores declarados por clase | 0 |
| Consultas de las tres colas de revisión | Ejecutadas |
| Validador de autoría | Incompleto por `EPERM` al crear un directorio temporal |

He contrastado los parches, las correcciones de la ronda anterior, los informes previos pertinentes y las implementaciones y pruebas afectadas.

### Evidencia aportada por el implementador

- `gradle testDebugUnitTest --rerun-tasks`, código de salida 0 según `evidencia.json`.
- 413 pruebas sin omisiones, fallos ni errores según `tests.txt`.
- APK de depuración generado según el relevo.
- Semgrep sin hallazgos según `scan.txt`.
- TruffleHog con tres coincidencias no verificadas en ejemplos de prueba, sin bloqueantes según `scan.txt`.
- 22 mutaciones detectadas según el informe del implementador.

### No ejecutada directamente

- Gradle, compilación y pruebas Android.
- Reproducción de las 22 mutaciones.
- Semgrep y TruffleHog.
- Comprobación de la aplicación en emulador o dispositivo real.
- Compilación release y actualización desde la 1.5.0 instalada.
- Validación completa de autoría y gate de integración.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 6. Decisión de cierre

**Impide aprobar:** ningún hallazgo funcional dentro del alcance solicitado.

**Puede pasar a una tarea posterior:**

- R160, independencia de las expectativas de los mensajes.
- R161, prueba dirigida de la secuencia de cinco pasos de H140.
- Las limitaciones anteriores de desplazamiento y rotación de los formularios.
- Los residuos anteriores R142, H141, R112, R92 y C1 ya registrados.

No he extendido esta revisión a las demás vías de creación de datos ni a los módulos excluidos expresamente del encargo.

**Revisión independiente pendiente:** Google Antigravity, ronda 1, según el registro consultado.

Mi revisión es favorable con las dos reservas menores indicadas. No solicito una tercera ronda por ellas. La aprobación global de la tarea H queda sujeta al segundo veredicto independiente y a las comprobaciones de gobernanza correspondientes.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
