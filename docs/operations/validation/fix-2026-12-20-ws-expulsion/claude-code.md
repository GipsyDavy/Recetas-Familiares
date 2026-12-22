Commit: b2643a1fb8e2ac82e00fde11a4dad3dc25bbb63c
Evidencia-SHA256: f42daec7b55ee0aa5a775f0c885896c6408666108cc9f5c28104b51e8acf8a1f
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high (ambos informados por el host) | Nivel: H]**

Ronda 2, en solo lectura sobre el código. La rama se rehízo sobre `main` (`e8a044f`) y cambian los commits, no el
código. Ámbito: el rango completo del arreglo, `1f184f5` a `b2643a1`, en aislamiento familiar, integración con los
clientes, concurrencia y calidad de las pruebas.

- **Equivalencia comprobada:** `git range-diff` marca como iguales los dos commits de producto (`f2169c6` = `1317aad`,
  `e79512f` = `b2643a1`). Entre `e79512f` y `b2643a1` no hay diferencias en `backend/`, `android/`, `desktop/`, `ios/`,
  `infra/`, `scripts/backend/` ni `.github/`. Lo que aporta `main` es gobernanza y documentación. Por eso el análisis
  de la ronda 1, hecho con `claude-opus-5-5` high, `/security-review` y `/VibeSec`, sigue siendo válido y se conserva.
- **Duda resuelta:** en la ronda 1 no confirmé ni descarté la espera circular con `closeLock`. Leído el bytecode de Spring
  WebSocket 6.2.19, `ConcurrentWebSocketSessionDecorator.close(CloseStatus)` usa `tryLock()` y sale sin esperar si está
  ocupado. Esa espera circular no puede darse.

## Resumen

- **Aislamiento familiar:** correcto. `removeMember` publica `MemberRemoved` después de la verificación de rol y del
  borrado lógico. `@TransactionalEventListener` (`AFTER_COMMIT`) no corta nada si la transacción se revierte. Tras el
  corte, una reconexión con el JWT de acceso aún vigente supera CONNECT, pero `ChatStompAuthChannelInterceptor`
  vuelve a consultar la pertenencia en cada SUBSCRIBE: familia, conversación privada (participante y miembro) y
  bandeja propia. Esa consulta ve ya el commit. No encontré ninguna ruta por la que un expulsado reciba datos de la
  familia después del commit.
- **Concurrencia:** el monitor de `ChatSessions` solo protege el mapa y el estado de cada conexión (`userId`,
  `inFlight`, `pendingClose`), nunca E/S ni callbacks. `closed` es `volatile` y corta `sendMessage` sin monitor. La
  baja se tramita una sola vez: `sessions.remove(id, connection)` la hace idempotente. Si hay una trama en curso, la
  completa `finishFrame` al llegar `inFlight` a 0. Con `SyncTaskExecutor` en el canal entrante, el broker simple
  procesa cada SUBSCRIBE en el mismo hilo antes de esa baja, así que un SUBSCRIBE autorizado antes del commit no
  sobrevive al DISCONNECT. El cierre físico, posiblemente lento, va en un hilo virtual por sesión y no retiene la
  respuesta HTTP ni la conexión JDBC. El segundo `afterConnectionClosed`, el del contenedor, no hace nada porque la
  sesión ya no está en el registro. Con esto quedan atendidos el hallazgo Alta y el Media de la ronda 1 de
  Antigravity. El diseño actual no retiene el monitor durante
  `super.handleMessage` ni durante los callbacks.
- **Pruebas:** `MemberExpulsionTest` usa el endpoint, el broker y `FamilyService` reales con un gestor de
  transacciones falso. Cubre: rollback, commit, varios dispositivos, fallo y lentitud del transporte, trama en curso,
  cierre reentrante, alta ya cerrada, lectura de pertenencia obsoleta y CONNECT que termina después del corte. No hay
  Tomcat real.

## Hallazgos

- **[Severidad: Baja · fuera de `owned_paths`]**
  `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/ChatSocket.kt:110-115,172,192-195` y
  `desktop/src/main/java/org/gipsybuho/recetasfamiliares/api/ChatSocket.java:209-213,257,278-281`. Bucle de
  reconexión tras la expulsión.
  1. El cliente recibe el cierre 1008 y reconecta con el JWT de acceso, que sigue vigente hasta 15 minutos
     (`JWT_ACCESS_TOKEN_TTL_MINUTES`).
  2. CONNECT tiene éxito y CONNECTED pone `reconnectAttempt = 0` antes de que se acepte ninguna suscripción.
  3. El SUBSCRIBE a la familia recibe ERROR y el cliente cierra la conexión.
  4. El cliente vuelve a reconectar a los 2 s.

  El ciclo se repite cada unos 2 s por dispositivo mientras el token sea válido: un CONNECT y una consulta de
  pertenencia en hilos de Tomcat cada vez. Después CONNECT falla y la espera crece hasta 30 s. No filtra datos y la
  carga es pequeña a escala familiar, pero el usuario ve «desconectado» de forma intermitente. El patrón ya existía
  para cualquier reconexión sin pertenencia; esta corrección lo hace ocurrir en cada expulsión.

  **Propuesta mínima, en otra tarea H, porque el socket del cliente es ruta H:** poner a cero el contador solo
  después del primer MESSAGE o de una suscripción sin ERROR. Además, al recibir el cierre 1008 o un ERROR por
  suscripción denegada, dejar de reintentar hasta que la sesión REST confirme la familia activa.
- **[Severidad: Baja · fuera de `owned_paths`]**
  `backend/src/main/java/org/gipsybuho/recetasfamiliares/auth/AuthService.java:209-224`. El borrado de cuenta da de
  baja las pertenencias sin publicar `MemberRemoved`. Los otros dispositivos abiertos de la cuenta borrada siguen
  recibiendo el chat de la familia hasta que se desconectan; las reconexiones fallan en cuanto caduca el JWT. El
  riesgo es menor que en la expulsión, porque es la propia persona quien borra su cuenta, pero contradice que el
  borrado invalide todas las sesiones activas. **Propuesta mínima, en otra tarea H de autenticación:** publicar el
  mismo evento después del commit del borrado de cuenta y añadir una prueba análoga a
  `closesOnlyTargetAfterCommitAndPublishesOfflineOnce`.
- **[Observación, sin cambio]** `FamilyService.java:33,260`. `MemberRemoved` solo lleva `userId`, así que la
  expulsión de una familia corta también los sockets que el usuario use en otras familias, que reconectan en unos
  2 s. Es coherente con `revokeAllForUser`, que ya revoca globalmente los refresh tokens. El registro es por nodo,
  como documenta la clase, y vale para el despliegue actual de un solo nodo.

## Clientes

- **Android y escritorio:** reconectan con espera exponencial (2 s a 30 s) sin tratar el código 1008. Tras el
  corte, no reciben MESSAGE de la familia porque el servidor deniega el SUBSCRIBE. El primer hallazgo describe el
  efecto secundario.
- **iOS:** `ios/` no contiene ningún cliente STOMP ni WebSocket. No aplica.

## Validación

- **Ejecutada en esta sesión (2026-12-22) sobre `b2643a1`:** suite completa del backend con la base de pruebas
  (`mvn -B -f backend/pom.xml test`, JDK 21 y Maven 3.9.11): 236 pruebas, 0 fallos, 0 errores y 0 omitidas. Antes, las 49 de
  chat, familia y presencia, también en verde. Escaneo en modo `sprint` con salida 0: Semgrep sin hallazgos y TruffleHog
  sin secretos verificados (3 URL de ejemplo `example.test`, falsos positivos conocidos).
- **No ejecutada:** una prueba con Tomcat real y la reconexión real de los clientes Android y escritorio.
