Commit: e0833cc73078b56cc383700e706d3cec5b0f60bc
Evidencia-SHA256: d948914e1322f87c45dc4500b5b4e65a570accdadb4f191b280ddd225abd4a44
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-25-escritorio-salida-limpia`  
**Ronda** 1 de 3.  
**Ámbito** Escritorio, rango completo desde `d50196c`, con especial atención a las correcciones posteriores a `6bc5fb9`.

## 1. Decisión

Los hallazgos R290–R293 y H247–H249 quedan corregidos en los escenarios que motivaron las revisiones anteriores.

**No he identificado un bloqueante nuevo atribuible a esta corrección.** Mantengo cuatro reservas, principalmente sobre comportamientos heredados que afectan al cierre de sesión y al selector de familias.

Dos de ellas merecen una tarea H específica de autenticación. La más importante es que el escritorio sigue enviando una petición de cierre de sesión incompatible con el contrato existente del servidor.

## 2. Hallazgos

### R294 — Media — Una creación de familia antigua puede actuar sobre el selector de otra persona

**Archivos**

- `ui/FamilyMembersView.java:347-352`
- `ui/MainWindow.java:219,436-455,511-515`

**Escenario concreto**

1. Ana solicita crear una familia.
2. El servidor recibe la petición, pero tarda en responder.
3. Ana cierra sesión y entra Berta.
4. Berta recibe correctamente su lista de familias.
5. Llega la respuesta satisfactoria de la creación solicitada por Ana.
6. La antigua `FamilyMembersView` ejecuta `onFamiliesChanged.run()`.
7. Ese callback llama a `reloadFamilyChoices()` sobre el selector que tiene ahora `MainWindow`, que pertenece a Berta.

La consulta adicional utiliza la sesión de Berta. Si falla, puede deshabilitar su selector pese a que ya tenía una lista válida.

La numeración de R292 no evita este caso. La consulta desencadenada por el callback antiguo recibe un número nuevo.

No he identificado exposición del nombre de la familia creada a Berta. El texto se escribe en la vista retirada de Ana. El efecto comprobable por inspección es la recarga indebida de la ventana vigente.

**Origen.** El callback sin comprobación de pertenencia ya existía en `d50196c`. Esta tarea protege la creación mediante `scope`, pero conserva ese callback.

**Propuesta mínima.** Comprobar `context.getSession().isCurrent(scope)` antes de ejecutar `onFamiliesChanged.run()`. Mantener la recarga cuando sigue dentro la misma persona, aunque haya cambiado de familia.

**Decisión.** Aplazable. Conviene incorporarlo a la tarea del menú lateral o a la siguiente corrección de aislamiento de vistas.

### R295 — Alta — El cierre de sesión del escritorio no solicita correctamente la revocación del token

**Archivos**

- `data/repository/AuthRepository.java:79-85`
- `api/ApiClient.java:92-96`
- `backend/.../auth/AuthController.java:40-43`
- `backend/.../auth/LogoutRequest.java:5`
- `backend/.../auth/AuthService.java:116-117`

**Escenario concreto**

1. La persona pulsa «Cerrar sesión».
2. El escritorio llama a `post("api/v1/auth/logout", "{}", Void.class)`.
3. `ApiClient.post()` serializa el argumento mediante Gson.
4. El cuerpo enviado representa una cadena JSON que contiene `{}`.
5. El controlador del servidor exige un `LogoutRequest` con `refreshToken` obligatorio.
6. El servicio revoca precisamente el token recibido en ese campo.

La petición del escritorio no proporciona ese token. La excepción de la petición se captura y la sesión local se limpia igualmente.

Por tanto, el retorno a la pantalla de entrada puede funcionar perfectamente sin que se haya producido la revocación remota esperada.

Es una incompatibilidad comprobada mediante lectura del cliente y del contrato existente. No he ejecutado la petición contra el servidor real.

**Origen.** Anterior a `d50196c`. He consultado directamente la versión base de `AuthRepository.logout()` y ya enviaba el mismo cuerpo. Esta corrección conserva ese comportamiento.

**Propuesta mínima.** Abrir una tarea H específica para enviar el objeto de cierre con el token de renovación de la cuenta que solicitó salir. Añadir una prueba HTTP que compruebe el cuerpo recibido y otra que descarte el uso del token de una sesión posterior.

Mantener la limpieza local garantizada aunque falle la revocación remota.

**Decisión.** No bloquea esta sucesora por tratarse de una incompatibilidad anterior y quedar fuera del cambio contractual solicitado. Recomiendo resolverla antes de considerar verificado el cierre de sesión completo de extremo a extremo.

### R296 — Media — Cerrar la aplicación durante la espera puede conservar la sesión anterior

**Archivos**

- `ui/MainWindow.java:929-950`
- `data/repository/AuthRepository.java:79-86`
- `core/AppSession.java:67-68,284-297`
- `DesktopApp.java:22-24`
- `core/AppContext.java:98-101`

**Escenario concreto**

1. Existe una sesión persistida.
2. Se pulsa «Cerrar sesión» mientras la conexión es lenta.
3. Aparece «Cerrando sesión…».
4. Se cierra la ventana principal antes de finalizar la petición.
5. La aplicación puede terminar antes de que el hilo virtual alcance `session.clear(who)`.
6. En el siguiente arranque, `AppSession` puede recuperar los tokens que seguían almacenados.

El método `DesktopApp.stop()` llama a `AppContext.shutdown()`, que no garantiza la limpieza de una salida pendiente.

La consecuencia posible es volver a entrar con la cuenta de quien había solicitado cerrar sesión.

**Origen.** Anterior a esta tarea. La revisión anterior de Antigravity ya mencionaba este caso. La pantalla de espera nueva lo hace más visible, pero la persistencia se limpiaba después de la petición también en la base.

**Propuesta mínima.** Garantizar la invalidación local desde que se acepta la salida, conservando únicamente lo imprescindible para intentar la revocación remota de esa cuenta. Como alternativa acotada, garantizar la limpieza de una salida pendiente al cerrar la aplicación.

Añadir un recorrido con preferencias aisladas que interrumpa la salida y compruebe el siguiente arranque.

**Decisión.** Aplazable para esta revisión. Recomiendo tratarlo conjuntamente con R295.

### R297 — Baja — Una recarga nueva fallida todavía puede inutilizar un selector válido

**Archivo** `ui/MainWindow.java:436-455,461-493`.

**Escenario concreto**

1. El selector recibe correctamente una lista con dos familias y queda habilitado.
2. Se solicita una recarga, por ejemplo, tras crear una familia.
3. La recarga falla temporalmente con un error de red o HTTP 503.
4. Su número es posterior al de `familiesShown`.
5. Se ejecuta `selector.setDisable(true)`.
6. La lista anterior sigue almacenada, pero deja de ser utilizable.

No hay un reintento directo en ese selector.

El comportamiento es distinto del corregido por R292. Aquí falla la petición más reciente, por lo que descartarla solamente mediante la numeración sería incorrecto.

**Origen.** Anterior a la tarea. La versión base también deshabilitaba el selector ante un fallo de carga.

**Propuesta mínima.** Ofrecer un reintento explícito. Si se decide conservar operativa una lista anterior, comprobar que sigue perteneciendo a la misma sesión y distinguir el fallo transitorio de la caducidad de sesión.

**Decisión.** Aplazable a la tarea del menú lateral.

## 3. Contraste de las correcciones anteriores

| Hallazgo | Resultado | Comprobación |
|---|---|---|
| R290 / H248 | Corregido | Las 35 rutas de escritorio coinciden con la evidencia. `UpdateNotificationService.java` figura en ambas tareas y en el parche completo. |
| R291 / H249 | Corregido | `logout()` captura `RuntimeException` y limpia en `finally`. `doLogout()` programa la entrada también en `finally`, conservando la identidad de la pantalla de espera. |
| R292 | Corregido | Las listas anteriores y los fallos anteriores no prevalecen sobre una lista posterior ya recibida. Se conserva R287. |
| R293 | Corregido | Los siete programas de recorridos utilizan la finalización común que devuelve error al detectar comprobaciones fallidas o excepciones capturadas por el recorrido. |
| H247 | Corregido | Se fija la receta al solicitar la operación, se comprueba la vista y el identificador vigente y se establece la ventana propietaria. |

Hay una precisión documental respecto a R290. `diff-correccion.patch` contiene cuatro archivos y no incluye `UpdateNotificationService.java`. Es correcto porque ese archivo ya estaba modificado en `6bc5fb9` y no ha vuelto a cambiar desde entonces. El parche completo sí lo incluye.

### Salida y ventanas

He revisado especialmente los siguientes caminos de `MainWindow.java`.

- `showLogin()` invalida la estancia, cierra las vistas y las demás ventanas, limpia las cachés y sustituye el contenido.
- `doLogout()` retira inmediatamente el menú y la pantalla anterior, antes de esperar al servidor.
- La finalización antigua no sustituye otra pantalla que haya ocupado el centro.
- `showLoginFrom()` conserva la comprobación de identidad de la estancia para el borrado de cuenta.
- `switchActiveFamily()` retira la pantalla anterior antes de construir la siguiente.
- Los cambios automáticos de familia aplazados vuelven a comprobar la identidad del selector.
- La comprobación de actualización iniciada manualmente conserva la identidad de la estancia.

En `RecipeDetailView.java:912-915,928,1036-1096`, la comprobación compartida de `stillShows()` cubre los escenarios de copia y edición solicitados. El resultado aceptado del diálogo de copia conserva la receta original.

No he encontrado otro camino nuevo que permita abrir ese diálogo sobre la entrada o sobre la sesión siguiente.

### Ventana de espera

El `finally` corrige la pérdida de la transición a la entrada cuando la petición termina mediante una excepción.

Queda una limitación de disponibilidad. `ApiClient.java:44-52` configura tiempos de conexión y lectura, pero no establece un límite total para la operación completa. Una respuesta que mantenga activa la lectura sin terminar puede prolongar la espera.

No considero demostrado que la entrada se alcance dentro de un plazo máximo. Los recorridos acreditan respuestas erróneas que terminan. R296 recoge el riesgo de abandonar la aplicación durante esa espera.

### Numeración de familias

El orden relevante de `MainWindow.java:436-493` es coherente con R287 y R292.

| Orden de acontecimientos | Resultado por inspección |
|---|---|
| Lista antigua aplazada y posteriormente lista nueva válida | Prevalece la nueva. |
| Lista nueva válida y posteriormente lista antigua | Se descarta la antigua. |
| Lista nueva válida y posteriormente fallo antiguo | Se descarta el fallo. |
| Lista aplazada y posteriormente fallo de otra consulta | La lista aplazada todavía puede aplicarse. |
| Dos listas aplazadas por el mismo diálogo | La de número inferior queda descartada cuando se reevalúa. |
| Sustitución del selector durante la espera | Se descarta el resultado del selector retirado. |

No he encontrado una regresión nueva en esta numeración que justifique rechazar R292.

## 4. Calidad de las pruebas y recorridos

### Evidencia aportada

| Comprobación | Resultado revisado |
|---|---:|
| Pruebas de escritorio | 317 |
| Omitidas | 1, en `TokenVaultTest` |
| Fallos y errores | 0 |
| Comprobaciones de `despues.txt` | 444 |
| Comprobaciones de `vistas.txt` | 68 |
| Errores deliberados detectados | 100 de 100 |
| Secuencias del modelo | 300.000, con 0 discrepancias declaradas |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 URI de ejemplo sin verificar |

Los recuentos corresponden a los archivos aportados. No son resultados de una nueva ejecución independiente.

### R291

`AuthRepositoryTest.java:169-177` comprueba la limpieza de sesión y la ausencia de propagación de una excepción de Gson simulada.

`recorridos/Cuenta5.java:19-21` añade recorridos con respuestas HTTP ilegibles, renovación vacía, renovación ilegible y una salida antigua que termina después de haber entrado otra persona.

La mutación `y1` acredita sensibilidad de la prueba unitaria al cambio de captura.

El `finally` exterior de `MainWindow` no dispone de una prueba aislada que obligue al repositorio a propagar una excepción. Su corrección queda respaldada por inspección estática.

### R292

`recorridos/Cuenta5.java:22-25` reproduce los tres órdenes principales que motivaron el hallazgo. Las mutaciones `y2` e `y3` demuestran que los recorridos detectan la retirada de las dos protecciones de numeración.

No cubren R294 ni R297.

### H247

`recorridos/Cuenta6.java:20-25` contrasta copia y edición en seis situaciones para cada operación. Comprueba el número de ventanas y las excepciones del hilo JavaFX.

Las mutaciones `y4` a `y7` detectan la retirada de las comprobaciones de vista y receta.

Estos recorridos demuestran la protección frente a la apertura tardía. No demuestran por sí solos el contenido de una copia ya aceptada ni su comportamiento contra el servidor real.

### R293

He comprobado `Vida.java:23-24` y la terminación de `Vida.java`, `Cuenta.java` y `Cuenta2.java` a `Cuenta6.java`.

La finalización común contabiliza comprobaciones fallidas y excepciones que alcanzan el manejador del recorrido. La afirmación debe limitarse a esos casos. No constituye una garantía general frente a cualquier excepción asíncrona de cualquier hilo.

## 5. Validación ejecutada personalmente

- Lectura de la tabla vigente de modelos y de las instrucciones operativas aplicables.
- Consulta de las tres colas con Node `v24.24.0`.
- Contraste del commit revisado con la base y con el `HEAD` de coordinación.
- Revisión de ambos parches y de los informes anteriores.
- Comparación de las 35 rutas de escritorio con `owned_paths` de la evidencia.
- Comparación de las fuentes aportadas con los archivos del árbol de trabajo, normalizando los finales de línea.
- Comprobación de las cabeceras y los identificadores de objetos de ambos parches contra Git.
- Cálculo SHA-256 de la evidencia aportada y de su copia registrada.
- `git diff --check d50196c..e0833cc -- desktop`, con código de salida 0.
- Ejecución en memoria de `parseLedger` y `commitErrors` del validador sobre los 36 commits del rango, con sus padres, archivos y trailers reales. Resultado de **cero errores**.
- Revisión estática de autenticación, sesión, aislamiento, ventanas, respuestas tardías y selector mediante `owasp-security`.
- Contraste del cuerpo de cierre de sesión con el controlador, DTO y servicio existentes del backend.

La huella de ambas copias de la evidencia coincide con la solicitada.

El `HEAD` local es `d1d65b2`. Su diferencia respecto al commit revisado se limita al registro, el relevo y la evidencia. No hay modificaciones posteriores de escritorio en ese intervalo.

### Validación incompleta

El comando completo `validate-review-ledger.mjs --authorship` terminó con código 1 por la restricción de escritura del entorno al intentar crear un directorio temporal `recetas-merge-tree-*`.

La comprobación independiente de `commitErrors` resuelve la duda concreta de R290 sobre las rutas y la autoría del rango. No sustituye a la validación histórica completa de `--authorship`.

## 6. Validación no ejecutada

- Maven, Gradle y compilaciones.
- Ejecución de los recorridos JavaFX.
- Repetición de las mutaciones y del modelo.
- Semgrep y TruffleHog.
- Servidor real, instalador y reinicio efectivo del escritorio durante una salida pendiente.
- `owasp-compliance-checker`, no disponible en esta sesión. No emito un PASS de cumplimiento OWASP.
- Gate de integración.

No he modificado archivos, creado commits ni lanzado subagentes.

## 7. Cierre

**Impedimentos para aprobar esta revisión:** ninguno dentro del alcance modificado.

**Reservas aplazables:** R294 y R297 para el selector y las vistas. R295 y R296 para una tarea H específica de cierre local y revocación remota.

No reabro R267–R270, R289 ni los residuos expresamente delimitados en el encargo.

**Revisión pendiente:** Google Antigravity, ronda 1 de `fix-2026-12-25-escritorio-salida-limpia`, según la cola consultada.

Este dictamen es favorable con reservas. La aprobación global de la tarea y su integración siguen sujetas al registro, a la segunda revisión independiente y a la autorización del usuario.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
