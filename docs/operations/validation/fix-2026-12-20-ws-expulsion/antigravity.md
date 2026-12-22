Commit: e79512ff495d81ecbaa20cc0e659a623ff239231
Evidencia-SHA256: a88ed779cc95b30a708b061f86c9faaa13cc637877b3e7df8e08fb0eccc2a7e8
Veredicto: APROBADA

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: High (nivel interno del host: 0.50; encargo: high) | Nivel: H]**

## Estado de los hallazgos de la ronda 1

1. **[Ronda 1 · Alta — Retirado en el argumento AB-BA con `closeLock` / Resuelto en el bloqueo y la reentrancia]** `backend/src/main/java/org/gipsybuho/recetasfamiliares/chat/ChatSessions.java:86-112,135-149`
   - **Contraste con el bytecode (`spring-decorator-javap.txt`):** Codex tiene razón respecto al interbloqueo AB-BA concreto con `ConcurrentWebSocketSessionDecorator.closeLock`. El bytecode confirma que:
     - `close(CloseStatus)` adquiere `closeLock` con `tryLock()` (offsets `0..9`, retorna sin bloquear si está ocupado) y fija `closeInProgress = true` (offsets `87..88`) **antes** de invocar `super.close(status)` (offsets `91..93`);
     - `checkSessionLimits()` también usa `closeLock.tryLock()` (offsets `7..16`) y `tryFlushMessageBuffer()` usa `flushLock.tryLock()` (offsets `0..9`);
     - `sendMessage()` comprueba `shouldNotSend()` (`limitExceeded || closeInProgress`) al inicio (offsets `0..7`), por lo que no bloquea sobre `closeLock` mientras otro hilo está dentro de `close()`.
     Por tanto, **se retira** el diagnóstico de interbloqueo AB-BA con `ConcurrentWebSocketSessionDecorator.closeLock`.
   - **Problema subyacente resuelto:** retener `synchronized (connection)` durante `super.handleMessage` (con consultas de BD vía `SyncTaskExecutor`) seguía bloqueando cualquier `afterConnectionClosed` externo mientras duraba la trama y permitía que un cierre reentrante en el mismo hilo ejecutara `afterConnectionClosed` a mitad de `handleMessage`. El rediseño con `inFlight` + `pendingClose` + `finishFrame()` elimina el monitor alrededor de `super.handleMessage` y `afterConnectionClosed`, evita bloquear el callback de cierre y difiere cualquier baja concurrente o reentrante hasta finalizar la última trama en curso.

2. **[Ronda 1 · Media — Resuelto]** `backend/src/main/java/org/gipsybuho/recetasfamiliares/chat/ChatSessions.java:52-79`
   - `onMemberRemoved` fija `c.closed = true` para todos los `targets` bajo `synchronized (this)`, ejecuta primero `disconnect(connection, CloseStatus.POLICY_VIOLATION)` de forma no bloqueante (limpieza inmediata de broker y presencia para todos los dispositivos) y despacha después `connection.close(CloseStatus.POLICY_VIOLATION)` en un hilo virtual independiente por conexión (`Thread.startVirtualThread`, Java 21). Un socket lento o que falle con `IOException` ya no retiene `@TransactionalEventListener(AFTER_COMMIT)`, la conexión JDBC de HikariCP ni el cierre de otros dispositivos.

3. **[Ronda 1 · Baja — Resuelto]** `backend/src/main/java/org/gipsybuho/recetasfamiliares/chat/WebSocketConfig.java:51-57`
   - Documentado en `configureClientInboundChannel` (líneas 53–55) que las consultas y errores STOMP comparten hilos Tomcat con REST bajo `SyncTaskExecutor` y que no existe tope propio de conexiones por usuario ni de frecuencia de `SUBSCRIBE`.

4. **[Ronda 1 · Baja — Resuelto]** `backend/src/main/java/org/gipsybuho/recetasfamiliares/chat/ChatSessions.java:35-50,118-121`
   - `preSend` limita `synchronized (this)` al caso `StompCommand.CONNECT` y comprueba además `connection.closed` (línea 43).
   - `afterConnectionEstablished` sale de inmediato si `!session.isOpen()` (líneas 119–121), evitando registrar sesiones ya cerradas.

## Verificación de los criterios de la ronda 2

- **Baja ejecutada exactamente una vez (criterio 2):** Correcto. Todas las transiciones de `sessions`, `closed`, `inFlight` y `pendingClose` ocurren bajo `synchronized (this)`. Solo el primer hilo que consigue `sessions.remove(connection.getId(), connection)` puede iniciar la baja (`ChatSessions.java:88`); si `inFlight == 0` invoca `afterConnectionClosed` una vez, y si `inFlight > 0` guarda `pendingClose` y solo el hilo que decrementa `inFlight` a `0` en `finishFrame` ejecuta `afterConnectionClosed` (`ChatSessions.java:104-111`). Al quedar `closed = true` y fuera de `sessions`, ninguna trama posterior puede incrementar `inFlight` (`ChatSessions.java:139`) ni ningún cierre duplicado o reentrante puede volver a disparar la baja. Las altas con `!session.isOpen()` no se registran ni notifican al delegado (`ChatSessions.java:119-121`).
- **Aislamiento de transportes lentos o fallidos (criterio 3):** Correcto. `disconnect` corre primero para todas las sesiones objetivo con `try/catch` individual (`ChatSessions.java:61-68`) y el cierre físico corre en hilos virtuales separados con su propio `try/catch` (`ChatSessions.java:70-78`). Ni presencia ni suscripciones quedan vivas si `close()` se bloquea o lanza `IOException`.
- **Ausencia de carreras nuevas y corte efectivo de entrega (criterio 4):** Correcto. Aunque `disconnect` difiera `afterConnectionClosed` hasta `finishFrame` cuando una trama `SUBSCRIBE` está en curso con una lectura obsoleta de pertenencia, `c.closed = true` (`volatile`, línea 59) ya es visible antes de salir del monitor de `onMemberRemoved`, por lo que `Connection.sendMessage` (`ChatSessions.java:175-180`) descarta de inmediato cualquier envío saliente hacia el expulsado durante la ventana hasta `finishFrame`, y `finishFrame` completa de forma síncrona (`SyncTaskExecutor`) la baja en el broker y en `PresenceRegistry` al terminar el `SUBSCRIBE`. La carrera `CONNECT` vs `onMemberRemoved` sigue totalmente ordenada por `synchronized (this)` y el `AFTER_COMMIT` garantiza que un `CONNECT` posterior vea la expulsión confirmada en `SUBSCRIBE`.
- **Las pruebas nuevas fallarían sin la corrección (criterio 5):** Verificado en las 4 pruebas añadidas en `MemberExpulsionTest.java`:
  - `closeCallbackDoesNotWaitForFrameAndCleanupRunsOnceAfterIt` (líneas 199–226): fallaría por timeout (`get(3, SECONDS)`) sobre `f2169c6d` al quedar `afterConnectionClosed` bloqueado en `synchronized (connection)` mientras el `SUBSCRIBE` espera `resume`.
  - `slowTransportDoesNotHoldCommitOrOtherDevices` (líneas 228–253): fallaría por timeout (`commit.get(3, SECONDS)`) sobre `f2169c6d` al ejecutar `phone.close()` de forma síncrona en `onMemberRemoved`.
  - `reentrantCloseDuringErrorIsDeferredUntilFrameReturns` (líneas 255–277): fallaría en `verify(delegate, never()).afterConnectionClosed(any(), any())` sobre `f2169c6d` porque `synchronized (connection)` es reentrante en el mismo hilo y ejecutaba `afterConnectionClosed` antes de retornar `handleMessage`.
  - `alreadyClosedSessionIsNotRegistered` (líneas 279–286): fallaría en `verify(delegate, never()).afterConnectionEstablished(any())` sobre `f2169c6d` porque un mock de `WebSocketSession` devuelve `isOpen() == false` y antes no se filtraba.

## Hallazgos nuevos

Ninguno.

## Validación ejecutada y no ejecutada

- **Ejecutada por mí (solo lectura):** Inspección del bytecode `spring-decorator-javap.txt` (`ConcurrentWebSocketSessionDecorator`), `diff-desde-ronda-1.patch`, `diff.patch`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json`, informe de ronda 1 (`docs/operations/validation/fix-2026-12-20-ws-expulsion/antigravity.md`) y lectura directa del código actual en `ChatSessions.java`, `WebSocketConfig.java`, `ChatStompAuthChannelInterceptor.java`, `FamilyService.java`, `PresenceDisconnectListener.java`, `PresenceRegistry.java`, `MemberExpulsionTest.java` y `backend/pom.xml`.
- **Ejecutada por Claude Code (no por mí, solo inspeccionada):** `mvn -B -f backend/pom.xml test` sobre `e79512ff495d81ecbaa20cc0e659a623ff239231` (`evidencia.json` y `tests.txt`: 236 pruebas, 0 fallos, 0 errores, 0 omitidas; más repetición parcial del 2026-12-22 con 49 pruebas en verde, incluidas las 10 de `MemberExpulsionTest`) y escaneo de seguridad (`scan.txt`: Semgrep 0 hallazgos; TruffleHog 3 falsos positivos conocidos no verificados en `example.test`).
- **No ejecutada:** Ninguna orden de terminal, compilación ni ejecución de pruebas por mi parte (restricción de solo lectura); tampoco prueba manual con Tomcat real ni con clientes Android/Desktop/iOS.
