Commit: 7e51daa74a465898e3a2b7765763b1fc3d32947b
Evidencia-SHA256: 470c1e71aa0f69cd03ad04df19eb4d51c0d8f3eaa1f7ab0e75fc75fa0505239f
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 3 de 3.** Revisión de solo lectura.

R271 y H238 quedan corregidos en sus escenarios originales. Sin embargo, he encontrado otro recorrido que permite mostrar información de la familia anterior durante una entrada y dejar inaccesible el formulario de recuperación. **R274 impide aprobar.** R275 a R278 son aplazables.

Los escenarios siguientes se deducen del código. No los he reproducido dinámicamente.

## 1. Hallazgos

Rutas relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/`, salvo indicación expresa.

### R274 — Alta — El atajo de Ajustes permite recuperar el perfil anterior durante la autenticación

**Impide aprobar.**

Archivos:

- `ui/MainWindow.java:118-125,154-169,195-199,865-867,896-903,937-952`
- `ui/LoginView.java:265-295`
- `ui/ProfileView.java:80-82,194-205,312-347,462-503`
- `core/AppSession.java:176-194`

**Escenario concreto**

1. Ana abre Perfil y cuenta. Se cargan la imagen de su familia, las estadísticas y la clasificación con los nombres de sus miembros.
2. Ana cierra sesión desde esa pantalla.
3. `showLogin()` retira la barra lateral y presenta la entrada. Conserva las referencias a `profileView` y `activeSettingsTab`. El nuevo `shutdown()` únicamente establece `closed = true`.
4. Berta comienza a entrar con una cuenta de otra familia.
5. La autenticación responde correctamente. `AppSession.open()` instala los tokens y `isLoggedIn()` pasa a devolver `true`. La consulta de familias o del perfil todavía está pendiente.
6. Berta pulsa `Ctrl+,`.
7. El manejador de teclado comprueba `isLoggedIn()`, pero ignora `loginShown`. Abre Ajustes reutilizando el `ProfileView` anterior.
8. `ProfileView.refresh()` actualiza el nombre y el correo e inicia otra carga. Conserva entretanto la imagen familiar, las estadísticas y la clasificación anteriores.

Mientras las respuestas estén retenidas, Berta puede ver información de la familia de Ana.

Existe además una variante directamente relacionada con R272. Si la renovación falla en ese intervalo, `LoginView.letRetry()` habilita los controles del formulario que ya se ha retirado del centro de la ventana. Ajustes queda visible sin barra lateral, con `loginShown == true` y sin una sesión válida.

**Origen.** El atajo y la conservación del perfil ya existían en la base. Esta ronda introduce `loginShown` y `shutdown()`, pero ninguno impide reutilizar la vista cerrada durante la entrada. El comportamiento de recuperación sobre un formulario retirado corresponde al nuevo tratamiento de R272.

**Propuesta mínima.** Exigir `!loginShown && context.getSession().isLoggedIn()` para abrir Ajustes mediante el teclado. Aplicar el mismo criterio a las demás acciones globales reservadas a la ventana principal. Evitar que una transición pendiente pueda sustituir la entrada.

**Regresión necesaria.** Entrar con dos familias distintas, dejando abierto previamente el perfil de la primera. Retener las consultas auxiliares de la segunda y pulsar `Ctrl+,`. Comprobar que continúa visible la entrada y que ningún dato anterior aparece. Repetir con renovación rechazada y comprobar que el formulario visible permite reintentar.

### R275 — Media — Una salida antigua todavía puede retirar la ventana de una cuenta posterior que acaba de caducar

**Aplazable.**

Archivos:

- `ui/MainWindow.java:148-164,168-170,840-846`
- `ui/ProfileView.java:643-650`
- `data/repository/AuthRepository.java:74-86`

**Escenario concreto**

1. Ana solicita salir o borrar su cuenta y la respuesta queda retenida.
2. Cambia el servidor desde Ajustes.
3. Berta entra correctamente y empieza a utilizar la ventana principal.
4. Una petición posterior de Berta recibe un 401 y falla la renovación. Su sesión se limpia, pero su ventana continúa abierta.
5. Llega la respuesta pendiente de Ana.
6. `showLoginIfOut()` encuentra `loginShown == false` e `isLoggedIn() == false`. Sustituye la ventana de Berta y limpia sus vistas y cachés.

La respuesta antigua sigue decidiendo la navegación de otra persona. Puede perderse un borrador de chat que Berta todavía tuviera abierto.

No he encontrado en esta variante una transferencia de tokens entre servidores. La sesión de Berta ya estaba invalidada cuando llega la respuesta de Ana.

**Origen.** La navegación incondicional era anterior. La nueva condición corrige los casos de autenticación pendiente y sesión posterior válida, pero no distingue generaciones de ventana cuando la sesión posterior ha caducado.

**Propuesta mínima.** Vincular el callback de salida o borrado a la generación de entrada desde la que se solicitó. Descartarlo si entretanto se ha iniciado otra entrada. Conservar también las comprobaciones actuales.

### R276 — Media — La barra de estado conserva avisos de la cuenta anterior

**Aplazable.**

Archivos:

- `ui/MainWindow.java:91,113-116,154-164,168-203,475,699-701`
- `ui/ChatView.java:119-123,1046-1051`
- `ui/ProfileView.java:70-74`

**Escenario concreto**

1. Ana cambia de familia. La barra muestra «Familia activa» con el nombre de la familia, o guarda una imagen del chat y aparece el nombre del archivo.
2. Ana cierra sesión.
3. Berta entra en el mismo escritorio.
4. La barra conserva el texto anterior hasta que otra operación lo sustituye.

El `Label` pertenece a la raíz permanente de la ventana. Ni `showLogin()` ni `showMain()` lo vacían.

Además, `setStatus()` introduce otro `Platform.runLater`. Un aviso puede superar el filtro de la vista, quedar encolado y ejecutarse después de que esa vista se haya cerrado.

**Origen.** La barra compartida y la segunda puesta en cola ya existían. Los filtros añadidos mejoran los callbacks tardíos, pero no cubren la presentación final ni el texto ya mostrado.

**Propuesta mínima.** Vaciar los avisos asociados a la cuenta al abandonarla y comprobar la generación de ventana cuando se escribe realmente en la barra. Conservar explícitamente los avisos de cambio de servidor que deban aparecer en la entrada.

### R277 — Baja — El selector no identifica la caducidad cuando su propia petición falla

**Aplazable.**

Archivos:

- `ui/MainWindow.java:416-431,452-457`
- `api/ApiClient.java:303-305,325-342`
- `ui/state/UserText.java:60-72`

**Escenario concreto**

La carga de familias recibe un 401 y falla la renovación. El cliente limpia la sesión y la petición termina con una excepción.

La ejecución entra en el `catch` de `loadFamilyChoices()`, que muestra «No se pudieron cargar tus familias.» y deshabilita el selector. El mensaje de sesión caducada añadido en esta ronda únicamente se alcanza cuando la respuesta de familias fue satisfactoria y la sesión dejó de estar vigente antes de procesarla.

**Origen.** El mensaje genérico del `catch` es anterior. La corrección de R272 cubre la respuesta satisfactoria tardía, pero deja abierta esta variante.

**Propuesta mínima.** En el `catch`, después de comprobar la identidad del selector, distinguir la sesión caducada del resto de errores y actualizar también el texto del selector.

### R278 — Media — Un error transitorio del historial puede ocultar la caducidad posterior

**Aplazable.**

Archivos:

- `ui/ChatView.java:110-111,130-131,400-445`
- `data/repository/ChatRepository.java:173-182`
- `core/AppSession.java:31-39`

**Escenario concreto**

1. La primera carga del historial falla por una interrupción de red.
2. Se muestra el error y `loadFailed` pasa a `true`.
3. En el siguiente intento la red funciona, pero el servidor devuelve un 401 y la renovación fracasa.
4. El código vuelve a entrar en el tratamiento del error. Como `loadFailed` continúa siendo `true`, no llama a `onStatus`.
5. Los siguientes intentos encuentran la sesión vacía y `requireFamily()` devuelve correctamente 401. El aviso continúa suprimido.

La familia puede quedarse con el diagnóstico anterior de conexión cuando lo que necesita es volver a entrar.

**Origen.** El reintento automático y la supresión mediante `loadFailed` se incorporan en el rango de esta tarea. La corrección de H239 permite transmitir el aviso, pero en este recorrido se descarta antes de llegar al filtro corregido.

**Propuesta mínima.** Suprimir los errores consecutivos equivalentes y comunicar el cambio a sesión caducada una vez. Suspender los reintentos del historial mientras no haya sesión.

## 2. Dictamen sobre la ronda anterior

| Hallazgo | Dictamen | Comprobación |
|---|---|---|
| R271 / H238 | Corregido en los escenarios originales | `showLoginIfOut()` evita sustituir un formulario pendiente o una sesión posterior válida. `open()` rechaza intentos sustituidos. Persiste la variante R275. |
| R272 | Parcialmente corregido | `LoginView` comprueba la vigencia de `who` y recupera los controles. El selector resuelve la respuesta satisfactoria tardía. Quedan R274 y R277. |
| R273 | Corregido | `resetEmailError(ex, changesEmail)` diferencia el 400 cuando también cambia el correo. |
| H239 | Corregido el filtro original | Chat y perfil admiten errores tras caducar la sesión mientras sigan abiertos. `requireFamily()` devuelve 401 sin sesión. Quedan R276 y R278. |
| H240 | Corregido | Cambiar efectivamente la dirección obliga a cerrar las vistas y volver a la entrada incluso con la sesión caducada. |
| H241 | Corregido | `markSectionSeen` conserva el ámbito de quien vio la sección. El relevo delimita las lecturas pendientes y se corrige el caso de recuperación con cambio de correo. |

### Estado de `startEntry`, `open` y `clear`

En los recorridos normales examinados, la gestión de identidad es coherente.

- `startEntry()` limpia la sesión e invalida el intento anterior antes de elegir servidor.
- `open()` exige la identidad exacta del intento vigente y lo consume al abrir.
- `clear()` invalida tanto la cuenta como el intento.
- `clear(scope)` no cierra una cuenta posterior.
- `setProfile(who, ...)` evita que la respuesta anterior escriba el perfil de quien haya entrado después.

No he encontrado un orden de respuestas que permita instalar los tokens de un intento ya sustituido mediante estos métodos.

La reserva importante es que **tener tokens instalados todavía no significa que la ventana principal esté preparada para utilizarse**, como demuestra R274.

## 3. Validación

### Ejecutada por Codex

- Lectura del relevo, registro, reglas operativas y tabla de modelos.
- Consulta de las tres colas con Node 24.24.0.
- Comprobación del commit revisado y de su base.
- Comparación de `diff-correccion.patch` con el diff de escritorio `0b98032..7e51daa`. Coinciden.
- Comparación de `diff-tarea.patch` con el diff de escritorio `d50196c..7e51daa`. Coinciden.
- Comprobación de que `4684a17`, posterior al commit revisado, no modifica el escritorio.
- `git diff --check` del rango de escritorio sin incidencias.
- Cálculo del SHA-256 de la evidencia entregada y de la registrada. Ambos coinciden con la huella solicitada.
- Suma independiente de las 45 entradas de `tests.txt`.
- Revisión estática de autenticación, aislamiento, errores y concurrencia con `owasp-security` y `VibeSec-Skill`.

### Evidencia aportada

| Comprobación | Resultado |
|---|---|
| Pruebas registradas | 312 |
| Ejecutadas sin omisión | 311 |
| Omitidas | 1, en `TokenVaultTest` |
| Fallos | 0 |
| Errores | 0 |
| Perfil Maven de `evidencia.json` | Código de salida 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas en ejemplos de prueba |
| Bloqueantes del escaneo aportado | 0 |

Los resultados son coherentes entre el registro, la evidencia y los resúmenes proporcionados.

### Alcance real de las pruebas

- `AuthRepositoryTest.java:109-147` comprueba la protección de una sesión posterior, los intentos sustituidos, el consumo del intento vigente y la invalidación mediante `clear()`. Utiliza un cliente simulado. No comprueba la navegación de JavaFX.
- `AppSessionTest.java:178-188` distingue correctamente entre ausencia de familia y ausencia de sesión.
- `FamilyRepositoryHttpTest.java:175-200` comprueba que `markSectionSeen` conserva la familia original y que después de cambiar de cuenta no se envía la petición.
- `UserTextTest.java:66-73,112-120` cubre los motivos de error de recuperación con y sin cambio de correo.
- `ApiClientHttpTest.java:140-209` comprueba interrupciones durante las peticiones y la renovación. El propio montaje limpia la sesión antes de cambiar el servidor. No acredita por sí mismo que todos los recorridos de interfaz respeten ese orden.

Los **328 recorridos de ventanas y las 50 mutaciones** constan como validación comunicada por el implementador. No dispongo de sus programas ni de resultados individuales para comprobar su cobertura. No puedo confirmar que incluyan los escenarios R274 a R278.

### No ejecutada o incompleta

- Maven y Gradle, conforme al encargo.
- Compilación independiente.
- JavaFX y reproducción dinámica de los hallazgos.
- Servidor real e instalador.
- Reejecución de Semgrep y TruffleHog.
- `owasp-compliance-checker`, no disponible en esta sesión. No emito un PASS de cumplimiento OWASP.
- `--authorship` se intentó, pero terminó con `EPERM` al solicitar la creación del directorio temporal `recetas-merge-tree-XXXXXX`. La comprobación de autoría queda incompleta.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 4. Decisión de cierre

**Antes de aprobar:** corregir R274 y aportar una regresión que cubra el acceso mediante teclado durante la autenticación, tanto con respuesta satisfactoria como con caducidad.

**Aplazables:** R275, R276, R277 y R278. Mantengo R267 a R270 en la tarea prevista del menú lateral.

**Revisiones pendientes:** dictamen independiente de Google Antigravity sobre esta ronda y resolución de la plaza de Codex conforme a la gobernanza. Al agotarse la tercera ronda con cambios requeridos, corresponde `PENDIENTE_INTERVENCION_HUMANA`.

No recomiendo integrar este commit mientras siga abierto R274.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
