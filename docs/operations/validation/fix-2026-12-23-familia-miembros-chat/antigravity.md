Commit: 237802e887871c18718ab307e46615aaf3a2a590
Evidencia-SHA256: 6318375619ea92340279aeaf45f731594b41ca688de0a2c4356ffe4551db15ce
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon xhigh]

**Tarea** `fix-2026-12-23-familia-miembros-chat` (nivel H) · Ronda 2 de 3 · Ámbito: diseño y riesgo.

## Resumen y criterio de aprobación

Los dos hallazgos que impedían aprobar en la ronda 1 (**H200** y **H201**) quedan resueltos y cubiertos con pruebas, junto con **H203**, **H204**, **H205.2** y casi todo **H202**. El aislamiento entre familias distintas es sólido en miembros, foto del grupo, chat familiar, chat privado, bandeja, sockets, presencia, avisos y exportaciones; no hay migraciones ni cambios de servidor o contrato, y la vuelta atrás sigue siendo trivial.

- **Qué impide aprobar en este ámbito:** **Nada.**
- **Qué puede ir a una tarea posterior (o cerrarse si hay ronda 3):** **H206** (Media), **H207** (Media), **H208** (Baja) y **H209** (Baja), además del residuo ya documentado **H205.1** (sprint 6.2). **H206** y **H207** son ajustes pequeños y concretos; ninguno permite cruzar datos entre familias distintas.

### Estado de los hallazgos de la ronda 1 (H200 a H205)

| Hallazgo | Estado | Verificación en `237802e` |
|---|---|---|
| **H200** (Alta) | **Resuelto** | `_familyNotice` + `LaunchedEffect(familyNotice, chatOpen \|\| conversationsOpen)` en `RecetasApp.kt:419-425` con `SnackbarDuration.Long`. No compartir `SnackbarHostState` con los chats evita que el aviso indefinido de versión nueva (`RecetasApp.kt:432-451`) tape los avisos dentro del chat. Probado en `FamilyChangeScreenTest.siLaFamiliaCambiaSolaConElChatAbiertoSeExplicaAlVolver`. Queda el detalle menor **H209**. |
| **H201** (Alta) | **Resuelto** | `closePrivateChat()` vacía `_privateMessages`, `_privateChatHasMoreOlder`, `privateChatOldestCursor` y `_privateChatLoading` (`RecetasViewModel.kt:1440-1449`); `openPrivateChat()` llama antes a `closePrivateChat()` (`RecetasViewModel.kt:1403`); `leaveFamily()` lo ejecuta en todo cambio de familia o fin de sesión (`RecetasViewModel.kt:477-483`). Probado en `FamilyInViewTest`. |
| **H202** (Media) | **Parcialmente resuelto** | `onMain`, `chatBadgeConnection` y comprobación por referencia `===` protegen contadores, presencia, bandeja, actividad y conexión (`RecetasViewModel.kt:1282-1284, 1329-1353, 1411, 1614-1615`). Queda sin comprobar `===` el callback de mensajes al reabrir el *mismo* chat (**H206**). |
| **H203** (Media) | **Resuelto** | `tab` pasa a `rememberSaveable` (`RecetasApp.kt:381`), probado con `StateRestorationTester` (`FamilyChangeScreenTest.kt:151-164`), y `HANDOFF.md:14-15` aclara que el recorrido completo con el selector de Android no está probado. |
| **H204** (Media) | **Resuelto** | `exportChat` y `exportPrivateChat` comprueban `===` antes de invocar el callback (`RecetasViewModel.kt:1572, 1769`), y los fallos tardíos de carga en chats cerrados o familia inactiva ya no avisan (`RecetasViewModel.kt:1379, 1423, 1459, 1625`). Probado en `FamilyInViewTest`. |
| **H205** (Baja) | **H205.2 parcial / H205.1 aplazado** | `account()` y `sessionEnded()` protegen `loadAccountStatus()` y `refreshFamiliesFromServer()` y cierran todo al salir, caducar la sesión o cambiar de servidor (`RecetasViewModel.kt:150, 241-262, 287-296, 377-399, 450-455, 721`). Queda el cruce entre dos cuentas de la *misma* familia en `loadConversations()` (**H207**). H205.1 (`active == null`) es anterior, no mezcla familias y queda documentado en `HANDOFF.md:23` para el sprint 6.2. |

---

## Hallazgos (ninguno impide aprobar; recomendables en ronda 3 o tarea posterior)

### H206 — Media (incompleto en la corrección de ronda 2; no impide aprobar)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1414` y `1435-1438` (`openPrivateChat` / `showPrivate`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1613` y `1638-1640` (`openChat` / `showInChat`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1580-1587` (`mergePrivateMessages`) y `1872-1879` (`mergeChat`)
  - `HANDOFF.md:26-27`
- **Origen:** Introducido al aplicar la corrección de R210/R212/H202 en la ronda 2.
- **Escenario concreto:**
  1. En `openChat()` y `openPrivateChat()`, `onConnectionChange` y `onPresenceUpdate` filtran con identidad de apertura (`familyChat === chat` / `privateChat === chat`), pero `onMessage` y `onPrivateMessage` llaman a `showInChat(chat, msg)` y `showPrivate(chat, msg)`, que solo comprueban `familyChat?.familyId == chat.familyId` y `chat.sameConversation(privateChat)`.
  2. La persona abre el chat de `fam-a` (o la conversación `c-1`), lo vacía (o se edita/elimina el mensaje `m-1` a una versión nueva), lo cierra y vuelve a abrir **el mismo** chat o conversación (apertura 2), cargando el estado ya actualizado del servidor.
  3. Llega al hilo principal un callback `onMessage` / `onPrivateMessage` rezagado del socket ya cerrado de la apertura 1 con una versión anterior de `m-1` (o un mensaje anterior al vaciado).
  4. Como `showInChat`/`showPrivate` no exigen `===` y `mergeChat`/`mergePrivateMessages` sustituyen por `id` sin comprobar `syncVersion`, el socket cerrado reintroduce un mensaje ya vaciado o sobrescribe una edición/eliminación posterior con texto antiguo.
  5. No afecta a familias ni conversaciones distintas, pero desmiente parcialmente `HANDOFF.md:27` (*«lo que aún manda una conexión cerrada no cambia nada»*). `FamilyInViewTest.kt:374-406` no lo detecta porque reabre en `B` y `c-2`, no en `A` y `c-1`.
- **Propuesta mínima:** En `openChat()`, comprobar `if (familyChat === chat)` en `onMessage` antes de aplicar `mergeChat` (y `if (privateChat === chat)` en `onPrivateMessage` dentro de `openPrivateChat()`), reservando `showInChat`/`showPrivate` para respuestas REST de envío, edición y borrado. Si se desea blindar también respuestas REST desordenadas, conservar en `mergeChat`/`mergePrivateMessages` la copia con mayor `syncVersion`. Puede ir a una ronda 3 (si la hay) o al sprint 6.1/6.2.

### H207 — Media (anterior a esta tarea, mitigado solo entre familias distintas; no impide aprobar)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:577` (`isActive`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1374-1380` (`loadConversations`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1436`, `1557`, `1639` y `1753` (`showPrivate`, `clearPrivateChat`, `showInChat`, `clearChat`)
  - `HANDOFF.md:28`
- **Origen:** El cruce entre cuentas en `loadConversations()` ya existía antes de este cambio (antes no tenía guarda alguna). Esta tarea tocó `loadConversations()` para protegerlo con `isActive(family)` e introdujo `account()` para R211/H205.2, pero no lo extendió a `loadConversations()` ni a `OpenFamilyChat`/`OpenPrivateChat`.
- **Escenario concreto:**
  1. En un dispositivo compartido (misma `Activity` y `RecetasViewModel`), Ana y Luis pertenecen a la **misma** familia `fam-a`.
  2. Ana abre la bandeja de chat privado: `loadConversations()` lanza `api.conversations("fam-a")`, que devuelve sus conversaciones privadas 1:1 (con `otherUserDisplayName` y `lastMessagePreview` de sus mensajes privados con otra persona de la familia).
  3. Antes de que llegue esa respuesta lenta (dentro del timeout de 30 s de OkHttp), Ana cierra sesión (`logout()`, que incrementa `cacheGeneration` y vacía `_conversations`) y Luis inicia sesión quedando activo en `fam-a`.
  4. Al responder la petición pendiente de Ana, `isActive("fam-a")` devuelve `true` porque la familia activa de Luis también es `fam-a`, y `_conversations.value` muestra a Luis la lista y las vistas previas de las conversaciones privadas de Ana hasta que se carguen las suyas.
  5. En el mismo escenario de dispositivo compartido dentro de `fam-a`, un `clearChat()` o `clearPrivateChat()` de Ana (en el chat de `fam-a` o en la conversación `c-1` entre Ana y Luis) que termine tras entrar Luis y abrir ese chat vacía la pantalla de Luis y le muestra `"Chat borrado para ti"` / `"Conversación borrada para ti"`.
- **Propuesta mínima:** Capturar `val account = account() ?: return` en `loadConversations()` y comprobar `account() == account && isActive(family)` en `.onSuccess` y `.onFailure`; guardar `account` también en `OpenFamilyChat` y `OpenPrivateChat` para que `showInChat`, `showPrivate`, `clearChat` y `clearPrivateChat` no crucen sesiones en la misma familia. Si no hay ronda 3, registrar explícitamente en el sprint 6.2 (que ya agrupa las carreras entre cuentas en dispositivo compartido).

### H208 — Baja (introducido en la corrección de ronda 2; aplazable)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1418-1433` (`loadRecentPrivateChat`) y `1552-1565` (`clearPrivateChat`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1620-1635` (`loadRecentChat`) y `1748-1761` (`clearChat`)
- **Origen:** Introducido en la ronda 2 al relanzar `loadRecentChat(current)` / `loadRecentPrivateChat(current)` tras un vaciado tardío usando la misma instancia `current` de apertura.
- **Escenario concreto:**
  1. La persona pulsa «Borrar chat para mí» en la apertura `chat1` (con `m-1` en pantalla), cierra el chat y lo reabre enseguida (`chat2`) mientras el borrado sigue en vuelo.
  2. `openChat()` inicia `loadRecentChat(chat2)` (carga 1, `before1 = {m-1}`), que llega al servidor antes del borrado y devolverá `[m-1]`.
  3. Termina `clearChat()`: vacía `_chatMessages` y lanza `loadRecentChat(chat2)` (carga 2, `before2 = emptySet()`), que traerá `[m-2]`.
  4. Como ambas cargas comparten la referencia `chat2`, `familyChat === chat2` se cumple para las dos: si termina primero la carga 1, deja `[m-1]` y luego la carga 2 calcula `it - before2 = [m-1] - emptySet()` conservando `m-1` como si hubiera llegado en tiempo real; si termina primero la carga 2, la carga 1 reescribe `[m-1, m-2]`, `_chatHasMoreOlder = true` y el cursor antiguo. Mismo patrón en `clearPrivateChat()`. No mezcla familias ni cuentas y se corrige al volver a abrir el chat.
- **Propuesta mínima:** Guardar el `Job` de `loadRecentChat` / `loadRecentPrivateChat` y cancelarlo en `closeChat()`/`closePrivateChat()` y al iniciar una nueva carga reciente (o asociar un token propio a cada carga). Aplazable a una tarea posterior.

### H209 — Baja (introducido en la corrección de ronda 2; aplazable)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:419-425`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:436-441`
- **Origen:** Introducido en la ronda 2 al mover el aviso de cambio automático de familia a `_familyNotice`.
- **Escenario concreto:**
  1. La familia cambia sola con un chat abierto; el chat se cierra y `MainShell` muestra `"Ya no estás en la familia que veías. Ahora ves Los de B"` con `SnackbarDuration.Long` (~10 s).
  2. La persona lo lee en un par de segundos y abre el chat de la familia nueva antes de que agote los 10 segundos.
  3. Al cambiar `chatOpen || conversationsOpen` a `true`, Compose cancela el `LaunchedEffect` antes de ejecutar `viewModel.familyNoticeShown(notice)`.
  4. Cuando cierra el chat más tarde, el mismo aviso vuelve a mostrarse entero.
- **Propuesta mínima:** Aplazable sin inconveniente; más adelante se puede añadir `withDismissAction = true` (para cerrarlo al instante) o marcarlo como mostrado cuando el snackbar llegue a presentarse sin perder la espera detrás de `updateAvailable`.

---

## Valoración del ámbito revisado

- **Riesgo de mezclar datos entre familias o cuentas:**
  - **Entre familias distintas:** Cerrado de forma consistente en todo el alcance de H151 y C1 (miembros, foto del grupo, chat familiar, chat privado, bandeja de conversaciones, sockets, presencia, avisos de actividad/no leídos y exportaciones). `PrivateChatRepository` ya no recibe `SessionStore` y `ChatRepository` ya no lee `sessionStore.familyId`.
  - **Entre cuentas (dispositivo compartido):** `sessionEnded()` unifica el cierre al salir, al caducar la sesión y al cambiar de servidor, y `account()` protege `refreshFamiliesFromServer()` y `loadAccountStatus()`. Solo queda el hueco estrecho de `loadConversations()` (y `clear*` en chats) cuando dos personas de la *misma* familia comparten dispositivo (**H207**).
- **Qué ve y entiende la persona al cambiar sola la familia con un chat abierto:** El chat familiar, la bandeja y la conversación privada se cierran inmediatamente (`remember(activeFamilyId)`), la persona vuelve a `MainShell` y ve el aviso con duración larga explicando claramente qué ha ocurrido y qué familia está viendo ahora. No compartir `SnackbarHostState` con los chats es una decisión técnica más sana que la propuesta inicial de H200 porque evita que el aviso indefinido de actualización bloquee los avisos internos del chat.
- **Textos:** Claros, naturales y comprensibles para cualquier miembro de la familia (`"Ya no estás en la familia que veías. Ahora ves ${active.name}"`). No se introducen erratas nuevas (las ausencias de tilde en `"conversacion"` en `RecetasViewModel.kt:1391, 1430, 1563, 1573, 1590` y `PrivateChatScreen.kt:163` son anteriores a esta tarea).
- **Proporcionalidad:** La solución (`OpenFamilyChat`/`OpenPrivateChat` sin `data class`, `onMain`, `chatBadgeConnection`, `sessionEnded()`, `account()`, `familyNotice` y `rememberSaveable` para `tab`) es acotada, legible y proporcionada al riesgo de una aplicación familiar.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md` con el código:**
  - `HANDOFF.md` refleja con fidelidad el alcance, las limitaciones probadas (incluida la aclaración sobre el selector de Android en la línea 15 y el residuo H205.1 en la línea 23) y la validación. Únicamente resultan ligeramente absolutas las líneas 27 (*«lo que aún manda una conexión cerrada no cambia nada»*, por **H206**) y 28 (*«una respuesta que llega tras cerrar sesión, o ya con otra cuenta, se descarta»*, por **H207** en `loadConversations`).
  - `docs/roadmap.md` (sprint 2.3c y nota C1) concuerda con lo implementado; al cerrar el sprint convendrá anotar en el apartado de notas y en el sprint 6.2 los residuos aplazados (H205.1 y, si no se corrigen antes, H206–H209).

---

## Validación ejecutada y no ejecutada

- **Revisado en esta auditoría (solo lectura):**
  - `diff-correccion.patch` (cambios desde `f5101ba` hasta `237802e`), `diff-tarea.patch` (rango completo `af379d1..237802e`), `ronda1-codex.md`, `ronda1-antigravity.md`, `log.txt`, `evidencia.json` (`commit: 237802e887871c18718ab307e46615aaf3a2a590`, perfil `android`, `exit_code: 0`, 270 239 ms), `tests.txt` (comprobada la suma de las 42 suites: **490 pruebas Android, 0 omitidas, 0 fallos o errores**), `scan.txt` (Semgrep: 0 hallazgos; TruffleHog: 3 hallazgos no verificados en ejemplos `example.test` fuera del diff; resultado OK) y los 18 archivos fuente completos en `fuentes/`.
  - Revisión estática de seguridad (OWASP) en el ámbito de aislamiento entre familias, sesiones y control de estados en tiempo real; sin herramienta automatizada adicional, no se declara un PASS de conformidad OWASP.
- **No ejecutado por este revisor:** No se han ejecutado comandos, compilaciones, Gradle, Semgrep, TruffleHog ni `validate-review-ledger.mjs` (sesión en modo solo lectura). No se han modificado archivos ni lanzado subagentes.
- **No verificado directamente en la evidencia adjunta ni ejecutado según el encargo:** No hay salida adjunta de la compilación del APK de depuración ni de las 31 mutaciones introducidas a propósito (ni las 40 de la ronda 1) mencionadas en `HANDOFF.md`; no se ha probado en emulador, en un móvil real, en compilación release ni con muerte real del proceso durante el selector de imágenes de Android.
