# Relevo operativo

**Tarea activa:** `fix-2027-01-01-chat-sin-bucle`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2027-01-01

## Retomar aquí

Rama `fix/chat-sin-bucle`, en el worktree `C:\tmp\w61a`, desde `main` (`1a029d1`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 6.1 de la [hoja de ruta](docs/roadmap.md). Android y escritorio, sin servidor ni migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-31-compra-desde-el-menu`, está en `main` (PR 66); su relevo completo, en `git show 1a029d18:HANDOFF.md`.

- **El fallo:** al expulsar a alguien, el servidor corta su chat (cierre 1008) y, si vuelve a conectar, lo admite y después rechaza sus suscripciones. Como la conexión se daba por buena, la espera volvía a 2 segundos cada vez, sin fin.
- **Espera entre intentos:** 2, 4, 8, 16 y 30 segundos. Solo vuelve a empezar si la conexión ha aguantado 30 segundos. En Android, dentro de `ChatSocket`; en el escritorio, en `ReconnectDelay`.
- **Al recibir el corte o el rechazo** se vuelve a leer la lista de familias, una vez por conexión. Si queda otra familia, se pasa a ella y se dice. Si no queda ninguna, se cierran los chats y los dos dicen «Ya no estás en ninguna familia»; en Android no se abre ninguno hasta volver a tener familia. Una respuesta anterior que llega tarde no cuenta.
- **Lo que se estaba escribiendo** en un chat (en el escritorio, también en una nota) se enseña para copiarlo: no se guarda ni pasa a la otra familia. En Android, los formularios siguen abiertos con lo escrito y son de la familia en la que se abrieron, como antes.
- **Si vuelve a tener familia,** la misma u otra, «Actualizar» o «Sincronizar» la encuentra y los chats se abren otra vez sin reiniciar, con el papel que tenga entonces. En el escritorio se rehace la ventana; si hay un diálogo abierto, la conexión se corta ya y el resto espera a que se cierre.
- **No se mezcla:** el aviso de una conexión que ya se cerró aquí, de otra familia o de otra persona no cuenta.
- **Una caída normal** de red no consulta nada: solo espera y vuelve a conectar.
- **Validado sobre `7c797fc`:** piloto oficial con Android 848 pruebas y escritorio 361 (1 omitida), sin fallos. Escaneo sin hallazgos bloqueantes. Los 75 errores a propósito, 39 en Android y 36 en el escritorio, detectados; cuatro escaparon a la primera por falta de prueba, que se añadió. Con ventana real y servidor simulado, las 650 comprobaciones generales y 33 de expulsión y vuelta; dos de las generales (`cuenta7` y `cuenta10`) fallaron con el equipo cargado y pasaron tres veces a solas. Lectura de seguridad del cambio: no toca identidad ni permisos; solo vuelve a preguntar al servidor, y lo escrito se queda en el equipo. Sin probar en teléfono real, con TalkBack, en Android 15 o posterior, la versión que se publica, el instalador ni el servidor de producción.
- **Residuos:** sin probar con una expulsión en el servidor real. Un corte de red largo puede tardar hasta 30 segundos en recuperarse, como antes.
- **Reservas de la tarea anterior, para el 6.2:** R410 a R412, R414 a R416, H322, H323 y H325. Están explicadas en su relevo.
- **Ronda 1:** los dos pidieron cambios (R417 a R424 y H326 a H333). Están todos corregidos.
- **Siguiente paso:** ronda 2 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde. Después, el 6.2 (`C:\tmp\w8s`), que toca el servidor: fusionarlo despliega, hay que avisar antes al usuario.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2027-01-01.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  autorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
