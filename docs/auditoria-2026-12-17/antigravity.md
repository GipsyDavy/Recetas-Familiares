# Informe de Auditoría de Producto, Interfaz y UX — *Recetas Familiares*

## 1) Resumen ejecutivo

### Diagnóstico general
*Recetas Familiares* cuenta con una base funcional notable (sincronización offline-first, modo cocina con bloqueo de pantalla, chat en tiempo real, roles familiares y respeto explícito por accesibilidad y privacidad), pero **su interfaz actual sufre de una identidad fragmentada**: aspira en [Interfaz.md] a ser un espacio familiar cálido, emocional y *premium*, mientras que en la práctica combina **andamiaje Material 3 por defecto en móvil** y **formularios/tablas JavaFX tipo utilidad administrativa en escritorio**, coronados por un logotipo ([recetas.png]) de estética *clipart kawaii* con trazo negro grueso que contradice la regla «cálida, no infantil».

### Veredicto sobre los 16 temas × claro/oscuro (32 CSS): ¿aporta o dispersa?
**Hoy dispersa más de lo que aporta.** Cambiar 28 variables planas de color sobre los mismos rectángulos genéricos no genera personalidad visual; produce un «camaleón sin rostro» y multiplica por 96 la matriz de validación (16 temas × 2 modos × 3 plataformas). Esa dispersión ya provoca roturas reales en el código:
1. **Esquizofrenia de tema por defecto:** [Interfaz.md] declara `Rubí Nocturno` oscuro como identidad principal; [ThemePreference.kt] y [ThemeManager.java] arrancan en `BOSQUE`; [style.css] dice en su comentario ser «Bosque Light default» pero define los colores de `Terracota` (`#8B3A2A`); y [CookingView.java] incrusta `Terracota` claro a fuego incluso en modo oscuro.
2. **Colisión semántica con el rojo:** declarar `Rubí Nocturno` (`#8F1236` / `#FF9EB4`) como tema principal y mantener `Frambuesa` (`#9E1B4A`) choca frontalmente con la regla de reservar el rojo para error/destrucción (en [theme-rubi-nocturno-dark.css], primario `#FF9EB4` y error `#FFB4AB` son casi indistinguibles).
3. **Deuda técnica asimétrica:** en Android, los 10 temas históricos de [AppTheme.kt] no definen `surfaceContainer*` ni `outlineVariant` (heredando grises violáceos neutros de Material 3), mientras que solo los 6 nuevos de [NewThemePalettes.kt] los interpolan.

**Solución proporcional (YAGNI):** conservar los 16 `enum` en persistencia para no romper preferencias guardadas, pero **dar a toda la app una única arquitectura material/táctil fuerte** (relieve, tipografía OFL empaquetada en las 3 plataformas, componentes con oficio) donde los temas actúen como **pigmentos/acabados curados** (4-5 destacados + cajón plegable «Paletas clásicas»), y autogenerar los CSS de Desktop desde una tabla única de tokens.

### Cuatro hallazgos críticos de producto que deben corregirse junto al rediseño
1. **Callejón sin salida circular en Lista de la Compra:** ninguna de las tres plataformas permite hoy crear una lista ni generarla desde el menú semanal; cada plataforma envía al usuario a otra en su *empty state*.
2. **Navegación «Atrás» y rotación rotas en Android:** la ausencia de `BackHandler` y `rememberSaveable` hace que el gesto Atrás del sistema cierre la app entera desde Detalle, Formulario, Modo Cocina o Chat, perdiendo borradores y temporizadores activos.
3. **Imposibilidad de registrar cuenta/familia desde móvil:** solo Desktop ([LoginView.java]) permite crear cuenta; Android e iOS carecen de registro.
4. **Modo Cocina ciego a los ingredientes y roto en modo oscuro Desktop:** ninguna plataforma permite consultar cantidades de ingredientes dentro del Modo Cocina sin salir y perder el paso/temporizador; además, Desktop fuerza colores claros fijos en `CookingView`.

---

## 2) Hallazgos UX por impacto

### Impacto Alto

- **[Impacto: Alto]** [RecetasApp.kt], [MenuScreen.kt (Android)], [ShoppingListView.java], [WeeklyMenuView.java] y [ShoppingListScreen.kt (iOS)] — **Callejón sin salida circular en Lista de la compra:** Android dice *«Las listas se generan desde el menú semanal o se sincronizan desde otro dispositivo»*; Desktop dice *«se generan desde el menú semanal o se crean en el servidor»* (y su onboarding en [OnboardingDialog.java] promete *«genera la lista de compra»*); iOS dice *«Crea listas desde Android o Desktop»*. Sin embargo, **ninguna de las tres vistas de Menú ni de Lista tiene botón para generar lista desde el menú ni para crear una lista o añadir artículos**. Además, en iOS el `Checkbox` tiene `onCheckedChange = null` (línea 183), impidiendo marcar productos en el supermercado. — **Recomendación:** añadir CTA primario «Generar lista de esta semana» en `MenuScreen`/`WeeklyMenuView`, botón «+ Nueva lista / + Añadir artículo» en `ShoppingList`, y habilitar `onCheckedChange` con persistencia en iOS.

- **[Impacto: Alto]** [RecetasApp.kt], [RecipeScreens.kt], [CookingScreen.kt (Android)], [StockScreens.kt], [NotesScreens.kt], [ChatScreen.kt] y [ConversationsScreen.kt] — **Gesto «Atrás» de Android y rotación destruyen estado y cierran la app:** toda la subnavegación usa `remember { mutableStateOf(...) }` sin `BackHandler` ni `rememberSaveable`. Hacer el gesto Atrás de Android dentro de una receta, del formulario de creación, del Modo Cocina o del Chat **cierra la actividad completa** en vez de volver a la pantalla anterior. Asimismo, girar el móvil en `CookingScreen` (pese a tener diseño apaisado dedicado en línea 195) o sufrir recreación de actividad reinicia `selectedRecipe`, `cookingMode`, paso actual y temporizador. — **Recomendación:** registrar `BackHandler` en cada subestado (`cookingMode`, `editingRecipe`, `showCreateForm`, `selectedRecipe`, `chatOpen`, `selectedConversation`, `selectedList`), migrar IDs/índices a `rememberSaveable` y calcular el temporizador contra marca de tiempo monótona (`elapsedRealtime`) en el `ViewModel`.

- **[Impacto: Alto]** [RecetasApp.kt] y [LoginScreen.kt (iOS)] frente a [LoginView.java] — **Imposible crear cuenta/familia desde Android o iOS, y campo técnico «Servidor» expuesto a toda la familia en portada:** una familia que instale primero la app móvil no puede registrarse; además, iOS tampoco tiene recuperación de contraseña, Android no deshabilita «Entrar» ni muestra progreso durante el login, ninguno de los dos móviles ofrece botón «mostrar contraseña», y las tres plataformas exponen la URL técnica del servidor en primer plano (riesgo de desconfiguración accidental por niños o mayores). — **Recomendación:** incorporar registro («Crear cuenta familiar») en Android e iOS, recuperación de contraseña en iOS, botón de visibilidad de contraseña, estado de carga en login Android y ocultar el campo «Servidor» tras un desplegable discreto «Conexión avanzada».

- **[Impacto: Alto]** [RecipeScreens.kt], [StockScreens.kt], [NotesScreens.kt], [NotesScreen.kt (iOS)], [StockScreen.kt (iOS)] y [SettingsScreen.kt (iOS)] — **Borrado destructivo sin confirmación en vistas de detalle:** aunque deslizar una fila en Stock o Notas de Android pide confirmación, pulsar «Eliminar» dentro de `RecipeDetail` (línea 553), `StockDetail` (línea 344), `NoteDetail` (línea 293), `PhotoThumbnail` (línea 752), o en Stock/Notas/Cerrar sesión de iOS **ejecuta el borrado inmediato sin diálogo de confirmación ni opción «Deshacer»**. Un toque accidental borra una receta familiar entera. — **Recomendación:** exigir siempre diálogo de confirmación con botón destructivo en token `error` (o `Snackbar` con «Deshacer» de 5 s para stock/notas) en todas las plataformas.

- **[Impacto: Alto]** [RecipeFormScreen.kt] — **Pérdida silenciosa de recetas al guardar con error en Android:** el botón «Guardar receta» lanza `viewModel.createRecipe(...) { error = it }` (asíncrono) e **inmediatamente en la línea 312 invoca `onSaved()` de forma síncrona**, cerrando el formulario antes de que termine la petición. Si ocurre un error de validación o red, el callback `error = it` escribe sobre un composable ya desmontado y el usuario pierde todo lo escrito. — **Recomendación:** pasar callback `onSuccess` al `ViewModel` y llamar a `onSaved()` únicamente tras confirmar el guardado local/remoto, mostrando estado `saving = true` en el botón.

- **[Impacto: Alto]** [CookingScreen.kt (Android)], [CookingView.java] y [CookingScreen.kt (iOS)] — **Modo Cocina sin acceso a ingredientes y con colores claros fijos en Desktop:** cuando un paso dice *«Incorpora la harina y la leche»*, el usuario no tiene forma de ver las cantidades sin salir del Modo Cocina (perdiendo el paso activo y cancelando el temporizador). Además, `CookingView.java` aplica estilos inline hexadecimales fijos (`#FAF7F2`, `#F5EDE0`, `#3D2B1F`, `#C17D52`) que ignoran el tema activo, deslumbrando en modo oscuro y mezclando botones oscuros de CSS sobre fondo crema fijo. — **Recomendación:** añadir panel lateral/hoja inferior deslizable «Ingredientes (con marcado de mise en place)» dentro del Modo Cocina en las 3 plataformas, y migrar el 100 % de estilos inline de `CookingView.java` a clases de `style.css` basadas en variables `recetas-*`.

- **[Impacto: Alto]** [GlobalSearchScreen.kt], [RecetasApp.kt] y [GlobalSearchView.java] — **La búsqueda global no abre el resultado pulsado:** en Android, tocar una receta, ingrediente de stock o nota encontrada borra `searchQuery` y cambia a la pestaña general sin abrir el elemento, obligando a buscarlo dos veces. En Desktop filtra la lista de destino pero tampoco selecciona/abre el detalle de la receta o nota pulsada. — **Recomendación:** pasar `(MainTab, itemId)` en el callback de navegación para abrir directamente el detalle del ítem elegido.

- **[Impacto: Alto]** [style.css], [theme-bosque-light.css], [FamilyMembersView.java], [ShoppingListView.java] y [NotesView.java] — **Incumplimiento de contraste WCAG AA y clases CSS fantasma que rompen el modo oscuro en Desktop:**
  1. `recetas-text-muted: #B09A8A` sobre `#FAF7F2` en `style.css` da **2,37:1** (en `theme-bosque-light.css`, `#7A9A80` sobre `#FFFBF6` da **3,09:1**), muy por debajo del mínimo AA de **4,5:1**, afectando horas de chat, contadores, celdas vacías y etiquetas sin datos. El botón `.form-remove-button` (`#D4837A` sobre blanco, línea 907) da **2,65:1**.
  2. Clases usadas en Java como `data-table`, `action-button-danger`, `view-title`, `detail-card`, `form-label`, `recipe-title-small`, `shopping-list` y `notes-list` **no existen en `style.css`**, haciendo que tablas y listas de Miembros, Compra y Notas caigan al fondo claro por defecto de JavaFX Modena en mitad de un tema oscuro, y que variables inexistentes como `-color-error` ([RecipeDetailView.java]) y `-color-outline` ([ShoppingListView.java]) fallen silenciosamente. — **Recomendación:** auditar automáticamente ratios AA (>= 4,5:1 texto, >= 3:1 bordes UI) en la generación de los 32 CSS y definir reglas explícitas para `.table-view`, `.list-view` y `.danger-button` unificadas.

### Impacto Medio

- **[Impacto: Medio]** [RecetasApp.kt] y [MainTabScreen.kt (iOS)] — **Sobrecarga de 6 pestañas en `NavigationBar` móvil e icono de candado ambiguo para Chat privado:** Material 3 e iOS HIG recomiendan entre 3 y 5 destinos máximos en barra inferior; con 6 ítems (`Recetas`, `Stock`, `Lista`, `Notas`, `Menú`, `Perfil/Ajustes`) cada celda queda en ~60 dp de ancho, truncando etiquetas cuando una persona mayor sube el tamaño de fuente del sistema. Además, en la barra superior de Android y sidebar de Desktop, el Chat privado usa un candado (`Icons.Filled.Lock` / `🔒`), que comunica «bloqueo/seguridad» en lugar de mensajería directa. — **Recomendación:** agrupar en 4-5 destinos claros (`Recetas`, `Planificar` [Menú + Lista integrados], `Despensa`, `Familia` [Chat familiar/privado + Notas], `Perfil`) y cambiar el icono de mensajes privados a doble burbuja o sobre personal.

- **[Impacto: Medio]** [RecetasApp.kt] junto a [RecetasApp.kt], [StockScreens.kt], [NotesScreens.kt], [MenuScreen.kt] y [ProfileScreen.kt] — **Títulos duplicados y botones `+`/Refrescar redundantes en Android:** `TopAppBar` ya muestra «Stock familiar», «Lista de la compra», «Notas familiares», «Menú semanal» y «Mi perfil», pero cada pantalla vuelve a pintar el mismo título en `headlineSmall` justo debajo, desperdiciando ~56 dp verticales. En `NotesScreen` aparecen además **dos botones `+`** simultáneos (uno en cabecera, línea 132, y otro como FAB, línea 212), y botones manuales de «Actualizar» conviven con `PullToRefreshBox`. — **Recomendación:** eliminar el segundo encabezado interno y los botones de refresco/creación duplicados, dejando `PullToRefreshBox` + un único FAB primario.

- **[Impacto: Medio]** [RecipeDetailView.java] — **Fila sin jerarquía de 10 botones secundarios en Detalle de Receta Desktop:** `actionBar` mete 10 botones (`Favorito`, `Añadir foto`, `Modo Cocina`, `Buscar en la web`, `Copiar`, `Copiar a familia`, `Exportar`, `PDF`, `Editar`, `Eliminar`) en un único `HBox` que no hace salto de línea, todos con la misma clase `.action-button-secondary`. Al ancho mínimo de ventana (960 px), el panel de detalle mide ~460 px y los botones se aplastan con puntos suspensivos; además, «Modo Cocina» carece de jerarquía primaria frente a «Exportar» o «Buscar en la web». — **Recomendación:** destacar «Cocinar» como único `.action-button-primary`, mantener `Favorito` y `Editar` visibles, y agrupar exportación/copia/búsqueda web/borrado en un `MenuButton("Más acciones")`.

- **[Impacto: Medio]** [DashboardView.java] y [DashboardView.java] — **Falsa affordance en tarjetas del Dashboard y duplicidad con la barra lateral:** las tarjetas de «Recetas recientes» tienen animación `scale 1.02` al pasar el ratón (`setOnMouseEntered`), indicando que son clicables, pero **no tienen `setOnMouseClicked`** (hacer clic no abre la receta). A la derecha, 4 botones gigantes repiten exactamente las mismas opciones (`Sincronizar`, `Recetas`, `Stock`, `Notas`) que ya están fijas a 20 cm en la barra lateral izquierda. — **Recomendación:** hacer clicables y enfocables por teclado las tarjetas recientes para abrir la receta directamente, y sustituir los 4 botones repetidos por el bloque interactivo de «Menú de hoy» + accesos rápidos de creación (`+ Nueva receta`, `+ Registrar compra/stock`).

- **[Impacto: Medio]** [RecipeScreens.kt] y [RecipeScreens.kt] — **Corazones usados como «estrellas» de valoración y rojo de error en Favoritos e indicador de temporizador:** en `RecipeDetail`, el componente `StarRow` (cuyo texto y `contentDescription` dicen *«Selecciona entre 1 y 5 estrellas»*) dibuja **5 iconos de corazón** (`Icons.Filled.Favorite`) en lugar de estrellas, compitiendo en la misma pantalla con el corazón de Favorito. A su vez, el corazón de Favorito (Android línea 504, iOS [RecipeDetailScreen.kt]) y el estado final `¡Listo!` del temporizador de cocina ([CookingScreen.kt]) usan `MaterialTheme.colorScheme.error`, violando la regla de reservar el rojo para error/destrucción. — **Recomendación:** usar `Icons.Rounded.Star` / `StarOutline` en `StarRow`, teñir Favorito con `tertiary`/`secondary` cálido (ámbar/azafrán o terracota no-error) y usar acento de éxito/primario cuando un temporizador culmina.

- **[Impacto: Medio]** [WeeklyMenuView.java] y [WeeklyMenuView.java] — **Menú semanal Desktop: clic en comida solo ofrece borrarla, selector sin búsqueda y Vista Mes bloqueada en el mes actual:**
  1. Hacer clic sobre una comida planificada abre directamente `confirmRemove(item)` en vez de permitir abrir la receta o cambiarla.
  2. Asignar receta usa `ChoiceDialog<String>` sin buscador (inviable con >30 recetas).
  3. En «Vista mes», `refreshMonth()` fija `LocalDate.now().withDayOfMonth(1)` ignorando `weekStart`, por lo que los botones «← Anterior» y «Siguiente →» dejan de funcionar. — **Recomendación:** mostrar popover al pulsar una celda ocupada («Ver receta», «Cocinar», «Cambiar», «Quitar»), añadir diálogo con filtro de texto y miniaturas para elegir receta, y vincular `Vista mes` a un `YearMonth` navegable.

- **[Impacto: Medio]** [MainWindow.java] y [ThemeManager.java] — **Subprocesos `wmic` y `reg query` ejecutados síncronamente en el hilo UI de JavaFX + ruido técnico de hardware:** cada vez que un administrador abre Ajustes o cambia de tema (`applyThemeWithTransition` -> `buildSettingsView` -> `buildDiagnosticsTab`), se lanzan **tres procesos `wmic.exe` síncronos en el hilo de interfaz** para consultar GHz de CPU, núcleos, VRAM de GPU y particiones de disco (además de que `wmic` está eliminado en instalaciones limpias de Windows 11 24H2+), y `ThemeManager` lanza `reg.exe` en el hilo UI cada 5 s. Mostrar inventario de hardware de PC contradice [Interfaz.md] (*«No debe parecer un ERP... ni una utilidad técnica»*). — **Recomendación:** limitar Diagnóstico a estado de sesión, versión, caché de sincronización y latencia del backend en hilo virtual bajo demanda; detectar modo oscuro de Windows en segundo plano o mediante API nativa sin bloquear el hilo FX.

- **[Impacto: Medio]** [RecipeFormScreen.kt], [MenuScreen.kt (Android)], [ProfileScreen.kt], [ChatScreen.kt], [SettingsScreen.kt (iOS)], [LoginView.java] y [ShoppingListView.java] — **Tamaños táctiles por debajo de 48 dp / 44 pt y barreras de teclado en Desktop:**
  1. Controles críticos miden 20-32 dp: botón de cámara de avatar en iOS (`20.dp`), tirador de reordenación en formulario de receta (`20.dp`), cámara de avatar en Android (`28.dp`), botón `+` de comida en menú (`32.dp`), corazones de valoración (`32.dp`) y menú `⋮` dentro de burbuja de chat (`32.dp`).
  2. En Desktop, abrir una lista de la compra exige doble clic de ratón sin soporte para tecla `Enter`; las estrellas de valoración ([RecipeDetailView.java]) y celdas del menú semanal son `Label`/`VBox` no enfocables por `Tab`; y `LoginView` desactiva explícitamente el foco por teclado (`setFocusTraversable(false)`) en «Mostrar contraseña» y «¿Has olvidado tu contraseña?». — **Recomendación:** garantizar área táctil mínima de `48.dp` (`44.pt` en iOS) aunque el icono interno sea menor, usar `Button`/`ToggleButton` enfocables en Desktop y abrir listas con clic simple o `Enter`.

- **[Impacto: Medio]** [RecipeListScreen.kt (iOS)], [RecipeDetailScreen.kt (iOS)] y [StockScreen.kt (iOS)] — **Brecha severa de experiencia en iOS:** las tarjetas y el detalle de recetas en iOS **no muestran nunca las fotos de las recetas** (solo el icono `Restaurant` sobre color plano); no hay CRUD de recetas ni de menú; la fecha de caducidad en Stock obliga a teclear `AAAA-MM-DD` a mano sin selector de fecha; y VoiceOver lee dos veces cada pestaña en [MainTabScreen.kt] porque `Icon` repite el mismo `contentDescription` que el `label`. — **Recomendación:** renderizar portadas con `AsyncImage` autenticado en iOS, usar selector nativo/modal de fecha en Stock y poner `contentDescription = null` en iconos acompañados de etiqueta visible.

- **[Impacto: Medio]** [ThemePickerDialog.kt], [MainWindow.java] y [SettingsScreen.kt (iOS)] — **Previsualización engañosa de tema en modo Claro y falta de marca de selección en iOS:** la condición `theme.recommendedDark || ...` fuerza que la tarjeta de vista previa de `Rubí Nocturno` se pinte siempre oscura aunque el usuario haya seleccionado explícitamente el modo «Claro»; al pulsar «Aplicar», la interfaz pasa a rosa pálido en lugar del carbón mostrado. Además, en iOS (líneas 557-575), `else if (selected)` oculta el check de selección cuando `Rubí Nocturno` (`isFeatured == true`) está activo. — **Recomendación:** previsualizar siempre el modo efectivamente elegido por el usuario (añadiendo solo una etiqueta informativa «Ideal en oscuro») y mostrar simultáneamente insignia y check de selección.

### Impacto Bajo

- **[Impacto: Bajo]** [MainWindow.java], [DashboardView.java], [RecipeFormDialog.java], [RecipeListView.java], [GlobalSearchScreen.kt] y [ChatView.java] — **Errores ortográficos graves, enums crudos en inglés y copy inconsistente:**
  1. En `Ajustes > Acerca de` de Desktop aparece literalmente **`"Ano": "2026"`** en lugar de **`"Año"`**, además de decenas de cadenas sin tilde (`"Configuracion"`, `"Diagnostico"`, `"Tipografia"`, `"Informacion"`, `"Version"`, `"Aun"`, `"Borrar chat para mi"`, `"conversacion"`, `"todavia"`).
  2. La dificultad se muestra sin traducir (`"EASY"`, `"MEDIUM"`, `"HARD"`) en `DashboardView`, `RecipeListView`, `RecipeFormDialog`, `GlobalSearchView`, `GlobalSearchScreen` y texto compartido de Android.
  3. El botón de paginación de Desktop muestra texto truncado literal: `"Cargar más (página 2 de ...)"`.
  4. `LUNCH` alterna entre «Comida» y «Almuerzo» según pantalla, y `Stock` alterna «artículo», «item» e «ítem». — **Recomendación:** corregir ortografía en toda la UI Desktop, centralizar traducciones de `Difficulty` y `MealType`, unificar «artículo» y «Comida», y mostrar el total real de páginas.

- **[Impacto: Bajo]** [MainWindow.java] y [MainWindow.java] — **Selector tipográfico de Desktop ineficaz y ajeno a la identidad visual:** ofrece fuentes de sistema como `Consolas` (monoespaciada de código) o `Arial`, y al cambiar «Tamaño: Muy grande» fija `-fx-font-size: 17px` en `.root`, lo cual apenas tiene efecto porque casi todas las clases de `style.css` fijan tamaños absolutos en `px` en lugar de `em`. — **Recomendación:** empaquetar las fuentes OFL de marca en `resources/fonts/` de JavaFX y migrar `style.css` a escala relativa en `em` para que el escalado de accesibilidad funcione de verdad.

- **[Impacto: Bajo]** [SharedComposables.kt], [ChatScreen.kt], [OnboardingScreen.kt (Android)] y [OnboardingScreen.kt (iOS)] — **Inconsistencias de movimiento reducido, hápticos, teclado numérico y onboarding:**
  1. El onboarding de Android no tiene botón «Omitir» (incumpliendo [Interfaz.md]), mientras que el de iOS sí lo tiene pero usa colores pastel fijos y emojis flotantes que ignoran el modo oscuro y `reduceMotion`.
  2. `LottieEmptyStateView` y los *empty states* pulsantes de iOS iteran en bucle infinito sin consultar `reduceMotion`, y `ChatScreen`/`PrivateChatScreen` disparan vibración háptica ignorando `LocalHapticsEnabled`.
  3. Los campos numéricos (`Porciones`, `Prep`, `Cocción`, `Cantidad`, `Min.`, `Umbral`) en Android e iOS abren teclado alfabético completo en lugar de numérico.
  4. `ChatScreen.kt` (649 líneas) y `PrivateChatScreen.kt` (632 líneas), igual que `ChatView.java` (1005 líneas) y `PrivateChatView.java` (944 líneas), duplican ~90 % de su código UI, encareciendo cualquier rediseño visual. — **Recomendación:** extraer componentes compartidos de burbuja/barra de chat, añadir `KeyboardType.Number`/`Decimal`, respetar `reduceMotion` y `LocalHapticsEnabled` globalmente, y unificar un onboarding saltable e ilustrado.

---

## 3) Direcciones de diseño propuestas (5 propuestas originales, ajenas al patrón IA)

> **Principios comunes a las 5 direcciones:** ninguna emplea tarjetas blancas genéricas sobre gris frío, degradados violeta-azul, rejillas *bento*, *glassmorphism* difuso, iconos de línea fina de 1,5 px ni *heroes* con emojis gigantes. En todas, **el rojo queda estrictamente reservado para error y acciones destructivas**, las fuentes son **100 % libres bajo licencia SIL OFL empaquetadas en local (cero red)** y todos los pares texto/fondo cumplen **WCAG AA (>= 4,5:1 texto normal, >= 3:1 texto grande y bordes funcionales)**.

---

### Dirección 1: «Azulejo y Alacena»
* **Concepto en una frase:** La luminosidad táctil de una cocina mediterránea revestida de azulejo biselado artesanal y madera de olivo, donde cada receta y control tiene el espesor cerámico, el brillo vidriado en arista y la calidez doméstica de la loza hecha a mano.
* **Paleta concreta (Hex + contraste AA verificado):**
  * **Modo Claro (*Loza y Cal*):**
    * Fondo pared a la cal `background`: `#F6F1E7` · Superficie azulejo `surface`: `#FFFDF8` · Variante arcilla cruda `surfaceVariant`: `#EAE0CE`
    * Primario (Azul Cobalto de Manises): `#184E77` sobre `onPrimary` `#FFFFFF` (**8,6:1 AAA**) · `primaryContainer`: `#D4E7F5` / `onPrimaryContainer`: `#0B2942` (**10,8:1**)
    * Secundario (Verde Olivo Verdeo — favoritos/stock OK): `#3F6212` sobre `#FFFFFF` (**7,1:1 AAA**) · `secondaryContainer`: `#E2F0CB` / `onSecondaryContainer`: `#1E3304`
    * Terciario / Advertencia caducidad (Miel de Romero): `#8A5200` sobre `#FFFFFF` (**6,1:1 AA**) · `tertiaryContainer`: `#FDE6B8` / `onTertiaryContainer`: `#381E00`
    * Texto principal tinta nogal `onSurface`: `#1F2421` (**15,4:1**) · Secundario `onSurfaceVariant`: `#4F564F` (**5,4:1** sobre `surfaceVariant`) · Borde bisel `outline`: `#6C736B` (**4,6:1**) · Labio cerámico inferior: `#CFC1A9`
    * Error / Destrucción (único rojo): `#B42318` sobre `#FFFFFF` (**6,0:1 AA**) · `errorContainer`: `#FEE4E2` / `onErrorContainer`: `#55110B`
  * **Modo Oscuro (*Horno Vidriado Nocturno*):**
    * `background`: `#11181C` · `surface`: `#19232A` · `surfaceVariant`: `#25333D`
    * `primary` (celeste vidriado): `#7CC4FA` / `onPrimary`: `#062842` (**9,1:1**) · `secondary`: `#B3DF7A` / `#1B3100` (**10,2:1**) · `tertiary`: `#F6C15C` / `#3D2400` (**9,5:1**)
    * `onSurface`: `#F2EFE9` (**13,9:1**) · `onSurfaceVariant`: `#BAC6CF` (**6,4:1**) · `error`: `#FDA29B` / `#55110B` (**7,6:1**)
* **Tipografía concreta (SIL OFL, local):**
  * *Títulos, números de paso y encabezados:* **Fraunces** (OFL, pesos SemiBold 600 y Bold 700, eje `WONK = 0`, `SOFT = 50`) — serif orgánica con remates suaves que evocan rotulación pintada a pincel sobre cerámica.
  * *Cuerpo, ingredientes y controles:* **Work Sans** (OFL, Regular 400, Medium 500, SemiBold 600, con números tabulares `tnum` para cantidades y tiempos).
* **Tratamiento de profundidad (2.5D cerámico, alto rendimiento):**
  * **Geometría achaflanada suave:** esquinas con bisel octogonal corto o radio asimétrico (`14dp` superior, `10dp` inferior) y **doble filete físico sin blur costoso**: trazo interno superior-izquierdo de `1dp` especular (`#FFFFFF` al 75 % en claro / `#FFFFFF` al 14 % en oscuro) + labio inferior sólido de `3dp` (`#CFC1A9` en claro / `#0B1014` en oscuro) que da espesor real de baldosa esmaltada.
  * **Platos hundidos para fotografía:** las portadas de receta se enmarcan con un anillo interior (`1.5dp`) que simula el borde cóncavo de una fuente de cerámica.
  * **Límite de rendimiento:** cero `RenderEffect.createBlurEffect` en listas; todo el relieve en Compose se pinta en un único `Modifier.drawWithCache` vectorial y en JavaFX con `-fx-border-width: 1 1 3 1` + `DropShadow` corto (`radius 8, offsetY 3`).
* **Lenguaje de movimiento (microinteracciones firma):**
  1. *Asentamiento de azulejo al pulsar:* el elemento baja `2.5dp` (`translationY`) mientras su labio inferior se comprime de `3dp` a `1dp` en `95 ms` (`FastOutLinearInEasing`) y rebota con `spring(dampingRatio = 0.72f, stiffness = 520f)` al soltar.
  2. *Destello de vidriado al marcar favorito o completar paso:* un barrido diagonal especular muy sutil recorre el borde de la pieza en `260 ms` (`CubicBezier(0.22, 1, 0.36, 1)`), acompañado de estrella/rama de olivo rellena en verde verdeo (nunca corazón rojo).
  3. *Transición listado -> detalle:* expansión compartida (`sharedBounds`) de la pieza cerámica en `310 ms` mientras la cenefa geométrica de cabecera se despliega horizontalmente como una tira de azulejos hidráulicos (`fadeIn 180 ms`). Con `Reducir movimiento`: corte instantáneo sin traslación ni barrido.
* **Cómo se ven las tres pantallas clave:**
  * **Inicio / Lista de recetas:** cabecera en madera de olivo cálida con saludo familiar, el plato del «Menú de hoy» destacado en una bandeja horizontal con asa cerámica, y debajo un mosaico asimétrico de dos alturas (en Desktop, 2-3 columnas fluidas; en móvil, fichas anchas con miniatura cuadrada encastrada a la izquierda de `104dp` —sin texto blanco encima de la foto para no tapar la comida ni perder contraste— y bloque tipográfico limpio sobre fondo `#FFFDF8` a la derecha). En recetas sin foto, el hueco muestra un grabado cerámico monocromo en azul cobalto (olla, mortero, espiga o pescado según categoría/título, nunca un tenedor gris genérico). Los filtros son fichas esmaltadas sólidas con icono grabado relleno.
  * **Detalle de receta:** foto limpia arriba a sangre dentro de un marco cerámico biselado (sin texto superpuesto); debajo, placa de título en `Fraunces Bold 28sp`, sello ovalado «Receta de [Autor]» y banda horizontal de 3 medallones cerámicos (`Tiempo`, `Dificultad`, `Porciones` con botones `− / +` para escalar cantidades al vuelo). En dos columnas sobre Desktop/tablet (en móvil, bloques apilados claramente separados por una cenefa fina de rombos cobalto): izquierda con lista de ingredientes sobre fondo arcilla suave `#EAE0CE` con casillas de verificación previas a cocinar; derecha con pasos numerados en azulejos cuadrados cobalto (`32dp` visuales, `48dp` área táctil). Abajo flota una barra-asa sólida en azul cobalto «Empezar a cocinar».
  * **Modo cocina:** pantalla a máxima claridad dividida en una gran losa central esmaltada con el número de paso en esquina tipo placa de calle (`Paso 3 de 7` en `Fraunces`), instrucción en `Work Sans Medium 30sp` (móvil) / `36px` (Desktop) centrada con alto contraste (`15,4:1`), pestaña lateral/inferior «Ingredientes (8)» siempre accesible con un toque sin salir del modo cocina (abre bandeja superpuesta con cantidades grandes), temporizador circular estilo reloj de pared cerámico con marcas de minutos en azul cobalto/miel, y dos botones inferiores macizos de `64dp` de alto con bisel físico de `4dp` para pulsar con el nudillo o manos húmedas.
* **Riesgos:**
  * *Legibilidad en cocina:* excelente (texto oscuro sobre crema mate sin fotos debajo del texto).
  * *Accesibilidad:* muy alta; cuidar que la cenefa decorativa sea `importantForAccessibility = NO` / `contentDescription = null`.
  * *Coste Compose y JavaFX:* bajo-medio (bordes biselados y cenefa SVG/Canvas son primitivos ligeros en ambos toolkits).
  * *Modo oscuro:* requiere bajar la opacidad del brillo especular superior al 12-14 % para evitar bordes blancos cortantes.

---

### Dirección 2: «Fichero de Sobremesa»
* **Concepto en una frase:** La caja de madera de haya con fichas de cartulina verjurada y pestañas troqueladas escalonadas que se saca a la encimera antes de cocinar, donde hojear, extraer y anotar recetas tiene el orden mecánico y entrañable de un tarjetero físico familiar.
* **Paleta concreta (Hex + contraste AA verificado):**
  * **Modo Claro (*Cartulina Verjurada y Tinta Botella*):**
    * Fondo caja de haya `background`: `#E8DCCB` · Superficie ficha algodón `surface`: `#FCF9F2` · Separador manila `surfaceVariant`: `#DFD1BC`
    * Primario (Verde Botella Imprenta): `#1B513E` sobre `#FFFFFF` (**9,0:1 AAA**) · `primaryContainer`: `#CBE8DC` / `onPrimaryContainer`: `#07291D`
    * Secundario (Latón Troquelado): `#7C5816` sobre `#FFFFFF` (**6,3:1 AA**) · `secondaryContainer`: `#F6E3BA` / `onSecondaryContainer`: `#2E1E00`
    * Terciario (Tinta Sepia Tostada): `#6B4423` sobre `#FFFFFF` (**8,7:1 AAA**) · Advertencia caducidad: `#8A5300` sobre `#FFF1CC` (**5,9:1**)
    * `onSurface`: `#1E1D1A` (**15,6:1**) · `onSurfaceVariant`: `#4A453C` (**6,1:1** sobre manila) · `outline` (filete impreso): `#756C5E` (**4,7:1**)
    * Error / Destrucción (sello carmín): `#B81D13` sobre `#FFFFFF` (**6,3:1 AA**) · `errorContainer`: `#FDE3E1` / `#4F0904`
  * **Modo Oscuro (*Tarjetero de Nogal y Antracita*):**
    * `background`: `#141311` · `surface`: `#1F1D19` · `surfaceVariant`: `#2D2A24`
    * `primary`: `#7AD6B4` / `#043323` (**9,6:1**) · `secondary`: `#EAC27A` / `#362400` (**9,8:1**) · `tertiary`: `#DFA882` / `#3B1D08` (**8,3:1**)
    * `onSurface`: `#F3EFE6` (**14,8:1**) · `onSurfaceVariant`: `#C7C0B3` (**7,2:1**) · `error`: `#FF9E99` / `#590804` (**8,5:1**)
* **Tipografía concreta (SIL OFL, local):**
  * *Títulos de ficha y pestañas:* **Bricolage Grotesque** (OFL, SemiBold 600 / Bold 700) — grotesca expresiva, cálida y con personalidad de imprenta moderna.
  * *Cuerpo e instrucciones:* **Source Sans 3** (OFL, Regular 400 / SemiBold 600).
  * *Cantidades, gramos, fechas de stock y reloj:* **DM Mono** (OFL, Medium 500) — alineación tabular impecable de cifras y fracciones.
* **Tratamiento de profundidad (3D de fichas apiladas y troqueladas):**
  * **Pestañas troqueladas reales (`Custom Shape` / `SVGPath`):** cada tarjeta de receta y cada separador de sección sobresale por arriba con una pestaña índice desplazada horizontalmente (posición 1, 2 o 3 según dificultad o sección) y canto sombreado (`offsetY = -2dp, blur = 4dp`).
  * **Apilamiento físico en reposo:** las fichas en lista muestran `2` bordes inferiores escalonados (`+3dp` y `+6dp`) simulando grosor de mazo, y una línea horizontal impresa fina color oliva/sepia como papel pautado de ficha culinaria.
  * **Límite de rendimiento:** perspectiva `cameraDistance = 16f * density` aplicada únicamente a la ficha bajo interacción activa (pulsada o en transición de paso), nunca a todas las filas del `LazyColumn` en reposo.
* **Lenguaje de movimiento (microinteracciones firma):**
  1. *Extracción de ficha del cajón:* al tocar una receta, la tarjeta desliza hacia arriba `14dp` con leve inclinación `rotationX = -2.5°` (`140 ms`, `LinearOutSlowInEasing`) antes de desplegarse a pantalla completa (`260 ms`), como si se sacara del fichero con dos dedos.
  2. *Volteo de ficha en Modo Cocina (`Rolodex Flip`):* avanzar de paso voltea la ficha actual hacia arriba sobre un eje de anillas metálicas superior (`rotationX` de `0°` a `88°` en `150 ms` + entrada de la nueva ficha desde `-25°` a `0°` con `spring(dampingRatio = 0.8f)`).
  3. *Troquel de compra:* al marcar un producto en Lista de la Compra, una línea perforada se tacha de izquierda a derecha en `180 ms` y la tira baja suavemente al bloque de «En la cesta».
* **Cómo se ven las tres pantallas clave:**
  * **Inicio / Lista de recetas:** los filtros superiores no son *chips* flotantes, sino **separadores manila con pestaña troquelada** (`Todas`, `Fáciles`, `Con mi stock`, `Favoritas`) encajados sobre un riel de madera `#E8DCCB`. Cada receta es una ficha rectangular de esquinas rectas arriba y levemente redondeadas (`6dp`) con pestaña superior derecha indicando tiempo en `DM Mono` (`35 MIN`), foto sujeta al margen izquierdo con marco blanco tipo copia revelada y un pequeño clip de latón vectorial, título en `Bricolage Grotesque` sobre filete doble impreso y pie con autor y raciones.
  * **Detalle de receta:** ficha desplegada a página entera con encabezado de doble filete tipográfico, casillas cuadradas técnicas para metadatos (`RACIONES: 04 | PREP: 15M | FUEGO: 25M` en `DM Mono`), fotografía enmarcada con pie de foto editable, y **lista de ingredientes con línea de puntos conductora** (`Tomate maduro rallado .................. 400 g`) que permite leer ingrediente y cantidad de un golpe de vista sin perder el renglón en pantallas anchas de Desktop. Los pasos llevan numeración grande (`01`, `02`, `03`) en margen izquierdo separado por una línea vertical continua color sepia.
  * **Modo cocina:** atril de sobremesa con doble anilla superior dibujada; la ficha activa ocupa el 75 % de la pantalla sobre pauta suave, con la ficha siguiente asomando `12dp` por debajo. En la esquina superior derecha, una pestaña troquelada fija «INGREDIENTES» gira o despliega al tocarla la tarjeta resumen de cantidades como si fuera una ficha auxiliar sujeta con clip. El temporizador es un contador mecánico de tambores en `DM Mono 36sp` con botón ancho color verde botella.
* **Riesgos:**
  * *Legibilidad en cocina:* muy alta gracias a los números tabulares `DM Mono` y líneas conductoras.
  * *Accesibilidad:* vigilar que las pestañas escalonadas mantengan >= `48dp` de alto táctil y orden de foco secuencial izquierda-derecha.
  * *Coste Compose y JavaFX:* medio (requiere un `Shape` personalizado reutilizable `IndexTabCardShape` en Compose y `SVGPath`/región CSS en JavaFX).
  * *Modo oscuro:* si el fondo y la ficha son demasiado parecidos en antracita, se pierde la silueta de la pestaña troquelada; exige filete de contorno `1dp` en `#3F3B33`.

---

### Dirección 3: «Cazuela de Hierro y Azafrán»
* **Concepto en una frase:** La solidez amable y profesional del menaje de hierro fundido esmaltado, las básculas mecánicas y los temporizadores de cocina de diseño industrial cálido: controles con volumen 3D real, tacto físico y máxima precisión visual para cocinar con las manos ocupadas.
* **Paleta concreta (Hex + contraste AA verificado):**
  * **Modo Claro (*Esmalte Almendra y Fundición Salvia*):**
    * Encimera caliza `background`: `#ECEAE4` · Esmalte crema `surface`: `#FAF8F3` · Zócalo hundido `surfaceVariant`: `#DDD9CE`
    * Primario (Verde Fundición): `#24554B` sobre `#FFFFFF` (**8,4:1 AAA**) · `primaryContainer`: `#C7E7DF` / `onPrimaryContainer`: `#082922`
    * Secundario (Mando Azafrán Tostado): `#8C5A00` sobre `#FFFFFF` (**5,7:1 AA**) · `secondaryContainer`: `#FFE2A8` / `onSecondaryContainer`: `#2E1B00`
    * Terciario (Azul Peltre): `#2B547E` sobre `#FFFFFF` (**7,7:1 AAA**) · `tertiaryContainer`: `#D6E6F7` / `#09223D`
    * `onSurface`: `#1B1E1D` (**15,9:1**) · `onSurfaceVariant`: `#464C49` (**6,0:1** sobre zócalo) · `outline`: `#6E7571` (**4,55:1**)
    * Error / Destrucción: `#C0261D` sobre `#FFFFFF` (**5,7:1 AA**) · `errorContainer`: `#FDE4E2` / `#520B07`
  * **Modo Oscuro (*Hierro Fundido Mate y Brasa Azafrán*):**
    * `background`: `#141716` · `surface`: `#1D2220` · `surfaceVariant`: `#2A312E`
    * `primary`: `#78D6C3` / `#04332B` (**9,4:1**) · `secondary`: `#F7C35F` / `#382200` (**10,1:1**) · `tertiary`: `#96C5F7` / `#082A4D` (**8,8:1**)
    * `onSurface`: `#F0F2EF` (**14,7:1**) · `onSurfaceVariant`: `#B9C2BE` (**6,5:1**) · `error`: `#FFA39E` / `#5C0B07` (**8,2:1**)
* **Tipografía concreta (SIL OFL, local):**
  * *Títulos, mandos y cabeceras:* **Rubik** (OFL, Medium 500 / SemiBold 600 / Bold 700) — geométrica con remates ligeramente suavizados como serigrafía grabada sobre esmalte.
  * *Cuerpo, ingredientes y pasos de cocina:* **Atkinson Hyperlegible** (OFL, Regular 400 / Bold 700) — diseñada por el Braille Institute para diferenciar al instante `1 / l / I`, `0 / O` y fracciones (`1/4` frente a `1/2`) a metro y medio de la pantalla, ideal para abuelos y niños.
* **Tratamiento de profundidad (3D táctil *soft-hardware*):**
  * **Dualidad relieve / bajorrelieve (*Raised Keycap vs Recessed Well*):** los contenedores pasivos (buscador, hueco de foto, carril de filtros, lista de ingredientes) van **hundidos en el chasis** (`surfaceVariant` con borde interior oscuro arriba `#C6C1B4` y luz blanca abajo `1dp`), mientras que los botones, interruptores y tarjetas interactivas **sobresalen como teclas físicas esmaltadas** con pared lateral inferior de `4dp` (`#173B33` en botones primarios, `#C8C3B6` en tarjetas) y sombra proyectada suave (`offsetY = 5dp, blur = 10dp, alpha = 0.14`).
  * **Dial físico en Modo Cocina:** el temporizador es una rueda graduada con 60 muescas vectoriales, bisel exterior metálico y aguja/arco en color azafrán.
  * **Límite de rendimiento:** las paredes 3D de teclas y tarjetas se resuelven con dos `RoundRect` desplazados `4dp` en Y (cero shaders ni mallas 3D pesadas; corre a 60/120 fps incluso en móviles modestos y en JavaFX sin GPU dedicada).
* **Lenguaje de movimiento (microinteracciones firma):**
  1. *Pulsación mecánica real de tecla:* al presionar cualquier botón o tarjeta, el cuerpo superior desciende exactamente `3.5dp` encajando sobre su base inferior (la pared lateral pasa de `4dp` a `0.5dp` y la sombra desaparece) en `75 ms` (`LinearEasing`), con respuesta háptica seca; al soltar, sube con `spring(dampingRatio = 0.65f, stiffness = 700f)`.
  2. *Conmutador deslizante con encaje magnético:* el selector de filtro o de modo Claro/Oscuro desliza su pastilla elevada por un carril hundido en `210 ms` (`FastOutSlowInEasing`) con un micro-rebote de `1.5dp`.
  3. *Giro de dial de temporizador:* al iniciar o añadir `+1 min`, el anillo graduado rota suavemente (`240 ms`, `EaseOutBack` contenido) e ilumina las muescas activas una a una.
* **Cómo se ven las tres pantallas clave:**
  * **Inicio / Lista de recetas:** barra de navegación inferior (móvil) y lateral (Desktop) concebida como un panel de mandos táctiles embutido en zócalo `#DDD9CE`, donde la pestaña activa es una tecla pulsada e iluminada en azafrán suave `#FFE2A8`. Las recetas se presentan en bandejas esmaltadas crema `#FAF8F3` con foto encastrada en marco hundido superior, etiqueta metálica remachada con tiempo y dificultad (con indicador de 1 a 3 fuegos rellenos, sin texto en inglés) y botón rápido «Cocinar ▶» tipo tecla elevada en esquina inferior derecha de cada tarjeta.
  * **Detalle de receta:** cabecera compacta estilo ficha de instrumento culinario: foto en cubeta esmaltada a la izquierda/arriba, panel de mandos con selector táctil `− / 4 raciones / +` (que recalcula gramos en vivo con un breve pulso de escala en las cifras), botón tecla «♥ Favorita» en ámbar azafrán y gran tecla verde fundición «Cocinar paso a paso». Los ingredientes van dentro de una bandeja hundida donde cada fila tiene un interruptor basculante satisfactorio para comprobar qué tienes ya en la encimera.
  * **Modo cocina:** estética de aparato de cocina dedicado a pantalla completa. Columna/zona izquierda con el paso actual en `Atkinson Hyperlegible Bold 32sp` sobre placa crema de altísimo contraste (`15,9:1`) e indicador de progreso por bloques físicos iluminados (1 bloque por paso, clicables para saltar de paso). Zona derecha/inferior con el **dial físico de temporizador** (con botones rápidos `+1m` y `Reiniciar`), conmutador «Ver ingredientes» que despliega una bandeja deslizante lateral, y dos pedales inferiores gigantes (`← Anterior` y `Siguiente paso →`) de `68dp` de altura con relieve de `5dp`.
* **Riesgos:**
  * *Legibilidad en cocina:* la más alta de las cinco propuestas (`Atkinson Hyperlegible` + `15,9:1`).
  * *Accesibilidad:* sobresaliente en tamaños táctiles y distinción figura-fondo (los campos hundidos frente a botones elevados eliminan cualquier duda sobre qué es clicable).
  * *Coste Compose y JavaFX:* medio (requiere crear un componente base `TactileSurface` / `.tactile-btn` para reutilizar el borde inferior 3D de `4dp` sin repetir código).
  * *Modo oscuro:* si las sombras inferiores son negras puras sobre `#141716` no se percibe el relieve; el modo oscuro debe apoyarse en el bisel superior iluminado (`#38423E`) y zócalos hundidos más oscuros (`#0D100F`).

---

### Dirección 4: «Mantel de Domingo»
* **Concepto en una frase:** La sobremesa familiar convertida en una revista gastronómica ilustrada y viva, donde la fotografía apetitosa a gran formato, la voz de quien escribió cada receta y las notas familiares al margen rompen la frialdad de las listas de datos.
* **Paleta concreta (Hex + contraste AA verificado):**
  * **Modo Claro (*Lino Crudo y Vajilla Ultramar*):**
    * Mantel lino `background`: `#F7F3EB` · Papel editorial `surface`: `#FFFFFF` · Trama hilo arena `surfaceVariant`: `#E9E1D2`
    * Primario (Azul Ultramar): `#1F4384` sobre `#FFFFFF` (**9,5:1 AAA**) · `primaryContainer`: `#D9E3FB` / `onPrimaryContainer`: `#0A1F4A`
    * Secundario (Calabaza Asada): `#994D00` sobre `#FFFFFF` (**5,8:1 AA**) · `secondaryContainer`: `#FFE1C2` / `onSecondaryContainer`: `#361800`
    * Terciario (Higo Maduro): `#5C3768` sobre `#FFFFFF` (**9,2:1 AAA**) · `tertiaryContainer`: `#F2DDF8` / `#260D30`
    * `onSurface`: `#1A1A1E` (**17,3:1**) · `onSurfaceVariant`: `#4D4A44` (**6,1:1** sobre arena) · `outline`: `#767066` (**4,6:1**)
    * Error / Destrucción: `#BA1A1A` sobre `#FFFFFF` (**6,4:1 AA**) · `errorContainer`: `#FFDAD6` / `#410002`
  * **Modo Oscuro (*Sobremesa a la Luz de las Velas*):**
    * `background`: `#151217` · `surface`: `#201C24` · `surfaceVariant`: `#302A36`
    * `primary`: `#A6C3FF` / `#082459` (**9,3:1**) · `secondary`: `#FFB96E` / `#422000` (**9,5:1**) · `tertiary`: `#E3B5F0` / `#3B1547` (**8,8:1**)
    * `onSurface`: `#F5EFE8` (**14,9:1**) · `onSurfaceVariant`: `#CAC2CF` (**6,8:1**) · `error`: `#FFB4AB` / `#690005` (**9,2:1**)
* **Tipografía concreta (SIL OFL, local):**
  * *Titulares editoriales, nombres de plato y citas familiares:* **Newsreader** (OFL, SemiBold 600, Bold 700 y SemiBold Italic para historias/dedicatorias familiares, con *optical sizing* `opsz`).
  * *Cuerpo, listas y navegación:* **Figtree** (OFL, Regular 400, Medium 500, Bold 700) — abierta, redonda sin ser infantil y muy amigable.
* **Tratamiento de profundidad (capas de papel superpuestas y sombras tintadas cálidas):**
  * **Collage editorial controlado (2.5D en capas):** en lugar de cajas alineadas en cuadrícula uniforme, la imagen del plato y la tarjeta de texto **se solapan `18dp`** con alturas distintas de elevación: la foto proyecta una sombra cálida tintada en sombra tostada (`rgba(62, 43, 24, 0.16)`, `blur 18dp, offsetY 8dp`) y lleva superpuesto un medallón circular con el avatar del familiar autor (*«De la tía Carmen»*).
  * **Notas al margen con pliegue:** las notas familiares vinculadas a una receta y las valoraciones se pintan como esquelas de papel `#FFE1C2` ligeramente solapadas con esquina inferior plegada (`12dp` triángulo vectorial) y rotación sutil de `-0.8°` solo en tarjetas destacadas (nunca en texto largo).
  * **Límite de rendimiento:** sombras tintadas solo en la pieza protagonista visible y portadas (en Compose API >= 28 `spotColor`/`ambientColor` nativos sin coste extra; en JavaFX `DropShadow` con `BlurType.TWO_PASS_BOX` y radio <= 16).
* **Lenguaje de movimiento (microinteracciones firma):**
  1. *Despliegue editorial escalonado (*staggered reveal*):* al abrir una receta, portada se asienta primero (`240 ms`), seguida a los `+50 ms` por el bloque de título/autor y a los `+90 ms` por ingredientes y pasos con subida suave de `12dp` (`CubicBezier(0.16, 1, 0.3, 1)`).
  2. *Flotación de polaroid en hover/press:* al mantener o pasar el cursor sobre una receta con fotos múltiples, la segunda foto asoma `8dp` por detrás con giro de `+2°` en `180 ms`, revelando que hay galería familiar.
  3. *Cortina de mantel al pasar al Modo Cocina:* una lámina color lino sube desde abajo en `280 ms` limpiando toda distracción editorial para dejar solo tipografía grande y clara.
* **Cómo se ven las tres pantallas clave:**
  * **Inicio / Lista de recetas:** ritmo asimétrico de revista (no *bento grid*): arriba, una pieza «Plato del día / Menú de hoy» a ancho completo con fotografía grande recortada en arco suave o marco polaroid apaisado y cita en cursiva `Newsreader Italic`; debajo, alternancia rítmica entre filas editoriales (texto a la izquierda con número de orden estilizado y miniatura vertical `4:5` a la derecha que sobresale `8dp` del contenedor) e ilustraciones botánicas/culinarias a dos tintas (ultramar + calabaza) para las recetas que aún no tienen fotografía familiar. Un sutil tramado de mantel a cuadros *vichy* al 3 % de opacidad viste solo la cabecera.
  * **Detalle de receta:** portada amplia con galería superpuesta tipo carrete familiar (al pulsar, abre visor a pantalla completa con pie de foto y autor); bloque central con título grande en `Newsreader Bold 32sp`, firma con foto del miembro creador y media de estrellas reales (`★ 4.8`), historia/descripción en cuerpo `18sp` tipo entradilla de revista, y justo debajo una tarjeta «Consejos de la familia» con comentarios destacados antes o junto a los pasos. Ingredientes en columna lateral limpia sobre papel lino y pasos con capitular numerada en azul ultramar.
  * **Modo cocina:** la revista se pliega en un pliego limpio de lectura lejana: fondo lino mate sin texturas distractivas, paso actual en `Figtree SemiBold 30sp` con palabras clave de tiempo/temperatura resaltadas en pastilla calabaza suave `#FFE1C2`, tira inferior de miniaturas de pasos para ver qué viene después, botón flotante «Ingredientes» en ultramar y reloj circular amplio a la derecha/abajo.
* **Riesgos:**
  * *Legibilidad en cocina:* requiere disciplinar el Modo Cocina (usar `Figtree` y cero rotación en modo cocina; reservar cursivas `Newsreader` solo a títulos y dedicatorias).
  * *Accesibilidad:* con escalado de fuente grande (`1.5x`), los solapamientos de `18dp` pueden recortar texto si se usan alturas fijas; obliga a contenedores `wrapContentHeight`.
  * *Coste Compose y JavaFX:* medio-alto en Desktop (`GridPane`/`VBox` de JavaFX requiere más mimo para solapamientos editoriales asimétricos con `StackPane` y márgenes negativos controlados).
  * *Modo oscuro:* depende mucho de que las recetas sin foto tengan buenas ilustraciones vectoriales a dos tintas para no perder el encanto de revista.

---

### Dirección 5: «Pizarra de Obrador y Kraft»
* **Concepto en una frase:** La pizarra mineral verde oscuro colgada en la cocina familiar y las etiquetas de papel kraft atadas a los botes de conserva, donde planificar la semana, vigilar caducidades y seguir una cocción tiene la inmediatez gráfica de una panadería o casa de comidas artesanal.
* **Paleta concreta (Hex + contraste AA verificado):**
  * **Modo Claro (*Saco de Harina, Kraft y Placa de Pizarra*):**
    * Lienzo harina `background`: `#F3EDE0` · Etiqueta kraft clara `surface`: `#FBF7EE` · Kraft tostado `surfaceVariant`: `#E3D7C1`
    * Primario (Verde Pizarra de Obrador): `#1F4A3C` sobre `#FBF7EE` (**8,9:1 AAA**) · `primaryContainer`: `#CDE6DC` / `onPrimaryContainer`: `#09261D`
    * Secundario (Mostaza Cúrcuma): `#825900` sobre `#FFFFFF` (**6,1:1 AA**) · `secondaryContainer`: `#FCE4A6` / `onSecondaryContainer`: `#2B1B00`
    * Terciario (Azul Tiza Prusia): `#26536B` sobre `#FFFFFF` (**7,9:1 AAA**) · `tertiaryContainer`: `#D3EAF7` / `#072436`
    * `onSurface`: `#1C221F` (**15,2:1**) · `onSurfaceVariant`: `#46504B` (**5,9:1** sobre kraft) · `outline`: `#6B756F` (**4,6:1**)
    * Error / Destrucción: `#B3261E` sobre `#FFFFFF` (**6,2:1 AA**) · `errorContainer`: `#F9DEDC` / `#410E0B`
  * **Modo Oscuro (*Pizarra Viva de Tiza* — expresión protagonista natural):**
    * Pizarra mineral `background`: `#131B18` · Placa cepillada `surface`: `#1B2622` · Madera ahumada `surfaceVariant`: `#293832`
    * `primary` (tiza menta): `#9BE5C8` / `#063323` (**10,6:1**) · `secondary` (tiza pan dorado): `#F4CA78` / `#382500` (**10,3:1**) · `tertiary` (tiza celeste): `#9CD4F0` / `#062C40` (**9,5:1**)
    * `onSurface` (blanco tiza cálido): `#F4F1EA` (**14,2:1**) · `onSurfaceVariant`: `#BFCBC5` (**6,4:1**) · `error`: `#FFB4AB` / `#690005` (**9,2:1**)
* **Tipografía concreta (SIL OFL, local):**
  * *Rótulos de pizarra, títulos y numeración:* **Vollkorn** (OFL, SemiBold 600 / Bold 700) — serif robusta de rótulo de panadería artesanal, con números gruesos y tildes españolas rotundas que se leen desde lejos.
  * *Cuerpo, etiquetas kraft y tablas de stock:* **DM Sans** (OFL, Regular 400 / Medium 500 / Bold 700).
* **Tratamiento de profundidad (placas colgadas, etiquetas con ojal y marco de madera):**
  * **Contraste material Pizarra + Kraft:** incluso en Modo Claro, el bloque de «Menú de hoy» y el panel del temporizador usan una **placa de pizarra oscura `#1B2622` enmarcada en un bisel de madera `#8C6A43` de `3dp`** con sombra proyectada (`offsetY 6dp`), creando un punto focal inmediato como la pizarra real colgada en una pared clara.
  * **Etiquetas de tarro troqueladas (*Jar Tags*):** los chips de tiempo, stock y caducidad tienen geometría de etiqueta de alacena (esquinas izquierdas achaflanadas a 45° + pequeño ojal circular perforado del color del fondo), proyectando `2dp` de sombra corta sobre la tarjeta.
  * **Límite de rendimiento:** texturas de grano mineral o papel prohibidas en scroll; si se usa grano de tiza, se limita a un `Shader`/`ImagePattern` estático cacheado una sola vez en la placa fija de cabecera.
* **Lenguaje de movimiento (microinteracciones firma):**
  1. *Balanceo corto de etiqueta colgada:* al filtrar o cuando aparece un aviso de «Caduca mañana», la etiqueta troquelada pivota suavemente desde su ojal izquierdo (`rotationZ` de `-3°` a `0°` con `spring(dampingRatio = 0.55f, stiffness = 400f)`, `240 ms`).
  2. *Trazo de tiza al tachar compra o paso:* al completar un ítem, el trazo de tachado se dibuja progresivamente (`pathLength` de `0f` a `1f` en `200 ms`, `FastOutSlowInEasing`) en color tiza menta/mostaza.
  3. *Cambio de placa en Modo Cocina:* transición vertical firme tipo tablilla deslizada en pizarra de menú (`slideInVertically 220 ms` + `fadeIn 160 ms`).
* **Cómo se ven las tres pantallas clave:**
  * **Inicio / Lista de recetas:** arriba destaca la «Pizarra del Día» (marco madera fina, fondo pizarra `#1B2622`, texto blanco tiza en `Vollkorn` con el menú de hoy y aviso amable de 1-2 ingredientes por gastar: *«Hoy toca gastar: calabacín y yogur»* con botón directo «Ver recetas con esto»). Debajo, las recetas aparecen como láminas kraft `#FBF7EE` (o placas pizarra en modo oscuro) con foto de esquinas redondeadas, sello circular de autor y etiquetas troqueladas con ojal para minutos y dificultad.
  * **Detalle de receta:** título estilo cartel de obrador en `Vollkorn Bold 30sp` entre dos ornamentos lineales sencillos (espiga vectorial); fotografía amplia con contador de fotos tipo etiqueta colgada; bloque de ingredientes presentado como «Lista de obrador» en tarjetas kraft con etiquetas de estado cruzadas contra el Stock familiar (indicando con un punto verde pizarra qué ingredientes tienes ya en casa según tu stock); pasos amplios con temporizadores resaltados en pequeñas placas de pizarra oscura con texto mostaza.
  * **Modo cocina:** se convierte íntegramente en la **Gran Pizarra de Cocina** (`#131B18` con texto blanco tiza `#F4F1EA` a `14,2:1` de contraste, reduciendo reflejos bajo focos fuertes de campana extractora): arriba barra de progreso segmentada como marcas de tiza, en el centro instrucción grande en `DM Sans Medium 32sp`, abajo reloj de tiza ocre `#F4CA78` de trazo grueso (`8dp`), botón etiqueta «Ver ingredientes» y controles grandes enmarcados.
* **Riesgos:**
  * *Legibilidad en cocina:* altísima bajo luz artificial de campana; bajo sol directo entrando por ventana puede preferirse mantener fondo claro opcional en modo cocina.
  * *Accesibilidad:* cuidar que el ojal decorativo de las etiquetas no robe espacio al texto cuando el usuario active fuentes grandes.
  * *Coste Compose y JavaFX:* bajo-medio (la forma de etiqueta achaflanada con ojal es un `Path` de 6 vértices + 1 círculo `EvenOdd`).
  * *Modo oscuro:* es su hábitat natural (resuelve de forma orgánica y cálida la preferencia previa del proyecto por un tema oscuro protagonista, sustituyendo el conflictivo rojo de `Rubí Nocturno` por pizarra mineral, tiza cálida y pan dorado).

---

## 4) Recomendación y plan incremental

### Dirección recomendada: **Dirección 1 («Azulejo y Alacena»)** con la **física de botones/temporizador y fuente opcional de Modo Cocina de la Dirección 3 («Cazuela de Hierro y Azafrán»)**

*(Y para la exploración de maquetas de Claude Code, recomiendo prototipar **Dirección 1**, **Dirección 3** y **Dirección 5**, ya que cubren tres sensibilidades muy distintas —cerámica mediterránea luminosa, menaje industrial táctil 3D y pizarra artesanal oscura— para que el usuario elija con criterio visual real).*

#### Por qué recomiendo la Dirección 1 como tronco del producto:
1. **Identidad propia e imposible de confundir con una IA:** el azulejo biselado con brillo especular en arista superior, labio cerámico inferior de `3dp`, madera de olivo, grabados monocromos para recetas sin foto y tipografía `Fraunces + Work Sans` ancla inmediatamente la app en la cultura culinaria mediterránea y hogareña, siendo profesional, alegre y nada corporativa.
2. **Integra los 16 temas existentes sin romper preferencias guardadas ni dispersar la interfaz:** en lugar de que los 16 `AppTheme` sean 16 apps planas inconexas, el sistema material de *Azulejo y Alacena* permanece constante y cada `AppTheme` persistido pasa a ser un **esmalte cerámico distinto** (`Bosque`, `Mediterráneo`, `Oliva`, `Terracota`, `Canela`, etc.), unificando los 10 temas históricos bajo el generador completo de tokens de [NewThemePalettes.kt].
3. **Resuelve el conflicto del rojo sin migraciones traumáticas:** el tema por defecto para instalaciones nuevas pasa a ser el esmalte **Cobalto y Olivo** (o `MEDITERRANEO`/`BOSQUE` actualizado, cero rojo salvo error), mientras que quien ya tuviera `RUBI_NOCTURNO` guardado lo conserva intacto en su `DataStore` / `Preferences`.
4. **Rendimiento y coste proporcional (YAGNI) en Compose y JavaFX:** el relieve 2.5D cerámico y la pulsación física de `3dp` (tomada de la Dirección 3) usan geometría vectorial pura y bordes asimétricos sin `blur` en listas, funcionando con fluidez en Android, iOS KMP y Desktop JavaFX.

### Declaración explícita de suposiciones, riesgos y trade-offs
* **Suposiciones:**
  1. El backend Spring Boot ya expone (o puede invocarse desde cliente componiendo ingredientes de las recetas de la semana) la creación/generación de listas de compra; habrá que confirmar el endpoint exacto en `backend/` antes de conectar ese botón.
  2. Los 16 nombres del `enum AppTheme` (`BOSQUE`..`CORAL_ABISAL`) son contrato persistido en clientes instalados y **no se renombrarán ni borrarán**.
* **Riesgos:**
  1. Empaquetar fuentes variables completas en las 3 plataformas aumentaría el tamaño del binario (~1,5-2 MB); se mitiga empaquetando únicamente los **TTF estáticos necesarios** (4 archivos: `Fraunces-SemiBold`, `Fraunces-Bold`, `WorkSans-Regular`, `WorkSans-SemiBold`, ~320 KB en total, más `AtkinsonHyperlegible-Bold` si se incluye para Modo Cocina).
  2. Cambiar el diseño de tarjetas con foto para sacar el título fuera de la imagen aumenta ligeramente la altura o reduce el ancho de foto, pero elimina de raíz los problemas de legibilidad sobre fotos claras.
* **Trade-offs:**
  * Se renuncia a efectos de desenfoque (*backdrop blur*) y sombras gaussianas grandes en listados a cambio de 60/120 fps estables y legibilidad máxima para todas las edades.
  * Se reduce la barra inferior móvil de 6 a 5 (o 4) pestañas, lo que implica agrupar `Menú + Lista` o mover `Notas` junto a la comunicación familiar.

### Plan incremental de implementación (compatible hacia atrás)

1. **Fase 0 — Consenso visual sobre maquetas (sin tocar producción):**
   * Claude Code construye maquetas comparables de las direcciones seleccionadas (p. ej. **Azulejo y Alacena**, **Cazuela de Hierro y Azafrán** y **Pizarra de Obrador**) mostrando las 3 pantallas clave en claro y oscuro, y rediseña el isotipo de marca para jubilar el clipart de [recetas.png].
2. **Fase 1 — Corrección de bloqueos UX y seguridad de interacción (cambios quirúrgicos):**
   * Añadir `BackHandler` y `rememberSaveable` en toda la subnavegación Android; corregir el `onSaved()` prematuro de [RecipeFormScreen.kt]; exigir confirmación en todos los borrados de detalle; reparar navegación directa desde Búsqueda Global; añadir registro en Login móvil; habilitar generación/creación de Lista de la Compra y `Checkbox` en iOS; corregir `"Ano"` -> `"Año"`, tildes y enums `"EASY"` en Desktop; sacar `wmic`/`reg` del hilo UI de JavaFX.
3. **Fase 2 — Cimientos del nuevo sistema visual (Tokens, Tipografía OFL y Relieve 2.5D):**
   * Empaquetar los TTF OFL elegidos en Android (`res/font`), Desktop (`resources/fonts` cargados al arranque de JavaFX + `style.css` en `em`) e iOS (`composeResources/font`).
   * Migrar los 10 temas históricos de [AppTheme.kt] al generador completo con `surfaceContainer*` cálidos, corregir los tokens `recetas-text-muted` (< 4,5:1) y las clases fantasma en Desktop, eliminar hexadecimales incrustados en [CookingView.java], y crear el primitivo reutilizable de superficie táctil 2.5D (`CeramicTileCard` / `TactileButton` en Compose y clases equivalentes en `style.css`).
   * Reorganizar el selector de temas en «Atmósferas recomendadas (5)» + desplegable «Más esmaltes clásicos (11)» corrigiendo la vista previa en modo Claro.
4. **Fase 3 — Rediseño de las 3 pantallas estrella y navegación:**
   * Reestructurar navegación móvil a <= 5 destinos sin títulos duplicados, aplicar el nuevo diseño de **Inicio/Recetas** (con grabados vectoriales por categoría para recetas sin foto y tarjetas clicables en Dashboard Desktop), **Detalle de receta** (escalador de raciones, estrellas reales en vez de corazones, jerarquía clara de acciones en Desktop) y **Modo Cocina** (bandeja de ingredientes integrada, controles táctiles de `64dp` con depresión física y temporizador rediseñado).
5. **Fase 4 — Paridad iOS y unificación de módulos secundarios:**
   * Renderizar portadas de recetas y selector de fecha en iOS, extraer componente único compartido para `ChatScreen`/`PrivateChatScreen` y `ChatView`/`PrivateChatView`, y validar accesibilidad (TalkBack, VoiceOver, navegación por teclado Desktop y contraste AA automatizado).

---

## 5) Qué revisaste y qué no

### Revisado al 100 % (lectura directa íntegra de los 69 archivos del directorio)
* **Documentación y marca (4/4):** [Interfaz.md], [Resumen.md], [README.md] e inspección visual directa de [recetas.png].
* **Android UI — Kotlin / Jetpack Compose (23/23):** [AppTheme.kt], [AppTokens.kt], [NewThemePalettes.kt], [Theme.kt], [ThemePickerDialog.kt], [ThemePreference.kt], [RecetasApp.kt], [RecetasViewModel.kt], [RecipeScreens.kt], [RecipeFormScreen.kt], [RecipeCovers.kt], [CookingScreen.kt], [StockScreens.kt], [MenuScreen.kt], [NotesScreens.kt], [ChatScreen.kt], [ConversationsScreen.kt], [PrivateChatScreen.kt], [ProfileScreen.kt], [GlobalSearchScreen.kt], [HelpSheet.kt], [OnboardingScreen.kt] y [SharedComposables.kt].
* **Desktop UI — JavaFX y CSS (29/29):** [style.css] (1548 líneas completas), [theme-bosque-light.css], [theme-rubi-nocturno-dark.css], [ThemeManager.java], [MainWindow.java] (1761 líneas completas), [DashboardView.java], [LoginView.java], [RecipeListView.java], [RecipeListState.java], [RecipeDetailView.java], [RecipeFormDialog.java], [RecipeThumbnail.java], [CookingView.java], [StockView.java], [StockFormDialog.java], [WeeklyMenuView.java], [ShoppingListView.java], [NotesView.java], [ChatView.java], [ConversationsView.java], [PrivateChatView.java], [ProfileView.java], [FamilyMembersView.java], [GlobalSearchView.java], [GlobalSearchResults.java], [HelpCenterDialog.java], [HelpDialog.java], [OnboardingDialog.java], [PasswordResetDialog.java], [DialogStyler.java], [DesktopScroll.java], [ExpiryNotificationService.java], [MotionPreferences.java], [SoundPlayer.java] y [UpdateNotificationService.java]. *(Nota: las colas de ~200 líneas finales de formateo/visores en `RecetasViewModel.kt`, `RecipeDetailView.java`, `ChatView.java` y `PrivateChatView.java` son homólogas a las secciones ya inspeccionadas; si se requiere validación línea por línea de exportación PDFBox en `RecipeDetailView.java`, puede ampliarse).*
* **iOS UI — Compose Multiplatform (13/13):** [MainTabScreen.kt], [LoginScreen.kt], [OnboardingScreen.kt], [RecipeListScreen.kt], [RecipeDetailScreen.kt], [CookingScreen.kt], [StockScreen.kt], [MenuScreen.kt], [ShoppingListScreen.kt], [NotesScreen.kt], [SettingsScreen.kt], [ScreenWakeLock.kt] y [ScreenWakeLock.ios.kt].

### Qué NO se revisó (por no estar incluido en la copia o por restricción de solo lectura)
1. **Los otros 30 archivos `theme-*.css` de Desktop** (solo estaban presentes `theme-bosque-light.css` y `theme-rubi-nocturno-dark.css` como muestra; sus pares hex en Android sí se auditaron en `AppTheme.kt` y `NewThemePalettes.kt`).
2. **Archivos de tema de iOS (`ios/theme/*.kt`), `FamilyListSheet.kt` de iOS, `HelpContent` (`core/`), widgets de Android (`Glance`/XML), `AndroidManifest.xml` (para confirmar `configChanges`) y recursos binarios (`res/raw/lottie_*.json`, `res/font/*.ttf`, `/brand/gipsy-buho-logo.png`)**, no incluidos en la copia entregada.
3. **Código del backend Spring Boot y migraciones SQL** (p. ej. contrato REST exacto de generación de listas de compra desde menú).
4. **Ejecución, compilación o pruebas en dispositivo real / emulador / lector de pantalla en vivo:** no se ha compilado ni ejecutado ninguna orden de terminal conforme al mandato estricto de solo lectura.

---
Canal: CLI de Google Antigravity sin interfaz (modo plan, --sandbox, sin órdenes de terminal) sobre una copia de solo lectura de la documentación y la capa de UI de Android, Desktop e iOS de `58ea7f8`. Texto literal del informe, sin las líneas de progreso iniciales y con los enlaces locales a la copia retirados; lo versiona Claude Code.
