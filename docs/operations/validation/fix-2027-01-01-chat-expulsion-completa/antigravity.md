Commit: 09cec2c3e3d94bec6988e901c9093cbc337d5708
Evidencia-SHA256: 4692c21480ee8ed52c1a63d6f05c0e3276138506e4dfc44a5e8f3e49e1da446f
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Modelo efectivo declarado: Gemini Neon, esfuerzo `xhigh` (coincide con el recomendado `gemini-4-neon xhigh`; tabla de `docs/operations/modelos-multiagente.md` revisada el 2026-12-20, vigente). Revisión en solo lectura de la tarea sucesora `fix-2027-01-01-chat-expulsion-completa` (sprint 6.1, ronda 1 de 3) sobre el rango completo `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..09cec2c3e3d94bec6988e901c9093cbc337d5708` a partir de las entradas preparadas en `C:/tmp/w61a/.superpowers/revision-72/`.

---

## Dictamen de diseño y riesgo

**H339 y H340 quedan cerrados, y también quedan cerrados todos los hallazgos de Codex de la ronda 3 anterior (R432, R433, R434 y R435).** Sobre el rango completo (`1a029d1..09cec2c`), Android y escritorio eliminan el bucle de reconexión cada 2 s tras una expulsión (`1008` o `ERROR`), mantienen intacto el aislamiento entre familias y cuentas, rescatan borradores y mensajes en edición sin pasarlos a otra familia y garantizan la recuperación sin reiniciar al volver a tener familia.

**Qué impide aprobar:** Nada. No hay hallazgos bloqueantes, altos ni medios.

**Qué puede ir a una tarea posterior (sprint 6.2):** **H341** (Baja, introducido por este cambio) y **H342** (Baja, anterior a este cambio y puesto de relieve por el flujo de recuperación de R432). Ninguno compromete el aislamiento familiar, provoca pérdida de datos ni reintroduce reconexiones en bucle.

### Cierre de H339, H340 y R432 a R435

- **H339 y R433 (Cerrados):** En el escritorio, `ChatView.java:112,270-277,303,658,678-714` y `PrivateChatView.java:107-109,117-121,271,280-291,531,552-589` guardan lo editado en `unsavedEdits` en el `resultConverter` (antes de cerrarse el diálogo) hasta que el servidor confirma ese mismo texto (`remove(id, body)` / `computeIfPresent`), evitando enviar `PUT` si `expelled` ya es cierto. Si la expulsión ocurre con el diálogo abierto o con la petición en vuelo, *«Lo que escribías»* incluye el texto con el rótulo `Chat familiar · mensaje que cambiabas` o `Privado · <nombre> · mensaje que cambiabas` (conservando el destinatario aunque se haya cambiado de conversación). Si el guardado falla por otra causa, el texto permanece en `unsavedEdits`, la barra de estado indica cómo recuperarlo (*«Si lo vuelves a editar, sigue ahí lo que cambiaste.»*) y *Cancelar* lo descarta. `PrivateChatView.onStatus` comprueba ahora `!closed` (igual que `ChatView.java:121`), de modo que un fallo tardío ya no sobrescribe *«Chats cerrados: ya no estás en esta familia»*. Verificado en `Arnes73` (20/20 `BIEN`) y 15 mutaciones nuevas.
- **H340 (Cerrado):** En Android, `RecetasApp.kt:544-555` sitúa el `LaunchedEffect(familyNotice, covered())` detrás de `KeepWritten` y convierte `covered()` en función local evaluada de nuevo dentro del efecto. Al componerse en orden, el `LaunchedEffect(family)` de `KeepWritten` corre primero en el mismo pase y asigna `lost` antes de que el efecto de `familyNotice` consulte `covered()`, impidiendo que el `Snackbar` llegue a invocarse ni un solo fotograma. Verificado fotograma a fotograma (30 fotogramas con `autoAdvance = false` + 15 s) en `FamilyChangeScreenTest.porQueSeHaCerradoSeDiceDespuesDeCerrarLoRecuperado` y por las dos mutaciones nuevas (`el motivo mira lo de antes` y `el motivo asoma antes que lo recuperado`).
- **R432 (Cerrado):** En `ChatView.java:110,113,144,239-261,390-423`, `startRealtime()` no abre el `ChatSocket` si `!knowsMyself()` (evitando suscribirse a `/topic/users/null/inbox`), reintenta cada 10 s con `connectRetry` mientras siga con sesión abierta y `!expelled`, y carga el historial entretanto. `ensureUserIdThen()` agrupa en `waitingWho` las consultas simultáneas de conexión y contador de no leídos para hacer una sola petición a `/users/me` y despertar a ambos al terminar. En Android `ChatRepository.kt:112` ya devolvía `null` sin `myUserId`. Verificado en `Arnes74` y sus mutaciones.
- **R434 (Cerrado):** `ChatView.shutdown()` (`ChatView.java:298-300`) reinicia `hasMoreOlder = false`, `nextBefore = null` y llama a `updateLoadOlderBtn()`; tanto `ChatView.loadOlder()` (`ChatView.java:485`) como `PrivateChatView.loadOlder()` (`PrivateChatView.java:376`) cortan si `expelled` es cierto. Verificado en `Arnes74` y 3 mutaciones.
- **R435 (Cerrado):** `RecetasViewModel.kt:521-530` elimina la escritura de `_familyInfo.value = active` posterior al `_userMessage.emit(...)` suspendible en la rama de cambio/recuperación (donde `enterFamily(active)` ya actualiza `_familyInfo` de forma síncrona en línea 566) y la mantiene solo en la rama `else` (sin suspensión). Verificado en `FamilyInViewTest.recuperar una familia no pisa la ficha de la que se elige mientras espera su aviso` y 2 mutaciones.
- **Observación sobre arneses:** `Arnes71` a `Arnes74` terminan con código `1` ante cualquier `MAL`; `Arnes61.java:47` sigue saliendo con `0`, por lo que se ha revisado su salida textual completa en `mutaciones/recorridos.txt` (11/11 `BIEN`).

### Respuesta a las preguntas del ámbito

1. **Qué ve y entiende la persona expulsada mientras cambia un mensaje, y la que pulsa Guardar y falla:**
   - **Expulsada mientras cambia un mensaje:**
     - En **Android**, el chat y el diálogo *«Editar mensaje»* se cierran al instante y aparece *«Tenías algo a medio escribir»* con lo modificado (distinguiendo *«Mensaje nuevo»* y *«Mensaje que cambiabas»* si coexisten) y el aviso honesto de que lo ya pulsado con Enviar o Guardar puede haber llegado; al cerrar ese diálogo sale el motivo del cierre, sin destello previo.
     - En el **escritorio**, con *«Editar mensaje»* abierto los chats dejan al instante de reconectar y de pedir historial/anteriores, mientras la transición espera a que cierre el diálogo (`afterDialog`). Si pulsa **Guardar**, no se lanza ningún `PUT`, se ejecuta la transición y aparece *«Lo que escribías / Tenías algo a medio escribir»* con el texto bajo `Chat familiar · mensaje que cambiabas` o `Privado · <nombre> · mensaje que cambiabas` (y lo mismo si ya había pulsado Guardar y la petición iba en camino). Si pulsa **Cancelar**, se descarta, coherente con su decisión.
   - **Pulsa Guardar y falla por otra causa (sin expulsión):**
     - En **Android**, `EditDialog` permanece abierto con el texto editado y muestra el aviso de error.
     - En el **escritorio**, el diálogo se cierra (comportamiento previo de `showAndWait`), pero el texto queda guardado en memoria y el mensaje de error lo explica de forma directa (*«… Si lo vuelves a editar, sigue ahí lo que cambiaste.»*). Al reabrir *Editar* aparece ese texto listo para reintentar o copiar, y *Cancelar* lo descarta. Queda únicamente el caso residual menor si después borra el mensaje, vacía el chat o lo edita desde otro dispositivo (**H341**).
2. **Sobre «la pregunta al cerrar o salir por un cambio que no se guardó» (corrección de premisa del encargo):**
   - **Esa pregunta no existe en el código de `09cec2c`.** En `MainWindow.java`, `written()` (línea 434) y `unsent()` (línea 443) son `private` y solo se invocan desde `showFamilies()` (líneas 417 y 423) ante un cambio involuntario o expulsión mediante `keepingWritten()`. Ni `show()` (líneas 119-165) registra `onCloseRequest` en la ventana, ni `doLogout()` (líneas 766-790), ni `switchActiveFamily()` (líneas 485-488), ni `leaveBeforeChangingTo()` (líneas 1277-1284) consultan `written()`/`unsent()` ni preguntan antes de cerrar o cambiar (en el escritorio solo `NotesView.leaveSheet()` pregunta al cambiar de nota dentro de la propia pantalla). Tampoco `HANDOFF.md` ni `CONTINUAR.md` afirman que exista dicha pregunta.
   - **Valoración de diseño:** no introducir esa pregunta en el 6.1 es coherente con el resto del escritorio (que tampoco pregunta al cerrar ventana, salir o cambiar de familia manualmente por borradores de chat ni notas sin guardar). Si en el futuro se añadiese una confirmación al cerrar o salir, incluir `unsavedEdits` solo resultaría razonable tras cerrar **H341**, para no interrumpir a la persona por una edición fallida de un mensaje ya borrado o actualizado desde otro dispositivo.
3. **Si Android y escritorio se comportan igual donde deben:**
   - **Sí en todo lo esencial:** espera progresiva `2, 4, 8, 16, 30 s` con reloj monotónico y reinicio solo tras 30 s estables; aviso único por conexión ante `1008` o `ERROR` y cero consultas en caídas de red normales; prohibición de conectar sin `userId`; aislamiento estricto por cuenta/familia y descarte de respuestas tardías; recuperación sin cruce de familias de borradores y mensajes en edición con rótulos claros y advertencia honesta sobre envíos en vuelo; bloqueo total de chats e historial al quedarse sin familia; y vuelta sin reiniciar mediante *Actualizar* / *Sincronizar*. Las diferencias restantes (formularios de Android con `FormOwner` y `EditDialog` no bloqueante frente a reconstrucción de ventana con `afterDialog` y recuperación al reabrir *Editar* en JavaFX) responden a la arquitectura propia de cada plataforma y son coherentes entre sí.
4. **Si `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` dicen lo que hace el código:**
   - **Sí.** Los tres documentos reflejan con fidelidad lo implementado en el rango completo, las cifras reales de pruebas (`856` Android y `361` con `1` omitida en escritorio), las `127` mutaciones (`53` + `74`, declarando con transparencia que las de Android corrieron sobre `0775cde` antes de tocar únicamente `ChatView.java` y documentación), los `650` recorridos generales y `82` específicos de expulsión/identidad/edición, el escaneo sin bloqueantes y lo que sigue sin probar. Ninguno de los tres reproduce la premisa errónea del encargo sobre la pregunta al cerrar o salir.

### Evaluación del rango completo (`1a029d1..09cec2c`)

| Área | Dictamen |
|---|---|
| Espera progresiva `2, 4, 8, 16, 30 s` y reinicio a los 30 s estables | Favorable en Android y escritorio. |
| Aviso único por conexión ante `1008`/`ERROR`; cero consultas en caídas normales | Favorable en ambos clientes. |
| Cierre concurrente y descarte de rechazos o respuestas tardías de familias | Favorable (incluido R435 y elección manual posterior). |
| Arranque sin `userId` y fallo transitorio de `/users/me` | Favorable en ambos clientes (R432 cerrado; matiz preexistente menor H342 en privados). |
| Expulsión con diálogo abierto y edición de mensajes (diálogo abierto, en vuelo o fallida) | Favorable en ambos clientes (R433 y H339 cerrados; matiz menor H341). |
| Cierre de chats, paginación y orden de avisos sin familia | Favorable (R434 y H340 cerrados). |
| Vuelta a la misma familia o a otra sin reiniciar | Favorable en ambos clientes, incluso sin recomposición intermedia (`chatsClosed`). |
| Aislamiento entre familias y cuentas | Sin fugas de datos, ni mezcla de borradores, ni apertura de sockets ajenos en el rango. |
| Coherencia documental (`HANDOFF.md`, `CONTINUAR.md`, `docs/roadmap.md`) | Favorable. |

---

## Hallazgos

### H341 — Baja (introducido por este cambio; puede ir al 6.2)
- **Ubicación:**
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatView.java:112,522-538,658,739-759,829-851`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/PrivateChatView.java:107,413-427,531,603-624,679-703`
- **Escenario concreto:** En el escritorio, Ana edita un mensaje (`"Sal"` → `"Sal gorda"`) en el chat familiar o en un privado y pulsa *Guardar*, pero el guardado falla (corte de red o ventana de 15 minutos agotada). El texto queda en `unsavedEdits`. Si después: (a) Ana **elimina** el mensaje (`deleteMessage`), (b) **borra el chat para sí** (`doClear`), o (c) lo **edita o elimina desde Android** (llegando la actualización por `onRealtimeMessage` o `loadInitialHistory`), `unsavedEdits` nunca elimina esa entrada. En consecuencia: en (a) y (b), si más tarde la expulsan durante la misma sesión, *«Lo que escribías»* muestra `… · mensaje que cambiabas` de un mensaje que ya no existe; y en (c), si lo editó desde Android a `"Sal marina"` y después abre *Editar* en el escritorio, el cuadro le precarga el intento fallido antiguo (`"Sal gorda"`) tapando la versión más reciente del servidor. No hay fuga entre familias ni bucle.
- **Propuesta mínima:** Borrar `message.id()` de `unsavedEdits` al confirmarse `deleteMessage()` y cuando `onRealtimeMessage()` (o el historial) reciba un mensaje eliminado o con versión más nueva del mismo id; y llamar a `unsavedEdits.clear()` en `doClear()` al confirmarse el borrado del historial.

### H342 — Baja (anterior a este cambio, visible en el flujo de R432; puede ir al 6.2)
- **Ubicación:**
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/PrivateChatView.java:122,937-939`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatView.java:412-417`
- **Escenario concreto:** En el escenario de R432 (sesión persistida en el escritorio que arranca con `userId` nulo o vacío y lo recupera 10 segundos después mediante `/users/me`), `ChatView.ensureUserIdThen()` guarda el identificador en `AppSession` y actualiza su propio campo `myUserId`, abriendo un único socket válido y recolocando sus burbujas. Sin embargo, `PrivateChatView` copia `this.myUserId = context.getSession().getUserId()` una sola vez en su constructor (cuando aún era nulo) y no vuelve a leerlo. Hasta que la persona cambie de familia o reinicie la aplicación, sus mensajes propios en conversaciones privadas aparecen alineados a la izquierda y sin el menú *Editar/Eliminar*. No afecta al socket ni a la seguridad ni a la expulsión.
- **Propuesta mínima:** En `PrivateChatView.isMine()` (o al abrir una conversación), leer `context.getSession().getUserId()` cuando `myUserId` siga nulo o vacío.

---

## Validación ejecutada y no ejecutada

**Validación ejecutada en esta revisión (solo lectura sobre `09cec2c3e3d94bec6988e901c9093cbc337d5708`, evidencia `4692c214...`):**
- Lectura completa de `diff-correccion.patch`, `diff-tarea.patch`, `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/` (`android.mjs`, `escritorio.mjs`, `resultados.txt`, `recorridos.txt`, `Arnes61.java` a `Arnes74.java`) y las fuentes completas afectadas y de contexto en `fuentes/` (incluidos `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md`).
- Cotejo 1 a 1 de las **24 rutas** de `diff-tarea.patch` con `owned_paths` de `evidencia.json` (coincidencia exacta, sin cambios de servidor ni migraciones) y comprobación de la base `1a029d18...`, la sucesión de `fix-2027-01-01-chat-sin-bucle` y el commit `09cec2c3...`.
- Recuento independiente de `tests.txt`, `mutaciones/` y `recorridos.txt`:
  - **Android** (`gradle testDebugUnitTest --rerun-tasks`, 314 109 ms): **58 clases, 856 pruebas, 0 omitidas, 0 fallos o errores** (`FamilyInViewTest` pasa de 54 a 55 pruebas).
  - **Escritorio** (`mvn -B -f desktop/pom.xml test`, 14 450 ms): **51 clases, 361 pruebas, 1 omitida** (`TokenVaultTest`), **0 fallos o errores**.
  - **Mutaciones:** **127/127** detectadas (**53/53** en `android.mjs`, ejecutadas sobre `0775cde` antes de cambios exclusivos de escritorio y documentación; **74/74** en `escritorio.mjs` sobre el código final).
  - **Recorridos JavaFX con ventana real y servidor simulado:** **82/82** `BIEN` de expulsión, vuelta, identidad y edición (`Arnes61` 11 + `Arnes71` 28 + `Arnes72` 11 + `Arnes73` 20 + `Arnes74` 12) y **650/650** `BIEN` en los 14 recorridos generales (`0 mal, salida 0`).
  - **Escaneo de seguridad (`scan.txt`):** Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 hallazgos no verificados en URIs de ejemplo (`example.test`), 0 bloqueantes.
- Revisión manual de diseño, aislamiento familiar/de sesión, concurrencia de efectos y callbacks, paridad Android/escritorio y contraste código-documentación.

**Validación no ejecutada ni comprobada:**
- No se han ejecutado comandos, compilaciones, pruebas, mutaciones, arneses, escáneres, cálculo independiente del SHA-256 de `evidencia.json` ni `--authorship`/`--gate` (sesión estrictamente de solo lectura dentro de `C:/tmp/w61a/.superpowers/revision-72/`).
- No se ha ejecutado `owasp-compliance-checker` (herramienta no ejecutada en esta sesión de solo lectura).
- Sin probar con una expulsión en el servidor real, en teléfono físico, en Android 15 o posterior, con TalkBack, en compilación de publicación (`release`) ni en el instalador de escritorio.

**Revisiones pendientes:** Codex (ronda 1 de `fix-2027-01-01-chat-expulsion-completa`, salvo que ya conste favorable). Con ambas revisiones favorables y la CI en verde, la tarea puede pasar a `APROBADA`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
