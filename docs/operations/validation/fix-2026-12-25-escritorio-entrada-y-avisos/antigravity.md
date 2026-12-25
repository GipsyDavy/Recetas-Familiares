Commit: 6f6462f5258a2fd31ca7d0384c2c2c3ae88ba256
Evidencia-SHA256: 9e96a2bcf673f8aaf909e2aa264c6594384c70d03b21a07918c44196d904418a
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

**Ronda 1 de 3.** Tarea `fix-2026-12-25-escritorio-entrada-y-avisos` (sucesora de `fix-2026-12-24-escritorio-chats-y-familia`, rango completo `d50196c98be84b53c01c9659f37d1678677b2f44..6f6462f5258a2fd31ca7d0384c2c2c3ae88ba256`, cambios respecto a la ronda 3 en `diff-correccion.patch`). Revisión en solo lectura de diseño y riesgo.

**Nada impide aprobar.** H242, H243 y R274 a R278 quedan cerrados, así como los cuatro casos adicionales corregidos por Claude Code. El testigo de estancia `MainWindow.visit` cierra el acceso mediante teclado a vistas anteriores durante la entrada, impide que salidas o borrados tardíos retiren la ventana de una persona posterior (incluso con su sesión caducada), aísla la barra de estado y las alertas de sincronización entre cuentas y deja coherentes los avisos de sesión caducada en el selector, Miembros, Perfil y chats. Quedan únicamente dos reservas aplazables de severidad **Baja**, sin impacto en aislamiento familiar, credenciales, servidor ni pérdida de datos (**H244** y **H245**). Fusionar solo afecta al escritorio: no despliega servidor ni publica versión (`1.6.0` en espera).

---

## 1. Dictamen sobre H242, H243 y R274 a R278 (y casos adicionales)

| Punto | Estado | Comprobación en `6f6462f` |
|---|---|---|
| **R274 y H243** (atajos `Ctrl+,`, `F1`, `Ctrl+F` durante la entrada con tokens ya instalados; tema al salir) | **Cerrado** *(matiz menor en H244)* | `MainWindow.loginShown` pasa a ser `visit` (`MainWindow.java:85-86`): `null` en `showLogin()` (`159`), nuevo `Object` en `showMain()` solo si era `null` (`174-177`, conservado al cambiar de familia). `scene.setOnKeyPressed` (`119-135`) retorna al principio cuando `visit == null` (`120-122`), bloqueando `Ctrl+F`, `Ctrl+,` y `F1` mientras se ve `LoginView`, incluso cuando `AppSession.open()` ya puso tokens antes de `onLoginSuccess`. `refreshSettingsView()` (`1298-1301`) también retorna si `visit == null`, evitando que una transición de tema remonte Ajustes sobre `LoginView`. |
| **R275** (salida o borrado tardíos retirando la ventana de una persona posterior cuya sesión caducó) | **Cerrado** | `doLogout()` (`MainWindow.java:875-883`) captura `Object mine = visit;` y delega en `showLoginFrom(mine)` (`151-156`); `ProfileView` (`209-210`) recibe `() -> showLoginFrom(mine)` con el `mine` de esa estancia. `showLoginFrom` solo llama a `showLogin()` si `visit == from`: una respuesta tardía de Ana no cierra la ventana de Berta aunque la sesión de Berta haya caducado, y un borrado de cuenta de Ana mientras Ana cambia de familia sí conserva `visit` y la lleva a la entrada. |
| **R276** (barra de estado con avisos de la cuenta anterior o avisos en cola) | **Cerrado** *(matiz menor en H244)* | `showLogin()` (`MainWindow.java:160`) y `showMain()` al crear una estancia nueva (`176`) vacían `statusBar.setText("")`. `setStatus(String)` (`725-732`) captura `Object mine = visit;` y solo escribe en `Platform.runLater` si `visit == mine`. `StockView`, `ChatView` y `ProfileView` (`179-183,190,195,209`) reciben un `Consumer<String> status` ligado a `mine`. Los avisos de cambio y restablecimiento de servidor (`1378-1380,1399-1401`) se emiten tras `showLogin()` (con `visit == null`), quedando visibles en `LoginView` y borrándose al entrar en `showMain()`. |
| **R277 y H242** (selector de familias, Miembros e imagen del grupo en Perfil al caducar la sesión) | **Cerrado** *(esquina muy estrecha en H245)* | `UserText.SESSION_OVER` (`UserText.java:15,67`) unifica `"La sesión ha caducado. Vuelve a entrar."` (usado también en `LoginView.java:283`). `MainWindow.loadFamilyChoices()` (`MainWindow.java:446-451,472-480`) deshabilita el selector tanto si caduca con 200 en vuelo como si falla la propia petición, pone `"Sin sesión"` cuando `!isLoggedIn()` y muestra `UserText.error(ex)`. `switchActiveFamily()` (`491-496`) avisa con `UserText.SESSION_OVER` y no guarda familia sin sesión. `FamilyMembersView` (`FamilyMembersView.java:232-234,242,272-274,377,502`) usa `noFamily()` y en el `catch` de `refresh()` solo descarta si `isLoggedIn() && !familyId.equals(...)`, evitando quedarse en `"Cargando miembros..."`. `ProfileView.chooseAndUploadFamilyAvatar()` (`ProfileView.java:385-388`) avisa con `UserText.SESSION_OVER` si `scope.familyId() == null` y `!isLoggedIn()`. |
| **R278** (un fallo previo de red en el chat tapaba la caducidad posterior y mantenía reintentos sin sesión) | **Cerrado** | `ChatLog` (`ChatLog.java:43-44,74,114,138-143`) guarda `failure`, lo limpia en `clear()` y `finishLoading()` y compara en `isNewFailure(String)` (cubierto en `ChatLogTest.java:89-99`). `ChatView.java:437-443` y `PrivateChatView.java:327-333` notifican cualquier cambio de motivo y solo reprograman `retry` si `context.getSession().isLoggedIn()`. |
| **Casos adicionales corregidos por Claude Code** | **Cerrado** *(salvo H244 en tema)* | `MainWindow.loadInitialActivity()` (`MainWindow.java:230-248`) comprueba `scope.equals(context.getSession().scope())` antes de pintar puntos de novedad en la barra lateral. `MainWindow.triggerSync()` (`790-813`) captura `Object mine = visit;` y solo abre `showAlert(...)` si `visit == mine`. `switchActiveFamily()` bloquea elegir familia sin sesión (`493-496`). |

---

## 2. Hallazgos nuevos (desde H244)

Rutas de producción relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/` salvo indicación expresa.

### H244 — Baja (Aplazable) — Al cambiar de tema y salir en menos de 110 ms, `applyThemeWithTransition` sigue escribiendo «Tema aplicado: ...» en la barra de estado de la entrada (y no detiene `themeTransition`)

- **Archivo:** `ui/MainWindow.java:158-169,173-185,1265-1301` *(y caso análogo preexistente en `ui/MainWindow.java:1498-1507`)*
- **Escenario concreto:**
  1. Con las animaciones activas (`MotionPreferences.isReducedMotion() == false`), Ana está en Ajustes → Apariencia y pulsa una tarjeta de tema o modo de color (`applyThemeWithTransition`, `MainWindow.java:1265`). Arranca `fadeOut` de 110 ms.
  2. Antes de transcurrir esos 110 ms, Ana pulsa «Cerrar sesión» (`doLogout()`, respuesta rápida). `showLogin()` (`158-169`) pone `visit = null` y vacía `statusBar.setText("")`, pero no detiene `themeTransition`.
  3. Al finalizar `fadeOut`, su callback (`MainWindow.java:1279-1283`) ejecuta:
     - `ThemeManager.getInstance().applyTheme(theme, mode);`
     - `refreshSettingsView(focusControlId);` — retorna al comprobar `if (visit == null)` (`1299-1301`).
     - `setStatus(status);` (`1282`) — captura `Object mine = visit;` cuando `visit` ya es `null`, encola `Platform.runLater(() -> { if (visit == mine) statusBar.setText(msg); })` y, como `null == null`, escribe `"Tema aplicado: ..."` (o `"Modo aplicado: ..."`) en la barra de estado de `LoginView`.
  4. Variante acotada a la misma ventana de 110 ms: si Ana cambia de familia (`switchActiveFamily` conserva `visit != null` y navega a `dashboard`) o si otra persona entrase antes de los 110 ms (`showMain()` crea un `visit` nuevo, un `profileView` nuevo y reinicia `activeSettingsTab` a `appearance`), `refreshSettingsView` supera `if (visit == null)` y sustituye el centro por Ajustes (sin mostrar ningún dato de Ana, porque `showMain()` ya sustituyó vistas y cachés).
  5. Nota secundaria preexistente (sin tocar en esta tarea): en Ajustes → Acerca de (`MainWindow.java:1498-1507`), el callback asíncrono de `UpdateNotificationService.checkNow(...)` también invoca `setStatus(message)` (`1502`) sin capturar `mine`, por lo que una comprobación manual de actualizaciones que acabe tras salir puede escribir su aviso público en la barra de estado de `LoginView` o de la persona siguiente.
- **Origen:** introducido parcialmente por esta corrección (al comprobar `visit == null` solo dentro de `refreshSettingsView` en `MainWindow.java:1299-1301` sin detener `themeTransition` en `showLogin()`/`showMain()` ni ligar `fadeOut.setOnFinished` a `mine`). El punto 5 es anterior a esta tarea.
- **Por qué es aplazable:** no expone datos personales ni familiares (solo el nombre global del tema o el estado de actualización), no afecta a sesiones, tokens, servidores ni pérdida de datos, y la ventana de carrera es de 110 ms con animaciones activas.
- **Propuesta mínima (para la tarea 8.0a del menú lateral):** capturar `Object mine = visit;` al inicio de `applyThemeWithTransition` y retornar al principio de `fadeOut.setOnFinished` si `visit != mine`; detener `themeTransition` (restaurando `root.setOpacity(1.0)`) al entrar en `showLogin()` y `showMain()`; y usar un callback ligado a `mine` en `UpdateNotificationService.checkNow`.

### H245 — Baja (Aplazable) — En `FamilyMembersView.refresh()`, si la sesión caduca en otro hilo cuando la petición de miembros ya devolvió 200, la pantalla sigue quedando en «Cargando miembros...»

- **Archivo:** `ui/FamilyMembersView.java:251-254`
- **Escenario concreto:**
  1. Ana abre Miembros o pulsa «Actualizar» con `familyId = "fam-1"`; `statusLabel` muestra `"Cargando miembros..."`.
  2. `loadMyFamilies()` y `loadMembers("fam-1")` responden HTTP 200, pero justo antes de ejecutarse el `Platform.runLater` de la línea `251`, otra petición concurrente (p. ej. chat, selector de familias o actividad) recibe `401`, falla la renovación y `ApiClient.authenticate()` ejecuta `session.clear(who)` (`isLoggedIn() == false`, `familyId == null`).
  3. La guarda de la línea `253` (`if (!familyId.equals(context.getSession().getFamilyId())) return;`) compara `"fam-1"` con `null` y retorna en silencio, dejando la tabla vacía y el texto fijado en `"Cargando miembros..."` (a diferencia de `MainWindow.loadFamilyChoices` en `MainWindow.java:446-451`, que sí contempla ese cruce).
  4. Al pulsar de nuevo «Actualizar» ya se muestra `UserText.SESSION_OVER` gracias a `noFamily()` (`FamilyMembersView.java:242`).
- **Origen:** introducido en el rango de esta tarea al añadir la guarda de la línea `253` (en `6f6462f` se corrigió el bloque `catch` en la línea `273`, no el bloque `try`).
- **Por qué es aplazable:** carrera muy estrecha (200 propio + 401/clear concurrente antes del `Platform.runLater`), sin fuga de datos ni bloqueo de «Actualizar» ni de «Cerrar sesión».
- **Propuesta mínima (para la próxima tarea de escritorio):** antes de retornar en `FamilyMembersView.java:253`, si `!context.getSession().isLoggedIn()`, asignar `statusLabel.setText(UserText.SESSION_OVER)` y retornar.

---

## 3. Evaluación de los ejes solicitados

| Eje | Dictamen |
|---|---|
| **Qué ve la familia al salir** | Correcto. Se deshabilita «Cerrar sesión», se cierran vistas (`closeViews()`), `showLogin()` limpia `visit = null`, vacía `statusBar`, borra cachés de familia y monta `LoginView`. Salidas o borrados de cuenta tardíos no desplazan a otra persona ni siquiera si su sesión caducó (`showLoginFrom`). Avisos tardíos de despensa, chat, perfil y errores de `triggerSync` no llegan a `LoginView` ni a la siguiente cuenta. *(Salvo el caso de 110 ms de tema en H244.)* |
| **Qué ve la familia al entrar** | Correcto. `startEntry()` cierra cualquier resto previo y anula intentos anteriores antes de guardar el servidor. Mientras `visit == null` no responde ningún atajo (`Ctrl+F`, `Ctrl+,`, `F1`), aunque los tokens ya estén instalados antes de terminar `detectAndSaveRole`/`fetchMe`. Si la sesión caduca durante la entrada, `LoginView` sigue visible, reactiva los botones y muestra `UserText.SESSION_OVER`. Al abrir la ventana principal (`showMain()`), se crea un nuevo `visit` y se vacía `statusBar`. |
| **Qué ve la familia al caducar la sesión** | Coherente en todas las pantallas cubiertas: entrada (`LoginView`), selector de familias (respuesta 200 tras caducar, error 401 en el `catch` y selección manual sin sesión), Miembros (carga fallida, repetir, editar, añadir y acciones con `Scope`), chat familiar y privado (1.er y 2.º intento, y también cuando antes había fallado la red, parando el reintento automático sin sesión) y Perfil (nombre, foto personal e imagen del grupo en 1.er y 2.º intento). *(Salvo la esquina muy estrecha de H245.)* |
| **Qué ve la familia al cambiar de servidor** | Correcto. En Ajustes → Servidor, `leaveBeforeChangingTo()` valida antes la dirección y, si cambia, cierra vistas y limpia sesión y cachés aunque la sesión ya estuviera caducada; `showLogin()` se ejecuta antes de `setStatus("Servidor actualizado/restablecido. Inicia sesión de nuevo.")`, de modo que el aviso se lee en `LoginView` y desaparece al entrar. En `LoginView`, `startEntry()` limpia antes de guardar la URL. Ninguna credencial sale hacia otro servidor. |
| **Qué ve la familia al cambiar de familia con algo a medias** | Correcto. `switchActiveFamily()` comprueba `isLoggedIn()`, cierra vistas (`closeViews()`) antes de cambiar la familia y reconstruye la ventana conservando `visit` (para que un borrado de cuenta en vuelo sí lleve a `LoginView`). `loadInitialActivity()` comprueba `scope.equals(context.getSession().scope())` para no marcar novedades en otra familia. Las operaciones de chat y miembros iniciadas antes van a la familia de su `Scope` y sus avisos tardíos no aparecen en la nueva vista. Como declara el encargo, un aviso del perfil que llega tras cambiar de familia no se muestra (compromiso aceptable por `ProfileView.shutdown()`). |
| **¿Queda algún camino por el que se vea, use, escriba o cierre la cuenta, la familia o el servidor de otra persona?** | **No en lo cubierto por esta tarea.** Se ha comprobado el flujo completo `LoginView` ↔ `MainWindow` ↔ `ProfileView` ↔ `FamilyMembersView` ↔ `ChatView` ↔ `ConversationsView` ↔ `PrivateChatView` ↔ `StockView` ↔ `AppSession` ↔ `ApiClient` ↔ repositorios de auth, familia, usuario, chats y recetas: no queda ningún atajo o vista reutilizada que muestre datos de la cuenta anterior, ninguna salida tardía cierra una sesión ajena ni desplaza su ventana, ningún token viaja a otro servidor ni con otra cuenta (renovación, WebSocket, imágenes y fotos de recetas incluidos), y las rutas declaradas con `Scope` respetan cuenta y familia de origen. Quedan fuera de `Scope` únicamente los módulos y lecturas declarados en `HANDOFF.md:22-23` (recetas, compra, notas, menú, despensa, favoritos, sincronización, lecturas de familia e imágenes sin `as(who)`), previstos para el sprint 6.2; aun en ellos, al no cambiar el servidor con sesión abierta y fallar `tokenOf` sin sesión, ningún token de una persona sale hacia el servidor de otra ni cierra una sesión ajena. |
| **¿Dice `HANDOFF.md` lo que hace el código?** | **Sí.** Las descripciones de errores, Miembros, chats, servidor y cuenta (`cuenta → dirección → token`), entrar/salir, `MainWindow.visit`, `AppSession.Scope`, lo que no cubre, cambio de rol, fotos WebP, residuos y cifras de validación sobre `6f6462f` (313 pruebas con 1 omitida, 324 comprobaciones de ventana principal, 68 de vistas, 69 mutaciones y escaneo sin bloqueantes) coinciden con el código y los ficheros de evidencia aportados, con el único matiz menor de H244 sobre avisos no sensibles de tema/actualizaciones. |

---

## 4. Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** nada.
- **Puede ir a una tarea posterior (próxima tarea de escritorio, 8.0a o 6.2):**
  - **H244 (Baja):** ligar `applyThemeWithTransition` (y `UpdateNotificationService.checkNow`) a `visit` y detener `themeTransition` en `showLogin()` / `showMain()`.
  - **H245 (Baja):** en `FamilyMembersView.refresh()` (`253`), mostrar `UserText.SESSION_OVER` si la sesión caducó en otro hilo antes de pintar una respuesta 200.
  - Reservas previas ya emplazadas: **R267 a R270** (tarea del menú lateral 8.0a), extensión de `AppSession.Scope` a los siete repositorios restantes, lecturas de familia e imágenes (sprint 6.2), y los residuos declarados en `HANDOFF.md` (vaciado remoto hasta reabrir, guardado atómico de recetas en escritorio y renovación de token en fotos de recetas).

---

## 5. Validación ejecutada y no ejecutada

### Ejecutada (solo lectura)
- Lectura íntegra dentro de `C:/tmp/w4/.superpowers/revision-55/` de: `encargo-antigravity.md`, `diff-correccion.patch` (484 líneas), `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json`, `recorridos/antes.txt` (62 líneas), `recorridos/despues.txt` (394 líneas), `recorridos/mutaciones.mjs` (100 líneas) y `recorridos/mutaciones.txt` (69 líneas).
- Lectura completa de las fuentes actualizadas en `C:/tmp/w4/.superpowers/revision-55/fuentes/`: `MainWindow.java`, `FamilyMembersView.java`, `ProfileView.java`, `ChatView.java`, `PrivateChatView.java`, `ConversationsView.java`, `LoginView.java`, `StockView.java`, `GlobalSearchView.java`, `HelpDialog.java`, `RecipeDetailView.java` (líneas 1–800), `ChatLog.java`, `UserText.java`, `AppSession.java`, `ApiClient.java`, `ApiException.java`, `AppContext.java`, `ServerConfig.java`, `ChatSocket.java`, `AuthRepository.java`, `FamilyRepository.java`, `UserRepository.java`, `ChatRepository.java`, `PrivateChatRepository.java`, `RecipeRepository.java`, `SyncRepository.java`, `HANDOFF.md` y `roadmap.md`.
- Lectura completa de las pruebas en `fuentes/`: `ChatLogTest.java`, `AppSessionTest.java`, `AuthRepositoryTest.java`, `ApiClientHttpTest.java`, `FamilyRepositoryHttpTest.java`, `UserRepositoryHttpTest.java`, `ChatRepositoryHttpTest.java`, `PrivateChatRepositoryHttpTest.java`, `ServerConfigTest.java`, `UserTextTest.java`, `StylesTest.java`, `FavoriteRepositoryHttpTest.java`, `NoteRepositoryHttpTest.java` y `StockRepositoryHttpTest.java`.
- Comprobación de `evidencia.json`: `commit` `6f6462f5258a2fd31ca7d0384c2c2c3ae88ba256`, `base_commit` `d50196c98be84b53c01c9659f37d1678677b2f44`, `supersedes` `["fix-2026-12-24-escritorio-chats-y-familia"]`, 34 `owned_paths`, perfil `desktop` (`mvn -B -f desktop/pom.xml test`, `exit_code: 0`, 33.046 ms).
- Recuento aritmético independiente de las 45 clases de `tests.txt`: **313 pruebas, 1 omitida (`TokenVaultTest`), 0 fallos, 0 errores** (+1 prueba respecto a la ronda 3 anterior: `ChatLogTest.elMismoMotivoSeCuentaUnaVezYOtroDistintoTambien`).
- Recuento independiente de `recorridos/despues.txt` (**324** comprobaciones `BIEN` de ventana principal + **68** `BIEN` bajo `Vistas:`, con nota en cabecera de que bajo carga alta 8 fallaron por esperas fijas del guion y pasaron al repetir sin carga) y de `recorridos/mutaciones.txt` (**69** de **69** mutaciones de `mutaciones.mjs` con estado `cazado`).
- Lectura de `scan.txt`: Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 hallazgos no verificados en URLs `example.test`, 0 bloqueantes.
- *(Nota de transparencia de sesión: antes de abrir `encargo-antigravity.md`, en el primer turno se leyeron en solo lectura `docs/operations/modelos-multiagente.md`, `.agents/review-ledger.yaml`, `docs/operations/piloto-gobernanza.md` y `HANDOFF.md` siguiendo `AGENTS.md` §1; una vez leída la restricción del encargo, todas las lecturas restantes se limitaron exclusivamente a `C:/tmp/w4/.superpowers/revision-55/`.)*

### No ejecutada
- No se han ejecutado comandos, compilación Maven, pruebas unitarias ni validadores de gobernanza (`--authorship`, `--gate`) por restricción de solo lectura sin ejecución.
- No se ha recalculado independientemente el SHA-256 de `evidencia.json` ni contrastado Git en vivo.
- No se han ejecutado ni verificado los guiones externos de JavaFX (`cuenta.sh`/`cuenta2.sh`) ni las 300.000 secuencias del servidor modelo; su resultado se conoce por los ficheros de salida aportados (`recorridos/antes.txt`, `despues.txt`, `mutaciones.txt`).
- No se ha probado con el servidor real ni en el instalador.
- No se ha ejecutado `owasp-compliance-checker` (herramienta no disponible en esta sesión; no se emite PASS de cumplimiento OWASP), aplicándose análisis estático manual sobre gestión de sesión, aislamiento de credenciales/servidor y manejo de errores.
- No se han modificado archivos, creado commits ni lanzado subagentes.

---

**Revisiones pendientes:** ronda 1 de Codex sobre `6f6462f5258a2fd31ca7d0384c2c2c3ae88ba256` (por parte de Google Antigravity, ninguna).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
