# Relevo operativo

**Tarea activa:** `fix-2026-12-22-subida-y-sesion`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama local `fix/compra-defectos-uso`, en el worktree `recetas-lista-compra`, desde `main` (`7fdcc5a`). Empezar por
[AGENTS.md §1](AGENTS.md).

- **De dónde viene:** la compra manual (PR #42) está en `main` y desplegada desde el 2026-12-22, con las migraciones V21 y V22.
  La prueba manual en emulador y escritorio no perdió datos, pero encontró seis defectos de uso. El usuario ordenó corregirlos
  antes de publicar la 1.5.0.
- **Cinco son de interfaz (nivel M)** y ya tienen commit: aviso «Deshacer» tapado por el teclado, cantidad no válida sin
  explicar, «atrás» que cerraba la aplicación, productos comprados ilegibles con tema oscuro y error técnico en inglés.
- **El sexto es esta tarea H:** lo guardado sin red (compra, recetas, despensa, favoritos y notas) esperaba al trabajo periódico
  de 30 minutos, y tras un 409 lo que no chocaba no se volvía a subir hasta la siguiente sincronización.
- **Diseño:** tras resolver un 409 se repite la subida una sola vez, si siguen la misma familia y sesión. Si queda algo pendiente
  se programa un trabajo único que Android lanza al haber red. Sin cambios en el servidor ni en el esquema de Room.
- **Tarea anterior, `fix-2026-12-22-subida-al-reconectar`:** agotó tres rondas y quedó SUSTITUIDA. En la última, Antigravity aprobó con reservas y
  Codex pidió cambios por R14. Informes de [Codex](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/codex.md) y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/antigravity.md).
- **Decisión del usuario (2026-12-22): corregir**, junto con los avisos menores. Hecho en `077f07a`, con cada fallo de código
  reproducido antes por una prueba en rojo:
  - **R14:** si se cerraba la sesión con una subida en vuelo y la misma persona volvía a entrar antes de la respuesta, lo que el
    vaciado de Room había quitado se tomaba por borrado, y la siguiente sincronización lo borraba del servidor. Un número, hoy
    `SessionStore.cacheGeneration`, se comprueba dentro de la transacción que aplica respuestas y descargas, antes de
    enviar y al mover el cursor.
  - **R15:** tras un 400, lo que sigue siendo válido se sube en la misma sincronización si la descarga cambió el lote.
  - **H9:** si cancelan el trabajo durante la subida, no se pide después la descarga. **R16 y H10:** pruebas y documentación.
- **No corregido, en la [hoja de ruta](docs/roadmap.md):** R6 en el sprint 2.2; R10 y H8 (la petición toma la sesión vigente) en el 6.2.
- **Ronda 1 sobre `077f07a`:** [Codex](docs/operations/validation/fix-2026-12-22-subida-y-sesion/codex.md) pidió cambios por R17 y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-y-sesion/antigravity.md) aprobó con reservas Bajas. R14, R15 y H10 cerrados.
- **Decisión del usuario (2026-12-22): corregir R17 y los avisos leves.** Hecho en `5a727b2`, con seis pruebas en rojo antes:
  - **R17 (bloqueante):** el número cambiaba también cuando la sesión caduca sola, que no vacía Room. Se descartaba un ACK válido, y lo
    que se había vuelto a editar durante la subida se perdía en el 409 siguiente. El número identifica ahora el contenido de Room: cambia
    antes de vaciarla y al entrar otra persona. Con la sesión caducada los ACK se aplican; el cursor no se mueve
    sin sesión. `SessionChangeSyncTest` lo prueba con Room y `SessionStore` reales, salvo el cifrado de las preferencias.
  - **R19 y H11:** tras un 400 solo se repite si la descarga terminó, sigue la misma familia y la petición es distinta.
    **H9:** cancelada la subida, tampoco se descarga si además falló.
- **Validado sobre `5a727b2`:** 279 pruebas de Android y 0 fallos; escaneo sin bloqueantes. En el emulador, contra la base de pruebas y con
  la respuesta retenida 28 s: al caducar la sesión se conservó la segunda edición, y al cerrarla y volver a entrar no se borró nada.
  R17 no se reprodujo en el emulador con la versión anterior, solo con la prueba automática.
- **Observado, dentro de R6 (sprint 2.2):** si la conexión se corta tras enviar, OkHttp repite el `POST` y el segundo recibe un 409.
- **Sin probar:** dispositivo real, compilación `release` y agotar los reintentos con el trabajo de producción (R16, por partes).
- **R18 (Media, anterior a la tarea):** las descargas directas de recetas y despensa pueden escribir en Room tras cerrar sesión. Sprint 6.2.
- **Ronda 2 sobre `5a727b2`:** [Codex](docs/operations/validation/fix-2026-12-22-subida-y-sesion/codex.md) pide cambios por R20 y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-y-sesion/antigravity.md) aprueba con reservas Bajas.
  R14, R15, H9, H11 y el caso normal de R17, cerrados.
  - **R20 (bloqueante, introducido en `5a727b2`):** cambiar de servidor sin sesión sube el número aunque Room se conserva. Si con una
    subida en vuelo se vuelve a editar, caduca la sesión, se cambia de servidor, se vuelve al de antes y se entra, el ACK se descarta
    y la edición se pierde.
  - **H12 (Baja, anterior a la tarea):** entrar en otro servidor con el mismo identificador de persona (una copia) mezcla los datos.
  - **R21 (Baja):** tras un 400 se compara una petición y se vuelve a leer Room antes de enviar. **R22 (Baja):** la prueba del cambio de
    servidor no simula la ida y vuelta. La del cursor no comprueba por separado la escritura sin sesión.
- **Decisión del usuario (2026-12-22): corregir R20 y los avisos leves.** Hecho en `cacd2fc`, con cinco pruebas en rojo antes:
  - **R20 y H12:** `SessionStore.cacheServer` recuerda de qué servidor son los datos de Room. Elegir otro en la pantalla de acceso no
    cambia nada. Entrar en uno distinto vacía Room, aunque la persona coincida.
  - **R21:** tras un 409 o un 400 se envía el mismo lote que se comparó, sin volver a leer Room.
  - **R22:** `SessionChangeSyncTest` cambia de servidor con el `ViewModel` y el `ServerUrlStore` reales, y comprueba el cursor sin sesión.
- **A cambio:** al entrar en otro servidor se pierde lo que no se subió al anterior, como al entrar con otra cuenta. Se compara la
  dirección: si una versión futura cambia la predeterminada, quien vuelva a entrar con la sesión caducada perdería lo pendiente.
- **Validado sobre `cacd2fc`:** 284 pruebas de Android y 0 fallos; escaneo sin bloqueantes. Quitar cada protección hace fallar su prueba.
  En el emulador, contra la base de pruebas y con la respuesta retenida 28 s: (1) R20, entrando antes de la respuesta, conservó la segunda
  edición; (2) al entrar en otra dirección del mismo servidor no se subió nada allí y los datos bajaron de nuevo; (3) al cerrar la sesión y
  volver a entrar no se borró nada. R20 no se reprodujo en el emulador con la versión anterior, solo con la prueba automática.
- **R6, visto en el emulador:** un fallo del intermediario de pruebas estropeó una respuesta ya aceptada y la segunda edición se perdió en
  el 409. Es el caso previsto para el sprint 2.2 y no lo cambia esta tarea.
- **Ronda 3 sobre `cacd2fc`, la última:** [Codex](docs/operations/validation/fix-2026-12-22-subida-y-sesion/codex.md) pide cambios por R23 y R24, y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-y-sesion/antigravity.md) aprueba con reservas
  Bajas. R20, R21, R22 y H12 (con servidor conocido), cerrados. Contrastado leyendo el código, sin reproducir:
  - **R23 (bloqueante):** si al entrar con otra cuenta o en otro servidor falla el vaciado de Room, el número ya ha cambiado y se descarta un ACK
    válido. Con una segunda edición y vuelta a la cuenta de antes, esa edición se pierde. Viene de `5a727b2`.
  - **R24 (bloqueante):** si al actualizar la sesión está caducada y ya hay otro servidor escrito, Room se atribuye a ese servidor. Al volver al
    de siempre se borra lo pendiente (introducido en `cacd2fc`); al entrar en una copia se mezcla (anterior). Solo puede pasar al actualizar.
  - **R25 (Alta):** una receta o un producto cuyo envío falla después de cerrar sesión y volver a entrar se guarda en la sesión nueva. El guardado
    tardío es anterior; la subida automática de esta tarea lo agrava. Misma familia que R18.
  - **R26 (Media):** dos accesos a la vez pueden dejar dirección y sesión descoordinadas. **R27 (Baja):** dos pruebas no comprueban la excepción.
  - **H13 y H14 (Bajas):** una descarga de más tras un 409, 400 o 403 de otra sesión, y `cacheServer` sin sincronizar con `clear()`.
- **Decisión del usuario (2026-12-22): acepta el riesgo de R23, R24, R25 y R26**, solo para esta tarea, que queda APROBADA. R23, R25, R26, R27,
  H13 y H14 van al sprint 6.2. R24 no se corrige: solo puede ocurrir al actualizar. Si alguien de la familia ha cambiado el servidor en la
  aplicación, conviene revisarlo antes de publicar la 1.5.0.
- **Siguiente paso:** con la orden del usuario, subir la rama y abrir la PR. Fusionar y publicar necesitan cada una su orden.

## Pendiente en tareas aparte

- H25 y H27 de la ronda 3 de Codex, en su
  [informe](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/codex.md), y el comentario obsoleto de `SyncControllerTest`.
- Reservas Bajas de Antigravity a la compra, en su
  [informe](docs/operations/validation/feat-2026-12-18-lista-compra-cierre/antigravity.md).
- Avisar cuando un 409 descarta un cambio propio porque otro también lo tocó.
- Bucle de reconexión de Android y escritorio tras el cierre 1008, y cortes de sesión que faltan (borrado de cuenta y otros).
  Detalle en el [informe del chat](docs/operations/validation/fix-2026-12-20-ws-expulsion/claude-code.md).
- **Para la próxima revisión de la tabla de modelos** (Baja de Codex): al volver de un cambio de modelo por los filtros,
  restaurar el perfil que tenía esa H, incluido `xhigh` si ya estaba justificado, y no siempre `high`.
- Recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` y `CLAUDE.md`), sin aplicar.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC. Hay un Maven 3.9.11 en
  `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin`. La suite del backend necesita además `DB_TEST_*` y el
  túnel WireGuard activo.
