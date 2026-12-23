Commit: aa38007362e8ccc999d205969525cb674b1657fa
Evidencia-SHA256: 973d6681a2a5619c1856ee2bfc3201bdef2eaf77bc69b0b5958f32f5c5f093c9
Veredicto: APROBADA

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon xhigh]

**Tarea** `fix-2026-12-23-familia-miembros-chat` (nivel H) · Ronda 3 de 3 · Ámbito: diseño y riesgo.

## Resumen y criterio de aprobación

Los tres hallazgos pendientes de la ronda 2 de este ámbito (**H206**, **H207** y **H208**) y todos los de Codex previstos para esta ronda (**R217** a **R221**) quedan resueltos de forma limpia, proporcionada y cubiertos por pruebas unitarias y de interfaz. El aislamiento entre familias distintas y entre personas de la misma familia en un dispositivo compartido queda cerrado en todo el alcance de H151 y C1. Solo cambia Android, sin migración ni cambios de servidor o contrato.

- **Qué impide aprobar:** **Nada.**
- **Qué puede ir a una tarea posterior (sprint 6.2):** **H210** (Baja, nuevo) y los residuos ya documentados en `HANDOFF.md` (**H205.1**, **R222**, **H209**, guardado de nombre/avatar en `UserRepository` al cerrar sesión y mensaje en vuelo o editado por otra persona tras vaciar el chat). Ninguno permite mezclar datos entre familias ni expone contenido privado de chats entre personas.

### Verificación de hallazgos de la ronda 2

| Hallazgo | Estado | Verificación en `aa38007` |
|---|---|---|
| **H206 / R219** (Media / Alta) | **Resuelto** | `onMessage` (`RecetasViewModel.kt:1639`) y `onPrivateMessage` (`RecetasViewModel.kt:1437`) exigen identidad referencial de apertura (`familyChat === chat` / `privateChat === chat`) dentro de `onMain`. `mergeChat` (`RecetasViewModel.kt:1906`) y `mergePrivateMessages` (`RecetasViewModel.kt:1610`) conservan la copia con mayor `syncVersion`. Probado en `FamilyInViewTest` (`un mensaje de la conexion cerrada no entra al reabrir el mismo chat` y `un mensaje no vuelve a una version anterior`). |
| **H207 / R217** (Media / Alta) | **Resuelto** | `loadConversations()` (`RecetasViewModel.kt:1391-1402`), `createOrGetConversation()` (`RecetasViewModel.kt:1405-1416`) y `loadFamilyActivity()` (`RecetasViewModel.kt:1308-1317`) capturan `account()` y exigen familia activa y cuenta en éxito y fallo. `OpenFamilyChat` (`RecetasViewModel.kt:1243-1248`) y `OpenPrivateChat` (`RecetasViewModel.kt:1286-1291`) guardan `account` y la comparan en `sameChat`/`sameConversation`, aislando envíos, ediciones, borrados y vaciados entre personas de la misma familia. Probado en `FamilyInViewTest` (`lo privado de una persona no lo ve otra de su familia que entra despues`). |
| **H208 / R218** (Baja / Alta) | **Resuelto** | `OpenFamilyChat.history` y `OpenPrivateChat.history` rotan con `Any()` al confirmarse `clearChat()` (`RecetasViewModel.kt:1785-1786`) y `clearPrivateChat()` (`RecetasViewModel.kt:1586-1587`), que siempre relanzan la carga reciente. `isCurrent(chat, asked)` (`RecetasViewModel.kt:1293-1295`) protege `loadRecent*`, `loadOlder*`, `startChatPolling`, cursores, `hasMoreOlder` y el indicador `loading` (incluso tras el `emit` de error). Cubierto en 3 pruebas nuevas de `FamilyInViewTest`. |
| **R220** (Media) | **Resuelto** | `session = Any()` rota en `sessionEnded()` (`RecetasViewModel.kt:248-253`) y entra en `Triple(it, generation, session)` dentro de `account()` (`RecetasViewModel.kt:263-266`), distinguiendo sesiones sucesivas de la misma persona cuando caduca el token sin vaciar Room. Probado en `FamilyInViewTest` (`lo pedido antes de caducar no vale al volver a entrar la misma persona`). |
| **R221** (Media) | **Resuelto** | `LaunchedEffect(availableUpdate, familyNotice != null)` (`RecetasApp.kt:434-436`) cancela temporalmente el snackbar indefinido de versión nueva sin llamar a `dismissUpdate()` cuando aparece `familyNotice`, y lo vuelve a mostrar al terminar el aviso familiar (sonando de nuevo `SoundEffect.ALERT`). Probado en `FamilyChangeScreenTest` (`elCambioDeFamiliaSeExplicaAunqueHayaAvisoDeVersionNueva`). |

---

## Hallazgos (desde H210; ninguno impide aprobar)

### H210 — Baja (introducido en esta tarea; no impide aprobar; aplazable al sprint 6.2)
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1668-1676` (`closeChat`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1776-1791` (`clearChat`)
- **Origen:** Introducido al restringir el limpiado en memoria de `clearChat()` a `familyChat?.takeIf(chat::sameChat) ?: return@onSuccess` sin vaciar `_chatMessages` en `closeChat()` (a diferencia de `closePrivateChat()`, que sí vacía `_privateMessages`, `_privateChatHasMoreOlder` y `privateChatOldestCursor`).
- **Escenario concreto:**
  1. En el chat familiar de `fam-a` con mensajes cargados en `_chatMessages`, la persona pulsa «Borrar chat para mí» (`clearChat()`) y pulsa Atrás (`closeChat()`) antes de que el servidor responda.
  2. `closeChat()` deja `familyChat = null`, pero conserva `_chatMessages`, `_chatHasMoreOlder` y `chatOldestCursor` en memoria mientras `fam-a` siga activa.
  3. El servidor confirma `clearChat(fam-a)`: como `familyChat` es `null`, `clearChat()` retorna sin limpiar `_chatMessages`, `_chatHasMoreOlder` ni `chatOldestCursor`.
  4. Si la persona reabre el chat familiar de `fam-a` sin red (o mientras tarda `loadRecentChat`), vuelve a ver en pantalla los mensajes que ya había vaciado hasta que se complete una carga con red. No mezcla familias ni cuentas: cualquier cambio de familia o cierre de sesión ejecuta `leaveFamily()` → `clearFamilyScopedState()`.
- **Propuesta mínima:** En `clearChat()`, si `familyChat == null` pero siguen activas la misma familia y cuenta (`isActive(chat.familyId) && account() == chat.account`), vaciar igualmente `_chatMessages`, `_chatHasMoreOlder` y `chatOldestCursor` (o bien limpiar ese estado al cerrar en `closeChat()`, en simetría con `closePrivateChat()`). Aplazable sin problema al sprint 6.2.

---

## Valoración del ámbito revisado

- **Riesgo de mezclar datos entre familias o personas:**
  - **Entre familias:** Cerrado de forma consistente en miembros, invitaciones, foto del grupo, chat familiar, chat privado, bandeja, sockets, presencia, avisos de actividad y exportaciones. `PrivateChatRepository` ya no recibe `SessionStore` y `ChatRepository` no lee `sessionStore.familyId`.
  - **Entre personas en dispositivo compartido:** La combinación `(userId, cacheGeneration, session)` en `account()`, unificada por `sessionEnded()` en cierre manual, caducidad de sesión, borrado de cuenta y cambio de servidor, impide que conversaciones privadas (incluyendo `lastMessagePreview`), chats abiertos, vaciados tardíos, novedades por sección, lista de familias o estado de cuenta salten de una sesión a otra, incluso dentro de la misma familia o al volver a entrar la misma persona tras caducar la sesión.
- **Si lo aplazado puede esperar al sprint 6.2:** **Sí, todo lo aplazado puede esperar:**
  - **H205.1** (chat abierto al quedarse sin ninguna familia): anterior, no hay otra familia con la que mezclar datos, y el estado familiar y la conexión de avisos ya se limpian (`RecetasViewModel.kt:471-475`).
  - **R222** (aviso de error de bandeja al cerrarla sin cambiar de familia) y **H209** (repetición del aviso de cambio de familia si se abre un chat antes de agotar los 10 s): severidad Baja, solo UX de avisos, sin riesgo de datos.
  - **Nombre/foto de perfil al cerrar sesión (`UserRepository` y `RecetasViewModel.kt:664-685`):** anterior y fuera de chats y familia; encaja directamente en el sprint 6.2 junto a R10. Al corregirlo en el 6.2 habrá que guardar también `account()` en `updateDisplayName()` y `uploadAvatar()` del `RecetasViewModel`, además de `UserRepository`.
  - **Mensaje en tránsito al vaciar o editado después por otra persona:** anterior y sin solución completa solo en cliente sin conocer el corte `clearedAt` del servidor; no mezcla familias ni cuentas y se corrige al reabrir.
- **Textos:** Claros, naturales y correctos en todo lo añadido o modificado (`"Ya no estás en la familia que veías. Ahora ves ${active.name}"`, `"Chat borrado para ti"`, `"Conversación borrada para ti"`). No se introducen erratas nuevas; las tildes faltantes en mensajes de error de `"conversacion"` son anteriores. Que el aviso de versión nueva vuelva a sonar (`SoundEffect.ALERT`) tras ceder paso al aviso de cambio de familia es un compromiso menor y proporcionado para un caso poco frecuente.
- **Proporcionalidad:** Muy buena. El diseño (`Any()` como tokens de sesión, conexión e historial; clases sin `data` para identidad referencial por apertura; `isCurrent`, `sameChat`/`sameConversation`, `onMain`, `remember(activeFamilyId)` y `rememberSaveable`) resuelve carreras reales sin añadir dependencias, sin tocar servidor/Room y manteniendo un código fácil de leer y verificar.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md` con el código:**
  - `HANDOFF.md` describe con precisión lo implementado, las pruebas, las limitaciones no probadas (emulador, móvil real, release y recorrido completo del selector de Android) y los residuos aplazados. Se corrigió el matiz sobre mensajes enviados propios al reabrir el mismo chat, y las afirmaciones de la ronda 1 sobre conexiones cerradas y cambios de cuenta ahora coinciden con el código tras resolver H206/R219 y H207/R217. Solo cabe tener presente que el residuo del perfil al cerrar sesión (`HANDOFF.md:25`) implica tanto a `UserRepository` como a `RecetasViewModel.kt:664-685`.
  - `docs/roadmap.md` refleja con exactitud el alcance del sprint 2.3c (H151 y C1). Al cerrar e integrar el 2.3c convendrá añadir a sus notas y al sprint 6.2 los residuos aplazados (`H205.1`, `R222`, `H209`, `H210`, perfil al cerrar sesión y mensaje en vuelo al vaciar).

---

## Validación ejecutada y no ejecutada

- **Revisado en esta auditoría (solo lectura dentro de `.superpowers/revision-35/`):**
  - `diff-correccion.patch` (rango `237802e..aa38007`), `diff-tarea.patch` (rango completo `af379d1..aa38007`, 11 archivos Android), `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`, `evidencia.json` (`commit: aa38007362e8ccc999d205969525cb674b1657fa`, perfil `android`, `exit_code: 0`, 259 268 ms), `tests.txt` (verificada la suma aritmética de las 42 clases: **498 pruebas Android, 0 omitidas, 0 fallos o errores**, incluidas 33 en `FamilyInViewTest` y 7 en `FamilyChangeScreenTest`), `scan.txt` (Semgrep: 0 hallazgos; TruffleHog: 3 hallazgos no verificados en ejemplos `example.test` fuera del diff; resultado OK) y los archivos fuente completos relevantes en `fuentes/`.
  - Revisión estática de seguridad en el ámbito de aislamiento entre familias, sesiones en dispositivo compartido y concurrencia de sockets/historial; no se ha ejecutado `owasp-compliance-checker`, por lo que no se declara un PASS formal de conformidad OWASP.
- **No ejecutado por este revisor:** No se han ejecutado comandos, Gradle, Semgrep, TruffleHog ni `validate-review-ledger.mjs`, ni se han modificado archivos ni lanzado subagentes (sesión en solo lectura).
- **No verificado directamente ni ejecutado según el encargo y `HANDOFF.md`:** No se adjunta salida de la compilación del APK de depuración ni de las 28 mutaciones introducidas a propósito en esta ronda (ni las de rondas 1 y 2, que no se repitieron); no probado en emulador, en móvil real, en compilación release ni con muerte real del proceso durante el selector de imágenes de Android.

**Revisiones pendientes:** Ronda 3 de Codex (pendiente de su informe; con ambas favorables, la tarea queda lista para integrar en `main` conforme a las autorizaciones vigentes).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
