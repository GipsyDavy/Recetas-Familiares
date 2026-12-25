Commit: 0b98032871f4a075299d86a1a33c28d0bbc0fe0a
Evidencia-SHA256: d130998571c89f53e467ec2247a05d7349edc31f9d44cc233631f2641fcf7647
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

**Ronda 2 de 3.** Tarea `fix-2026-12-24-escritorio-chats-y-familia` (rango completo `d50196c98be84b53c01c9659f37d1678677b2f44..0b98032871f4a075299d86a1a33c28d0bbc0fe0a`, corrección respecto a ronda 1 en `diff-correccion.patch`). Revisión en solo lectura de diseño y riesgo.

La arquitectura de la corrección —`AppSession.login = null` sin sesión, `open()` limpiando antes, orden `cuenta → dirección → token` en `ApiClient.authorized()`, `fetchImage()`, `authenticate()` y fotos de recetas, `setDetectedRole()` atómico y `Scope` capturado en JavaFX antes de diálogos e hilos— resuelve de forma sólida los ocho hallazgos de la ronda 1 (H230 a H237). Sin embargo, el análisis de los nuevos flujos descubre **dos defectos que impiden aprobar**:
1. **H238 (Alta):** una salida (`doLogout`) o un borrado de cuenta (`confirmDeleteAccount`) atrasados ejecutan `showLogin()` sin comprobar que siguiera vigente su sesión; expulsan a quien entró después dejando **su sesión aún abierta** detrás de `LoginView`, lo que rompe el invariante central («el servidor solo cambia con la sesión ya cerrada») y permite filtrar los tokens de esa segunda persona a otro servidor.
2. **H239 (Media):** cuando la sesión caduca durante el uso normal (`ApiClient.authenticate()` llama a `session.clear(who)`), el filtro `isCurrent(mine)` en `onStatus` de `ChatView` y `ProfileView` descarta en silencio todos los mensajes de error (incluido «La sesión ha caducado. Vuelve a entrar.»), dejando ambas pantallas mudas.

---

## 1. Dictamen sobre H230 a H237 (ronda 1)

| Hallazgo | Estado | Comprobación en `0b98032` |
|---|---|---|
| **H230** (`detectAndSaveRole` sin `api.as`, TOCTOU y mezcla de familia) | **Cerrado** | `FamilyRepository.detectAndSaveRole(who)` (`FamilyRepository.java:116-146`) consulta con `api.as(who)`, calcula el rol de `who.familyId()` (o `MEMBER` si ya no pertenece a esa familia; solo usa `families[0]` si `who.familyId()` es nulo/vacío) y escribe atómicamente con `AppSession.setDetectedRole(who, familyId, role)` (`AppSession.java:129-136`) y `setRoleIfUnknown(who)` (`139-143`). Todos los setters de `AppSession` son `synchronized` y sus campos `volatile`. `MainWindow.refreshPersistedRole()` (`MainWindow.java:242-269`) y `LoginView` (`LoginView.java:270-271`) capturan y pasan `scope`. Cubierto en `FamilyRepositoryHttpTest`. |
| **H231** (`login` reutilizado tras `clear()`, `fetchImage`, `doLogout`, `openRealtime`) | **Cerrado** *(salvo el `showLogin()` no guardado de `doLogout`, abierto como H238)* | `AppSession.login` vale `null` sin sesión (`AppSession.java:40,70,250`) y se crea nuevo al entrar (`open` en `153-157`, `setTokens` en `159-167`), sin rotar al renovar (`renewTokens`). `ApiClient.tokenOf(who)` (`ApiClient.java:284-290`) lanza `401` sin enviar cuando `token == null` para todas las peticiones (con o sin `scope`). `fetchImage` (`201-207`) usa `account()` y `tokenOf(who)`. `ChatRepository.openRealtime` (`ChatRepository.java:262-269`) pasa `() -> session.accessTokenOf(who)`. `MainWindow.doLogout()` (`MainWindow.java:821-828`) llama a `closeChats()` antes del hilo y usa `logout(scope)`. Cubierto en `AppSessionTest`, `ApiClientHttpTest`, `AuthRepositoryTest` y `ChatRepositoryHttpTest`. |
| **H232** (cambio de servidor enviando tokens o peticiones al servidor nuevo) | **Cerrado en su mecanismo base** *(condicionado a cerrar H238 para que `LoginView` nunca cambie servidor con sesión abierta)* | `MainWindow.leaveBeforeChangingTo()` (`MainWindow.java:1289-1296`) valida primero con `ServerConfig.checkUserBaseUrl()` y cierra chats y sesión antes de `saveUserBaseUrl`/`resetUserBaseUrl`. `ApiClient.authorized()` (`ApiClient.java:271-278`), `fetchImage()` (`201-207`), `authenticate()` (`324-325`) y las tres operaciones de fotos de `RecipeRepository` (`RecipeRepository.java:167,199,216`) siguen el orden `cuenta → dirección → token`. `LoginView.doSubmit()` (`LoginView.java:228-230`) bloquea reenvíos por Intro mientras `loginButton.isDisabled()`. Cubierto por `ApiClientHttpTest.siSaleAMediasNadaVaConOtraCuentaNiAOtroServidor`. |
| **H233** (`authenticate()` en peticiones sin etiqueta) | **Cerrado** | `ApiClient.authenticate()` (`ApiClient.java:298-301`) devuelve `null` si `who == null`, sin adjuntar token ni cerrar sesión. Cubierto por `ApiClientHttpTest.unaPeticionPublicaRechazadaNoUsaNiCierraLaSesion`. |
| **H234** (`Scope` tardío en `UserRepository`, callbacks de `ProfileView`, `FamilyMembersView`) | **Cerrado** *(el filtro `onStatus` de `ProfileView` expone H239 y `onAccountDeleted` expone H238)* | `UserRepository` (`UserRepository.java:23-36`) exige `Scope` del llamante; `ProfileView` (`206,378,525,613,658`), `ChatView.ensureUserIdThen` (`373`) y `FamilyMembersView` (`296,328,370,494,624`) lo capturan en JavaFX antes del diálogo o del hilo; todas las mutaciones de `FamilyRepository` (`30,73-109`) usan `api.as(who)` y `who.requireFamily()`; `MainWindow.loadFamilyChoices` (`406,416`) descarta respuestas si `!isCurrent(scope)`. Cubierto en `UserRepositoryHttpTest` y `FamilyRepositoryHttpTest`. |
| **H235** (`HANDOFF.md` desalineado) | **Parcialmente cerrado** *(ajustes pendientes en H238 y H241)* | Se añadieron «Servidor y cuenta de cada petición», «Quién lo pidió» y «Lo que no cubre» con mucho mayor rigor. Quedan la afirmación de línea 17 (rota mientras exista H238) y el detalle menor de `markSectionSeen` / lecturas de familia (H241). |
| **H236** (`ChatView` sin comprobar `closed` en `onStatus`, editar, borrar y vaciar) | **Cerrado** | `ChatView.java:120,383,663,672,706,715,793,802` comprueban `closed` antes de lanzar y dentro de `Platform.runLater`, así como en `onStatus`. |
| **H237** (mensajes en Miembros multi-familia y Conversaciones) | **Cerrado** | `UserText.editMemberError` (`UserText.java:86-90`) y `FamilyMembersView.java:481-486` explican el 400 al cambiar correo o contraseña temporal; `ConversationsView.java:114` añade `UserText.error(ex)`. Cubierto en `UserTextTest`. *(Matiz menor aplazable en H241 si se cambia correo junto con `SEND_RESET`.)* |

---

## 2. Hallazgos nuevos

Rutas de producción relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/` salvo indicación expresa.

### H238 — Alta (Impide aprobar) — `doLogout()` y `confirmDeleteAccount()` llaman a `showLogin()` sin comprobar que cerraran la sesión vigente; pueden expulsar a la persona siguiente con su sesión abierta y romper el aislamiento al cambiar de servidor

- **Archivos:**
  - `ui/MainWindow.java:144-152,183-184,821-828`
  - `ui/ProfileView.java:59-75,612-655`
  - `ui/LoginView.java:244-251`
  - `core/AppSession.java:146-150`
  - `data/repository/AuthRepository.java:71-84`
- **Escenario concreto:**
  1. Ana pulsa «Cerrar sesión» (`MainWindow.doLogout()`, línea 821). Se deshabilita solo `logoutBtn`, se cierran los chats y se lanza `POST /api/v1/auth/logout` en un hilo virtual (hasta 10–30 s de espera en red lenta o caída), mientras el resto de `MainWindow` sigue interactivo. *(Mismo inicio si Ana confirma «Eliminar cuenta» en `ProfileView.confirmDeleteAccount()`, línea 638, cuyo `DELETE /api/v1/auth/account` tarda en responder y cuyo botón ni siquiera se deshabilita.)*
  2. Antes de que esa petición termine, Ana cambia de servidor en Ajustes → Servidor (o en el caso de borrar cuenta, pulsa «Cerrar sesión»): `leaveBeforeChangingTo()` cierra `L_ana`, guarda el servidor B y llama a `showLogin()`.
  3. Berta inicia sesión en `LoginView` (`L_berta` abierta y persistida en `Preferences`). `MainWindow.showMain()` arranca `triggerInitialSync()`, `loadFamilyChoices()`, `loadInitialActivity()` y los chats de Berta.
  4. Termina entonces el `logout(L_ana)` (o `deleteAccount(L_ana, ...)`) atrasado de Ana. `session.clear(L_ana)` no borra a Berta, **pero a continuación se ejecuta incondicionalmente `Platform.runLater(this::showLogin)` (`MainWindow.java:826`) o `Platform.runLater(onAccountDeleted)` (`ProfileView.java:643`, sin envolver con guarda en el constructor `ProfileView.java:74`)**.
  5. `MainWindow.showLogin()` (`MainWindow.java:144-152`) cierra chats, vacía cachés y muestra `LoginView` **sin llamar a `context.getSession().clear()`**. Berta queda expulsada a `LoginView` mientras **`L_berta` sigue activa en `AppSession`**.
  6. Si alguien escribe otro servidor (servidor C) en `serverUrlField` y pulsa «Iniciar sesión», `LoginView.doSubmit()` (`LoginView.java:246`) ejecuta `ServerConfig.saveUserBaseUrl(serverC)` **con `L_berta` todavía abierta** —rompiendo el invariante «el servidor solo cambia con la sesión ya cerrada»—. Cualquier petición en curso de Berta (p. ej. `triggerInitialSync()` o una renovación en `ApiClient.authenticate()`), o el propio arranque posterior si el login en el servidor C falla y `L_berta` queda persistida en `Preferences`, leerá la dirección del servidor C y el `accessToken`/`refreshToken` vigentes de `L_berta`, **enviando credenciales de Berta al servidor C**.
- **Origen:** Expuesto/introducido por esta corrección: `logout(who)` y `deleteAccount(who, ...)` se protegieron con `session.clear(who)` para no afectar a una sesión nueva, y toda la garantía de H232 descansa en que `ServerConfig` nunca cambie con `login != null`, pero los callbacks `showLogin` / `onAccountDeleted` quedaron sin condicionar y `LoginView` no asegura sesión cerrada antes de guardar servidor.
- **Propuesta mínima:**
  - Hacer que `AppSession.clear(Scope)` devuelva `boolean` (`true` solo si `isCurrent(scope)` era cierto y limpió la sesión) y propagarlo en `AuthRepository.logout(Scope)` y `deleteAccount(Scope, String)` (o devolver si cerró).
  - En `MainWindow.doLogout()` y en `ProfileView.confirmDeleteAccount()` (o envolviendo `onAccountDeleted` en `MainWindow` / `ProfileView`), ejecutar `showLogin()` en el hilo de JavaFX **solo si** la operación cerró su propia sesión y `!context.getSession().isLoggedIn()`.
  - Como defensa en profundidad, antes de `ServerConfig.saveUserBaseUrl(...)` en `LoginView.doSubmit()` (y al entrar en `showLogin()` si no se desea nunca mostrar `LoginView` con sesión viva), garantizar que no existe sesión abierta (`if (context.getSession().isLoggedIn()) context.getSession().clear();`), haciendo inquebrantable el invariante `login == null` al escribir `ServerConfig`.
  - Añadir prueba en `AuthRepositoryTest` (retorno `boolean` de `logout`/`deleteAccount` frente a sesión ya sustituida) y recorrido de regresión que compruebe que un `logout`/`deleteAccount` tardío de Ana no expulsa a Berta ni deja `LoginView` con sesión abierta.

### H239 — Media (Impide aprobar) — Cuando la sesión caduca durante el uso, `ChatView` y `ProfileView` silencian en `onStatus` todos los avisos de error (incluido «La sesión ha caducado. Vuelve a entrar.»)

- **Archivos:**
  - `ui/ChatView.java:118-124,439,483,563,605,666,682,709,725,751,796,812`
  - `ui/ProfileView.java:63-73,406,561,570,585,651,677`
  - `api/ApiClient.java:303-305,326-329,340-342`
  - `data/repository/ChatRepository.java:173-253` y `data/repository/PrivateChatRepository.java:26-106` *(segundo intento tras caducar)*
- **Escenario concreto:**
  1. Ana abre la aplicación con una sesión guardada cuyo `refreshToken` ha caducado o fue revocado (p. ej. tras cambiar la contraseña en Android o tras semanas sin usar el PC), o la sesión caduca mientras usa el escritorio. `MainWindow` sigue abierta porque `ApiClient.authenticate()` llama a `session.clear(who)` (`login = null`, `familyId = null`), pero no redirige a `LoginView`.
  2. Ana está en **Chat familiar** (`ChatView`, con `closed == false`) y pulsa **Enviar** (o **Imagen**, **Editar**, **Eliminar**, **Exportar chat**, **Borrar chat para mí**).
  3. La petición recibe `401`, falla la renovación y `authenticate()` ejecuta `session.clear(who)` (`login = null`). Al volver la `ApiException(401)`, `ChatView` llama a `onStatus.accept("No se ha podido enviar el mensaje. La sesión ha caducado. Vuelve a entrar.")`.
  4. El wrapper `onStatus` de `ChatView.java:119-123` comprueba `if (!closed && context.getSession().isCurrent(mine))`. Como `login` ya es `null`, `isCurrent(mine)` devuelve **`false`** y **descarta el aviso en silencio**. El botón se vuelve a habilitar, el mensaje no se envía y la familia no ve ningún error ni explicación en pantalla.
  5. Exactamente lo mismo ocurre en **Perfil y cuenta** (`ProfileView.java:69-73`), cuyo wrapper `onStatus` comprueba `isCurrent(mine)`: **Editar nombre**, **Cambiar la foto**, **Cambiar imagen del grupo**, **Eliminar cuenta** y **Enviar correo de verificación** fallan en **silencio absoluto** al caducar la sesión.
  6. *Efecto secundario en el segundo intento:* una vez que `session.clear(who)` limpia también `familyId`, cualquier reintento posterior en `ChatRepository`, `PrivateChatRepository` o mutaciones de `FamilyRepository` evalúa `scope.requireFamily()` antes de `api.as(scope)`, lanzando `IllegalStateException("No hay familia en la sesión")` en lugar de `ApiException(401)`; `UserText` lo traduce como «Prueba de nuevo.» en vez de «La sesión ha caducado. Vuelve a entrar.» (visible en `PrivateChatView` y en `onChangeRole`/`onRemoveMember` de `FamilyMembersView`).
- **Origen:** Introducido por esta tarea: en `main` los errores de `ChatView` y `ProfileView` sí llegaban a `statusBar`; en ronda 1 se añadió `isCurrent(mine)` en `ChatView` y en ronda 2 se extendió a `ProfileView` junto con `login = null` en `clear()`.
- **Propuesta mínima:**
  - En `ChatView.java:120`, cambiar la condición de `onStatus` a `if (!closed && (context.getSession().isCurrent(mine) || !context.getSession().isLoggedIn()))`: mientras la vista siga montada en `MainWindow` (`!closed`) y no haya entrado otra persona (`!isLoggedIn()`), Ana sí ve «La sesión ha caducado. Vuelve a entrar.»; en cuanto se cierra la vista (`closeChats()` al salir, cambiar de familia o de servidor) o entra Berta, se bloquea cualquier aviso.
  - En `ProfileView`, añadir una marca `closed` (puesta desde `MainWindow.showLogin()`/`showMain()`, igual que en los chats) y aplicar el mismo criterio `!closed && (isCurrent(mine) || !isLoggedIn())` a `onStatus` (eso evita además que un aviso de foto de grupo de la familia A aparezca en la familia B si Ana cambió de familia).
  - *(Opcional en esta misma ronda o aplazable)* Comprobar `api.as(scope)` / `session.accessTokenOf(scope) == null` antes de `scope.requireFamily()` (o lanzar `ApiException(401)` en `requireFamily()` cuando `login == null`) para que el segundo intento también diga «La sesión ha caducado. Vuelve a entrar.» en lugar de «Prueba de nuevo.».

### H240 — Baja (Aplazable) — Cambiar de servidor en Ajustes cuando la sesión ya caducó no cierra los chats, no limpia cachés ni lleva a `LoginView`

- **Archivo:** `ui/MainWindow.java:1289-1296,1314-1348`
- **Escenario concreto:** Ana tiene abierta la pantalla Ajustes → Servidor; su sesión caduca en segundo plano (`authenticate()` → `session.clear(who)` → `isLoggedIn() == false`). Ana cambia la dirección al servidor B y pulsa «Guardar servidor» (o «Usar servidor por defecto»). `leaveBeforeChangingTo(after)` (`MainWindow.java:1290`) evalúa `!context.getSession().isLoggedIn()` y devuelve `false`. Se guarda el servidor B, pero no se llama a `closeChats()`, no se vacían las cachés del servidor A ni se llama a `showLogin()`; la barra dice «Servidor actualizado.» y Ana sigue dentro de `MainWindow` viendo datos en caché del servidor A sin sesión activa. No hay fuga de credenciales porque `login == null` ya impide enviar peticiones autenticadas.
- **Origen:** Introducido en la refactorización de `leaveBeforeChangingTo()` (aunque el `&& context.getSession().isLoggedIn()` ya existía en ronda 1).
- **Propuesta mínima:** En `MainWindow.leaveBeforeChangingTo(String server)`, dado que el editor de Ajustes solo vive dentro de `MainWindow` (nunca en `LoginView`), devolver `false` únicamente cuando `backendUrl().equals(server)`: si la dirección cambia, cerrar chats, limpiar sesión y volver a `showLogin()` aunque la sesión ya hubiera caducado. *(Trivial de aplicar junto con H238.)*

### H241 — Baja (Aplazable / alinear al corregir H238) — Dos matices menores en `HANDOFF.md` (`markSectionSeen` y lecturas de familia) y en `editMemberError` con `SEND_RESET`

- **Archivos:**
  - `HANDOFF.md:17-22`
  - `data/repository/FamilyRepository.java:20-27,60-70` y `ui/MainWindow.java:228-240`
  - `ui/FamilyMembersView.java:481-486` (frente a `backend/src/main/java/org/gipsybuho/recetasfamiliares/families/FamilyService.java:178-184`)
- **Escenarios concretos:**
  1. `HANDOFF.md:21-22` agrupa lo no cubierto por `Scope` en `FamilyRepository` como «las lecturas de familia (miembros, presencia, actividad y estadísticas)». Sin embargo, `FamilyRepository.markSectionSeen(familyId, section)` (`FamilyRepository.java:60-62`, invocado desde `MainWindow.java:228-240`) es una **escritura** (`POST .../activity/{section}/seen`) sin `Scope`: si Ana navega a Recetas, sale y entra Berta en la misma familia antes de que empiece el hilo virtual, el POST saldría con el token de Berta y apagaría el aviso de novedades de Recetas en la cuenta de Berta. Asimismo, `loadMyFamilies()` y `loadRecipeRanking()` tampoco usan `Scope` en sus llamadas de lectura (aunque sus resultados no contaminan la UI de otra persona). Además, `HANDOFF.md:17` («El servidor solo cambia con la sesión ya cerrada…») requiere corregir H238 para ser exacta.
  2. En `FamilyMembersView.java:481-486`, si un administrador cambia el correo **y a la vez** selecciona «Enviar correo de recuperación» (`SEND_RESET`) para un miembro que pertenece a más de una familia, `FamilyService.java:178-184` rechaza antes el cambio de correo con `400`, pero la rama `SEND_RESET` llama a `UserText.resetEmailError(ex)` y muestra «Revisa los datos.» sin la pista de varias familias que sí da `editMemberError`.
- **Origen:** (1) Documentación y alcance de esta tarea (`markSectionSeen` ya era anterior); (2) introducido al añadir `editMemberError` en ronda 2.
- **Propuesta mínima:** Al actualizar `HANDOFF.md` tras corregir H238–H239, incluir «marcar novedades como vistas» (o pasar `markSectionSeen` a `Scope`, cambio mínimo) y mencionar todas las lecturas de familia en «Lo que no cubre». El caso combinado `correo + SEND_RESET` puede ajustarse en una línea o quedar para una tarea posterior.

---

## 3. Dictamen sobre los ejes pedidos en ronda 2

| Eje de revisión | Dictamen |
|---|---|
| **Qué ve la familia cuando algo se descarta en silencio** | **Problema nuevo/expuesto (H239):** cuando la sesión caduca en uso normal (`authenticate` → `session.clear(who)`), `ChatView` y `ProfileView` descartan en silencio **todos** los errores en `onStatus` y no avisan de que la sesión ha caducado. En el resto de descartes por cambio real de cuenta o de familia (cierre de `ChatView`/`PrivateChatView`, `loadFamilyChoices`, `FamilyMembersView.refresh`, `setProfile`, `setDetectedRole`), el descarte silencioso sí es correcto porque la persona ya está mirando otra familia o ha salido. |
| **Qué pasa al cambiar de servidor** | **Bien diseñado en Ajustes y `ApiClient`, roto por una puerta trasera en `LoginView` (H238):** el orden `cuenta → dirección → token` en `authorized()`, `fetchImage()`, `authenticate()`, `RecipeRepository` y `ChatSocket` funciona bajo relación *happens-before* (vía `AppSession` y `Preferences`) **siempre que `ServerConfig` solo cambie con `login == null`**. En Ajustes (`leaveBeforeChangingTo`) se cumple, salvo el fallo de UX menor cuando ya caducó la sesión (H240); en `LoginView`, H238 permite que `showLogin()` se muestre con `L_berta` abierta y que `LoginView` cambie el servidor sin cerrarla. |
| **Qué pasa al salir y al entrar** | **Entrar queda bien aislado; salir/borrar cuenta tiene la carrera H238.** `AuthRepository.applyAuthResponse()` usa `session.open(...)`, limpiando primero todo resto de la persona anterior (tokens, familia, rol, avatar, `lastSyncTime`, `Preferences`), y `LoginView.doSubmit()` bloquea reenvíos por Intro. En sentido contrario, `doLogout()` y `confirmDeleteAccount()` usan `api.as(scope)` y `session.clear(scope)`, pero llaman a `showLogin()` incondicionalmente al terminar (H238). |
| **¿Queda algún camino para usar, escribir o cerrar cuenta, familia o servidor de otra persona?** | **Sí, dos vías:** (1) **H238 (Alta):** `doLogout()` / `confirmDeleteAccount()` tardíos expulsan a Berta a `LoginView` con su sesión viva y permiten filtrar sus tokens al siguiente servidor elegido en `LoginView`. (2) **Fuera de `Scope` (residual/documentado):** `FamilyRepository.markSectionSeen` (H241, escritura menor que puede apagar un punto de novedades de otra persona de la misma familia si entra antes de arrancar el hilo), y los módulos expresamente excluidos en `HANDOFF.md` (`RecipeRepository`, `ShoppingListRepository`, `NoteRepository`, `MenuRepository`, `StockRepository`, `FavoriteRepository`, `SyncRepository`, lecturas de `FamilyRepository` y `fetchImage` sin `as(who)`), previstos para el sprint 6.2 — en los cuales, una vez cerrado H238, una petición solo puede tomar la cuenta/familia vigente al arrancar, pero nunca mezclar el token de una persona con el servidor de otra ni cerrar una sesión ajena. |
| **¿Dice `HANDOFF.md` lo que hace el código?** | **Casi completo, salvo dos puntos:** (1) línea 17 («El servidor solo cambia con la sesión ya cerrada…») no se sostiene hasta cerrar H238; (2) líneas 21–22 omiten `markSectionSeen` (escritura) al listar lo no cubierto de familia (H241). El resto (errores, miembros, chats, fotos WebP, cifras de 310 pruebas y residuos declarados) coincide con el código y con `tests.txt`. |

---

## 4. Qué impide aprobar y qué puede ir a una tarea posterior

- **Impiden aprobar (corregir en ronda 3):**
  - **H238 (Alta):** condicionar `showLogin()` tras `doLogout()` y `confirmDeleteAccount()` a que su sesión fuera realmente la cerrada (y `!isLoggedIn()`), y asegurar sesión cerrada antes de guardar servidor en `LoginView`.
  - **H239 (Media):** permitir que `ChatView` y `ProfileView` muestren errores (en particular «La sesión ha caducado. Vuelve a entrar.») mientras sigan abiertas en `MainWindow` y no haya entrado otra persona (`!closed && (isCurrent(mine) || !isLoggedIn())`).
- **Conviene ajustar en la misma pasada (cambios de 1–3 líneas, o aplazables si se prefiere):**
  - **H240 (Baja):** simplificar `leaveBeforeChangingTo` para volver a `showLogin()` aunque la sesión ya hubiera caducado.
  - **H241 (Baja):** precisar en `HANDOFF.md` lo no cubierto (`markSectionSeen` y lecturas de familia, o pasar `markSectionSeen` a `Scope`) y, si se toca `FamilyMembersView`, cubrir `correo + SEND_RESET`.
- **Aplazables a tarea posterior (ya previstos en hoja de ruta):**
  - Reservas R267–R270 de Codex (tarea del menú lateral).
  - Extender `AppSession.Scope` a los demás repositorios (`RecipeRepository`, `ShoppingListRepository`, `NoteRepository`, `MenuRepository`, `StockRepository`, `FavoriteRepository`, `SyncRepository`), lecturas de familia e imágenes (sprint 6.2).
  - Residuos ya declarados (vaciado remoto hasta reabrir, guardado atómico de recetas en escritorio, renovación de token en fotos de recetas).

---

## 5. Validación ejecutada y no ejecutada

### Ejecutada (solo lectura dentro de `C:/tmp/w4/.superpowers/revision-53/`)
- Lectura íntegra de `diff-correccion.patch` (1.762 líneas), `ronda1-antigravity.md`, `ronda1-codex.md`, `log.txt`, `evidencia.json`, `tests.txt` y `scan.txt`, así como comprobación de `diff-tarea.patch`.
- Lectura completa de los archivos de producción modificados y relacionados en `fuentes/`: `ApiClient.java`, `AppSession.java`, `AppContext.java`, `ServerConfig.java`, `AuthRepository.java`, `ChatRepository.java`, `PrivateChatRepository.java`, `FamilyRepository.java`, `RecipeRepository.java`, `UserRepository.java`, `ChatSocket.java`, `LoginView.java`, `MainWindow.java`, `ProfileView.java`, `FamilyMembersView.java`, `ChatView.java`, `PrivateChatView.java`, `ConversationsView.java`, `RecipeDetailView.java`, `ChatLog.java`, `UserText.java`, `FamilyService.java`, `HANDOFF.md` y `roadmap.md`.
- Lectura de las pruebas nuevas y actualizadas en `fuentes/`: `ApiClientHttpTest.java`, `AppSessionTest.java`, `AuthRepositoryTest.java`, `ServerConfigTest.java`, `ChatRepositoryHttpTest.java`, `FamilyRepositoryHttpTest.java`, `PrivateChatRepositoryHttpTest.java`, `UserRepositoryHttpTest.java`, `UserTextTest.java` y `StylesTest.java`.
- Comprobación de `evidencia.json`: `commit` (`0b98032871f4a075299d86a1a33c28d0bbc0fe0a`), `base_commit` (`d50196c98be84b53c01c9659f37d1678677b2f44`), 34 `owned_paths`, perfil `desktop` (`mvn -B -f desktop/pom.xml test`, `exit_code: 0`, 9.802 ms).
- Suma independiente de las 45 clases de prueba en `tests.txt`: **310 pruebas**, **1 omitida** (`TokenVaultTest`), **0 fallos**, **0 errores** (coincide con el total declarado).
- Lectura de `scan.txt`: Semgrep 0 hallazgos; TruffleHog 3 coincidencias no verificadas en URLs de ejemplo (`example.test`), sin bloqueantes.

### No ejecutada
- No se han ejecutado comandos, compilación Maven, pruebas unitarias ni validadores de gobernanza (`--authorship`, `--gate`) por restricción de solo lectura sin ejecución.
- No se ha recalculado independientemente el SHA-256 de `evidencia.json` ni el estado del repositorio Git.
- No se han reproducido independientemente los recorridos declarados fuera del repositorio (230 comprobaciones de la ventana principal, 68 de vistas, 25 cambios de servidor con seis hilos, 300.000 secuencias del servidor modelo, 35 mutaciones).
- No se ha probado contra el servidor real ni en el instalador.
- No se han modificado archivos, creado commits ni lanzado subagentes.

---

**Revisiones pendientes:** Ronda 2 de Codex (si no se ha cerrado ya) y ronda 3 de Google Antigravity tras corregir H238 y H239 (y alinear `HANDOFF.md`).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
