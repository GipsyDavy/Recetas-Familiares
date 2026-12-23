Commit: 91d55b54540d1a08d463c5db1cbf18c162c3f8d1
Evidencia-SHA256: 6a4aa20efa7cf80f6910048b2a05accfc7b832170ae700c88ba423a7986c2707
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-familia-formulario` · Ronda 1 de 3.

**Informe parcial.** La revisión funcional es favorable con dos reservas menores. No puedo completar la búsqueda de vulnerabilidades ni de vías de elusión del aislamiento familiar solicitada. Tampoco puedo confirmar el modelo y esfuerzo efectivos exigidos para H. Por ello, este informe no debe contabilizarse como una revisión H favorable.

## 1. Hallazgos

| ID | Severidad | Origen | Impide aprobar por sí solo |
|---|---|---|---|
| R150 | Baja | Introducido en 2.2b | No |
| R151 | Baja | Cobertura de pruebas de 2.2b | No |

### R150 — Baja — El mensaje de cantidad inválida resulta incorrecto para negativos y umbrales

**Ubicación**

- `StockScreens.kt:423-435`
- `RecetasViewModel.kt:98,113-114`

**Escenario concreto**

La persona introduce una cantidad válida de `2` y un umbral de `-1`. Al guardar, el formulario muestra el umbral y bloquea correctamente el guardado, pero presenta el mensaje:

> La cantidad debe ser un número, por ejemplo 1,5

El umbral ya contiene un número. El problema es que resulta negativo. Además, el mensaje menciona la cantidad cuando el campo incorrecto es el umbral.

La validación evita la pérdida del valor anterior. La explicación puede confundir a la persona que intenta corregirlo.

**Propuesta mínima**

Usar en despensa un mensaje específico según los campos afectados, por ejemplo:

- «La cantidad debe ser un número igual o mayor que cero.»
- «El umbral debe ser un número igual o mayor que cero.»

Añadir un caso de interfaz con un umbral negativo.

**Origen:** la constante y el analizador son anteriores. Su utilización en esta pantalla se introduce en 2.2b.

**Aplazable.**

### R151 — Baja — La prueba dirigida de R140 no comprueba explícitamente la precondición de igualdad

**Ubicación**

- `ConcurrentEditSyncTest.kt:1435-1448`
- `Repositories.kt:950-955`

**Escenario concreto**

La prueba parte de un favorito en versión 3, realiza dos cambios locales, simula una subida fallida y recibe una retirada remota en versión 5.

El escenario corresponde al solicitado en R140. Sin embargo, la prueba no comprueba directamente que la marca local pendiente tenga registrada exactamente la versión esperada 5 antes de la descarga.

Además, en la línea 1440 se consume el resultado de `runCatching` sin comprobar que la excepción sea la `IOException` prevista.

Un cambio futuro en la preparación del escenario podría hacer que la prueba dejase de ejercitar la frontera de igualdad sin que su propósito resultase evidente.

**Propuesta mínima**

Antes de preparar la descarga remota:

1. Comprobar que la primera sincronización falla por la causa prevista.
2. Obtener el identificador de la marca local pendiente.
3. Comprobar que su versión esperada registrada es exactamente `5L`.

Conservar las comprobaciones finales actuales.

**Origen:** prueba nueva de 2.2b. La comparación de producción es anterior y permanece intacta.

**Aplazable.** La mutación detectada que comunica el implementador constituye evidencia adicional favorable, aunque no la he reproducido.

## 2. Revisión de las correcciones conocidas

### R113 — Despensa y notas

La implementación observada sigue el diseño declarado.

| Componente | Comprobación estática |
|---|---|
| `RecipeInput.kt:26-27` | `FormOwner` conserva los tres atributos de `RecipeOwner`. |
| `Repositories.kt:130-133` | La extensión obtiene generación, familia y persona. |
| `NotesScreens.kt:97-107` | Captura el propietario al abrir el formulario mediante `remember`. |
| `StockScreens.kt:115-125` | Aplica el mismo patrón. |
| `Repositories.kt:703-717` | El alta de despensa comprueba el propietario dentro de la transacción. |
| `Repositories.kt:1654-1667` | El alta de notas aplica la misma comprobación. |
| `RecetasViewModel.kt:1035-1055` | Ante un problema, emite el mensaje y omite `onSaved`. |

`AppContainer.kt:80-86` confirma que los repositorios afectados reciben el `RoomTransactor` de la aplicación.

`FormOwnerTest.kt:48-73` cubre cambios independientes de familia, persona y generación, además de la ausencia de propietario al abrir el formulario.

Las pruebas de interfaz y de ViewModel complementan las del repositorio al comprobar la propagación del propietario original.

**Resultado funcional favorable para el escenario concreto de R113.**

La prueba utiliza un cambio de estado simulado antes de entrar en la transacción. Su alcance no equivale a ejecutar una carrera real entre el cierre de sesión, el vaciado de Room y la escritura concurrente.

### Listas de la compra

`Repositories.kt:1482-1494` incorpora la comprobación dentro de la transacción.

`RecetasViewModel.kt:858-867` confirma que la creación utiliza un nombre automático y que, si el repositorio devuelve `null`, se informa del problema sin abrir la lista.

`FormOwnerTest.kt:75-87` cubre los tres cambios simulados antes de escribir.

**Resultado funcional favorable dentro de ese alcance.**

### R121 — Cantidades y umbrales

`StockScreens.kt:434-439` distingue correctamente entre un campo vacío y un campo no vacío que no puede interpretarse.

| Entrada | Resultado esperado según el código |
|---|---|
| `1,5` | `1.5` |
| `1.5` | `1.5` |
| `0` | Aceptada |
| Campo vacío | `null` |
| `1,5,2` | Guardado bloqueado |
| `-1` | Guardado bloqueado |
| `NaN` | Guardado bloqueado |
| `Infinity` | Guardado bloqueado |

La comprobación de valores finitos y no negativos procede de `RecetasViewModel.kt:113-114`. Los límites adicionales del repositorio se conservan.

`NewItemFormsRenderTest.kt:67-105` comprueba el bloqueo del guardado, la recuperación tras corregir la entrada y la apertura del apartado avanzado cuando el umbral incorrecto estaba oculto.

**R121 queda funcionalmente corregido en los escenarios examinados**, con la reserva de comunicación R150.

### Regresiones en recetas

El cambio conserva:

- Los atributos y tipos del propietario.
- El orden de lectura de la generación.
- La captura mediante `remember`.
- La comparación dentro de la transacción.
- El tratamiento del error de guardado de recetas.

La búsqueda en Android del commit revisado no devuelve referencias residuales a `RecipeOwner` ni a `newRecipeOwner`.

**No he observado una regresión funcional derivada del renombrado.**

## 3. Pruebas de favoritos

### R140 — Igualdad de versiones

La prueba nueva reproduce el estado remoto final descrito en la revisión anterior.

`Repositories.kt:955` conserva `remote.syncVersion >= expected`.

La prueba comprueba tanto la ausencia del favorito visible como la ausencia de altas pendientes.

**Corrección de cobertura favorable**, con la reserva R151.

### R141 — Convergencia cuando la marca es ambigua

En `FavoriteSyncSequencesTest.kt:236-260` desaparece el retorno anticipado correspondiente a `looksLikeOurLostMark()`.

Ahora se ejecutan las dos sincronizaciones finales y se exige:

- Coincidencia entre el estado del servidor y el móvil.
- Ausencia de altas y retiradas pendientes.

Cuando existe ambigüedad, se admite cualquiera de los dos resultados finales. Se mantiene la exigencia de convergencia.

**R141 queda atendido.**

### H140 — Filtrado por identificadores pendientes

`FavoriteSyncSequencesTest.kt:268-274` restringe la comparación a identificadores de filas pendientes, retiradas y con `syncVersion == 0L`.

Esto corrige la condición descrita en el informe anterior de Antigravity sobre registros históricos que ya no corresponden a la operación pendiente.

**H140 queda atendido por inspección estática.**

La suite comprometida mantiene profundidades de tres y cuatro pasos. No he reproducido el recorrido adicional de cinco pasos citado en el informe anterior.

## 4. Alcance pendiente y decisión de aprobación

No he completado la revisión de seguridad solicitada sobre fotos, menús, chat, productos de la compra ni las posibles vías de transferencia entre familias, personas o sesiones.

El diff confirma que esas implementaciones quedan fuera de los cambios funcionales de 2.2b. Eso no permite certificar su aislamiento ni descartar problemas anteriores.

Mantengo separados los residuos previamente documentados, incluidos R142, H141, R112 y R92. No los reclasifico como regresiones de esta tarea.

**Qué impide considerar favorable esta revisión H:**

- La parte pendiente de revisión independiente de seguridad.
- La imposibilidad de acreditar el perfil efectivo mínimo exigido por `AGENTS.md` §6.

**Qué puede pasar a una tarea posterior:**

- R150, precisión del mensaje de validación.
- R151, refuerzo de las precondiciones de la prueba dirigida.
- Los residuos anteriores ya registrados en el relevo.

No atribuyo al código un defecto bloqueante que no haya demostrado.

## 5. Validación

### Ejecutada directamente

| Comprobación | Resultado |
|---|---|
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia versionada | Coincide |
| Commit y base declarados en la evidencia | Coinciden |
| Correspondencia entre `owned_paths` y archivos Android modificados | Coinciden los 16 |
| Comparación de Android entre `91d55b5` y `226727b` | Sin diferencias |
| `git diff --check` | Correcto, código 0 |
| Recuento independiente de `tests.txt` | 38 clases, 413 pruebas |
| Consulta de las tres colas | Codex y Antigravity pendientes |
| Validador `--authorship` | No completado, `EPERM` al crear el directorio temporal |

Se ha utilizado Node `v24.24.0`.

### Evidencia aportada por el implementador

- 413 pruebas, cero omitidas, fallos y errores.
- Perfil Android con código de salida 0.
- Semgrep sin hallazgos.
- TruffleHog con tres coincidencias no verificadas y ningún bloqueante.
- APK de depuración y veinte mutaciones detectadas, según el relevo.

La evidencia JSON registra la ejecución de las pruebas Android. No contiene el detalle individual de las veinte mutaciones ni la ejecución de la compilación del APK.

### No ejecutada directamente

- Gradle, por instrucción expresa.
- Compilación del APK.
- Pruebas de mutación.
- Semgrep y TruffleHog.
- Emulador y dispositivo físico.
- Compilación release y actualización desde 1.5.0.
- Comprobación OWASP completa.
- Gate de integración.

No he modificado archivos, realizado commits ni lanzado subagentes.

---

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

**Cierre:** resultado funcional favorable con reservas menores. La revisión H completa sigue pendiente. Este informe parcial no debe utilizarse para autorizar la integración.
