Commit: e435823ae5be45f6e1c431d57ba2bc5e529a546f
Evidencia-SHA256: 2f32c86d3e483b3d93076c0f870b71dad69ac1ae8c58c0fea7104db381d3600d
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
> `[Modelo recomendado: Gemini 4 Neon · xhigh]`

## Resumen ejecutivo y dictamen

- **Qué impide aprobar:** **Nada.** Quedan cerrados los dos hallazgos pendientes de Antigravity (**H257** y **H258**) y los cuatro hallazgos de la ronda 2 de Codex (**R305**, **R306** en su escenario sobre el menú vigente, **R307** y **R308**), sin regresiones ni caminos nuevos por los que se muestren o cuenten datos de otra cuenta o familia. La tarea está en condiciones de aprobarse e integrarse tras el dictamen de Codex.
- **Qué puede ir a una tarea posterior (reservas no bloqueantes):**
  1. **H259 (Baja):** `SideMenu` no llama a `choices.hide()` al retirarse de la escena (`SideMenu.java:83-89`) ni cuando `MainWindow.showFamilies()` corta por sesión caducada (`MainWindow.java:388-391`), un caso borde residual cuando se revoca precisamente la *familia activa* con el selector desplegado (sin fuga de datos ni pérdida de información).
  2. Las limitaciones de validación ya declaradas en `HANDOFF.md` y el encargo (sin probar contra servidor real, sin lector de pantalla real, sin instalador empaquetado y sin recorrido automatizado propio para el servidor fijado por parámetro de arranque en `LoginView`, verificado por lectura directa).
  3. Lo ya aplazado al sprint 6.2 (`R295` y `R296`) y el alcance explícitamente no cubierto en `HANDOFF.md` (los demás repositorios, las lecturas de familia y las imágenes).

### Dictamen de H257, H258 y las correcciones de la ronda 2

| Hallazgo | Dictamen | Verificación en `e435823` |
|---|---|---|
| **H257** (Baja · Antigravity R2) | **Cerrado** | `MainWindow.SettingsCell.updateItem()` (`MainWindow.java:785-795`) limpia `setAccessibleText(null)` en celdas vacías y fija `setAccessibleText(page.title() + ", " + page.summary())` al pintar cada fila de `Perfil`. Verificado en `Cuenta9` (fallaba en `antes.txt`, pasa en `despues.txt`) y en la mutación `p6`. |
| **H258** (Baja · Antigravity R2) | **Cerrado** | `SideMenu.brand()` (`SideMenu.java:109-113`) añade `familyButton.disableProperty()` a `Bindings.createStringBinding(...)` y solo añade `". Cambiar de familia"` cuando `!familyButton.isDisable()`. Cubre los estados inicial, sin familia y con una sola familia; verificado en `Cuenta9` y mutación `p7`. |
| **R305** (Alta · Codex R2) | **Cerrado** | `PrivateUnread` (`PrivateUnread.java:16, 34-57`) separa `ours`, `foreign` y `unresolved`: `total()` solo suma `ours` y `unresolved`. `ConversationsView.updateUnread()` (`ConversationsView.java:203-221`) publica de inmediato `announceUnread()` (lo propio no espera a aclarar conversaciones desconocidas) y solo marca `unresolved(unknown)` en el `catch` si la consulta falla; un fallo tardío no revierte lo ya clasificado en `ours` ni en `foreign`. Una `loadList()` anterior con `known` previo ya no adelanta conversaciones aún en consulta. Verificado en `PrivateUnreadTest` (7 pruebas), `Cuenta9` y mutaciones `p1-p3`, `p8-p9`. |
| **R306** (Alta · Codex R2) | **Cerrado** *(con borde residual H259, Baja)* | `SideMenu` guarda `choices` como campo (`SideMenu.java:54`) y llama a `choices.hide()` antes de crear el nuevo `ContextMenu` en `showFamilies()` (`SideMenu.java:164-165`), tanto al sustituir la lista como al quedar vacía. Verificado en `Cuenta9` (dos recorridos con el menú desplegado) y mutación `p4`. Queda el borde menor cuando el propio `SideMenu` se sustituye sin pasar por `showFamilies()` (ver **H259**). |
| **R307** (Media · Codex R2) | **Cerrado** | `MainWindow.navigateTo()` (`MainWindow.java:494-516`) mantiene la actualización inmediata de `sideMenu.select(section)`, `tabs.show(view)` y `showUnseen()` (preservando R299) y mueve `seen(view, section)` (`MainWindow.java:277-282`) al callback `onShown` de `setCenterWithFade()` para `recipes`, `stock` y `notes`. Si la transición se cancela por otra navegación, búsqueda, cambio de familia o cierre de sesión (`stopCenterTransition()`), la novedad no se da por vista ni local ni en el servidor; al entrar con `pages.getCenter() == null` o con movimiento reducido, `onShown` sigue ejecutándose al instante. Verificado en `Cuenta9` y mutaciones `p5`, `p10`. |
| **R308** (Baja · Codex R2) | **Cerrado** | `recorridos/lanzadores/partir.mjs` está incluido en el paquete y documentado en `recorridos/LEEME.txt`, junto con los lanzadores (`vida3.sh`, `vida.sh`, `cuenta9.sh`, `todo.sh`) y el aviso de rutas locales. |
| **R298 (parámetro de arranque)** | **Conforme por análisis estático** | `LoginView.java:87-105` compara `ServerConfig.getBaseUrl()` con `ServerConfig.DEFAULT_API_BASE_URL` en todos los casos (preferencia o propiedad de sistema), oculta `serverLink` cuando la fila es visible y deja `serverUrlField` en solo lectura (`setEditable(!ServerConfig.hasSystemOverride())`) para conservar contraste. Falta recorrido automatizado propio para la variante por parámetro (aceptable para tarea posterior). |

### Revisión por punto del encargo

1. **Comprensión de los cambios y conformidad con `DESIGN.md` (`capturas/`):**
   - Lo cambiado en esta ronda es breve, claro y mantiene el estilo del módulo sin añadir complejidad innecesaria.
   - Inspeccionadas las 11 capturas de `capturas/`: `pizarra-light-members.png` y `pizarra-light-miembro1.png` han sido regeneradas y muestran ya el punto de presencia en línea en verde pizarra (`recetas-primary`, `#1F4A3C`), coherente con `style.css:832-834` y `DESIGN.md` §2 y §7, cerrando la observación factual de la ronda 2. El resto de capturas (`r61-punto` claro/oscuro, `r61-num`, `r61-larga`, `r61-vacia`, `r61-login` claro/oscuro, `dark-conversations`, `light-privado0`) se ajustan a `DESIGN.md` (regla del oro, pestañas en pizarra/menta sin oro, contraste de avisos sobre el apartado abierto, nombres largos en dos líneas, estado «Sin familia», dirección de servidor personalizada visible sin enlace de ocultación y foco visible).
2. **Aislamiento entre cuentas y familias:**
   - **Privados (`PrivateUnread` + `ConversationsView`):** Una conversación ajena nunca se cuenta mientras está en consulta; tampoco si una `loadList()` pedida antes termina mientras otra consulta sigue en vuelo; solo cuenta de forma conservadora si la consulta a `/conversations` falla por red, y se limpia en cuanto otra consulta o `loadList()` prospera. `ConversationsView.shutdown()` sigue anulando `onUnread`, y `announceUnread()` exige `scope.equals(context.getSession().scope())`. Las filas de `listView` proceden exclusivamente de `listConversations(scope)` de la familia activa.
   - **Novedades (`Unseen` + `MainWindow`):** Trasladar `seen(view, section)` a `onShown` no abre ningún cruce entre familias ni visitas: `doLogout()`, `showLogin()`, `showSearchResults()` y `switchActiveFamily()` (vía `showMain()` → `navigateTo("recipes")` → `setCenterWithFade()`) invocan `stopCenterTransition()`, impidiendo que un `seen()` pendiente de la familia o cuenta anterior llegue a ejecutarse.
   - **Selector de familias (`SideMenu` + `MainWindow`):** Las listas de familias que llegan tarde siguen filtradas por `sideMenu == asking && asked >= familiesShown`, los miembros por `asked == familiesShown`, y el desplegable se cierra en toda actualización de `showFamilies()`. El único borde no cubierto es **H259** (abajo), que no expone datos de otra familia ni de otra cuenta.
   - No se ha hallado ningún camino nuevo por el que se muestren o cuenten datos de otra cuenta o familia fuera de los límites ya documentados en `HANDOFF.md`.
3. **Coherencia de `HANDOFF.md` con el código y la evidencia:**
   - Exacta. `HANDOFF.md` actualiza con precisión el comportamiento de `PrivateUnread` («Mientras se pregunta no se cuenta, y si no se puede saber porque falla la red, sí: mejor avisar de más»), el resumen de las correcciones de la ronda 2 (`R305`–`R308`, `H257`, `H258`), las limitaciones de validación y el alcance no cubierto.
   - Todas las cifras contrastadas independientemente coinciden con `HANDOFF.md`: suma de `tests.txt` = **337 pruebas** (1 omitida en `TokenVaultTest`, 0 fallos o errores; +1 en `PrivateUnreadTest` respecto a la ronda 2), suma de `despues.txt` = **612 comprobaciones `BIEN`** (0 `MAL`; 596 + 16 de `Cuenta9`), `modelo.txt` = **300 000 secuencias** (0 mal), `mutaciones.txt` = **166/166 `cazado`** (+10 nuevas `p1`–`p10` y retirada justificada de `z10` en `mut61.mjs:72`) y `scan.txt` sin bloqueantes.

---

## Hallazgos

### H259 — `SideMenu` no cierra el desplegable de familias si el menú se retira de la escena sin pasar por `showFamilies()`
- **Severidad:** Baja *(introducido por este cambio — no impide aprobar; puede ir a una tarea posterior)*
- **Origen:** Introducido por este cambio (borde residual de la corrección de R306).
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/SideMenu.java:83-89` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:384-397`
- **Escenario concreto:**
  1. Ana pertenece a las familias A, B y C, tiene abierta A y despliega el selector de familias (`choices` muestra A, B y C).
  2. Mientras el desplegable sigue abierto, termina una recarga `loadFamily()` en curso que devuelve únicamente `[B, C]` porque Ana acaba de ser expulsada de la familia activa A.
  3. `MainWindow.showFamilies()` (`MainWindow.java:392-397`) calcula `active = B` (distinta de `scope.familyId()`), por lo que no llama a `asking.showFamilies(...)` (donde está `choices.hide()`); `afterDialog(...)` devuelve `false` (un `ContextMenu` es un `PopupWindow`, no un `Stage` modal) y se ejecuta `switchActiveFamily(B)` → `showMain()`.
  4. `showMain()` monta un `SideMenu` nuevo en `root.setLeft(sideMenu)` sin llamar a `closeOtherWindows()`. En el `SideMenu` retirado, el listener `sceneProperty().subscribe(...)` (`SideMenu.java:83-89`) detiene `clock.stop()` cuando `scene == null`, pero no llama a `choices.hide()`. Algo análogo ocurre si `MainWindow.showFamilies()` sale por sesión caducada (`MainWindow.java:388-391`) o si `refreshPersistedRole()` rehace la ventana con `showMain()` (`MainWindow.java:331`).
  5. *(Limitación declarada: no se ha ejecutado JavaFX en esta sesión para confirmar si OpenJFX cierra automáticamente un `ContextMenu` mostrado con `choices.show(familyButton, ...)` al retirar `familyButton` de la escena mientras el `Stage` sigue activo.)* Si no se oculta automáticamente, el desplegable anterior podría quedar visible sobre la familia B ofreciendo A; si Ana la eligiera, `switchActiveFamily(A)` cambiaría localmente el identificador en sesión (ya que `scope` ahora es B con el mismo `login`), pero sin fuga de datos: las cachés familiares ya se limpiaron, el servidor rechaza las peticiones de A con 403 y el `loadFamily()` inmediato de `showMain()` devuelve a B.
- **Propuesta mínima:** Llamar a `choices.hide();` junto a `clock.stop();` en la rama `scene == null` de `SideMenu.java:84-86` (y opcionalmente añadir un método paquete-privado `hideChoices()` o limpiar el menú cuando `showFamilies()` detecta sesión caducada en `MainWindow.java:388-391`).

---

## Validación ejecutada y no ejecutada

- **Ejecutada (en solo lectura, sobre los archivos de `C:/tmp/w8/.superpowers/revision-61r3/`):**
  - Revisión completa de `diff-correccion.patch` (217 líneas), `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`, `evidencia.json` (commit `e435823ae5be45f6e1c431d57ba2bc5e529a546f`, perfil `desktop`, `exit_code: 0`), `tests.txt` (suma independiente: 337 pruebas, 1 omitida, 0 fallos), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de prueba en `example.test`, 0 verificados), `recorridos/LEEME.txt`, `recorridos/antes.txt`, `recorridos/despues.txt` (suma independiente: 612 `BIEN`, 0 `MAL`), `recorridos/modelo.txt` (300 000 secuencias, 0 mal), `recorridos/mutaciones.txt` (166/166 `cazado`), `recorridos/programas/Cuenta9.java`, `recorridos/lanzadores/todo.sh`, `recorridos/lanzadores/vida3.sh`, `recorridos/lanzadores/vida.sh`, `recorridos/lanzadores/cuenta9.sh`, `recorridos/lanzadores/partir.mjs`, `recorridos/mutaciones/mut61.mjs` y `recorridos/mutaciones/m8tab.mjs`.
  - Lectura íntegra de los archivos fuente y de prueba implicados en `fuentes/`: `PrivateUnread.java`, `PrivateUnreadTest.java`, `ConversationsView.java`, `SideMenu.java`, `MainWindow.java`, `Unseen.java`, `UnseenTest.java`, `SectionTabs.java`, `Section.java`, `SyncText.java`, `AppSession.java`, `LoginView.java`, `ProfileView.java`, `ChatView.java`, `PrivateChatView.java`, `FamilyMembersView.java`, `GlobalSearchView.java`, `ExpiryNotificationService.java`, `ChatRepository.java`, `PrivateChatRepository.java`, `FamilyRepository.java`, `style.css` (sección de presencia), `HANDOFF.md` y `DESIGN.md`.
  - Inspección visual de las 11 capturas en `capturas/`: `pizarra-light-members.png` y `pizarra-light-miembro1.png` (en alta resolución, verificando el color verde pizarra en los puntos en línea), `pizarra-light-r61-punto.png`, `pizarra-light-r61-vacia.png`, `pizarra-light-r61-num.png`, `pizarra-light-r61-larga.png`, `pizarra-light-r61-login.png`, `pizarra-dark-r61-login.png`, `pizarra-dark-r61-punto.png`, `pizarra-dark-conversations.png` y `pizarra-light-privado0.png`.
- **No ejecutada:**
  - No se ejecutaron comandos (`mvn test`, escaneos de seguridad, recorridos JavaFX, mutaciones ni comprobaciones Git) por la restricción de solo lectura del encargo; los resultados de ejecución proceden de los registros generados por el implementador.
  - No se probó en vivo en JavaFX el comportamiento de `ContextMenu` al retirar su `ownerNode` de la escena (H259).
  - No se ha probado contra el servidor real, con un lector de pantalla real (NVDA/Narrador) ni en el instalador empaquetado (ya declarado en `HANDOFF.md`).
  - No se ejecutó comprobación OWASP automatizada (`/owasp` no disponible en este modo de solo lectura); la verificación de aislamiento entre cuentas/familias y destino de credenciales fue manual sobre el código fuente.

**Revisiones pendientes:** Codex (ronda 3, según `HANDOFF.md`).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
