Commit: 408b80b29a783ebef6de7bfbb2bfa193d10f0859
Evidencia-SHA256: 17af9f15151d3386e36bc77086b5c38f8a38104e9c233c7c26ec1752c8b6a748
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
> `[Modelo recomendado: Gemini 4 Neon · xhigh]`

## Resumen ejecutivo y dictamen

- **Qué impide aprobar:** **Nada.** Quedan cerrados los siete hallazgos de la ronda 1 de Antigravity (**H250 a H256**), las cuatro notas menores anteriores al cambio y los hallazgos bloqueantes y secundarios de la ronda 1 de Codex (**R298 a R304**). No se han detectado regresiones ni caminos nuevos por los que se vea o cuente información de otra cuenta o familia.
- **Reservas (no impiden aprobar ni integrar; pueden ir a una tarea posterior):** dos hallazgos de severidad **Baja** en accesibilidad (**H257**, anterior a este cambio en `SettingsCell`, y **H258**, texto `". Cambiar de familia"` aún presente cuando `familyButton` está deshabilitado) y las limitaciones de validación ya declaradas en `HANDOFF.md` (sin probar con servidor real, lector de pantalla real ni instalador empaquetado).

### Dictamen de H250 a H256 y notas de la ronda 1

| Hallazgo | Dictamen | Verificación en `408b80b` |
|---|---|---|
| **H250** (Alta · bloqueante R1 / R299) | **Cerrado** | `MainWindow.navigateTo()` (`MainWindow.java:487-489`) llama siempre a `showUnseen()`, que actualiza `sideMenu` y `tabs` con el `Unseen` vigente; `SectionTabs.show(String)` ya no omite el refresco cuando conserva botones de una visita anterior. Al entrar en otra cuenta o cambiar de familia, `navigateTo("recipes")` limpia de inmediato los textos de `tabs`. Cubierto en `Cuenta8` (`R299` con `/activity` retenida). |
| **H251** (Media) | **Cerrado** | `SideMenu.select()` (`SideMenu.java:136-142`) propaga `:current` también a `marks`; `style.css:216-217` aplica pastilla en pizarra (`.side-mark:current`) y punto en tinta (`.side-mark:current:news`) sobre el oro activo. Verificado en `StylesTest` (4,5:1 en los 34 archivos de tema), `Cuenta8` (`readable()`) y capturas `pizarra-light-r61-punto.png`, `pizarra-dark-r61-punto.png` y `pizarra-light-r61-num.png`. |
| **H252** (Media · bloqueante R1) | **Cerrado** | `Unseen.spoken(view, title)` (`Unseen.java:51-53`) y `SectionTabs.show(Unseen)` (`SectionTabs.java:45-50`) fijan `accessibleText` en palabras (con la cifra exacta incluso cuando la pastilla visual abrevia `9+`). Cubierto en `UnseenTest` y `Cuenta8`. |
| **H253** (Media) | **Cerrado** | `MemberCell` (`FamilyMembersView.java:742-763`) y `ConversationCell` (`ConversationsView.java:259-295`) fijan y limpian `setAccessibleText` en la propia `ListCell` (con recuento de no leídos antes del avance en `Privados` y presencia actualizada en `Miembros`); `SideMenu` enlaza `familyButton.accessibleTextProperty()` (`SideMenu.java:109-112`) y añade `", apartado abierto"` al botón activo (`SideMenu.java:149-150`); `style.css:159-183` añade `:focus-visible` en `.login-button`, `.login-toggle-btn` y `.login-mode-switch`. Verificado en `Cuenta8` y en `pizarra-light-r61-login.png` / `pizarra-dark-r61-login.png`. |
| **H254** (Media) | **Cerrado** | `ConversationsView.loadList()` (`ConversationsView.java:108-126`) toma `Set<String> known = privateUnread.conversations()` antes de consultar el servidor y llama a `listed(known, conversations)` al recibir la respuesta. Como `PrivateUnread.update()` sustituye `unread` mediante `Map.copyOf(...)` (`PrivateUnread.java:21`), `known` es una instantánea inmutable y no clasifica como ajenas conversaciones nuevas llegadas durante la petición. Cubierto en `PrivateUnreadTest` y `Cuenta8`. |
| **H255** (Baja / R301, R303) | **Cerrado** | `syncLine` usa `setWrapText(true)` y `setMinHeight(Region.USE_PREF_SIZE)` (`SideMenu.java:74-75`) y `"No se ha podido sincronizar"` cabe en dos líneas sin recorte (`pizarra-light-r61-punto.png`, `pizarra-dark-r61-punto.png`, `Cuenta8`). `MainWindow.loadFamily()` (`MainWindow.java:355-357, 387`) protege `asking.showMembers(members)` con `asked == familiesShown` y procesa listas vacías mostrando `"Sin familia"`, sin miembros ni flecha y con el botón deshabilitado (`SideMenu.java:155-163`, `pizarra-light-r61-vacia.png`). Además, `familyName.setMaxHeight(70)` (`SideMenu.java:94`) corrige el corte de nombres de dos líneas (`pizarra-light-r61-larga.png`). |
| **H256** (Media · anterior / R302) | **Cerrado** | `Unseen` (`Unseen.java:16-36, 70-74`) separa `atEntry`, `activity` y `opened`, sumando lo inicial y lo recibido en directo y apagando lo inicial en cuanto se abre la vista; `loadInitialActivity()` (`MainWindow.java:258, 266-269`) escribe sobre el `Unseen` capturado al lanzar la petición (`asking`), evitando que una respuesta tardía marque otra cuenta o familia y sin riesgo de `NullPointerException` tras salir (`showUnseen()` comprueba `sideMenu != null`). Cubierto en `UnseenTest` y `Cuenta8`. |
| **Notas menores R1** | **Cerradas** | Muestra de `Apariencia` actualizada a `"Recetas"` / `"Planificar"` en `recetas-active` (`MainWindow.java:1262-1265`, `style.css:1150-1156`); ayuda de `Privados` corregida a *"El número en la lista..."* (`HelpContent.java:82`); búsqueda global actualizada a `"📦  Despensa"` (`GlobalSearchView.java:80`); `.presence-dot-online` usa `recetas-primary` (`style.css:833`). |

### Dictamen por punto del encargo

1. **Comprensión de los cambios y textos:** Todo lo añadido es legible, sobrio y coherente con el resto del escritorio. `LoginView` (`LoginView.java:93-105`) muestra siempre la dirección del servidor cuando difiere de la predeterminada (incluido el caso fijado por parámetro de arranque, en solo lectura para mantener el contraste) y oculta `"Cambiar de servidor"` en cuanto el campo es visible, cerrando R298 con un comportamiento claro. `"Sin familia"` y `"No se ha podido sincronizar"` se leen completos.
2. **Conformidad con `DESIGN.md` y capturas (`capturas/`):** Verificado visualmente en las 11 capturas aportadas:
   - `pizarra-light-r61-punto.png`, `pizarra-dark-r61-punto.png` y `pizarra-light-r61-num.png`: punto en tinta sobre oro y pastilla en pizarra sobre oro con alto contraste; `No se ha podido sincronizar` en dos líneas limpias; pestañas en botón partido (pizarra de día, menta de noche, sin oro).
   - `pizarra-light-r61-larga.png` y `pizarra-light-r61-vacia.png`: nombre de familia de dos líneas entero (`Los García / Fernández de ...`) y estado `"Sin familia"` sin recuento ni flecha.
   - `pizarra-light-r61-login.png` y `pizarra-dark-r61-login.png`: pizarra con marco a la izquierda y formulario en papel/panel a la derecha, dirección personalizada visible sin enlace para ocultarla y anillo `:focus-visible` nítido en `Iniciar sesión` tanto de día como de noche.
   - `pizarra-dark-conversations.png`, `pizarra-light-privado0.png`, `pizarra-light-members.png` y `pizarra-light-miembro1.png`: coherentes con `DESIGN.md` §7. *Observación factual:* `pizarra-light-members.png` y `pizarra-light-miembro1.png` conservan el punto verde `#22C55E` de la ronda 1 (no se regeneraron tras el cambio de CSS), aunque en `style.css:833` del commit `408b80b` sí consta ya `-fx-fill: recetas-primary;`.
3. **Teclado y lector de pantalla:** Mejora sustancial respecto a la ronda 1: todas las pestañas de `SectionTabs`, los apartados y la familia de `SideMenu`, las filas de `Miembros` y `Privados`, y los tres botones de `LoginView` (más el traspaso de foco a `serverUrlField` al pulsar `"Cambiar de servidor"`) están cubiertos en código y en `Cuenta8`. Quedan solo dos detalles menores no bloqueantes (H257 anterior al cambio y H258).
4. **Aislamiento entre cuentas y familias:** Revisados `MainWindow`, `SideMenu`, `SectionTabs`, `Unseen`, `PrivateUnread`, `ConversationsView`, `ChatView`, `PrivateChatView`, `FamilyMembersView`, `ProfileView`, `LoginView`, `AppSession`, `ChatRepository` y `PrivateChatRepository`:
   - `ConversationsView.shutdown()` (`ConversationsView.java:244`) anula `onUnread` además de conservar la guarda de `scope`, cerrando R300 en el regreso `A → B → A` (tanto en éxito como en error).
   - `loadInitialActivity()` aísla la escritura sobre el `Unseen` local de la visita (`asking`), y `navigateTo()` refresca siempre `SideMenu` y `SectionTabs`.
   - `loadFamily()` y `showFamilies()` preservan `sideMenu == asking`, `asked >= familiesShown`, `asked == familiesShown` para `showMembers`, y `isCurrent(scope)` (si un `loadStats` antiguo termina tras crear otro `SideMenu`, solo tocaría el `asking` ya desacoplado de la escena).
   - No se ha hallado ningún camino nuevo por el que se muestren o cuenten datos de otra cuenta o familia, más allá del alcance explícitamente excluido y documentado en `HANDOFF.md:36-38` (lecturas de familia y repositorios que toman sesión al iniciar la petición, e imágenes).
5. **Coincidencia de `HANDOFF.md` con el código y la evidencia:** Exacta. Las dos discrepancias señaladas en la ronda 1 han desaparecido: `SectionTabs` anuncia ya las novedades con palabras (`HANDOFF.md:16`) y no conserva avisos de visitas anteriores (`HANDOFF.md:19-20`). Todas las cifras verificadas coinciden exactamente con los registros adjuntos: suma independiente de `tests.txt` = 336 pruebas (1 omitida en `TokenVaultTest`, 0 fallos/errores), `despues.txt` = 596 comprobaciones `BIEN` (0 `MAL`), `modelo.txt` = 300 000 secuencias (0 mal), `mutaciones.txt` = 157/157 `cazado` con su comprobación concreta y `scan.txt` sin bloqueantes.

---

## Hallazgos

### H257 — `SettingsCell` en `Perfil` no fija `accessibleText` en la propia `ListCell`
- **Severidad:** Baja *(anterior a este cambio — no impide aprobar; puede ir a una tarea posterior)*
- **Origen:** Anterior a este cambio (`SettingsCell` ya existía en `fad0ffb`, aunque este cambio promueve `Perfil` a uno de los cinco apartados del menú lateral y añade `Ayuda` y `Cerrar sesión` en esa columna).
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:787-809`
- **Escenario concreto:**
  1. Una persona que usa lector de pantalla abre `Perfil` y recorre con las flechas la lista `Tu cuenta y los ajustes` (`Tu cuenta`, `Apariencia`, `Servidor`, `Acerca de`, `Diagnóstico`).
  2. `SettingsCell.updateItem` ejecuta `setText(null)` y `setGraphic(row)` sin llamar a `setAccessibleText(...)` en la propia `ListCell` (ni limpiarlo cuando `empty`), el mismo patrón que se corrigió en `MemberCell` y `ConversationCell` en H253.
  3. El lector de pantalla no recibe el título ni el resumen al moverse por las filas del `ListView`.
- **Propuesta mínima:** En `SettingsCell.updateItem`, añadir `setAccessibleText(null);` en la rama vacía y `setAccessibleText(page.title() + ", " + page.summary());` al pintar una ficha.

### H258 — `SideMenu.familyButton` anuncia «Cambiar de familia» incluso cuando está deshabilitado
- **Severidad:** Baja *(introducido por este cambio — no impide aprobar; puede ir a una tarea posterior)*
- **Origen:** Introducido por este cambio.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/SideMenu.java:109-112, 162`
- **Escenario concreto:**
  1. La cuenta pertenece a una sola familia (`Los García`, 2 miembros) o a ninguna (`Sin familia`). `familyButton` queda deshabilitado (`families.size() < 2`), por lo que el tabulador lo omite.
  2. Si un lector de pantalla inspecciona el control en modo exploración, su `accessibleText` sigue devolviendo `"Los García, 2 miembros. Cambiar de familia"` o `"Sin familia. Cambiar de familia"`, anunciando una acción que no está disponible.
- **Propuesta mínima:** Añadir `familyButton.disableProperty()` a las dependencias de `Bindings.createStringBinding(...)` y concatenar `". Cambiar de familia"` únicamente cuando `!familyButton.isDisable()`.

---

## Validación ejecutada y no ejecutada

- **Ejecutada (en solo lectura, sobre los archivos de `C:/tmp/w8/.superpowers/revision-61r2/`):**
  - Revisión completa de `diff-correccion.patch` (619 líneas), las secciones relevantes de `diff-tarea.patch` (incluyendo `MainWindow.java`, `LoginView.java`, `FamilyMembersView.java` y `Pizarra.java`), `log.txt`, `evidencia.json` (commit `408b80b29a783ebef6de7bfbb2bfa193d10f0859`, `exit_code: 0`), `tests.txt` (suma independiente: 336 pruebas, 1 omitida, 0 fallos), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas en `example.test`), `recorridos/LEEME.txt`, `recorridos/antes.txt`, `recorridos/despues.txt` (suma independiente: 596 `BIEN`, 0 `MAL`), `recorridos/modelo.txt` (300 000 secuencias, 0 mal), `recorridos/mutaciones.txt` (157/157 `cazado`), `recorridos/programas/Cuenta8.java`, `recorridos/lanzadores/todo.sh`, `recorridos/lanzadores/par.sh`, `recorridos/mutaciones/mut61.mjs`, `recorridos/mutaciones/m59tab.mjs`, `recorridos/mutaciones/m8tab.mjs` y `recorridos/modelo/Sim.java`.
  - Lectura íntegra de los archivos fuente y de prueba modificados y sus dependencias directas en `fuentes/`: `MainWindow.java`, `SideMenu.java`, `SectionTabs.java`, `Section.java`, `Unseen.java`, `PrivateUnread.java`, `SyncText.java`, `ConversationsView.java`, `FamilyMembersView.java`, `LoginView.java`, `ProfileView.java`, `ChatView.java`, `PrivateChatView.java`, `ChatSheet.java`, `Pizarra.java`, `HelpContent.java`, `GlobalSearchView.java`, `OnboardingDialog.java`, `ExpiryNotificationService.java`, `AppSession.java`, `ChatLog.java`, `ChatRepository.java`, `PrivateChatRepository.java`, `FamilyRepository.java`, `SyncRepository.java`, `ChatSocket.java`, `UserText.java`, `ThemeManager.java`, `style.css`, `HelpContentTest.java`, `StylesTest.java`, `PrivateUnreadTest.java`, `UnseenTest.java`, `SectionTest.java`, `SyncTextTest.java`, `HANDOFF.md`, `DESIGN.md` y `roadmap.md`.
  - Inspección visual en alta resolución de las 11 capturas de `capturas/`: `pizarra-light-r61-punto.png`, `pizarra-light-r61-num.png`, `pizarra-light-r61-larga.png`, `pizarra-light-r61-vacia.png`, `pizarra-light-r61-login.png`, `pizarra-dark-r61-login.png`, `pizarra-dark-r61-punto.png`, `pizarra-light-members.png`, `pizarra-light-miembro1.png`, `pizarra-dark-conversations.png` y `pizarra-light-privado0.png`.
- **No ejecutada:**
  - No se ejecutaron comandos (`mvn test`, escaneos de seguridad, recorridos JavaFX ni mutaciones) por la restricción de solo lectura del encargo; los resultados de ejecución proceden de los registros generados por el implementador.
  - No se ha probado contra el servidor real, con un lector de pantalla real (NVDA/Narrador) ni en el instalador empaquetado (ya declarado en `HANDOFF.md`).
  - No se ha comprobado con herramientas automáticas de cumplimiento OWASP (`owasp-compliance-checker` no ejecutado en este modo de solo lectura); la comprobación de aislamiento de sesión, destino de credenciales y respuestas asíncronas fue manual sobre el código fuente.

**Revisiones pendientes:** Codex (ronda 2, según `HANDOFF.md`).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
