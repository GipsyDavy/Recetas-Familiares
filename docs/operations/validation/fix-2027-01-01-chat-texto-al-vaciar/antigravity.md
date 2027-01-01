Commit: b610033548b6964639c7794a8bccdd51c2ec3ccb
Evidencia-SHA256: 7dd5e896569c1e4577f0a4322a48a3c28923d2fe3e7ebd0ac18681e268fb6424
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Modelo efectivo declarado: Gemini Neon, esfuerzo `xhigh` (coincide con el recomendado `gemini-4-neon xhigh`; tabla de `docs/operations/modelos-multiagente.md` revisada el 2026-12-20, vigente). Revisión en solo lectura de la tarea sucesora `fix-2027-01-01-chat-texto-al-vaciar` (sprint 6.1, ronda 1 de 3) sobre el rango completo `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..b610033548b6964639c7794a8bccdd51c2ec3ccb`, distinguiendo el cambio nuevo (`76bd06b8..b6100335`, corrección de R444 y ampliación R445) del tramo ya revisado (`1a029d18..76bd06b8`), bajo el criterio acordado el 2027-01-01.

---

## Dictamen de diseño y riesgo

**Qué impide aprobar:** Nada. No hay fallos bloqueantes, altos ni medios según el criterio acordado (seguridad o privacidad; datos de una persona o familia a la vista de otra; pérdida o corrupción de datos; función principal que no sirva, dé un resultado incorrecto o se cierre o bloquee).

**Qué puede ir a una tarea posterior (después de publicar):** Únicamente las reservas de severidad Baja anteriores a este cambio, ya apuntadas en `HANDOFF.md`: **H343** (Android), **R442** y **R443** (escritorio). No se han encontrado hallazgos nuevos desde **H344**.

### 1. Evaluación de lo introducido en este cambio (`76bd06b8..b6100335`)

- **R444 (Cerrado — escritorio):**
  - `PendingEdits.java:20,43-64` sustituye la instantánea parcial por un conjunto `emptying` por identificador de chat: `emptying(chatId)` devuelve `false` si ese chat ya se está vaciando (evita peticiones duplicadas), `isEmptying(chatId)` indica si el vaciado sigue en curso, `emptied(chatId)` libera el estado y olvida las ediciones pendientes de ese chat al confirmarse, y `notEmptied(chatId)` libera el estado conservando intactas todas las ediciones pendientes si el vaciado falla.
  - `ChatView.java:656-659,835-864` y `PrivateChatView.java:530-533,719-748` bloquean la apertura de `showEditDialog` mientras `pendingEdits.isEmptying(...)` sea cierto para ese chat o conversación y muestran en la barra/etiqueta de estado el aviso *«Se está borrando el chat. Espera un momento para cambiar mensajes.»*.
  - **Coherencia con lo que ve la persona y el criterio acordado:**
    - **Cierre real de la ventana de pérdida (R444):** tanto `showEditDialog` (`Dialog.showAndWait()`) como `confirmClear` (`Alert.showAndWait()`) son modales (`APPLICATION_MODAL`), así que no pueden estar abiertos a la vez. Al pulsar *Aceptar* en `confirmClear()`, `doClear()` marca `emptying(...)` de forma síncrona en el hilo de JavaFX antes de lanzar el hilo virtual HTTP. Por tanto, ninguna edición nueva —ni sobre el mismo mensaje ni sobre uno recién llegado— puede abrirse ni guardarse mientras el vaciado está en vuelo, eliminando de raíz el escenario de pérdida de texto posterior a la confirmación sin complicar el estado ni retener textos huérfanos de mensajes ocultos.
    - **Un cambio ya en camino al pedir el vaciado:** corresponde a una edición iniciada antes de que la persona confirmara *«Borrar chat para mí»*. Si el vaciado prospera (antes o después de que esa edición falle), `emptied(chatId)` la descarta junto al resto del chat vaciado y `failed(messageId)` limpia `saving` sin resucitarla en `unsentTexts()`. Si el vaciado falla, `notEmptied(chatId)` conserva lo escrito y vuelve a permitir editarlo.
    - **Aislamiento y no bloqueo permanente:** `emptying` va indexado por `familyId` en el chat familiar y por `conversationId` en privados, de modo que vaciar una conversación privada no bloquea la edición en otras conversaciones. En `PrivateChatView.java:731,745`, tanto `emptied(targetConversation)` como `notEmptied(targetConversation)` se ejecutan siempre en `Platform.runLater` aunque la persona haya cambiado entretanto a otra conversación; en `ChatView.java:847-863`, `notEmptied` siempre libera en error y en éxito solo se omite si `closed` es cierto (vista ya destruida e inutilizada por `shutdown()`, con `log` vacío). Con los tiempos límite de `ApiClient`, la petición siempre termina en éxito o en excepción, por lo que el chat no puede quedar bloqueado de forma indefinida.
    - **Matices menores no bloqueantes (sin pérdida de datos ni bloqueo):** si una edición previa falla justo después de que el vaciado ya haya terminado con éxito, el aviso de estado puntual incluye el texto estándar *«Si lo vuelves a editar, sigue ahí lo que cambiaste.»* aunque el mensaje ya se haya ocultado al vaciar; y si la persona abre de nuevo el menú y confirma *«Borrar chat para mí…»* una segunda vez durante la espera, `emptying(...)` devuelve `false` y no duplica la petición. Ninguno de los dos casos rompe el criterio acordado ni justifica cambios.
  - **Cobertura de R444 y R445:** `PendingEditsTest.java:77-103` cubre separación por chat, idempotencia de `emptying`, recuperación tras `notEmptied` y limpieza tras `emptied`. `Arnes75.java:82-86,92-96` verifica en ventana real familiar y privada el bloqueo del mismo mensaje y de uno nuevo durante el vaciado, el aviso exacto, la edición permitida en otra conversación privada (`c-2`), el vaciado selectivo, la recuperación exacta del texto al reabrir el editor tras un vaciado fallido (cerrando también **R445**) y la reapertura tras vaciar. Las 12 mutaciones nuevas del vaciado (`11 ...` en `mutaciones/escritorio.mjs`) han sido detectadas (`12/12`).

### 2. Coherencia documental (`HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md`)

- **`HANDOFF.md`:** Concuerda con el código en `b610033` y con la evidencia aportada: identifica la tarea sucesora `fix-2027-01-01-chat-texto-al-vaciar` y su rama/base (`1a029d1`), explica exactamente el diseño adoptado para R444 y la ampliación de R445, conserva apuntadas para después de publicar las reservas **R442**, **R443** y **H343**, recoge con exactitud los recuentos (`859` pruebas Android, `369` con `1` omitida en escritorio, `132` comprobaciones específicas, `650` generales con el fallo puntual de tiempos en `cuenta10` y sus `5/5` pasadas en solitario, y `12` mutaciones nuevas del vaciado sobre este código) y declara con honestidad lo no probado.
- **`CONTINUAR.md`:** Describe con fidelidad el comportamiento de Android (`7649-7656`: `859` pruebas, `56` mutaciones) y de escritorio (`7658-7668`: `369` pruebas, `1` omitida, `108` mutaciones = `96` anteriores + `12` nuevas del vaciado que sustituyen a las `6` previas), sin promesas falsas y declarando que falta probar una expulsión contra el servidor real.
- **`docs/roadmap.md`:** La fila del sprint `6.1` (`roadmap.md:28`) y la retirada de `H205.1` de la nota del `2.3c` (`roadmap.md:91`) reflejan exactamente el alcance implementado (Android y escritorio, sin servidor ni migraciones).

### 3. Evaluación del rango completo (`1a029d18..b6100335`)

El tramo anterior (`1a029d18..76bd06b8`) no ha sufrido cambios fuera de las 5 rutas de `diff-correccion.patch` (`CONTINUAR.md`, `ChatView.java`, `PrivateChatView.java`, `PendingEdits.java`, `PendingEditsTest.java`), y todas las 26 rutas de `diff-tarea.patch` coinciden 1 a 1 con `owned_paths` en `evidencia.json`:

| Área (tramo anterior + corrección actual) | Dictamen |
|---|---|
| Espera progresiva `2, 4, 8, 16, 30 s` y reinicio tras 30 s estables (anterior) | Favorable en Android y escritorio. |
| Aviso único por conexión ante `1008`/`ERROR`; cero consultas en caídas de red (anterior) | Favorable en ambos clientes. |
| Aislamiento entre familias, cuentas y servidores, incl. cierre de proceso en Android (anterior) | Favorable (R436 y R440 cerrados; higiene en memoria H343 aplazable). |
| Arranque sin `userId`, fallo de `/users/me` e identificación en chats privados (anterior) | Favorable (R432, R439 y H342 cerrados; refresco visual R443 aplazable). |
| Edición de mensajes: expulsión, error, un guardado a la vez, caducidad y bloqueo durante el vaciado (anterior + **este cambio**) | Favorable (R433, R437, R441, **R444**, **R445**, H339 y H341 cerrados; R442 aplazable). |
| Confirmación al cambiar de familia, cerrar sesión, cambiar de servidor o cerrar ventana en escritorio (anterior) | Favorable (R438 cerrado). |
| Cierre de chats sin familia, orden de avisos y vuelta sin reiniciar (anterior) | Favorable (R434, R435 y H340 cerrados). |
| Alcance sin servidor ni migraciones y coherencia documental (anterior + **este cambio**) | Favorable (`26/26` rutas exactas). |

---

## Hallazgos

No se han encontrado hallazgos nuevos (`H344+`) en el cambio introducido (`76bd06b8..b6100335`) ni nuevos hallazgos que impidan aprobar en el rango completo.

### Reservas anteriores a este cambio (aplazadas para después de publicar; no impiden aprobar)

- **H343 — Baja (anterior a este cambio; introducida en ronda 1 de `fix-2027-01-01-chat-expulsion-completa`, ya apuntada en `HANDOFF.md`):** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:545-548`. Cuando entra otra cuenta o cambia el servidor tras cierre de proceso, `lost()` impide mostrar el texto recuperado anterior, pero el par `kept` permanece retenido en el estado de `MainShell` hasta sobrescribirse o salir normalmente, y `whoIsWriting` no exige explícitamente `myUserId != null`. Escenario: tras cierre de proceso con texto recuperado y cambio de cuenta/servidor, no hay exposición en pantalla pero el valor antiguo sigue en memoria de la composición. Propuesta mínima (post-publicación): purgar `kept` cuando `kept.first != me` y exigir `myUserId != null`.
- **R442 y R443 — Baja (anteriores a este cambio; registradas por Codex en ronda 2 de `fix-2027-01-01-chat-expulsion-completa` y apuntadas en `HANDOFF.md`):** sin cambios en esta tarea; siguen siendo válidas como reservas post-publicación.

---

## Validación ejecutada y no ejecutada

**Validación ejecutada en esta revisión (solo lectura sobre `b610033548b6964639c7794a8bccdd51c2ec3ccb`, evidencia `7dd5e896...`):**
- Lectura completa de `encargo-antigravity.md`, `diff-correccion.patch`, `diff-tarea.patch`, `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/android.mjs`, `mutaciones/escritorio.mjs`, `mutaciones/resultados.txt`, `mutaciones/recorridos.txt`, `mutaciones/Arnes75.java` y las fuentes completas afectadas y de contexto en `fuentes/` (`PendingEdits.java`, `PendingEditsTest.java`, `ChatView.java`, `PrivateChatView.java`, `ConversationsView.java`, `MainWindow.java`, `ChatLog.java`, `ChatSheet.kt`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`).
- Cotejo 1 a 1 de las **26 rutas** de `diff-tarea.patch` con `owned_paths` en `evidencia.json` (coincidencia exacta, sin servidor ni migraciones), más verificación de `commit` (`b6100335...`), `base_commit` (`1a029d18...`) y cadena `supersedes`.
- Recuento independiente a partir de los ficheros aportados:
  - **Android** (`gradle testDebugUnitTest --rerun-tasks`, 338 175 ms): **58 clases, 859 pruebas, 0 omitidas, 0 fallos o errores**.
  - **Escritorio** (`mvn -B -f desktop/pom.xml test`, 18 590 ms): **52 clases, 369 pruebas, 1 omitida** (`TokenVaultTest`), **0 fallos o errores** (`PendingEditsTest`: 8 pruebas).
  - **Mutaciones:** **12/12** del vaciado en escritorio (`11 ...`) ejecutadas y detectadas sobre este código (`b610033`); el resto del catálogo (**56** en Android y **96** restantes en escritorio, sumando **108** en escritorio) ejecutadas y detectadas en las rondas anteriores sobre código no modificado en este cambio. (Observación menor sobre el script no versionado `mutaciones/escritorio.mjs:78`: la mutación `11 privado bloquea los demás` sustituye por `isEmptying(conversationId) || true` y cae antes en `Arnes75`, pero la separación por conversación queda comprobada igualmente por `PendingEditsTest.java:93` y `Arnes75.java:94`.)
  - **Recorridos JavaFX con ventana real y servidor simulado:** **132/132** `BIEN` específicos (`Arnes61` 11 + `Arnes71` 28 + `Arnes72` 11 + `Arnes73` 20 + `Arnes74` 12 + `Arnes75` 50) y **650** comprobaciones generales (`649/650` en paralelo con 1 fallo de espera en `cuenta10` —`R309`— y **5/5** pasadas limpias `18/18` de `cuenta10` en solitario).
  - **Escaneo de seguridad (`scan.txt`):** Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 hallazgos no verificados en URIs de ejemplo (`example.test`), 0 bloqueantes.
- Análisis manual de diseño, concurrencia JavaFX/hilos virtuales en `doClear()` y `showEditDialog()`, modales, aislamiento por conversación, no bloqueo permanente y coherencia documental.

**Validación no ejecutada ni comprobada:**
- No se han ejecutado comandos, compilaciones, suites de pruebas, mutaciones, arneses JavaFX, escáneres de seguridad, cálculo independiente del SHA-256 de `evidencia.json` ni `validate-review-ledger.mjs --authorship/--gate` (sesión estrictamente de solo lectura).
- No se ha ejecutado `owasp-compliance-checker` (no disponible en sesión de solo lectura; no se declara certificación OWASP).
- Sin probar con una expulsión en el servidor real, en teléfono físico, en Android 15 o posterior, con TalkBack, en compilación de publicación (`release`) ni en el instalador de escritorio.

**Revisiones pendientes:** Codex, ronda 1 de `fix-2027-01-01-chat-texto-al-vaciar` (si aún no consta favorable). Con ambas revisiones favorables y la CI en verde, la tarea puede pasar a `APROBADA`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
