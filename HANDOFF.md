# Relevo operativo

**Tarea activa:** `feat-2026-12-22-lista-compra-main`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama local `feat/lista-compra-main`, en el worktree `recetas-lista-compra`. Empezar por [AGENTS.md §1](AGENTS.md).

- **Qué es:** la lista de la compra manual de Android y escritorio (PR #37), rehecha sobre `main` (`6aca131`) porque chocaba en
  el registro y en este archivo. Mismos commits y mismo código. La rama original, `feat/lista-compra-manual` (`2d65162`),
  queda intacta en el checkout principal, con un `HANDOFF.md` modificado que no se toca.
- **Por qué hay una tarea nueva:** el riesgo que aceptó el usuario el 2026-12-18 y los veredictos estaban ligados al commit
  y a la evidencia de la rama original. Al cambiar los dos, `feat-2026-12-18-lista-compra-cierre` queda SUSTITUIDA y esta
  sucesora abre rondas nuevas. Estado y veredictos, en el [registro](.agents/review-ledger.yaml).
- **Los tres bloqueantes de la ronda 1 están corregidos** en Android y escritorio, reproducidos antes con pruebas, junto con
  los dos avisos menores. Detalle en `CONTINUAR.md`; hallazgos en el
  [informe de Codex](docs/operations/validation/feat-2026-12-22-lista-compra-main/codex.md).
- **iOS queda fuera por decisión del usuario (2026-12-22)** hasta que decida generar esa aplicación. Le falta el mismo arreglo
  del cursor de varias páginas; está en la rama local `respaldo/compra-con-cursor-ios`, sin subir.
- **Tres bloqueantes abiertos:** las copias de despensa y notas creadas por REST llegan con versión 0 y Android las sube como si
  fueran suyas, pisando cambios ajenos; por lo mismo, a un MEMBER se le puede retener el cursor (los dos, en el informe de Codex);
  y los widgets de Android abren la base sin `MIGRATION_3_4`, así que fallan si se actualizan antes de abrir la aplicación nueva
  (encontrado por Claude Code). Reserva Media: escritorio no avanza si una descarga pasa de 50 páginas.
- **Siguiente paso:** corregirlos, rehacer la evidencia y pedir la ronda 3 de Codex (última) y la 2 de Antigravity, que sigue
  pendiente: su primer envío acabó sin informe por una lectura denegada.
- **Para integrar:** PR hacia `main` con merge commit y la orden del usuario. **Fusionar despliega solo en producción** y
  aplica la migración V21. Después se distribuye el APK: antes de instalarlo, cada familiar debe abrir la aplicación con
  red y esperar a que sincronice.

## Pendiente en tareas aparte

- Reservas Bajas de Antigravity a la compra, en su
  [informe](docs/operations/validation/feat-2026-12-18-lista-compra-cierre/antigravity.md).
- Avisar cuando un 409 descarta un cambio propio porque otro también lo tocó. Altas REST de la despensa con versión 0.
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
