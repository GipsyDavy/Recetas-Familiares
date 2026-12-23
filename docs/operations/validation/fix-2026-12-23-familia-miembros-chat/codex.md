Commit: 237802e887871c18718ab307e46615aaf3a2a590
Evidencia-SHA256: 6318375619ea92340279aeaf45f731594b41ca688de0a2c4356ffe4551db15ce
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-23-familia-miembros-chat` · Ronda 2 de 3.

La corrección mejora sustancialmente la gestión de las aperturas, el cierre de sesión y los indicadores de carga. Quedan tres casos que impiden aprobar. El más importante permite mostrar conversaciones privadas de la cuenta anterior cuando ambas cuentas pertenecen a la misma familia.

Los escenarios siguientes se deducen del código revisado. No los he reproducido ejecutando Android.

## Hallazgos que impiden aprobar

### R217 — Alta — La bandeja privada puede mostrar conversaciones de la cuenta anterior

**Ubicación:** `RecetasViewModel.kt:259-262,577,1374-1393`, `ConversationsScreen.kt:51-57,98-104,147-155`, `FamilyInViewTest.kt:360-371,464-484`.

**Origen:** Anterior a la tarea. La protección incorporada en esta tarea es incompleta.

**Escenario concreto**

1. La persona A solicita sus conversaciones privadas dentro de la familia F.
2. La petición queda pendiente.
3. A cierra sesión. `sessionEnded()` vacía correctamente la bandeja.
4. Entra la persona B, que también pertenece a F.
5. B abre sus conversaciones.
6. Llega la respuesta pendiente de A.

La condición de `loadConversations()` es:

```kotlin
if (isActive(family)) _conversations.value = it
```

`isActive()` únicamente compara el identificador familiar. Como ambas personas pertenecen a F, la respuesta de A se acepta.

La consecuencia es relevante para la privacidad. `PrivateConversationDto` contiene el interlocutor y `lastMessagePreview`. `ConversationsScreen.kt:147-155` presenta ese texto. He comprobado además que `PrivateChatService.java:430-444` construye la previsualización con el cuerpo del último mensaje.

Por tanto, B puede ver contenido de conversaciones privadas de A aunque nunca haya participado en ellas. No hace falta que el servidor permita abrir posteriormente la conversación.

`createOrGetConversation()` utiliza la misma comprobación insuficiente antes de ejecutar `onResult`.

**Propuesta mínima**

- Capturar `account()` antes de iniciar ambas operaciones.
- Exigir que coincidan cuenta y familia antes de publicar la lista, ejecutar `onResult` o comunicar un fallo de carga.
- Añadir una prueba con dos usuarios distintos de la misma familia y una respuesta diferida de la primera cuenta que llegue después de cargarse la bandeja de la segunda.
- Comprobar expresamente que no aparece la previsualización privada anterior.

La prueba de la línea 360 cambia de familia. La de la línea 464 cambia de cuenta y de familia, y solo comprueba las consultas de cuenta y familias. Ninguna cubre este escenario.

### R218 — Alta — Una carga anterior al vaciado puede recuperar mensajes ya borrados para la persona

**Ubicación:** `RecetasViewModel.kt:1418-1431,1451-1467,1552-1563,1620-1633,1733-1744,1748-1759,1855-1863`, `FamilyInViewTest.kt:612-642`.

**Origen:** El solapamiento entre carga y vaciado ya era posible. La recarga añadida en esta ronda introduce otra combinación de respuestas pendientes dentro de la misma apertura.

**Escenario concreto**

1. Se solicita vaciar el chat.
2. Se cierra y se vuelve a abrir antes de que termine el vaciado.
3. La nueva apertura solicita su historial H1. El servidor obtiene todavía los mensajes anteriores al vaciado, pero la respuesta se retrasa.
4. Termina el vaciado.
5. `clearChat()` detecta que se ha reabierto y llama a `loadRecentChat(current)`. Se inicia H2.
6. H2 devuelve el historial posterior al vaciado.
7. Finalmente llega H1.

Ambas cargas pertenecen al mismo objeto `current`. En consecuencia, H1 supera esta comprobación:

```kotlin
if (familyChat !== chat) return@launch
```

La respuesta antigua vuelve a incorporar mensajes anteriores al vaciado y puede sustituir los cursores y `hasMore` válidos.

La misma secuencia existe en privado. También una paginación iniciada antes del vaciado puede reincorporar mensajes antiguos si continúa perteneciendo a la apertura actual.

La operación del servidor es individual, como muestran `ChatService.java:241` y `PrivateChatService.java:257`. Recuperar esos mensajes contradice el resultado que acaba de confirmar la aplicación a la persona.

**Propuesta mínima**

Incorporar una generación de historial por apertura, independiente de la identidad del chat.

- Invalidar las cargas anteriores cuando se confirma el vaciado.
- Comprobar la generación antes de aplicar historial, paginación, consulta periódica, cursores e indicadores.
- Hacer que la recarga posterior al vaciado sea la vigente.
- Añadir pruebas que entreguen H2 antes de H1, tanto en familiar como en privado.

La prueba actual completa las cargas iniciales de ambas aperturas antes de confirmar el vaciado. Demuestra que se solicita y utiliza una recarga, pero no demuestra que esa recarga prevalezca frente a H1 pendiente.

### R219 — Alta — Un mensaje tardío del socket anterior puede sobrescribir una edición o un borrado más reciente

**Ubicación:** `RecetasViewModel.kt:1277-1283,1411-1415,1435-1438,1578-1585,1611-1616,1637-1640,1869-1876`, `FamilyInViewTest.kt:374-405,546-592`.

**Origen:** Parcialmente anterior. La corrección de esta ronda conserva una excepción demasiado amplia al distinguir mensajes confirmados de otras respuestas.

**Escenario concreto**

1. El socket de la primera apertura recibe el mensaje M en su versión inicial.
2. Su devolución de llamada queda pendiente.
3. Se cierra y se reabre el mismo chat.
4. El historial nuevo ya contiene M editado o borrado.
5. Se procesa la devolución pendiente del socket anterior.

El paso al hilo principal mediante `onMain` es correcto. Sin embargo, para los mensajes se utiliza:

```kotlin
onMessage = { msg -> onMain { showInChat(chat, msg) } }
```

`showInChat()` compara únicamente la familia. En privado, `showPrivate()` compara familia y conversación.

Al volver a abrir el mismo chat, ambas comprobaciones se cumplen. Además, `mergeChat()` y `mergePrivateMessages()` sustituyen el elemento por identificador sin comprobar si el entrante es anterior al existente:

```kotlin
incoming.forEach { byId[it.id] = it }
```

Así puede reaparecer el contenido anterior a una edición o un borrado. Los DTO disponen de `syncVersion` y `updatedAt`, pero estas fusiones no los consultan.

Trasladar la ejecución al hilo principal resuelve la concurrencia entre comprobación y escritura. No garantiza el orden de las versiones recibidas por conexiones distintas.

**Propuesta mínima**

- Exigir identidad referencial de apertura para los mensajes procedentes del socket, igual que para conexión y presencia.
- Mantener la excepción para las confirmaciones HTTP de operaciones propias al reabrir el mismo chat, siempre dentro de la misma cuenta.
- Evitar que una confirmación o respuesta antigua sustituya una versión más reciente del mismo mensaje, utilizando el criterio de versión establecido por el contrato.
- Probar una edición y un borrado seguidos de la entrega tardía de la versión anterior desde el socket cerrado.

La prueba de la línea 374 cambia de familia y de conversación. La de la línea 546 demuestra correctamente que se conserva un envío propio confirmado tras reabrir. Falta combinar la reapertura del mismo chat con un mensaje anterior que comparta identificador con una versión más reciente.

## Hallazgos que pueden ir a una tarea posterior

### R220 — Media — La generación de caché no distingue necesariamente dos sesiones de la misma persona

**Ubicación:** `RecetasViewModel.kt:148-150,248-262,287-295,450-467`, `SessionStore.kt:121-147`, `Repositories.kt:433-453`.

**Origen:** Limitación de la protección introducida en esta ronda.

`account()` utiliza la persona y `cacheGeneration`. La generación distingue correctamente el cierre explícito acompañado de vaciado y el cambio de usuario.

Sin embargo, `SessionStore.clear()` no incrementa la generación. El propio comentario de `SessionStore.kt:121-124` explica que se conserva cuando caduca la sesión. Al volver a entrar la misma persona en el mismo servidor, `AuthRepository.login()` tampoco tiene necesariamente que incrementarla.

Una consulta anterior a la caducidad puede, por tanto, superar la comparación después de volver a entrar esa misma persona. Por ejemplo, una lista antigua de familias podría sustituir una lista más reciente y provocar una entrada automática incorrecta.

No he identificado aquí una exposición entre personas distintas. Por eso lo considero aplazable una vez corregido R217.

**Propuesta mínima.** Mantener un contador de sesión en el ViewModel que avance en `sessionEnded()` y utilizarlo para las respuestas vinculadas a la sesión. Conservar la semántica actual de la generación de Room.

### R221 — Media — El aviso de cambio automático puede quedar detrás del aviso indefinido de actualización

**Ubicación:** `RecetasApp.kt:406,418-425,433-452`, `FamilyChangeScreenTest.kt:136-149`.

**Origen:** Interacción nueva entre `familyNotice` y el aviso de actualización existente.

El cambio a estado persistente corrige el problema principal de R216. El aviso ya no depende de que el colector principal acepte un evento mientras desaparece el chat.

Queda un caso concreto. Si el aviso de actualización ya está visible con `SnackbarDuration.Indefinite`, el aviso de cambio familiar solicita el mismo `SnackbarHostState` y espera a que termine el anterior.

La persona puede seguir utilizando la aplicación dentro de la nueva familia sin recibir la explicación hasta que descarte el aviso de actualización.

No se pierde inmediatamente el estado de `familyNotice`, lo que reduce la gravedad respecto a la ronda anterior.

**Propuesta mínima.** Dar prioridad al aviso de cambio familiar cuando exista una actualización pendiente, aplazando la presentación de esta. Añadir una prueba de interfaz con ambos avisos simultáneos.

### R222 — Baja — El cierre de la bandeja sin cambiar de familia no invalida su aviso de error

**Ubicación:** `RecetasViewModel.kt:1374-1380`, `ConversationsScreen.kt:55-57`, `FamilyInViewTest.kt:697-715`.

**Origen:** Comportamiento anterior, parcialmente corregido en esta ronda.

Si se abre la bandeja privada, se inicia una carga, se vuelve a la pantalla principal y falla la petición, `isActive(family)` sigue siendo verdadero mientras se conserve la familia.

El aviso de error puede mostrarse fuera de la bandeja que originó la consulta.

La prueba de la línea 697 cambia también la familia a B antes de entregar los errores. Por ello no demuestra la ausencia de avisos al cerrar únicamente la bandeja.

**Propuesta mínima.** Vincular el aviso a la vigencia de la apertura de la bandeja o cancelar su carga de interfaz al salir. Mantener el tratamiento deliberadamente distinto de los fallos de envío.

## Estado de los hallazgos de la ronda 1

| Hallazgo | Evaluación de la ronda 2 |
|---|---|
| R210 | Parcial. Correctos el hilo principal, la identidad de los contadores, la conexión y la presencia. Pendiente R219. |
| R211 | Parcial. Correctas las comprobaciones añadidas a familias y cuenta frente al cambio de persona. Pendientes R217 y la reserva R220. |
| R212 | Parcial. Las aperturas sucesivas se distinguen correctamente para las cargas ordinarias. Pendientes R218 y R219. |
| R213 | Resuelto para las exportaciones tardías de ambos chats. |
| R214 | Resuelto para el cierre y la limpieza del estado privado. El solapamiento descrito en R218 requiere protección adicional. |
| R215 | Resuelta la restauración de la pestaña. Sigue sin demostrarse el recorrido completo del selector de Android, ahora correctamente declarado. |
| R216 | Resuelto el escenario principal de pérdida del aviso al cerrar el chat. Reserva R221. |

**H205.1** puede permanecer en el sprint 6.2 conforme al alcance declarado. No lo contabilizo como regresión de esta tarea ni como impedimento adicional para aprobarla.

## Validación ejecutada

- Comprobación del registro de la tarea, nivel H, segunda ronda y commit validado.
- Revisión del rango completo de Android y de la corrección respecto a `f5101ba`.
- Comparación de los dos parches aportados con los diffs correspondientes de Git. Ambos coinciden en contenido.
- Comprobación de que los once archivos Android modificados corresponden al ámbito declarado.
- Verificación del SHA-256 de `evidencia.json` y del archivo de evidencia registrado. Ambos coinciden con la huella solicitada.
- Comprobación de que el commit posterior `dd1a914` solo modifica coordinación, relevo y evidencia.
- `git diff --check` sobre el rango Android, código de salida 0.
- Consulta de las tres colas de revisión con Node `v24.24.0`.
- Revisión estática de los caminos de sesión, peticiones, sockets, fusiones de mensajes, vaciado, restauración y avisos.
- Contraste de las pruebas nuevas con los escenarios que pretenden demostrar.
- Comprobación aritmética de `tests.txt`. Sus 42 clases suman 490 pruebas, incluidas 26 de `FamilyInViewTest` y 6 de `FamilyChangeScreenTest`.

El escaneo aportado declara cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog, sin bloqueantes.

## Validación no ejecutada o incompleta

- No he ejecutado Gradle ni Maven, conforme a la instrucción recibida.
- No he compilado APK de depuración ni release.
- No he ejecutado pruebas en emulador ni dispositivo físico.
- No he repetido Semgrep, TruffleHog ni las pruebas de mutación. Los 31 errores detectados constan como resultado comunicado, sin reproducción independiente en esta revisión.
- El validador `--authorship` se intentó ejecutar, pero terminó con `EPERM` al crear su directorio temporal `recetas-merge-tree-*`. No puedo declararlo superado.
- No he ejecutado `owasp-compliance-checker`, que no figura entre las herramientas disponibles. He aplicado revisión estática con `owasp-security` al ámbito solicitado. No declaro un PASS general de OWASP.

No he modificado archivos, realizado commits ni lanzado subagentes.

## Decisión de revisión

**Impiden aprobar R217, R218 y R219.** Los tres afectan directamente a la privacidad o a la coherencia del historial que pretende garantizar esta tarea.

R220, R221 y R222 pueden registrarse para una tarea posterior.

Para la tercera ronda considero suficiente corregir los tres impedimentos, incorporar las pruebas de regresión indicadas y renovar la evidencia sobre el nuevo commit. No considero necesario ampliar este sprint a una reestructuración general de sesiones o chats.

**Revisiones pendientes según el registro consultado:** Codex y Google Antigravity, ronda 2. Este informe queda emitido en la respuesta, pendiente de registro por el agente coordinador.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
