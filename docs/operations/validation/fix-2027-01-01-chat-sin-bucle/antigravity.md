Commit: abe9fb149a5033894f17fd92ba6cd7d94cd0b1bc
Evidencia-SHA256: ce44f9325f9017c4fedc14363225fb7db7ae414d1fbc3659671981cc9cbcbfe4
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Modelo efectivo declarado: Gemini Neon, esfuerzo `xhigh` (coincide con el recomendado `gemini-4-neon xhigh`; tabla de `docs/operations/modelos-multiagente.md` revisada el 2026-12-20, vigente). Revisión en solo lectura sobre el rango completo `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..abe9fb149a5033894f17fd92ba6cd7d94cd0b1bc` (sprint 6.1, ronda 3 de 3) a partir de las entradas preparadas en `C:/tmp/w61a/.superpowers/revision-71r3/`.

---

## Dictamen de diseño y riesgo

**H334 a H338 quedan cerrados, y también los hallazgos técnicos de Codex (R425 a R431 y su observación sobre el código de salida de `Arnes71`/`Arnes72`) en lo que afecta al diseño, al aislamiento familiar y a la experiencia de usuario.** En el rango completo, el cambio elimina el bucle de reconexión cada 2 s tras una expulsión (cierre `1008` o rechazo `ERROR`), mantiene íntegro el aislamiento entre familias y cuentas (ningún texto recuperado ni petición tardía se mezcla con otra familia o sesión), garantiza salida sin reiniciar al volver a pertenecer a una familia y conserva paridad en todo lo esencial entre Android y escritorio.

No queda ningún hallazgo bloqueante ni de severidad Alta que impida aprobar la tarea. Las dos reservas nuevas (**H339** Media y **H340** Baja) son casos límite acotados sin fuga de datos ni bucle, y pueden pasar al sprint 6.2.

### Cierre de H334 a H338 (y cobertura de R425 a R431)

- **H334 (Cerrado):** `RecetasApp.kt:506-513,553` eleva `lost` a `MainShell` e incluye `lost.isNotEmpty()` en `covered`, de modo que `familyNotice` espera a que se cierre el diálogo de texto recuperado en vez de agotarse detrás. Probado con avance de 15 s en `FamilyChangeScreenTest.porQueSeHaCerradoSeDiceDespuesDeCerrarLoRecuperado` y por la mutación `el aviso sale debajo de lo recuperado`. Queda un matiz cosmético de un fotograma (**H340**).
- **H335 (Cerrado):** En el escritorio, `MainWindow.java:415` incluye `withoutFamily` al elegir el prefijo (`Familia activa: …` al volver a una familia distinta desde sin familia); `MainWindow.java:423` recoge solo `unsent()` al cerrar los chats sin familia restante para no duplicar la nota que sigue abierta; y `MainWindow.java:461-464` usa el título neutro *«Lo que escribías»* y un texto válido tanto con otra familia como sin ninguna. Verificado en `Arnes71` y en las mutaciones correspondientes.
- **H336 (Cerrado):** `ConversationsView.java:44-45,104-106,168-171,259-277` corta `refresh()` y `openWith()` cuando `expelled` es verdadero y fija `statusLabel` a *«Chats cerrados: ya no estás en esta familia»* en `shutdown()`. `ChatView.java:284,1044-1045` deshabilita `sendBtn` y `attachBtn` al cerrar (`isSending || closed`). Verificado en `Arnes71`, `Arnes72` y mutaciones.
- **H337 (Cerrado):** `RecetasViewModel.kt:555` incrementa `chatVisit++` en `leaveFamily()`, invalidando cualquier `createOrGetConversation` en vuelo si la persona se queda sin familia. Verificado en `FamilyInViewTest` y por la mutación `la conversación a medias se abre`.
- **H338 (Cerrado):** `docs/roadmap.md:91` ya no incluye `H205.1` entre lo pendiente del 6.2.
- **R425 a R431 (Cerrados en su alcance):**
  - `ChatView.expelled` (`ChatView.java:96,232,239,264,340,355,402`), `ConversationsView.disconnect()` (`ConversationsView.java:259-264`) y `PrivateChatView.expelled` (`PrivateChatView.java:99,267-269,312`) impiden reabrir el socket tras `/users/me` o `onShown()` y detienen los reintentos de historial de ambos chats con un diálogo abierto (R425, R429; verificado 21 s en `Arnes72`).
  - `RecetasViewModel.chatsClosed` (`RecetasViewModel.kt:548-555`, `RecetasApp.kt:464-467,553`) cierra el chat y rescata el texto aunque se salga y vuelva a la misma familia sin recomposición intermedia (R426; probado en `FamilyChangeScreenTest` con chat familiar y privado).
  - `RecetasViewModel.switchActiveFamily()` (`RecetasViewModel.kt:587`) avanza `familiesShown = ++familiesAsked` para descartar consultas anteriores; en escritorio, `showMain()` sustituye `sideMenu` y descarta las del anterior (R427).
  - `ChatSheet.kt:185,192,306-310,540-579` y `SharedComposables.kt:299` recuperan también el texto cambiado sin guardar en `EditDialog`, distinguiéndolo del mensaje nuevo si coexisten (R428). En el escritorio queda un resquicio al pulsar *Guardar* en `EditDialog` con expulsión previa (**H339**).
  - Ambos avisos de texto recuperado (`RecetasApp.kt:201`, `MainWindow.java:463-464`) advierten de que, si se había pulsado Enviar o Guardar, puede que haya llegado (R430).
  - El escritorio etiqueta cada bloque (*«Nota»*, *«Chat familiar»*, *«Privado · \<nombre\>»*) en orden estable con `LinkedHashMap` (R431; `MainWindow.java:434-449`, `PrivateChatView.java:102,272-286`).

### Respuesta a las preguntas del ámbito

1. **Qué ve y entiende la persona expulsada (con otra familia o sin ninguna, con texto a medio escribir o mensaje a medio cambiar):**
   - **Con otra familia:** ambas aplicaciones cortan de inmediato el transporte de la familia expulsada, pasan a la familia restante y muestran *«Ya no estás en la familia que veías. Ahora ves \<nombre\>»*. En Android, cualquier mensaje a medio escribir o mensaje a medio cambiar en el chat cerrado aparece en *«Tenías algo a medio escribir»* (con rótulos *«Mensaje nuevo»* y *«Mensaje que cambiabas»* si hay ambos), advirtiendo de que lo enviado/guardado puede haber llegado, y al cerrar ese diálogo sale el aviso del cambio de familia; los formularios de notas/recetas/despensa siguen abiertos con su `FormOwner` original. En el escritorio, si hay un diálogo modal abierto, los chats dejan de conectar y de pedir historiales de inmediato y el cambio de ventana espera a que se cierre; al rehacerla, se muestran juntos e identificados la nota sin guardar, el chat familiar y los borradores privados en orden estable, salvo el caso acotado de pulsar *Guardar* en el diálogo de editar mensaje tras expulsión (**H339**).
   - **Sin ninguna familia:** ambas cierran los chats, detienen las reconexiones y muestran *«Ya no estás en ninguna familia»* (también si la expulsión ocurrió con la aplicación cerrada, y sin avisar a quien nunca tuvo familia). En Android los chats no se pueden reabrir y al pulsarlos repite el aviso; en el escritorio el menú muestra *«Sin familia»*, desaparecen los avisos `unseen`, el chat familiar queda cerrado con todos sus controles deshabilitados (*«Chat cerrado: ya no estás en esta familia»*), *«Privados»* no hace peticiones y muestra *«Chats cerrados: ya no estás en esta familia»*, y la nota abierta permanece abierta sin mostrarse duplicada en el diálogo de recuperación.
2. **Si siempre tiene salida:**
   - **Sí.** Al volver a pertenecer a la misma familia o a otra, «Actualizar» en Android y «Sincronizar» en el escritorio consultan las familias y reactivan la cuenta sin reiniciar (con el rol actualizado y las conexiones abiertas de nuevo). En el escritorio también lo detecta si falla una sincronización normal; en Android, si estuvo sin red al arrancar, el socket de avisos consulta las familias al reconectar (≤ 30 s). Las respuestas tardías de consultas anteriores no deshacen la recuperación ni una elección manual posterior.
3. **Si Android y escritorio se comportan igual donde deben:**
   - **Sí en todo lo sustancial:** espera progresiva `2, 4, 8, 16, 30 s` con reloj monotónico y reinicio solo tras 30 s conectado, aviso único por conexión ante `1008` o `ERROR`, cero consultas en caídas de red normales, aislamiento estricto de sesión y familia, recuperación sin cruce de familias de lo escrito con texto honesto sobre envíos en vuelo, avisos coherentes al salir y al volver a una familia, y salida garantizada mediante Actualizar/Sincronizar. Las diferencias arquitectónicas (formularios de Android con `FormOwner` frente a reconstrucción de ventana con `afterDialog` en escritorio) son coherentes; solo queda la asimetría menor de edición de mensaje en diálogo del escritorio (**H339**).
4. **Si `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` dicen lo que hace el código:**
   - **Sí.** `HANDOFF.md` y `CONTINUAR.md` describen con fidelidad el comportamiento real, las cifras de pruebas (`855` Android y `361` con `1` omitida en escritorio), las `99` mutaciones (`49` y `50`), los recorridos reales (`650` generales + `50` de expulsión y vuelta), el escaneo sin bloqueantes y lo no probado. `docs/roadmap.md` refleja el alcance del 6.1 en la línea 28 y ya retira `H205.1` de la línea 91.

### Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Nada.
- **Puede ir a una tarea posterior (sprint 6.2):** **H339** (Media) y **H340** (Baja).

---

## Hallazgos

### H339 — Media (puede ir al 6.2)
- **Origen:** Combinación de comportamiento anterior (`showEditDialog` cierra el diálogo modal antes de la llamada REST y `PrivateChatView` no protege `onStatus` con `!closed`) con la separación entre `disconnect()` (`expelled`) y `shutdown()` (`closed`) y el rescate de textos añadidos por este cambio.
- **Ubicación:**
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatView.java:716-742`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/PrivateChatView.java:111,560-586`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ConversationsView.java:272,280-282`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:406-413,479-490`
- **Escenario concreto:** Ana abre *«Editar mensaje»* en el chat familiar o en una conversación privada de `f-1` en el escritorio y modifica el texto. Mientras el diálogo modal está abierto, la expulsan de `f-1` (con `f-2` disponible o sin familia). `MainWindow.showFamilies()` marca `expelled = true`, llama a `chatView.disconnect()` y `conversationsView.disconnect()` y aplaza el cambio en `afterDialog()`, sin actualizar aún `statusBar`, por lo que Ana no sabe que ha salido de la familia. Al pulsar *«Guardar»*, el diálogo se cierra y `showAndWait()` devuelve el texto **antes** de que corra el `Platform.runLater` de `afterDialog()`. Como `closed` sigue siendo `false` (y `conversationId != null` en `PrivateChatView`), `editMessage()` envía un `PUT` contra `f-1` que fallará con `403`; en el turno siguiente `showFamilies()` cierra o rehace los chats sin incluir ese texto en `written()`/`unsent()`. El texto editado se pierde sin mostrarse en *«Lo que escribías»* (asimetría con Android, donde R428 sí lo rescata). Además, si Ana se quedó sin familia y el fallo ocurre en `PrivateChatView` (lo mismo ante cualquier `sendMessage`/`deleteMessage`/`doClear`/`exportChat` en vuelo al ejecutarse `shutdown()`), `PrivateChatView` carece de la comprobación `!closed` que sí tiene `ChatView.java:121`, por lo que `onStatus` sobrescribe `ConversationsView.statusLabel` (*«Chats cerrados: ya no estás en esta familia»*) con el mensaje de error. No hay fuga entre familias porque `scope` sigue apuntando a `f-1` y el servidor rechaza la petición.
- **Propuesta mínima:** En `ChatView.editMessage()` y `PrivateChatView.editMessage()`, comprobar `expelled`: si ya es verdadero, no lanzar la petición y conservar temporalmente el texto editado para incluirlo en `unsentText()`/`unsentTexts()` (con rótulo *«Mensaje que cambiabas»*) cuando `keepingWritten()` corra justo después. En `PrivateChatView`, envolver `onStatus` comprobando `!closed` igual que `ChatView.java:121`.

### H340 — Baja (puede ir al 6.2)
- **Origen:** Introducido por este cambio (ronda 3: orden de efectos en `MainShell` y `KeepWritten`).
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:189-194,505-513,553`
- **Escenario concreto:** Ana tiene un borrador o un mensaje en edición en un chat de Android cuando la expulsan. En la recomposición que cierra el chat, `chatOpen` y `conversationsOpen` pasan a `false`, pero `lost` sigue vacío hasta que se ejecuta `LaunchedEffect(family)` dentro de `KeepWritten` (línea 193). Durante esa composición `covered` (línea 507) vale `false`, por lo que `LaunchedEffect(familyNotice, covered)` (línea 508) inicia `snackbarHostState.showSnackbar(notice, Long)` en el mismo pase de efectos en que `KeepWritten` asigna `lost`, y el `Snackbar` se cancela en el fotograma siguiente al pasar `covered` a `true`. El aviso no se pierde (porque `familyNoticeShown(notice)` no llega a ejecutarse y vuelve a mostrarse al pulsar *«Cerrar»*, como demuestra la prueba), pero puede producir un destello de un fotograma detrás del diálogo o un anuncio repetido en TalkBack (no probado).
- **Propuesta mínima:** Calcular `written` (o el estado `lost`) antes de evaluar `covered` en `MainShell` (incluyendo `|| written.isNotEmpty()` en `covered`), de modo que `showSnackbar` no se inicie hasta que el diálogo de texto recuperado se haya cerrado.

---

## Validación ejecutada y no ejecutada

**Validación ejecutada en esta revisión (solo lectura sobre `abe9fb149a5033894f17fd92ba6cd7d94cd0b1bc`, evidencia `ce44f932...`):**
- Lectura completa de `diff-correccion.patch`, `diff-tarea.patch`, los informes de la ronda 2 (`ronda2-codex.md`, `ronda2-antigravity.md`), `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/` (`android.mjs`, `escritorio.mjs`, `resultados.txt`, `Arnes61.java`, `Arnes71.java`, `Arnes72.java`, `recorridos.txt`) y todas las fuentes completas afectadas y de contexto en `fuentes/`.
- Cotejo de las **24 rutas** de `diff-tarea.patch` con `owned_paths` de `evidencia.json` (coincidencia exacta 1 a 1) y con el commit `abe9fb149a5033894f17fd92ba6cd7d94cd0b1bc`.
- Recuento independiente de `tests.txt`, `mutaciones/` y `recorridos.txt`:
  - **Android** (`gradle testDebugUnitTest --rerun-tasks`, 305 436 ms): **58 clases, 855 pruebas, 0 omitidas, 0 fallos o errores** (incluye `ChatSocketReconnectTest` 9, `FamilyChangeScreenTest` 42 y `FamilyInViewTest` 54).
  - **Escritorio** (`mvn -B -f desktop/pom.xml test`, 14 706 ms): **51 clases, 361 pruebas, 1 omitida** (`TokenVaultTest`), **0 fallos o errores** (incluye `ReconnectDelayTest` 4 y `ChatRejectedTest` 8).
  - **Mutaciones:** **99/99** detectadas (**49/49** en `android.mjs` y **50/50** en `escritorio.mjs`; las 5 que escaparon en la primera pasada corresponden a 1 asignada a la clase de prueba equivocada y 4 comprobaciones redundantes, de las que se retiraron 3 y se repitió la validación con 4/4 y 5/5 cazadas).
  - **Recorridos JavaFX con ventana real y servidor simulado:** **50/50** `BIEN` de expulsión y vuelta (`Arnes61` 11 + `Arnes71` 28 + `Arnes72` 11; `Arnes71` y `Arnes72` salen con código `1` ante cualquier `MAL`) y **650/650** `BIEN` en los 14 recorridos generales en una misma ejecución limpia (`0 mal, salida 0`).
  - **Escaneo de seguridad (`scan.txt`):** Semgrep 0 hallazgos; TruffleHog 3 hallazgos no verificados en URIs de ejemplo (`example.test`), 0 bloqueantes.
- Revisión manual de diseño, aislamiento familiar y de sesión, ciclo de vida de borradores y coherencia de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md`.

**Validación no ejecutada ni comprobada:**
- No se han ejecutado comandos, compilaciones, suites de pruebas, mutaciones, arneses JavaFX, escáneres de seguridad, cálculo independiente del SHA-256 ni `--authorship`/`--gate` (sesión en solo lectura sin ejecución de comandos).
- No se ha ejecutado `owasp-compliance-checker` ni se han leído archivos fuera de `C:/tmp/w61a/.superpowers/revision-71r3/`.
- Sin probar con una expulsión en el servidor real, en teléfono real, en Android 15 o posterior, con TalkBack, en compilación de publicación (`release`) ni en el instalador de escritorio.

**Revisiones pendientes:** Codex (ronda 3 de `fix-2027-01-01-chat-sin-bucle`, salvo que ya conste favorable). Con ambas revisiones favorables y la CI en verde, la tarea puede pasar a `APROBADA`.
