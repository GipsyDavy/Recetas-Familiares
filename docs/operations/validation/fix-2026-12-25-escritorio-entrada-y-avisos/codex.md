Commit: 607c785f4324bdf1558f3ff310fc91f989c54f08
Evidencia-SHA256: 5ea1f8ec51dae117988a7e6516cdc9ab91ad3ddd1e5448577a6bf56cf89d0d8b
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-25-escritorio-entrada-y-avisos`  
**Ronda:** 2 de 3. Revisión independiente en solo lectura.

**Impide aprobar R285.** El cierre de sesión todavía permite dejar un diálogo con datos personales sobre la pantalla de entrada. R279 queda corregido. Los demás hallazgos de esta ronda son aplazables.

Los escenarios nuevos proceden del análisis estático del código. No los he reproducido ejecutando JavaFX.

Las rutas de escritorio son relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/`, salvo indicación expresa.

## 1. Hallazgos

### R285 — Alta — Un diálogo de edición de miembros puede conservar datos personales sobre la entrada tras cerrar sesión

**Impide aprobar.**

**Archivos afectados**

- `ui/MainWindow.java:348-351,909-916,160-171,523-533`
- `ui/FamilyMembersView.java:372-392,436-468`
- `data/repository/AuthRepository.java:79-85`

**Escenario concreto**

1. Una administradora abre Miembros y selecciona a otro miembro que puede gestionar.
2. Pulsa «Cerrar sesión». La respuesta del servidor tarda.
3. `doLogout()` cierra las vistas de chat y perfil y comienza la petición en segundo plano. Miembros sigue visible y operativo. Únicamente se deshabilita el botón de cerrar sesión.
4. Antes de recibir la respuesta, pulsa «Editar».
5. `canManage()` y `obstacle()` permiten continuar porque la sesión todavía existe. El diálogo se rellena con el nombre y el correo del miembro.
6. Llega la respuesta del cierre de sesión. `AuthRepository.logout()` limpia la sesión y JavaFX ejecuta `showLoginFrom(mine)`.
7. `showLogin()` instala la entrada, pero no cierra el diálogo de edición.

El diálogo tiene su propia ventana. `showAndWait()` permite que JavaFX siga procesando callbacks mientras permanece abierto. Sustituir el centro de `MainWindow` no lo retira.

Quien se encuentre delante del ordenador después del cierre puede ver el nombre y el correo del miembro anterior. No necesita iniciar sesión.

El `Scope` fijo protege la petición posterior de modificación frente a otra cuenta. No protege los datos que ya están visibles en ese diálogo.

**Origen.** La posibilidad de seguir utilizando la ventana mientras termina el cierre y el diálogo independiente ya existían en la base. El rango revisado modifica precisamente `doLogout()`, `showLogin()`, el cierre de vistas y la vigencia de las operaciones de Miembros. La protección introducida sigue incompleta en ese recorrido.

**Propuesta mínima.** Al comenzar el cierre, impedir que la estancia saliente abra nuevas pantallas o diálogos con datos personales. Al retirarla, cancelar los diálogos que le pertenezcan, sin ejecutar sus acciones de aceptación. Mantener la comprobación de `visit` para que una respuesta antigua nunca cierre ventanas de una estancia posterior.

Aplicar la misma garantía al retorno a la entrada después del borrado de cuenta.

No basta con esperar a que el usuario cierre el diálogo. Los datos deben dejar de estar visibles cuando termina la estancia.

**Regresión necesaria.** Aprovechar el bloqueo de la respuesta de logout que ya utiliza `recorridos/Cuenta.java:42-43`. Con Miembros seleccionado y un miembro editable, intentar abrir Editar durante la espera, liberar la respuesta y comprobar tanto el centro de la ventana como las ventanas independientes que siguen visibles. Verificar que no queda ningún formulario de la estancia anterior ni se envía una modificación.

### R286 — Media — La presencia almacenada antes del cambio de familia sobrevive al reinicio del repositorio

**Aplazable.**

**Archivos afectados**

- `data/repository/ChatRepository.java:35,56-67,79-83,255-259`
- `ui/FamilyMembersView.java:161-164,276,285-289`
- `core/AppContext.java:87-95`

**Escenario concreto**

1. En la familia A llega una presencia que incluye a Luis.
2. Luis pertenece también a B, pero no está conectado en B.
3. Se cambia a B y se abre Miembros.
4. `resetPrivateChatState()` limpia los contadores, la conversación activa y las novedades, pero conserva `lastOnlineUserIds`.
5. `FamilyMembersView.refresh()` aplica ese conjunto al pintar los miembros de B.
6. Si la consulta de presencia de B tarda o falla y todavía no ha llegado otro evento de presencia, Luis aparece conectado con información procedente de A.

También puede ocurrir al sustituir una cuenta por otra si comparten algún miembro.

`whileIn()` descarta las actualizaciones tardías de la conexión anterior, pero no elimina el último resultado que ya había aceptado.

**Origen.** El almacenamiento sin reinicio es anterior. La corrección de R282 protege los eventos entrantes, pero deja esta parte del estado compartido sin aislar.

**Propuesta mínima.** Vaciar `lastOnlineUserIds` dentro de `resetPrivateChatState()`, bajo el mismo cerrojo. Si se quiere evitar presentar una ausencia de información como desconexión, representar la presencia como desconocida hasta recibir el primer resultado vigente.

**Regresión necesaria.** En `ChatRepositoryHttpTest.java:126-145`, recibir primero una presencia válida y no vacía de A, comprobar que se almacenó, cambiar a B y comprobar que desapareció antes de enviar el evento tardío de A.

La prueba actual empieza con el conjunto vacío, por lo que puede pasar aunque el reinicio conserve una presencia anterior.

### R287 — Media — Una recarga fallida después del diálogo puede dejar activa una familia que ya no es válida

**Aplazable, con recuperación necesaria.**

**Archivos afectados**

- `ui/MainWindow.java:433-484,487-506`
- `recorridos/Cuenta3.java:48-50`

**Escenario concreto**

1. La sesión conserva la familia A, de la que la persona acaba de dejar de ser miembro.
2. Hay un formulario abierto.
3. La consulta del selector termina correctamente. Devuelve B como alternativa válida y A ya no figura en la lista.
4. `afterDialog(this::reloadFamilyChoices)` aplaza el cambio. El método retorna antes de instalar las opciones obtenidas.
5. Se cierra el formulario.
6. La segunda consulta de familias falla por un problema de red.
7. El manejador de error deshabilita el selector. La sesión sigue conservando A y la ventana continúa asociada a ella.

La primera respuesta ya permitía conocer que A no era válida. Al descartarla y depender exclusivamente de una segunda petición, se pierde esa posibilidad de recuperación.

No existe en ese selector una acción directa para reintentar después del fallo.

**Origen.** La posibilidad de una consulta fallida era anterior. La dependencia de una segunda consulta después de haber recibido correctamente una alternativa válida la introduce esta ronda.

**Propuesta mínima.** Conservar la información de que la familia activa dejó de ser válida. Al cerrar el diálogo, comprobar que siguen vigentes la estancia, la familia y el selector que solicitaron el cambio. Si falla la recarga, ofrecer un reintento accesible y evitar presentar A como una familia operativa.

La alternativa obtenida anteriormente puede utilizarse si sigue siendo válida para esa misma estancia y no existe una respuesta posterior que la contradiga.

**Regresión necesaria.** Repetir el recorrido del formulario haciendo que la primera consulta devuelva B y la segunda falle. Comprobar que se conserva una vía de recuperación sin cerrar y volver a abrir la sesión.

El recorrido aportado demuestra el caso favorable de las dos consultas satisfactorias.

### R288 — Baja — La comprobación manual de actualizaciones aún puede abrir un aviso de la estancia anterior

**Aplazable.**

**Archivos afectados**

- `ui/MainWindow.java:1535-1546`
- `ui/UpdateNotificationService.java:74-94,103-124,154-159`

**Escenario concreto**

1. Una persona pulsa «Buscar actualizaciones».
2. Sale de la aplicación a la pantalla de entrada o cambia de servidor antes de recibir la respuesta.
3. Se recibe una respuesta que anuncia una versión superior.
4. El callback de `MainWindow` descarta correctamente la escritura en la barra de estado por haber cambiado `visit`.
5. A continuación, `UpdateNotificationService.checkNow()` llama directamente a `show(desktop, owner)`.
6. El `Stage` principal sigue visible, por lo que aparece una ventana independiente con la versión y el enlace de descarga proporcionados por el servidor anterior.

El aviso permanece hasta que se interactúa con él.

**Origen.** La apertura directa del aviso ya existía. Esta ronda protege la barra de estado de la comprobación manual, pero no la apertura de su ventana independiente.

No contiene información familiar. El efecto es más relevante si entretanto se ha cambiado de servidor, porque el enlace sigue perteneciendo a la respuesta anterior.

**Propuesta mínima.** Hacer que la comprobación manual verifique la vigencia de la estancia y del servidor también antes de abrir el aviso. Mantener independiente la comprobación pública automática de arranque, que tiene expresamente permitido avisar en la entrada.

**Regresión necesaria.** Retener la respuesta de una búsqueda manual, cambiar de estancia o servidor y devolver una versión superior. Comprobar que no aparece la ventana de descarga antigua.

### R289 — Baja — El contador privado puede incluir novedades de otra familia recibidas por la conexión vigente

**Aplazable. Limitación anterior del diseño.**

**Archivos afectados**

- `api/ChatSocket.java:95,242-247,268-269`
- `data/repository/ChatRepository.java:113-119,255-259,282-285`
- `ui/MainWindow.java:883-893`
- `backend/src/main/java/org/gipsybuho/recetasfamiliares/dm/PrivateConversationRealtimePublisher.java:30-39` — dependencia consultada, sin cambios.

**Escenario concreto**

1. Una persona pertenece a A y B y tiene abierta B.
2. Recibe un mensaje privado correspondiente a una conversación de A.
3. El servidor publica el aviso en `/topic/users/{userId}/inbox`, que es una bandeja de usuario.
4. La conexión vigente de B está suscrita a ese destino.
5. `whileIn()` acepta correctamente el evento porque la conexión pertenece al ámbito vigente de B.
6. `handleInboxPing()` incrementa el contador y la barra lateral suma todas las conversaciones recibidas.
7. Al abrir la bandeja de B, puede no existir ninguna conversación que explique el aviso, porque la lista REST sí está filtrada por familia.

Esto no permite leer el mensaje de otra familia desde la bandeja de B ni expone mensajes de otra cuenta. Sí permite que un aviso de A aparezca en B.

**Origen.** El destino por usuario y el formato del aviso son anteriores. No es una regresión de `whileIn()` ni una razón para modificar el contrato en esta tarea.

**Propuesta mínima.** En la tarea que rehaga la navegación y la bandeja, decidir si el contador es global para la persona o específico de la familia. Si debe ser familiar, contar únicamente las conversaciones confirmadas para la familia activa y resolver las desconocidas mediante una actualización de la lista.

## 2. Resultado de los hallazgos anteriores

| Hallazgo | Resultado de la ronda 2 |
|---|---|
| R279 | **Corregido.** Se retira inmediatamente el centro anterior y las operaciones de administración conservan el ámbito de su vista. |
| R280 | **Corregido.** La comprobación de identidad y la actualización de familia y rol se realizan dentro de `AppSession.switchFamily()`. Se respeta el resultado negativo. |
| R281 | **Corregido.** La transición de tema comprueba la estancia antes de actualizar la barra y reconstruir Ajustes. |
| R282 | **Corregido en el escenario original.** Se protegen los eventos de conexiones anteriores y su aplicación diferida en JavaFX. Quedan R286 y R289. |
| R283 | **Corregido.** El callback satisfactorio de Miembros termina el estado de carga e informa de la sesión caducada. |
| R284 | **Corregido en ambos historiales.** El motivo mostrado cuando ya no existe sesión tiene prioridad sobre el error de red anterior. |
| H244 | **Corregido para la barra de estado y la navegación.** Queda R288 para la ventana independiente de actualización manual. |
| H245 | **Corregido.** Comparte solución con R283. |

### Matiz sobre R279

El cambio cumple el objetivo de impedir una expulsión, cambio de rol o alta en la familia equivocada.

El recorrido `Cuenta3.java:21-26` conserva la referencia al botón retirado, lo activa mediante `fire()` y comprueba que no hay modificaciones dirigidas a `f-2`.

No demuestra que el control retirado sea incapaz de abrir un diálogo o enviar una operación a su familia original. Filtra expresamente las peticiones dirigidas a la familia nueva. Esta distinción importa al interpretar el resultado, aunque no invalida el cierre del defecto original.

## 3. Coherencia entre `visit` y `AppSession.Scope`

La separación de responsabilidades es adecuada.

| Situación | `visit` | `Scope` | Resultado |
|---|---|---|---|
| Entrada antes de autenticar | Ausente | Sin cuenta | Correcto. |
| Tokens instalados mientras termina la entrada | Ausente | Cuenta nueva | Correcto. Los atajos todavía están bloqueados. |
| Ventana principal | Presente | Cuenta y familia vigentes | Correcto. |
| Cambio de familia | Se conserva | Cambia la familia | Correcto. Permite completar operaciones de cuenta pendientes. |
| Caducidad con la ventana abierta | Se conserva | Sin cuenta | Correcto para informar y permitir salir. |
| Cierre de sesión en curso | Se conserva | Puede seguir vigente | **Incompleto por R285.** |
| Entrada tras cerrar sesión | Ausente | Sin cuenta | Correcto para el centro y la barra principal. Quedan los diálogos independientes. |

`AppSession.isCurrent(scope)` comprueba la identidad de la entrada, no la igualdad de familia. Es coherente con las operaciones que deben sobrevivir al cambio de familia y con el envío de operaciones al ámbito original mediante `api.as(scope)`.

`Scope.equals()` tampoco identifica una conexión individual. Una vuelta A → B → A dentro de la misma entrada recupera un ámbito igual al inicial. Las pruebas aportadas no demuestran la invalidación de todas las generaciones anteriores de conexión. No he encontrado evidencia suficiente de una modificación entre familias derivada de ese caso para registrarlo como otro bloqueante.

## 4. Concurrencia y pérdida de eventos

### `switchFamily()` y `whileIn()`

No he identificado un interbloqueo entre ambos en las rutas revisadas.

- `ChatRepository.whileIn()` adquiere el cerrojo del repositorio y consulta `session.scope()`.
- `AppContext.switchActiveFamily()` llama primero a `session.switchFamily()`.
- El cerrojo de `AppSession` queda liberado antes de que `clearFamilyScopedCaches()` llame a `resetPrivateChatState()`.

No se mantiene simultáneamente el cerrojo de sesión mientras se espera al del repositorio en esa ruta.

El cerrojo compartido de `whileIn()` y `resetPrivateChatState()` resuelve correctamente la carrera entre aceptar un evento antiguo y reiniciar los contadores. El segundo control en JavaFX evita aplicar posteriormente el resultado en otro ámbito.

La excepción identificada es la presencia almacenada, descrita en R286.

### Alcance de la atomicidad

`switchFamily()` garantiza la exclusión frente a `clear()`, `scope()` y los demás métodos sincronizados de sesión. Los getters individuales de familia y rol siguen leyendo campos `volatile` por separado.

Por tanto, la garantía comprobada corresponde a la operación sincronizada y a sus consumidores sincronizados. No afirmo que dos lecturas independientes de getters constituyan una instantánea atómica. No he encontrado en el cambio un recorrido concreto que convierta esa diferencia en una operación de administración sobre otra familia.

## 5. Validación ejecutada

### Comprobaciones propias

- Consultados el relevo, el registro, la tabla de modelos y las colas de revisión.
- Contrastados los cambios del rango completo y los de la corrección `85d4ef2..607c785`.
- Comprobado que el código de escritorio de `HEAD` coincide con el del commit revisado.
- Confirmado que `6f6462f` y `85d4ef2` tienen el mismo árbol de escritorio, `230bbf9fa4a930a18ac910b6154ea180699d1dd5`. La diferencia entre ambos árboles completos se limita al registro de gobernanza.
- Verificado el SHA-256 de `evidencia.json` y del archivo de evidencia registrado. Ambos coinciden con la huella solicitada.
- Revisados los manejadores de sesión, familia, chat, presencia, transiciones, diálogos y actualizaciones, junto con sus dependencias directas pertinentes.
- Contrastados los destinos de presencia y bandeja privada con el código del servidor, exclusivamente como lectura del contrato existente.
- `git diff --check` del escritorio sin errores observados.
- Revisión manual de aislamiento y ciclo de sesión siguiendo `owasp-security` y `VibeSec`. No constituye una certificación completa de cumplimiento OWASP.

### Evidencia aportada y contrastada

| Evidencia | Resultado comprobado |
|---|---|
| `tests.txt` | 45 clases, 316 pruebas contabilizadas, una omitida en `TokenVaultTest`, cero fallos y errores. |
| `evidencia.json` | Perfil `desktop`, comando Maven de pruebas, código de salida 0 y commit correcto. |
| `recorridos/antes.txt` | Contiene fallos anteriores de R279, R281, R282, R283, R284, H244 y del cambio automático con formulario abierto. |
| `recorridos/despues.txt` | 382 líneas `BIEN`, ninguna línea `MAL`. |
| `recorridos/mutaciones.mjs` | 80 definiciones de mutaciones. |
| `recorridos/mutaciones.txt` | 80 identificadores distintos registrados como detectados. |
| `scan.txt` | Semgrep sin hallazgos. TruffleHog con tres URI de prueba no verificadas y sin bloqueantes registrados. |

Los recorridos de `Cuenta3.java` utilizan un `Stage` de JavaFX y activan las animaciones. La ventana se mantiene transparente y fuera de pantalla. Las comprobaciones inspeccionan controles y estado programáticamente. Son evidencia útil de comportamiento de JavaFX, sin equivaler a una inspección visual manual.

### Límites de la evidencia

- La comprobación de R280 en `Cuenta3.java:33` limpia la sesión antes de invocar el cambio. Ya figura como favorable en `antes.txt`. No reproduce por sí sola la carrera concurrente original. La implementación sincronizada y el test de `AppSession` aportan la evidencia adicional.
- `Cuenta3.java:40-42` prueba principalmente los callbacks puestos en cola. El test de `ChatRepositoryHttpTest` aporta la comprobación complementaria mediante WebSocket simulado.
- El recorrido del formulario comprueba que la familia se conserva mientras está abierto y cambia al cerrarlo. No guarda una receta ni provoca el fallo de la segunda consulta.
- `Cuenta3.java:51-52` captura `Throwable`, imprime la excepción y termina con `System.exit(0)`. El código de salida del recorrido, por sí solo, no acredita que se hayan alcanzado todas sus comprobaciones. Conviene devolver un código distinto de cero ante una excepción inesperada.
- Las 68 comprobaciones adicionales de vistas y las 300 000 secuencias contra el servidor modelo constan en el relevo. No he localizado en las entradas suministradas un registro separado que permita verificar de manera independiente esas dos cifras sobre este commit. No las contabilizo como verificadas por mí.

## 6. Validación no ejecutada

- Maven, Gradle, compilación y pruebas de escritorio, por instrucción expresa.
- Recorridos JavaFX y mutaciones.
- Reproducción dinámica de R285–R289.
- Servidor real, instalador y publicación.
- Semgrep y TruffleHog independientes. He revisado sus resultados aportados.
- Validación completa de autoría. `--authorship` terminó con código 1 por `EPERM` al intentar crear el directorio temporal `recetas-merge-tree-*` en el entorno de solo lectura. No atribuyo ese fallo al registro del proyecto.
- Gate de integración.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Decisión para la ronda 3

**Corregir R285 y aportar una regresión que compruebe las ventanas independientes además de la pantalla central.**

R286–R289 pueden registrarse para una tarea posterior. No condiciono la aprobación a modificar el servidor, cambiar contratos, resolver R267–R270 ni extender el alcance a los repositorios expresamente aplazados.

La corrección de R279 es válida. El motivo de solicitar cambios en esta ronda es que todavía existe un recorrido de salida en el que los datos personales de Miembros pueden permanecer visibles después de instalar la entrada.

**Revisión pendiente:** Google Antigravity, ronda 2, ámbito de diseño, riesgo y aislamiento.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
