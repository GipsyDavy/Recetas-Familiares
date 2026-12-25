Commit: 7e51daa74a465898e3a2b7765763b1fc3d32947b
Evidencia-SHA256: 470c1e71aa0f69cd03ad04df19eb4d51c0d8f3eaa1f7ab0e75fc75fa0505239f
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

**Ronda 3 de 3.** Tarea `fix-2026-12-24-escritorio-chats-y-familia` (rango completo `d50196c98be84b53c01c9659f37d1678677b2f44..7e51daa74a465898e3a2b7765763b1fc3d32947b`, corrección respecto a ronda 2 en `diff-correccion.patch`). Revisión en solo lectura de diseño y riesgo.

**Nada impide aprobar.** Los hallazgos de ronda 2 (H238 a H241, así como R271 a R273) quedan cerrados en lo sustancial y el invariante central de aislamiento —que ninguna operación envíe credenciales de una persona a otro servidor, use otra cuenta en las rutas con `Scope` ni cierre la sesión de quien entró después— se sostiene ahora también a través de toda la navegación de JavaFX. Quedan únicamente dos reservas aplazables de baja criticidad de negocio (sin impacto en aislamiento familiar, credenciales ni pérdida de datos): una regresión menor de aviso al caducar la sesión durante la carga de Miembros junto con dos casos secundarios preexistentes y un matiz de `HANDOFF.md` (**H242**, Media), y los atajos `Ctrl+,`/`F1` durante el inicio de sesión (**H243**, Baja, anterior). Fusionar solo afecta al escritorio y no despliega servidor ni publica versión (`1.6.0` en espera).

---

## 1. Dictamen sobre H238 a H241 (y R271 a R273) de ronda 2

| Hallazgo | Estado | Comprobación en `7e51daa` |
|---|---|---|
| **H238 / R271** (`doLogout` y `confirmDeleteAccount` llamando a `showLogin` sin guarda y respuesta de login sustituida instalando tokens) | **Cerrado** | `MainWindow.loginShown` (`MainWindow.java:85,155,169`) y `showLoginIfOut()` (`148-152`) ejecutan `showLogin()` en JavaFX solo si `!loginShown && !context.getSession().isLoggedIn()`, tanto tras `doLogout()` (`845`) como tras `onAccountDeleted` (`196`). `AppSession.startEntry()` (`AppSession.java:166-170`) limpia cualquier sesión previa y crea un `Entry` de un solo uso antes de `ServerConfig.saveUserBaseUrl()` en `LoginView.doSubmit()` (`LoginView.java:249-258`). `AppSession.open(Entry, ...)` (`AppSession.java:176-184`) solo instala tokens si `attempt == entry`, invalida `entry` al abrir (`clear()` lo deja a `null`, `276`) y devuelve el `Scope` abierto; `AuthRepository.applyAuthResponse()` (`AuthRepository.java:32-43`) rechaza con `401` un intento sustituido sin tocar `AppSession` y escribe el perfil con `setProfile(who, ...)`. `clear(Scope)` (`AppSession.java:152-156`) comprueba `isCurrent(scope)` antes de limpiar, por lo que una salida tardía no anula un `entry` en curso ni expulsa a quien ya entró. Cubierto en `AuthRepositoryTest.laRespuestaDeUnIntentoSustituidoNoAbreLaSesion` (`AuthRepositoryTest.java:125-147`). |
| **H239** (`ChatView` y `ProfileView` silenciando errores al caducar la sesión; segundo intento con `IllegalStateException`) | **Cerrado** | `ChatView.java:119-123` y `ProfileView.java:70-74` permiten avisar en `onStatus` con `!closed && (context.getSession().isCurrent(mine) || !context.getSession().isLoggedIn())`: al caducar la sesión mientras la vista sigue montada sí llega «La sesión ha caducado. Vuelve a entrar.», y al salir, cambiar de familia o cambiar de servidor `MainWindow.closeViews()` (`MainWindow.java:478-488`) llama a `chatView.shutdown()`, `conversationsView.shutdown()` y el nuevo `profileView.shutdown()` (`ProfileView.java:80-82`), silenciando todo lo tardío. `AppSession.Scope.requireFamily()` (`AppSession.java:32-40`) lanza `ApiException(401)` cuando `login == null`, unificando el mensaje del segundo intento en chats y mutaciones de familia. Cubierto en `AppSessionTest.sinSesionLoQueFaltaEsEntrarYNoLaFamilia` (`AppSessionTest.java:179-188`). |
| **H240** (`leaveBeforeChangingTo` ignorando el cambio de servidor con sesión ya caducada) | **Cerrado** | `MainWindow.leaveBeforeChangingTo(String server)` (`MainWindow.java:1308-1315`) ya solo devuelve `false` si `backendUrl().equals(server)`. Cualquier cambio de dirección (Guardar o Usar servidor por defecto) cierra las vistas, limpia la sesión y las cachés y lleva siempre a `LoginView`. |
| **H241 / R273** (`markSectionSeen` sin `Scope`, precisión de `HANDOFF.md` y combinación `correo + SEND_RESET`) | **Cerrado** *(salvo el matiz de `HANDOFF.md:19` recogido en H242)* | `FamilyRepository.markSectionSeen(AppSession.Scope, String)` (`FamilyRepository.java:60-62`) y `MainWindow.markSectionSeen(String)` (`MainWindow.java:237-250`) usan `api.as(who)` y `who.requireFamily()`, cubierto en `FamilyRepositoryHttpTest.java:185`. `FamilyMembersView.java:480-487` calcula `changesEmail` y llama a `UserText.resetEmailError(ex, changesEmail)` (`UserText.java:93-95`), que mantiene el aviso del `503` y muestra la pista de varias familias ante `400` si cambia el correo, cubierto en `UserTextTest.java:66-72,112-119`. `HANDOFF.md:20-23` lista `markSectionSeen` dentro de `Scope` y enumera todas las lecturas de familia fuera de él. |
| **R272** *(de Codex)* (sesión invalidada durante la entrada o la carga del selector de familias) | **Cerrado en `LoginView`; parcial en selector de familias** | `LoginView.java:279-285` solo llama a `onLoginSuccess.run()` si `context.getSession().isCurrent(who)`; si caducó durante `detectAndSaveRole`/`fetchMe`, devuelve los botones y muestra «La sesión ha caducado. Vuelve a entrar.». En `MainWindow.loadFamilyChoices()` (`MainWindow.java:427-433`) cubre el caso en que `loadMyFamilies()` responde 200 tras caducar la sesión, pero no el `401` directo en el bloque `catch` (ver H242). |

---

## 2. Hallazgos nuevos (desde H242)

Rutas de producción relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/` salvo indicación expresa.

### H242 — Media (Aplazable) — Al caducar la sesión, `FamilyMembersView.refresh()` queda atascada en «Cargando miembros...» y tres vías secundarias no dicen que la sesión ha caducado

- **Archivos:**
  - `ui/FamilyMembersView.java:233-271,370-374,494-498`
  - `ui/MainWindow.java:449-455`
  - `ui/ProfileView.java:377-379`
  - `HANDOFF.md:19`
- **Escenarios concretos:**
  1. **Miembros al cargar (`FamilyMembersView.java:266-271`) — introducido por esta tarea:** Ana abre **Miembros** o pulsa **Actualizar** cuando su sesión caduca (o arranca la aplicación con el `refreshToken` caducado, ya que `new FamilyMembersView(...)` lanza `refresh()` en el constructor). `loadMyFamilies()` o `loadMembers(familyId)` recibe `401`, falla la renovación y `ApiClient.authenticate()` llama a `session.clear(who)`, que pone `session.familyId = null`. El `catch` ejecuta `if (!familyId.equals(context.getSession().getFamilyId())) return;`: al comparar `"fam-1"` con `null` retorna antes de actualizar `statusLabel`, dejando la tabla vacía y el texto fijado indefinidamente en **«Cargando miembros...»**. Si Ana vuelve a pulsar **Actualizar** (o **Editar** / **Añadir miembro**, líneas `236,371,495`), las comprobaciones previas de `familyId == null` muestran «Sin sesión de familia activa.» en lugar de «La sesión ha caducado. Vuelve a entrar.» (mientras que «Cambiar rol», «Expulsar» y «Crear familia» sí lo dicen gracias a `Scope.requireFamily()`/`api.as(scope)`).
  2. **Selector de familias ante `401` directo (`MainWindow.java:449-455`) — anterior / corrección parcial de R272:** el nuevo aviso «La sesión ha caducado. Vuelve a entrar.» de `MainWindow.java:428-433` solo se alcanza si `loadMyFamilies()` devolvió HTTP 200 y otro hilo caducó la sesión antes de `Platform.runLater`. En el caso más frecuente —que el propio `loadMyFamilies()` reciba `401` al abrir con una sesión guardada caducada o al recargar familias— entra en `catch (Exception ex)` y muestra el texto fijo «No se pudieron cargar tus familias.» sin pasar por `UserText.error(ex)`.
  3. **Imagen del grupo en Perfil al segundo intento (`ProfileView.java:377-379`) — anterior, expuesto al vaciarse `familyId` al caducar:** si la sesión ya había caducado (`login == null`, `familyId == null`) y un administrador pulsa «Cambiar imagen del grupo», `if (scope.familyId() == null) return;` retorna en silencio sin abrir el selector ni mostrar aviso (a diferencia de cambiar nombre o foto personal).
  4. **Precisión de `HANDOFF.md:19`:** la frase «Si la sesión caduca, el chat, el perfil, los miembros, el selector de familias y la entrada lo dicen» resulta ligeramente más amplia que los tres casos anteriores.
- **Origen:** (1) introducido por esta tarea al añadir el filtro `if (!familyId.equals(context.getSession().getFamilyId())) return;` al `catch` de `FamilyMembersView.refresh()`; (2) y (3) anteriores a esta tarea (parcialmente tocados en ronda 3); (4) documentación de esta ronda.
- **Por qué es aplazable:** no hay fuga de datos entre familias, envío de credenciales a otro servidor ni pérdida de datos; «Cerrar sesión» sigue siempre operativo y el chat, el perfil (nombre/foto) y las acciones de miembros sí informan de la caducidad. Esta rama no publica versión (`1.6.0` en espera) y la siguiente tarea de escritorio (8.0a / 6.2) vuelve a tocar estas vistas.
- **Propuesta mínima (para la siguiente tarea de escritorio):**
  - En `FamilyMembersView.java:267`, permitir el aviso cuando no hay nadie dentro (`if (!familyId.equals(context.getSession().getFamilyId()) && context.getSession().isLoggedIn()) return;`), y en `236,371,495` distinguir `!context.getSession().isLoggedIn()` («La sesión ha caducado. Vuelve a entrar.») de la falta de familia con sesión abierta.
  - En `MainWindow.java:452`, usar `status.setText("No se pudieron cargar tus familias. " + UserText.error(ex));` (y ajustar el `promptText` si `!isLoggedIn()`).
  - En `ProfileView.java:379`, cuando `!context.getSession().isLoggedIn()`, llamar a `onStatus.accept("La sesión ha caducado. Vuelve a entrar.");` antes de retornar.

### H243 — Baja (Aplazable) — Los atajos `Ctrl+,` y `F1` comprueban `isLoggedIn()` sin comprobar `!loginShown` y pueden abrir Ajustes sobre `LoginView` mientras termina la entrada

- **Archivo:** `ui/MainWindow.java:122-128`
- **Escenario concreto:**
  1. Berta pulsa «Iniciar sesión» en `LoginView` (`loginShown == true`). `authRepository.login()` recibe el 200 y `session.open()` instala los tokens, por lo que `context.getSession().isLoggedIn()` pasa a `true` mientras el hilo virtual todavía espera la respuesta de `detectAndSaveRole(who)` y `fetchMe(who)` (antes de que `onLoginSuccess` ejecute `showMain()`).
  2. Si Berta pulsa `Ctrl+,` en esa ventana de tiempo, `MainWindow.java:122-125` invoca `openSettingsTab(activeSettingsTab)` → `navigateTo("settings")`, que sustituye `LoginView` en `root.center` por la vista de Ajustes sin barra lateral mientras `loginShown` sigue en `true`.
  3. En un primer arranque donde `profileView` aún es `null`, pulsar «Perfil y cuenta» en esa pantalla lanzaría `NullPointerException`; y si `fetchMe(who)` fallase con `401`, `letRetry()` actualizaría un `LoginView` ya desenganchado dejando la ventana en Ajustes sin barra lateral ni entrada.
  4. **Seguridad comprobada:** no rompe el aislamiento de servidor ni de tokens; incluso si un administrador cambiase el servidor desde ese Ajustes prematuro, `leaveBeforeChangingTo()` limpia la sesión antes de guardar la nueva URL y `ApiClient.authorized()` / `LoginView` descartan la sesión anterior.
- **Origen:** anterior a esta tarea (`MainWindow.java:122-128` no fue modificado en este rango; solo se vuelve trivial de cerrar ahora que existe `loginShown`).
- **Propuesta mínima (para la siguiente tarea de escritorio):** exigir `!loginShown && context.getSession().isLoggedIn()` en los atajos `Ctrl+,` y `F1` (`MainWindow.java:122,126`).

---

## 3. Evaluación de los ejes de ronda 3

| Eje de revisión | Dictamen |
|---|---|
| **Qué ve la familia al salir** | Correcto. `doLogout()` cierra chats y perfil (`closeViews()`), desactiva el botón de salida y, al terminar `logout(scope)`, solo vuelve a `LoginView` si `!loginShown && !isLoggedIn()`. Lo que acaba tras salir queda silenciado por `closed` y no aparece en la entrada ni en la sesión siguiente. Si alguien borra su cuenta y cambia de familia mientras dura el `DELETE`, `session.clear(scope)` limpia su sesión (mismo `login`) y `showLoginIfOut()` sí lleva a la entrada. |
| **Qué ve la familia al entrar** | Correcto. `startEntry()` limpia cualquier resto previo y anula el intento anterior antes de guardar el servidor; `open(entry, ...)` consume ese `Entry` en un solo uso. Si la sesión caduca durante `detectAndSaveRole` o `fetchMe`, `LoginView` no abre una `MainWindow` a medias: devuelve los controles y avisa «La sesión ha caducado. Vuelve a entrar.». *(Salvo la ventana muy estrecha de `Ctrl+,` en H243.)* |
| **Qué ve la familia al caducar la sesión** | Resuelto en chats (familiar y privado, 1.er y 2.º intento), perfil (nombre y foto en 1.er y 2.º intento; imagen del grupo en el 1.er intento), entrada y mutaciones de miembros (`onChangeRole`, `onRemoveMember`, `onCreateFamily`, y 1.er intento de editar/añadir). Quedan las tres esquinas menores recogidas en **H242** (`FamilyMembersView.refresh()` atascada en «Cargando miembros...», `catch` del selector de familias con mensaje genérico y 2.º intento silencioso de imagen del grupo en Perfil). |
| **Qué ve la familia al cambiar de servidor** | Correcto. En Ajustes → Servidor, `leaveBeforeChangingTo()` valida la dirección primero y, si cambia, cierra vistas, limpia sesión y cachés y lleva siempre a `LoginView` aunque la sesión ya hubiera caducado (H240 cerrado). En `LoginView`, `startEntry()` limpia e invalida antes de guardar la URL. El orden `cuenta → dirección → token` en `ApiClient.authorized()`, `fetchImage()`, `authenticate()`, `RecipeRepository` y `ChatSocket` garantiza que ningún token de una cuenta salga hacia otro servidor. |
| **Qué ve la familia al cambiar de familia con algo a medias** | Correcto. `switchActiveFamily()` llama a `closeViews()` (`chatView`, `conversationsView` y `profileView` pasan a `closed = true`) antes de cambiar la familia y reconstruir `MainWindow`. Los mensajes, borrados, ediciones y subidas de imagen de chat y miembros iniciados antes siguen dirigidos a la familia de su `Scope` (nunca a la familia nueva) y sus respuestas tardías no contaminan ni muestran avisos en la vista de la familia nueva. Como declara el encargo, un cambio de nombre o foto del perfil sigue aplicándose en la cuenta, pero si falla tras cambiar de familia ya no muestra aviso en la barra de estado (compromiso aceptable derivado de `ProfileView.shutdown()`). |
| **¿Queda algún camino para usar, escribir o cerrar la cuenta, la familia o el servidor de otra persona?** | **No en lo cubierto por la tarea.** Se ha revisado el ciclo completo `LoginView` ↔ `MainWindow` ↔ `ProfileView` ↔ `AuthRepository` ↔ `AppSession` ↔ `ApiClient` ↔ `ChatRepository` ↔ `PrivateChatRepository` ↔ `FamilyRepository` ↔ `UserRepository` ↔ `RecipeRepository`: no queda ningún camino para filtrar un token a otro servidor, instalar tokens de un formulario sustituido, cerrar una sesión ajena o escribir chats, perfil, rol, miembros o novedades vistas en otra cuenta o familia. Quedan únicamente los módulos y lecturas declarados expresamente fuera de `Scope` en `HANDOFF.md:22-23` (recetas, compra, notas, menú, despensa, favoritos, sincronización, lecturas de familia e imágenes sin `as(who)`), previstos para el sprint 6.2; incluso en ellos, al no poder cambiar el servidor con sesión abierta y fallar `tokenOf` sin sesión, ninguna petición puede enviar un token de una persona al servidor de otra ni cerrar una sesión ajena. |
| **¿Dice `HANDOFF.md` lo que hace el código?** | **Sí, con un matiz menor.** Las secciones de errores, miembros, chats, servidor y cuenta de cada petición, `Scope` (incluido `markSectionSeen`), lo que no cubre (todas las lecturas de familia y los siete repositorios restantes), cambio de rol, fotos WebP, residuos declarados y recuento de 312 pruebas (1 omitida, 0 fallos) coinciden con el código y con `tests.txt`. El único matiz menor es la afirmación amplia de `HANDOFF.md:19` sobre el aviso de sesión caducada en miembros y selector de familias, matizada por **H242**. |

---

## 4. Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** nada.
- **Puede ir a una tarea posterior (próxima tarea de escritorio, 8.0a o 6.2):**
  - **H242 (Media):** aviso de sesión caducada en `FamilyMembersView.refresh()` (y comprobaciones de `familyId == null` en `FamilyMembersView` y `ProfileView.chooseAndUploadFamilyAvatar`) y en el `catch` de `MainWindow.loadFamilyChoices()`, junto con el ajuste de `HANDOFF.md:19` si procede.
  - **H243 (Baja):** añadir `!loginShown` a los atajos `Ctrl+,` y `F1` en `MainWindow.java:122,126`.
  - Reservas previas ya emplazadas: **R267 a R270** (tarea del menú lateral 8.0a), extensión de `AppSession.Scope` al resto de repositorios, lecturas de familia e imágenes (sprint 6.2), y los residuos declarados en `HANDOFF.md` (vaciado remoto hasta reabrir, guardado atómico de recetas en escritorio y renovación de token en fotos de recetas).

---

## 5. Validación ejecutada y no ejecutada

### Ejecutada (solo lectura)
- Lectura íntegra dentro de `C:/tmp/w4/.superpowers/revision-54/` de: `encargo-antigravity.md`, `diff-correccion.patch` (571 líneas), `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json` y los tramos relevantes de `diff-tarea.patch` (líneas 1–4000).
- Lectura completa de las fuentes actualizadas en `C:/tmp/w4/.superpowers/revision-54/fuentes/`: `AppSession.java`, `ApiClient.java`, `ApiException.java`, `AppContext.java`, `ServerConfig.java`, `AuthRepository.java`, `FamilyRepository.java`, `ChatRepository.java`, `PrivateChatRepository.java`, `UserRepository.java`, `RecipeRepository.java`, `ChatSocket.java`, `LoginView.java`, `MainWindow.java`, `ProfileView.java`, `ChatView.java`, `FamilyMembersView.java`, `ConversationsView.java`, `PrivateChatView.java` (líneas 1–800), `UserText.java`, `FamilyService.java`, `HANDOFF.md` y `roadmap.md`.
- Lectura de las pruebas en `fuentes/`: `AppSessionTest.java`, `AuthRepositoryTest.java`, `ApiClientHttpTest.java`, `FamilyRepositoryHttpTest.java`, `UserRepositoryHttpTest.java`, `ChatRepositoryHttpTest.java`, `PrivateChatRepositoryHttpTest.java`, `UserTextTest.java` y `StylesTest.java`.
- Comprobación de `evidencia.json`: `commit` `7e51daa74a465898e3a2b7765763b1fc3d32947b`, `base_commit` `d50196c98be84b53c01c9659f37d1678677b2f44`, 34 `owned_paths`, perfil `desktop` (`mvn -B -f desktop/pom.xml test`, `exit_code: 0`, 8.426 ms).
- Recuento aritmético independiente de las 45 clases en `tests.txt`: **312 pruebas, 1 omitida (`TokenVaultTest`), 0 fallos, 0 errores** (+2 pruebas respecto a ronda 2: `AppSessionTest.sinSesionLoQueFaltaEsEntrarYNoLaFamilia` y `AuthRepositoryTest.laRespuestaDeUnIntentoSustituidoNoAbreLaSesion`).
- Lectura de `scan.txt`: Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 hallazgos no verificados en URLs `example.test`, 0 bloqueantes.
- *(Nota de transparencia de sesión: antes de abrir `encargo-antigravity.md` se leyeron inicialmente en solo lectura `docs/operations/modelos-multiagente.md`, `.agents/review-ledger.yaml`, `docs/operations/piloto-gobernanza.md`, `HANDOFF.md` y `docs/operations/LECCIONES_OPERATIVAS.md` siguiendo `AGENTS.md` §1; a partir de la lectura del encargo todas las lecturas se restringieron exclusivamente a `C:/tmp/w4/.superpowers/revision-54/`.)*

### No ejecutada
- No se han ejecutado comandos, compilación Maven, pruebas unitarias ni validadores de gobernanza (`--authorship`, `--gate`) por restricción de solo lectura sin ejecución.
- No se ha recalculado independientemente el SHA-256 de `evidencia.json` ni comprobado Git en vivo.
- No se han reproducido ni inspeccionado independientemente los recorridos externos con ventanas reales (260 con la principal y 68 con las vistas), las 300.000 secuencias del servidor modelo ni las 50 mutaciones comunicadas.
- No se ha probado contra el servidor real ni en el instalador.
- No se ha ejecutado `owasp-compliance-checker` (herramienta no disponible en esta sesión); se aplicó análisis estático manual sobre gestión de sesión, aislamiento de credenciales/servidor y manejo de errores.
- No se han modificado archivos, creado commits ni lanzado subagentes.

---

**Revisiones pendientes:** ronda 3 de Codex sobre `7e51daa74a465898e3a2b7765763b1fc3d32947b` (por parte de Google Antigravity, ninguna).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
