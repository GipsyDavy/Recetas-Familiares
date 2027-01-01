Commit: 76bd06b833b86f5ca5d51130757a34550fe2a880
Evidencia-SHA256: 6bd9905528fa3d9298fa697462370035375dc3f653e124e9aec0419a6be9e1f7
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Modelo efectivo declarado: Gemini Neon, esfuerzo `xhigh` (coincide con el recomendado `gemini-4-neon xhigh`; tabla de `docs/operations/modelos-multiagente.md` revisada el 2026-12-20, vigente). Revisión en solo lectura de la tarea `fix-2027-01-01-chat-expulsion-completa` (sprint 6.1, ronda 3 de 3) sobre el rango completo `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..76bd06b833b86f5ca5d51130757a34550fe2a880`, con foco en las correcciones de la ronda 2 (`24510ae9..76bd06b8`, R440 y R441) y sus efectos, bajo el criterio acordado el 2027-01-01.

---

## Dictamen de diseño y riesgo

**Qué impide aprobar:** Nada. No hay fallos bloqueantes, altos ni medios según el criterio acordado (seguridad o privacidad; datos de una persona o familia a la vista de otra; pérdida o corrupción de datos; función principal que no sirva, dé un resultado incorrecto o se cierre o bloquee).

**Qué puede ir a una tarea posterior (después de publicar):** Se mantiene únicamente la reserva de severidad Baja **H343** (introducida en la ronda 1 por la corrección de R436 en Android y ya apuntada en `HANDOFF.md` junto a **R442** y **R443** de Codex). No aparecen hallazgos nuevos desde H344.

### Evaluación de las correcciones de la ronda 2 (`24510ae9..76bd06b8`)

- **R440 (Cerrado — Android):**
  - `RecetasViewModel.kt:205` añade `val whoIsWriting: String get() = "${container.serverUrlStore.baseUrl} $myUserId"` (propiedad calculada en lectura, siempre fresca al recomponer tras iniciar sesión), y `RecetasApp.kt:545` la usa como propietario `me` del par `kept` guardado en `rememberSaveable`.
  - **Coherencia con la privacidad y lo que ve la persona:** `serverUrlStore.baseUrl` pasa siempre por `ServerUrlConfig.normalizeAndValidate` (URL HTTP/HTTPS normalizada sin espacios), por lo que el espacio separa de forma unívoca el servidor del identificador de usuario y evita colisiones entre servidores distintos. Cualquier cambio de servidor pasa por `RecetasViewModel.useServer()` (`RecetasViewModel.kt:431-450`), que limpia `SessionStore` y cierra `MainShell` antes de cambiar la dirección. Así, tras cierre de proceso y caducidad de sesión, si entra en otro servidor otra persona con el mismo `userId`, `kept.first == me` es falso y no ve ni el texto recuperado ni el aviso *«Tenías algo a medio escribir»*; si vuelve la misma persona al mismo servidor, su texto sigue visible para copiarlo.
  - **Cobertura:** `FamilyChangeScreenTest.kt:1021-1057` parametriza `restoreWithSomethingRecovered` con `server` y añade `loRecuperadoNoLoVeElMismoIdentificadorEnOtroServidor`. La mutación nueva `lo recuperado sale en otro servidor` (que vuelve a `myUserId`) cae en esa prueba, demostrando que el escenario anterior fallaba y ahora queda cerrado.
  - **Efectos colaterales:** Ninguno. Queda intacta únicamente la reserva menor de higiene en memoria **H343** (si entra otra cuenta o servidor tras cierre de proceso, el texto anterior nunca se muestra, pero permanece en el estado `kept` de `MainShell` hasta que se sobrescriba o se salga normalmente; también conviene exigir `myUserId != null` al abordarla tras publicar).

- **R441 (Cerrado — escritorio):**
  - `PendingEdits.java:46-50` sustituye `forgetChat(chatId)` por `emptying(chatId)`, que toma una instantánea independiente (`new HashSet<>(edits.keySet())`) filtrada por `chatId` al solicitar el vaciado y devuelve un `Runnable` que solo elimina esas claves (`edits.keySet().removeAll(before)`) al confirmarse la respuesta HTTP.
  - `ChatView.java:836,844` y `PrivateChatView.java:720,725` llaman a `emptying(...)` en el hilo de JavaFX al iniciar `doClear()` y ejecutan `emptied.run()` en `Platform.runLater(...)` solo cuando el vaciado tiene éxito (si el vaciado falla, no se olvida nada). En `PrivateChatView`, `emptied.run()` sigue ejecutándose antes de comprobar `if (!targetConversation.equals(conversationId))`, manteniendo el cierre de H341 aunque la persona haya cambiado de conversación privada mientras se vaciaba. En `ChatView`, si la vista se cerró (`closed`), `shutdown()` ya vació `pendingEdits` y la respuesta tardía se descarta.
  - **Coherencia con lo que ve la persona:** Si la respuesta de *«Borrar chat para mí»* se retrasa y entretanto la persona envía un mensaje nuevo y falla al editarlo (o su guardado sigue en curso cuando llega el `204`), ese mensaje no existía al pedir el vaciado: sigue visible tras recargar el historial y su edición pendiente se conserva en `PendingEdits`, se recupera al volver a editar, aparece si la expulsan y provoca la pregunta antes de salir. Lo que estaba pendiente antes del vaciado sí se olvida al confirmarse. En caso de dos vaciados solapados, cada instantánea cubre exactamente sus mensajes anteriores sin borrar los posteriores.
  - **Efectos colaterales:** Ninguno bloqueante. Un matiz menor y no bloqueante (sin pérdida de datos ni exposición): si un mensaje *anterior* al vaciado no tenía edición fallida al pedirlo, la persona intenta editarlo durante la ventana en vuelo del vaciado y esa edición falla antes del `204`, el texto quedaría retenido como pendiente aunque el mensaje se oculte de su vista (el mensaje sigue existiendo para el resto de la familia y la persona puede descartarlo al salir o cambiar de familia, comportamiento análogo al de R442 y que prioriza no perder lo escrito).
  - **Cobertura:** `PendingEditsTest.java:86-94` (`whatIsWrittenWhileAChatIsBeingEmptiedStays`), `Arnes75.java:71-84` (respuesta de vaciado retenida con `CountDownLatch` en chat familiar y privado, verificando conservación, recuperación en el editor y olvido con un vaciado posterior) y 6 mutaciones de escritorio (3 nuevas y 3 previas reejecutadas), todas detectadas (`6/6`).

### Coherencia documental (`HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md`)

- **`HANDOFF.md`:** Refleja con exactitud el código en `76bd06b`, el cierre de R440 y R441, las tres reservas aplazadas para después de publicar (R442, R443 y H343), los recuentos reales (`859` pruebas en Android, `369` con `1` omitida en escritorio, `650` recorridos generales y `121` específicos, `9` mutaciones de ronda 3 sobre `76bd06b` y el resto sobre `24510ae`, más la incidencia honesta de las cinco pruebas generales de tiempo en la primera pasada con carga) y lo pendiente de probar en entorno real.
- **`CONTINUAR.md`:** Describe con exactitud el comportamiento de Android y escritorio en el sprint 6.1 y actualiza las cifras a `859` pruebas / `56` mutaciones en Android y `369` pruebas (`1` omitida) / `102` mutaciones en escritorio, aclarando que falta probar con una expulsión en el servidor real.
- **`docs/roadmap.md`:** La fila del sprint `6.1` y la retirada de `H205.1` de la lista pendiente del `2.3c` corresponden al comportamiento implementado y al alcance sin servidor ni migraciones.

### Evaluación del rango completo (`1a029d18..76bd06b8`)

| Área | Dictamen |
|---|---|
| Espera progresiva `2, 4, 8, 16, 30 s` y reinicio tras 30 s estables | Favorable en Android y escritorio. |
| Aviso único por conexión ante `1008`/`ERROR`; cero consultas en caídas de red | Favorable en ambos clientes. |
| Aislamiento familiar, entre cuentas y entre servidores (incl. restauración tras cierre de proceso en Android) | Favorable (R436 y R440 cerrados; higiene en memoria H343 aplazable). |
| Arranque sin `userId`, fallo de `/users/me` e identificación en chats privados | Favorable (R432, R439 y H342 cerrados; refresco visual R443 aplazable). |
| Edición de mensajes (expulsión, error de red, un guardado a la vez, caducidad y vaciado tardío) | Favorable (R433, R437, R441, H339 y H341 cerrados; R442 aplazable). |
| Confirmación al cambiar de familia, cerrar sesión, cambiar de servidor o cerrar ventana (escritorio) | Favorable (R438 cerrado). |
| Cierre de chats sin familia, orden de avisos y vuelta sin reiniciar | Favorable (R434, R435 y H340 cerrados). |
| Alcance sin servidor ni migraciones, y coherencia documental | Favorable (`26/26` rutas de `diff-tarea.patch` coinciden exactamente con `owned_paths`). |

---

## Hallazgos

No se han encontrado hallazgos nuevos (`H344+`) en las correcciones de la ronda 3 ni nuevos problemas que impidan aprobar en el rango completo.

### Reservas heredadas aplazadas para después de publicar (no impiden aprobar)

- **H343 — Baja (introducida en la ronda 1 de esta tarea; ya registrada en `HANDOFF.md`):** en `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:545-548`, cuando entra otra persona o cambia el servidor tras cierre de proceso, `lost()` oculta correctamente el texto recuperado anterior, pero `kept` no se purga de memoria/estado restaurado hasta sobrescribirse o salir normalmente, y `whoIsWriting` interpola `myUserId` sin exigir explícitamente que sea no nulo (aunque `SessionStore.open()` exige `userId: String`). Se resuelve tras publicar con limpieza reactiva de `kept` cuando `kept.first != me` y comprobación `myUserId != null`.
- **R442 y R443 — Baja (registradas por Codex en ronda 2 y apuntadas en `HANDOFF.md`):** sin cambios en esta ronda; siguen siendo válidas como reservas post-publicación.

---

## Validación ejecutada y no ejecutada

**Validación ejecutada en esta revisión (solo lectura sobre `76bd06b833b86f5ca5d51130757a34550fe2a880`, evidencia `6bd99055...`):**
- Lectura completa de `encargo-antigravity.md`, `diff-correccion.patch`, `diff-tarea.patch`, `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/android.mjs`, `mutaciones/escritorio.mjs`, `mutaciones/resultados.txt`, `mutaciones/recorridos.txt`, `mutaciones/Arnes75.java` y las fuentes completas afectadas y de contexto en `fuentes/` (`RecetasApp.kt`, `RecetasViewModel.kt`, `SessionStore.kt`, `FamilyChangeScreenTest.kt`, `PendingEdits.java`, `PendingEditsTest.java`, `ChatView.java`, `PrivateChatView.java`, `MainWindow.java`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`).
- Cotejo 1 a 1 de las **26 rutas** de `diff-tarea.patch` con `owned_paths` en `evidencia.json` (coincidencia exacta, sin servidor ni migraciones), y comprobación de `base_commit` (`1a029d18...`), `commit` (`76bd06b8...`) y sucesión de `fix-2027-01-01-chat-sin-bucle`.
- Recuento independiente a partir de los ficheros aportados:
  - **Android** (`gradle testDebugUnitTest --rerun-tasks`, 323 045 ms): **58 clases, 859 pruebas, 0 omitidas, 0 fallos o errores** (`FamilyChangeScreenTest` pasa de 44 a 45).
  - **Escritorio** (`mvn -B -f desktop/pom.xml test`, 14 566 ms): **52 clases, 369 pruebas, 1 omitida** (`TokenVaultTest`), **0 fallos o errores** (`PendingEditsTest` pasa de 7 a 8).
  - **Mutaciones:** **9/9** detectadas en la ronda 3 sobre `76bd06b` (**3/3** de Android y **6/6** de escritorio relacionadas con R440 y R441); el resto de las **56** de Android y **102** de escritorio se ejecutaron y detectaron sobre `24510ae` en la ronda 2, sin quedar afectadas por `diff-correccion.patch`.
  - **Recorridos JavaFX con ventana real y servidor simulado:** **121/121** `BIEN` específicos (`Arnes61` 11 + `Arnes71` 28 + `Arnes72` 11 + `Arnes73` 20 + `Arnes74` 12 + `Arnes75` 39) y **650/650** `BIEN` en los 14 recorridos generales a solas (`0 mal, salida 0`; según `HANDOFF.md`, cinco generales de tiempos fallaron en una primera pasada bajo carga del equipo).
  - **Escaneo de seguridad (`scan.txt`):** Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 hallazgos no verificados en URIs de ejemplo (`example.test`), 0 bloqueantes.
- Revisión manual de diseño, aislamiento entre servidores/cuentas/familias, concurrencia de vaciado y ediciones pendientes en JavaFX, y coherencia documental.

**Validación no ejecutada ni comprobada:**
- No se han ejecutado comandos, compilaciones, suites de pruebas, mutaciones, arneses JavaFX, escáneres de seguridad, cálculo independiente del SHA-256 de `evidencia.json` ni `validate-review-ledger.mjs --authorship/--gate` (sesión estrictamente de solo lectura).
- No se ha ejecutado `owasp-compliance-checker` (no disponible en sesión de solo lectura; no se declara certificación OWASP).
- Sin probar con una expulsión en el servidor real, en teléfono físico, en Android 15 o posterior, con TalkBack, en compilación de publicación (`release`) ni en el instalador de escritorio.

**Revisiones pendientes:** Codex (ronda 3 de `fix-2027-01-01-chat-expulsion-completa`, si aún no consta favorable). Con ambas revisiones favorables y la CI en verde, la tarea puede pasar a `APROBADA`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
