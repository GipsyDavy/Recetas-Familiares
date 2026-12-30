Commit: 02a04bec226c1e1afc05fc2d3da722332bb128cc
Evidencia-SHA256: a696f5abafb02b40126be3a946e2362418e584ced142b60751797c84bce6ecfe
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 2 de 3 sobre el rango completo (`53ca3d3..02a04be`) de `feat-2026-12-26-pizarra-android-sesion`** (sucesora de `feat-2026-12-25-pizarra-android` y `feat-2026-12-26-pizarra-android`).

**H280 y H281 quedan cerrados**, junto con los hallazgos de Codex de la ronda 1 (**R338**, **R339**, **R341** y **R342**). Las correcciones sobre `02a04be` son quirúrgicas, coherentes con el diseño de sesiones del resto de la aplicación y **no empeoran nada en lo que ve la familia**: al contrario, evitan falsas confirmaciones en fotos de receta, cierres de sesión incompletos al cambiar de servidor y accesos duplicados o zombis al tocar dos veces «Entrar» o cambiar de servidor mientras se inicia sesión.

No abro ningún hallazgo nuevo a partir de **H283**. **Nada impide aprobar e integrar este cambio en `main`** (solo cambia Android; no despliega el servidor ni publica versión). El veredicto es `APROBADA_CON_RESERVAS` únicamente por las validaciones físicas todavía pendientes antes de sacar versión a la familia y por los residuos anteriores a esta tarea ya trazados en la hoja de ruta.

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:** nada (`0` bloqueantes ni hallazgos nuevos en el rango `53ca3d3..02a04be`).
- **Puede ir a tareas posteriores (no impide aprobar ni fusionar en `main`):**
  - **R340 (Media, anterior a esta tarea)** y **H282 (Baja, anterior a esta tarea)**: descarga manual de una imagen del chat a la galería con `container.httpClient` directo (`RecetasViewModel.kt:1998-2013`) y respuesta tardía de `RecetasViewModel.updateDisplayName` (`RecetasViewModel.kt:708-718`), ya apuntados para el sprint **6.2** en `docs/roadmap.md:29,97`.
  - **Aplazamientos ya trazados:** R329, R336 y R337 al **3.2**; «Atrás» y giro en formularios al **3.1**; borrados y formularios al **3.2**; lista de la compra desde el menú y R311/R312 (escritorio) al **5**; reconexión del chat al **6.1**; resto de sesión y avisos del chat al **6.2** (R18, R23, R25, resto de R26 y revocación en servidor); H270.3 (filtro «Con lo que hay en casa» sin tildes ni caducados); consultas sin numerar de miembros, presencia, estadísticas y ranking; y nota media en el listado de recetas (depende del servidor).
  - **Validación física obligatoria antes de publicar APK a la familia** (no bloquea fusionar en `main` con la decisión del usuario del 2026-12-24): prueba en teléfono real, TalkBack real, `Hyphens.Auto` con diccionarios de español del dispositivo, Android 15 o posterior y diálogo de edición de mensajes a `411 dp`.

---

## 1. Dictamen sobre las correcciones de la ronda 2 (`6b45a32..02a04be`)

| Hallazgo / cambio | Estado | Evaluación de diseño, riesgo y efecto en lo que ve la familia |
|---|---|---|
| **H280** — Vaciado local al cambiar o restaurar servidor con sesión abierta (`RecetasViewModel.kt:423-441`) | **Cerrado** | `useServer()` captura `val wasLoggedIn = _isLoggedIn.value` antes de `loginJob?.cancel()` y `container.sessionStore.clear()`. Aunque `clear()` emite `null` en `familyIdFlow` y el colector de `init` (`RecetasViewModel.kt:175-181`) ejecuta `sessionEnded()` de forma síncrona en `Dispatchers.Main.immediate`, la rama `if (wasLoggedIn)` se ejecuta igualmente: marca `pendingWipe = true`, incrementa `cacheGeneration` y vacía Room en IO. Si no había sesión abierta y `cacheServer` era `null`, conserva `before` para forzar el vaciado al entrar en el otro servidor. Verificado con `SessionStore` real y `Dispatchers.Unconfined` en `RequestSessionTest.kt:373-387` (elegir otro servidor y volver al de siempre) y por la mutación `k4`. Sin cambio negativo para la familia: al cambiar de servidor con sesión abierta sale a la entrada con el teléfono limpio. |
| **H281 / R338** — Captura de sesión antes de pasar a IO en fotos de perfil y grupo (`RecetasViewModel.kt:578-591,720-732,2088-2089`, `UserRepository.kt:39-47`, `Repositories.kt:574-583`) | **Cerrado** | `uploadAvatar` y `uploadFamilyAvatar` pasan a usar `asOneSession { ... }` del `ViewModel`, que captura `RequestSession(session)` de forma síncrona en el hilo principal (`Main.immediate`) antes de cambiar a `Dispatchers.IO`, igual que los otros tres envíos de imágenes. Quitar el `asOneSession` redundante de `UserRepository` y `FamilyMemberRepository` es coherente con los otros tres repositorios y ninguno tiene otro llamador; `UserRepository.uploadAvatar` mantiene además `sessionStore.during(session)` al guardar `avatarUrl`. Si cambia la cuenta incluso antes de arrancar el hilo IO, `AuthInterceptor` rechaza la subida con `IOException`, no sale ningún POST, no se toca `avatarUrl` y quien entra no ve ningún aviso. Verificado por `RequestSessionTest.kt:267-299` (saturando los hilos de IO con `withBusyIO` en los cinco caminos) y las mutaciones `j6` y `j7`. |
| **R339** — Acceso a medias al cambiar de servidor y doble toque en «Entrar» (`RecetasViewModel.kt:253-274,427`, `Repositories.kt:446-459`) | **Cerrado** | `useServer()` cancela `loginJob` y limpia `sessionStore` antes de guardar la dirección nueva. Un segundo toque en «Entrar» ejecuta `previous?.cancelAndJoin()`, de modo que solo queda un intento activo. En `AuthRepository.login`, si se anula durante `api.families()`, `catch (e: CancellationException)` limpia solo esa sesión (`sessionStore.clear(session)`) y relanza; al terminar `api.families()` (con éxito o con error de red), `sessionStore.during(session) { sessionStore.setActiveFamily(...) }` comprueba atómicamente bajo el monitor de `SessionStore` que esa sesión siga abierta y, si no, falla con `"La sesión se ha cerrado. Vuelve a entrar."` en lugar de publicar la familia ni `_isLoggedIn = true`. En `RecetasViewModel.login`, `CancellationException` no se pasa a `onError`, por lo que cambiar de servidor o volver a pulsar «Entrar» no muestra un falso mensaje de error a la familia. Verificado por `RequestSessionTest.kt:319-370`, `AuthRepositoryUserChangeTest.kt:115-137` y las mutaciones `k1`, `k2`, `k3`, `k5` y `k8`. |
| **R341** — Foto de receta atada a la familia al tocar y sin falsa confirmación (`RecetasViewModel.kt:1226-1236`, `Repositories.kt:1906-1914`) | **Cerrado** | `launchUploadPhoto` captura `val familyId = container.sessionStore.familyId ?: return` antes de suspender y lo pasa a `RecipePhotoRepository.upload(familyId, ...)`, que ahora falla con `checkNotNull(database.recipeDao().findByIdForFamily(recipeId, familyId)) { "La receta ya no está" }` en lugar de regresar en silencio. Si se cambia de familia mientras se comprime la imagen, la foto sube a la familia real de la receta (misma cuenta) y se confirma `"Foto añadida"`; si la receta ya no existe en esa familia (o la familia cambió antes de volver del selector), falla cerrado y muestra `"Error al subir la foto"` sin subir a otra familia ni mentir con `"Foto añadida"`. Verificado por `RequestSessionTest.kt:302-316` y las mutaciones `k6` y `k7`. |
| **R342** — Determinismo de las pruebas de sesión (`RequestSessionTest.kt:267-316,404-431`) | **Cerrado** | La prueba de los cinco envíos ya no espera un segundo fijo: recoge los `Job` lanzados (`started`) y espera su terminación completa (`finish`, con tope de seguridad de 20 s contra bloqueos), cubriendo tanto el cambio antes de entrar en IO (`withBusyIO`) como durante la apertura de la foto y el control positivo sin cambio. |

---

## 2. Hallazgos (numerados desde H283)

Sin hallazgos nuevos en esta ronda (**0 Bloqueantes, 0 Altas, 0 Medias, 0 Bajas**).

Resumen de hallazgos anteriores relevantes para trazabilidad:
- **Cerrados en `02a04be`:** **H280** (Alta, introducido en `6b45a32`), **H281** (Media, introducido en `6b45a32`), junto con **R338**, **R339**, **R341** y **R342**.
- **Anteriores a esta tarea, aplazados y trazados en `docs/roadmap.md`:** **H282** (Baja, `RecetasViewModel.kt:708-718`, sprint 6.2) y **R340** (Media, `RecetasViewModel.kt:1998-2013`, sprint 6.2), además de los residuos declarados en el encargo (3.1, 3.2, 5, 6.1 y resto del 6.2).

---

## 3. Dictamen sobre el rango completo (`53ca3d3..02a04be`)

### 3.1. Navegación con cinco apartados y claridad de textos
- **Cinco apartados (`Recetas`, `Planificar`, `Despensa`, `Familia`, `Perfil` en `RecetasApp.kt:132-138` y `MainSections.kt`):** la familia encuentra todas las funciones anteriores sin rutas perdidas. *Recetas* reúne la pizarra «Hoy» (tocar un hueco abre *Planificar*; tocar un plato abre la receta aunque el filtro de despensa la oculte; «Gastar pronto → Ver recetas» activa el filtro de casa), buscador sin tildes en título, descripción e ingredientes, filtros combinables, ordenación, detalle con raciones, comparación con despensa, `+ Lista`, fotos, valoraciones y modo cocina (también sin pasos cuando hay ingredientes). *Planificar* agrupa *Menú* y *Compra* con selector partido persistente (`rememberSaveable`). *Despensa* conserva búsqueda, filtros («Lo que caduca antes», «Queda poco»), detalle y formulario. *Familia* agrupa *Chat familiar* y *Chat privado* con contadores arriba y *Notas* debajo (`ConversationsScreen.kt:95-96` indica ir a Perfil → Miembros para iniciar el primer privado). *Perfil* mantiene datos personales, cambio y creación de familia, «En casa», ranking, Miembros (presencia y botón de mensaje privado), Ajustes (Tema/sonido/hápticos, Centro de ayuda, Buscar actualizaciones y Servidor plegable), Cuenta y Cerrar sesión. «Buscar en todo» y «Actualizar» siguen accesibles en los cinco apartados, y «Salir de la aplicación» se retira de forma natural en Android.
- **Textos y ayuda (`HelpContent.kt`, `RecipeKitchen.kt`, `RecipeBook.kt`):** naturales, claros y sin jerga técnica («1½ l», «¼ l», «<0,01 kg», «Caduca mañana», «Queda 1 por comprar», «Gastar pronto»). `HelpContent.kt` coincide con los cinco apartados, los rótulos reales de la interfaz y el comportamiento real del menú semanal (añadir varios platos a una comida).

### 3.2. Fidelidad a `DESIGN.md` e inspección de `capturas/`
El código respeta los colores de `Pizarra.kt` y `AppTheme.kt`, la tipografía (`Vollkorn` con `lnum` y `Libre Franklin`), la regla del oro (incluida la excepción documentada del toque en los dibujos de tiza), el desgaste de tiza (`chalkWriting()` conserva `120/255 ≈ 47 %`) y el contraste `>= 4,5:1` en los 17 temas (`AppThemeTest`). Inspección directa de las 13 capturas de `capturas/` (controles renderizados por prueba con datos de ejemplo; sin cambios de pantalla desde la ronda 1):
- `hoy.png` y `hoy-2x.png`: pizarra «Hoy» con marco de roble sobre estraza, comida en curso en oro con subrayado a pulso, hueco discontinuo, «Gastar pronto» y «Ver recetas >» legibles y sin recortes a `1x` y `2x`, con apilado limpio en `2x`.
- `menu.png` y `menu-1.5x.png`: semana en pizarra fiel a `DESIGN.md`, hoy recuadrado a pulso en oro y «Desayuno  Tostadas» en una línea a `1,5x` (las particiones sin guion en «Croquet / as» y «Ensalad / a» se deben a la ausencia de diccionarios de guionado en Robolectric; `Hyphens.Auto` sigue pendiente en teléfono real).
- `ingredientes.png`, `ingredientes-2x.png` e `ingredientes-noche.png`: contraste claro y oscuro limpio, círculos continuos y discontinuos, fracciones (`¼ l`), `+ Lista` / `En la lista` y tachado de tiza sin solapamientos en `2x`.
- `familia.png` y `familia-2x.png`: fichas de papel con canto sobre estraza, insignias doradas con tinta y apilado vertical a ancho completo a `2x` (`fontScale >= 1.4f`).
- `cocina-2x.png`: «Anterior» y «Siguiente» ajustan su tamaño en una línea sin recortarse a `2x` (la flecha izquierda oscura se debe solo a que la captura renderiza `CookButtons` aislado sin el `LocalContentColor provides board.chalk` de `CookingScreen.kt:207`).
- `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`: aro dorado con desgaste de tiza, cifras alineadas (`tnum, lnum`) centradas al mismo tamaño en `1x` y `2x`, y botones `+ 1 min` y `Empezar` legibles en una línea incluso girado y a `2x`.

### 3.3. Lector de pantalla, letra grande, claro y oscuro
- **Lector de pantalla:** semántica cuidada (`AddButton`, `UnreadBadge`, `MyAvatar`, valoración media agrupada en `RecipeDetail`, `+ Lista` fuera de `Role.Checkbox` con la cantidad en `stateDescription`, `ChatSheet` con autor oculto a accesibilidad y fotos tocables con descripción propia, `MenuScreen` con descripciones completas de día/comida y zonas táctiles `>= 48 dp`, presencia en `ProfileScreen` con forma rellena/hueca más `contentDescription`, encabezados `heading()`). Pendiente de comprobación con TalkBack real.
- **Letra grande:** `TodayBoard`, `NoteForm`, `FamilyScreen`, `CookingScreen`, `MenuScreen` e `IngredientLine` se adaptan sin cajas de alto fijo ni recortes; la barra de navegación limita la escala a `1,15x` para no partir los cinco rótulos. `Hyphens.Auto` queda pendiente en teléfono real.
- **Claro y oscuro:** contraste cubierto en los 17 temas, bordes nocturnos en mensajes propios (`ChatSheet.kt:349`) y en `Face` (`PizarraPieces.kt:398`), y barras del sistema coordinadas (`BoardSystemBar`, `BehindSystemBars`). Pendiente de comprobación en Android 15 o posterior.

### 3.4. Aislamiento entre cuentas y familias
- **Protegido en el rango completo:**
  - `activeFamilyId` apunta directo a `sessionStore.familyIdFlow` y `collectOf` filtra por familia activa en `RecetasApp`, `RecipeBookScreen` y `ProfileScreen`. Al cambiar de familia se cierran de inmediato chats, receta abierta y modo cocina (`key(activeFamilyId)` sin animación de salida), nota, producto, hoja del menú, lista abierta y diálogos de borrado, renombrado o gestión de miembros.
  - «+ Lista» vincula `household` a `recipe.familyId`, comprueba familia, cuenta y permiso antes y dentro de la transacción (deshaciendo si cambian), y emite avisos por `familyMessage` retirados al cambiar de familia.
  - Chats privados y avisos: `chatVisit` descarta aperturas tardías, `key(current.conversationId)` aísla borrador y diálogos por conversación, `privateChatIn(conversationId)` vincula envío de texto/imagen y vaciado a la conversación activa, `stopChatBadge()` limpia contadores al salir o cambiar de familia/cuenta, `markSectionSeen` no confirma tardíamente novedades no vistas y cambiar de apartado cierra la búsqueda global.
  - Sesiones y cambio de servidor: `SessionCallFactory` + `AuthInterceptor` + `TokenRefreshAuthenticator` + `SessionStore.session` atan las peticiones Retrofit (las cinco rutas de fotos y la sincronización) a la sesión con la que se prepararon, protegen la renovación concurrente y ante cortes de red, impiden enviar credenciales al servidor nuevo y, ahora también en `02a04be`, vacían Room al cambiar de servidor con sesión abierta y anulan accesos a medias o duplicados.
- **Caminos pendientes ya conocidos (anteriores a esta tarea y fuera de su alcance):** `saveChatImageToGallery` (R340, sprint 6.2), `_displayName` tardío en `RecetasViewModel.updateDisplayName` (H282, sprint 6.2), consultas sin numerar de miembros/presencia/estadísticas/ranking y los residuos del sprint 6.2 (R18, R23, R25, resto de R26 y revocación en servidor).

### 3.5. Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`)
- **`CONTINUAR.md:7579-7596`:** refleja con exactitud los cambios de `02a04be` (cierre de sesión antes de cambiar servidor, vaciado local, anulación de acceso a medias, doble toque en «Entrar», foto de receta ligada a su familia sin falsa confirmación) y los límites y pendientes declarados.
- **`DESIGN.md`:** coincide con los tokens, tipografía, regla del oro y su excepción, desgaste de tiza, piezas propias y comportamiento visible en Android (incluido el campo de servidor siempre visible en la pantalla de entrada).
- **`docs/roadmap.md:29,44-50,97`:** refleja correctamente el adelanto de R10, el cierre parcial de R26 en la pantalla de entrada de Android, el aplazamiento de R340 y H282 al sprint 6.2 y el estado de 8.0b–9.3 y perfil frente al 9.4 pendiente.
- **`HANDOFF.md`:** coherente con `log.txt`, `evidencia.json`, `tests.txt` (631 pruebas), `scan.txt`, `mutaciones/resultados.txt` (114/114), las correcciones de la ronda 1 y los aplazamientos vigentes.

---

## 4. Validación

### Ejecutada en esta revisión (solo lectura)
- Lectura de `encargo-antigravity.md`, `diff-correccion.patch` (613 líneas), `ronda1-codex.md`, `ronda1-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/errores.mjs` y `mutaciones/resultados.txt` dentro de `C:/tmp/w7/.superpowers/revision-64r2/` (y, antes de leer la restricción de ruta del encargo, lectura inicial de `docs/operations/modelos-multiagente.md`, `docs/operations/piloto-gobernanza.md` y el comienzo de `.agents/review-ledger.yaml`).
- Lectura de los archivos completos en `fuentes/`: `SessionStore.kt`, `AuthInterceptor.kt`, `SessionCallFactory.kt`, `TokenRefreshAuthenticator.kt`, `AppContainer.kt`, `UserRepository.kt`, `Repositories.kt` (secciones de autenticación, familia, recetas y fotos), `RecetasViewModel.kt`, `RecetasApp.kt`, `ProfileScreen.kt`, `RecipeDetailScreen.kt`, `HelpContent.kt`, `MainSections.kt`, `CookingScreen.kt`, `ChatSheet.kt`, `ConversationsScreen.kt`, `RecipeBookScreen.kt`, `MenuScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `PizarraPieces.kt`, `RecipeBookPieces.kt`, `PrivateChatScreen.kt`, `ChatScreen.kt`, `GlobalSearchScreen.kt`, `Pizarra.kt`, `AppTheme.kt`, `SharedComposables.kt`, `RecipeKitchen.kt`, `RecipeBook.kt`, `CONTINUAR.md` (entrada vigente), `DESIGN.md`, `roadmap.md`, `HANDOFF.md`, y las pruebas `RequestSessionTest.kt`, `AuthRepositoryUserChangeTest.kt`, `UserRepositoryTest.kt`, `SessionChangeSyncTest.kt` y `RecetasViewModelTest.kt` (tramo relevante).
- Inspección visual directa de las 13 capturas de `capturas/`: `hoy.png`, `hoy-2x.png`, `menu.png`, `menu-1.5x.png`, `ingredientes.png`, `ingredientes-2x.png`, `ingredientes-noche.png`, `familia.png`, `familia-2x.png`, `cocina-2x.png`, `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`.
- Comprobación de `evidencia.json` (`commit` `02a04bec226c1e1afc05fc2d3da722332bb128cc`, `base_commit` `53ca3d38ce47b29bc0dfa81e16266009eaad34ab`, `supersedes` `["feat-2026-12-25-pizarra-android", "feat-2026-12-26-pizarra-android"]`, 65 `owned_paths`, perfil `android` con `exit_code: 0`), recuento independiente de las 51 clases de `tests.txt` (**631 pruebas, 0 omitidas, 0 fallos o errores**), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas, 0 bloqueantes) y `mutaciones/resultados.txt` (**114 de 114** detectadas, coincidente con las 114 entradas de `mutaciones/errores.mjs`).
- Revisión estática de concurrencia, cancelación de corrutinas, orden entre limpieza de sesión y cambio de servidor, y aislamiento entre cuentas y familias siguiendo criterios de `owasp-security`.

### No ejecutada
- Sin ejecución de comandos, Gradle, compilación, pruebas unitarias, mutaciones ni escaneos independientes (encargo en solo lectura sin comandos).
- Sin cálculo independiente del SHA-256 de `evidencia.json` ni verificación directa de `git` sobre el repositorio.
- Sin prueba en teléfono real, con TalkBack, con diccionarios reales de `Hyphens.Auto`, en Android 15 o posterior ni del diálogo de edición de mensajes a `411 dp` (también sin ejecutar por el implementador).
- Sin ejecución automatizada de `owasp-compliance-checker` (no disponible en esta sesión; no se emite PASS de cumplimiento OWASP).

No se han modificado archivos, creado commits ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
