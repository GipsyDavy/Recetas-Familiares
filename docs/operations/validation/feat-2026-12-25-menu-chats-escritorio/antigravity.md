Commit: 3ea63fd0897d5115f6a64f44f0c95121fee89e3b
Evidencia-SHA256: c9eb2806ce20a7410716085b460dbf9238c7b2e8556847c048015329d0c6ca2e
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
> `[Modelo recomendado: Gemini 4 Neon · xhigh]`

## Resumen ejecutivo y dictamen por ámbito

- **Qué impide aprobar:** **H250** (Alta, fuga de contadores/novedades de la familia o cuenta anterior en `SectionTabs`) y **H252** (Media, las pestañas de `SectionTabs` no exponen los avisos con palabras al lector de pantalla, contradiciendo `HANDOFF.md` y `DESIGN.md`). Ya que se abre corrección, conviene cerrar en la misma ronda **H251** (punto de novedades invisible 1:1 sobre el apartado activo) y **H253** (regresión de lector de pantalla en las fichas de `Miembros` y `Privados`, botón de cambio de familia y foco de teclado en `LoginView`), todos de cambio mínimo.
- **Qué puede ir a una tarea posterior (no impide aprobar):** **H254** (Media, recuperación de R289 al abrir/actualizar `Privados` tras un fallo previo de red), **H255** (Baja, recorte de «No se ha podido sincronizar» en 236 px, guarda de orden en `showMembers` y lista de familias vacía), **H256** (Media, anterior al cambio: puntos de novedades iniciales que no se apagan al entrar en Despensa o Notas) y las cuatro notas menores anteriores al cambio al final del informe.

### Dictamen por punto del encargo

1. **¿Encuentra la familia todo lo que había con cinco apartados?** Sí. Las catorce entradas anteriores se redistribuyen sin perder ninguna función: `Recetas` pasa a ser la entrada y conserva «Hoy» (menú del día y caducidades); `Planificar` agrupa `Menú` y `Compra`; `Despensa` sustituye a `Stock`; `Familia` reúne `Chat`, `Privados`, `Notas` y `Miembros` recordando la última pestaña visitada; `Perfil` abre en `Tu cuenta` e integra `Apariencia`, `Servidor` y `Diagnóstico` (administradores), `Acerca de`, `Ayuda` y `Cerrar sesión`; `Salir` se retira según lo pedido. La búsqueda (`Ctrl+F`), el cambio de familia (pulsando su nombre arriba cuando hay varias) y la sincronización manual (línea inferior) siguen visibles en todo momento. *Observación menor:* al desaparecer la tarjeta de usuario de la barra lateral, en un ordenador compartido ya no se ve de un vistazo qué cuenta está abierta hasta abrir `Perfil` (coherente con `DESIGN.md`).
2. **¿Se entienden los textos?** En general, sí: son claros, en español natural y sin jerga. `HelpContent`, `OnboardingDialog` y `ExpiryNotificationService` actualizan las referencias a `Inicio`, `Ajustes`, `Stock` y `«Sincronizar»` (`HelpContentTest` lo cubre). Quedan detalles menores: `"No se ha podido sincronizar"` es demasiado largo para `236 px` sin ajuste de línea (H255) y persisten dos textos anteriores (`"Inicio"` en la vista previa de `Apariencia` y `"El punto en la lista..."` en la ayuda de `Privados`).
3. **¿Siguen las pantallas `DESIGN.md` (incluido `capturas/`)?** Mayormente sí. En `pizarra-light-chat.png`, `pizarra-dark-chat.png`, `pizarra-dark-conversations.png` y `pizarra-light-members.png` se verifica el reparto pizarra/papel, el oro de tiza solo para el apartado activo en el menú lateral, las pestañas en botón partido (en pizarra de día y menta de noche, sin oro), mensajes ajenos en papel con iniciales/nombre solo al inicio de turno, mensajes propios en pizarra con `···` a la izquierda y fotos que reservan sitio sin distorsión, la pizarra `«¿Con quién hablamos?»` en `Privados`, y `Miembros` en fichas con ficha de persona sobre papel y presencia con palabras y punto relleno/hueco. **Excepción introducida:** el punto de novedades `.side-mark:news` sobre el apartado `:current` rompe la regla de contraste 4,5:1 de `DESIGN.md` §2 al quedar oro sobre oro (H251), y las pestañas no cumplen la accesibilidad hablada de `DESIGN.md` §7 (H252).
4. **Teclado y lector de pantalla:** Mejora en `LoginView` (vuelven al foco el ojo de contraseña y «¿Has olvidado tu contraseña?», con `labelFor` y `accessibleText`), en `SideMenu` (apartados con `Unseen.spoken`) y en `ChatSheet` (botones `···` con nombre accesible y tooltip). Sin embargo, quedan regresiones concretas: falta `accessibleText` en `SectionTabs` (H252), en las `ListCell` de `Miembros` (regresión respecto al `TableView` anterior) y `Privados`, y el nombre de la familia activa en `SideMenu.familyButton`, además de faltar foco visible `:focus-visible` en los botones de `LoginView` (H253).
5. **Aislamiento entre familias y cuentas:** Se conservan correctamente `scope`, `MainWindow.visit`, la retirada inmediata de la pantalla al cambiar de familia (`pages.setCenter(null)`), el cierre de vistas/ventanas y `sideMenu = null` al salir, así como R267, R268, R269 y R270. **Fuga detectada:** `SectionTabs` no se reinicia ni refresca sus textos al volver a `Familia` tras cambiar de familia o de cuenta, pudiendo mostrar contadores de privados y novedades de otra familia o persona (H250).
6. **Dictamen de R289, R294 y R297:**
   - **R289 (`PrivateUnread` + `ConversationsView.updateUnread`):** Resuelve el caso principal sin cambiar el servidor: filtra los avisos de conversaciones ajenas a la familia abierta, consulta cada conversación desconocida una vez, no mezcla familias al cambiar (por `scope.equals(...)` y `PrivateUnread` nuevo por familia) y cuenta si falla la red. Queda un hueco de recuperación (H254): tras un fallo puntual de red que enciende el contador de una conversación ajena, abrir o actualizar `Privados` (`loadList`) no reconcilia `PrivateUnread` y deja ese contador colgado.
   - **R294 (`FamilyMembersView.onCreateFamily`):** Correcto (`FamilyMembersView.java:360` comprueba `context.getSession().isCurrent(scope)` antes de invocar `onFamiliesChanged`, permitiendo recargar en otra familia de la misma persona y evitando hacerlo tras salir o entrar otra).
   - **R297 (`MainWindow.loadFamily`):** Correcto (`MainWindow.java:355-361` deja intacto el botón y la lista previa de familias ante un fallo de recarga, y avisa de sesión caducada si `!isLoggedIn()`). Solo faltan el filtro de orden para `showMembers` y el caso de lista vacía (H255).
7. **¿Dice `HANDOFF.md` lo que hace el código?** Casi todo coincide con exactitud (cifras de validación 332/1, 545 recorridos, 300 000 secuencias, 133/133 mutaciones, escaneo limpio, residuos y cobertura de R267–R270/R289/R294/R297). **Dos discrepancias:**
   - `HANDOFF.md:16` afirma que las novedades llevan palabras para el lector de pantalla «en el apartado y en su pestaña», pero `SectionTabs.java:45-50` no establece `accessibleText` (H252).
   - `HANDOFF.md:19-20` indica que el menú se rehace por cuenta y familia y no arrastra estado anterior, pero `SectionTabs` (`MainWindow.java:73`) es único para toda la ventana y conserva las etiquetas con avisos anteriores (H250).

---

## Hallazgos

### H250 — `SectionTabs` conserva y muestra avisos de la familia o la cuenta anterior
- **Severidad:** Alta *(impide aprobar)*
- **Origen:** Introducido por este cambio.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:73, 233-240` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/SectionTabs.java:32-43`
- **Escenario concreto:**
  1. Ana entra en la Familia A, abre `Familia` (lo que guarda en el mapa `SectionTabs.tabs` los `ToggleButton` de `chat`, `conversations`, `notes` y `members`) y recibe mensajes privados sin leer o novedades en Notas: las pestañas quedan rotuladas `"Privados  3"` y `"Notas  ●"`.
  2. Ana cambia a la Familia B —o cierra sesión y entra Berta en el mismo equipo— estando sin conexión, o con `/activity` fallando o aún sin responder (`loadInitialActivity()` corre en segundo plano y silencia `ApiException`). En `MainWindow.showMain()` se crea `unseen = new Unseen()` y se navega a `"recipes"`; como `Section.RECIPES` solo tiene una vista, `SectionTabs.show("recipes", unseen)` sale en la línea 36 sin limpiar ni actualizar `tabs`.
  3. Al pulsar `Familia`, `SectionTabs.show("chat", unseen)` comprueba `if (!tabs.containsKey("chat"))`: al ser `false` (sigue el mapa de Familia A / Ana), omite `build(views)` y **omite `show(unseen)`**. En Familia B o en la cuenta de Berta aparecen `"Privados  3"` y `"Notas  ●"` procedentes de la familia o cuenta anterior.
- **Propuesta mínima:**
  1. En `SectionTabs.show(String view, Unseen unseen)`, sacar `show(unseen);` fuera del `if (!tabs.containsKey(view))` para refrescar siempre los textos con el `Unseen` vigente.
  2. Recrear `SectionTabs` en `MainWindow.showMain()` (igual que `SideMenu`) o añadir un `reset()` llamado en `showMain()` y `showLogin()` que vacíe `tabs` y sus hijos.
  3. Añadir comprobación en los recorridos (y prueba unitaria si procede) de cambio de familia/cuenta con `/activity` fallando tras haber abierto `Familia` con avisos.

### H251 — El punto de novedades del menú lateral es invisible sobre el apartado activo (contraste 1:1)
- **Severidad:** Media *(recomendado corregir en esta ronda)*
- **Origen:** Introducido por este cambio.
- **Ubicación:** `desktop/src/main/resources/style.css:198, 200-202` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/SideMenu.java:129-131`
- **Escenario concreto:**
  1. La persona está en `Familia > Chat` o `Familia > Miembros` (sin mensajes sin leer): el botón `Familia` tiene pseudoclase `:current`, con fondo `recetas-active` (`#F2C14E` en Pizarra).
  2. Otro miembro crea o edita una nota: `SideMenu.show(unseen)` escribe `"●"` en `mark` y activa la pseudoclase `:news`.
  3. `.side-mark:news` aplica `-fx-background-color: transparent` y `-fx-text-fill: recetas-active` directamente encima del fondo `recetas-active`: contraste 1,00:1, el punto es completamente invisible en los diecisiete temas (incumple `DESIGN.md` §2). En el mismo estado con contador numérico (`.side-mark` sobre `:current`), la pastilla clara `recetas-sidebar-active` sobre oro también tiene borde poco diferenciado.
- **Propuesta mínima:** En `SideMenu.select(Section)`, propagar `CURRENT` también a `marks.get(section)` y añadir en `style.css`:
  ```css
  .side-mark:current { -fx-background-color: recetas-sidebar-bg; -fx-text-fill: recetas-sidebar-active; }
  .side-mark:current:news { -fx-background-color: transparent; -fx-text-fill: recetas-on-active; }
  ```

### H252 — Las pestañas de `SectionTabs` no exponen los avisos con palabras al lector de pantalla (contradice `HANDOFF.md` y `DESIGN.md`)
- **Severidad:** Media *(impide aprobar por contradicción directa con `HANDOFF.md` y `DESIGN.md` §7)*
- **Origen:** Introducido por este cambio.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/SectionTabs.java:45-50`, `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/state/Unseen.java:33-40`, `HANDOFF.md:16` y `DESIGN.md:148`
- **Escenario concreto:**
  1. Hay 3 mensajes sin leer en `Privados` y novedades en `Notas`.
  2. En el menú lateral (`SideMenu.java:138`), el lector de pantalla oye `"Familia, 3 mensajes sin leer"`.
  3. Al tabular a las pestañas superiores de `Familia`, `SectionTabs.show(Unseen)` solo fija `tab.setText(...)` (`"Privados  3"`, `"Privados  9+"`, `"Notas  ●"`) sin llamar a `tab.setAccessibleText(...)`. El lector lee `"Notas círculo negro"` / `"Notas"` y `"Privados 9 más"` sin explicar qué significa la marca, contradiciendo lo documentado en `DESIGN.md:148` y `HANDOFF.md:16`.
- **Propuesta mínima:** Añadir `Unseen.spoken(String view, String title)` (análogo a `spoken(Section)`) y llamar a `tab.setAccessibleText(unseen.spoken(view, TITLES.get(view)))` dentro de `SectionTabs.show(Unseen)`, cubriéndolo en `UnseenTest`.

### H253 — Regresiones de accesibilidad para lector de pantalla y foco de teclado en `Miembros`, `Privados`, `SideMenu` y `LoginView`
- **Severidad:** Media *(recomendado corregir en esta ronda)*
- **Origen:** Introducido por este cambio.
- **Ubicación:**
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/FamilyMembersView.java:740-764` (`MemberCell`)
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ConversationsView.java:250-284` (`ConversationCell`)
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/SideMenu.java:104, 129-131, 143-162`
  - `desktop/src/main/resources/style.css:130-168` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/LoginView.java:125-129`
- **Escenario concreto:**
  1. **Listas con lector de pantalla:** al sustituir la tabla de `Miembros` por un `ListView` con `MemberCell`, la celda pone `setText(null)` y `setGraphic(card)` sin llamar a `setAccessibleText(...)` en la propia `ListCell` (ponerlo en `Circle dot` dentro del gráfico no se anuncia al moverse con flechas en un `ListView` de JavaFX; compárese con `RecipeListView.java:540`). Ocurre igual en `ConversationsView.ConversationCell` (`setText(null)` y `accessibleText` solo en `mark`). Un usuario de lector de pantalla que recorre `Miembros` o `Privados` con el teclado no oye el nombre, el rol, el estado en línea ni los mensajes sin leer de cada fila.
  2. **Selector de familia y apartado actual en `SideMenu`:** `familyButton` tiene texto vacío y `setAccessibleText("Cambiar de familia")` fijo (`SideMenu.java:104`); al enfocarlo con Tab no anuncia qué familia está abierta ni cuántos miembros tiene. Asimismo, `SideMenu.select(Section)` solo aplica la pseudoclase visual `:current` a un `Button`, sin anunciar al lector cuál es el apartado actual.
  3. **Foco invisible en `LoginView`:** este cambio hace navegable con Tab el botón de mostrar/ocultar contraseña (al retirar `setFocusTraversable(false)`), pero `.login-toggle-btn`, `.login-button` y `.login-mode-switch` sobrescriben `-fx-background-color` / `-fx-border-color` sin regla `:focus-visible` (y `.root` fija `-fx-faint-focus-color: transparent`), por lo que el foco desaparece visualmente al pasar por esos tres controles.
- **Propuesta mínima:**
  - En `MemberCell.updateItem` y `ConversationCell.updateItem`, llamar a `setAccessibleText(...)` en la propia `ListCell` (nombre, rol y presencia en `Miembros`; interlocutor, avance y no leídos en `Privados`, y `null` cuando `empty`).
  - En `SideMenu`, actualizar `familyButton.setAccessibleText(...)` al recibir familia y recuento (p. ej. `"Los García, 4 miembros. Cambiar de familia"`) e incluir estado actual en el texto accesible del apartado elegido (o añadir `", apartado actual"` cuando coincida con la selección).
  - En `style.css`, añadir `:focus-visible` con `-fx-border-color: recetas-focus-border` (y `-fx-border-width: 2; -fx-border-radius: ...`) a `.login-toggle-btn`, `.login-button` y `.login-mode-switch`.

### H254 — R289: un contador fantasma de otra familia tras un fallo de red no se limpia al abrir o actualizar `Privados`
- **Severidad:** Media *(puede ir a una tarea posterior, o cerrarse en esta ronda)*
- **Origen:** Introducido por este cambio.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ConversationsView.java:107-131, 199-219` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/state/PrivateUnread.java:14-32`
- **Escenario concreto:**
  1. Ana está en Familia A y llega un aviso de mensaje privado para una conversación `c-B` de Familia B.
  2. La petición `listConversations(scope)` lanzada por `updateUnread` falla por un corte breve de red. Como es deseado, el `catch` llama a `announceUnread()` y aparece un `1` en `Familia` y en `Privados`.
  3. Vuelve la red y Ana entra en `Familia > Privados` (o pulsa `Actualizar`). `loadList()` obtiene con éxito la lista de conversaciones de Familia A y muestra que ninguna tiene mensajes sin leer.
  4. Como `loadList()` no entrega esos identificadores a `privateUnread` ni llama a `announceUnread()`, el `1` de Familia B queda atascado en `Familia` y en la pestaña `Privados` hasta que llegue otro aviso de bandeja o se cambie de familia.
- **Propuesta mínima:** Añadir en `PrivateUnread` un método de reconciliación con la lista recién cargada de la familia (que marque como `ours` las devueltas y como `foreign` las que ya estaban en `unread` antes de esa petición y no aparecieron) e invocarlo desde `ConversationsView.loadList()` seguido de `announceUnread()`.

### H255 — Truncado de «No se ha podido sincronizar» en `SideMenu`, orden en `showMembers` y lista de familias vacía
- **Severidad:** Baja *(puede ir a una tarea posterior)*
- **Origen:** Introducido por este cambio.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/SideMenu.java:70-75, 186` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:329-330, 346-354`
- **Escenario concreto:**
  1. `SideMenu` tiene ancho fijo `236 px` (`208 px` internos; descontando relleno, borde, icono de `19 px` y separación de `8 px` quedan ~`157 px` para el texto) y `syncLine` no tiene `setWrapText(true)`. El texto `"No se ha podido sincronizar"` (27 caracteres a `13 px`, frente a `"Sin sincronizar"` de 15 en `pizarra-light-chat.png`) se corta con puntos suspensivos; con `"Sincronizado hace 59 min"` queda justo al borde.
  2. En `MainWindow.loadFamily()` (líneas 353-354), `asking.showMembers(members)` no comprueba `asked >= familiesShown` como sí hace `showFamilies`: si dos recargas se cruzan en el mismo menú (p. ej. al salir de `Miembros`), el recuento anterior puede pisar al más reciente.
  3. En `MainWindow.java:346-348`, si `loadMyFamilies()` devuelve una lista vacía (expulsión de la única familia), el `return` temprano deja el botón de familia con el nombre y las opciones anteriores.
- **Propuesta mínima:** Poner `syncLine.setWrapText(true)` (o acortar el texto a `"Error al sincronizar"`), proteger `asking.showMembers(members)` con `if (sideMenu == asking && asked >= familiesShown)` y deshabilitar `familyButton` si `families.isEmpty()`.

### H256 — Las novedades iniciales de `loadInitialActivity()` no se apagan al abrir `Despensa` o `Notas`
- **Severidad:** Media *(anterior a este cambio — no impide aprobar; puede ir a una tarea posterior)*
- **Origen:** Anterior a este cambio (`fad0ffb` ya omitía poblar `ChatRepository.sectionsWithUnseenActivity` desde `loadInitialActivity`), aunque este cambio toca ambas rutas y lo expone ahora en `SideMenu` y en la pestaña `Notas`.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:252-275, 664-667` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/ChatRepository.java:153-163`
- **Escenario concreto:**
  1. Al entrar con novedades pendientes en Despensa o Notas, `loadInitialActivity()` consulta `/activity` y llama a `updateActivityBadges(news)` -> `unseen.setActivity(news)`, encendiendo `●` en `Despensa` y `Familia`/`Notas`, pero `ChatRepository.sectionsWithUnseenActivity` sigue vacío.
  2. La persona abre `Despensa` (o `Familia > Notas`). `markSectionSeen("STOCK")` llama a `ChatRepository.markSectionSeenLocally("STOCK")`, donde `sectionsWithUnseenActivity.remove("STOCK")` devuelve `false` y no notifica al listener.
  3. El punto `●` permanece encendido en `Despensa` y en `Familia`/`Notas` hasta que llegue otro aviso por WebSocket (y cuando llega uno por WebSocket, además borra de `unseen` cualquier otra sección que solo hubiera venido por REST).
- **Propuesta mínima:** Cargar las novedades iniciales a través de `ChatRepository` (fusionándolas con las recibidas por WebSocket y descartando las ya marcadas como vistas en esta sesión) para mantener una sola fuente de verdad.

### Notas menores anteriores a este cambio (sin impacto en la aprobación)
- `MainWindow.java:1255` (`buildThemePreview` en `Perfil > Apariencia`): la miniatura del menú sigue rotulando `"Inicio"` en `recetas-primary-cont` en lugar de `"Recetas"` en `recetas-active`.
- `HelpContent.java:82`: la ayuda contextual de `Chats privados` dice *"El punto en la lista marca las conversaciones con mensajes nuevos"*, cuando `ConversationsView` muestra una pastilla con número (`1`..`9+`).
- `GlobalSearchView.java:74`: sigue titulando los resultados de despensa como `"📦  Stock"`.
- `style.css:816`: `.presence-dot-online` usa el color fijo `#22C55E` en vez de una variable `recetas-*` (`DESIGN.md` §2).

---

## Validación ejecutada y no ejecutada

- **Ejecutada (en solo lectura, dentro de `C:/tmp/w8/.superpowers/revision-61/`):**
  - Revisión completa de `diff-tarea.patch` (4 720 líneas), `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `recorridos/antes.txt`, `recorridos/despues.txt` (545/545 comprobaciones en verde), `recorridos/modelo.txt` (300 000 secuencias, 0 fallos), `recorridos/mutaciones.mjs` y `recorridos/mutaciones.txt` (133/133 detectados).
  - Lectura íntegra de los archivos fuente y de prueba aportados en `fuentes/` (`MainWindow.java`, `SideMenu.java`, `SectionTabs.java`, `Section.java`, `Unseen.java`, `PrivateUnread.java`, `SyncText.java`, `ChatSheet.java`, `ChatView.java`, `PrivateChatView.java`, `ConversationsView.java`, `FamilyMembersView.java`, `LoginView.java`, `ProfileView.java`, `Pizarra.java`, `HelpContent.java`, `OnboardingDialog.java`, `ExpiryNotificationService.java`, `AppSession.java`, `ChatLog.java`, `ChatRepository.java`, `PrivateChatRepository.java`, `PrivateChatDtos.java`, `PrivateChatService.java`, `FamilyRepository.java`, `ChatSocket.java`, `SyncRepository.java`, `GlobalSearchView.java`, `RecipeListView.java`, `RecipeDetailView.java`, `StockView.java`, `WeeklyMenuView.java`, `ShoppingListView.java`, `NotesView.java`, `HelpCenterDialog.java`, `DialogStyler.java`, `ThemeManager.java`, `UserText.java`, `style.css`, `HANDOFF.md`, `DESIGN.md`, `roadmap.md` y tests unitarios).
  - Inspección visual de 4 capturas de `capturas/`: `pizarra-light-chat.png`, `pizarra-dark-chat.png`, `pizarra-dark-conversations.png` y `pizarra-light-members.png`.
- **No ejecutada:**
  - No se ejecutaron comandos (`mvn test`, escaneos ni recorridos en vivo) por la restricción de solo lectura del encargo; los resultados de pruebas, recorridos, modelo, mutaciones y escaneo proceden de los informes generados por el implementador.
  - No se pudo listar el directorio `capturas/` (sin herramienta de listado ni comandos) para comprobar si había capturas adicionales de `LoginView`, `Perfil`, `Planificar`, modo claro de `Privados`, pizarra de `Miembros` u otros temas; solo se verificaron visualmente las 4 imágenes arriba citadas.
  - No probado con servidor real, lector de pantalla real (NVDA/Narrador) ni en el instalador empaquetado.
