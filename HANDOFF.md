# Relevo operativo

**Tarea activa:** `fix-2027-01-01-chat-expulsion-completa`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2027-01-01

## Retomar aquí

Rama `fix/chat-sin-bucle`, en el worktree `C:\tmp\w61a`, desde `main` (`1a029d1`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 6.1 de la [hoja de ruta](docs/roadmap.md). Android y escritorio, sin servidor ni migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-31-compra-desde-el-menu`, está en `main` (PR 66); su relevo completo, en `git show 1a029d18:HANDOFF.md`.

- **El fallo:** al expulsar a alguien, el servidor corta su chat (cierre 1008) y, si vuelve a conectar, lo admite y después rechaza sus suscripciones. Como la conexión se daba por buena, la espera volvía a 2 segundos cada vez, sin fin.
- **Espera entre intentos:** 2, 4, 8, 16 y 30 segundos. Solo vuelve a empezar si la conexión ha aguantado 30 segundos. En Android, dentro de `ChatSocket`; en el escritorio, en `ReconnectDelay`.
- **Al recibir el corte o el rechazo** se vuelve a leer la lista de familias, una vez por conexión. Si queda otra familia, se pasa a ella y se dice. Si no queda ninguna, se cierran los chats y los dos dicen «Ya no estás en ninguna familia»; en Android no se abre ninguno hasta volver a tener familia. Una respuesta anterior que llega tarde no cuenta, tampoco la pedida antes de elegir otra familia. En Android los cierres se cuentan (`chatsClosed`): si se sale y se vuelve a la misma familia sin que la pantalla llegue a pintarse, el chat se cierra igual.
- **Lo que se estaba escribiendo** en un chat (en el escritorio, también en una nota) se enseña para copiarlo: no se guarda ni pasa a la otra familia. En Android cuenta también el mensaje que se estuviera cambiando, y el motivo del cierre se dice después; en el escritorio cada texto lleva su sitio delante, y sin familia la nota sigue abierta. En Android, los formularios siguen abiertos con lo escrito y son de la familia en la que se abrieron, como antes.
- **Si vuelve a tener familia,** la misma u otra, «Actualizar» o «Sincronizar» la encuentra y los chats se abren otra vez sin reiniciar, con el papel que tenga entonces. En el escritorio se rehace la ventana; si hay un diálogo abierto, los chats dejan ya de conectar y de pedir mensajes, y el resto espera a que se cierre.
- **No se mezcla:** el aviso de una conexión que ya se cerró aquí, de otra familia o de otra persona no cuenta.
- **Una caída normal** de red no consulta nada: solo espera y vuelve a conectar.
- **Validado sobre `09cec2c`:** piloto oficial con Android 856 pruebas y escritorio 361 (1 omitida), sin fallos. Escaneo sin hallazgos bloqueantes. Los 127 errores a propósito, 53 en Android y 74 en el escritorio, detectados; uno de los nuevos escapó a la primera: faltaba una comprobación, añadida. Con ventana real y servidor simulado, las 650 comprobaciones generales y 82 de expulsión, vuelta, identidad y mensajes a medio cambiar. Los de Android se probaron en `0775cde`: después solo ha cambiado el escritorio. Lectura de seguridad del cambio: no toca identidad ni permisos en el servidor, no conecta sin saber quién es la persona, y lo escrito se queda en la memoria del equipo. Sin probar en teléfono real, con TalkBack, en Android 15 o posterior, la versión que se publica, el instalador ni el servidor de producción.
- **Residuos:** sin probar con una expulsión en el servidor real. Un corte de red largo puede tardar hasta 30 segundos en recuperarse, como antes.
- **Reservas de la tarea anterior, para el 6.2:** R410 a R412, R414 a R416, H322, H323 y H325. Están explicadas en su relevo.
- **Tarea sucesora.** `fix-2027-01-01-chat-sin-bucle` agotó sus tres rondas, sobre `abe9fb1` ([Codex](docs/operations/validation/fix-2027-01-01-chat-sin-bucle/codex.md) pide cambios por R432 y R433 y [Antigravity](docs/operations/validation/fix-2027-01-01-chat-sin-bucle/antigravity.md) aprueba con reservas). Claude Code decide corregir. Lo de las rondas 1 y 2 (R417 a R431 y H326 a H338) está corregido; sus informes, en el historial de Git de esos archivos.
- **Corregido en esta:**
  - **R432 (Alta), escritorio:** si al arrancar no se sabe quién es la persona y la consulta falla, no se conecta: antes pedía los avisos de nadie y el servidor lo rechazaba sin fin. Se vuelve a preguntar cada 10 segundos, una sola consulta a la vez, mientras siga en la familia y con la sesión abierta; entretanto los mensajes se ven.
  - **R433 (Alta) y H339, escritorio:** lo cambiado en un mensaje se recuerda desde que se pulsa «Guardar» hasta que el servidor lo confirma. Si la expulsan con el diálogo abierto no se envía; en los dos casos se enseña con el resto de lo escrito, con el rótulo «mensaje que cambiabas». Si falla por otra causa, al volver a editarlo sigue ahí, y el aviso lo dice; cancelar lo descarta. En «Privados», lo que acaba tarde no tapa por qué se cerraron.
  - **R434, escritorio:** con el chat cerrado no queda el botón de mensajes anteriores ni se piden.
  - **R435, Android:** al recuperar una familia, su ficha se pone antes del aviso: si este esperaba y entretanto se elegía otra, la pisaba.
  - **H340, Android:** el motivo del cierre no asoma ni un instante antes que lo recuperado.
- **Siguiente paso:** ronda 1 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde. Después, el 6.2 (`C:\tmp\w8s`), que toca el servidor: fusionarlo despliega, hay que avisar antes al usuario.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2027-01-01.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  autorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
