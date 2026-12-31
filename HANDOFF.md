# Relevo operativo

**Tarea activa:** `feat-2026-12-31-compra-desde-el-menu`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-31

## Retomar aquí

Rama `feat/lista-desde-el-menu`, en el worktree `C:\tmp\w5a`, desde `main` (`f8ecd1f`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 5 de la [hoja de ruta](docs/roadmap.md). Android y escritorio, sin servidor ni migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-31-borrar-lo-que-se-ve`, está en `main` (PR 65); su relevo completo, en `git show f8ecd1f8:HANDOFF.md`.

- **Qué hace:** en el menú, «Generar lista de la compra» junta los ingredientes de las recetas de la semana que se ve y abre la lista en Compra. Solo lo ve quien administra la familia. El servidor ya lo admitía.
- **No repite listas:** antes de pedirla se sube lo pendiente y se descarga todo. Si la semana ya tiene una, se elige entre abrirla y crear otra. Si queda algo por descargar, no se hace, porque podría haber ya una. En el escritorio se miran todas las páginas de listas, de la misma familia aunque se cambie entretanto.
- **De quién es:** la petición entera va con la sesión de quien la pide (`asOneSession` en Android, `scope` en el escritorio). Si entra otra persona a medias, no se hace en su nombre.
- **No interrumpe:** si al acabar se está en otra lista, en un formulario, eligiendo un plato, buscando, en un chat o en otro apartado, no se abre nada: se avisa de que está en Compra. En el escritorio, con un diálogo abierto se dice en el propio menú; si se cambia de apartado, de familia o de sesión no se abre ni se dice nada, y la lista queda en Compra.
- **Planificar** recuerda si se estaba en Menú o en Compra; planificar una comida desde la pizarra de hoy abre siempre el menú.
- **Escritorio, además:** abrir una nota desde la búsqueda con otra a medio escribir fallaba si las animaciones estaban puestas (H260), y `DESIGN.md` queda al día (H261).
- **Reservas de la tarea anterior:**
  - **R396:** la pregunta de borrar una receta se cierra también si otra persona añade una foto. Las que trae la primera descarga, al abrir la receta, no cuentan; las que llegan después, sí. Que quiten una foto no la cierra.
  - **R397:** la de borrar una foto se cierra si cambia su imagen.
  - **R398 y H312:** si otra persona ya ha borrado la receta, no se dice que ha cambiado; y no se pregunta hasta haber leído sus ingredientes y sus pasos.
  - **R399:** en los productos de una lista cuenta también el identificador: el servidor lo conserva.
- **Validado sobre `d4924b7`:** piloto oficial con 806 pruebas de Android y 344 del escritorio (1 omitida, ya lo estaba), 0 fallos; 75 errores a propósito de 75 detectados (53 de Android y 22 del escritorio); 650 recorridos del escritorio con ventana real y 28 de la lista de la compra: uno (R253, anterior a esta tarea, con una espera fija de 300 ms) falló con el equipo cargado y pasó tres veces de tres a solas; escaneo con salida 0.
- **Residuos:** si la descarga de fotos no acaba, porque la red es lenta, una foto añadida entretanto no se distingue de una de antes. Los de la tarea anterior que no se nombran arriba siguen igual.
- **Sin probar:** teléfono real, Android 15 o posterior, TalkBack, versión de publicación, instalador del escritorio y servidor de producción. El recorrido en el emulador (Android 13) contra el servidor local es del 24-12, anterior a los últimos arreglos.
- **Siguiente paso:** corregir lo que han pedido en la ronda 1.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
