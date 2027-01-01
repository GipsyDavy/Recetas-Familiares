# Relevo operativo

**Tarea activa:** `fix-2027-01-01-chat-sin-bucle`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2027-01-01

## Retomar aquí

Rama `fix/chat-sin-bucle`, en el worktree `C:\tmp\w61a`, desde `main` (`1a029d1`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 6.1 de la [hoja de ruta](docs/roadmap.md). Android y escritorio, sin servidor ni migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-31-compra-desde-el-menu`, está en `main` (PR 66); su relevo completo, en `git show 1a029d18:HANDOFF.md`.

- **El fallo:** al expulsar a alguien, el servidor corta su chat (cierre 1008) y, si vuelve a conectar, lo admite y después rechaza sus suscripciones. Como la conexión se daba por buena, la espera volvía a 2 segundos cada vez, sin fin.
- **Espera entre intentos:** 2, 4, 8, 16 y 30 segundos. Solo vuelve a empezar si la conexión ha aguantado 30 segundos. En Android, dentro de `ChatSocket`; en el escritorio, en `ReconnectDelay`.
- **Al recibir el corte o el rechazo** se vuelve a leer la lista de familias, una vez por conexión. Si queda otra familia, se pasa a ella y se dice. Si no queda ninguna, se cierran los chats, para no insistir: Android dice «Ya no estás en ninguna familia» y el escritorio pone «Sin familia» en el menú.
- **Si vuelve a entrar en la misma familia,** los chats se abren otra vez sin reiniciar: en Android, al volver a leer las familias; en el escritorio se rehace la ventana y, si hay un diálogo abierto, espera a que se cierre.
- **No se mezcla:** el aviso de una conexión que ya se cerró aquí, de otra familia o de otra persona no cuenta.
- **Una caída normal** de red no consulta nada: solo espera y vuelve a conectar.
- **Validado sobre `456298c`:** piloto oficial con Android 834 pruebas y escritorio 358 (1 omitida), sin fallos. Escaneo sin hallazgos bloqueantes. Los 34 errores a propósito, 17 en cada uno, detectados. Con ventana real y servidor simulado, las 650 comprobaciones generales y 10 de expulsión y vuelta; una de las generales (`cuenta10`) falló con el equipo cargado y pasó tres veces a solas. Lectura de seguridad del cambio: no toca identidad ni permisos; solo vuelve a preguntar al servidor. Sin probar en teléfono real, con TalkBack, en Android 15 o posterior, la versión que se publica, el instalador ni el servidor de producción.
- **Residuos:** sin probar con una expulsión en el servidor real. Un corte de red largo puede tardar hasta 30 segundos en recuperarse, como antes.
- **Reservas de la tarea anterior, para el 6.2:** R410 a R412, R414 a R416, H322, H323 y H325. Están explicadas en su relevo.
- **Siguiente paso:** ronda 1 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde. Después, el 6.2 (`C:\tmp\w8s`), que toca el servidor: fusionarlo despliega, hay que avisar antes al usuario.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2027-01-01.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  autorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
