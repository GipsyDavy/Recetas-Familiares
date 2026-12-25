Commit: 6f6462f5258a2fd31ca7d0384c2c2c3ae88ba256
Evidencia-SHA256: 9e96a2bcf673f8aaf909e2aa264c6594384c70d03b21a07918c44196d904418a
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-25-escritorio-entrada-y-avisos`  
**Ronda:** 1 de 3.

**Impide aprobar R279.** Durante el cambio de familia sigue existiendo un intervalo en el que una acción de la pantalla anterior puede modificar la familia nueva. Los demás hallazgos son aplazables.

Los escenarios adicionales descritos a continuación proceden de revisión estática. No los he reproducido ejecutando JavaFX.

## 1. Hallazgos

Las rutas de escritorio son relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/`.

### R279 — Alta — Una acción de Miembros puede ejecutarse sobre la familia equivocada durante el cambio de familia

**Impide aprobar.**

Archivos afectados:

- `ui/MainWindow.java:173-217,491-514,687-690,739-759`
- `ui/FamilyMembersView.java:298-318,499-508,627-646`
- `data/repository/FamilyRepository.java:94-103`
- `backend/src/main/java/org/gipsybuho/recetasfamiliares/families/FamilyService.java:248-260`

**Escenario concreto**

1. Ana administra las familias A y B. Luis es miembro de ambas.
2. Ana abre Miembros de A y selecciona a Luis. El botón de expulsión queda habilitado.
3. Con las animaciones activadas, cambia a B.
4. `switchActiveFamily()` cierra algunas vistas, instala B en la sesión y reconstruye la ventana.
5. `navigateTo("dashboard")` inicia un fundido de salida de 180 ms. Durante ese intervalo, el centro todavía contiene la pantalla de Miembros de A. `closeViews()` no la deshabilita.
6. Antes de finalizar el fundido, se activa el botón de expulsión de esa pantalla.
7. `onRemoveMember()` obtiene la fila de Luis de A y captura el `Scope` actual, que ya corresponde a B.
8. El diálogo pregunta si se desea expulsar a Luis «de la familia», sin identificarla.
9. Si se confirma, la petición elimina a Luis de B.

He contrastado la operación con el servidor. Si Ana administra B y Luis es miembro activo de B sin ser propietario, las comprobaciones permiten la expulsión. Además, el servidor revoca sus tokens de renovación.

La misma separación entre la pantalla visible y el ámbito capturado afecta a añadir miembros y cambiar roles. La imagen del grupo también obtiene el ámbito actual al abrir el selector de archivos.

**Origen.** El fundido y la consulta de la familia desde los manejadores ya existían en la base. El rango revisado modifica precisamente el ciclo de vida de las vistas, las transiciones y la captura de `Scope` para estas operaciones. La protección queda incompleta porque el ámbito se captura cuando se activa el control, aunque ese control pertenezca a una pantalla anterior.

**Propuesta mínima.** Al cambiar de familia, retirar inmediatamente el centro anterior y cancelar cualquier transición pendiente antes de instalar la nueva familia. Mantener el fundido para la navegación ordinaria. Como defensa adicional, vincular las acciones de administración al ámbito de la vista que presenta los datos y comprobar su vigencia antes de abrir el diálogo.

**Regresión necesaria.** Con movimiento activado, conservar una referencia al control de expulsión de A, cambiar a B e intentar activarlo durante el fundido. Comprobar que no se abre el diálogo ni se emite ninguna petición de modificación. Repetir con añadir miembro y cambiar rol.

### R280 — Media — La comprobación de sesión y el cambio de familia no son atómicos

**Aplazable.**

Archivos afectados:

- `ui/MainWindow.java:491-501`
- `core/AppContext.java:78-81`
- `core/AppSession.java:80-82,236-240,274-295`
- `api/ApiClient.java:339-342`

**Escenario concreto**

1. El usuario elige otra familia mientras existe una renovación de sesión pendiente.
2. `switchActiveFamily()` comprueba `isLoggedIn()` y obtiene `true`.
3. Mientras se ejecuta `closeViews()`, la renovación fracasa en el hilo de red y `session.clear(who)` elimina la sesión.
4. `AppContext.switchActiveFamily()` guarda el identificador y el rol seleccionados sin volver a comprobar la identidad.
5. `showMain()` reconstruye la ventana y puede presentar «Familia activa» aunque ya no haya sesión.

El resultado posible es un `Scope` con `login == null` y `familyId != null`. Las operaciones protegidas por `requireFamily()` siguen rechazándose. No he encontrado en este escenario una petición autenticada como otra persona.

**Origen.** El cambio de familia sin comprobación era anterior. La nueva comprobación resuelve la sesión que ya estaba caducada al elegir, pero deja abierta la carrera con la caducidad concurrente.

**Propuesta mínima.** Encapsular la comprobación de identidad y la actualización de familia y rol en una operación sincronizada de `AppSession` que reciba el ámbito esperado y devuelva si pudo aplicarse. Evitar reconstruir la ventana como si el cambio hubiera tenido éxito cuando se rechace.

### R281 — Baja — La transición de tema todavía puede escribir un aviso en la entrada

**Aplazable.**

Archivos afectados:

- `ui/MainWindow.java:158-168,725-731,1087-1088,1275-1303`
- `.superpowers/revision-55/recorridos/Cuenta2.java:48-50`

**Escenario concreto**

1. Ana cambia el tema con las animaciones activadas.
2. Se muestra la entrada antes de que finalicen los primeros 110 ms de la transición.
3. El callback del fundido aplica el tema.
4. `refreshSettingsView()` encuentra `visit == null` y evita sustituir la entrada.
5. A continuación se ejecuta `setStatus(status)`. Captura `null` como visita.
6. Si continúa visible la entrada, la comparación `visit == mine` resulta verdadera y aparece «Tema aplicado».

El recorrido aportado comprueba que permanece `LoginView`, pero no comprueba el contenido de la barra después de esta transición.

**Origen.** La transición es anterior. El nuevo filtro corrige la sustitución de la pantalla, pero deja pendiente el aviso.

**Propuesta mínima.** Capturar la visita al iniciar la transición y comprobarla antes de reconstruir Ajustes y publicar el aviso. También puede cancelarse la transición al abandonar la ventana, restaurando la opacidad de la raíz.

### R282 — Media — Las novedades recibidas por WebSocket pueden actualizar la barra lateral de otra familia

**Aplazable.**

Archivos afectados:

- `ui/MainWindow.java:203-208,230-247,849-866`
- `data/repository/ChatRepository.java:79-83,113-119,150-162,267-278`
- `api/ChatSocket.java:113-122,191-200,260-275`

**Escenario concreto**

1. El socket de A recibe una novedad de recetas.
2. El listener obtiene el conjunto de novedades y encola `updateActivityBadges(sections)` en JavaFX.
3. Antes de ejecutar ese callback, se procesa el cambio a B y se sustituyen los botones de la barra lateral.
4. El callback pendiente utiliza los campos actuales de `MainWindow` y coloca el punto de novedades en B.

El vaciado de `sectionsWithUnseenActivity` no invalida la copia inmutable que ya estaba encolada. Existe una variante equivalente con el contador de conversaciones privadas.

Además, los callbacks del socket compartido que actualizan el repositorio no comprueban que procedan de la conexión vigente.

**Origen.** Estos listeners existían antes del rango. La corrección actual protege la respuesta HTTP de `loadInitialActivity()`, pero no la otra vía de recepción de las mismas novedades.

**Propuesta mínima.** Asociar los listeners a la generación de ventana familiar que los instaló y verificarla al ejecutar el callback en JavaFX. Invalidar también los eventos de conexiones sustituidas antes de actualizar los contadores compartidos.

El recorrido de `Cuenta2.java:75` retiene la respuesta HTTP de actividad. No demuestra el comportamiento de un evento WebSocket pendiente.

### R283 — Media — Miembros puede permanecer en «Cargando» si caduca la sesión después de recibir una respuesta satisfactoria

**Aplazable.**

Archivos afectados:

- `ui/FamilyMembersView.java:237-275`
- `core/AppSession.java:274-285`

**Escenario concreto**

1. Miembros muestra «Cargando miembros...» y vacía la tabla.
2. Las consultas de familias y miembros terminan correctamente.
3. La actualización visual queda encolada en JavaFX.
4. Otra petición recibe un 401 y la renovación fracasa antes de ejecutar la actualización.
5. La familia de la sesión pasa a `null`.
6. El callback de éxito retorna en la línea 253 porque el identificador ya no coincide.

La vista permanece abierta, vacía y con «Cargando miembros...». No se ejecuta el nuevo tratamiento del `catch`, porque las consultas de Miembros tuvieron éxito.

**Origen.** La comparación del identificador ya existía. La corrección de H242 cubre el error de la propia consulta, pero no esta variante concurrente de una respuesta satisfactoria.

**Propuesta mínima.** En el callback de éxito, distinguir la sesión caducada del cambio legítimo de familia. Si la vista sigue vigente y la sesión ha caducado, terminar el estado de carga y mostrar `UserText.SESSION_OVER`.

### R284 — Media — El diagnóstico del chat puede seguir indicando un fallo de red cuando la sesión ya ha caducado

**Aplazable.**

Archivos afectados:

- `ui/ChatView.java:431-443`
- `ui/PrivateChatView.java:321-333`
- `ui/state/ChatLog.java:138-151`
- `ui/state/UserText.java:62-74`

**Escenario concreto**

1. La carga del historial falla por un problema de red y se comunica el motivo.
2. Comienza el siguiente intento.
3. Otra petición provoca la caducidad de la sesión.
4. El intento de historial que estaba en curso termina también con un error de red.
5. `UserText.error(ex)` devuelve el mismo motivo anterior.
6. `isNewFailure(reason)` suprime el aviso repetido.
7. Como ya no hay sesión, tampoco se programa otro intento que pueda descubrir el 401.

La persona puede quedarse con la indicación de comprobar la red cuando necesita volver a entrar.

**Origen.** La comparación por motivo y la interrupción de los reintentos sin sesión pertenecen a la corrección actual. El escenario original de R278 queda resuelto cuando el propio historial devuelve el 401.

**Propuesta mínima.** Al procesar un fallo vigente del historial, utilizar `SESSION_OVER` como motivo efectivo cuando la sesión ya se haya cerrado. Comparar después ese motivo con el anterior. Aplicar el mismo criterio en ambos chats.

## 2. Dictamen sobre los hallazgos anteriores

| Hallazgo | Resultado |
|---|---|
| R274 / H243 | Corregido el acceso mediante atajos durante la entrada. La comprobación de `visit` se realiza antes de procesar las teclas. |
| R275 | Corregido. Una salida o eliminación antigua no retira la ventana de una visita posterior, aunque su sesión haya caducado. |
| R276 | Corregidos el texto persistente y los callbacks de las vistas ligados a otra visita. Queda la variante R281. |
| R277 | Corregidos los escenarios originales del selector. Queda la carrera de R280. |
| R278 | Corregido el cambio de motivo cuando el historial devuelve el nuevo error. Queda R284. |
| H242 | Corregidos los errores directos revisados de Miembros y la imagen del grupo. Queda R283. |

### Coherencia entre `visit` y `AppSession.Scope`

La separación de responsabilidades es adecuada.

- Durante la autenticación pueden existir tokens válidos mientras `visit` sigue siendo `null`. Esto protege la entrada.
- Tras caducar la sesión puede permanecer una visita activa. Esto permite comunicar la caducidad y cerrar la ventana correspondiente.
- Al cambiar de familia se conserva la visita y cambia el ámbito familiar. Esto permite que una eliminación de cuenta pendiente siga llevando a la entrada.

El problema de R279 aparece precisamente en el tercer caso. La visita continúa siendo válida para la persona, pero la pantalla anterior todavía puede entregar una operación correspondiente a otra familia.

No recomiendo sustituir `visit` por `isLoggedIn()` ni crear una visita nueva por cada cambio de familia.

## 3. Validación

### Ejecutada directamente por Codex

- Consulta de la tabla de modelos y de las tres colas con Node 24.24.0.
- Comprobación del commit solicitado y de su base.
- Comparación de `diff-tarea.patch` con el diff de escritorio `d50196c..6f6462f`. Coinciden, normalizando finales de línea.
- Comparación de `diff-correccion.patch` con `7e51daa..6f6462f`. Coinciden con el mismo criterio.
- Comprobación de que el commit posterior `a0e8c92` no modifica el escritorio.
- Contraste de las fuentes de escritorio entregadas con el árbol de trabajo y del árbol de escritorio con el commit revisado.
- `git diff --check` del rango de escritorio sin incidencias.
- Cálculo del SHA-256 de la evidencia entregada y de la registrada. Ambas coinciden con la huella solicitada.
- Suma independiente de las 45 entradas de `tests.txt`.
- Inspección de los recorridos, las mutaciones y sus resultados.
- Revisión estática de aislamiento, identidad, concurrencia y gestión de errores con `owasp-security`.
- Contraste del escenario de expulsión con el código del servidor del commit revisado.

### Evidencia aportada por el implementador

| Comprobación | Resultado contrastado |
|---|---:|
| Pruebas registradas | 313 |
| Ejecutadas sin omisión | 312 |
| Omitidas, en `TokenVaultTest` | 1 |
| Fallos | 0 |
| Errores | 0 |
| Código de salida del perfil Maven | 0 |
| Comprobaciones `BIEN` en `despues.txt` | 392 |
| Comprobaciones `MAL` en `despues.txt` | 0 |
| Comprobaciones `MAL` en `antes.txt` | 33 |
| Identificadores distintos de mutaciones registradas como detectadas | 69 |

`scan.txt` registra cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún bloqueante registrado.

### Alcance real de los recorridos

La evidencia respalda los escenarios originales reproducidos y aporta regresiones útiles. Tiene las siguientes limitaciones:

- Los recorridos específicos de R274–R278 utilizan movimiento reducido salvo la comprobación dedicada al cambio de tema. No cubren la activación de controles de administración durante el fundido entre familias.
- Parte de los recorridos manipula directamente campos y callbacks mediante reflexión. Esto permite controlar el orden de las respuestas, pero no verifica todas las interacciones reales entre controles.
- La comprobación del tema verifica el centro de la ventana, no la barra de estado.
- El recorrido de novedades comprueba la respuesta HTTP retenida.
- El recorrido de R278 provoca la caducidad mediante el error del propio historial.
- Las entradas `n3` y `u7` de `mutaciones.txt` documentan una repetición y una ampliación del recorrido, respectivamente. Sus líneas finales no incluyen la salida concreta de la aserción fallida.

He comprobado que están registrados los 69 identificadores. No he reproducido las mutaciones de forma independiente.

### No ejecutada o no verificable

- Maven, Gradle, compilación y pruebas JavaFX, conforme al encargo.
- Escaneos Semgrep y TruffleHog propios.
- Contraste de las 300 000 secuencias aleatorias. No he encontrado en el material entregado el programa y la salida necesarios para verificar esa cifra independientemente.
- Servidor real e instalador.
- `owasp-compliance-checker`, no disponible en esta sesión. No declaro un PASS de cumplimiento OWASP.
- La validación `--authorship` se intentó y quedó bloqueada por `EPERM` al crear el directorio temporal `recetas-merge-tree` en el entorno de solo lectura.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 4. Condición para aprobar

**Corregir R279 y aportar una regresión que conserve las animaciones activadas y demuestre que una pantalla de la familia anterior no puede iniciar modificaciones en la nueva.**

R280–R284 pueden quedar registrados para una tarea posterior. No condiciono esta aprobación a resolver R267–R270 ni a ampliar el alcance a los repositorios expresamente aplazados.

**Revisión pendiente:** Google Antigravity, ronda 1, diseño, aislamiento y coherencia de los avisos.

> **[Agente: Codex | Modelo: GPT-6, variante DESCONOCIDA | Esfuerzo: DESCONOCIDO | Nivel: H]**
