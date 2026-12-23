Commit: f5101bac7fbbc014d928d5ce7ed707a0dbf83eab
Evidencia-SHA256: b2928b562ab0faca4426916507ade1ab4374adb44ddba32eb35523f2707c22b2
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon xhigh]

## Resumen y criterio de aprobación

El enfoque central de la tarea es sólido y proporcionado: pasar `familyId` explícito a `FamilyMemberRepository`, `ChatRepository` y `PrivateChatRepository` (eliminando `SessionStore` de este último), unificar la entrada en otra familia en `enterFamily()` y vincular diálogos y chats abiertos a `remember(activeFamilyId)` cierra bien el vector original de H151 y gran parte de C1, con vuelta atrás trivial (solo Android, sin migración ni cambios de servidor o contrato).

**Impiden aprobar (requieren corrección antes de cerrar):** **H200** (Alta) y **H201** (Alta).
**Recomendables en la misma pasada o asumibles en tarea posterior:** **H202** (Media), **H203** (Media), **H204** (Media) y **H205** (Baja).

---

## Hallazgos

### H200 — Alta (impide aprobar; introducido por este cambio)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:453-459`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:384-387` y `408-413`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatScreen.kt:106-112`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ConversationsScreen.kt:53` y `72-74`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/PrivateChatScreen.kt:107-113`
  - `HANDOFF.md:18-19`
- **Origen:** Introducido por este cambio al emitir `"Ya no estás en la familia que veías. Ahora ves ${active.name}"` inmediatamente después de `enterFamily(active)` y cerrar a la vez los chats con `remember(activeFamilyId)`, chocando con el filtro preexistente `overlayOpenState` de `MainShell`.
- **Escenario concreto:**
  1. La persona entra en la app (que lanza `loadFamilyInfo()` al arrancar) o pasa por Perfil (`loadFamilyInfo()`) y abre el chat familiar, la bandeja de conversaciones o un chat privado (incluso con un mensaje a medias en `draft`).
  2. Llega la respuesta de `api.families()` sin la familia que estaba viendo y con otra disponible («Los de B»).
  3. `refreshFamiliesFromServer()` llama a `enterFamily(active)` (actualizando `sessionStore.familyId` a `fam-b`) y en la línea siguiente emite `"Ya no estás en la familia que veías. Ahora ves Los de B"` en `_userMessage` (`extraBufferCapacity = 1`).
  4. Antes del siguiente frame de Compose, `MainShell` aún no ha recompuesto con el nuevo `activeFamilyId`, de modo que `overlayOpenState.value` sigue siendo `true`: el colector de `MainShell` (`RecetasApp.kt:411`) **descarta el mensaje**.
  5. El colector local de `ChatScreen` / `ConversationsScreen` / `PrivateChatScreen` sí intenta mostrarlo en su propio `snackbarHostState`, pero en el siguiente frame `MainShell` recompone con `activeFamilyId = fam-b`, reinicia `chatOpen` / `conversationsOpen` a `false` y desmonta el overlay junto con su `SnackbarHost`.
  6. Resultado: el chat (y cualquier borrador a medias) se cierra de golpe y la persona vuelve a la pestaña anterior **sin ninguna explicación visible** de que dejó de estar en esa familia y ahora ve otra. `FamilyChangeScreenTest.alCambiarLaFamiliaSeCierranLosChats` no lo detecta porque cambia `activeFamily.value` directamente sin pasar por `loadFamilyInfo()` ni verificar el aviso en pantalla.
- **Propuesta mínima:** Usar un único `snackbarHostState` en `MainShell` (con un único colector de `viewModel.userMessage`, sin descartar cuando el overlay está abierto) y pasarlo a `ChatScreen`, `ConversationsScreen` y `PrivateChatScreen`, eliminando los tres `SnackbarHostState` y `LaunchedEffect` duplicados. Así el aviso permanece visible en `MainShell` al cerrarse el overlay (y opcionalmente con `SnackbarDuration.Long` al ser un aviso de dos frases tras un cierre inesperado). Cubrirlo en `FamilyChangeScreenTest` disparando `loadFamilyInfo()` con el chat abierto y comprobando que el mensaje queda visible.

### H201 — Alta (impide aprobar; anterior a este cambio, expuesto en el alcance C1)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:409-422` (`clearFamilyScopedState`), `1377-1402` (`openPrivateChat`) y `1409-1414` (`closePrivateChat`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/PrivateChatScreen.kt:91`, `127-130` y `149-153`
- **Origen:** Omisión preexistente en `clearFamilyScopedState()` y `closePrivateChat()`, que queda dentro del alcance de este cambio al añadir `closePrivateChat()` a `enterFamily()` y afirmar que nada de la familia anterior permanece en los chats.
- **Escenario concreto:**
  1. En `fam-a` (o con una cuenta en un dispositivo compartido), la persona abre una conversación privada `c-1` con historial paginado: `_privateMessages` retiene esos mensajes, `_privateChatHasMoreOlder.value = true` y `privateChatOldestCursor = "msg-a-old"`.
  2. Cambia a `fam-b` (por `enterFamily`) o cierra sesión (`logout()`). Ni `clearFamilyScopedState()` ni `closePrivateChat()` limpian `_privateMessages`, `_privateChatHasMoreOlder` ni `privateChatOldestCursor`.
  3. **Fuga visual entre familias o usuarios en el primer frame:** Al abrir una conversación `c-2` en `fam-b` (o tras iniciar sesión otra persona en la misma `Activity`), `PrivateChatScreen` lee `viewModel.privateMessages.collectAsState()` (`PrivateChatScreen.kt:91`) y compone su primer frame mostrando brevemente los mensajes privados de `c-1` (de `fam-a` o del usuario anterior) antes de que `DisposableEffect` (`PrivateChatScreen.kt:127-130`) ejecute `openPrivateChat("c-2")` y vacíe `_privateMessages`.
  4. **Cursor cruzado al fallar la carga inicial:** `openPrivateChat("c-2")` tampoco reinicia `_privateChatHasMoreOlder` ni `privateChatOldestCursor`. Si falla la carga inicial de `c-2`, `_privateChatLoading` pasa a `false` con `_privateChatHasMoreOlder == true` y `PrivateChatScreen.kt:149-153` dispara `loadOlderPrivateChat()` enviando el cursor `"msg-a-old"` de `fam-a` al endpoint de `fam-b`/`c-2`.
- **Propuesta mínima:** Vaciar `_privateMessages.value = emptyList()`, `_privateChatHasMoreOlder.value = false` y `privateChatOldestCursor = null` tanto en `clearFamilyScopedState()` como en `closePrivateChat()`, y reiniciar `_privateChatHasMoreOlder.value = false` y `privateChatOldestCursor = null` en `openPrivateChat()`. Añadir una prueba en `FamilyInViewTest` que verifique que tras `enterFamily` (y al abrir otra conversación tras un fallo de carga) no sobreviven mensajes ni cursor de la anterior.

### H202 — Media (recomendable corregir ahora; parcialmente anterior, incompleto en este cambio)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1310-1329` (`startChatBadge`), `1394-1401` (`openPrivateChat`) y `1586-1592` (`openChat`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/ChatSocket.kt:69-75`, `96-104` y `118-122`
- **Origen:** Este cambio añadió guardas `showInChat` y `showPrivate` a los mensajes entrantes del WebSocket, pero dejó sin guarda equivalente el resto de callbacks de `openRealtime(...)` en las tres conexiones; `ChatSocket.onFailure` ya ignoraba `closedByClient`.
- **Escenario concreto:**
  1. `ChatSocket.disconnect()` cierra el socket de forma asíncrona (`webSocket?.close(1000, null)`), `onMessage` no comprueba `closedByClient` y `onFailure` llama a `onConnectionChange(false)` sin comprobar `closedByClient`.
  2. Al cambiar de `fam-a` a `fam-b`, un frame en tránsito del `chatBadgeSocket` o `chatSocket` saliente de `fam-a` puede sobrescribir `_onlineUserIds` de `fam-b`, sumar un no leído en `_chatUnread` de `fam-b` o encender el punto de novedades de `fam-b` con un ping de `fam-a`.
  3. Al cerrar un chat o conversación y abrir otro, si el cierre del socket anterior dispara `onFailure` tras conectar el nuevo, su `onConnectionChange(false)` apaga `_chatConnected` o `_privateChatConnected` y bloquea el botón de enviar del chat activo.
- **Propuesta mínima:** Guardar en `RecetasViewModel.kt` los callbacks de `startChatBadge` con `if (isActive(family))`, los de `openChat` (`onConnectionChange` y `onPresenceUpdate`) con `if (chatFamilyId == family)` y `onConnectionChange` de `openPrivateChat` con `if (privateChat == chat)` (y, si se desea blindar también reaperturas en la misma familia, comprobar además identidad de socket o token de apertura). Puede ir en esta pasada (son ~6 líneas en un archivo ya tocado) o en el sprint 6.1.

### H203 — Media (desajuste entre `HANDOFF.md` y el código; `tab` anterior a este cambio)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ProfileScreen.kt:363-369` y `404`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:379`
  - `HANDOFF.md:15`
- **Origen:** `ProfileScreen.kt:363` introduce `rememberSaveable` para `photoFamilyId` (fuera de `familyInfo?.let`) y `HANDOFF.md:15` afirma que «la foto recuerda la familia aunque el sistema cierre la aplicación mientras se elige», pero la causa que lo impide (`var tab by remember { mutableStateOf(MainTab.RECIPES) }` en `RecetasApp.kt:379`) es anterior.
- **Escenario concreto:** Si Android mata el proceso (o recrea la `Activity` al girar el teléfono) mientras está abierto el selector de imágenes del sistema, al volver `MainShell` se recompone en `MainTab.RECIPES`. `ProfileScreen` no se monta, `familyPhotoLauncher` no se registra de nuevo y la imagen elegida se descarta en silencio. El fallo es seguro (no sube la foto a otra familia), pero no cumple lo afirmado en `HANDOFF.md:15`.
- **Propuesta mínima:** Cambiar `remember` por `rememberSaveable` en `RecetasApp.kt:379` (`MainTab` es un `enum`, serializable de serie en `Bundle`) para que el mecanismo de `ProfileScreen.kt:363` funcione de verdad; o, si se prefiere aplazar la conservación de pestaña al sprint 3.1, corregir la frase de `HANDOFF.md:15` para no prometer supervivencia al cierre del proceso.

### H204 — Media (incompleto en este cambio; asumible en tarea posterior o en esta pasada)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1531-1538` (`exportPrivateChat`) y `1721-1747` (`exportChat`)
  - (Menor, lecturas con error tardío: `RecetasViewModel.kt:1354`, `1367`, `1391`, `1430`, `1583`)
- **Origen:** Este cambio añadió guardas `chatFamilyId != family` y `privateChat != chat` al resto de operaciones de chat, pero no en `exportChat` ni `exportPrivateChat`.
- **Escenario concreto:** La persona pulsa «Exportar chat» (o «Exportar conversación») en `fam-a`. Antes de que el servidor termine de devolver todo el historial, cambia a `fam-b` o su familia cambia sola y el chat se cierra. Al responder el servidor, `onReady`/`onExported` abre la hoja de compartir de Android encima de `fam-b` con los mensajes de `fam-a` bajo un encabezado genérico (`"💬 Chat familiar"` / `"Conversacion privada - export"`) que no indica de qué familia proceden.
- **Propuesta mínima:** Comprobar `if (chatFamilyId != family) return@onSuccess` en `exportChat` y `if (privateChat != chat) return@onSuccess` en `exportPrivateChat` antes de invocar el callback; y en las cargas de solo lectura (`loadHistory`, `loadOlderPrivateChat`, `loadConversations`), emitir el aviso de fallo solo si ese chat/familia sigue activo.

### H205 — Baja (anterior a este cambio, ampliado por `enterFamily()`; asumible en sprint 6.2)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:445-470`
- **Origen:** Comportamiento base preexistente en `refreshFamiliesFromServer()`, cuyos efectos secundarios aumentan al introducir `enterFamily()`.
- **Escenario concreto:**
  1. **Sin ninguna familia (`active == null`, líneas 463-467):** Si la persona es expulsada de su única familia, el `else` no llama a `closeChat()` ni a `closePrivateChat()`, dejando sockets, polling y referencias de chat abiertos (a diferencia de `enterFamily()`), y no muestra ningún aviso.
  2. **Respuesta tardía tras `logout()` o cambio de cuenta (líneas 445-462):** `refreshFamiliesFromServer()` no comprueba que la sesión siga abierta para el mismo `userId`. Si `api.families()` vuelve tras cerrar sesión (o tras entrar otra persona en el mismo móvil), ahora además de reescribir `sessionStore.familyId` ejecuta `enterFamily()` completo (`refresh()`, `loadFamilyMembers()`, etc.) y emite `"Familia activa: ..."` o `"Ya no estás en la familia que veías..."`.
- **Propuesta mínima:** Añadir `closeChat()` y `closePrivateChat()` en la rama `else` (`active == null`), y capturar `userId` antes de `api.families()` descartando la respuesta si `!_isLoggedIn.value || container.sessionStore.userId != userId`. Si se prefiere acotar este sprint al cambio entre familias de la misma cuenta, la parte de cierre/cambio de cuenta puede ir al sprint 6.2.

---

## Valoración del ámbito revisado

- **Aislamiento entre familias:** Las mutaciones de miembros (`invite`, `updateRole`, `updateMember`, `remove`, `uploadFamilyAvatar`, `createOrGetConversation`) y todas las peticiones REST de chat familiar y privado ya no leen `sessionStore.familyId` al salir; van siempre a la familia que se estaba viendo y las respuestas de miembros/foto/bandeja comprueban `isActive(familyId)`. Quedan por cerrar la fuga visual/cursor de chat privado (**H201**), las guardas en callbacks secundarios del WebSocket (**H202**) y el callback tardío de exportación (**H204**).
- **Experiencia cuando la familia cambia sola:**
  - Con un diálogo de miembros abierto (`Invitar`, `Editar`, `Cambiar rol`, `Expulsar`): los cuatro se cierran con `remember(activeFamilyId)` y en Perfil sí se muestra el snackbar explicativo.
  - Con un chat o la bandeja de conversaciones abiertos (con o sin borrador a medias): descartar el borrador es correcto para no enviarlo a otra familia, pero hoy el aviso explicativo se pierde al cerrarse el overlay (**H200**).
- **Textos:** `"Ya no estás en la familia que veías. Ahora ves ${active.name}"` es claro, humano y cubre tanto expulsión como desaparición de la familia. (Las ausencias de tilde en `"conversacion"` en `RecetasViewModel.kt:1367, 1391, 1526, 1536` son anteriores a este cambio).
- **Proporcionalidad y vuelta atrás:** Diseño limpio y proporcionado. Vuelta atrás segura por `git revert`, sin migraciones ni impacto en servidor o contratos.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `docs/roadmap.md` (sprint 2.3c y nota C1) refleja bien el alcance previsto.
  - `HANDOFF.md` sobrestima dos puntos respecto al código actual: línea 15 (supervivencia de la foto al cierre por el sistema, **H203**) y líneas 18-19 (aviso visible al cerrarse los chats por cambio automático, **H200**).

---

## Validación ejecutada y no ejecutada

- **Revisado en esta auditoría (solo lectura):** `diff-tarea.patch`, `log.txt`, `tests.txt` (474 pruebas Android, 0 omitidas, 0 fallos o errores), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 hallazgos no verificados en fixtures `example.test` fuera del diff; resultado OK), `evidencia.json` (`exit_code: 0`, 254 049 ms) y los 18 archivos fuente completos en `fuentes/`.
- **No ejecutado por este revisor:** No se han ejecutado comandos, compilaciones ni pruebas (sesión en modo solo lectura).
- **No verificado directamente en la evidencia aportada ni ejecutado según el encargo:** La compilación del APK debug y las 40 pruebas de mutación mencionadas en `HANDOFF.md` no tienen salida adjunta en la carpeta de revisión; no se ha probado en emulador, en un móvil real ni en compilación release.
