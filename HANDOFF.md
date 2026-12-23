# Relevo operativo

**Tarea activa:** `fix-2026-12-23-aviso-novedades-sync`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-23

## Retomar aquí

Rama `fix/aviso-novedades-sync`, en el worktree `recetas-ws-expulsion`, desde `main` (`7839dc6`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.4 de la [hoja de ruta](docs/roadmap.md).

- **Anterior:** el sprint 2.1 está en `main` (PR #45). Solo cambia Android y no se ha publicado ninguna versión con él.
- **Fallo:** el alta, la edición y el borrado directos de recetas, despensa y notas encienden el aviso de novedades en el resto de la
  familia, pero lo que sube la sincronización no. Desde el 2.1, Android solo sube recetas así.
- **Cómo:** al final de cada subida, el servidor anota la actividad de cada sección en la que algo cambió de verdad. Un reenvío o un borrado
  desconocido no avisan. Quien sube solo queda al día si ya lo estaba: subir en segundo plano no da por visto lo de los demás. Solo
  servidor, sin cambios de contrato, de base de datos ni de clientes.
- **Fuera de esta tarea:** la señal en vivo llega también a quien hizo el cambio, como ya pasaba con el alta directa (sprint 2.3).
- **Al fusionar se despliega en producción.** Después hay que comprobar la salud del servidor.
- **Validado sobre `cf94c8f`:** 292 pruebas del servidor contra la base de pruebas, 0 fallos; escaneo del sprint sin bloqueantes. Ocho
  errores introducidos a propósito, uno a uno, hacen fallar las pruebas.
- **Residuo:** no se ha probado con las aplicaciones reales contra este servidor.
- **Ronda 1 sobre `cf94c8f`:** [Codex](docs/operations/validation/fix-2026-12-23-aviso-novedades-sync/codex.md) pide cambios y
  [Antigravity](docs/operations/validation/fix-2026-12-23-aviso-novedades-sync/antigravity.md) aprueba con reservas. Tres impiden aprobar,
  reproducidos con pruebas que fallan:
  - **R37 (con R41 y H40):** dos cambios a la vez, uno subido y otro directo, pueden dejar a los dos sin aviso, o deshacerse uno al ser los primeros.
  - **R38 (con R42 y H38):** repetir el borrado de algo ya borrado mueve la fecha de su receta y enciende un aviso sin nada nuevo.
  - **R39:** si falla la señal en vivo, quien subió recibe un error aunque sus cambios estén guardados.
  - Convienen en esta ronda: H39 (texto de este relevo) y H41 (dos editores y subida rechazada, en integración).
  - Para después: R40, un alta idéntica reenviada sobre algo vivo vuelve a avisar.
- **Siguiente paso:** corregir, validar y ronda 2.
- **Autorización del usuario del 2026-12-22, hasta que avise de que vuelve:** seguir los sprints, corregir, enviar a revisión, subir, fusionar y
  desplegar. Sin compilar la 1.6.0 ni la 1.7.0. Siguen siendo suyas la firma y la aceptación de riesgos.
