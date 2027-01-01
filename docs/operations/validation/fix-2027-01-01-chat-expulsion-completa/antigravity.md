Commit: 24510ae9368575a538180aeb05296ac07e03094a
Evidencia-SHA256: 552cd44701fc410f98540ee118476b8a663ae8f18b870d6a8ddfc4848777de08
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Modelo efectivo declarado: Gemini Neon, esfuerzo `xhigh` (coincide con el recomendado `gemini-4-neon xhigh`; tabla de `docs/operations/modelos-multiagente.md` revisada el 2026-12-20, vigente). Revisión en solo lectura de la tarea `fix-2027-01-01-chat-expulsion-completa` (sprint 6.1, ronda 2 de 3) sobre el rango completo `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..24510ae9368575a538180aeb05296ac07e03094a`, con foco en las correcciones de la ronda 1 (`09cec2c..24510ae`) y sus efectos, aplicando el criterio acordado el 2027-01-01.

---

## Dictamen de diseño y riesgo

**Qué impide aprobar:** Nada. No hay fallos bloqueantes, altos ni medios según el criterio acordado (seguridad o privacidad, datos de una persona o familia a la vista de otra, pérdida o corrupción de datos, o función principal rota, incorrecta o bloqueada).

**Qué puede ir a una tarea posterior (sprint 6.2):** **H343** (Baja, introducido por la corrección de R436 en Android): limpieza en memoria/estado restaurado de `kept` cuando entra una cuenta distinta, como higiene de defensa en profundidad; no expone texto alguno en pantalla a la otra persona.

### Cierre de hallazgos de la ronda 1

- **H341 (Cerrado — escritorio):** `PendingEdits` (`desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/state/PendingEdits.java:14-79`) guarda la `syncVersion` visible al pulsar *Guardar* y `forgetOutdated()` descarta cualquier edición no guardada (salvo las que siguen en vuelo) en cuanto `log.latest(messageId)` tiene una versión posterior —cubriendo ediciones remotas y borrados del chat familiar, tanto en `textOr()` como en `texts()`. `ChatView.doClear()` (`ChatView.java:843`) limpia `pendingEdits`; `PrivateChatView.deleteMessage()` (`PrivateChatView.java:631`) llama a `pendingEdits.forget(message.id())` y `PrivateChatView.doClear()` (`PrivateChatView.java:724`) llama a `pendingEdits.forgetChat(targetConversation)` antes de comprobar si cambió la conversación abierta, evitando residuos aunque se haya pasado a otro privado. Comprobado en `PendingEditsTest` (7 pruebas), `Arnes75` y sus mutaciones.
- **H342 (Cerrado — escritorio):** `PrivateChatView.isMine()` (`PrivateChatView.java:943-948`) consulta `context.getSession().getUserId()` si `myUserId` seguía nulo o vacío, protegido con `context.getSession().isCurrent(scope)` para no tomar el identificador de una sesión posterior. Verificado en `Arnes75` y en la mutación `9 no sabe quién es`. Nota menor: si un chat privado ya estaba pintado en pantalla antes de que el reintento de 10 s de `ChatView` resuelva `/users/me`, las burbujas ya pintadas se recolocarán al siguiente render (reabrir la conversación, actualizar o recibir/enviar un mensaje), sin necesidad de cambiar de familia ni reiniciar.
- **R436 (Cerrado — Android):** `RecetasApp.kt:545-548` guarda `kept` como `Pair(me, text)` (`kotlin.Pair` es `Serializable` para `Bundle`) y `lost()` exige `kept.first == me`, por lo que `KeepWritten` y `covered()` ignoran el texto recuperado de otra cuenta tras el cierre del proceso y la caducidad de sesión. Verificado con dos pruebas nuevas con `StateRestorationTester` en `FamilyChangeScreenTest.kt:1021-1055` y dos mutaciones nuevas en `mutaciones/android.mjs`. Queda únicamente la reserva menor de limpieza en memoria **H343**.
- **R437 (Cerrado — escritorio):** `PendingEdits` impide abrir un segundo diálogo de edición sobre el mismo mensaje mientras el guardado anterior sigue en curso (`isSaving(message.id())` en `ChatView.java:652-655` y `PrivateChatView.java:526-529`; `saving()` justo antes de lanzar el hilo y `saved()`/`failed()` en el hilo de JavaFX). Con ello desaparece la carrera `A → B → A` y la posibilidad de dos peticiones `PUT` simultáneas sobre el mismo mensaje.
- **R438 (Cerrado — escritorio):** `MainWindow.mayLoseWritten(leave)` (`MainWindow.java:489-501`) comprueba `written()` antes de cerrar la ventana (`setOnCloseRequest`, línea 138), cambiar de familia manualmente (`chooseFamily`, línea 503), cerrar sesión (`doLogout`, línea 800) y cambiar o restablecer la dirección del servidor (`createServerConfigEditor`, líneas 1334 y 1356). Si `visit == null` (`LoginView` o cerrando sesión), `written()` devuelve vacío y no pregunta. Si durante la pregunta la ventana se rehace sola, `sideMenu == asking` impide ejecutar la acción destructiva sobre la vista nueva. Al quitar el desactivado inmediato del botón «Cerrar sesión» (línea 868), cancelar la salida permite volver a pulsarlo, y `doLogout()` corta reentradas con `visit == null` y retirando el panel. Además, `refreshPersistedRole()` (`MainWindow.java:336`) envuelve `showMain()` con `keepingWritten()` por si la familia cambia al arrancar.
- **R439 (Cerrado — arnés):** `Arnes74.java:23,24,48` exige exactamente una suscripción válida a `/topic/users/u-1/inbox`, cero a usuarios ajenos (`1 0`) y retira las conexiones de `live` en `onClosing`.

### Respuesta a las preguntas del ámbito

1. **Claridad de la pregunta al salir, cambiar de familia o de servidor y cerrar la ventana, y del aviso cuando aún se guarda un cambio:**
   - **Pregunta (`MainWindow.java:492-498`):** título *«Hay algo a medio escribir»*, cabecera *«¿Perder lo que has escrito?»*, cuerpo *«Tienes una nota, un mensaje o un cambio que no consta como guardado, y se perderá.»*, botón de cancelación (`CANCEL_CLOSE`) *«Seguir aquí»* y acción explícita según el caso (*«Cerrar la aplicación»*, *«Cambiar de familia»*, *«Cerrar sesión»*, *«Cambiar de servidor»*). Se entiende sin conocimientos técnicos, evita la jerga, es prudente y honesto con envíos en vuelo (*«no consta como guardado»*) y deja la opción segura como salida al cancelar o pulsar Escape.
   - **Aviso de guardado en curso (`ChatView.java:653`, `PrivateChatView.java:527`):** *«Aún se está guardando el cambio anterior de ese mensaje. Espera un momento.»* Claro, directo y mostrado por el mismo canal de estado que *«Guardando mensaje...»* y *«Mensaje editado.»*.
2. **Si Android y escritorio se comportan igual donde deben:**
   - **Sí.** Con la incorporación de `mayLoseWritten()` en escritorio y `PendingEdits`, ambos clientes quedan alineados en todo lo relevante del sprint 6.1: espera progresiva `2, 4, 8, 16, 30 s` con reinicio solo tras 30 s estables; aviso único por conexión ante `1008`/`ERROR` y silencio ante caídas de red ordinarias; prohibición de conectar sin `userId`; aislamiento de datos y textos recuperados por cuenta y familia; un único guardado de edición en vuelo por mensaje y recuperación sin perder cambios fallidos; confirmación antes de descartar contenido no guardado en salidas voluntarias (en Android mediante `LeaveFormOnBack` al cerrar el chat o abandonar formularios; en escritorio mediante `mayLoseWritten` en cierre, salida, cambio de familia y cambio de servidor); recuperación automática de texto en expulsiones; cierre total de chats sin familia; y reentrada sin reiniciar al volver a tener familia.
3. **Si `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` dicen lo que hace el código:**
   - **Sí.** Los tres reflejan con precisión el comportamiento actual, el cierre de R436 a R439 y H341 a H342, los recuentos reales (`858` pruebas en Android, `368` con `1` omitida en escritorio, `154` mutaciones —`55` + `99`—, `650` recorridos generales y `116` específicos de expulsión/vuelta/identidad/edición/salidas), el escaneo sin bloqueantes y lo pendiente de probar en entorno real. `HANDOFF.md` corrige además con transparencia el aviso erróneo del encargo de la ronda 1 sobre R438.

### Evaluación del rango completo (`1a029d18..24510ae9`)

| Área | Dictamen |
|---|---|
| Espera progresiva `2, 4, 8, 16, 30 s` y reinicio tras 30 s estables | Favorable en Android y escritorio. |
| Aviso único por conexión ante `1008`/`ERROR`; cero consultas en caídas de red | Favorable en ambos clientes. |
| Aislamiento familiar y entre cuentas (incl. restauración tras cierre de proceso en Android) | Favorable (R436 cerrado; mejora de higiene H343 aplazable). |
| Arranque sin `userId`, fallo de `/users/me` e identificación en chats privados | Favorable (R432, R439 y H342 cerrados). |
| Edición de mensajes (expulsión, error de red, un guardado a la vez, caducidad por versión/borrado/vaciado) | Favorable (R433, R437, H339 y H341 cerrados). |
| Confirmación al cambiar de familia, cerrar sesión, cambiar de servidor o cerrar ventana (escritorio) | Favorable (R438 cerrado). |
| Cierre de chats sin familia, orden de avisos y vuelta sin reiniciar | Favorable (R434, R435 y H340 cerrados). |
| Alcance sin cambios de servidor ni migraciones, y coherencia documental | Favorable (`26/26` rutas coinciden exactamente con `owned_paths`). |

---

## Hallazgos

### H343 — Baja (introducido por este cambio; puede ir al sprint 6.2)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:545-548`
- **Escenario concreto:**
  1. La persona A (`userId = "u-A"`) es expulsada mientras escribía un mensaje privado; `kept` guarda `Pair("u-A", "<texto de A>")` en `rememberSaveable`.
  2. Con el aviso abierto, la app pasa a segundo plano y Android destruye el proceso, guardando `kept` en `SavedInstanceState`.
  3. La sesión de A caduca en segundo plano; al abrir la app aparece `LoginScreen` y entra la persona B (`userId = "u-B"`).
  4. `MainShell` se compone con `me = "u-B"`, restaura `kept = Pair("u-A", "<texto de A>")` y `lost()` devuelve `""`, de modo que **B nunca ve el texto de A**. Sin embargo, nada borra `kept`: el texto privado de A permanece retenido en el estado de `MainShell` durante toda la sesión de B (y vuelve a serializarse en `SavedInstanceState` si Android destruye el proceso mientras B usa la app) hasta que B sobrescriba `kept` o cierre sesión normalmente. Además, `kept.first == me` aceptaría un par `null == null` si alguna sesión heredada llegase sin `userId` (aunque en el flujo actual `SessionStore.open()` exige `userId: String` no nulo).
- **Propuesta mínima:** Exigir `me != null && kept.first == me` en `lost()` y añadir `LaunchedEffect(me) { if (kept.first != me && kept.second.isNotEmpty()) kept = me to "" }` para purgar en el acto cualquier texto recuperado que no pertenezca a la cuenta activa.

---

## Validación ejecutada y no ejecutada

**Validación ejecutada en esta revisión (solo lectura sobre `24510ae9368575a538180aeb05296ac07e03094a`, evidencia `552cd447...`):**
- Lectura completa de `encargo-antigravity.md`, `diff-correccion.patch`, `diff-tarea.patch`, `ronda1-codex.md`, `ronda1-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/android.mjs`, `mutaciones/escritorio.mjs`, `mutaciones/resultados.txt`, `mutaciones/recorridos.txt`, `mutaciones/Arnes74.java`, `mutaciones/Arnes75.java` y las fuentes completas afectadas y de contexto en `fuentes/` (`RecetasApp.kt`, `RecetasViewModel.kt`, `ChatSheet.kt`, `ChatRepository.kt`, `ChatScreen.kt`, `SharedComposables.kt`, `NotesScreens.kt`, `SessionStore.kt`, `FamilyChangeScreenTest.kt`, `MainWindow.java`, `ChatView.java`, `PrivateChatView.java`, `ConversationsView.java`, `NotesView.java`, `SideMenu.java`, `LoginView.java`, `AppSession.java`, `ChatLog.java`, `PendingEdits.java`, `PendingEditsTest.java`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`).
- Cotejo 1 a 1 de las **26 rutas** de `diff-tarea.patch` con `owned_paths` de `evidencia.json` (coincidencia exacta, sin servidor ni migraciones), y comprobación de la base `1a029d18...`, el commit `24510ae9...` y la sucesión de `fix-2027-01-01-chat-sin-bucle`.
- Recuento independiente desde los ficheros aportados:
  - **Android** (`gradle testDebugUnitTest --rerun-tasks`, 316 827 ms): **58 clases, 858 pruebas, 0 omitidas, 0 fallos o errores** (`FamilyChangeScreenTest` pasa de 42 a 44).
  - **Escritorio** (`mvn -B -f desktop/pom.xml test`, 14 354 ms): **52 clases, 368 pruebas, 1 omitida** (`TokenVaultTest`), **0 fallos o errores** (se añade `PendingEditsTest` con 7 pruebas).
  - **Mutaciones:** **154/154** detectadas (**55/55** en `android.mjs` y **99/99** en `escritorio.mjs`, todas ejecutadas sobre el código corregido).
  - **Recorridos JavaFX con ventana real y servidor simulado:** **116/116** `BIEN` específicos (`Arnes61` 11 + `Arnes71` 28 + `Arnes72` 11 + `Arnes73` 20 + `Arnes74` 12 + `Arnes75` 34) y **650/650** `BIEN` en los 14 recorridos generales (`0 mal, salida 0`).
  - **Escaneo de seguridad (`scan.txt`):** Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 hallazgos no verificados en URIs de ejemplo (`example.test`), 0 bloqueantes.
- Revisión manual de diseño, aislamiento entre cuentas y familias, concurrencia de diálogos/peticiones, paridad Android/escritorio, claridad de textos y coherencia documental.

**Validación no ejecutada ni comprobada:**
- No se han ejecutado comandos, compilaciones, suites de pruebas, arneses, mutaciones, escáneres, cálculo independiente del SHA-256 de `evidencia.json` ni `validate-review-ledger.mjs --authorship/--gate` (sesión estrictamente de solo lectura).
- No se ha ejecutado `owasp-compliance-checker` (herramienta no ejecutada en esta sesión de solo lectura; no se declara certificación OWASP).
- Sin probar con una expulsión en el servidor real, en teléfono físico, en Android 15 o posterior, con TalkBack, en compilación de publicación (`release`) ni en el instalador de escritorio.

**Revisiones pendientes:** Codex (ronda 2 de `fix-2027-01-01-chat-expulsion-completa`, si aún no consta favorable). Con ambas revisiones favorables y la CI en verde, la tarea puede pasar a `APROBADA`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
