Commit: fc01fb5cb9597a587ccae8729b142ab076d90de3
Evidencia-SHA256: 67696914dfecb7e73c25f3da157d787960d5b2799acec52565e1ec8c8e6c3aa6
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-23-vaciar-y-cerrar-chat` · Ronda 1 de 3.

**R223 y R224 quedan resueltos.** No encuentro ningún hallazgo que impida aprobar. Quedan dos observaciones de severidad baja, aplazables al sprint 6.2.

## Hallazgos

### R225 — Baja — La recuperación mediante consulta periódica no restablece la paginación

**Ubicación:** `RecetasViewModel.kt:1646-1661,1678-1680,1764-1777,1888-1899`.

**Origen:** Limitación anterior de la consulta periódica, cuyo efecto se amplía al limpiar siempre el historial al cerrar.

**Escenario concreto**

1. La persona abre un chat familiar con suficiente historial para tener páginas anteriores.
2. Cierra el chat y vuelve a abrirlo.
3. Falla la carga inicial y el socket permanece desconectado.
4. Se recupera la red y la consulta periódica obtiene correctamente una página con `hasMore = true` y un cursor válido.
5. La consulta incorpora los mensajes, pero no actualiza `_chatHasMoreOlder` ni `chatOldestCursor`.
6. La persona puede leer los mensajes recientes, pero no solicitar los anteriores hasta volver a abrir el chat y completar correctamente la carga inicial.

Antes de la corrección, una reapertura podía conservar la paginación anterior. Esa conservación era precisamente parte del problema de R223 y no debe recuperarse.

**Propuesta mínima:** cuando la consulta periódica consiga recuperar una carga inicial fallida, establecer también la paginación de esa respuesta, respetando la generación vigente y sin sobrescribir el cursor de un historial que ya se haya paginado.

Añadir una prueba de fallo inicial seguido de recuperación mediante consulta periódica y solicitud de mensajes anteriores.

**Decisión:** aplazable. No implica pérdida persistente de mensajes, exposición entre familias ni reaparición del historial vaciado.

### R226 — Baja — La prueba nueva no garantiza que el vaciado haya empezado antes del cierre

**Ubicación:** `FamilyInViewTest.kt:646-664`, `MainDispatcherRule.kt:16-17`.

**Origen:** Prueba incorporada en esta corrección.

La prueba utiliza `StandardTestDispatcher` y ejecuta la siguiente secuencia.

```kotlin
viewModel.clearChat()
viewModel.clearPrivateChat()
viewModel.closeChat()
viewModel.closePrivateChat()
clears.forEach { it.complete(Unit) }
runCurrent()
```

Las llamadas de vaciado programan sus corrutinas en `viewModelScope`. Al no ejecutar `runCurrent()` antes del cierre, los dos `CompletableDeferred` pueden estar completados cuando las corrutinas comiencen a ejecutar las llamadas simuladas.

La prueba sí verifica lo esencial de R223. La confirmación se procesa con los chats cerrados y el historial permanece vacío durante la reapertura y después del fallo. También detecta la ausencia de limpieza en `closeChat()`.

Lo que no demuestra literalmente es que ambas peticiones hayan llegado al repositorio y estén suspendidas esperando al servidor antes de cerrar.

**Propuesta mínima:** añadir `runCurrent()` después de `clearPrivateChat()` y antes de `closeChat()`, siguiendo el patrón utilizado en `FamilyInViewTest.kt:625-629`. Opcionalmente, verificar que ambas llamadas de vaciado hayan comenzado.

**Decisión:** aplazable. Es una mejora de precisión de la prueba. No invalida la corrección funcional ni la cobertura de R224.

## Comprobación de los hallazgos anteriores

| Hallazgo | Resultado |
|---|---|
| R223 — Historial vaciado que reaparece al reabrir | **Resuelto.** Se eliminan mensajes, indicador de páginas anteriores y cursor al cerrar. |
| H210 — Conservación del historial familiar cerrado | **Resuelto.** El cierre familiar adopta la misma limpieza que el privado. |
| R224 — Orden inverso de las cargas recientes | **Resuelto.** Las dos variantes controlan explícitamente ambos órdenes de llegada. |

### R223 y H210

En `RecetasViewModel.kt:1669-1681`, `closeChat()` invalida la apertura, desconecta el socket, cancela la consulta periódica y ejecuta la limpieza necesaria.

```kotlin
_chatMessages.value = emptyList()
_chatHasMoreOlder.value = false
chatOldestCursor = null
```

La confirmación tardía de `clearChat()` puede seguir descartándose cuando no existe una apertura vigente. Ya no quedan mensajes ni información de paginación que deban limpiarse en ese momento.

Si entretanto se ha abierto nuevamente el mismo chat de la misma cuenta, `RecetasViewModel.kt:1785-1790` identifica esa apertura, invalida su generación de historial y solicita una carga posterior al vaciado.

Los dos escenarios quedan cubiertos por `FamilyInViewTest.kt:613-680`, con la precisión indicada en R226.

### R224

En `FamilyInViewTest.kt:819-860`, las variantes de `clearWhileLoading()` comprueban los dos órdenes relevantes.

- **Antigua → nueva.** La respuesta invalidada no incorpora mensajes ni apaga el indicador de la carga vigente.
- **Nueva → antigua.** La respuesta invalidada no sustituye los mensajes nuevos ni recupera el estado anterior de paginación.

En ambos chats se comprueban los identificadores finales, `hasMore` y los indicadores de carga.

La protección funcional está en `RecetasViewModel.kt:1293-1295,1447,1652`, mediante la identidad de la apertura y la generación del historial.

## Efectos de la limpieza al cerrar

| Aspecto | Evaluación |
|---|---|
| Mensajes propios en camino | El cierre no cancela las corrutinas de envío. Si la confirmación llega después de reabrir el mismo chat y cuenta, `showInChat()` permite incorporarla. Si llega mientras está cerrado, dependerá de la siguiente carga del servidor. |
| Mensajes recibidos durante la recarga | La combinación de `history.items` con `it - before` conserva los mensajes incorporados entretanto. |
| No leídos | El contador y la conexión de notificaciones son independientes de la lista eliminada. `closeChat()` no los reinicia. |
| Paginación | Se descarta deliberadamente al cerrar y se reconstruye con la nueva carga correcta. Queda la limitación R225. |
| Reapertura inmediata | Una respuesta de la apertura anterior no puede sustituir el historial de la nueva. La confirmación del vaciado sigue teniendo efecto si corresponde al mismo chat y cuenta. |
| Giro de pantalla | `ChatScreen.kt:125-128` vincula el cierre a la eliminación de la composición. `RecetasApp.kt:387` utiliza `remember(activeFamilyId)` para la apertura. La recreación puede cerrar la pantalla y ahora también descarta su historial en memoria. No he comprobado el comportamiento visual en dispositivo. |
| Reapertura sin red | Se pierde la consulta temporal del historial previamente cargado. Es el coste deliberado de impedir que reaparezcan mensajes vaciados. No se elimina información persistente del servidor. |

Las conclusiones sobre estos escenarios proceden de inspección estática y de la lectura de las pruebas aportadas.

## Riesgos anteriores que pueden aplazarse

Mantengo la clasificación anterior de R222, H209 y H205.1, así como los residuos documentados sobre el guardado del perfil al cerrar sesión y los mensajes en camino o editados después del vaciado.

La corrección revisada no modifica esos mecanismos. No los contabilizo como hallazgos nuevos.

## Validación ejecutada

- Consultada la tabla de modelos y el registro de la tarea.
- Revisados los informes de la ronda 3 y los cambios de producción y pruebas desde `aa38007362e8ccc999d205969525cb674b1657fa`.
- Comprobada mediante `git patch-id --stable` la correspondencia de `diff-correccion.patch` con el cambio Android entre la ronda anterior y el commit revisado.
- Comprobada igualmente la correspondencia de `diff-tarea.patch` con el rango Android completo solicitado.
- Confirmado que los archivos Android del árbol de trabajo coinciden con `fc01fb5`.
- Ejecutado `git diff --check` sobre los cambios Android, sin incidencias.
- Calculada y contrastada la huella SHA-256 de `evidencia.json` y del archivo de evidencia registrado. Ambas coinciden con la solicitada.
- Revisada la evidencia de ejecución de Android, asociada al commit correcto y con código de salida 0.
- Recalculada la suma de las 42 entradas de `tests.txt`, con **500 pruebas**. El informe declara cero omitidas, fallos y errores, incluidas 35 pruebas de `FamilyInViewTest`.
- Revisado `scan.txt`. Semgrep declara cero hallazgos y TruffleHog tres coincidencias no verificadas en ejemplos de pruebas y documentación, sin bloqueantes.
- Aplicada revisión estática de aislamiento de datos, vigencia de respuestas y tratamiento de errores conforme al ámbito solicitado.

## Validación no ejecutada o incompleta

- No ejecuté Gradle, Maven, compilaciones ni pruebas Android.
- No reproduje independientemente las cuatro mutaciones declaradas.
- No repetí Semgrep ni TruffleHog.
- No ejecuté pruebas en emulador, dispositivo físico, giro real de pantalla ni compilación release.
- `validate-review-ledger.mjs --authorship` no pudo finalizar. El entorno de solo lectura rechazó la creación de su directorio temporal con `EPERM`. No atribuyo un resultado favorable a esa comprobación.
- No ejecuté el gate de integración ni una auditoría OWASP completa.

No modifiqué archivos, no realicé commits y no lancé subagentes.

## Cierre

**Ningún hallazgo impide aprobar esta ronda.** R225 y R226 pueden trasladarse al sprint 6.2.

La corrección elimina el historial residual descrito en R223 sin debilitar las protecciones de apertura, familia, cuenta y generación del historial. R224 dispone ya de cobertura para ambos órdenes de respuesta.

Queda pendiente la revisión independiente de Google Antigravity según el registro consultado. Este veredicto no autoriza la integración en `main`.
