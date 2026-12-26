Commit: 6b45a32dea1902079e5ffe7e4465b418512d1202
Evidencia-SHA256: aae12e418ad411b2a7c8a87f436f4ba7b24d89642ea76d2f6b8d35422c7afb5d
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 1 de 3 sobre el rango completo (`53ca3d3..6b45a32`) de `feat-2026-12-26-pizarra-android-sesion`** (sucesora de `feat-2026-12-25-pizarra-android` y `feat-2026-12-26-pizarra-android`).

El diseño de `SessionCallFactory` + `AuthInterceptor` + `TokenRefreshAuthenticator` + `SessionStore.session` cierra bien el escenario principal de **R335** (una foto en preparación ya no sale con el token de otra cuenta), cierra **H279** en modo cocina sin pasos y mejora la experiencia familiar al no expulsar a la pantalla de acceso cuando falla la red o el servidor durante una renovación de token.

Sin embargo, el cambio añadido en `useServer()` (`RecetasViewModel.kt:415-431`) para cerrar la sesión antes de cambiar la dirección del servidor introduce una regresión determinista en Android real (**H280**, Alta): al limpiar `SessionStore` antes de comprobar `_isLoggedIn.value`, el colector de `familyIdFlow` en `init` se dispara de forma síncrona sobre `Dispatchers.Main.immediate`, pone `_isLoggedIn.value = false` y **salta por completo `wipeLocalCaches()`**, dejando sin borrar los datos familiares de Room y sin incrementar `cacheGeneration`. Además, `uploadAvatar` y `uploadFamilyAvatar` saltan a `Dispatchers.IO` antes de entrar en `asOneSession` (**H281**, Media, introducido en este cambio), y `RecetasViewModel.updateDisplayName` mantiene el estado visible en memoria sin comprobar cuenta (**H282**, Baja, anterior a esta tarea).

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:**
  - **H280 (Alta, introducido por `6b45a32`):** cambiar o restaurar la dirección del servidor con sesión abierta ya no vacía Room ni invalida la caché local (`wipeLocalCaches()` no llega a ejecutarse en Android real).
- **Conviene corregir en el mismo parche de `RecetasViewModel.kt` (o aplazable si se acepta su ventana estrecha):**
  - **H281 (Media, introducido por `6b45a32`):** `uploadAvatar` y `uploadFamilyAvatar` cambian a `Dispatchers.IO` antes de capturar la sesión con `asOneSession`; sustituir `withContext(Dispatchers.IO)` por el auxiliar `asOneSession` ya existente lo cierra en dos líneas.
- **Puede ir a una tarea posterior (no impide aprobar):**
  - **H282 (Baja, anterior a esta tarea, ya anotado en `docs/roadmap.md:97` para el 6.2):** `RecetasViewModel.updateDisplayName` aún escribe `_displayName` y emite aviso sin comprobar `account()`, aunque `UserRepository` ya protege `SessionStore`.
  - **Aplazados ya trazados:** R329, R336 y R337 al sprint 3.2; H270.3 (filtro «Con lo que hay en casa» sin tildes ni caducados); R311 y R312 en escritorio (sprint 5); consultas sin numerar de miembros, presencia, estadísticas y ranking; y residuos declarados (3.1, 3.2, 5, 6.1 y resto del 6.2: R18, R23, R25, R26 y revocación en servidor).
  - **Validación física obligatoria antes de sacar versión:** teléfono real, TalkBack real, `Hyphens.Auto` con diccionarios de español del dispositivo y Android 15 o posterior.

---

## 1. Dictamen sobre las correcciones (`7bd4a32..6b45a32`)

| Cambio | Valoración de diseño, riesgo y efecto en lo que ve la familia |
|---|---|
| **Fotos y sincronización atadas a la sesión (`SessionStore`, `SessionCallFactory`, `AuthInterceptor`, `TokenRefreshAuthenticator`, `AppContainer`, `Repositories`, `UserRepository`, `RecetasViewModel`)** | **Buen diseño general; cierra el escenario principal de R335, con dos detalles a corregir (H281 y H282).** `SessionStore.open()` escribe servidor, tokens e identidad en una sola operación y genera un identificador de sesión único (`Any()`), retirando los setters sueltos de tokens/usuario/correo. `SessionCallFactory` etiqueta cada llamada Retrofit en el momento de prepararla usando `ThreadLocal.asContextElement`, que viaja entre hilos en corrutinas y conserva la sesión externa si se anida. `AuthInterceptor` impide salir peticiones cuya sesión haya terminado (`IOException`) y sigue dejando pasar imágenes (Coil) y WebSocket con la sesión actual, etiquetándolas para que también puedan renovar. `TokenRefreshAuthenticator` solo renueva, repite o cierra la sesión que lanzó la petición. `SyncRepository.syncing()` envuelve `pullOnce` y `pushThenPull` dentro del `syncMutex` y `asOneSession`, y `NonCancellable` preserva el elemento de contexto. Si cambia la cuenta durante la subida de una foto, quien entra después no recibe avisos de error ajenos. Queda abierta la ventana de salto a `Dispatchers.IO` en `uploadAvatar` y `uploadFamilyAvatar` (**H281**), y el `_displayName` en memoria en `RecetasViewModel.updateDisplayName` (**H282**, anterior). |
| **No salir de la cuenta al fallar la renovación sin red o con fallo del servidor (`TokenRefreshAuthenticator.kt:66-81`)** | **Mejora clara para la familia, sin regresión visible.** Cuando el servidor responde `400`, `401` o `403` (`REFUSED`), o cuando un segundo `401` consecutivo demuestra que el token renovado tampoco vale, se cierra solo esa sesión (`clear(session)`). En cambio, ante `503`, `429`, cortes de red o JSON truncado/incompleto, lanza `IOException` y deja la sesión abierta: en el supermercado o durante un reinicio del servidor la familia no es expulsada a la pantalla de acceso, `SyncWorker` reintenta al volver la red y las pantallas muestran su contenido local o un aviso de error recuperable. |
| **Cerrar la sesión antes de cambiar de servidor (`RecetasViewModel.kt:415-431`, `TokenRefreshAuthenticator.kt:49-50`)** | **El orden `clear()` → cambiar URL evita enviar el token al nuevo servidor, pero introduce la regresión H280.** La lectura `baseUrlProvider()` antes de `sessionStore.tokensOf(session)` en `TokenRefreshAuthenticator`, junto con `sessionStore.clear()` antes de guardar la URL nueva en `useServer()`, impide que el `refreshToken` o el `accessToken` de un servidor salgan hacia otro. Sin embargo, mover `sessionStore.clear()` por encima de `if (_isLoggedIn.value)` rompe el vaciado local de Room en Android real (**H280**). |
| **Modo cocina sin pasos (`CookingScreen.kt:171`)** | **Cerrado (H279), sin regresiones.** Cuando `steps.isEmpty()`, ya no se muestra la pista de deslizar ni usar volumen durante los 3 primeros segundos, manteniéndose la pista cuando sí hay pasos (incluido un único paso, donde deslizar o subir volumen pasa a «¡Buen provecho!»). Cubierto por `RecipeDetailScreenTest.sinPasosTambienSePuedeCocinar` y la mutación `j20`. |

---

## 2. Hallazgos (numerados desde H280)

### H280 — Alta — Cambiar o restaurar la dirección del servidor con sesión abierta deja sin vaciar Room ni invalidar la caché local

**Impide aprobar. Regresión introducida por este cambio (`6b45a32`).**

- **Archivo y líneas:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:175-181, 286-295, 415-431` (en relación con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/core/SessionStore.kt:176-188` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:430-431`).
- **Escenario concreto:**
  1. Ana tiene sesión iniciada (`_isLoggedIn.value == true`) en un móvil compartido y los datos de su familia guardados en Room (recetas, despensa, notas, listas de la compra).
  2. Abre **Perfil → Ajustes → Servidor**, escribe otra URL y pulsa **Guardar** (o pulsa **Por defecto** si estaba en un servidor distinto), invocando `saveServerBaseUrl()` o `resetServerBaseUrl()` en el hilo principal.
  3. `useServer()` ejecuta `container.sessionStore.clear()` (`RecetasViewModel.kt:421`) **antes** de comprobar `if (_isLoggedIn.value)` (`424`).
  4. Dentro de `SessionStore.clear()`, `preferences.edit { clear(); ... }` elimina de inmediato en memoria `access_token` y `family_id` (por lo que `authRepository.isLoggedIn` pasa a `false`) y acto seguido ejecuta `_familyId.value = null` (`SessionStore.kt:187`).
  5. En Android real, `viewModelScope` corre sobre `Dispatchers.Main.immediate`. Al emitir `null` desde el hilo principal, el colector de `RecetasViewModel.init` (`175-181`) se reanuda de forma **síncrona** dentro de `SessionStore.clear()`, ve `id == null && _isLoggedIn.value && !container.authRepository.isLoggedIn` y llama a `sessionEnded()`, que pone `_isLoggedIn.value = false` (`289`).
  6. Al volver `clear()` a `useServer()`, se guarda la dirección nueva y la rama `if (_isLoggedIn.value)` (`424`) evalúa a **`false`**.
  7. Resultado: `wipeLocalCaches()` **no se ejecuta nunca** en ese camino. Room conserva intactos todos los datos familiares de Ana mientras la app queda en la pantalla de acceso, `pendingWipe` sigue en `false`, `cacheGeneration` no se incrementa (un ACK de `SyncRepository` en vuelo sigue pasando `acceptsAcks()`) y, si `cacheServer` era `null` tras actualizar, entra por error en la rama `else if` reservada para sesiones ya cerradas.
  8. Antes de `6b45a32`, `_isLoggedIn.value` se comprobaba antes de `sessionStore.clear()`. La nueva prueba `RecetasViewModelTest.kt:535-552` no lo detecta porque usa un doble de `SessionStore` que no actualiza `familyIdFlow` en `clear()`, corre con `StandardTestDispatcher` y no comprueba `clearAllTables()`, `invalidateCache()` ni `pendingWipe`.
- **Propuesta mínima:** Capturar `val wasLoggedIn = _isLoggedIn.value` antes de `container.sessionStore.clear()` en `RecetasViewModel.kt:421` y usar `if (wasLoggedIn)` en `424`. Añadir una prueba con `SessionStore` real y `Dispatchers.Unconfined` (como en `RequestSessionTest`) que verifique tanto el orden `clear()` → cambio de URL como que Room se vacía y `invalidateCache()` se ejecuta al cambiar o restaurar el servidor con sesión abierta.

### H281 — Media — `uploadAvatar` y `uploadFamilyAvatar` saltan a `Dispatchers.IO` antes de atar la sesión con `asOneSession`

**Introducido por este cambio (`6b45a32`, corrección de R335). No bloquea por sí solo si se asume su ventana estrecha, pero conviene corregirlo junto a H280 al ser dos líneas en el mismo archivo.**

- **Archivo y líneas:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:571-576, 713-717, 2083-2084` (en contraste con `1223`, `1693` y `1881`; junto a `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/UserRepository.kt:40-48` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:572-581`).
- **Escenario concreto:**
  1. Ana elige una foto para su perfil (`uploadAvatar`) o para el grupo familiar (`uploadFamilyAvatar`).
  2. Mientras que los otros tres envíos de fotos (`launchUploadPhoto`, `sendPrivateImage` y `sendChatImage`) usan el auxiliar `asOneSession { ... }` del `ViewModel` —que captura `sessionStore.session` de forma síncrona en `Main.immediate` antes de pasar a `Dispatchers.IO`—, estos dos llaman directamente a `withContext(Dispatchers.IO)` y solo invocan `sessionStore.asOneSession` dentro del repositorio, una vez planificado el hilo IO.
  3. Si `Dispatchers.IO` está ocupado y entre el despacho y el inicio del bloque IO Ana cierra sesión y entra Luis, `sessionStore.asOneSession` (y `val session = sessionStore.session` en `UserRepository.kt:41`) capturan la sesión de Luis.
  4. La foto elegida por Ana se comprime y sube con el token de Luis: en `uploadAvatar` sustituye el avatar de Luis en el servidor y lo guarda en su `SessionStore.avatarUrl`; en `uploadFamilyAvatar` actualiza la imagen del grupo con la identidad de Luis.
  5. `RequestSessionTest.kt:264-267` no cubre esta ventana porque el cambio de cuenta se inyecta dentro de `SlowPhotos.openFile`, cuando la ejecución ya está en `Dispatchers.IO` dentro de `asOneSession`.
- **Propuesta mínima:** En `RecetasViewModel.kt:575` y `717`, sustituir `withContext(Dispatchers.IO)` por el auxiliar `asOneSession` (`RecetasViewModel.kt:2083`), manteniendo `sessionStore.asOneSession` en los repositorios para llamadores directos (al ser anidado, conserva la sesión capturada en el hilo principal).

### H282 — Baja — Una respuesta tardía de `updateDisplayName` todavía actualiza `_displayName` y avisa en la sesión siguiente

**Anterior a esta tarea (ya apuntado en `docs/roadmap.md:97` para el sprint 6.2; en `6b45a32` se protegió `UserRepository` pero no el `ViewModel`). Aplazable al sprint 6.2.**

- **Archivo y líneas:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:701-711` (en relación con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/UserRepository.kt:33-38`).
- **Escenario concreto:**
  1. Ana edita su nombre en Perfil y pulsa Guardar (`updateDisplayName`).
  2. Mientras `PATCH /users/me` está en vuelo, Ana cierra sesión y entra Luis en el mismo teléfono.
  3. Al llegar la respuesta, `UserRepository.updateDisplayName` ya no escribe en `SessionStore` (`during(session)` devuelve `false`), pero devuelve el `UserResponseDto` al `ViewModel`.
  4. `RecetasViewModel.updateDisplayName` no comprueba `account()` (a diferencia de `loadAccountStatus` en `335` y `uploadAvatar` en `718`): escribe `_displayName.value = response.displayName` y emite `"Nombre actualizado"` (o `"Error al actualizar el nombre"` si falla), mostrando el nombre de Ana en el Perfil de Luis hasta que vuelva a iniciar sesión o reiniciar la app.
- **Propuesta mínima:** Capturar `val account = account()` antes de `viewModelScope.launch` en `RecetasViewModel.kt:701` y comprobar `if (account() != account) return@launch` antes de actualizar `_displayName` y emitir el aviso.

---

## 3. Dictamen sobre el rango completo (`53ca3d3..6b45a32`)

### 3.1. Navegación con cinco apartados y claridad de textos
- **Cinco apartados (`Recetas`, `Planificar`, `Despensa`, `Familia`, `Perfil`):** la familia encuentra todas las funciones anteriores sin rutas perdidas. *Recetas* reúne la pizarra «Hoy» (tocar un hueco abre Planificar; tocar un plato abre su receta aunque el filtro de despensa la oculte; «Gastar pronto → Ver recetas» activa el filtro de casa), buscador sin tildes en título/descripción/ingredientes, filtros combinables, ordenación, detalle con raciones/despensa/`+ Lista`/valoraciones y modo cocina (también sin pasos cuando hay ingredientes). *Planificar* agrupa *Menú* y *Compra* con selector partido persistente (`rememberSaveable`). *Despensa* mantiene búsqueda, filtros («Lo que caduca antes», «Queda poco»), detalle y formulario. *Familia* muestra *Chat familiar* y *Chat privado* con contadores arriba y *Notas* debajo (`ConversationsScreen` guía hacia Perfil → Miembros para abrir el primer privado). *Perfil* mantiene datos personales, cambio y creación de familia, «En casa», ranking, Miembros (con presencia y botón de privado), Ajustes (Tema/sonido/hápticos, Centro de ayuda, Buscar actualizaciones y Servidor plegable), Cuenta y Cerrar sesión. «Buscar en todo» y «Actualizar» están disponibles en los cinco apartados; «Salir de la aplicación» desaparece de forma coherente en Android.
- **Textos y ayuda:** naturales, breves y sin jerga («1½ l», «¼ l», «<0,01 kg», «Caduca mañana», «Queda 1 por comprar», «Gastar pronto»). `HelpContent.kt` coincide con los cinco apartados, los rótulos reales y el comportamiento de añadir varios platos a una misma comida.

### 3.2. Fidelidad a `DESIGN.md` e inspección de `capturas/`
El código sigue los colores, tipografía (`Vollkorn` con `lnum` y `Libre Franklin`), regla del oro (incluida la excepción documentada del toque en los dibujos de tiza), desgaste de tiza (`chalkWriting()` conserva `120/255 ≈ 47 %`) y contraste `>= 4,5:1` en los 17 temas (`AppThemeTest.kt`). Revisión directa de las 13 capturas actuales en `capturas/`:
- `hoy.png` y `hoy-2x.png`: pizarra «Hoy» con marco de roble sobre estraza, comida actual en oro con subrayado a pulso, hueco discontinuo, «Gastar pronto» y «Ver recetas >» legibles sin recortes en 1x y 2x, con separación clara entre «Espinacas frescas» y «hoy».
- `menu.png` y `menu-1.5x.png`: semana en pizarra fiel a `DESIGN.md`, hoy recuadrado a pulso en oro y «Desayuno  Tostadas» en una línea a 1,5x. (Las particiones sin guion de «Croquet / as» y «Ensalad / a» responden a que Robolectric no incluye diccionarios de guionado de español; `Hyphens.Auto` sigue pendiente de comprobación en teléfono real.)
- `ingredientes.png`, `ingredientes-2x.png` e `ingredientes-noche.png`: contraste claro y oscuro nítido, círculos continuos y discontinuos, fracciones (`¼ l`), `+ Lista` / `En la lista` y tachado de tiza sin recortes a 2x.
- `familia.png` y `familia-2x.png`: fichas de papel con canto sobre estraza, insignias doradas con tinta y apilado vertical a ancho completo a 2x (`fontScale >= 1.4f`).
- `cocina-2x.png`: «Anterior» y «Siguiente» ajustan tamaño en una línea sin recortes a 2x (la flecha izquierda oscura se debe únicamente a que la captura aísla `CookButtons` sin el `LocalContentColor provides board.chalk` de `CookingScreen.kt:207`).
- `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`: aro dorado con desgaste de tiza, cifras alineadas (`tnum, lnum`) centradas al mismo tamaño en 1x y 2x, y botones `+ 1 min` y `Empezar` en una línea incluso girado (`231 dp`, `2x`).

### 3.3. Lector de pantalla, letra grande, claro y oscuro
- **Lector de pantalla:** semántica cuidada y verificada por `SpokenOnceTest`, `RecipeDetailScreenTest`, `ChatSheetScreenTest` y `FamilyChangeScreenTest` (`AddButton`, `UnreadBadge`, `MyAvatar`, valoración media agrupada en `RecipeDetail`, `+ Lista` fuera de `Role.Checkbox` con cantidad en `stateDescription`, `ChatSheet` con autor oculto a accesibilidad y fotos tocables aparte, `MenuScreen` con descripciones de día/comida y zonas táctiles `>= 48 dp`, presencia en `ProfileScreen` por forma y texto, encabezados `heading()`). Pendiente de comprobación con TalkBack real.
- **Letra grande:** `TodayBoard`, `NoteForm`, `FamilyScreen`, `CookingScreen`, `MenuScreen` e `IngredientLine` se adaptan sin cajas de alto fijo ni recortes; la barra inferior acota la escala a `1,15x` para conservar legibles los cinco rótulos. `Hyphens.Auto` sigue sin comprobar en teléfono real.
- **Claro y oscuro:** contraste correcto en los 17 temas (`AppThemeTest`), bordes nocturnos en mensajes propios y en `Face`, y barras del sistema coordinadas (`BoardSystemBar`, `BehindSystemBars`). Pendiente de comprobación en Android 15 o posterior.

### 3.4. Aislamiento entre cuentas y familias
- **Resuelto en el rango:**
  - `activeFamilyId` expone `sessionStore.familyIdFlow` y `collectOf` filtra por familia activa las colecciones de Room en `RecetasApp`, `RecipeBookScreen` y `ProfileScreen`. Al cambiar de familia se cierran al instante chats, receta abierta y modo cocina (`key(activeFamilyId)` sin desvanecimiento), nota, producto, hoja del menú, lista abierta y diálogos de borrado/renombrado/miembros.
  - «+ Lista» vincula `household` a `recipe.familyId`, comprueba familia, cuenta y permiso antes y dentro de la transacción (deshaciendo si cambian), y emite avisos por `familyMessage` cancelado al cambiar de familia.
  - Chats privados y avisos: `chatVisit` descarta aperturas tardías, `key(current.conversationId)` separa borrador y diálogos por interlocutor, `privateChatIn(conversationId)` vincula envío de texto/foto y vaciado a la conversación elegida, `stopChatBadge()` limpia contadores al salir o cambiar de familia/cuenta, `markSectionSeen` no envía confirmaciones tardías y cambiar de apartado cierra la búsqueda global.
  - R335: las peticiones Retrofit (incluidas las fotos de chats y recetas y la sincronización completa) quedan atadas a la sesión de apertura en `SessionCallFactory` / `AuthInterceptor` / `TokenRefreshAuthenticator`.
- **Pendiente de cerrar antes de aprobar o en tareas posteriores:**
  - **H280 (Alta, bloqueante):** cambiar o restaurar servidor con sesión abierta omite `wipeLocalCaches()` en Android real.
  - **H281 (Media):** ventana de salto a `Dispatchers.IO` en `uploadAvatar` y `uploadFamilyAvatar`.
  - **H282 (Baja, anterior, 6.2):** `_displayName` en memoria en `RecetasViewModel.updateDisplayName`.
  - **Residuos anteriores ya declarados:** R18, R23, R25, R26 y revocación en servidor (sprint 6.2), y consultas sin numerar de miembros/presencia/estadísticas/ranking.

### 3.5. Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`)
- **`CONTINUAR.md:7579-7595`:** coincide con el código y los aplazamientos (incluidos R329, R336 y R337 en 3.2, R10/R335, renovación sin red y cambio de servidor), con la salvedad práctica de **H280** al elegir otro servidor con sesión abierta.
- **`DESIGN.md`:** coherente con los tokens, tipografía, regla del oro y su excepción, desgaste de tiza, fichas, etiquetas, tachado y componentes de Android.
- **`docs/roadmap.md:29, 44-50, 97`:** refleja correctamente el adelanto de R10 en el 6.2, lo hecho de 8.0b a 9.3 y perfil, lo pendiente del 9.4, el nivel H y los residuos del 2.3c (donde la parte de `UserRepository` y `uploadAvatar` ya queda cubierta aquí y permanece `RecetasViewModel.updateDisplayName`).
- **`HANDOFF.md`:** coherente con `log.txt`, `evidencia.json`, `tests.txt` (625 pruebas), `scan.txt`, `mutaciones/resultados.txt` (106/106), la sucesión de tareas, los aplazamientos y las validaciones pendientes.

---

## 4. Validación

### Ejecutada en esta revisión (solo lectura)
- Lectura de `encargo-antigravity.md`, `diff-correccion.patch` (1.309 líneas), `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/errores.mjs` y `mutaciones/resultados.txt` dentro de `C:/tmp/w7/.superpowers/revision-64/` (y, antes de leer la restricción de ruta del encargo, lectura inicial de `docs/operations/modelos-multiagente.md`, `docs/operations/piloto-gobernanza.md`, `.agents/review-ledger.yaml`, `HANDOFF.md`, `docs/operations/LECCIONES_OPERATIVAS.md` y `docs/operations/CONTEXTO_PERMANENTE_AGENTES.md`).
- Lectura de los archivos completos en `fuentes/`: `SessionStore.kt`, `AppContainer.kt`, `AuthInterceptor.kt`, `SessionCallFactory.kt`, `TokenRefreshAuthenticator.kt`, `UserRepository.kt`, `Repositories.kt`, `RecetasViewModel.kt`, `CookingScreen.kt`, `ProfileScreen.kt`, `RecetasApp.kt`, `MainSections.kt`, `HelpContent.kt`, `RecipeDetailScreen.kt`, `RecipeBookScreen.kt`, `RecipeBookPieces.kt`, `RecipeBook.kt`, `RecipeKitchen.kt`, `RecipeScreens.kt`, `RecipeFormScreen.kt`, `RecipeInput.kt`, `MenuScreen.kt`, `WeekBoard.kt`, `ChatSheet.kt`, `ConversationsScreen.kt`, `PrivateChatScreen.kt`, `ChatScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ShoppingEditors.kt`, `GlobalSearchScreen.kt`, `SharedComposables.kt`, `PizarraPieces.kt`, `AppTheme.kt`, `Pizarra.kt`, `CONTINUAR.md` (entrada vigente), `DESIGN.md`, `roadmap.md`, `HANDOFF.md`, y las pruebas `RequestSessionTest.kt`, `AuthRepositoryUserChangeTest.kt`, `SessionChangeSyncTest.kt`, `UserRepositoryTest.kt`, `RecetasViewModelTest.kt`, `RecipeDetailScreenTest.kt`, `SpokenOnceTest.kt`, `FamilyChangeScreenTest.kt`, `ChatSheetScreenTest.kt` y `AppThemeTest.kt`.
- Inspección visual directa en alta resolución de las 13 capturas de `capturas/`: `hoy.png`, `hoy-2x.png`, `menu.png`, `menu-1.5x.png`, `ingredientes.png`, `ingredientes-2x.png`, `ingredientes-noche.png`, `familia.png`, `familia-2x.png`, `cocina-2x.png`, `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`.
- Comprobación de `evidencia.json` (`commit` `6b45a32dea1902079e5ffe7e4465b418512d1202`, `base_commit` `53ca3d38ce47b29bc0dfa81e16266009eaad34ab`, `supersedes` `["feat-2026-12-25-pizarra-android", "feat-2026-12-26-pizarra-android"]`, 65 `owned_paths`, perfil `android` con `exit_code: 0`), recálculo manual de las 51 clases de `tests.txt` (**625 pruebas, 0 omitidas, 0 fallos o errores**), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas, 0 bloqueantes) y `mutaciones/resultados.txt` (**106 de 106** detectadas, coincidente con las 106 entradas de `mutaciones/errores.mjs`).
- Revisión estática de aislamiento de sesiones, cambio de servidor, concurrencia de corrutinas/OkHttp y privacidad entre cuentas y familias con criterios de `owasp-security`.

### No ejecutada
- Sin ejecución de comandos, Gradle, compilación, pruebas unitarias, mutaciones ni escaneos independientes (encargo en solo lectura sin comandos).
- Sin cálculo independiente del SHA-256 de `evidencia.json` ni verificación con `git` sobre el repositorio.
- Sin reproducción dinámica de H280, H281 ni H282 (proceden del análisis estático completo sobre `RecetasViewModel`, `SessionStore`, `UserRepository` y `Dispatchers.Main.immediate`).
- Sin prueba en teléfono real, con TalkBack, con diccionarios reales de `Hyphens.Auto` ni en Android 15 o posterior (también sin ejecutar por el implementador).
- Sin ejecución automatizada de `owasp-compliance-checker` (no disponible en esta sesión; no se emite PASS de cumplimiento OWASP).

No se han modificado archivos, creado commits ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
