Commit: fc01fb5cb9597a587ccae8729b142ab076d90de3
Evidencia-SHA256: 67696914dfecb7e73c25f3da157d787960d5b2799acec52565e1ec8c8e6c3aa6
Veredicto: APROBADA

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon xhigh]

**Tarea** `fix-2026-12-23-vaciar-y-cerrar-chat` (nivel H, sucesora de `fix-2026-12-23-familia-miembros-chat`) · Ronda 1 de 3 · Ámbito: diseño y riesgo.

## Resumen y criterio de aprobación

El parche sobre `aa38007` (`diff-correccion.patch`, solo `RecetasViewModel.kt` y `FamilyInViewTest.kt`) resuelve de forma limpia y simétrica **H210**, **R223** y **R224**, sin tocar servidor, contratos ni persistencia y manteniendo intacto el resto del rango ya aprobado en la ronda 3.

- **Qué impide aprobar:** **Nada.**
- **Qué puede ir a una tarea posterior:** **H211** (Baja, efecto de la limpieza al cerrar sobre un comportamiento UX anterior de pantalla vacía ante error sin red) y los residuos ya anotados en `HANDOFF.md` para el sprint 6.2 (**H205.1**, **R222**, **H209**, nombre/foto de perfil al cerrar sesión en `UserRepository`/`RecetasViewModel`, y mensaje en tránsito o editado por otra persona tras vaciar el chat). Ninguno expone datos entre familias ni entre cuentas.

### Comprobación de lo corregido tras la ronda 3

| Punto | Estado | Verificación en `fc01fb5` |
|---|---|---|
| **H210 / R223** (vaciado del chat familiar confirmado con la pantalla cerrada) | **Resuelto** | `closeChat()` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1669-1681`) vacía `_chatMessages`, `_chatHasMoreOlder` y `chatOldestCursor` en simetría exacta con `closePrivateChat()` (`RecetasViewModel.kt:1464-1473`). Al vaciar y cerrar antes de la respuesta, ni el historial borrado ni el cursor de paginación permanecen en memoria al reabrir (tampoco mientras dura la nueva carga ni si esta falla). Cubierto para ambos chats en `FamilyInViewTest.kt:645-680`. |
| **R224** (los dos órdenes de llegada tras vaciar un chat) | **Resuelto** | `clearWhileLoading(oldFirst)` (`android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/FamilyInViewTest.kt:819-858`) comprueba tanto que la carga anterior al vaciado llegue antes que la nueva (`oldFirst = true`) como después de ella (`oldFirst = false`), verificando en ambos chats mensajes finales, `hasMoreOlder` e indicadores `loading`. |

---

## Hallazgos (desde H211; ninguno impide aprobar)

### H211 — Baja (comportamiento UX anterior extendido a la reapertura sin red del chat familiar; no impide aprobar; aplazable)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatScreen.kt:205-218`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1646-1681,1888-1900`
  - (Patrón idéntico ya existente en `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/PrivateChatScreen.kt:207-220`)
- **Origen:** La pantalla vacía `"Aún no hay mensajes"` ante un fallo de red —y no recargar el historial inicial si el WebSocket reconecta antes del ciclo de polling de 15 s— es **anterior** a esta tarea y ya ocurría en la primera apertura sin red del chat familiar, tras cambiar de familia y en toda reapertura del chat privado. Lo que **introduce** `fc01fb5` es que cerrar y volver a abrir el chat familiar sin conexión dentro de la misma sesión deja de mostrar el remanente en memoria y pasa a entrar en ese mismo estado.
- **Escenario concreto:**
  1. Una persona lee mensajes en el chat familiar con red, pulsa Atrás (`closeChat()`) y pierde cobertura.
  2. Reabre el chat familiar sin red: ve el indicador de carga, luego el snackbar transitorio `"No se pudo cargar el chat"` y, al desaparecer este, el cuerpo muestra `"Aún no hay mensajes"` con la barra de envío deshabilitada y sin botón para reintentar.
  3. Si vuelve la red y el `ChatSocket` reconecta antes del siguiente ciclo de `startChatPolling` (15 s), `_chatConnected` pasa a `true`, el polling deja de consultar (`if (!_chatConnected.value)`) y la pantalla queda en `"En línea"` con `"Aún no hay mensajes"` hasta cerrar y volver a abrir.
- **Propuesta mínima:** No deshacer la limpieza de `closeChat()`. En una mejora UX posterior de chats (por ejemplo en el sprint 9.3), distinguir un estado de error de carga inicial (con acción «Reintentar») del estado realmente vacío, y relanzar `loadRecentChat` al pasar de desconectado a conectado si la carga inicial falló.

---

## Valoración del ámbito revisado

- **Qué ve la persona al cerrar y reabrir el chat ahora que se espera a la carga:**
  - **Con conexión:** Al reabrir el chat familiar ya no aparece al instante el historial anterior en memoria; se muestra el indicador de carga (`CircularProgressIndicator`, tras el fotograma inicial previo al `DisposableEffect`) hasta que responde `loadRecentChat(chat)`, exactamente igual que en `PrivateChatScreen` y en la primera apertura de la sesión. Al llegar los mensajes, `ChatScreen.kt:132-145` desplaza al último mensaje (`previousLastId == null`). Además, limpiar `_chatHasMoreOlder` y `chatOldestCursor` al cerrar evita que `LaunchedEffect(listState.firstVisibleItemIndex, hasMoreOlder)` (`ChatScreen.kt:148-152`) dispare una carga de página antigua prematura antes de que termine la carga reciente.
  - **Sin conexión:** Como el chat no tiene caché local en Room (diseño online-only vigente), cerrar y reabrir sin red pasa de mostrar la lista en memoria de la apertura anterior a mostrar carga → aviso `"No se pudo cargar el chat"` → estado vacío `"Aún no hay mensajes"` con cabecera `"Sin conexión en tiempo real"` y controles de envío deshabilitados (ver **H211**). Si la persona acababa de vaciar el chat antes de salir, quedarse vacío es precisamente el estado fiel al servidor.
- **Proporcionalidad:** Muy alta. Cuatro líneas en `closeChat()` unifican el ciclo de vida del chat familiar con el del chat privado, eliminan H210/R223 sin añadir banderas ni estado especial entre aperturas, y evitan mostrar historiales caducados (por vaciado propio, borrados o ediciones de terceros) al reabrir.
- **Residuos:** Todos los residuos anotados para el sprint 6.2 siguen siendo válidos y no bloqueantes: **H205.1** (chat abierto al quedarse sin ninguna familia), **R222** (aviso de error de bandeja cerrada), **H209** (aviso de cambio de familia repetido al abrir un chat antes de agotarse), guardado de nombre/foto de perfil al cerrar sesión (anterior; fuera de chats/familia) y mensaje en tránsito o editado tras vaciar el chat (anterior). **H210** sale de la lista al quedar corregido.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md` con el código:**
  - `HANDOFF.md` refleja con exactitud los cambios de `fc01fb5` (incluido el compromiso de esperar a la carga al reabrir), las 500 pruebas, los residuos aplazados y lo no probado. Dos detalles menores para el próximo commit de coordinación (no impiden aprobar):
    1. En `HANDOFF.md:46` la frase `"Con las dos favorables, abrir la PR y fusionar con la CI en verde."` aparece duplicada dos veces seguidas.
    2. En `HANDOFF.md:25` el residuo del perfil al cerrar sesión menciona `UserRepository`; conviene tener en cuenta al abrir el 6.2 que también requiere comprobar `account()` en `updateDisplayName()` y `uploadAvatar()` (`RecetasViewModel.kt:668-690`).
  - `docs/roadmap.md` coincide con el alcance implementado del sprint 2.3c (`H151`, `C1`) y con la descripción del sprint 6.2. Al cerrar e integrar el 2.3c convendrá añadir la nota habitual de cierre del sprint con los residuos aplazados al 6.2 (ya sin `H210`) y, si procede, `H211`.

---

## Validación ejecutada y no ejecutada

- **Revisado en esta auditoría (solo lectura dentro de `.superpowers/revision-36/`):**
  - `diff-correccion.patch` (`aa38007..fc01fb5`, 2 archivos: `RecetasViewModel.kt` y `FamilyInViewTest.kt`), `diff-tarea.patch` (rango completo `af379d1..fc01fb5`, los mismos 11 archivos Android listados en `evidencia.json`), `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`, `evidencia.json` (perfil `android`, `exit_code: 0`, 309 204 ms, `supersedes: ["fix-2026-12-23-familia-miembros-chat"]`), `tests.txt` (verificada la suma aritmética de las 42 clases: **500 pruebas Android, 0 omitidas, 0 fallos o errores**, con `FamilyInViewTest` pasando de 33 a 35 pruebas), `scan.txt` (Semgrep: 0 hallazgos; TruffleHog: 3 coincidencias no verificadas en ejemplos `example.test` ajenos al diff; resultado OK) y los archivos fuente relevantes en `fuentes/` (`RecetasViewModel.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `ConversationsScreen.kt`, `RecetasApp.kt`, `ChatRepository.kt`, `PrivateChatRepository.kt`, `ChatSocket.kt`, `FamilyInViewTest.kt`, `HANDOFF.md` y `roadmap.md`).
  - Revisión estática de diseño, concurrencia y aislamiento entre familias/sesiones; no se ha ejecutado `owasp-compliance-checker`, por lo que no se declara conformidad OWASP formal.
- **No ejecutado por este revisor:** No se han ejecutado comandos, Gradle, Semgrep, TruffleHog, cálculo de SHA-256 de `evidencia.json` ni `validate-review-ledger.mjs`, ni se han modificado archivos ni lanzado subagentes (sesión en solo lectura).
- **No verificado directamente ni ejecutado según el encargo y `HANDOFF.md`:** No se adjunta salida de la compilación del APK de depuración ni de las 4 mutaciones introducidas a propósito en lo corregido; no probado en emulador, en dispositivo físico, en compilación release ni con cierre real del proceso durante el selector de imágenes de Android.

**Revisiones pendientes:** Ronda 1 de Codex sobre `fix-2026-12-23-vaciar-y-cerrar-chat` (`fc01fb5`). Con ambas favorables y el gate de gobernanza en verde, la tarea queda lista para PR y fusión conforme a las autorizaciones vigentes.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
