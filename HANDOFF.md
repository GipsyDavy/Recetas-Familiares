# Relevo operativo

**Tarea activa:** `fix-2026-12-31-atras-y-giro-temporizador`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-31

## Retomar aquí

Rama `fix/atras-y-girar`, en el worktree `C:\tmp\w31b`, desde `main` (`6a3c020`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 3.1 de la [hoja de ruta](docs/roadmap.md), donde están también las reservas de la tarea anterior repartidas. Solo Android, sin migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `feat-2026-12-26-pizarra-android-sesion`, está en `main` (PR 63); su relevo completo, en `git show 6a3c0209:HANDOFF.md`.

- **«Atrás»:** cerraba la aplicación desde los chats, una nota, un producto, la búsqueda y los demás apartados. Ahora vuelve a donde se estaba; recetas, cocina y compra ya lo hacían.
- **Formularios:** si se ha escrito algo, «Atrás» pregunta antes de perderlo; en los dos chats también, y también con su flecha. Mientras se guarda una receta no se sale.
- **Girar:** el manifiesto se queda con los cambios de orientación, tamaño, densidad, teclado y tema, así que la pantalla no se crea de nuevo: siguen el paso y el
  temporizador del modo cocina, los formularios y el «Más tarde» de los cambios perdidos (R193).
- **Temporizador:** si alguien cambia la receta que se está cocinando, la pantalla sigue en el mismo paso, también si lo mueven, y con su cuenta; si le cambian los minutos, cuenta los nuevos sin pararse (`CookingSteps`).
  Al editarla en Android, los pasos que quedan conservan su identificador y se sigue ese. Si todos llevan uno nuevo (al guardar en el escritorio, o en Android si se cambian todas las filas), se sigue al que dice lo mismo;
  con el texto repetido, solo si sus tiempos siguen siendo los mismos; y si el texto ya no está, solo a uno nuevo que esté justo entre los mismos vecinos. En lo demás, o si cambian a la vez el texto y los minutos, espera parado.
  Límites, solo con todos los identificadores nuevos: uno nuevo entre los mismos vecinos y con los mismos minutos parece una corrección y sigue contando, también si es que la descarga ha llegado partida y falta el de verdad; y entre pasos que dicen lo mismo no se distingue cuál era.
- **Cambios perdidos:** el aviso dice cuántos son (H180) y solo pinta los que se ven (R201).
- **De la ronda 3 de la tarea anterior:** con poca altura (el móvil girado), lo que va encima de las notas, de la despensa y de una lista de la compra se aparta al desplazar, antes de que la lista empiece a pasar, y deja sitio a la lista (R348); y la prueba de tres accesos seguidos distingue el segundo del tercero (R350).
- **Tarea sucesora.** `fix-2026-12-23-atras-y-giro` agotó sus tres rondas, sobre `5a4ec67` ([Codex](docs/operations/validation/fix-2026-12-23-atras-y-giro/codex.md) pide cambios por R360 y
  [Antigravity](docs/operations/validation/fix-2026-12-23-atras-y-giro/antigravity.md) aprueba con reservas). Claude Code decide corregir. Los informes de las rondas 1 y 2, en el historial de Git de esos archivos. Corregido:
  - **R360 (Alta):** al reordenar los pasos, la cuenta del que se cocinaba pasaba a otro. Ahora se sigue al paso por la lista nueva. Con ello queda resuelto también **H290**.
  - **R361 (Baja):** la prueba de la inercia levanta el dedo con la cabecera todavía a la vista.
- **Ronda 1, sobre `ab38c04`:** los dos piden cambios (informes, en el historial de Git de los archivos de la ronda 2). Corregido:
  - **R363 y H291 (Alta), el mismo fallo:** al deslizar por segunda vez en el modo cocina no se cambiaba de paso, o se iba a otro. Lo introdujo el arreglo de R360.
  - **R362 (Alta):** con dos pasos de igual texto, la marcha podía pasar al otro. Ahora manda el identificador cuando se conserva.
  - **R364 (Media):** si los pasos faltaban un momento al sincronizar, la cuenta se detenía. **R365 (Baja):** una receta terminada podía reabrirse. **H292 (Baja):** qué no se ha mirado en el emulador.
- **Ronda 2, sobre `fbc87cd`:** [Codex](docs/operations/validation/fix-2026-12-31-atras-y-giro-temporizador/codex.md) pide cambios y [Antigravity](docs/operations/validation/fix-2026-12-31-atras-y-giro-temporizador/antigravity.md) aprueba con reservas. Corregido:
  - **R366 (Alta):** con dos pasos de igual texto, si les cambiaban las dos duraciones, la cuenta pasaba al otro. **R367 (Alta):** si la descarga llegaba partida, o se cambiaban todas las filas, un paso nuevo podía quedarse con la cuenta.
  - **R368 (Media):** una pulsación justo cuando el paso se ha movido lo reiniciaba. **H293 (Baja):** un comentario anticuado en una prueba.
- **Validado sobre `c3d5168`:** piloto oficial con 698 pruebas de Android, 0 fallos; 64 errores a propósito de 64 detectados; escaneo con salida 0.
- **Residuos:** cambiar de pestaña o abrir la búsqueda con un formulario a medias pierde lo escrito, y si Android cierra la aplicación en segundo plano se pierde lo que
  hubiera a medias (los dos, anteriores; el primero va al 3.2). Cambiar en los ajustes el tamaño de letra o el idioma sigue creando la pantalla de nuevo.
- **Para mirar en el emulador antes de publicar:** en las pruebas, un tirón que empieza con la cabecera a la vista lleva la lista unas tres veces más lejos que sin cabecera. No se pierde nada, pero puede resultar brusco.
- **Sin probar:** teléfono real, TalkBack y versión de publicación. Lo corregido desde la primera revisión (el encabezado que se aparta, las barras al cambiar de claro a oscuro, la pregunta del chat, el temporizador y el aviso de cambios perdidos), solo con pruebas y capturas, no en el emulador.
- **Siguiente paso:** ronda 3 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
