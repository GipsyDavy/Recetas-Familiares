# Relevo operativo

**Tarea activa:** `fix-2026-12-23-aviso-novedades-sync`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/aviso-novedades-sync`, en el worktree `recetas-ws-expulsion`, desde `main` (`7839dc6`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.4 de la [hoja de ruta](docs/roadmap.md).

- **Anterior:** el sprint 2.1 está en `main` (PR #45). Solo cambia Android y no se ha publicado ninguna versión con él.
- **Fallo:** el alta, la edición y el borrado directos de recetas, despensa y notas encienden el aviso de novedades en el resto de la
  familia, pero lo que sube la sincronización no. Desde el 2.1, Android solo sube recetas así.
- **Cómo:** cada subida anota las secciones en las que escribe algo de verdad y, al final, registra la actividad de cada una. No avisan el
  borrado repetido ni el de algo desconocido, ni el alta reenviada de algo ya borrado. Quien hace el cambio, por subida o directamente, solo
  queda al día si ya lo estaba: subir en segundo plano no da por visto lo de los demás. Solo servidor, sin cambios de contrato, de base de datos
  ni de clientes.
- **Ronda 1 sobre `cf94c8f`:** [Codex](docs/operations/validation/fix-2026-12-23-aviso-novedades-sync/codex.md) pidió cambios y
  [Antigravity](docs/operations/validation/fix-2026-12-23-aviso-novedades-sync/antigravity.md) aprobó con reservas. Corregido en `0ee8af2`:
  - **R37 y R41 (con H40):** la fila de actividad se crea sin chocar y se bloquea antes de decidir. Dos cambios a la vez se anotan uno tras otro:
    ninguno se deshace ni oculta el del otro.
  - **R38 y R42 (con H38):** el aviso depende de lo que se escribe, no de fechas.
  - **R39:** si falla la señal en vivo, queda en el registro y quien subió recibe su confirmación.
  - **H39 y H41:** este texto, y pruebas de integración con dos editores y con una subida rechazada.
- **Validado sobre `0ee8af2`:** 294 pruebas del servidor contra la base de pruebas, 0 fallos; escaneo del sprint sin bloqueantes. Trece
  errores introducidos a propósito, uno a uno, hacen fallar las pruebas.
- **Probado con el emulador** (API 33) y el servidor de la ronda 1 contra la base de pruebas: lo hecho sin red en Android enciende el aviso de recetas a
  otra persona de la familia, también si se pierde la respuesta. No repetido con las correcciones.
- **Residuos:** un alta idéntica reenviada sobre algo vivo vuelve a avisar (R40). Copiar una receta a otra familia no avisa en ella (anterior).
- **Fuera de esta tarea:** la señal en vivo llega también a quien hizo el cambio, como ya pasaba con el alta directa (sprint 2.3).
- **Al fusionar se despliega en producción.** Después hay que comprobar la salud del servidor. Para volver atrás basta revertir la fusión.
- **Revisiones:** Codex y Antigravity aprueban con reservas en la ronda 2, sobre `0ee8af2`, sin bloqueantes. Mirar una sección mientras otra
  persona guarda puede apagar su aviso (R43, R44, H42): va al 2.3, con las pruebas de R45 y H44.
- **Siguiente paso:** PR y fusión, con la autorización de abajo. **Despliega en producción**: comprobar la salud después. Luego, el sprint 2.2.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.
