Commit: 0b98032871f4a075299d86a1a33c28d0bbc0fe0a
Evidencia-SHA256: d130998571c89f53e467ec2247a05d7349edc31f9d44cc233631f2641fcf7647
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-24-escritorio-chats-y-familia` · Ronda 2 de 3.

**Impide aprobar R271.** La corrección protege correctamente las operaciones individuales del cliente HTTP, pero queda una secuencia de navegación que permite incumplir la condición de seguridad en la que se apoya el cambio de servidor.

R272 y R273 son aplazables.

## 1. Hallazgos

### R271 — Alta — Un cierre tardío puede volver a mostrar el formulario de entrada y permitir que un token termine en otro servidor

**Impide aprobar.**

Archivos:

- `ui/MainWindow.java:145-154,184-185,320-323,821-827,1289-1295,1314-1323`
- `ui/ProfileView.java:74,640-643`
- `ui/LoginView.java:228-230,248-270`
- `data/repository/AuthRepository.java:19-39,71-83`

**Escenario concreto**

1. Ana está dentro del servidor A, con permisos de administración y la página de configuración del servidor abierta.
2. Pulsa «Cerrar sesión». Se desactiva ese botón y se cierran los chats. La petición de salida queda pendiente. El resto de la ventana sigue operativo.
3. Antes de recibir la respuesta, guarda el servidor B. `leaveBeforeChangingTo()` limpia correctamente la sesión y aparece un primer `LoginView`.
4. Berta comienza a entrar en B. Su petición de autenticación queda pendiente.
5. Termina la salida de Ana. `session.clear(scope)` protege correctamente la sesión, pero `MainWindow.doLogout()` ejecuta incondicionalmente `Platform.runLater(this::showLogin)`.
6. Aparece un segundo `LoginView`. Su botón está habilitado porque pertenece a otra instancia. La protección contra el doble envío del primer formulario ya no sirve.
7. Se introduce el servidor C y se inicia otra autenticación. `LoginView` guarda C como dirección global.
8. Llega antes la respuesta satisfactoria de B. `AuthRepository.applyAuthResponse()` ejecuta `session.open()` con los tokens de B. A continuación, `detectAndSaveRole(who)` consulta la dirección vigente, que ya es C, y obtiene el token recién instalado de B.

**Resultado:** la petición de familias puede llevar el token de B al servidor C. La secuencia cuenta → dirección → token se cumple dentro de `authorized()`, pero ha dejado de cumplirse su condición previa.

Hay una variante más sencilla. Si Berta ya ha terminado de entrar cuando llega la salida de Ana, `showLogin()` cierra sus chats, limpia sus cachés y sustituye su ventana aunque la sesión de Berta siga abierta.

El borrado de cuenta tiene el mismo problema de navegación. `ProfileView` protege `onStatus` y `onUserInfoChanged`, pero conserva `onAccountDeleted` sin protección y lo ejecuta al terminar la petición.

**Origen:** los callbacks incondicionales de navegación ya existían en la base. La ronda 2 corrige el cierre en el repositorio y el doble envío dentro de un formulario, pero deja abierta esta variante de H232 y H234. La garantía de aislamiento sigue incompleta.

**Propuesta mínima**

- Vincular la navegación posterior a salir y borrar la cuenta con la generación de ventana o de navegación desde la que se solicitó. Descartarla si ya se ha mostrado otro formulario o se ha iniciado otra sesión.
- Evitar que una respuesta de autenticación de un formulario sustituido pueda instalar sus tokens.
- Comprobar la vigencia en el hilo de JavaFX antes de cambiar la pantalla. Comprobar únicamente `!isLoggedIn()` resulta insuficiente porque el siguiente inicio de sesión puede estar todavía pendiente.

**Regresión necesaria:** dos servidores simulados para el cambio y un tercero como destino de la segunda entrada, con respuestas retenidas de forma determinista. Liberar la salida anterior durante la autenticación nueva y comprobar que no se genera otro formulario, que no se sustituye la sesión y que ningún servidor recibe credenciales de otro. Repetir con el borrado de cuenta.

### R272 — Media — Una sesión invalidada durante la entrada o la carga inicial puede dejar la ventana principal a medias

**Aplazable.**

Archivos:

- `ui/LoginView.java:270-280`
- `api/ApiClient.java:303-305,325-346`
- `ui/MainWindow.java:378-382,405-441`
- `data/repository/FamilyRepository.java:116-145`

**Escenario concreto**

La autenticación termina correctamente, pero la consulta de familias o del perfil devuelve un 401 y la renovación fracasa.

`authenticate()` limpia la sesión correspondiente. `detectAndSaveRole()` absorbe la excepción y `LoginView` también permite que falle `fetchMe()`. A continuación se ejecuta `onLoginSuccess` sin comprobar que siga vigente `who`.

La aplicación puede mostrar la ventana principal sin una sesión válida.

Existe otra variante relacionada directamente con el nuevo retorno de `loadFamilyChoices()`. El selector empieza desactivado y con «Cargando...». Si otra petición invalida la sesión mientras la respuesta satisfactoria de familias espera en JavaFX, la línea 416 retorna antes de completar el selector. Si ninguna otra acción sustituye la ventana, queda en ese estado.

**Origen:** continuar después de fallar las consultas auxiliares ya existía. El retorno por `!isCurrent(scope)` del selector se incorpora en esta corrección.

**Propuesta mínima:** comprobar la vigencia de `who` antes de completar la entrada. Si la sesión ha caducado y el formulario sigue siendo el vigente, recuperar sus controles e indicar que hay que volver a entrar. Diferenciar también una vista sustituida de una ventana todavía visible cuya sesión ha caducado.

No propongo retirar la protección de la línea 416. Evita aplicar datos de una cuenta anterior.

### R273 — Baja — Cambiar el correo y solicitar recuperación simultáneamente sigue ocultando el motivo del 400

**Aplazable.**

Archivos:

- `ui/FamilyMembersView.java:448-458,481-485,607-618`
- `ui/state/UserText.java:85-95`
- `ui/state/UserTextTest.java:67-71,114-116`
- Contraste con `backend/.../families/FamilyService.java:180-184`.

**Escenario concreto**

Un administrador modifica el correo de alguien que pertenece a varias familias y selecciona «Enviar correo de recuperación».

El formulario admite la combinación. El servidor comprueba primero el cambio de correo y responde 400. La vista da prioridad a `SEND_RESET` y llama a `resetEmailError()`, que para ese código delega en `memberError()`.

El resultado vuelve a ser «Revisa los datos», sin explicar la limitación de pertenecer a varias familias.

**Origen:** H237 queda corregido para el cambio de correo ordinario y la contraseña temporal. La nueva selección del mensaje no cubre esta combinación.

**Propuesta mínima:** dar prioridad al 400 cuando cambia el correo, conservando el tratamiento específico del 503 de recuperación. Añadir una prueba de la combinación, además de las pruebas independientes de los dos métodos de texto.

## 2. Dictamen expreso sobre H230 a H237

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| H230 | Corregido | Consulta vinculada a `who`, selección de la familia abierta y escritura sincronizada de cuenta y familia. |
| H231 | Corregido en los escenarios originales | El testigo sin sesión es nulo, cada entrada crea otro y las solicitudes autenticadas comprueban su propietario. El socket conserva la cuenta de apertura. |
| H232 | **Incompleto** | El orden de lectura y el cambio ordinario desde Ajustes son correctos. R271 permite romper la condición previa mediante dos formularios de entrada. |
| H233 | Corregido | Un 401 sin etiqueta de cuenta no inicia renovación ni limpia la sesión. |
| H234 | Parcialmente corregido | Las operaciones de perfil y miembros reciben el ámbito adecuado. Queda el callback de navegación posterior al borrado de cuenta de R271. |
| H235 | Parcialmente corregido | El relevo delimita los repositorios pendientes, pero su garantía general sobre el servidor todavía excede lo demostrado por el código. |
| H236 | Corregido | Se comprueba `closed` en los puntos solicitados y se silencian los avisos posteriores al cierre. |
| H237 | Parcialmente corregido | Conversaciones informa del motivo. Queda la combinación descrita en R273. |

## 3. Sesión, peticiones y renovación

### `AppSession` y `Scope`

**Favorable para los cambios revisados.**

En `core/AppSession.java:92-166,247-267`:

- `scope()` obtiene conjuntamente la identidad de entrada y la familia.
- `isCurrent()` exige una identidad activa y compara por identidad de objeto.
- `clear()` invalida el testigo anterior.
- `open()` limpia el estado heredado antes de instalar los nuevos tokens.
- `renewTokens()` conserva la identidad de entrada y rechaza una renovación tardía de otra cuenta.
- `clear(who)` y `setProfile(who, ...)` comprueban y modifican bajo la misma sincronización.

La distinción entre identidad de entrada y familia es coherente con los contratos revisados. Permite conservar la cuenta durante una renovación y dirigir una operación familiar a la familia desde la que se solicitó.

### `ApiClient.as()` y `authorized()`

**Favorable bajo la condición de que la dirección permanezca vinculada a la sesión.**

En `api/ApiClient.java:55-67,271-290`, el cliente acotado conserva el `Scope` suministrado y comparte el cliente HTTP original, incluido su autenticador.

La solicitud obtiene la cuenta, resuelve la dirección y finalmente solicita el token de esa cuenta. Si la identidad ha dejado de ser válida, falla localmente con 401.

No encuentro una secuencia interna de estas lecturas que permita tomar directamente el token de la siguiente cuenta cuando la transición de servidor respeta el cierre previo.

R271 afecta precisamente a esa condición externa.

### `fetchImage()`

**Favorable respecto a H231 y al envío de credenciales.**

En `api/ApiClient.java:201-215,361-381` se utiliza `account()`, se respeta el ámbito explícito y se obtiene el token mediante `tokenOf(who)` para el origen del API.

Las imágenes externas conservan la descarga sin autorización. Por tanto, la afirmación «sin sesión no se envía» debe entenderse referida a las peticiones autenticadas. Las descargas externas y los endpoints públicos mantienen sus excepciones previstas.

### `authenticate()`

**Favorable para los escenarios propios de la renovación.**

En `api/ApiClient.java:293-352`:

- Se comprueba el origen.
- Una petición sin cuenta no intenta renovar.
- El reintento con un token ya renovado comprueba la identidad correspondiente.
- La dirección de renovación se obtiene antes que el token de renovación.
- Una renovación tardía no instala sus resultados en otra entrada.
- Los cierres por error o agotamiento de reintentos están vinculados a `who`.

Los clientes creados mediante `as()` comparten el cliente OkHttp cuyo autenticador se configuró en la instancia original. No he encontrado una duplicación efectiva de la renovación por crear esos clientes acotados.

### `AuthRepository`

**Favorable para el cierre condicionado. Insuficiente para el flujo completo de autenticación.**

`data/repository/AuthRepository.java:71-83` protege correctamente las solicitudes de salida y borrado, además de la limpieza posterior.

En cambio, `applyAuthResponse()` instala la respuesta sin comprobar si continúa vigente el intento de entrada que la originó. Esa ausencia resulta relevante en R271.

### `FamilyRepository.detectAndSaveRole()`

**Favorable.**

En `data/repository/FamilyRepository.java:116-145` y `core/AppSession.java:129-143`:

- La consulta utiliza `api.as(who)`.
- Si existe familia activa, se busca exactamente esa familia.
- Si ha desaparecido de la respuesta, se aplica `MEMBER`.
- Si todavía no hay familia seleccionada, se admite la primera disponible.
- La comprobación de cuenta y familia y la escritura se realizan dentro de `setDetectedRole()`.

Ante un fallo de conexión se conserva un rol conocido y solo se completa como `MEMBER` el desconocido. Las pruebas reflejan expresamente ese comportamiento.

### Cambio de servidor, imágenes de recetas y tiempo real

`MainWindow.java:1289-1347` ordena correctamente la validación, el cierre y el guardado en el recorrido ordinario.

`RecipeRepository.java:165-220` utiliza `authorized()` para las tres operaciones de fotos. Conserva la limitación declarada de no renovar automáticamente el token en su cliente específico.

`ChatRepository.java:258-284` utiliza `accessTokenOf(who)` al abrir o reconectar el canal. El socket anterior no obtiene el token de la persona siguiente.

La reserva sobre el cambio de servidor sigue siendo R271.

## 4. Valoración de las pruebas

La cobertura añadida aborda directamente buena parte de los defectos de la primera ronda.

| Prueba | Qué demuestra |
|---|---|
| `AppSessionTest.java:85-115` | Invalidez de ámbitos anteriores y sin sesión, continuidad de la renovación y recuperación de tokens persistidos. |
| `ApiClientHttpTest.java:109-132` | Una renovación tardía, satisfactoria o fallida, no sustituye ni elimina los tokens de otra cuenta. |
| `ApiClientHttpTest.java:140-210` | Interrupciones controladas durante solicitudes generales, acotadas, imágenes y fotos de recetas, con dos servidores simulados. |
| `ApiClientHttpTest.java:213-244` | Rechazo local sin sesión y ausencia de renovación o cierre ante un 401 público. |
| `AuthRepositoryTest.java:109-119` | El repositorio conserva los tokens de la entrada posterior y solicita el ámbito esperado. |
| `FamilyRepositoryHttpTest.java:96-199` | Familia activa, pérdida de pertenencia, respuesta tardía, cambio de cuenta y destino de las mutaciones. |
| `UserRepositoryHttpTest.java:60-92` | Protección del perfil ante cambios de cuenta anteriores o posteriores al envío. |
| `ChatRepositoryHttpTest.java:60-101` | El canal no transmite el token nuevo si cambia la cuenta durante la apertura. |

**Límite relevante de la evidencia:** `ApiClientHttpTest` simula el cambio de servidor limpiando primero la sesión y cambiando después el servidor elegido, en las líneas 176-182. Es una prueba útil de esa condición, que el propio montaje garantiza. No demuestra que todos los recorridos de JavaFX la mantengan.

Asimismo, `AuthRepositoryTest` utiliza un cliente simulado para confirmar el cierre condicionado. No alcanza el posterior `Platform.runLater(this::showLogin)`.

Los dos límites explican por qué R271 es compatible con los resultados positivos aportados.

## 5. Validación ejecutada

Revisión exclusivamente de lectura.

- Comprobado el commit solicitado y el rango desde `d50196c98be84b53c01c9659f37d1678677b2f44`.
- Comprobado que el árbol de escritorio disponible coincide con el commit revisado mediante `git diff --exit-code`. Resultado 0.
- Comprobado que la revisión posterior de gobernanza no contiene cambios adicionales de escritorio.
- `git diff --check` sobre el rango de escritorio. Resultado 0.
- Contrastados los informes de ronda 1, la corrección, el código afectado, sus pruebas y el relevo.
- Verificada la coincidencia del SHA-256 de `evidencia.json` y del archivo de evidencia registrado con la huella solicitada.
- Contrastado el registro de pruebas aportado. La suma de sus 45 entradas da **310 pruebas, 1 omitida, 0 fallos y 0 errores**. La omisión corresponde a `TokenVaultTest`.
- Revisado `scan.txt`. Declara cero hallazgos de Semgrep y tres coincidencias URI no verificadas de TruffleHog, sin bloqueantes.
- Consultadas las tres colas de revisión con Node 24.24.0. Figuran pendientes Codex y Google Antigravity para esta tarea.

La comprobación `--authorship` se intentó y no pudo terminar. El entorno rechazó la creación del directorio temporal `recetas-merge-tree-XXXXXX` con `EPERM`. No atribuyo un resultado favorable a esa comprobación.

## 6. Validación no ejecutada

- Maven, Gradle y compilación, conforme al encargo.
- Recorridos JavaFX con ventanas reales y servidor simulado.
- Reproducción dinámica de R271, R272 y R273. Los escenarios se deducen del flujo de control revisado.
- Las 35 mutaciones comunicadas y su detección.
- Semgrep y TruffleHog de nuevo.
- Servidor real, instalador y plataformas móviles.
- Comprobación automática `owasp-compliance-checker`, no disponible en esta sesión. Se ha aplicado revisión estática con `owasp-security` sobre autenticación, aislamiento, gestión de sesión y errores.

Los 230 recorridos de la ventana principal y los 68 de las vistas constan en el encargo. No dispongo de sus implementaciones para verificar independientemente qué intercalaciones ejercitan.

No se han modificado archivos, creado commits ni lanzado subagentes.

## 7. Decisión y pendientes

**Antes de aprobar:** corregir R271 y aportar una regresión que cubra la navegación tardía durante otra autenticación. Actualizar la evidencia y mantener la garantía de `HANDOFF.md` únicamente cuando se cumpla también en ese recorrido.

**Aplazables:** R272 y R273. Se mantienen las reservas anteriores R267 a R270 para la tarea del menú lateral. No encuentro motivo en esta corrección para elevar su severidad.

**Revisiones pendientes:** resolución de R271 por el implementador, dictamen independiente de Google Antigravity y nueva revisión de Codex sobre la corrección y su evidencia.

La revisión HTTP es favorable en sus escenarios individuales. La transición completa entre sesiones y servidores todavía requiere corrección.
