Commit: 7c797fc0fb0ad089745c1199f9030bab33286b6c
Evidencia-SHA256: 207a0e22ac9dfc0a977c3d4fafe32c4d6d3ab6b86d0c2d4cf7125086f00817a3
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Modelo efectivo declarado: Gemini Neon, esfuerzo `xhigh` (coincide con el recomendado `gemini-4-neon xhigh`; tabla de `docs/operations/modelos-multiagente.md` revisada el 2026-12-20, vigente). Revisión en solo lectura sobre el rango completo `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..7c797fc0fb0ad089745c1199f9030bab33286b6c` (sprint 6.1) a partir de las entradas preparadas en `C:/tmp/w61a/.superpowers/revision-71r2/`.

---

## Dictamen de diseño y riesgo

**Todos los hallazgos de la ronda 1 (H326 a H333, así como los técnicos R417 a R424 en lo que toca a diseño y riesgo) quedan cerrados.** El cambio resuelve el bucle de reconexión cada 2 s tras una expulsión, mantiene intacto el aislamiento entre familias y sesiones, evita la pérdida silenciosa de borradores sin mezclarlos con otra familia y garantiza salida en ambas aplicaciones al volver a pertenecer a una familia. No queda ningún hallazgo bloqueante ni de severidad Alta; las reservas restantes (**H334** a **H338**) son de impacto acotado y pueden pasar al sprint 6.2.

### Cierre de H326 a H333

- **H326 (Cerrado):** `RecetasViewModel.noFamily` (`RecetasViewModel.kt:543-546`) es observable, `RecetasApp.kt:464-467` usa `(activeFamilyId, noFamily)` como clave para cerrar el chat familiar y las conversaciones privadas al quedarse sin familia, `startChatBadge()`, `openChat()` y `openPrivateChat()` (`RecetasViewModel.kt:1617,1734,1947`) bloquean cualquier apertura mientras `_noFamily.value` sea `true`, y pulsar las tarjetas de chat muestra `NO_FAMILY` (`RecetasApp.kt:793-794`). Queda únicamente una carrera muy estrecha con `createOrGetConversation` en vuelo (**H337**).
- **H327 (Cerrado):** En Android, `refresh()` consulta `refreshFamiliesFromServer()` cuando `_noFamily.value` es `true` (`RecetasViewModel.kt:804-809`). En el escritorio, `sync()` llama a `loadFamily()` tanto si `withoutFamily` es `true` (`MainWindow.java:689-693`) como si `pull()` falla (`MainWindow.java:719-723`). Ambas rutas están cubiertas por pruebas y por `Arnes71` (`triggerSync` / `triggerInitialSync`).
- **H328 (Cerrado):** `CONTINUAR.md:7649-7663` lleva fecha `2027-01-01`, cifras exactas de pruebas y mutaciones (`848`/`39` en Android; `361` con 1 omitida/`36` en escritorio), escaneo «sin hallazgos bloqueantes» y comportamiento acorde con el código.
- **H329 (Cerrado):** Volver a la misma familia en escritorio pasa por `enterFamily()` (`MainWindow.java:416,484-495`), que actualiza el rol con `parseFamilyRole(selected.role())`, vacía el centro, reconstruye la ventana, lanza `triggerInitialSync()` y anuncia la familia activa.
- **H330 (Cerrado):** El escritorio anuncia «Ya no estás en la familia que veías. Ahora ves \<nombre\>» al cambiar por expulsión (`MainWindow.java:414-415`) y «Ya no estás en ninguna familia» al quedarse sin ninguna (`MainWindow.java:426-428`), limpia `unseen` (`MainWindow.java:423-424`), cambia el estado de `ChatView` cerrado a «Chat cerrado: ya no estás en esta familia» (`ChatView.java:1046-1049`) y deshabilita exportar y vaciar (`ChatView.java:282-283`).
- **H331 (Cerrado):** En Android, `if (currentFamilyId != null) _familyNotice.value = NO_FAMILY` (`RecetasViewModel.kt:535`) avisa a quien fue expulsado con la app cerrada y no avisa a quien nunca tuvo familia (`FamilyInViewTest.kt:305-321`).
- **H332 (Cerrado):** Lo que se estuviera escribiendo en los chats (en escritorio, también en la nota abierta y en borradores de conversaciones privadas) se muestra en un diálogo para copiarlo sin guardarlo ni pasarlo a la nueva familia (`RecetasApp.kt:188-213`, `SharedComposables.kt:272,299-310`, `MainWindow.java:433-461`, `ChatView.java:256-259`, `PrivateChatView.java:266-277`, `NotesView.java:264-266`). Al cerrar sesión o caducar esta, ambos clientes descartan el diálogo (`MainShell` se desmonta en Android; `closeOtherWindows()` lo cierra en escritorio).
- **H333 (Cerrado):** `ChatSocket.kt:63,69,134` y `ChatSocket.java:73,111,368` usan `AtomicBoolean rejected` reiniciado en `connect()`, emitiendo como máximo un aviso por conexión.

### Respuesta a las preguntas del ámbito

1. **Qué ve y entiende la persona expulsada (con otra familia o sin ninguna, también con algo a medio escribir):**
   - **Con otra familia:** ambas aplicaciones desconectan de inmediato el socket expulsado, pasan a la familia restante y explican el cambio (*«Ya no estás en la familia que veías. Ahora ves \<nombre\>»*). En escritorio, si hay un diálogo modal abierto, la conexión se corta ya y la transición visual espera a que se cierre una sola vez (`expelled` + `afterDialog`). En Android, si estaba escribiendo en un chat, el texto aparece en un diálogo para copiarlo; los formularios siguen abiertos con su `FormOwner` original, como antes. En escritorio se recogen también borradores privados y la nota abierta. Detalle pendiente en Android: el aviso de destino se dispara a la vez detrás del diálogo de borrador (**H334**).
   - **Sin ninguna familia:** ambas cierran los chats, detienen las reconexiones y muestran *«Ya no estás en ninguna familia»* (también si la expulsión ocurrió con la aplicación cerrada, sin avisar a quien nunca tuvo familia). En Android los chats no se pueden reabrir y al pulsarlos se repite el aviso; en escritorio el menú lateral pone *«Sin familia»*, se limpian los avisos `unseen` y el chat familiar muestra *«Chat cerrado: ya no estás en esta familia»* con exportar y vaciar deshabilitados. Quedan matices menores de texto/estado en escritorio (**H335**, **H336**).
2. **Si siempre tiene salida:**
   - **Sí.** Quien vuelve a entrar en la misma familia o en otra recupera el acceso sin reiniciar pulsando «Actualizar» en Android o «Sincronizar» en escritorio (también si la expulsión no se había detectado aún y la sincronización falla en escritorio; en Android, si no había red al abrir y vuelve, el socket de avisos sigue activo y dispara `loadFamilyInfo()` en cuanto reintenta, en ≤ 30 s). Una respuesta HTTP anterior que llegue tarde no deshace la recuperación ni el cambio de familia (`familiesAsked`/`familiesShown`).
3. **Si Android y escritorio se comportan igual donde deben:**
   - **Sí en todo lo esencial:** espera exponencial (`2, 4, 8, 16, 30 s`), umbral de estabilidad de 30 s con reloj monotónico, disparo único por conexión ante `1008` o `ERROR`, cero consultas en caídas normales, aislamiento por sesión/familia, rescate del texto a medio escribir sin cruzar familias, avisos de expulsión y recuperación mediante Actualizar/Sincronizar. Las diferencias intencionadas (formularios de Android que siguen abiertos con su `FormOwner` frente a ventana reconstruida con espera a diálogos modales en escritorio) son coherentes con el diseño de cada cliente y están documentadas. Solo quedan desajustes menores de texto y estado (**H335**, **H336**).
4. **Si `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` dicen lo que hace el código:**
   - **`HANDOFF.md` y `CONTINUAR.md`:** fieles al código y a toda la evidencia (`848`/`361` con 1 omitida, `75` mutaciones, `33` comprobaciones de `Arnes61`/`Arnes71`, `650` generales con las dos repeticiones bajo carga, escaneo sin bloqueantes y límites de prueba).
   - **`docs/roadmap.md`:** la fila del 6.1 (línea 28) refleja bien el alcance real, pero la nota de la línea 77 sigue dejando `H205.1` pendiente para el 6.2 cuando este cambio ya lo corrige (**H338**).

### Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Nada.
- **Puede ir a una tarea posterior (sprint 6.2):** **H334** (Media), **H335** (Baja), **H336** (Baja), **H337** (Baja) y **H338** (Baja).

---

## Hallazgos

### H334 — Media (puede ir al 6.2)
- **Origen:** Introducido por este cambio (ronda 2: `KeepWritten`).
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:188-213`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:503-509`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:551`
- **Escenario concreto:** Ana está escribiendo un mensaje en el chat familiar o privado de `fam-a` y la expulsan (pasando a `fam-b` o quedándose sin familia). En la misma recomposición `chatOpen`/`conversationsOpen` pasa a `false`, `KeepWritten` abre un `AlertDialog` modal (en una ventana encima del `Scaffold`) cuyo texto solo dice *«Ya no estás en esa familia y no se ha enviado ni guardado…»* sin indicar a qué familia ha pasado ni si no le queda ninguna, y a la vez `LaunchedEffect(familyNotice, chatOpen || conversationsOpen)` dispara el `Snackbar` de `familyNotice` (*«Ya no estás en la familia que veías. Ahora ves \<nombre\>»* o *«Ya no estás en ninguna familia»*) **detrás** del diálogo modal. Si tarda más de 10 s (`SnackbarDuration.Long`) en leer o copiar el texto, el `Snackbar` caduca cubierto por el diálogo y llama a `familyNoticeShown(notice)`, de modo que al cerrar el diálogo no llega a ver el aviso de destino (al contrario que el aviso de actualización en `RecetasApp.kt:517`, que sí cede el sitio mientras hay otro aviso, o el escritorio, donde el mensaje permanece en `statusBar`).
- **Propuesta mínima:** Retrasar el `LaunchedEffect` de `familyNotice` mientras `KeepWritten` esté visible (subiendo `lost` o exponiendo un booleano `showingWritten`), para que el `Snackbar` se muestre al cerrar el diálogo del borrador.

### H335 — Baja (puede ir al 6.2)
- **Origen:** Introducido por este cambio (ronda 2).
- **Ubicación:**
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:413-428`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:433-461`
- **Escenario concreto:** Dos desajustes en el flujo de quedarse sin familia y volver en el escritorio:
  1. Si la persona es expulsada sin otra familia restante (`active == null`) mientras tiene texto a medias, `keepingWritten(this::closeChats)` muestra el título *«Ha cambiado tu familia»* y el texto *«Al cambiar de familia no se guarda… al cerrar este aviso se pierde»*, aunque no ha pasado a otra familia. Además, `written()` incluye `notesView.unsavedText()`, pero `closeChats()` no cierra `notesView`: al cerrar el aviso la nota sigue abierta en pantalla y, si más tarde la persona entra en una familia y pulsa «Sincronizar», `keepingWritten(() -> enterFamily(...))` vuelve a mostrar el mismo diálogo una segunda vez con la misma nota.
  2. Si la persona estaba ya sin familia (`withoutFamily == true`, con `scope.familyId()` aún en `f-1` y el menú en *«Sin familia»*) y más tarde entra en una familia **distinta** `f-2` al pulsar «Sincronizar», `MainWindow.java:414` comprueba `same || scope.familyId() == null` sin incluir `withoutFamily`, por lo que `statusBar` muestra *«Ya no estás en la familia que veías. Ahora ves Los López»* en vez de *«Familia activa: Los López»* (a diferencia de Android, `RecetasViewModel.kt:525`, que comprueba `currentFamilyId == null || back`).
- **Propuesta mínima:** En `MainWindow.java:414`, usar `same || withoutFamily || scope.familyId() == null`. En `keepingWritten`, redactar el texto para que valga con y sin familia restante (como en Android: *«Ya no estás en esa familia…»*) y, al entrar en `withoutFamily`, recoger solo lo que `closeChats()` vacía (o cerrar/limpiar la hoja de `NotesView` si se quiere rescatar la nota en ese instante).

### H336 — Baja (puede ir al 6.2)
- **Origen:** Expuesto por este cambio (cierre de chats al quedarse sin familia).
- **Ubicación:**
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ConversationsView.java:93-125,250-256`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:592-594`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatView.java:270-284`
- **Escenario concreto:** En el escritorio, una vez en `withoutFamily == true`, `ChatView` queda claramente cerrado sin hacer más peticiones, pero si la persona abre la pestaña «Privados» (o pulsa su botón de actualizar), `ConversationsView.refresh()` llama a `loadList()` contra el `familyId` expulsado, recibe `403` y muestra un error de carga (sin bucle ni WebSocket); además, `ConversationsView.shutdown()` no limpia `statusLabel`. En `ChatView.shutdown()`, los botones `sendBtn` y `attachBtn` quedan visualmente habilitados aunque al pulsarlos no hagan nada (`if (sending || closed) return;`).
- **Propuesta mínima:** Guardar un flag `closed` en `ConversationsView` (activado en `shutdown()`) para no llamar a `loadList()` y mostrar un mensaje acorde al abrir «Privados» sin familia, y deshabilitar `sendBtn` y `attachBtn` en `ChatView.shutdown()`.

### H337 — Baja (puede ir al 6.2)
- **Origen:** Introducido por mantener `sessionStore.familyId` al activar `_noFamily` sin invalidar `createOrGetConversation`.
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:548-556,1707-1719`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:800-807`
- **Escenario concreto:** Ana pulsa «Enviar mensaje» sobre un miembro en Perfil (`fam-a`, su única familia) justo en el instante previo a ser expulsada. El servidor responde `200` a `createOrGetConversation` antes de la expulsión, pero el corte `1008` y la respuesta vacía de `families()` llegan al cliente antes que la respuesta de la conversación. `leaveFamily()` pone `_noFamily.value = true` sin cambiar `sessionStore.familyId` ni incrementar `chatVisit`; al llegar la respuesta, `createOrGetConversation` supera `isActive(familyId)`, `account() == account` y `visit == chatVisit`, y abre `ConversationsScreen` en blanco (sin socket, porque `openPrivateChat()` sí comprueba `_noFamily.value`), tapando además `familyNotice` hasta que Ana vuelva atrás.
- **Propuesta mínima:** Incrementar `chatVisit++` en `leaveFamily()` y comprobar `!_noFamily.value` antes de entregar el resultado en `createOrGetConversation`.

### H338 — Baja (puede ir al 6.2)
- **Origen:** Omisión en este cambio (`docs/roadmap.md` se actualizó en la línea 28, no en la 77).
- **Ubicación:** `docs/roadmap.md:77-78`
- **Escenario concreto:** La nota de la línea 77 sigue listando `H205.1` (*«si la persona se queda sin familia con un chat abierto, el chat no se cierra»*) como pendiente para el sprint 6.2, cuando en `7c797fc` ya se cerró (`RecetasApp.kt:464-467`, `FamilyChangeScreenTest.kt:352-371`).
- **Propuesta mínima:** Retirar `H205.1` de la lista de pendientes del 6.2 en `docs/roadmap.md:77-78` (o anotar que se cerró en el 6.1).

---

## Validación ejecutada y no ejecutada

**Validación ejecutada en esta revisión (solo lectura sobre `7c797fc0fb0ad089745c1199f9030bab33286b6c`, evidencia `207a0e22...`):**
- Lectura completa de `diff-correccion.patch`, `diff-tarea.patch`, los informes de la ronda 1 (`ronda1-codex.md`, `ronda1-antigravity.md`), `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/` (`android.mjs`, `escritorio.mjs`, `resultados.txt`, `Arnes61.java`, `Arnes71.java`, `recorridos.txt`) y las fuentes completas afectadas y de contexto en `fuentes/`.
- Cotejo del listado de las 24 rutas de `diff-tarea.patch` con `owned_paths` de `evidencia.json` (coincidencia exacta 1 a 1) y del commit `7c797fc0fb0ad089745c1199f9030bab33286b6c`.
- Recuento independiente de `tests.txt`, `mutaciones/` y `recorridos.txt`:
  - **Android** (`gradle testDebugUnitTest --rerun-tasks`, 457 588 ms): **848 pruebas, 0 omitidas, 0 fallos o errores** (incluye `ChatSocketReconnectTest` 9, `FamilyChangeScreenTest` 37 y `FamilyInViewTest` 52).
  - **Escritorio** (`mvn -B -f desktop/pom.xml test`, 25 991 ms): **361 pruebas, 1 omitida** (`TokenVaultTest`), **0 fallos o errores** (incluye `ReconnectDelayTest` 4 y `ChatRejectedTest` 8).
  - **Mutaciones:** **75/75** detectadas (**39/39** Android y **36/36** escritorio; 4 cazadas tras añadir la prueba que faltaba).
  - **Recorridos JavaFX con ventana real y servidor simulado:** **33/33** `BIEN` de expulsión y vuelta (`Arnes61` 11 + `Arnes71` 22); **650** comprobaciones generales (648 a la primera bajo carga de 14 recorridos simultáneos; `cuenta7` 19/19 y `cuenta10` 18/18 tres veces seguidas a solas).
  - **Escaneo de seguridad (`scan.txt`):** Semgrep 0 hallazgos; TruffleHog 3 hallazgos no verificados en URIs de ejemplo (`example.test`), 0 bloqueantes.
- Revisión manual de diseño, paridad, aislamiento entre familias y sesiones, ciclo de vida de borradores y coherencia documental (`HANDOFF.md`, `CONTINUAR.md`, `docs/roadmap.md`).

**Validación no ejecutada ni comprobada:**
- No se han ejecutado comandos, compilaciones, pruebas, mutaciones, escáneres, comprobación independiente del SHA-256 ni `--authorship`/`--gate` (sesión en solo lectura sin ejecución de comandos).
- No se han inspeccionado archivos fuera de `fuentes/` (por ejemplo `ProfileScreen.kt`, `ConversationsScreen.kt` o `AppContext.java`).
- Sin probar con una expulsión en el servidor real, en teléfono real, en Android 15 o posterior, con TalkBack, en compilación de publicación (`release`) ni en instalador de escritorio.

**Revisión pendiente:** Codex (ronda 2 de `fix-2027-01-01-chat-sin-bucle`, salvo que ya conste favorable). Con ambas revisiones favorables y la CI en verde, la tarea puede pasar a `APROBADA`.
