Commit: aa38007362e8ccc999d205969525cb674b1657fa
Evidencia-SHA256: 973d6681a2a5619c1856ee2bfc3201bdef2eaf77bc69b0b5958f32f5c5f093c9
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-23-familia-miembros-chat` · Ronda 3 de 3.

Las correcciones resuelven los escenarios concretos de R217 a R221. Queda una regresión en el vaciado del chat familiar cuando la confirmación llega mientras está cerrado. **R223 impide aprobar.** R224 puede aplazarse.

Los escenarios descritos se deducen del código. No los he reproducido ejecutando Android.

## Hallazgos que impiden aprobar

### R223 — Alta — El historial vaciado puede volver a mostrarse si la confirmación llega con el chat familiar cerrado

**Ubicación:** `RecetasViewModel.kt:1646-1661,1669-1677,1776-1789`, `ChatScreen.kt:125-127,148-152,205-225`, `FamilyInViewTest.kt:595-643`.

**Origen:** Regresión introducida en la ronda 2, en `237802e`, que permanece en `aa38007`. La conservación de mensajes al cerrar el chat familiar es anterior a esta tarea. El descarte de la confirmación del vaciado cuando está cerrado se incorporó durante ella.

**Escenario concreto**

1. La persona abre el chat familiar y carga su historial, incluidos mensajes antiguos.
2. Pulsa «Borrar chat para ti».
3. Sale del chat antes de recibir la respuesta del servidor.
4. `closeChat()` deja `familyChat` a `null`, pero conserva `_chatMessages`, `_chatHasMoreOlder` y `chatOldestCursor`.
5. El servidor completa correctamente el vaciado.
6. La confirmación encuentra esta condición en `RecetasViewModel.kt:1781`.

```kotlin
val current = familyChat?.takeIf(chat::sameChat) ?: return@onSuccess
```

Como el chat está cerrado, termina sin limpiar los mensajes conservados.

7. La persona vuelve a abrir el chat familiar. `loadRecentChat()` activa el indicador de carga y conserva temporalmente la lista anterior.
8. `ChatScreen.kt:206` solo presenta el indicador cuando la lista está vacía.

```kotlin
loading && messages.isEmpty()
```

Por tanto, la pantalla muestra los mensajes anteriores al vaciado mientras espera la respuesta nueva. Si falla la carga, esos mensajes permanecen visibles.

También se conservan el cursor y `hasMore` anteriores, con lo que la pantalla puede solicitar una página antigua al reabrirse.

**Por qué es relevante**

El vaciado ha terminado correctamente en el servidor. La aplicación vuelve a presentar un historial que la persona acaba de pedir que se oculte.

No hace falta que llegue ningún mensaje nuevo por el socket ni que otra persona edite uno antiguo. Por ello, es un caso distinto del residuo documentado para el sprint 6.2.

En la versión base, la confirmación de `clearChat()` limpiaba la lista y los cursores incluso con la pantalla cerrada. La protección incorporada para impedir modificaciones en otra apertura también impide ahora esa limpieza.

El chat privado evita este caso porque `closePrivateChat()` limpia expresamente mensajes y cursores en `RecetasViewModel.kt:1464-1473`.

**Propuesta mínima**

Aplicar al cierre del chat familiar la limpieza que ya realiza el privado.

```kotlin
_chatMessages.value = emptyList()
_chatHasMoreOlder.value = false
chatOldestCursor = null
```

Mantener las comprobaciones actuales de cuenta, identidad de apertura e historial. Esta alternativa elimina la reutilización temporal del historial familiar al reabrir, con el coste de esperar a la carga reciente.

Si se quiere conservar esa reutilización, la alternativa es limpiar el estado retenido al confirmarse el vaciado con el chat cerrado, comprobando expresamente que siguen coincidiendo cuenta, sesión y familia.

**Prueba de regresión necesaria**

- Cargar un historial familiar con mensajes y paginación.
- Solicitar el vaciado mediante una respuesta diferida.
- Cerrar el chat.
- Completar correctamente el vaciado mientras permanece cerrado.
- Reabrir dejando pendiente la nueva carga.
- Comprobar que la lista está vacía y `chatHasMoreOlder` es falso.
- Hacer fallar la carga reciente y comprobar que el historial borrado sigue ausente y `chatLoading` vuelve a falso.

La prueba de `FamilyInViewTest.kt:613` vuelve a abrir el chat **antes** de completar el vaciado. Precisamente por eso existe una apertura válida cuando llega la confirmación y no detecta esta regresión.

## Hallazgos que pueden ir a una tarea posterior

### R224 — Baja — La prueba del vaciado no demuestra los dos órdenes de respuesta de las cargas recientes

**Ubicación:** `FamilyInViewTest.kt:782-814,817-860`, `RecetasViewModel.kt:1441-1456,1646-1661`.

**Origen:** Cobertura incompleta de las pruebas añadidas en la ronda 3.

La prueba `lo que se pidio antes de vaciar el chat no lo vuelve a llenar` entrega primero las cargas antiguas y después las nuevas.

```kotlin
old.forEach { it.complete(Unit) }
runCurrent()
```

Posteriormente completa las nuevas.

```kotlin
new.forEach { it.complete(Unit) }
runCurrent()
```

Esto demuestra correctamente que la carga invalidada no incorpora mensajes ni apaga prematuramente el indicador de la nueva.

El orden solicitado expresamente en R218 era también el inverso. Primero debe terminar la carga posterior al vaciado y después debe llegar la respuesta antigua de la misma apertura.

Las pruebas de las líneas 504 y 526 sí invierten el orden, pero utilizan aperturas distintas. Las de las líneas 817 y 845 cubren paginación y consulta periódica.

Por inspección, `isCurrent(chat, asked)` protege igualmente el orden inverso para la carga reciente. No he encontrado un fallo funcional en esa comprobación.

**Propuesta mínima:** añadir una variante que complete primero ambas cargas nuevas y posteriormente las antiguas, comprobando mensajes, `hasMore` e indicadores finales. Puede incorporarse junto a la prueba de R223.

## Estado de los hallazgos de la ronda 2

| Hallazgo | Evaluación de la ronda 3 |
|---|---|
| R217 — Bandeja privada entre cuentas | **Resuelto.** `loadConversations()` y `createOrGetConversation()` comprueban cuenta y familia antes de publicar resultados o errores. `loadFamilyActivity()` incorpora la comprobación correspondiente. |
| R218 — Historial anterior al vaciado | **Resuelto en el escenario original.** La generación invalida carga reciente, paginación y consulta periódica. Queda el escenario adicional de R223. |
| R219 — Socket cerrado y versiones anteriores | **Resuelto.** Los callbacks comprueban la apertura y las fusiones respetan `syncVersion`. Se conserva la excepción deliberada para confirmaciones propias dentro de la misma cuenta y chat. |
| R220 — Caducidad y nueva sesión de la misma persona | **Resuelto.** `sessionEnded()` cambia la identidad de sesión independientemente de la generación de caché. |
| R221 — Prioridad del aviso familiar | **Resuelto.** La aparición del aviso familiar cancela la presentación de la actualización y permite recuperarla después. |
| R222 — Error tardío de la bandeja cerrada | **Aplazable.** Residuo conocido y documentado. |

## Otras comprobaciones del alcance

**Dos personas de la misma familia.** La comparación de `account()` incorpora usuario, generación de caché e identidad de sesión. Las comprobaciones de `sameChat()` y `sameConversation()` incluyen la cuenta. La prueba de `FamilyInViewTest.kt:721-760` contempla dos personas de la misma familia, respuestas diferidas de la bandeja, actividad, apertura privada y vaciados pendientes.

**Mensajes propios.** Las confirmaciones HTTP siguen pudiendo incorporarse al mismo chat reabierto dentro de la misma sesión. La prueba de `FamilyInViewTest.kt:546-573` cubre esa situación. Los mensajes de sockets cerrados tienen una comprobación más restrictiva, coherente con R219.

**Versiones atrasadas.** Ambas fusiones descartan una versión inferior de un identificador existente. La prueba de `FamilyInViewTest.kt:864-892` contempla versiones antiguas y posteriores en ambos tipos de chat.

**Indicadores.** Las respuestas invalidadas no deben apagar la carga vigente. Los cierres restablecen los indicadores y la carga posterior al vaciado adquiere su propia generación. No he identificado otro caso nuevo de indicador permanentemente encendido dentro del alcance revisado.

**Recargas.** La recarga reciente posterior a un vaciado confirmado con el chat abierto está justificada para recuperar mensajes posteriores. No he identificado un bucle nuevo de recargas. R223 conserva una posible paginación innecesaria mediante el cursor anterior.

**Avisos.** La prueba de `FamilyChangeScreenTest.kt:152-174` comprueba la presentación de la actualización, la prioridad del cambio familiar y la reaparición de la actualización. La repetición del sonido se deduce del código. Esa prueba no comprueba el sonido.

Mantengo como aplazables los residuos declarados de R222, H209 y H205.1, y las limitaciones anteriores delimitadas en el encargo. No los contabilizo como hallazgos nuevos.

## Validación ejecutada

- Consultados los informes de la ronda anterior, el parche de corrección, el historial y los archivos relevantes del rango.
- Comprobado que el código Android del árbol local coincide con `aa38007`. El `HEAD` local es `f39b282`, que incorpora cambios posteriores de coordinación y evidencia.
- Comprobado que el rango de la tarea contiene once archivos Android modificados entre producción y pruebas. Los demás cambios corresponden a coordinación, informes y evidencia.
- `git diff --check` sobre el rango Android, código de salida `0`.
- Calculado el SHA-256 de `evidencia.json`. Coincide con el esperado y con el registro.
- Verificados el commit, la base, las rutas y el perfil Android indicados en la evidencia.
- Recontadas las 42 suites de `tests.txt`, con **498 pruebas, 0 omitidas, 0 fallos y 0 errores**.
- Consultado `scan.txt`. Semgrep declara cero hallazgos y TruffleHog declara tres coincidencias no verificadas en ejemplos. El resultado aportado indica cero bloqueantes.
- Consultadas las colas de revisión con Node 24.24.0. Figuran pendientes Codex y Google Antigravity para esta tarea.

## Validación no ejecutada o incompleta

- No ejecuté Gradle ni Maven, conforme al encargo.
- No compilé Android ni ejecuté personalmente las 498 pruebas.
- No reproduje los escenarios en emulador o dispositivo físico ni comprobé una compilación release.
- No repetí Semgrep, TruffleHog ni las 28 mutaciones declaradas. Estas últimas constan como resultado comunicado, sin verificación independiente en esta revisión.
- El validador de autoría no pudo terminar porque el entorno denegó la creación de su directorio temporal mediante `EPERM`. No declaro superada esa comprobación.
- No modifiqué archivos del repositorio, no hice commits y no lancé subagentes.

## Cierre

**Un hallazgo impide aprobar, R223.** R224 es una mejora de cobertura aplazable.

Al ser la ronda 3 de 3, corresponde aplicar el procedimiento de escalada previsto en la gobernanza. Recomiendo corregir R223 mediante una tarea sucesora H y conservar las protecciones introducidas en esta ronda.

No recomiendo integrar el commit revisado mientras permanezca esa regresión.
