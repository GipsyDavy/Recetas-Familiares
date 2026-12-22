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
    vaciado de Room había quitado se tomaba por borrado, y la siguiente sincronización lo borraba del servidor. Cada sesión lleva ahora
    un número (`SessionStore.generation`) que se comprueba dentro de la transacción que aplica respuestas y descargas, antes de
    enviar y al mover el cursor.
  - **R15:** tras un 400, lo que sigue siendo válido se sube en la misma sincronización si la descarga cambió el lote.
  - **H9:** si cancelan el trabajo durante la subida, no se pide después la descarga. **R16 y H10:** pruebas y documentación.
- **No corregido, en la [hoja de ruta](docs/roadmap.md):** R6 en el sprint 2.2; R10 y H8 (la petición toma la sesión vigente) en el 6.2.
- **Límite conocido:** el número también cambia si la sesión caduca sola, que no vacía Room. Una respuesta de subida que llegue
  después se descarta y esa fila sigue pendiente: al resolver el 409 gana el servidor, que ya tiene lo enviado. Solo se perdería
  lo que se volviera a editar en la misma fila antes de sincronizar, como en R6.
- **Validado:** suite de Android sobre `077f07a`, 268 pruebas y 0 fallos; escaneo sin bloqueantes. En el emulador, contra la base de
  pruebas y con la respuesta retenida 28 s: la versión anterior borró el producto del servidor al volver a entrar; la corregida lo
  conservó, y no envió ningún borrado.
- **Sin probar:** dispositivo real, compilación `release` y corte de una subida en el emulador (solo prueba automática).
- **Ronda 1:** [Codex](docs/operations/validation/fix-2026-12-22-subida-y-sesion/codex.md) pide cambios y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-y-sesion/antigravity.md) aprueba con reservas Bajas. R14, R15 y H10 cerrados.
  - **Bloqueante R17:** es el límite de arriba, pero basta con haber vuelto a editar la fila mientras la subida estaba en vuelo. La sesión
    caduca, la misma persona entra, llega el ACK y se descarta aunque Room sigue intacta: tras el 409 se pierde esa edición. Regresión de
    `077f07a`. Contrastado leyendo el código, sin reproducir. Antigravity lo aceptó sin contemplar esa edición previa.
  - **R19 y H11 (Bajas):** tras un 400 puede repetirse una petición equivalente, también si la descarga falló o cambió la familia.
    **H9:** falta mirar la cancelación en las salidas de error. **R16 (Baja):** agotamiento de reintentos, solo por partes.
  - **R18 (Media, anterior a la tarea):** las descargas directas de recetas y despensa pueden escribir en Room tras cerrar sesión. Aparte.
- **Siguiente paso:** con el acuerdo del usuario, corregir R17, R19, H9 y H11 y pedir la ronda 2. Propuesta sin verificar para R17: que el
  número identifique el contenido de Room y cambie al vaciarla, no al terminar la sesión; revisar entonces el cursor, que `clear()` borra.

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
