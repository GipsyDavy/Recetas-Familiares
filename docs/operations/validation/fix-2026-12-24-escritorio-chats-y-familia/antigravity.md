Commit: 8fa87466953dad94f1efdefc56af57cd8f86f7a0
Evidencia-SHA256: 9fa146461d534280f83d1f4cc6f399228655625ec8a9a02f88764c60619c0446
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

**Ronda 1 de 3.** Tarea `fix-2026-12-24-escritorio-chats-y-familia` (rango `d50196c98be84b53c01c9659f37d1678677b2f44..8fa87466953dad94f1efdefc56af57cd8f86f7a0`). Revisión en solo lectura de diseño y riesgo sobre el rango completo.

El diseño de `ChatLog`, el conteo de no leídos en `ChatView`, los textos en `UserText`/`ServerConfig` y las correcciones de R263 a R266 están bien resueltos en general. Sin embargo, el dictamen expreso sobre `AppSession.Scope`, `ApiClient.as`, `ApiClient.authenticate`, `UserRepository` y `FamilyRepository.detectAndSaveRole` muestra **tres hallazgos de severidad Alta** por los que todavía es posible usar la cuenta siguiente, sobrescribir el rol de otra cuenta o familia, o enviar credenciales (`accessToken`/`refreshToken`) del servidor anterior al servidor nuevo. Eso **impide aprobar** esta ronda.

---

## 1. Hallazgos

Rutas de producción relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/` salvo indicación expresa.

### H230 — Alta (Impide aprobar) — `FamilyRepository.detectAndSaveRole()` no usa `api.as(who)` y escribe `familyId`/`familyRole` con carrera TOCTOU y sin fijar la familia

- **Archivos:**
  - `data/repository/FamilyRepository.java:19-22,111-145`
  - `core/AppSession.java:70-87,179-184,203-207`
  - `ui/MainWindow.java:240-265`
- **Escenarios concretos:**
  1. **Petición con la cuenta de otra persona:** `MainWindow.refreshPersistedRole()` lanza `detectAndSaveRole()` en un hilo virtual. En `FamilyRepository.java:112` toma `who = session.scope()`, pero en la línea 114 llama a `loadMyFamilies()`, que usa `api.get(...)` **sin** `api.as(who)`. Si entre las líneas 112 y 114 Ana sale (`session.clear()`) y entra Berta, la petición `GET /api/v1/families` sale con el token de Berta (y si falla la renovación en 401, cierra la sesión de Berta).
  2. **Escritura del rol de Ana en la sesión de Berta (TOCTOU):** `loadMyFamilies()` termina con las familias de Ana (rol `OWNER`). La línea 115 comprueba `session.isCurrent(who)` fuera de cualquier bloque sincronizado. Si antes de las líneas 130 (`session.setFamilyId(active.id())`) o 140 (`session.setFamilyRole(role)`) Ana cierra sesión y entra Berta (`MEMBER`), el hilo de Ana sobrescribe `familyRole` (o `familyId`) en memoria y en `Preferences` de Berta —y además `AppSession.setFamilyRole()` (`AppSession.java:203-207`) no es `synchronized`, por lo que puede intercalarse con `clear()` y re-escribir `KEY_FAMILY_ROLE` en `Preferences` tras limpiarlo. El mismo TOCTOU se repite en el `catch` (`FamilyRepository.java:142-144`).
  3. **Mezcla de rol entre familias de la misma persona:** Ana es `OWNER` en la familia A y `MEMBER` en la familia B. La línea 118 lee `activeFamilyId = A`, encuentra `active = A` (`OWNER`), y antes de la línea 140 Ana cambia a la familia B (`switchActiveFamily("B", MEMBER)`). La línea 140 escribe `OWNER` sobre `session.familyRole` mientras `session.familyId` ya es B, dejando controles de administración y rol persistido incorrectos para B.
- **Origen:** Introducido de forma incompleta por este cambio (se añadió `AppSession.Scope who` y el chequeo `isCurrent(who)` en `detectAndSaveRole`, pero se omitió `api.as(who)`, la escritura atómica bajo el monitor de `AppSession` y la comprobación de familia activa).
- **Propuesta mínima:**
  - Capturar `AppSession.Scope` en el hilo de JavaFX en `MainWindow.refreshPersistedRole()` (y en `LoginView` al entrar) o pasarlo a `detectAndSaveRole(AppSession.Scope who)` y hacer la petición con `api.as(who).get("api/v1/families", FamilyDtos.FamilyResponse[].class)`.
  - Añadir en `AppSession` un método `synchronized` atómico (análogo a `setProfile`), p. ej. `applyDetectedFamilyRole(Scope who, String expectedFamilyId, String fallbackFamilyId, FamilyRole role)` y `setDefaultRoleIfMissing(Scope who, FamilyRole role)`, que solo escriban si `isCurrent(who)` y `Objects.equals(this.familyId, expectedFamilyId)` (y sincronizar `setFamilyRole` junto con los getters/setters que comparten campos mutables en `AppSession`).
  - Añadir pruebas en `FamilyRepositoryHttpTest` cubriendo salida/cambio de cuenta y cambio de familia durante `detectAndSaveRole`.

### H231 — Alta (Impide aprobar) — `AppSession.clear()` genera un testigo `login` que hereda la persona siguiente; una petición sin `Scope` o `fetchImage()` tras salir puede reintentarse con la cuenta nueva o cerrarla

- **Archivos:**
  - `core/AppSession.java:39,89-137,215-220`
  - `api/ApiClient.java:201-207,263-273,296-311`
  - `ui/MainWindow.java:816-821`
  - `data/repository/ChatRepository.java:260-276`
- **Escenarios concretos:**
  1. **Reutilización del testigo `login` entre `clear()` y el siguiente inicio de sesión:** `AppSession.clear()` (`AppSession.java:216`) hace `login = new Object()` y borra `accessToken = null`, pero `setTokens()` (`AppSession.java:132-137`) **no** rota `login`. Además, `MainWindow.doLogout()` (`MainWindow.java:816-821`) ejecuta `authRepository.logout()` (que llama a `session.clear()`) en un hilo virtual **antes** de `Platform.runLater(this::showLogin)` y sin llamar antes a `closeChats()`.
     - Si cualquier llamada no acotada de la sesión saliente (`ApiClient` con `scope == null`, como `FamilyRepository.loadMyFamilies()`, `FamilyMembersView`, `SyncRepository`, `RecipeRepository`, o `ApiClient.fetchImage()`) llega a `authorized()` (`ApiClient.java:264-273`) justo después de `session.clear()`: obtiene `who = Scope(L2, null)` y `token = null`. Como `this.scope == null`, la guarda `if (scope != null && token == null)` no salta y sale una petición HTTP con `Authorization: Bearer null` etiquetada con `L2`.
     - Si Berta inicia sesión (`setTokens("token-berta", ...)`) antes de que llegue el `401`, `session.login` sigue siendo **`L2`**.
     - Al llegar el `401`, `ApiClient.authenticate()` (`ApiClient.java:297-305`) comprueba `session.isCurrent(who)` (`L2 == L2` → `true`), ve que `current` (`"token-berta"`) difiere de `failedToken` (`"null"`), y **reintenta la petición de Ana (incluido un `POST`/`PUT`/`DELETE`) con el token de Berta**; si falla por segunda vez, `session.clear(who)` **cierra la sesión de Berta**.
     - El mismo enlace con `L2` afecta a `UserRepository` o `detectAndSaveRole()` si su hilo virtual toma `session.scope()` después de `clear()` y antes de que Berta termine el login, y luego `api.as(who)` ejecuta `accessTokenOf(who)` ya con los tokens de Berta.
  2. **`ApiClient.fetchImage()` no es atómico ni respeta `this.scope`:** `ApiClient.java:205` evalúa `session.scope()` y luego `session.getAccessToken()` por separado (y `getAccessToken()` no es `synchronized`). Si Ana sale y Berta entra entre ambas lecturas, la descarga de una URL de imagen de Ana sale etiquetada con el `Scope` de Ana pero con `Authorization: Bearer <token-berta>`. Además, `api.as(scope).fetchImage(url)` ignora `this.scope`.
  3. **`ChatRepository.openRealtime()` pasa `session::getAccessToken` sin `Scope` (`ChatRepository.java:269`):** si `doLogout()` limpia la sesión en hilo virtual antes de `showLogin()` / `closeChats()` o si una reconexión en `ChatSocket.onOpen` coincide con un nuevo inicio de sesión antes de `disconnect()`, el `ChatSocket` creado para Ana (con su `familyId` e `inboxTopic`) leerá el token de Berta.
- **Origen:** Introducido por este cambio (`AppSession.Scope`, `login` en `AppSession.clear()`, `authorized()`, `fetchImage` etiquetada y `authenticate` con `Scope`); el orden de `doLogout()` y `session::getAccessToken` en `openRealtime()` eran anteriores y dejan abierta la carrera frente al nuevo mecanismo.
- **Propuesta mínima:**
  - En `AppSession`, representar «sin sesión iniciada» con `login = null` (en el constructor: `login = isLoggedIn() ? new Object() : null`; en `clear()`: `login = null`; en `isCurrent(Scope)`: `return login != null && scope != null && scope.login() == login;`; y en `setTokens(access, refresh)`: si `login == null && access != null && !access.isBlank()`, asignar `login = new Object()`, manteniéndose intacto en `renewTokens()`).
  - En `ApiClient.fetchImage()`, usar `AppSession.Scope who = scope != null ? scope : session.scope(); String token = session.accessTokenOf(who);` (fallando con 401 si `scope != null && token == null`, y evitando enviar `Authorization` si `who.login() == null`).
  - En `MainWindow.doLogout()`, llamar a `closeChats()` en el hilo de JavaFX antes de lanzar el hilo virtual de `logout()`, y en `ChatRepository.openRealtime()` capturar `AppSession.Scope who = session.scope()` y pasar `() -> session.accessTokenOf(who)` a `ChatSocket`.
  - Añadir una prueba en `ApiClientHttpTest` de petición creada tras `clear()` seguida de login de otra persona.

### H232 — Alta (Impide aprobar) — Cambiar de servidor puede enviar el `accessToken`, el `refreshToken` o un mensaje del servidor anterior al servidor nuevo

- **Archivos:**
  - `ui/MainWindow.java:1296-1337`
  - `api/ApiClient.java:263-273,276-331`
  - `core/AppSession.java:28-35`
- **Escenarios concretos:**
  1. **Orden de cambio de servidor en Ajustes (`MainWindow.java:1298-1308` y `1320-1331`):** Tanto en «Guardar servidor» como en «Usar servidor por defecto», `ServerConfig.saveUserBaseUrl(...)` / `resetUserBaseUrl()` escribe la **nueva dirección** antes de llamar a `context.getSession().clear()` y antes de `showLogin()` (que es quien llama a `closeChats()`; las líneas 1303 y 1325 solo llaman a `chatView.onHidden()`). Durante esa ventana, cualquier petición en curso (incluidas las que usan `api.as(scope)`) obtiene el token válido del Servidor A y llama a `url(path)` → `ServerConfig.getBaseUrl()`, que ya devuelve el **Servidor B**.
  2. **Carrera dentro de `ApiClient.authorized()` (`ApiClient.java:264-273`):** Incluso invirtiendo el orden en `MainWindow`, `authorized()` lee `token = session.accessTokenOf(who)` en la línea 265 y resuelve `url(path)` después, en la línea 270. Si entre ambas líneas la persona limpia sesión y cambia de servidor (desde Ajustes o desde `LoginView.java:246`), el token y el cuerpo de la petición (p. ej. un mensaje privado o del chat familiar) del Servidor A salen hacia el **Servidor B**.
  3. **Fuga del `refreshToken` en `ApiClient.authenticate()` (`ApiClient.java:306-320`):** Tras un `401` del Servidor A, `authenticate()` lee `refreshToken = session.refreshTokenOf(who)` (línea 306) y construye `refreshRequest` usando `url("api/v1/auth/refresh")` (línea 317), que lee de nuevo el `baseUrlSupplier` vivo. Si el servidor cambió a Servidor B antes de la línea 317, el cliente hace `POST https://servidor-b/api/v1/auth/refresh` enviando el **`refreshToken` del Servidor A al Servidor B**.
- **Origen:** El orden de `MainWindow.createServerConfigEditor()` y el `baseUrlSupplier` vivo son anteriores a esta tarea; el diseño de `AppSession.Scope`, `ApiClient.as` y `authenticate` introducido en este cambio no vincula el origen del servidor y deja abierto este canal de fuga de credenciales.
- **Propuesta mínima:**
  - En `MainWindow.createServerConfigEditor()`, validar primero la nueva dirección con `ServerConfig.normalizeAndValidate(...)`; si difiere de `before` y hay sesión, ejecutar `closeChats()` y `context.getSession().clear()` **antes** de `ServerConfig.saveUserBaseUrl(...)` / `resetUserBaseUrl()` y luego `showLogin()`.
  - En `ApiClient.authenticate()`, derivar la URL de refresh del origen de `response.request().url()` (no de `url(...)`) y abortar si ya no coincide con `isApiOrigin(...)` o `!session.isCurrent(who)`.
  - En `ApiClient.authorized()` (y `fetchImage`), resolver `String base = getBaseUrl()` antes de leer `token = session.accessTokenOf(who)` y comprobar tras obtener `token` que `base.equals(getBaseUrl())` y que el `Scope` sigue vigente (o incluir `baseUrl` en `AppSession.Scope` / fijarlo al iniciar sesión), fallando con `401` si cambió el servidor.
  - Añadir prueba en `ApiClientHttpTest` con `Supplier<String>` mutable simulando cambio de servidor durante petición y durante refresh.

### H233 — Media — `ApiClient.authenticate()` intenta refrescar y cerrar sesión ante un `401` en peticiones no autenticadas (`getPublic`/`postAuth`)

- **Archivos:** `api/ApiClient.java:80-86,97-103,282-288`
- **Escenario concreto:** `getPublic()` (p. ej. `UpdateNotificationService.checkInBackground`, que corre en arranque ya con sesión iniciada) y `postAuth()` crean peticiones sin cabecera `Authorization` y sin etiqueta `AppSession.Scope.class`. Si cualquiera de ellas devuelve `401` mientras hay sesión abierta (p. ej. un fallo de proxy o un endpoint de verificación de cuenta desde `ProfileView`), `authenticate()` en la línea 283 hace `AppSession.Scope who = tagged != null ? tagged : session.scope()`, adjunta el token de la sesión activa al reintento (filtrándolo a un endpoint público) y en el segundo `401` ejecuta `session.clear(who)`, cerrando la sesión activa.
- **Origen:** Anterior a este cambio (antes tampoco se comprobaba si la petición llevaba autenticación), mantenido explícitamente por el fallback de la línea 283.
- **Propuesta mínima:** Sustituir la línea 283 por `if (tagged == null) { return null; }` (todas las peticiones autenticadas de `ApiClient` —`authorized()` y `fetchImage()`— ya llevan etiqueta `AppSession.Scope.class`).
- **Prioridad:** Trivial de corregir junto con H231/H232 al tocar `ApiClient.java`; aislada sería aplazable.

### H234 — Media — Captura tardía de `Scope` en `UserRepository`, callbacks de `ProfileView` sin comprobar sesión, y acciones de `FamilyMembersView` sin `Scope` (y lectura de `familyId` tras diálogo modal)

- **Archivos:**
  - `data/repository/UserRepository.java:22-44`
  - `ui/ProfileView.java:187-209,363-399,513-552,647-665`
  - `ui/ChatView.java:368-392`
  - `ui/FamilyMembersView.java:292-323,617-648`
- **Escenarios concretos:**
  1. **`UserRepository` (`fetchMe`, `updateDisplayName`, `uploadAvatar`):** A diferencia de los chats, `UserRepository` toma `AppSession.Scope who = session.scope()` dentro del hilo virtual (no en el hilo de JavaFX antes de lanzarlo). Si la persona dispara un cambio de nombre o foto (o `loadVerificationState()` / `ChatView.ensureUserIdThen()`) y cambia de cuenta antes de que el hilo virtual ejecute `session.scope()`, la operación se ejecuta contra la cuenta nueva (y en `editDisplayName`/`uploadAvatar`, sobrescribe nombre o avatar de la otra persona). Además, en `ProfileView.java:539-543` y `657-661`, los `Platform.runLater` ejecutan `onStatus.accept(...)`, `onUserInfoChanged.run()` y `refresh()` sin comprobar si la sesión sigue siendo la misma, mostrando el estado de Ana en la barra de Berta y disparando otro `loadFamilyInfo()`/`loadVerificationState()`.
  2. **`FamilyMembersView.onChangeRole()` (línea 305) y `onRemoveMember()` (línea 629):** Leen `context.getSession().getFamilyId()` **después** de `showAndWait()` (a diferencia de `onEditMember` línea 365 y `onAddMember` línea 490, que lo leen antes). Como `showAndWait()` ejecuta el bucle de eventos de JavaFX, un `loadFamilyChoices()` en curso (`MainWindow.java:431`) puede cambiar la familia activa mientras el diálogo está abierto y enviar el cambio de rol o la expulsión a la familia equivocada. Además, ninguna mutación de `FamilyRepository` (`inviteMember`, `updateMember`, `updateMemberRole`, `removeMember`, `createFamily`, `uploadAvatar`) usa `AppSession.Scope`, divergiendo de Android 2.3c.
- **Origen:** `UserRepository` con `Scope` es de este cambio; `ProfileView` y `FamilyMembersView` ya funcionaban así antes (y en este cambio se tocaron ambos archivos para errores y rol).
- **Propuesta mínima:**
  - En `UserRepository`, añadir sobrecargas con `AppSession.Scope` (capturado en JavaFX por `ProfileView` y `ChatView.ensureUserIdThen`) y comprobar `session.isCurrent(scope)` en el `Platform.runLater` de `ProfileView`.
  - En `FamilyMembersView.onChangeRole()` y `onRemoveMember()`, capturar `familyId` (idealmente `Scope`) antes de `showAndWait()`. El resto de `FamilyRepository` puede pasar a `Scope` en esta corrección o quedar documentado explícitamente en los residuos para el sprint 6.2.
- **Prioridad:** La parte de `UserRepository` conviene corregirla junto con H230–H232; el resto de `FamilyRepository` es **aplazable** al sprint 6.2 siempre que conste en `HANDOFF.md`.

### H235 — Media (Alinear antes de aprobar) — `HANDOFF.md` afirma garantías más amplias que el código y omite repositorios en «Residuos»

- **Archivos:** `HANDOFF.md:16-17,26-27`
- **Escenario concreto:**
  - `HANDOFF.md:16-17` afirma: «Si la persona ya ha salido, la petición falla sin enviarse y no toca la sesión nueva. Vale también para renovar el token, el perfil y el rol.» En el commit revisado esto no se cumple para el rol (`FamilyRepository.detectAndSaveRole` no usa `api.as(who)` ni escribe atómicamente, H230), ni ante cambio de servidor (H232), ni al tomar `Scope` en el hilo virtual en `UserRepository` (H234).
  - `HANDOFF.md:26-27` enumera los residuos como «Recetas, compra, notas, menú y despensa siguen usando la cuenta del momento», omitiendo `FamilyRepository` (gestión de miembros, familias, presencia, actividad, foto de grupo), `FavoriteRepository`, `AuthRepository`, `SyncRepository` y `ApiClient.fetchImage()` (el encargo sí lo describe con más exactitud como «los demás repositorios»).
- **Origen:** Introducido en este cambio.
- **Propuesta mínima:** Una vez corregidos H230–H232 (y ajustado `UserRepository`), actualizar `HANDOFF.md` para reflejar con exactitud qué queda cubierto por `Scope` y listar todos los repositorios/flujos pendientes (o usar «los demás repositorios —incluida la gestión de miembros y familia— y la descarga de imágenes»).

### H236 — Baja (Aplazable) — `ChatView` no comprueba `closed` en `onStatus`, `editMessage`, `deleteMessage` ni `doClear`

- **Archivos:** `ui/ChatView.java:108-113,664-670,701-707,782-789`
- **Escenario concreto:** Ana edita, elimina un mensaje o pulsa «Borrar chat para mí» en la familia A y cambia enseguida a la familia B (`switchActiveFamily` llama a `closeChats()` → `chatView.shutdown()`). Como sigue siendo la misma cuenta (`context.getSession().isCurrent(mine)` es `true`), el `Platform.runLater` de `editMessage`, `deleteMessage` o `doClear` (que sí comprueban `closed` en `sendMessage`, `chooseAndSendImage` y `exportChat`, pero no aquí) ejecuta `log.receive(...)` / `log.emptied()` sobre la vista cerrada y escribe `"Mensaje editado."` / `"Chat borrado para ti."` en la barra de estado global de `MainWindow` mientras Ana ve la familia B. No dispara peticiones nuevas porque `loadInitialHistory()` sí comprueba `closed`.
- **Origen:** Introducido por este cambio (`closed` y el filtro de `onStatus` en `ChatView`).
- **Propuesta mínima:** Comprobar `if (!closed && context.getSession().isCurrent(mine))` en el wrapper `onStatus` del constructor y añadir `if (closed) return;` al inicio de los `Platform.runLater` de `editMessage`, `deleteMessage` y `doClear`.

### H237 — Baja (Aplazable) — Dos detalles menores en mensajes de error de Miembros y Conversaciones

- **Archivos:**
  - `ui/state/UserText.java:76-83` y `ui/FamilyMembersView.java:477-483` (en contraste con `backend/src/main/java/org/gipsybuho/recetasfamiliares/families/FamilyService.java:180-184,211-214`)
  - `ui/ConversationsView.java:111-116`
- **Escenarios concretos:**
  1. Si un administrador intenta cambiar el correo o poner una contraseña temporal a un miembro que pertenece a **más de una familia**, `FamilyService` rechaza la operación con `400` (`Cannot change this member's email directly...` / `Cannot set a temporary password...`). `FamilyMembersView` muestra `"No se han podido guardar los datos. Revisa los datos."`, lo que desorienta a la familia porque los datos introducidos son válidos.
  2. En `ConversationsView.loadList()` (línea 114), si falla la carga de la lista lateral se muestra siempre `"No se pudieron cargar las conversaciones."` sin `UserText.error(ex)`, por lo que no indica falta de conexión ni sesión caducada (a diferencia del resto de pantallas de chats).
- **Origen:** (1) Efecto colateral de ocultar el mensaje técnico de `ApiException` (cambio positivo en seguridad/idioma, con pérdida de este matiz de negocio); (2) texto previo no migrado a `UserText.error(ex)`.
- **Propuesta mínima:** (1) En la edición de miembros, si llega `400` al cambiar correo o fijar temporal, añadir una pista breve («Si pertenece a más de una familia, usa el correo de recuperación.») o diferenciarlo en una tarea posterior; (2) usar `"No se han podido cargar las conversaciones. " + UserText.error(ex)` en `ConversationsView.java:114`.

---

## 2. Dictamen expreso por área del encargo

| Área revisada | Dictamen |
|---|---|
| **`AppSession.Scope`, `ApiClient.as`, `authenticate`, `UserRepository` y `FamilyRepository.detectAndSaveRole`** | **Insuficiente para aprobar** en el estado actual. Quedan tres vías de riesgo **Alta** (H230 en `detectAndSaveRole`, H231 en la reutilización de `login` tras `clear()` / `fetchImage` / `doLogout` / `openRealtime`, y H232 en cambio de servidor enviando `accessToken`/`refreshToken` del servidor anterior al nuevo), además de H233 (`tagged == null`) y H234 (captura en hilo virtual en `UserRepository`). La parte ya hecha para `ChatRepository` y `PrivateChatRepository` (`api.as(scope)` con `Scope` tomado en JavaFX) sí aísla bien familia y cuenta cuando no cambia el servidor ni hay ventana post-`clear()`. |
| **Textos que ve la familia** | **Correctos y en español claro**, sin mensajes técnicos ni cuerpos HTTP. `StylesTest.screensDoNotShowExceptionMessages` cubre toda `ui/` salvo `UserText.java`. `ServerConfig` da indicaciones comprensibles y protege contra el límite de 8.192 caracteres de `Preferences`. `UserText` cuadra con los códigos HTTP reales de `FamilyService`, `ChatService`, `PrivateChatService` y `FileStorageService` (con los dos matices menores de H237). WebP en `RecipeDetailView` queda alineado con `FileStorageService` y las demás pantallas. |
| **Roles, expulsiones y qué ve cada cual (incl. R263 y R266)** | **Bien resuelto en UI.** `FamilyMembersView` muestra la familia activa, roles en español, explicación clara al expulsar (acorde con soft-delete y alta posterior en `FamilyService`), recupera los botones al fallar y descarta respuestas de otra familia. **R263 corregido** (`showRole()` actualiza también `roleLabel`). **R266 corregido** (`refreshPersistedRole()` solo reconstruye Ajustes si cambia `isAdmin()`, conservando cambios sin guardar al pasar entre Administrador y Propietario y conservando borradores de chat con la misma cuenta y familia). Queda el punto de `FamilyMembersView` de H234 (`familyId` leído tras `showAndWait()` en cambio de rol y expulsión). |
| **Mensajes visibles y sin leer (`ChatLog`, `ChatView`, R264)** | **Bien diseñado.** `ChatLog` maneja con solidez orden por `Instant`, monotonicidad por `syncVersion`, `held`/`visibleFrom`/`complete`, envíos propios sin mover `visibleFrom` e invalidación por testigo. No cuentan ediciones, borrados, mensajes propios ni la primera carga; `undecided` y `whoRetry` resuelven bien la identidad diferida sin duplicar. **R264 corregido** (`log.emptied()` permite que la primera carga posterior al vaciado —incluso tras un reintento— cuente lo posterior como sin leer, mientras `clear()` lo reinicia al abrir otra conversación o cerrar). Nota de diseño aceptable: si se cargaron páginas antiguas (`complete = true`) y llega una edición de un mensaje anterior al vaciado, `askIfNeeded()` recarga la primera página y vuelve a mostrar «Cargar mensajes anteriores» aunque ya estén en memoria (sin pérdida ni duplicados). |
| **Vaciar, cerrar y abrir otra conversación (`ConversationsView`, `PrivateChatView`, R265)** | **Razonable y consistente.** `MainWindow.closeChats()` cierra ambos chats en entrada, salida, cambio de familia y cambio de servidor; `setCenterNow()` y `setCenterWithFade(node, onShown)` evitan dar por visto un chat cuya transición se canceló; `PrivateChatView` conserva borradores por conversación con `Draft(text, id)` y mantiene deshabilitados enviar/adjuntar mientras `sending` está activo (R262). **R265 corregido** (`openWith()` solo llama a `loadList()` si `shown` es `true`). Solo queda el detalle menor de H236 en `ChatView`. |
| **Coherencia con Android** | Contrastado con `roadmap.md` (sin lectura directa del módulo `android/`, fuera de la carpeta de revisión): el escritorio supera a Android en evitar el estado vacío mientras carga (H211), en recuperar la paginación tras fallo inicial (R225) y en que no reaparezcan mensajes editados tras vaciar; coincide en soportar WebP en fotos y en el residuo común de no cerrar un chat abierto si la persona se queda sin ninguna familia (H205.1, previsto para el 6.2). Diverge respecto a Android 2.3c en que las acciones de Miembros (`FamilyMembersView`/`FamilyRepository`) aún no fijan la familia/cuenta con `Scope` (H234). |
| **`HANDOFF.md` frente al código** | **Parcialmente desalineado** (H235): sobrestima las garantías actuales de `Scope` en rol/perfil/token y omite `FamilyRepository`, `FavoriteRepository`, `AuthRepository`, `SyncRepository` y `fetchImage()` al enumerar los residuos. El resto (alcance funcional, antecedentes, correcciones R263–R266 y cifras de `tests.txt`) coincide con lo revisado. |

---

## 3. Qué impide aprobar y qué puede aplazarse

- **Impiden aprobar (corregir en ronda 2):** **H230** (Alta), **H231** (Alta), **H232** (Alta) y alinear **H235** (Media, `HANDOFF.md`) con el comportamiento real resultante.
- **Conviene resolver en la misma corrección** (mismos archivos, cambio mínimo): **H233** (1 línea en `ApiClient.authenticate`) y la captura de `Scope` en JavaFX para `UserRepository` / `ProfileView` y de `familyId` antes del diálogo en `FamilyMembersView` (**H234**).
- **Aplazables a tarea posterior (p. ej. sprint 6.2):** extender `AppSession.Scope` al resto de métodos de `FamilyRepository` y demás repositorios (parte de **H234**, si se declara en `HANDOFF.md`), **H236** (Baja) y **H237** (Baja).

---

## 4. Validación ejecutada y no ejecutada

### Ejecutada (solo lectura dentro de `C:/tmp/w4/.superpowers/revision-52/`)
- Revisión completa del diff (`diff-tarea.patch`, 4.372 líneas), historial (`log.txt`) y antecedente de Codex (`antecedente-codex.md`).
- Lectura completa de todos los archivos de producción modificados en escritorio, de los tests aportados y de los servicios/repositorios de backend relevantes (`FamilyService`, `ChatService`, `PrivateChatService`, `FileStorageService`, `ChatMessageRepository`, `ChatMessageEntity`, `PrivateMessageRepository`), además de `ChatSocket.java`, `HANDOFF.md` y `roadmap.md`.
- Comprobación de `evidencia.json`: `commit` (`8fa87466953dad94f1efdefc56af57cd8f86f7a0`), `base_commit` (`d50196c98be84b53c01c9659f37d1678677b2f44`), 27 `owned_paths`, perfil `desktop` con `exit_code: 0` (7.675 ms).
- Suma independiente de las 45 clases de prueba en `tests.txt`: **294 pruebas**, **1 omitida** (`TokenVaultTest`), **0 fallos**, **0 errores** (coincide con el total declarado).
- Lectura de `scan.txt`: Semgrep 0 hallazgos; TruffleHog 3 coincidencias no verificadas en URLs de ejemplo (`example.test`), sin bloqueantes.

### No ejecutada
- No se han ejecutado comandos, compilación Maven, pruebas unitarias ni validadores de gobernanza (`--authorship`, `--gate`) por restricción de solo lectura sin ejecución.
- No se ha verificado independientemente el SHA-256 de `evidencia.json` ni el estado de Git del worktree.
- No se han reproducido ni verificado independientemente los recorridos declarados por el implementador fuera del repositorio (204 comprobaciones de ventana principal, 68 de vistas, 300.000 secuencias del servidor modelo, 21 mutaciones).
- No se ha leído el código fuente de `android/` ni `AuthRepository.java` (no incluidos en el paquete de revisión), ni se ha probado contra el servidor real o el instalador.
- No se han modificado archivos, creado commits ni lanzado subagentes.

---

**Revisiones pendientes:** Ronda 1 de Codex (si no se ha cerrado ya) y ronda 2 de Google Antigravity tras corregir H230–H232 y alinear H235.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
