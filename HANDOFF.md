# Relevo operativo

**Tarea activa:** `feat-2026-12-31-borrados-y-formularios`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-31

## Retomar aquí

Rama `feat/borrados-y-formularios`, en el worktree `C:\tmp\w32`, desde `main` (`e0291bd`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 3.2 de la [hoja de ruta](docs/roadmap.md). Solo Android, sin migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `fix-2026-12-31-cocina-sigue-el-paso`, está en `main` (PR 64); su relevo completo, en `git show e0291bdd:HANDOFF.md`.

- **Borrar:** una receta, una foto, una valoración, un producto o una nota preguntan siempre antes. Al cancelar tras deslizar, la tarjeta vuelve a su sitio.
- **Buscar:** se abre lo que se pulsa, aunque un filtro lo oculte en su lista. Al abrir la búsqueda ya se puede escribir. Tapa el apartado, pero lo de debajo sigue montado (`Modifier.covered`): ni se ve, ni se toca, ni lo lee TalkBack, y al cerrarla está como estaba.
- **Formularios que esperan al servidor** (perfil y valoración): siguen abiertos hasta que responde, con «Enviando…» y los campos bloqueados, y, si falla, dicen por qué junto al botón (`Sending`, `FormProblem`). Despensa y notas dicen también ahí el motivo (H150, H152).
- **Lo escrito no se pierde:**
  - En un formulario a medias, tocar otro apartado, el perfil o la búsqueda pregunta igual que «Atrás» (H288). Mientras se guarda una receta no se sale. Lo lleva `LeaveFormOnBack`, que se apunta en `LocalUnfinished`.
  - En Compra, al mirar el Menú (R329). En un mensaje que se está editando, si se escribe más mientras se guarda (R336). En Perfil, si un chat tarda en abrirse (R337).
- **Compra sin permiso:** si se deja de administrar la familia, se cierran las preguntas de borrar y renombrar una lista, la ficha de un producto y los habituales (R349): el servidor lo rechazaría.
- **Invitar** ya no afirma que la persona esté en la familia, porque el servidor no lo dice a propósito. El error tampoco dice que no exista, y junto al correo se avisa de que hace falta tener cuenta.
- **R371, decidido así:** si otra persona quita todos los pasos de la receta que se está cocinando, quien cocina acaba con los que tenía; al salir del modo cocina ya no están. Quitárselos a medio cocinar sería peor, y no se distingue de una descarga a medias.
- **R372:** la prueba que recorre las recetas de hasta tres pasos dice ahora lo que cubre, y mezcla los tres textos (1.870.176 cambios, sin repetidos).
- **Ronda 1 (Codex y Antigravity), sobre `dff8166`:** los dos piden cambios ([Codex](docs/operations/validation/feat-2026-12-31-borrados-y-formularios/codex.md), [Antigravity](docs/operations/validation/feat-2026-12-31-borrados-y-formularios/antigravity.md)). Corregido todo, también lo aplazable:
  - **R373 (Alta):** si un aviso no tenía sitio, guardar un mensaje editado se quedaba esperando. Ahora se contesta al formulario antes de avisar.
  - **R374 (Alta), H296 y H297:** con la búsqueda abierta y una letra se podía empezar un formulario que los resultados borraban; con dos se cerraba lo de debajo; y desde «Editar receta» la receta ocupaba la pantalla por detrás. Ahora la búsqueda lo tapa sin desmontarlo.
  - **R375 y H298:** los campos se podían cambiar mientras se enviaban, y al terminar se perdía. Se bloquean, dicen «Enviando…» y un segundo toque no lo pide dos veces.
  - **R376:** un chat que tardaba en abrirse se abría al salir de Perfil y volver. **H299:** los cuatro diálogos del perfil se desplazan, y el motivo se ve con la letra grande.
  - **H295:** el error de invitar daba a entender si la cuenta existía. **H300:** lo que `CONTINUAR.md` contaba de más.
  - **R377 y H301:** al volver al texto de antes mientras se guardaba, no dejaba guardarlo. **R378 y H302:** los formularios de dos ventanas se mezclaban; e importaciones repetidas.
- **Ronda 2, sobre `23e5840`:** Codex pide cambios y Antigravity aprueba con reservas (los informes de arriba son ya los de esta ronda; los de la primera, en `git show 0f4914a7`). Corregido todo:
  - **R379 (Alta):** si la valoración de antes llegaba tarde, pisaba la que se estaba escribiendo o enviando. **R380 (Alta):** al alejarse de las valoraciones por la receta se perdían lo escrito y el envío. Lo escrito va ahora con la receta abierta (`RatingForm`, en `Preparation`).
  - **R381 y H303:** al pasar de una receta a otra, o de la búsqueda a otro apartado, la receta que se iba cambiaba las barras del sistema.
  - **R382:** si se salía de Perfil antes de la respuesta, el fallo al cambiar el nombre no se decía; ni el de la valoración, al salir de la receta.
  - **R383:** en el encargo se dijo que todas las pruebas nuevas fallaban con el código anterior; `elMotivoDeAntesSeVaAlVolverAEnviar` no: vigila una línea que ya estaba.
- **Validado sobre `047776c`:** piloto oficial con 753 pruebas de Android, 0 fallos; 110 errores a propósito de 110 detectados; escaneo con salida 0.
- **Residuos:** lo escrito en la barra de añadir de la compra se pierde al cambiar de apartado, no al mirar el Menú ni al buscar. Tampoco preguntan el nombre que se está cambiando en Perfil ni, al salir de la receta, la valoración a medias: son campos dentro de la pantalla, no formularios aparte (anterior). Si Android cierra la aplicación en segundo plano se pierde lo que hubiera a medias (anterior).
- **Para mirar en el emulador antes de publicar** (de la tarea anterior): un tirón que empieza con la cabecera a la vista lleva la lista unas tres veces más lejos que sin cabecera.
- **Sin probar:** teléfono real, TalkBack y versión de publicación. El recorrido en el emulador (Android 13) es del 24-12, antes de unirlo con el 3.1 y de H288, R329, R336, R337, R349 y lo corregido en la revisión.
- **Siguiente paso:** ronda 3 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
