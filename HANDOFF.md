# Relevo operativo

**Tarea activa:** `feat-2026-12-25-menu-escritorio-completo`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-25

## Retomar aquí

Rama `feat/menu-y-chats-escritorio`, en el worktree `C:\tmp\w8`, desde `main` (`fad0ffb`). Empezar por
[AGENTS.md §1](AGENTS.md). Son el 8.0a y el 9.3 del escritorio en la [hoja de ruta](docs/roadmap.md). Solo escritorio: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `fix-2026-12-25-escritorio-salida-limpia`, está en `main` (PR 61); su relevo completo, en `git show fad0ffb:HANDOFF.md`.

- **Menú (`SideMenu`):** pasa de catorce entradas a Recetas, Planificar, Despensa, Familia y Perfil. Inicio desaparece y su sitio lo ocupa «Hoy». «Salir» se quita; Ayuda, Ajustes y Cerrar sesión pasan a Perfil.
  Arriba, la familia, que se pulsa para cambiar de una a otra, y la búsqueda. Abajo, cuándo se sincronizó, que se pulsa para repetirlo.
- **Pestañas (`SectionTabs`):** Planificar y Familia llevan las suyas, y se recuerda la última de cada apartado. Qué vista es de qué apartado lo dice `Section`.
- **Novedades (`Unseen`):** número para los mensajes y punto para lo demás, en el apartado y en su pestaña, y con palabras para el lector de pantalla.
- **Chats, privados y miembros:** papel y pizarra, con rótulo por día. Miembros pasa de tabla a fichas; a la derecha, la hoja de la persona elegida o la pizarra de la familia. El mensaje privado se envía desde esa hoja.
- **Entrada:** también en pizarra.
- **Lo que no cambia respecto al 4.2:** cada pantalla es de la cuenta y la familia con que se creó (`scope`); hay una estancia por entrada (`MainWindow.visit`); al salir se retiran la pantalla y el menú y se cierran las ventanas; y al cambiar de
  familia la pantalla anterior se retira en el acto. El menú sigue la misma regla: `showMain` crea uno por cuenta y familia, y lo que llega tarde para otro no se mira.
- **Hallazgos aplazados a esta tarea, corregidos:** lo ya visto no vuelve a contar al vaciar un chat (R267), cambiar de tema no tapa otra pantalla ni la búsqueda (R268), un aviso no adelanta el reintento de una carga (R269), una
  conversación oculta no se pinta (R270), crear una familia y salir no recarga las de quien entra (R294) y una recarga de familias que falla no inutiliza el botón de cambiar (R297).
- **Mensajes privados de otra familia (R289):** el contador sumaba los de todas las familias de la persona. El aviso del servidor no dice de qué familia es la conversación, así que se comprueba con la lista de conversaciones de la familia
  abierta (`PrivateUnread`), y las ya conocidas no se vuelven a preguntar. Mientras se pregunta no se cuenta, y si no se puede saber porque falla la red, sí: mejor avisar de más. No cambia el servidor.
- **Ronda 1 (los dos pidieron cambios), corregida:**
  - Bloqueantes: las pestañas conservaban los avisos de la familia o la persona anterior (R299, H250); la entrada no enseñaba el servidor cuando no es el de siempre, también si viene fijado por parámetro (R298); al volver a la misma
    familia, una consulta antigua cambiaba el número de privados (R300); y las pestañas no decían sus avisos con palabras (H252).
  - Los demás: sin ninguna familia el menú lo dice y no ofrece cambiar (R301, H255); lo que había al entrar y lo que llega después se suman, y lo ya abierto no vuelve (R302, H256); el número de miembros es el de la última consulta (R303);
    la marca se lee sobre el apartado abierto (H251); el lector de pantalla dice la familia, el apartado abierto y cada fila de Miembros y Privados, y en la entrada se ve el foco (H253); al ver la lista de privados deja de contar lo que
    se avisó de más por un fallo de red (H254); «No se ha podido sincronizar» cabe (H255). También las cuatro notas menores de Antigravity.
  - Encontrado al revisar las capturas: un nombre de familia de dos líneas se cortaba en la primera.
- **Ronda 2 (Codex pidió cambios; Antigravity, aprobada con reservas), corregida:**
  - Bloqueantes: una lista de conversaciones pedida antes contaba los privados de otra familia que aún se estaban aclarando (R305); ahora no cuentan mientras se pregunta, y solo si la pregunta falla. El desplegable de familias que estuviera
    abierto al llegar otra lista seguía ofreciendo las antiguas (R306); ahora se cierra.
  - Los demás: una novedad no se da por vista hasta que su pantalla aparece (R307); el lector de pantalla dice cada fila de Perfil (H257) y no ofrece cambiar de familia cuando no hay otra (H258). R308 era del paquete de pruebas de la ronda.
- **Validado sobre `9b4afd3`:** suite del escritorio en verde (337 pruebas, 1 omitida), 630 comprobaciones con la ventana principal, 300 000 secuencias de los chats contra un servidor modelo, 171 de 171 errores a propósito detectados y escaneo sin bloqueantes. Sin probar con el servidor real, con un lector de pantalla ni en el instalador.
- **Al sprint 6.2:** al salir, el escritorio no manda el token de renovación que exige el servidor, así que allí no se anula (R295, Alta), y cerrar la ventana durante «Cerrando sesión…» conserva la sesión (R296, Media). Ya era así en la
  versión publicada, y el 6.2 es la tarea que cambia el servidor.
- **Lo que no cubre:** los demás repositorios (recetas, compra, notas, menú, despensa, favoritos y sincronización), las lecturas de familia (la lista de familias del selector, miembros, presencia, actividad, estadísticas y clasificación de recetas) y las imágenes
  usan la cuenta y la familia de cuando empieza la petición, no las de cuando se pidió en la pantalla.
- **Residuos:** vaciar un chat desde otro dispositivo no lo vacía aquí hasta volver a abrirlo. El guardado de recetas del escritorio sigue sin ser de una sola vez. Las fotos de una receta
  no renuevan el token: si caduca justo entonces, fallan y hay que repetir. Era así antes.
- **Por qué hay una tarea sucesora.** La anterior, `feat-2026-12-25-menu-chats-escritorio`, llegó a la ronda 3 y los dos la aprobaron con reservas sobre `e435823` ([Codex](docs/operations/validation/feat-2026-12-25-menu-chats-escritorio/codex.md),
  [Antigravity](docs/operations/validation/feat-2026-12-25-menu-chats-escritorio/antigravity.md)). El validador no pasó: Claude Code no había declarado en su alcance tres documentos que la tarea cambia (`CONTINUAR.md`, `DESIGN.md` y
  `docs/roadmap.md`). Corregirlo renueva la evidencia y ya no quedaban rondas, así que se repiten las dos revisiones aquí, desde la 1. La aprobación se había anotado solo en local, no se subió y se deshizo.
  En el registro, al alcance de la anterior se le añaden esos tres documentos, para que diga lo que de verdad cambió.
- **Reservas de aquella ronda:**
  - **R309 (Media), corregida:** recetas, despensa y notas pedían sus datos antes de aparecer y apagaban el aviso después; lo que llegaba entre medias se apagaba sin estar en la lista. Ahora primero se da por vista y después se pide.
    Como consecuencia, una nota abierta desde la búsqueda con la pantalla sin estrenar no se cierra al llegar la lista (`NotesView.refresh`).
  - **H259 (Baja), no ocurre:** con el desplegable de familias abierto, JavaFX lo cierra al poner otro menú y al salir. Comprobado con la ventana real; no se cambia el código.
  - **R310 (Baja), corregida:** `todo.sh`, el lanzador de los recorridos, falla si uno acaba mal, a medias o con menos comprobaciones de las previstas. No está en el repositorio.
- **Ronda 1, sobre `9b4afd3`:** aprobada con reservas por [Codex](docs/operations/validation/feat-2026-12-25-menu-escritorio-completo/codex.md) y por [Antigravity](docs/operations/validation/feat-2026-12-25-menu-escritorio-completo/antigravity.md). Ningún bloqueante. Las reservas van al sprint 5, el siguiente que toca el escritorio:
  - **R311 (Media, anterior a esta tarea):** en Notas y Despensa, una respuesta antigua que llega después de otra más nueva la sustituye, y en Notas puede cerrar la nota abierta. No se pierde nada guardado. Hay que numerar las consultas, como ya hace Recetas.
  - **R312 (Media):** la novedad se da por vista aunque falle la carga de la lista; al entrar directamente en Recetas puede pasar más a menudo. Hay que devolver el aviso si la primera carga falla.
  - **R313 (Baja):** `Cuenta10` abre los resultados de la búsqueda sin escribir en ella ni pulsar la fila. Falta un recorrido que lo haga.
  - **H260 (Baja, anterior a esta tarea):** con una nota a medio escribir y las animaciones activas, abrir otra desde la búsqueda falla en `NotesView.leaveSheet`, porque la pantalla aún no está puesta. No se pierde lo escrito.
  - **H261 (Baja):** dos frases de `DESIGN.md`: la letra se elige en «Perfil > Apariencia», y la ficha elegida de una lista va con borde en tinta.
  H260 y H261 ya están corregidas en `prep/compra-escritorio` (`c3f2420`, worktree `C:\tmp\w5`), encima de esta rama.
- **Siguiente paso:** fusionar la PR con la CI en verde. No despliega nada. Después, las pantallas de Android en Pizarra (`C:\tmp\w7`, `prep/pizarra-android`, `63d8416`).
- **Relevo completo, para cualquier agente** (órdenes exactas, los sprints que quedan con su carpeta y su commit, y herramientas): `C:\Users\GipsyDavy\MAVEN\Recetas Familiares\.superpowers\encargos\RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
