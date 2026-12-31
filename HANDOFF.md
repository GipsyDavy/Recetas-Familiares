# Relevo operativo

**Tarea activa:** `fix-2026-12-23-atras-y-giro`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-31

## Retomar aquí

Rama `fix/atras-y-girar`, en el worktree `C:\tmp\w31b`, desde `main` (`6a3c020`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 3.1 de la [hoja de ruta](docs/roadmap.md), donde están también las reservas de la tarea anterior repartidas. Solo Android, sin migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-26-pizarra-android-sesion`, está en `main` (PR 63); su relevo completo, en `git show 6a3c0209:HANDOFF.md`.

- **«Atrás»:** cerraba la aplicación desde los chats, una nota, un producto, la búsqueda y los demás apartados. Ahora vuelve a donde se estaba; recetas, cocina y compra ya lo hacían.
- **Formularios:** si se ha escrito algo, «Atrás» pregunta antes de perderlo; en los dos chats también, y también con su flecha. Mientras se guarda una receta no se sale.
- **Girar:** el manifiesto se queda con los cambios de orientación, tamaño, densidad, teclado y tema, así que la pantalla no se crea de nuevo: siguen el paso y el
  temporizador del modo cocina, los formularios y el «Más tarde» de los cambios perdidos (R193).
- **Temporizador:** si alguien cambia los minutos del paso que se está cocinando, cuenta los nuevos sin pararse. Que es el mismo paso se sabe por el texto que se está viendo: el servidor da identificadores nuevos a todos al guardar la receta. Si cambian a la vez el texto y los minutos, se para; dos pasos con el mismo texto no se distinguen.
- **Cambios perdidos:** el aviso dice cuántos son (H180) y solo pinta los que se ven (R201).
- **De la ronda 3 de la tarea anterior:** con poca altura (el móvil girado), lo que va encima de las notas, de la despensa y de una lista de la compra se aparta al desplazar, antes de que la lista empiece a pasar, y deja sitio a la lista (R348); y la prueba de tres accesos seguidos distingue el segundo del tercero (R350).
- **Ronda 1 (Codex y Antigravity), sobre `5bd17ac`:** cambios requeridos. Corregidos los cuatro bloqueantes (R351, R352, H284 y H285) y también R353 a R356 y H286 a H288.
- **Ronda 2, sobre `6970fdb`:** Codex pidió cambios por el temporizador (R357) y Antigravity aprobó con reservas. Corregidos también R358, R359 y H289.
- **Validado sobre `5a4ec67`:** piloto oficial con 672 pruebas de Android, 0 fallos; 49 errores a propósito de 49 detectados; escaneo con salida 0.
- **Residuos:** cambiar de pestaña o abrir la búsqueda con un formulario a medias pierde lo escrito, y si Android cierra la aplicación en segundo plano se pierde lo que
  hubiera a medias (los dos, anteriores; el primero va al 3.2). Cambiar en los ajustes el tamaño de letra o el idioma sigue creando la pantalla de nuevo.
- **Sin probar:** teléfono real, TalkBack y versión de publicación. El encabezado que se aparta (R348) y las barras al cambiar de claro a oscuro, solo con pruebas y capturas, no en el emulador.
- **Siguiente paso:** ronda 3 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
