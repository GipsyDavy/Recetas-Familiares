# Relevo operativo

**Tarea activa:** `feat-2026-12-31-borrados-y-formularios`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-31

## Retomar aquí

Rama `feat/borrados-y-formularios`, en el worktree `C:\tmp\w32`, desde `main` (`e0291bd`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 3.2 de la [hoja de ruta](docs/roadmap.md). Solo Android, sin migración: fusionarlo no despliega nada ni saca versión.
La tarea anterior, `fix-2026-12-31-cocina-sigue-el-paso`, está en `main` (PR 64); su relevo completo, en `git show e0291bdd:HANDOFF.md`.

- **Borrar:** una receta, una foto, una valoración, un producto o una nota preguntan siempre antes. Al cancelar tras deslizar, la tarjeta vuelve a su sitio.
- **Buscar:** se abre lo que se pulsa, aunque un filtro lo oculte en su lista. Al abrir la búsqueda ya se puede escribir, y «Atrás» la cierra antes que lo que haya debajo.
- **Formularios que esperan al servidor** (perfil y valoración): siguen abiertos hasta que responde y, si falla, dicen por qué junto al botón (`Sending`, `FormProblem`). Despensa y notas dicen también ahí el motivo (H150, H152).
- **Lo escrito no se pierde:**
  - En un formulario a medias, tocar otro apartado, el perfil o la búsqueda pregunta igual que «Atrás» (H288). Mientras se guarda una receta no se sale. Lo lleva `LeaveFormOnBack`, que se apunta en `LocalUnfinished`.
  - En Compra, al mirar el Menú (R329). En un mensaje que se está editando, si se escribe más mientras se guarda (R336). En Perfil, si un chat tarda en abrirse (R337).
- **Compra sin permiso:** si se deja de administrar la familia, se cierran las preguntas de borrar y renombrar una lista, la ficha de un producto y los habituales (R349): el servidor lo rechazaría.
- **Invitar** ya no afirma que la persona esté en la familia, porque el servidor no lo dice a propósito.
- **R371, decidido así:** si otra persona quita todos los pasos de la receta que se está cocinando, quien cocina acaba con los que tenía; al salir del modo cocina ya no están. Quitárselos a medio cocinar sería peor, y no se distingue de una descarga a medias.
- **R372:** la prueba que recorre las recetas de hasta tres pasos dice ahora lo que cubre, y mezcla los tres textos (1.870.176 cambios, sin repetidos).
- **Validado sobre `dff8166`:** piloto oficial con 735 pruebas de Android, 0 fallos; 65 errores a propósito de 65 detectados (tres, tras añadir dos pruebas que faltaban); escaneo con salida 0.
- **Residuos:** lo escrito en la barra de añadir de la compra se pierde al cambiar de apartado, no al mirar el Menú. Tampoco preguntan el nombre que se está cambiando en Perfil ni la valoración a medias: son campos dentro de la pantalla, no formularios aparte (anterior). Si Android cierra la aplicación en segundo plano se pierde lo que hubiera a medias (anterior).
- **Para mirar en el emulador antes de publicar** (de la tarea anterior): un tirón que empieza con la cabecera a la vista lleva la lista unas tres veces más lejos que sin cabecera.
- **Sin probar:** teléfono real, TalkBack y versión de publicación. El recorrido en el emulador (Android 13) es del 24-12, antes de unirlo con el 3.1 y de H288 y R349.
- **Siguiente paso:** ronda 1 de Codex y Antigravity. Con las dos favorables, abrir la PR y fusionar con la CI en verde.
- **Relevo completo, para cualquier agente** (los sprints que quedan, con su carpeta y su commit, y herramientas): en `.superpowers/encargos/` del checkout principal, `RELEVO-2026-12-25.md`. Solo está en este ordenador.
- **Autorizaciones:** la del 2026-12-22 para seguir en ausencia del usuario terminó el 2026-12-23, cuando volvió, y ese mismo día la reactivó con el mismo
  alcance: «vuelvo a no estar presente, activa otra vez los mismos permisos y autorizaciones que te di anteriormente durante la sesion». Hasta que avise de
  que ha vuelto se puede corregir, encargar revisiones, subir, fusionar, publicar y desplegar sin preguntar. Añadió: «cuando los revisores agotan sus rondas sin acuerdo, te
  utorizo a que tomes la decision mas optima y que de calidad al proyecto». En ese caso Claude Code elige entre una sucesora H y aceptar el riesgo, y lo
  deja por escrito. También autorizó ordenar las carpetas de trabajo. Firmar sigue siendo suyo.
  La reconfirmó el 2026-12-25, y otra vez al cerrar la sesión: al reanudar siguen las mismas, hasta que diga lo contrario. El 2026-12-24 decidió «Espera al 26»: no se despliega el servidor nuevo ni se generan versiones hasta que todo lo nuevo esté revisado.
