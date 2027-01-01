Commit: 456298cafe15f276eb1461197eb44c2e64450885
Evidencia-SHA256: 9d5d72f9a17e44ef29033104196889dec38c5444af7acc58912323b24934be48
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

Modelo efectivo declarado: Gemini Neon, esfuerzo `xhigh` (coincide con el recomendado `gemini-4-neon xhigh`; tabla de `docs/operations/modelos-multiagente.md` revisada el 2026-12-20, vigente). Revisión en solo lectura sobre el rango `1a029d18..456298ca` dentro de `C:/tmp/w61a/.superpowers/revision-71/`.

---

## Dictamen de diseño y riesgo

El núcleo del arreglo —frenar el bucle cada 2 s mediante retroceso exponencial (`2, 4, 8, 16, 30 s`) con umbral de estabilidad de 30 s, y reconsultar las familias ante `1008` o `ERROR` sin mezclar conexiones cerradas, otras familias ni otras sesiones— está bien resuelto y no introduce fugas entre familias ni pérdida de datos ya sincronizados.

Sin embargo, el flujo de **quedarse sin familia y volver** presenta huecos graves de diseño y paridad en ambas aplicaciones, y `CONTINUAR.md` contiene cifras y fechas desfasadas respecto a la evidencia.

### Respuesta a las preguntas del ámbito

1. **Qué ve y entiende la persona expulsada:**
   - **Con otra familia disponible:** Android cierra los chats y muestra un aviso claro (*«Ya no estás en la familia que veías. Ahora ves \<nombre\>»*). El escritorio espera a que se cierre cualquier diálogo modal, salta a Recetas de la otra familia y solo pone *«Familia activa: \<nombre\>»* en la barra inferior, sin explicar que salió de la anterior (**H330**).
   - **Sin ninguna familia:** Android avisa *«Ya no estás en ninguna familia»* solo si estaba fuera del chat y `_familyInfo` ya se había cargado; si estaba **dentro del chat**, la pantalla no se cierra, los mensajes desaparecen dejando el texto de chat vacío y *«Sin conexión en tiempo real»*, enviar no hace nada y el aviso queda oculto hasta cerrar a mano (**H326**); si la expulsión ocurrió con la app cerrada o sin red, el aviso nunca sale (**H331**); y si vuelve a abrir Chat o Privados, **se reabre el WebSocket y el polling contra la familia expulsada** (**H326**). El escritorio no muestra ningún aviso: solo cambia el rótulo superior izquierdo a *«Sin familia»*, deja el chat en blanco con el mensaje confuso *«Sin conexión en tiempo real · 0 mensajes»*, mantiene activos exportar/vaciar y conserva indicadores `unseen` viejos (**H330**).
2. **Quien se queda sin familia y vuelve — ¿se puede quedar sin salida?:**
   - **Sí, en ambas aplicaciones** (**H327**). En Android, «Actualizar» (`refresh()`) no llama a `loadFamilyInfo()`, así que ni reabre el socket al volver a la misma familia ni cambia a una familia nueva. En el escritorio, «Sincronizar» (`sync()`) hace `pull()` contra el `familyId` antiguo: si la persona entra en una familia distinta, recibe `403`, muestra error y nunca llama a `loadFamily()` (solo existe el efecto colateral oculto de entrar y salir de «Miembros»). Además, al volver a la **misma** familia en el escritorio, no se actualiza `familyRole`, ni se sincroniza ni se avisa en la barra de estado (**H329**).
3. **Pérdida de trabajo a medias:**
   - El escritorio protege diálogos modales con `afterDialog` al cambiar de familia o al volver a la misma; al quedarse sin ninguna no rehace la ventana (solo limpia el borrador de `ChatView.input`, que ya no se podría enviar). Android cambia al instante al tener otra familia, cerrando al vuelo Chat, Menú y Compra (sin pérdida de datos válidos del servidor, solo texto aún no enviado en una familia de la que ya ha salido: **H332**).
4. **Paridad Android / escritorio:**
   - Coinciden donde deben en la espera (`2, 4, 8, 16, 30 s`), el umbral de 30 s, el disparo ante `1008`/`ERROR`, la ausencia de consultas en caídas normales y el aislamiento frente a sockets cerrados o de otra sesión/familia. Divergen indebidamente en los avisos de expulsión (**H330**), el bloqueo de reapertura de chat sin familia (**H326**), la recuperación al pulsar Actualizar/Sincronizar (**H327**) y el refresco de rol/estado al volver a la misma familia (**H329**).
5. **¿Es razonable esperar hasta 30 s tras una caída normal?:**
   - **Sí, es razonable y proporcionado.** Tras cualquier conexión estable (≥ 30 s), el primer reintento ante un corte normal sigue siendo a los **2 segundos**. Solo se llega a 30 s en cortes largos (igual que antes de 6.1) o en conexiones inestables que caen en menos de 30 s, donde espaciar reintentos protege al servidor doméstico en Hetzner. Como efecto colateral favorable, si un corte largo supera la vigencia del JWT de acceso, el `ERROR` de `CONNECT` dispara la lectura de familias por REST, refrescando el token para el siguiente intento.
6. **Coherencia de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md`:**
   - **`CONTINUAR.md`:** no refleja la evidencia actual (fechas `2026-12-24`, `600`/`317` pruebas, `13`/`16` mutaciones y «TruffleHog sin hallazgos» falso: **H328**).
   - **`HANDOFF.md`:** fiel en alcance, espera y cifras de validación (`834`/`358`, `17+17`, escaneo sin bloqueantes), pero varias afirmaciones de comportamiento quedan desmentidas por los huecos detectados (**H326**, **H327**, **H330**, **H333**). Además, `Arnes61.java` contiene 11 comprobaciones (10 de expulsión/vuelta y 1 de cuenta de conexión) y la salida completa de los recorridos del arnés general (650 comprobaciones) no está en el paquete de revisión.
   - **`docs/roadmap.md`:** la línea 28 resume bien el 6.1 (matiz menor: también reacciona a `ERROR`, no solo a `1008`). La línea 77 mantiene `H205.1` para el 6.2, pero el 6.1 hace ese fallo mucho más visible al vaciar el chat abierto y ocultar el aviso nuevo (**H326**).

### Qué impide aprobar y qué puede ir a una tarea posterior

- **Impiden aprobar (resolver en esta tarea 6.1):** **H326** (Alta), **H327** (Alta), **H328** (Alta), **H329** (Media), **H330** (Media, al menos los avisos claros en `MainWindow` y el texto de `ChatView` cerrado sin familia) y **H331** (Media).
- **Pueden ir a una tarea posterior (6.2):** **H332** (Baja), **H333** (Baja) y, dentro de **H330**, la limpieza de `unseen` y el bloqueo de exportar/borrar en `ChatView` cerrado si se prefiere acotar el cambio.

---

## Hallazgos

### H326 — Alta (impide aprobar)
- **Origen:** Agravado e introducido parcialmente por este cambio (`H205.1` existía en 2.3c solo como pantalla sin cerrar; 6.1 añade `leaveFamily()`, el aviso nuevo en tiempo real y el estado `withoutFamily` manteniendo `sessionStore.familyId`).
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:524-530`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1715-1730`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1921-1934`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:429-432`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:469-475`
- **Escenario concreto:**
  1. Ana está en su única familia (`fam-a`) con `ChatScreen` abierto. La expulsan: `chatBadgeSocket` recibe `1008`, `refreshFamiliesFromServer()` recibe lista vacía, llama a `leaveFamily()` (vacía mensajes, cierra el socket y pone `familyChat = null`), fija `_familyNotice = "Ya no estás en ninguna familia"` y deja `sessionStore.familyId` en `fam-a`. Como `activeFamilyId` no cambia, `chatOpen` (`RecetasApp.kt:430`) sigue en `true`: la pantalla de chat no se cierra, muestra de repente el estado vacío (*«Este es el chat de tu familia…»*) y *«Sin conexión en tiempo real»*, enviar no responde nada y `RecetasApp.kt:472` (`if (chatOpen || conversationsOpen) return@LaunchedEffect`) impide mostrar *«Ya no estás en ninguna familia»* hasta que cierre el chat manualmente.
  2. Después de ver el aviso y estar sin familia (`withoutFamily == account`), Ana pulsa «Chat familiar» o entra en una conversación privada (`RecetasApp.kt:754-758`). Como `sessionStore.familyId` sigue siendo `fam-a` y ni `openChat()` ni `openPrivateChat()` comprueban `withoutFamily == account()`, se vuelve a abrir un `ChatSocket` contra `fam-a` —sin `onRejected`— que entra en reintentos continuos (`2..30 s`) recibiendo `ERROR` y, en el chat familiar, arranca `startChatPolling` cada 15 s contra una familia de la que ya fue expulsada.
- **Propuesta mínima:** Exponer un estado observable en `RecetasViewModel` que refleje si la cuenta actual está sin familia (p. ej. `StateFlow<Boolean>` ligado a `withoutFamily`), impedir que `openChat()` y `openPrivateChat()` abran sockets o polling cuando `withoutFamily == account()`, y en `RecetasApp.kt` cerrar `chatOpen` y `conversationsOpen` también cuando pase a sin familia para que el chat se cierre y se muestre *«Ya no estás en ninguna familia»*.

### H327 — Alta (impide aprobar)
- **Origen:** Introducido por este cambio (el flujo de quedarse sin familia y volver sin reiniciar).
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:789-815`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:598`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:402-415`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:634-669`
- **Escenario concreto:**
  1. **Android:** Ana se queda sin familia (`chatBadgeSocket` cerrado). Más tarde la vuelven a añadir a `fam-a` o la invitan a `fam-b`. Pulsa «Actualizar» en la barra superior (`RecetasApp.kt:598`) o tira para actualizar: se ejecuta `viewModel.refresh()`, que **no llama a `loadFamilyInfo()`**. Si volvió a `fam-a`, descarga recetas/despensa pero `withoutFamily` no se limpia y `chatBadgeSocket` sigue cerrado indefinidamente; si la añadieron a `fam-b`, `refresh()` falla en silencio contra `fam-a` y nunca entra en `fam-b`. *(Nota: `ProfileScreen.kt` no está entre las fuentes facilitadas, por lo que no se afirma nada sobre lo que haga al abrir Perfil; en cualquier caso, el botón principal «Actualizar» no recupera la familia.)*
  2. **Escritorio:** Ana se queda sin familia (`chatView` cerrado, botón del menú *«Sin familia»* deshabilitado en `SideMenu.java:168`, `session.familyId` sigue en `f-1`). Más tarde la añaden a una familia distinta `f-2` y pulsa «Sincronizar» (`MainWindow.java:634-669`): `syncRepository.pull()` consulta `f-1`, falla con `403`, muestra la alerta *«Error de sincronización»* y **no llama a `loadFamily()`** (solo lo hace en la rama `problem == null`, línea 661). Sin reiniciar ni cerrar sesión, la única salida es el efecto colateral oculto de entrar en «Miembros» y salir (`MainWindow.java:487`). Incluso al volver a `f-1`, `Arnes61.java:43` invocó `loadFamily()` por reflexión, no mediante una acción real del usuario.
- **Propuesta mínima:** En Android, llamar a `refreshFamiliesFromServer()` dentro de `refresh()` (al menos cuando `withoutFamily == account()` o al inicio del refresco). En el escritorio, dentro de `MainWindow.sync()`, consultar `loadFamily()` también cuando `withoutFamily` sea `true` (antes del `pull()`, o al fallar este), y añadir prueba de recuperación vía `refresh()` / `sync()` sin reflexión.

### H328 — Alta (impide aprobar)
- **Origen:** Introducido por este cambio.
- **Ubicación:** `CONTINUAR.md:7649-7659`
- **Escenario concreto:** Las dos secciones añadidas a `CONTINUAR.md` no coinciden con la evidencia real de la tarea (`tests.txt`, `scan.txt`, `mutaciones/resultados.txt`, `HANDOFF.md`):
  - Llevan fecha `2026-12-24` (detrás de entradas del `2026-12-31`), cuando el commit y la validación son del `2027-01-01`.
  - Android (`CONTINUAR.md:7653`) declara `600 pruebas, 0 fallos; 13 de 13 errores a propósito detectados` en lugar de `834 pruebas, 0 fallos` y `17 de 17`.
  - Escritorio (`CONTINUAR.md:7659`) declara `317 pruebas, 0 fallos, 1 omitida` y `16 de 16 errores a propósito detectados` en lugar de `358 pruebas, 1 omitida` y `17 de 17`.
  - Ambas líneas afirman `Semgrep y TruffleHog sin hallazgos`, pero `scan.txt` registra `3 hallazgos` no verificados en TruffleHog (URIs de ejemplo en pruebas/docs; sin bloqueantes).
  - La sección de Android (`CONTINUAR.md:7652`) omite el comportamiento al volver a la misma familia (sí presente en el código).
- **Propuesta mínima:** Corregir la fecha a `2027-01-01`, actualizar las cifras exactas de pruebas y mutaciones (`834`/`17` y `358`/`17`), cambiar a *«sin hallazgos bloqueantes»* (como `HANDOFF.md:19`) y alinear la descripción del comportamiento con el código final tras corregir H326–H331.

### H329 — Media (impide aprobar)
- **Origen:** Introducido por este cambio.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:410-415`
- **Escenario concreto:** Ana es `ADMIN` en «Los García», la expulsan (`withoutFamily = true`, `session.familyRole` queda en `ADMIN`) y más tarde la vuelven a añadir a «Los García» como `MEMBER` (o era `MEMBER` y vuelve como `ADMIN`). Al detectarlo `showFamilies()` (`same && withoutFamily`), la rama `if (same)` solo ejecuta `showMain()`:
  - No actualiza `session.familyRole` con `parseFamilyRole(active.role())` (y `refreshPersistedRole()` solo corre al arrancar en `MainWindow.java:157`), por lo que conserva permisos obsoletos hasta reiniciar. En Android (`RecetasViewModel.kt:517, 550`), `enterFamily(active)` sí actualiza el rol.
  - No lanza `triggerInitialSync()` (si la detección vino al salir de Miembros, no sincroniza lo ocurrido durante su ausencia) ni muestra `setStatus("Familia activa: " + active.name())` (Android sí lo emite).
- **Propuesta mínima:** En `MainWindow.java:410-411`, actualizar el rol en `AppSession` con `active.role()` antes de `showMain()`, limpiar el centro (`pages.setCenter(null)`), lanzar `triggerInitialSync()` (si procede) y anunciar `setStatus("Familia activa: " + active.name())`, alineado con `switchActiveFamily` y Android.

### H330 — Media (impide aprobar en lo relativo a los avisos claros al usuario; limpieza de badges y menú de chat puede ir a 6.2)
- **Origen:** Parcialmente anterior (`switchActiveFamily` ya mostraba solo *«Familia activa: …»*), pero **activado de forma súbita por 6.1** ante `1008`, y nuevo en 6.1 en la rama de quedarse sin ninguna familia (`MainWindow.java:403-408`).
- **Ubicación:**
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:403-415`, `432-445`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatView.java:242-256`, `635`, `671`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ConversationsView.java:244-251`
- **Escenario concreto:**
  1. Si expulsan a la persona y le queda otra familia, la ventana salta sin previo aviso a Recetas de la otra familia y la barra inferior solo pone *«Familia activa: Los López»*, igual que un cambio voluntario, sin aclarar que ya no está en la anterior (al contrario que Android, `RecetasViewModel.kt:519`).
  2. Si no le queda ninguna familia, `MainWindow` no escribe nada en `statusBar`. Quien está en Recetas o Despensa solo ve cambiar un rótulo discreto a *«Sin familia»*; quien está en `ChatView` ve desaparecer todos sus mensajes, bloquearse el cuadro de texto y aparecer el texto engañoso *«Sin conexión en tiempo real · 0 mensajes»*, mientras «Exportar chat» y «Borrar chat para mí…» siguen accesibles (`exportChat()` dispara una petición a la familia expulsada que falla con error). Además, `conversationsView.shutdown()` silencia `onUnread` sin poner a cero el contador en `MainWindow` ni limpiar los avisos de actividad en `unseen`.
- **Propuesta mínima:** Al cambiar automáticamente por expulsión en `MainWindow.showFamilies`, pasar a `setStatus("Ya no estás en la familia que veías. Ahora ves " + active.name())`; al pasar a `withoutFamily` (cuando aún era `false`), llamar a `setStatus("Ya no estás en ninguna familia")` y dejar en `ChatView` un mensaje de estado acorde (no *«Sin conexión en tiempo real»*). Si se acota 6.1, limpiar `unseen` y deshabilitar exportar/vaciar en `ChatView` cerrado puede pasar a 6.2.

### H331 — Media (impide aprobar)
- **Origen:** Introducido por este cambio.
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:524-529`
- **Escenario concreto:** Ana pertenece solo a `fam-a` (`sessionStore.familyId == "fam-a"`). La expulsan mientras la app está cerrada (o la abre sin red, de forma que el primer `loadFamilyInfo()` falla y `_familyInfo.value` sigue en `null`). Al arrancar o al volver la red y recibir `ERROR`, `refreshFamiliesFromServer()` recibe `families = emptyList()`. La línea 526 evalúa `if (_familyInfo.value != null) "Ya no estás en ninguna familia" else _familyNotice.value`: como `_familyInfo.value` es `null`, **no se muestra ningún aviso**, pese a que en pantalla siguen visibles las recetas/despensa en caché de `fam-a`. En cambio, si le quedase una familia `fam-b`, la línea 518 comprueba `currentFamilyId == null` y sí le muestra el aviso.
- **Propuesta mínima:** Cambiar la condición de `RecetasViewModel.kt:526` a `if (_familyInfo.value != null || (currentFamilyId != null && withoutFamily != account)) "Ya no estás en ninguna familia" else _familyNotice.value`, manteniendo el aviso único por expulsión.

### H332 — Baja (puede ir a 6.2)
- **Origen:** Anterior en `RecetasApp.kt` (`remember(activeFamilyId)`), activado en caliente por 6.1.
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:515-520`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:429-432`, `713`, `829-836`
- **Escenario concreto:** Si la persona es expulsada con otra familia restante mientras tiene abierto un diálogo de Compra, Menú o un borrador en Chat, Android cambia de familia al instante y descarta el diálogo/borrador, mientras que el escritorio espera al cierre del diálogo modal con `afterDialog` (`MainWindow.java:409, 420-430`). Dado que ya no pertenece a esa familia ni podría guardar en el servidor, el impacto es bajo (pérdida de texto sin enviar).
- **Propuesta mínima:** Documentar la diferencia como decisión intencionada (cortar de inmediato evita creer que se podrá guardar en la familia expulsada) o alinear en 6.2 si se prefiere esperar diálogos abiertos.

### H333 — Baja (puede ir a 6.2)
- **Origen:** Introducido por este cambio.
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/ChatSocket.kt:109-111`, `130-132`, `204-207`
  - `desktop/src/main/java/org/gipsybuho/recetasfamiliares/api/ChatSocket.java:205-209`, `282-286`, `364-368`
- **Escenario concreto:** `HANDOFF.md:15` y el encargo indican que el aviso de rechazo se emite *«una vez por conexión»*, pero ni `ChatSocket.kt` ni `ChatSocket.java` guardan un booleano por intento de conexión. Si en una misma conexión llegasen dos tramas `ERROR` (el cliente envía 4–5 `SUBSCRIBE` seguidos) o `ERROR` seguido de `1008`, `onRejected` se invocaría más de una vez. (En `ChatRejectedTest.java:108-109`, los dos `ERROR` solo se prueban tras `disconnect()`, con `closedByClient = true`.) Con Spring y `SyncTaskExecutor` el riesgo es muy bajo y `loadFamily`/`loadFamilyInfo` son idempotentes.
- **Propuesta mínima:** Añadir un indicador por conexión (reiniciado al conectar) para que `reject()` notifique como máximo una vez por conexión.

---

## Validación ejecutada y no ejecutada

**Validación revisada (evidencia aportada sobre `456298cafe15f276eb1461197eb44c2e64450885`, SHA-256 `9d5d72f9...`):**
- Piloto oficial (`evidencia.json` y `tests.txt`):
  - Android (`gradle testDebugUnitTest --rerun-tasks`): **834 pruebas, 0 omitidas, 0 fallos** (360 610 ms). Incluye `ChatSocketReconnectTest` (8) y `FamilyInViewTest` (44).
  - Escritorio (`mvn -B -f desktop/pom.xml test`): **358 pruebas, 1 omitida** (`TokenVaultTest`), **0 fallos** (16 710 ms). Incluye `ReconnectDelayTest` (4) y `ChatRejectedTest` (5).
- Escaneo de seguridad (`scan.txt`): Semgrep 0 hallazgos; TruffleHog 3 hallazgos no verificados en URIs de ejemplo (`example.test`), 0 bloqueantes.
- Pruebas de mutación (`mutaciones/android.mjs`, `mutaciones/escritorio.mjs`, `mutaciones/resultados.txt`): **17/17** detectadas en Android y **17/17** en escritorio (las 6 últimas de escritorio mediante `Arnes61.java`).

**No ejecutado ni comprobado:**
- Esta revisión se realizó en solo lectura sin ejecutar comandos.
- No se adjunta en `revision-71/` la salida completa de las 650 comprobaciones generales del arnés de escritorio (ni el detalle del fallo de `cuenta10` bajo carga) ni la ejecución en verde de `Arnes61.java` fuera de las mutaciones; además, `Arnes61.java` prueba la vuelta a la familia invocando `loadFamily()` por reflexión, no desde la interfaz.
- No probado contra una expulsión en el servidor real, en teléfono real, en Android 15 o posterior, con TalkBack, en compilación de publicación (`release`) ni en instalador de escritorio.
- `ProfileScreen.kt`, `PrivateChatView.java`, `AppContext.java` y los formularios de recetas/despensa/notas de Android no formaban parte de `fuentes/` y no se han inspeccionado.
