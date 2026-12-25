Commit: e0833cc73078b56cc383700e706d3cec5b0f60bc
Evidencia-SHA256: d948914e1322f87c45dc4500b5b4e65a570accdadb4f191b280ddd225abd4a44
Veredicto: APROBADA

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

**Ronda 1 de 3.** Tarea `fix-2026-12-25-escritorio-salida-limpia` (sucesora de `fix-2026-12-25-escritorio-entrada-y-avisos` y `fix-2026-12-24-escritorio-chats-y-familia`; rango completo `d50196c98be84b53c01c9659f37d1678677b2f44..e0833cc73078b56cc383700e706d3cec5b0f60bc`, cambios desde `6bc5fb9` en `diff-correccion.patch`). Revisión en solo lectura de diseño y riesgo.

**No hay impedimentos para aprobar.** Los hallazgos **H247 a H249** y **R290 a R292** (así como **R293** en los recorridos externos) quedan cerrados y las correcciones de `e0833cc` no introducen regresiones ni rutas cruzadas entre cuentas, familias o servidores. Solo cambia el escritorio: fusionarlo no despliega servidor ni publica versión.

---

## 1. Dictamen sobre H247 a H249 y R290 a R292

Rutas de producción relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/` salvo indicación expresa.

| Hallazgo | Estado | Comprobación en `e0833cc` |
|---|---|---|
| **H247** (`RecipeDetailView.openCopyToFamilyDialog` abría un diálogo con título de receta y familias de quien salió sobre «Cerrando sesión…», `LoginView` o la sesión siguiente) | **Cerrado** | `stillShows(recipe)` (`ui/RecipeDetailView.java:913-915`) exige `getScene() != null && currentRecipe != null && recipe.id().equals(currentRecipe.id())`, compartido con `openEditForm()` (`929`). `openCopyToFamilyDialog()` (`1036-1059`) captura `recipe = currentRecipe` y calcula `sourceFamilyId = familyId(recipe)` antes del hilo virtual. `showCopyToFamilyDialog()` (`1061-1091`) rehabilita `copyFamilyItem` (no queda bloqueado si se pasó a otra receta), comprueba `if (!stillShows(recipe)) return;`, fija `dialog.setHeaderText(recipe.title())` y `dialog.initOwner(getScene().getWindow())`, y pasa el mismo `recipe` a `copyRecipeToFamily(recipe, target)`. Como salir (`doLogout`), borrar cuenta (`showLogin`), cambiar servidor (`showLogin`) y cambiar de familia (`switchActiveFamily`: `root.setCenter(null); showMain();`) retiran la vista en el acto sin fundido y crean una nueva `RecipeDetailView`, `getScene()` pasa a `null` de inmediato y no vuelve a ser distinto de `null`. Contrastado en `recorridos/antes.txt` (5 `MAL` reproducidos), `Cuenta6` / `recorridos/despues.txt` (24 `BIEN` para `copiar` y `editar` en los 6 escenarios) y mutaciones `y4..y7` (`cazado`). |
| **R291 y H249** (una respuesta HTTP 200 vacía o no JSON en `/logout` o `/auth/refresh` dejaba la ventana fija en «Cerrando sesión…») | **Cerrado** | `AuthRepository.logout(who)` (`data/repository/AuthRepository.java:79-87`) amplía el `catch` a `RuntimeException` (cubre `ApiException`, `JsonSyntaxException` y el `NullPointerException` de un cuerpo vacío en `/auth/refresh`) y limpia siempre la sesión de `who` en `finally`. Además, `MainWindow.doLogout()` (`ui/MainWindow.java:941-949`) envuelve `logout(scope)` en `try { ... } finally { Platform.runLater(() -> { if (root.getCenter() == leaving) showLogin(); }); }`, de modo que incluso un fallo imprevisto fuera de `ApiClient` devuelve a la entrada sin desalojar nunca una estancia posterior. Contrastado en `AuthRepositoryTest.salirLimpiaSesionAunqueNoSeEntiendaLaRespuesta` (`169-177`), mutación `y1` (`cazado`) y `Cuenta5` (`antes.txt` 3 `MAL` → `despues.txt` 7 `BIEN`). |
| **R290 y H248** (`UpdateNotificationService.java` modificado en `6bc5fb9` pero ausente de `owned_paths`, `evidencia.json` y los parches) | **Cerrado en evidencia y parches** *(ledger pendiente de comprobación externa)* | `evidencia.json` (`6-42`) incluye las **35** rutas, entre ellas `ui/UpdateNotificationService.java` (`25`), y declara `supersedes` con las dos tareas anteriores (`43-46`). `diff-tarea.patch` (6574 líneas) contiene exactamente los **35** archivos, incluido `UpdateNotificationService.java` (`4322-4372`, firma de `checkNow` con `BooleanSupplier wanted` y `answer()`). `diff-correccion.patch` (222 líneas, `6bc5fb9..e0833cc`) recoge los 4 archivos modificados desde `6bc5fb9` (`UpdateNotificationService.java` no volvió a cambiar tras `6bc5fb9`, por lo que su cambio figura en `diff-tarea.patch`, no en `diff-correccion.patch`). *(Nota: en esta sesión restringida a `.superpowers/revision-58/` no se ha leído el tramo final de `.agents/review-ledger.yaml` ni ejecutado `validate-review-ledger.mjs --authorship` / `--gate`; esa comprobación queda en Codex y la CI.)* |
| **R292** (una lista de familias aplazada o tardía —o un fallo antiguo— podía imponerse a otra pedida después) | **Cerrado** | `MainWindow` añade `familiesAsked` y `familiesShown` (`ui/MainWindow.java:87-88`), actualizados exclusivamente en el hilo de JavaFX (`buildFamilySelector` y `reloadFamilyChoices`). Cada consulta toma `int asked = ++familiesAsked` (`438`). `showFamilyChoices()` (`461-492`) descarta toda lista con `asked < familiesShown`, actualiza `familiesShown = asked` antes de `afterDialog(...)` y permite que la última lista aplazada siga aplicándose al cerrarse el diálogo (`asked == familiesShown`, conservando R287); si dos listas distintas se aplazan mientras hay diálogo abierto, solo la de mayor `asked` se ejecuta al cerrarlo. El `catch` (`449-456`) aplica el mismo filtro `asked < familiesShown`, evitando que un fallo antiguo inutilice un selector ya poblado con una respuesta posterior. Contrastado en `Cuenta5` (`antes.txt` 3 `MAL` → `despues.txt` 3 `BIEN`) y mutaciones `y2..y3` (`cazado`). |
| **R293** (programas de recorridos que salían con código 0 tras fallar o lanzar excepción) | **Cerrado en el arnés externo** | `recorridos/Vida.java:23-24` acumula `bad` en `check()` y `end(Throwable)` imprime `MAL` y termina con `System.exit(bad == 0 ? 0 : 1)`. Verificado que `Vida`, `Cuenta`, `Cuenta2`, `Cuenta3`, `Cuenta4`, `Cuenta5` y `Cuenta6` cierran todos con `catch (Throwable t) { end(t); }` y `end(null)`. |

---

## 2. Hallazgos nuevos (desde H250)

**Ninguno.** No se han encontrado regresiones ni defectos nuevos introducidos por `e0833cc`, ni fugas de sesión, familia o servidor dentro del alcance de la tarea.

### Distinción entre este cambio y residuos anteriores ya emplazados

- **Introducido por este cambio (`d50196c..e0833cc`):** ningún hallazgo abierto.
- **Residuos anteriores al cambio (declarados y aplazables a tareas posteriores):**
  - **Para el sprint 6.2:** extensión de `AppSession.Scope` a los siete repositorios restantes (recetas —incluida `copyToFamily` ya aceptada en el diálogo—, compra, notas, menú, despensa, favoritos y sincronización), a las lecturas de familia y a las imágenes; revocación de sesión al salir en los demás frentes; que el guardado de recetas sea atómico y que las fotos de recetas renueven el token si caduca en vuelo.
  - **Para la tarea del menú lateral (`8.0a`):** **R267, R268, R269, R270 y R289** (incluyendo el contador de mensajes privados compartido entre familias de la misma persona en `/topic/users/{userId}/inbox`).
  - **Sin riesgo familiar (documentados):** `PasswordResetDialog` puede mostrar el aviso inocuo «Contraseña cambiada» tras cerrarse su diálogo desde la pantalla de entrada (sin datos familiares); vaciar un chat desde otro dispositivo no vacía la vista ya abierta hasta reabrirla; el modo cocina sigue abierto al cambiar de familia de la misma persona (sí se cierra al salir); el aviso automático de versión nueva se cierra al salir y vuelve a mostrarse al abrir la aplicación; sin red, «Cerrando sesión…» espera lo que tarde en fallar la petición; un aviso del perfil que llega tras cambiar de familia no se muestra; y en un cambio de pestaña *dentro de la misma cuenta y familia* con animaciones activas (`navigateTo` con fundido de 180 ms), una petición de editar/copiar receta lanzada justo antes puede abrir su diálogo durante esos 180 ms sobre la misma persona y familia (sin exposición ajena).

---

## 3. Evaluación de los ejes solicitados

| Eje | Dictamen |
|---|---|
| **Qué ve la familia desde que pulsa «Cerrar sesión» hasta la entrada** | Al instante desaparecen el contenido y el menú lateral, se anula `visit` (desactivando atajos y callbacks tardíos), se limpia la barra de estado, se cierran chats, diálogos modales, modo cocina (deteniendo su temporizador) y avisos flotantes sin aceptar cambios pendientes, y se muestra «Cerrando sesión…» (`MainWindow.doLogout`, `929-951`). Conteste lo que conteste el servidor (204, error HTTP, sin red o respuesta 200 vacía/ilegible en `/logout` o `/auth/refresh`), se limpia la sesión de `scope` y se llega a `LoginView`, sin que ninguna respuesta tardía rehaga la ventana ni abra otro diálogo. |
| **Al borrar la cuenta** | Al confirmar el servidor (`ProfileView.confirmDeleteAccount`, `649-650`), `AuthRepository.deleteAccount(scope, password)` usa `api.as(scope)` y limpia solo `scope`; `MainWindow.showLoginFrom(mine)` (`156-160`) solo llama a `showLogin()` si `visit == mine`, cerrando diálogos, modo cocina y avisos sin afectar a otra persona que hubiera entrado entretanto. |
| **Al cambiar de servidor** | `MainWindow.leaveBeforeChangingTo(after)` (`1418-1425`) valida la dirección antes de tocar nada, cierra vistas y limpia la sesión **antes** de persistir la nueva URL, y `showLogin()` cierra diálogos, modo cocina y avisos (incluido el de actualizaciones manuales, filtrado por `visit == mine`), muestra `LoginView` con la nueva dirección y deja el aviso correspondiente en la barra de estado. En `LoginView.doSubmit()` (`249-256`), `startEntry()` cierra la sesión previa y anula intentos anteriores antes de guardar la URL. |
| **Al cambiar de familia** | `switchActiveFamily()` (`517-529`) valida la sesión y cambia la familia de forma atómica en `AppSession.switchFamily(scope, ...)`, limpia cachés y presencia (`ChatRepository.resetPrivateChatState`, `79-84`), retira el centro de inmediato sin fundido (`root.setCenter(null)`) y reconstruye la ventana con vistas nuevas ligadas al nuevo `scope`. En un cambio automático por expulsión de la familia activa, `showFamilyChoices()` (`461-492`) espera a que se cierre cualquier diálogo modal abierto y reutiliza la lista recibida sin volver a consultar la red (R287), descartando listas o fallos de consultas anteriores si entretanto llegó otra más nueva (R292). |
| **Al copiar o editar una receta mientras pasa algo de eso** | Tanto `openEditForm()` (`RecipeDetailView.java:919-945`) como `openCopyToFamilyDialog()` / `showCopyToFamilyDialog()` (`1036-1091`) fijan el `RecipeDto` al pulsar y pasan por `stillShows(recipe)` antes de abrir el diálogo. Si entretanto se pulsa «Cerrar sesión», se acaba de borrar la cuenta, se cambia de servidor, se cambia de familia o se abre otra receta (o se borra la actual), no se abre ningún diálogo ni salta excepción. Si el diálogo ya estaba abierto cuando se sale, borra cuenta o cambia servidor, `closeOtherWindows()` lo cierra sin aceptar el formulario ni lanzar la copia. |
| **¿Queda algún camino por el que se vea, use, escriba o cierre la cuenta, la familia o el servidor de otra persona?** | **No dentro del alcance de esta tarea.** Todas las rutas cubiertas (`ApiClient`, `AppSession`, `AppContext`, `AuthRepository`, `ChatRepository`, `PrivateChatRepository`, `UserRepository`, `FamilyRepository` escrituras/rol, `MainWindow`, `LoginView`, `ChatView`, `ConversationsView`, `PrivateChatView`, `FamilyMembersView`, `ProfileView`, `RecipeDetailView`, `UpdateNotificationService`) están protegidas por orden cuenta→URL→token, `AppSession.Scope`, `AppSession.Entry`, `MainWindow.visit`, `stillShows` y cierre inmediato de vistas y ventanas. Quedan fuera de `Scope` únicamente los módulos ya declarados en `HANDOFF.md:25-26` (emplazados en el sprint 6.2). |
| **¿Dice `HANDOFF.md` lo que hace el código?** | **Sí.** Todas las afirmaciones técnicas sobre comportamiento, exclusiones (`25-26`), residuos (`50-51`) y cifras de validación sobre `e0833cc` (`43`: 317 pruebas / 1 omitida, 444 comprobaciones de ventana principal, 68 de vistas, 300 000 secuencias del modelo, 100 de 100 mutaciones y escaneo sin bloqueantes) coinciden con el código y las salidas aportadas. *(Único matiz editorial menor, sin impacto técnico: los resúmenes históricos de las rondas 1 y 2 en `HANDOFF.md:63,70` aún dicen «de esta tarea» al referirse a la antecesora `fix-2026-12-25-escritorio-entrada-y-avisos`, que sí aparece nombrada en la línea 75.)* |

---

## 4. Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** nada.
- **A tareas posteriores (ya emplazadas):**
  - **Sprint 6.2:** `AppSession.Scope` en los siete repositorios restantes (incluyendo `RecipeRepository.copyToFamily`), lecturas de familia e imágenes; guardado atómico de recetas y renovación de token en fotos de recetas.
  - **Sprint `8.0a` (menú lateral):** **R267 a R270** y **R289**.
  - **Opcional / menor:** evitar que `PasswordResetDialog` muestre «Contraseña cambiada» tras cerrar el diálogo; corregir el texto «de esta tarea» en el historial antiguo de `HANDOFF.md:63,70` en el próximo relevo.

---

## 5. Validación ejecutada y no ejecutada

### Ejecutada (solo lectura)
- Lectura íntegra dentro de `C:/tmp/w4/.superpowers/revision-58/` de: `encargo-antigravity.md`, `diff-correccion.patch` (222 líneas, 4 archivos), `diff-tarea.patch` (6574 líneas, 35 archivos), `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json`, `recorridos/antes.txt` (34 líneas), `recorridos/despues.txt` (444 líneas), `recorridos/vistas.txt` (68 líneas), `recorridos/modelo.txt`, `recorridos/mutaciones.mjs` (131 líneas), `recorridos/mutaciones.txt` (100 líneas) y los siete programas de recorridos (`Vida.java`, `Cuenta.java` a `Cuenta6.java`).
- Lectura completa en `C:/tmp/w4/.superpowers/revision-58/fuentes/` de: `MainWindow.java`, `RecipeDetailView.java`, `AuthRepository.java`, `AuthRepositoryTest.java`, `UpdateNotificationService.java`, `ApiClient.java`, `AppSession.java`, `AppContext.java`, `ServerConfig.java`, `ApiException.java`, `RecipeRepository.java`, `FamilyRepository.java`, `ChatRepository.java`, `PrivateChatRepository.java`, `UserRepository.java`, `SyncRepository.java`, `ChatSocket.java`, `ProfileView.java`, `FamilyMembersView.java`, `LoginView.java`, `ChatView.java`, `ConversationsView.java`, `PrivateChatView.java`, `RecipeFormDialog.java`, `CookingView.java`, `ExpiryNotificationService.java`, `StockView.java`, `GlobalSearchView.java`, `HelpDialog.java`, `OnboardingDialog.java`, `DialogStyler.java`, `UserText.java`, `StylesTest.java`, `HANDOFF.md` y `roadmap.md`.
- Contrastado `evidencia.json`: `commit` `e0833cc73078b56cc383700e706d3cec5b0f60bc`, `base_commit` `d50196c98be84b53c01c9659f37d1678677b2f44`, `supersedes` con las dos tareas previas, perfil `desktop` (`mvn -B -f desktop/pom.xml test`, `exit_code: 0`, 11 150 ms) y **35** `owned_paths` en correspondencia exacta 1 a 1 con los 35 archivos de `diff-tarea.patch` (incluido `UpdateNotificationService.java`).
- Recuento aritmético independiente de las 45 clases de `tests.txt`: **317 pruebas, 1 omitida (`TokenVaultTest`), 0 fallos, 0 errores**.
- Contrastados `recorridos/antes.txt` (11 `MAL` reproducidos de R291, R292 y H247 antes de `e0833cc`), `recorridos/despues.txt` (**444** `BIEN`, 0 `MAL`), `recorridos/vistas.txt` (**68** `BIEN`, 0 `MAL`), `recorridos/modelo.txt` (**300 000** secuencias, `mal 0`), `recorridos/mutaciones.mjs` y `recorridos/mutaciones.txt` (**100** definiciones y **100** `cazado`, 0 `ESCAPA`, 0 `NO COMPILA`) y `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI `example.test` no verificadas; 0 bloqueantes).
- *(Nota de transparencia de sesión: en el primer turno, antes de abrir `encargo-antigravity.md`, se leyeron en solo lectura `docs/operations/modelos-multiagente.md`, `.agents/review-ledger.yaml` líneas 1-800, `HANDOFF.md`, `docs/operations/piloto-gobernanza.md`, `docs/operations/LECCIONES_OPERATIVAS.md`, `docs/operations/CONTEXTO_PERMANENTE_AGENTES.md` y `CONTINUAR.md` líneas 1-800 según `AGENTS.md` §1 y §6; a partir de la lectura del encargo, todas las lecturas se limitaron estrictamente a `C:/tmp/w4/.superpowers/revision-58/`.)*

### No ejecutada o no verificable en el paquete entregado
- No se han ejecutado comandos, compilación Maven, pruebas unitarias, recorridos JavaFX ni mutaciones (restricción de solo lectura sin ejecución); los resultados dinámicos se conocen por los archivos de salida aportados.
- No se han ejecutado `validate-review-ledger.mjs --authorship` ni `--gate`, no se ha recalculado independientemente el SHA-256 de `evidencia.json` ni se ha leído el tramo final de `.agents/review-ledger.yaml` (líneas 801-1177) correspondiente a estas tareas.
- No se ha probado con el servidor real ni en el instalador.
- No se ha ejecutado `owasp-compliance-checker` (herramienta no disponible en esta sesión; no se emite PASS de cumplimiento OWASP), aplicándose análisis estático manual de sesión, aislamiento familiar, concurrencia y ventanas modales.
- No se han modificado archivos, creado commits ni lanzado subagentes.

---

**Revisiones pendientes:** ronda 1 de Codex sobre `e0833cc73078b56cc383700e706d3cec5b0f60bc` (incluida la comprobación de `--authorship` / `--gate` en el ledger). Con ambas favorables y la CI en verde, la tarea queda lista para integración en `main` conforme a la autorización vigente del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
