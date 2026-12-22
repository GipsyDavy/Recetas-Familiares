# Relevo operativo

**Tarea activa:** `fix-2026-12-20-ws-expulsion`

## Punto de corte 2026-12-20: empezar aquí

**Codex · H · gpt-6.3-astra high confirmado por el usuario, perfil efectivo no informado por el host.**
En `C:\Users\GipsyDavy\MAVEN\recetas-ws-expulsion`, rama `fix/ws-expulsion-miembro`, la corrección y este relevo
comparten commit (padre `3789110`). Usar ese commit para el piloto. Sin push, merge, rebase ni despliegue.
La rama ya divergía de `origin/main` (7 propios y 19 ajenos antes de corregir). La PR #37 sigue aparte en
`feat/lista-compra-manual`, sin cambios por Codex. Consultar `git show origin/main:docs/operations/modelos-multiagente.md`.

1. **A, corrección implementada.** El informe de ronda 1 en
   `docs/operations/validation/fix-2026-12-20-ws-expulsion/antigravity.md` y el JSON anterior solo cubren `f2169c6`.
   Con `javap -c -private` sobre Spring WebSocket 6.2.19, el método `close(CloseStatus)` de
   `ConcurrentWebSocketSessionDecorator` usa `closeLock.tryLock()`. No se confirmó la espera circular descrita.
   Sí se reprodujo la espera del callback durante una trama. En `ChatSessions.java` la baja se solicita una sola vez
   y la última trama la completa si queda trabajo en curso. Los callbacks se ejecutan sin monitor. Se corta el envío
   a todos antes de tramitar las bajas y se cierra cada transporte en un hilo virtual independiente. Se omiten altas
   ya cerradas y solo CONNECT sincroniza en preSend. `WebSocketConfig.java` documenta el coste del canal síncrono.
   No hay límite nuevo de sesiones ni garantía de cierre físico antes de responder.

   En `MemberExpulsionTest.java` fallaron primero los casos de espera del callback, transporte lento y alta cerrada.
   Se añadió además cierre reentrante. Se esperó CONNECTED antes de reconfigurar el mock tras observar un error
   asíncrono de Mockito. Dos ejecuciones finales sin ese error, cada una con 49 pruebas, 0 fallos, errores u omitidas
   (10 de expulsión), JDK 21 y Maven 3.9.11 local. Comando desde la raíz con Maven en PATH:

   ```powershell
   mvn -o -B -f backend/pom.xml '-Dtest=MemberExpulsionTest,ChatStompAuthChannelInterceptorTest,FamilyServiceTest,PresenceDisconnectListenerTest,PresenceRegistryTest,PresencePublisherTest' test
   ```

2. **Validación hecha por Claude Code (claude-opus-5-5) el 2026-12-20.** Sobre `e79512f`, con la base de pruebas:
   suite completa del backend, 236 pruebas, 0 fallos, errores u omitidas. Escaneo en modo `sprint` con salida 0:
   Semgrep sin hallazgos y TruffleHog sin secretos verificados (3 URL de ejemplo `example.test` no verificadas, falsos
   positivos). Sin prueba manual con Tomcat real ni clientes. Tarea `VALIDADA`, con el bloqueante abierto hasta la
   revisión independiente. Evidencia-SHA256: `a88ed779cc95b30a708b061f86c9faaa13cc637877b3e7df8e08fb0eccc2a7e8`.

   **2026-12-22: hecha la ronda 1 de Claude Code (punto 4), `APROBADA_CON_RESERVAS`, en `d81599b`.** Dos Bajas fuera
   de `owned_paths` para tareas H aparte: el bucle de reconexión de Android y escritorio tras el cierre 1008, y que el
   borrado de cuenta no publique `MemberRemoved`. Sigue `blockers_open: 1` hasta la ronda 2 de Antigravity.

   **Siguiente paso: la ronda 2 de Antigravity (punto 3).** No se ha lanzado: falta que el usuario autorice el envío y
   confirme que Antigravity tiene cuota. Sin cuota, no hay suplente elegible: la plaza pasa a
   `PENDIENTE_INTERVENCION_HUMANA` y decide el usuario (`AGENTS.md` §4).
   Hay que preparar como entradas el diff del rango, el log, las pruebas y el escaneo.

   **Encargo para Google Antigravity · H · gemini-4-neon high · ronda 2.** Solo lectura, sin editar archivos.
   Revisar todo el rango desde `e9bb55a` hasta `e79512f` (commit validado) según el ámbito del registro. Contrastar la
   hipótesis de bloqueo con Spring 6.2.19, la baja única tras la última trama, el cierre lento o fallido y la
   limpieza de presencia y suscripciones. Entregar informe según AGENTS §4 con commit, SHA-256, veredicto,
   severidad, archivo y línea, propuesta mínima y pruebas ejecutadas u omitidas. Sin secretos ni datos reales.

3. **A, ronda 2 de Antigravity** (`gemini-4-neon` high). Por CLI en modo `plan` y `--sandbox`. En un worktree, la CLI
   deniega la lectura salvo que `permissions.allow` incluya `read_file(<worktree>/**)` y `read_file(<entradas>/**)`.
   Nunca `--dangerously-skip-permissions`.
4. **Hecho el 2026-12-22.** **A, ronda 1 de Claude Code** (`claude-opus-5-5` high) sobre el código corregido, con `/VibeSec` y `/security-review`.
   Seguir el ámbito del registro y comprobar la reconexión de los tres clientes.
5. **B, proponer al usuario cómo integrar `main` y esperar su visto bueno.** Chocan `.agents/review-ledger.yaml` y
   `HANDOFF.md`. Un rebase cambia los SHA que cita el registro (`validated_commit`, `reviewed_commit`) y un merge con
   cambios propios lo rechaza el validador (`AGENTS.md` §5). La rama A choca con `main` solo en el registro: mismo
   problema.

**Después, en tareas aparte:** las reservas de Antigravity a la PR #37; los demás cortes de sesión que faltan; la
recuperación tras un 409.

## Contexto anterior (rel-2026-12-17-v142, ya en `main`)

Rama `rel/v1.4.2` desde `main` (`79235e9`, PR #33 fusionada). Empezar por [AGENTS.md §1](AGENTS.md).

- **Historial:** `gov-2026-12-17-merges` está en `main` (PR #32, `115f951`). La ayuda de Android ya no promete un icono
  que no existe (PR #33, `79235e9`), pero la familia tiene instalada la v1.4.1.
- **`rel-2026-12-17-v142`** sube Android a la 1.4.2 (`versionCode` 5) para llevarle ese arreglo. Desktop no cambia.
  `build.gradle.kts` es ruta H: dos revisiones independientes antes de integrar. Evidencia vigente sobre `a638147`
  (suite de Android en verde); `gradle :app:clean assembleDebug` OK en la rama (APK debug de 24,2 MB).
- **Revisiones:** Codex `APROBADA_CON_RESERVAS` (una Baja: anotar en este relevo `assembleDebug` y la recomendación
  de modelo, ya hecho) y Google Antigravity `APROBADA`, ambas en ronda 1 sobre `a638147`. Tarea `APROBADA`.
- **Siguiente acción:** integrar en `main` por PR con merge commit (autorizado). Después, el usuario firma
  (`gradle :app:clean :app:assembleRelease`) y publica la release en borrador. Modelo y esfuerzo recomendados para
  las maquetas de la fase creativa: Claude Opus 5.5 con esfuerzo máximo; revisiones: Codex `gpt-6.2-sol` high y Gemini 4
  Carbon high.
- **Fuera de la tarea:** firmar el APK y publicar la release son del usuario (`AGENTS.md` §8). Claude Code deja un
  build sin firmar, el comando de firma y la release en borrador.
- **Auditoría del proyecto:** `docs/auditoria-2026-12-17/` (PR #34). Siguiente paso tras esta tarea: maquetas de las
  direcciones de diseño para que el usuario elija.
- **Seguridad de la conexión:** el informe y las acciones pendientes del usuario están fuera de Git, en
  `.security-reports/`. Aplazadas por el usuario.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo. Hay un Maven 3.9.11
  en `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin\mvn.cmd`, que funciona con `-o`.