Commit: 67db824e43cb2ae125e2f4e4ba8e76bf475c86d7
Evidencia-SHA256: 2d5bbc77682f94a5a6ca8fd555e5b4929f775fc961e24c05b60880e693f61c81
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 3 de 3 sobre el rango completo (`53ca3d3..67db824`) de `feat-2026-12-26-pizarra-android-sesion`** (sucesora de `feat-2026-12-25-pizarra-android` y `feat-2026-12-26-pizarra-android`). Solo cambia Android; no modifica servidor, contratos ni esquema de Room, y fusionarlo en `main` no despliega nada ni publica versión.

**R343 y R344 quedan resueltos** de forma limpia, quirúrgica y respaldada por pruebas deterministas con `TestCoroutineScheduler` + `StandardTestDispatcher` y mutaciones (`k9`, `k10`). Lo corregido en `02a04be..67db824` **no empeora nada en lo que ve la familia al entrar**: un toque repetido en «Entrar» o un cambio de servidor cancela inmediatamente la llamada HTTP en vuelo (`suspendCancellableCoroutine` de Retrofit) y espera al `Mutex` (`oneLogin`) solo el breve tiempo necesario si un vaciado local ya estaba en curso; el acceso anulado nunca entra por sorpresa, nunca deja tokens huérfanos ni contamina el siguiente intento y nunca muestra un error caducado de otro intento.

Abro un único hallazgo menor **H283 (Baja, aplazable)**, que no afecta al aislamiento familiar ni a la integridad de datos y **no impide aprobar ni fusionar en `main`**. Mantengo `APROBADA_CON_RESERVAS` por las comprobaciones en dispositivo físico pendientes antes de publicar APK a la familia y por los residuos trazados para tareas posteriores.

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:** nada (`0` Bloqueantes, `0` Altas, `0` Medias).
- **Puede ir a una tarea posterior (no impide aprobar ni fusionar en `main`):**
  - **H283 (Baja, introducido con el mecanismo de `loginJob` en esta tarea):** cancelar también un acceso en curso si `saveServerBaseUrl` rechaza una URL mal escrita en la pantalla de entrada (`RecetasViewModel.kt:412-421`, `RecetasApp.kt:261-265`), aplazable al **9.4** (rediseño de la entrada) o **6.2**.
  - **Aplazamientos ya trazados en `docs/roadmap.md` y `HANDOFF.md`:** **R345** y **R346** (anteriores a esta tarea, ya apuntados en `docs/roadmap.md:29`), **R340**, **H282**, **R18**, **R23**, **R25**, resto de **R26** y revocación de sesión en servidor al **6.2**; **R329**, **R336**, **R337**, confirmaciones de borrado desde detalle y formularios al **3.2**; «Atrás» y giro en formularios al **3.1**; lista de la compra desde el menú y **R311/R312** (escritorio) al **5**; reconexión del chat al **6.1**; filtro «Con lo que hay en casa» sin tildes ni caducados (**H270.3**); consultas sin numerar de miembros, presencia, estadísticas y ranking; y nota media en el listado de recetas (depende del servidor).
  - **Validación física obligatoria antes de publicar APK a la familia** (compatible con la decisión del usuario del 2026-12-24 de no compilar ni desplegar hasta cerrar lo nuevo): teléfono real, TalkBack real, `Hyphens.Auto` con diccionarios de español del dispositivo, Android 15 o posterior, cambio de servidor entre dos orígenes reales y diálogo de edición de mensajes a `411 dp`.

---

## 1. Dictamen sobre las correcciones de la ronda 3 (`02a04be..67db824`)

### 1.1. R343 — Acceso anulado cuya respuesta ya había fallado (`Repositories.kt:449-463`, `RecetasViewModel.kt:272`)
- **Evaluación:** resuelto. En `AuthRepository.login`, la consulta `api.families()` sigue traduciendo excepciones de red a `role = null` para no impedir la entrada si solo falla la consulta de rol, pero ahora inmediatamente después ejecuta `currentCoroutineContext().ensureActive()` dentro del bloque `try { ... } catch (e: CancellationException) { sessionStore.clear(session); throw e }`.
- Si la continuación de `api.families()` ya había reanudado con `IOException`/`HttpException` antes de cancelarse el `Job` (donde `DispatchedTask` entrega la excepción original antes que `CancellationException`), `ensureActive()` detecta la cancelación, entra en el `catch` externo, limpia exclusivamente la sesión abierta por ese intento (`sessionStore.clear(session)`) y relanza.
- Comprobación del tramo sin suspensión hasta publicar la entrada: entre `ensureActive()` (`Repositories.kt:457`) y `_isLoggedIn.value = true; refresh()` (`RecetasViewModel.kt:269-270`) solo se ejecutan `sessionStore.during(session) { sessionStore.setActiveFamily(...) }` (síncrono bajo el monitor de `SessionStore`), la vuelta de `login()` y asignaciones a `MutableStateFlow` más `refresh()` (no suspendida; lanza una corrutina aparte). Todo corre en el hilo principal (`viewModelScope`) sin ningún punto de suspensión ni posibilidad de intercalar otro clic en «Entrar» o cambio de servidor.
- En `RecetasViewModel.login`, `.onFailure { if (isActive) onError(...) }` evita mostrar a la familia el error del intento anulado aunque su fallo hubiese llegado antes de la anulación (tanto en `api.login` como en `api.families`).
- **Evidencia:** `RequestSessionTest.kt:384-414` cubre de forma determinista ambos puntos (`LOGIN` y `FAMILIES`), haciendo fallar también el segundo intento (Luis) y comprobando que no se entra, no quedan token ni familia, Luis no pide entrar con el token de Ana y solo se muestra el error de Luis. Mutaciones `k3` y `k10` cazadas.

### 1.2. R344 — Exclusión mutua del acceso completo incluido el vaciado (`RecetasViewModel.kt:252-274`)
- **Evaluación:** resuelto. `private val oneLogin = Mutex()` sustituye a `previous?.cancelAndJoin()`. Cada toque en «Entrar» cancela inmediatamente el `loginJob` anterior y lanza el nuevo esperando en `oneLogin.withLock`.
- Si un intento anterior ya está dentro de `clearLocalData()` (`withContext(Dispatchers.IO) { database.clearAllTables() }` en `AppContainer.kt:79`), `withContext` no devuelve ni libera el `Mutex` hasta que `clearAllTables()` termina en IO; y si entre medias se lanzan uno o varios intentos adicionales y se cancelan mientras esperan en `oneLogin.withLock`, `Mutex.lock()` los retira de la espera sin soltar el cerrojo que sigue poseyendo el primero. Solo cuando termina el vaciado y el primero suelta `oneLogin` comienza el último intento vigente (y si había un `wipeJob` de `logout()`/`useServer()`, el nuevo intento sigue esperando en `wipeJob?.join()`).
- **Efecto en la experiencia al entrar:** positivo. Si el primer acceso está esperando red (`api.login` o `api.families`), `loginJob?.cancel()` cancela el `Call` de Retrofit de inmediato y libera `oneLogin` sin esperar al timeout de red; solo retiene al siguiente durante el vaciado local de Room, que es exactamente lo necesario para no borrar datos recién sincronizados.
- **Evidencia:** `RequestSessionTest.kt:417-450` retiene el vaciado de Luis (`NonCancellable`), lanza dos intentos más de Ana y verifica con ambos dueños previos posibles (`ana` y `eva`) que ningún intento llama al servidor ni guarda tokens hasta terminar el vaciado. Mutaciones `k2` y `k9` cazadas.

### 1.3. Estabilidad de las pruebas de sesión (`RequestSessionTest.kt:497-501`)
- `List<Job>.finish` añade `withBusyIO { }` tras `joinAll()` para esperar a que el hilo de `Dispatchers.IO` termine de entregar el aviso en `Dispatchers.Unconfined` antes de evaluar `messages`. Coherente con las 0 fallas de 150 ejecuciones declaradas; las pruebas nuevas de R343 y R344 usan `StandardTestDispatcher(scheduler)` sin depender de hilos reales.

---

## 2. Hallazgos (numerados desde H283)

### H283 — Baja — Una URL de servidor mal escrita al pulsar «Entrar» no anula un acceso anterior todavía en curso

- **Decisión:** **aplazable** (al sprint **9.4** al rediseñar la pantalla de entrada, o al **6.2**). **No impide aprobar ni integrar en `main`.**
- **Origen:** introducido junto con la cancelación por `loginJob` en esta tarea (`02a04be`, sin cambios en `67db824`), sobre el comportamiento previo de `LoginScreen` (que no deshabilita el botón mientras se entra).
- **Archivos:** `RecetasViewModel.kt:412-421`, `RecetasApp.kt:261-281`.
- **Escenario concreto:**
  1. Ana introduce credenciales válidas contra un servidor válido lento `S1` y pulsa «Entrar» (`loginJob` queda en curso hacia `S1`).
  2. Antes de que `S1` responda, Ana edita el campo `Servidor` para cambiar a otro servidor, pero omite `https://` o escribe una URL inválida, y vuelve a pulsar «Entrar» (o «¿Has olvidado tu contraseña?»).
  3. `saveServerBaseUrl()` captura `IllegalArgumentException`, muestra el error de URL y devuelve `false` antes de llegar a `useServer()`. Como `loginJob?.cancel()` solo se llama en `useServer()` y `login()`, el intento previo hacia `S1` sigue vivo.
  4. Segundos después responde `S1`: Ana entra en `S1` (pese a haber querido cambiar de servidor) o el error de `S1` sobrescribe en pantalla el aviso de URL no válida.
- **Riesgo:** puramente de UX. No hay fuga entre cuentas ni entre familias y `serverUrlStore.baseUrl` no cambia, por lo que nunca salen credenciales a otro origen.
- **Propuesta mínima:** añadir `loginJob?.cancel()` dentro del `catch (ex: IllegalArgumentException)` de `RecetasViewModel.saveServerBaseUrl` (en `ProfileScreen` es un no-op porque `loginJob` ya terminó), y en el sprint 9.4 indicar estado de carga en `LoginScreen`.

---

## 3. Dictamen sobre el rango completo (`53ca3d3..67db824`)

### 3.1. Navegación con cinco apartados y claridad de textos
- **Cinco apartados (`Recetas`, `Planificar`, `Despensa`, `Familia`, `Perfil` en `RecetasApp.kt:132-138` y `MainSections.kt`):** toda la funcionalidad anterior sigue accesible y bien ubicada. *Recetas* reúne la pizarra «Hoy» (tocar un hueco lleva a *Planificar*; tocar un plato abre la receta aunque el filtro de despensa esté activo; «Gastar pronto → Ver recetas» activa el filtro de casa), búsqueda sin tildes en título, descripción e ingredientes, etiquetas combinables, ordenación, detalle con raciones (hasta 100), comparación con despensa, `+ Lista`, fotos, valoraciones y modo cocina (también si la receta solo tiene ingredientes). *Planificar* agrupa *Menú* y *Compra* con selector partido persistente (`rememberSaveable`). *Despensa* conserva búsqueda, filtros («Lo que caduca antes», «Queda poco»), detalle y formulario. *Familia* muestra *Chat familiar* y *Chat privado* con sus contadores arriba y *Notas* debajo (`ConversationsScreen.kt:95` guía a Perfil → Miembros para iniciar el primer privado). *Perfil* reúne datos personales, cambio y creación de familia, «En casa», ranking, Miembros (con presencia y mensaje privado), Ajustes (Tema/sonido/hápticos, Centro de ayuda, Buscar actualizaciones y Servidor plegable), Cuenta y Cerrar sesión. «Buscar en todo» y «Actualizar» están disponibles en los cinco apartados; «Salir de la aplicación» desaparece de forma natural en Android.
- **Textos y ayuda (`HelpContent.kt`, `RecipeKitchen.kt`, `RecipeBook.kt`):** lenguaje claro, directo y sin jerga técnica («1½ l», «¼ l», «<0,01», «Caduca mañana», «Queda 1 por comprar», «Gastar pronto»). `HelpContent.kt` describe con exactitud los cinco apartados, los rótulos visibles y el comportamiento real del menú (añadir otro plato a la misma comida).

### 3.2. Fidelidad a `DESIGN.md` e inspección de `capturas/`
Los colores de `Pizarra.kt` y `AppTheme.kt`, la tipografía (`Vollkorn` con `lnum` y `Libre Franklin`), la regla del oro (con la excepción del toque en los dibujos de tiza), el desgaste de tiza (`chalkWriting()` mantiene `120/255 ≈ 47 %`) y el contraste `>= 4,5:1` en los 17 temas (`AppThemeTest`) se corresponden con `DESIGN.md`.

Inspección directa de las 13 capturas de `capturas/` (controles dibujados por prueba con datos de ejemplo; sin cambios de pantallas desde la ronda 1):
- `hoy.png` y `hoy-2x.png`: pizarra «Hoy» con marco de roble sobre estraza, comida en curso en oro con subrayado a pulso, hueco discontinuo, «Gastar pronto» y «Ver recetas >» legibles sin recortes en `1x` y `2x`, apilando limpiamente en `2x`.
- `menu.png` y `menu-1.5x.png`: semana en pizarra fiel a `DESIGN.md`, hoy recuadrado a pulso en oro y «Desayuno  Tostadas» en una línea a `1,5x` (las particiones «Croquet / as» y «Ensalad / a» proceden de la falta de diccionarios de guionado en Robolectric; `Hyphens.Auto` sigue pendiente de comprobar en teléfono real).
- `ingredientes.png`, `ingredientes-2x.png` e `ingredientes-noche.png`: contraste claro y oscuro nítido, círculos continuos y discontinuos, fracciones (`¼ l`), `+ Lista` / `En la lista` y tachado de tiza sin solapamientos en `2x`.
- `familia.png` y `familia-2x.png`: fichas de papel con canto sobre estraza, insignias en oro con tinta y paso a columna a ancho completo en `2x` (`fontScale >= 1.4f`).
- `cocina-2x.png`: «Anterior» y «Siguiente» ajustan su tamaño en una línea sin partirse a `2x` (la flecha izquierda oscura se debe únicamente a renderizar `CookButtons` aislado sin el `LocalContentColor provides board.chalk` de `CookingScreen.kt:207`).
- `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`: aro dorado con desgaste de tiza, cifras alineadas (`tnum, lnum`) centradas al mismo tamaño en `1x` y `2x`, y botones `+ 1 min` y `Empezar` completos en una línea incluso girado y a `2x`.

### 3.3. Lector de pantalla, letra grande, claro y oscuro
- **Lector de pantalla:** semántica bien resuelta en todo el rango (`AddButton`, `UnreadBadge`, `MyAvatar`, valoración media agrupada en `RecipeDetail`, `+ Lista` separado del `Role.Checkbox` con la cantidad en `stateDescription`, `ChatSheet` con autor oculto a accesibilidad y fotos tocables con descripción propia, `MenuScreen` con descripciones completas de día/comida y zonas táctiles `>= 48 dp`, presencia en `ProfileScreen` con punto relleno/hueco y `contentDescription`, encabezados `heading()`). Pendiente de validación con TalkBack real.
- **Letra grande:** `TodayBoard`, `NoteForm`, `FamilyScreen`, `CookingScreen`, `MenuScreen` e `IngredientLine` se adaptan sin cajas de alto fijo ni texto cortado; la barra inferior acota la escala a `1,15x` para mantener legibles los cinco rótulos. `Hyphens.Auto` queda pendiente en teléfono real.
- **Claro y oscuro:** contraste cubierto en los 17 temas, bordes nocturnos en mensajes propios (`ChatSheet.kt:349`) y en `Face` (`PizarraPieces.kt:398`), y coordinación de barras del sistema (`BoardSystemBar`, `BehindSystemBars`). Pendiente de comprobación en Android 15 o posterior.

### 3.4. Aislamiento entre cuentas y familias
- **Protegido en el rango completo:**
  - `activeFamilyId` apunta directo a `sessionStore.familyIdFlow` y `collectOf` filtra por familia activa en `RecetasApp`, `RecipeBookScreen` y `ProfileScreen`. Al cambiar de familia se cierran de inmediato chats, receta abierta y modo cocina (`key(activeFamilyId)` sin animación de salida), nota, producto, hoja del menú, lista abierta y diálogos de borrado, renombrado o gestión de miembros.
  - «+ Lista» ata `household` a `recipe.familyId`, verifica familia, cuenta y permiso antes y dentro de la transacción (deshaciendo si cambian), y emite avisos por `familyMessage` retirados al cambiar de familia.
  - Chats y avisos: `chatVisit` descarta aperturas tardías, `key(current.conversationId)` aísla borrador y diálogos por conversación, `privateChatIn(conversationId)` ata envío de texto/imagen y vaciado a la conversación activa, `stopChatBadge()` limpia contadores al salir o cambiar de familia/cuenta, `markSectionSeen` no confirma tardíamente novedades no vistas y cambiar de apartado cierra la búsqueda global.
  - Sesiones, acceso y cambio de servidor: `SessionCallFactory` + `AuthInterceptor` + `TokenRefreshAuthenticator` + `SessionStore.session` atan las peticiones Retrofit (cinco subidas de imágenes y sincronización) a su sesión, protegen la renovación concurrente y ante cortes de red, evitan enviar credenciales al servidor nuevo, vacían Room al cambiar de servidor con sesión abierta y ahora, en `67db824`, garantizan además que un acceso anulado no entre aunque su fallo ya hubiera llegado y que ningún acceso nuevo comience hasta terminar el vaciado de otro anulado.
- **Caminos pendientes ya conocidos (anteriores a esta tarea y trazados fuera de ella):** `saveChatImageToGallery` (**R340**, 6.2), respuesta tardía de `RecipePhotoRepository.upload` escribiendo en Room ya vaciado (**R345**, 6.2), avisos «Foto añadida» / «Imagen del grupo actualizada» al cambiar de familia (**R346**, 6.2), `_displayName` tardío en `updateDisplayName` (**H282**, 6.2), consultas sin numerar de miembros/presencia/estadísticas/ranking y resto del 6.2 (**R18**, **R23**, **R25**, resto de **R26** y revocación en servidor).

### 3.5. Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`)
- **`CONTINUAR.md:7579-7596`:** refleja fielmente el comportamiento real del código en `67db824` (cinco apartados, `ChatSheet.kt`, `+ Lista`, avisos, cambio de familia, sesiones atadas a peticiones, cierre y vaciado al cambiar de servidor, anulación del acceso a medias y doble toque en «Entrar», foto de receta ligada a su familia) y los pendientes declarados.
- **`DESIGN.md`:** coincide con los tokens de color, tipografía, regla del oro y su excepción, desgaste de tiza (`>= 47 %`), piezas propias y campo de servidor visible en la entrada.
- **`docs/roadmap.md:29,44-50,97`:** refleja correctamente el adelanto de R10, el cierre de R26 dentro de la pantalla de entrada de Android (ahora completo con R343 y R344), el aplazamiento de **R340**, **R345**, **R346** y **H282** al sprint 6.2, y el estado real de 8.0b–9.3 y perfil frente al 9.4 pendiente.
- **`HANDOFF.md`:** coherente con `log.txt`, `evidencia.json`, `tests.txt` (633 pruebas), `scan.txt`, `mutaciones/resultados.txt` (116/116), las correcciones de las rondas 1 y 2 y los aplazamientos vigentes.

---

## 4. Validación

### Ejecutada en esta revisión (solo lectura)
- Lectura de `encargo-antigravity.md`, `diff-correccion.patch` (254 líneas), `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/errores.mjs` y `mutaciones/resultados.txt` dentro de `C:/tmp/w7/.superpowers/revision-64r3/` (y, al arrancar antes de leer la restricción de ruta del encargo, lectura inicial de `docs/operations/modelos-multiagente.md`, `docs/operations/piloto-gobernanza.md` y el comienzo de `.agents/review-ledger.yaml`).
- Lectura de los archivos completos en `fuentes/`: `SessionStore.kt`, `AppContainer.kt`, `AuthInterceptor.kt`, `SessionCallFactory.kt`, `TokenRefreshAuthenticator.kt`, `UserRepository.kt`, `Repositories.kt` (autenticación, familia, sincronización, compra y fotos), `RecetasViewModel.kt`, `RecetasApp.kt`, `MainSections.kt`, `HelpContent.kt`, `ProfileScreen.kt`, `RecipeDetailScreen.kt`, `RecipeBookScreen.kt`, `CookingScreen.kt`, `ChatSheet.kt`, `ConversationsScreen.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `PizarraPieces.kt`, `RecipeBookPieces.kt`, `MenuScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `GlobalSearchScreen.kt`, `RecipeKitchen.kt`, `RecipeBook.kt`, `Pizarra.kt`, `AppTheme.kt`, `SharedComposables.kt`, `RequestSessionTest.kt`, `AuthRepositoryUserChangeTest.kt`, `CONTINUAR.md` (tramo final), `DESIGN.md`, `roadmap.md` y `HANDOFF.md`.
- Inspección visual directa de las 13 capturas de `capturas/`: `hoy.png`, `hoy-2x.png`, `menu.png`, `menu-1.5x.png`, `ingredientes.png`, `ingredientes-2x.png`, `ingredientes-noche.png`, `familia.png`, `familia-2x.png`, `cocina-2x.png`, `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`.
- Comprobación de `evidencia.json` (`commit` `67db824e43cb2ae125e2f4e4ba8e76bf475c86d7`, `base_commit` `53ca3d38ce47b29bc0dfa81e16266009eaad34ab`, `supersedes` `["feat-2026-12-25-pizarra-android", "feat-2026-12-26-pizarra-android"]`, 65 `owned_paths`, perfil `android` con `exit_code: 0`), recuento independiente de las 51 clases de `tests.txt` (**633 pruebas, 0 omitidas, 0 fallos o errores**), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas, 0 bloqueantes) y `mutaciones/resultados.txt` (**116 de 116** detectadas, coincidente con las 116 entradas de `mutaciones/errores.mjs`).
- Revisión estática de concurrencia, cancelación cooperativa de corrutinas (`DispatchedTask`, `Mutex`, `withContext`), exclusión mutua del vaciado de Room y aislamiento entre cuentas y familias aplicando criterios de `owasp-security`.

### No ejecutada
- Sin ejecución de comandos, Gradle, compilación, pruebas unitarias, mutaciones ni escaneos independientes (encargo en solo lectura sin comandos).
- Sin cálculo independiente del SHA-256 de `evidencia.json` ni verificación directa con `git` sobre el repositorio.
- Sin prueba en teléfono real, con TalkBack, con diccionarios reales de `Hyphens.Auto`, en Android 15 o posterior, con dos servidores HTTP reales ni del diálogo de edición de mensajes a `411 dp` (tampoco ejecutado por el implementador).
- Sin ejecución automatizada de `owasp-compliance-checker` (no disponible en esta sesión; no se declara PASS de cumplimiento OWASP).

No se han modificado archivos, realizado commits ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
