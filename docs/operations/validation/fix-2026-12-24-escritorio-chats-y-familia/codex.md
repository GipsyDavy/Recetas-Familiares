Commit: 8fa87466953dad94f1efdefc56af57cd8f86f7a0
Evidencia-SHA256: 9fa146461d534280f83d1f4cc6f399228655625ec8a9a02f88764c60619c0446
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: GPT-6 | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-24-escritorio-chats-y-familia`  
**Ronda:** 1 de 3.

He revisado el rango completo desde `d50196c98be84b53c01c9659f37d1678677b2f44`.

Los cuatro hallazgos anteriores quedan corregidos en sus escenarios originales. Identifico cuatro reservas funcionales aplazables. Ninguna impide aprobar mi ámbito de revisión.

**No emito dictamen sobre `AppSession.Scope`, `ApiClient.as` ni la renovación del token.** He consultado sus cambios para entender las llamadas y las pruebas, pero dejo su evaluación independiente a Google Antigravity, conforme al reparto solicitado.

## 1. Hallazgos

Las rutas de producción son relativas a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/`.

### R267 — Media — Un mensaje ya visto puede volver a contar como pendiente después de vaciar el chat

**Archivos afectados**

- `ui/ChatView.java:232-235,316-334,409-418,493-504,776-789`
- `ui/state/ChatLog.java:64-78,125-127`

**Escenario concreto**

1. El chat familiar está abierto y tiene historial cargado.
2. La persona solicita vaciarlo.
3. El servidor completa el vaciado.
4. Otro miembro envía un mensaje nuevo.
5. El aviso en tiempo real llega antes de que JavaFX procese la confirmación del vaciado.
6. El mensaje aparece en el chat abierto. `viewActive` es verdadero y, correctamente, no aumenta el contador.
7. La persona cambia de pantalla.
8. Llega la confirmación del vaciado y se ejecuta `log.emptied()`.
9. La recarga devuelve aquel mismo mensaje, que sigue siendo posterior al vaciado.
10. `newOnes()` lo considera nuevo porque `emptied()` ha eliminado el conocimiento anterior de su identificador.
11. `countUnread()` lo cuenta porque ahora el chat está oculto.

El contador muestra un mensaje pendiente que la persona ya había tenido a la vista.

No se duplica el contenido del historial. El contador vuelve a cero al entrar en el chat.

**Origen.** Introducido por la combinación de la recarga posterior al vaciado y la corrección de R264. El escenario original de R264 sí queda resuelto.

**Propuesta mínima**

Conservar los identificadores de los mensajes vistos mientras está pendiente la confirmación del vaciado y excluirlos del recuento al reconciliar la respuesta posterior.

Añadir una prueba que reproduzca ambos órdenes de llegada, con el chat visible y oculto durante cada fase.

**Aplazable.** Es un falso positivo del contador. No implica pérdida de mensajes ni cambio de destinatario.

### R268 — Media — Una transición pendiente de Apariencia puede cancelar la navegación al chat

**Archivo afectado**

- `ui/MainWindow.java:618-626,660-664,683-716,1196-1237`

**Escenario concreto**

1. Con las animaciones activadas, la persona cambia el tema desde Ajustes.
2. `applyThemeWithTransition()` inicia una transición de salida de 110 ms.
3. Antes de que termine, pulsa Chat familiar o Chat privado.
4. `navigateTo()` actualiza `activeView`, la selección lateral e inicia la transición de navegación de 180 ms.
5. Termina la transición del tema y llama a `refreshSettingsView()`.
6. Este método ejecuta `setCenterNow(settingsView)`, que detiene la transición de navegación pendiente.
7. No llega a ejecutarse `chatView.onShown()` o `conversationsView.refresh()`.

La ventana puede quedarse mostrando Ajustes mientras la barra lateral indica que está seleccionado el chat. En el familiar, el contador permanece pendiente porque el chat nunca llegó a mostrarse.

**Origen.** La transición independiente del tema ya existía. La cancelación de la navegación posterior deriva del nuevo uso de `setCenterNow()` en `refreshSettingsView()`.

La integración con el `HBox` de Ajustes es correcta en cuanto al tipo de componente y la construcción de sus apartados. La reserva afecta a la coordinación entre las dos animaciones.

**Propuesta mínima**

Aplicar el tema cuando termine su transición, pero reconstruir Ajustes únicamente si sigue siendo el destino vigente de la navegación.

Añadir un recorrido con cambio de tema seguido inmediatamente de navegación a cada chat, con animaciones activadas.

**Aplazable.** La navegación se recupera seleccionando de nuevo la pantalla. No encuentro pérdida de borradores en este recorrido.

### R269 — Baja — Los avisos en tiempo real pueden adelantar los reintentos de historial

**Archivos afectados**

- `ui/ChatView.java:396-403,429-451,493-514`
- `ui/PrivateChatView.java:295-303,324-346,387-399`
- `ui/state/ChatLog.java:143-146,175-183`

**Escenario concreto**

1. La primera consulta del historial falla mientras la conexión en tiempo real sigue funcionando.
2. La vista programa un reintento para dentro de diez segundos.
3. Antes de que transcurran, llega un mensaje.
4. Como todavía no hay una fecha `visibleFrom`, el mensaje queda en `held`.
5. `askIfNeeded()` comprueba `log.needsHistory()` y empieza inmediatamente otra consulta.
6. `loadInitialHistory()` detiene el temporizador anterior.
7. Si la consulta vuelve a fallar, el siguiente aviso puede repetir el recorrido.

Por tanto, el intervalo de diez segundos no constituye una espera mínima entre intentos fallidos. Con actividad frecuente pueden producirse más consultas de las previstas.

`log.startLoading()` sí evita dos cargas simultáneas. La reserva se refiere a consultas sucesivas.

**Origen.** Introducido por la combinación del mecanismo nuevo de mensajes retenidos y los reintentos automáticos.

**Propuesta mínima**

Hacer que `askIfNeeded()` respete el temporizador de reintento cuando ya haya una espera programada, siguiendo el criterio empleado por `askWho()` para resolver la identidad.

Mantener la carga inmediata cuando todavía no haya fallado una consulta.

**Aplazable.** Afecta al número de peticiones durante un fallo parcial del servicio. No he identificado pérdida de mensajes por este motivo.

### R270 — Baja — Una conversación privada oculta todavía puede reconstruir mensajes y descargar miniaturas

**Archivo afectado**

- `ui/PrivateChatView.java:245-263,387-399,431-441,477-487,703-713,739-742,809-823`

**Escenario concreto**

1. La persona envía una imagen en una conversación privada.
2. Antes de recibir la respuesta, navega a otra pantalla.
3. `close()` establece `open = false`, cancela la carga del historial y elimina la suscripción.
4. Conserva `conversationId` para poder volver a abrir la conversación.
5. Termina el envío de la imagen.
6. La continuación comprueba que coincide `targetConversation` con `conversationId`, pero no comprueba `open`.
7. `log.sent()` puede incorporar el mensaje y provocar `renderMessages()`.
8. La reconstrucción de las burbujas inicia descargas de miniaturas aunque la conversación esté oculta.

Un aviso ya entregado a `Platform.runLater()` antes de retirar la suscripción también puede alcanzar `onRealtimeMessage()` después de `close()`.

**Origen.** Comportamiento parcialmente anterior al rango. La versión base ya permitía procesar respuestas de envío tras ocultar la conversación. El nuevo estado `open` corrige las recargas de historial, pero todavía no cubre estas continuaciones.

El cierre definitivo mediante `shutdown()` sí elimina el identificador de conversación y los borradores. Distingo ese cierre de la navegación ordinaria.

**Propuesta mínima**

Mantener la reconciliación del borrador enviado y del estado de envío. Evitar la reconstrucción visual cuando `open` sea falso y descartar los avisos pendientes de una suscripción cerrada.

Al volver, `open()` ya solicita el historial.

**Aplazable.** Es trabajo innecesario en segundo plano. No he encontrado en este escenario que el mensaje se pinte en otra conversación.

## 2. Estado de R263 a R266

| Hallazgo anterior | Resultado | Evidencia estática |
|---|---|---|
| R263 — Etiqueta de rol desactualizada | Corregido | `FamilyMembersView.java:218-224,253` |
| R264 — Infrarrecuento tras vaciar cuando se adelanta el historial | Corregido en el escenario original, con la reserva R267 | `ChatLog.java:64-78,125-127` y `ChatView.java:411-418,783-787` |
| R265 — Consulta redundante al abrir desde Miembros durante la animación | Corregido | `ConversationsView.java:86-92,147-162,175-180` |
| R266 — Pérdida de la dirección sin guardar al cambiar entre Administrador y Propietario | Corregido | `MainWindow.java:240-260` |

### R263 — Rol en Miembros y Perfil

`FamilyMembersView.showRole()` actualiza conjuntamente la visibilidad de la barra de administración, la etiqueta del rol y el estado de los botones.

La carga de miembros reutiliza ese método. Además, obtiene el nombre mediante el identificador de la familia activa.

`ProfileView.showRole()` actualiza tanto el botón de cambio de fotografía familiar como el indicador del rol.

### R264 — Historial posterior al vaciado

`ChatLog.emptied()` distingue un vaciado confirmado de una apertura ordinaria. La primera recarga posterior puede devolver mensajes nuevos que todavía no hayan llegado por el socket.

`clear()` elimina esa condición al comenzar otra conversación.

La prueba `ChatLogTest.java:388` comprueba esta distinción. R267 requiere conservar información adicional sobre lo que se había visto antes de procesar la confirmación.

### R265 — Apertura desde Miembros

Si la respuesta llega mientras aparece Conversaciones, `openWith()` conserva la conversación y deja que `refresh()` solicite la lista.

Si la pantalla ya está visible, solicita la actualización necesaria para incorporar la conversación obtenida o creada.

La petición redundante descrita en la ronda anterior queda eliminada.

### R266 — Ajustes y cambios de rol

La reconstrucción de Ajustes depende ahora de un cambio efectivo en `isAdmin()`.

Un cambio entre Administrador y Propietario conserva el editor del servidor. Cuando cambian las capacidades administrativas, la reconstrucción vuelve a seleccionar el apartado vigente si permanece disponible y utiliza el primero en caso contrario.

No encuentro referencias funcionales residuales a la antigua estructura de pestañas en este recorrido.

## 3. Conversaciones, destinatarios y borradores

### Selección de la conversación

He seguido los recorridos de apertura desde Miembros, selección manual, actualización de la lista, salida de la pantalla y respuestas tardías.

Los mecanismos relevantes son:

- `ConversationsView.java:136-150` cierra la conversación anterior antes de solicitar otra.
- `ConversationsView.java:155-169` descarta la respuesta de una apertura sustituida.
- `ConversationsView.java:122-133` sincroniza la selección de la lista sin provocar otra apertura.
- `ConversationsView.java:190-205` invalida la apertura pendiente al abandonar la pantalla.
- `PrivateChatView.java:423-430,461-476` conserva el destinatario del envío iniciado.

No he identificado un recorrido dentro de estos cambios en el que seleccionar otra conversación redirija automáticamente un envío ya iniciado.

### Conservación de borradores

`PrivateChatView.java:265-285` utiliza el identificador de conversación y una identidad independiente para cada revisión del texto.

| Recorrido | Resultado del análisis |
|---|---|
| Escribir en A, abrir B y volver a A | Recupera el texto de A |
| Escribir textos distintos en A y B | Conserva cada texto en su conversación |
| Enviar en A y pasar a B antes de la respuesta | La respuesta de A no limpia el texto de B |
| Enviar en A y continuar escribiendo | La identidad nueva del borrador evita borrar la edición posterior |
| Enviar en A, pasar a B y regresar a A | La limpieza depende de la identidad del texto enviado |
| Fallar el envío | Se conserva el borrador |
| Cambiar el rol manteniendo cuenta y familia | Se conservan las instancias de los chats |
| Cambiar de cuenta, familia o servidor | Se descartan deliberadamente los borradores anteriores |

En el chat familiar, `ChatView.java:191-194,538-547,615-619` aplica el mismo criterio para evitar borrar texto escrito después de iniciar el envío.

No encuentro una reserva adicional que justifique bloquear por pérdida de borradores o transferencia de texto entre destinatarios.

## 4. Recuento de mensajes sin leer

En el chat familiar he comprobado estáticamente los siguientes criterios:

| Condición | Resultado |
|---|---|
| Primera carga ordinaria | Excluida del contador |
| Mensaje nuevo ajeno con el chat oculto | Se incorpora al contador |
| Mensaje propio | Excluido cuando se conoce la identidad |
| Identidad desconocida | Se conserva en `undecided` |
| Consulta de identidad en curso | No inicia otra simultánea |
| Fallo al resolver la identidad | Programa un reintento |
| Edición o borrado | No se considera un mensaje nuevo |
| Eliminación de un mensaje ya contado | Se retira mediante `forgetHiddenUnread()` |
| Aviso repetido del mismo identificador conocido | No añade otra unidad |
| Entrada efectiva en el chat | Limpia `unread` y `undecided` |
| Historial posterior al vaciado | Corregido con la reserva R267 |

No he encontrado otro recorrido concluyente, dentro del código cambiado, que deje permanentemente el contador familiar sin posibilidad de bajar.

El contador privado utiliza el mecanismo de avisos de `ChatRepository`, que ya existía. No atribuyo a esta tarea garantías adicionales sobre la entrega de esos avisos.

## 5. Cierre y actividad pendiente

La revisión distingue tres situaciones:

- **Chat familiar oculto.** Conserva intencionadamente la conexión para contar mensajes.
- **Conversación privada oculta.** Retira la suscripción, invalida la carga y detiene los reintentos. Permanece la reserva R270.
- **Cierre definitivo.** `MainWindow.closeChats()` llama a los dos cierres definitivos. Se invalidan las cargas, se detienen los temporizadores correspondientes y se descartan los borradores.

`ChatLog.stopLoading()` y la identidad de cada consulta permiten rechazar respuestas de historial antiguas.

La afirmación de que después del cierre no queda absolutamente ninguna operación en marcha sería demasiado amplia. Los trabajos HTTP iniciados previamente no se cancelan físicamente por el mero hecho de invalidar sus respuestas.

## 6. Validación ejecutada

### Identidad del rango y evidencia

He comprobado directamente:

- El identificador completo del commit base.
- El identificador completo del commit revisado.
- El SHA-256 de `.superpowers/revision-52/evidencia.json`.
- El SHA-256 del archivo de evidencia registrado en `docs/operations/validation/`.
- La correspondencia del commit, la base y las 27 rutas de escritorio con el registro.
- La ausencia de diferencias adicionales en escritorio entre el commit revisado y el árbol consultado.
- `git diff --check` sobre el rango solicitado, con código de salida 0.

El `HEAD` del worktree es `30ede3871c12e4e0c64c00b46e5da485260b0fbb`. Su diferencia respecto al commit revisado se limita al registro, el relevo y la incorporación de la evidencia.

### Pruebas aportadas

He sumado independientemente las 45 entradas individuales de `tests.txt`.

| Resultado | Cantidad |
|---|---:|
| Pruebas contabilizadas | 294 |
| Ejecutadas sin fallo | 293 |
| Omitidas | 1 |
| Fallos | 0 |
| Errores | 0 |

La omisión corresponde a `TokenVaultTest`.

La evidencia JSON registra el perfil `desktop`, el comando de Maven, un código de salida 0 y una duración de 7.675 ms.

He revisado el alcance de las pruebas modificadas, especialmente:

- `ChatLogTest`, con 31 pruebas.
- `ChatRepositoryHttpTest`.
- `PrivateChatRepositoryHttpTest`.
- `UserRepositoryHttpTest`.
- `ApiClientHttpTest`.
- `ServerConfigTest`.
- `UserTextTest`.
- `StylesTest`.

`StylesTest.screensDoNotShowExceptionMessages()` elimina las excepciones anteriores para las tres pantallas pendientes. Comprueba textualmente la presencia de `.getMessage()` en los archivos examinados, con la excepción de `UserText.java`. Su alcance es el de una comprobación estática concreta.

Las pruebas de `ChatLog` acreditan el comportamiento del registro aislado. No cubren por sí solas el orden completo de las continuaciones de JavaFX, el estado de visibilidad y los temporizadores de las vistas.

### Escaneo aportado

`scan.txt` informa de:

- Semgrep con cero hallazgos.
- TruffleHog con tres coincidencias sin verificar sobre direcciones de ejemplo.
- Cero hallazgos bloqueantes.

He leído el resultado aportado. No he repetido el escaneo ni emito una certificación independiente de cumplimiento OWASP.

### Gobernanza

He consultado las tres colas con Node `v24.24.0`.

El registro mantiene la tarea en `VALIDADA`, con las revisiones de Codex y Google Antigravity pendientes.

El validador `--authorship` no pudo terminar. El entorno rechazó la creación de su directorio temporal mediante `EPERM` en `mkdtemp`.

**No declaro superada esa comprobación.** El impedimento observado pertenece al entorno de solo lectura y no constituye evidencia de un defecto del registro.

## 7. Validación no ejecutada

| Comprobación | Estado |
|---|---|
| Maven y compilación del escritorio | No ejecutados por instrucción expresa |
| Gradle | No ejecutado por instrucción expresa |
| Ventana principal JavaFX, 204 comprobaciones | Resultado comunicado, sin reproducción independiente |
| Vistas de miembros y chats, 68 comprobaciones | Resultado comunicado, sin reproducción independiente |
| 300.000 secuencias aleatorias de `ChatLog` | Resultado comunicado, sin reproducción independiente |
| 21 errores introducidos deliberadamente | Resultado comunicado, sin reproducción independiente |
| Servidor real | No probado |
| Instalador | No probado |
| Semgrep y TruffleHog | Informes consultados, sin nueva ejecución |
| Validador de autoría | Intentado, bloqueado por `EPERM` |
| Gate de integración | No ejecutado |

Los hallazgos R267 a R270 proceden del seguimiento estático de las ramas y del orden de las operaciones asíncronas. No afirmo haberlos reproducido mediante ejecución.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 8. Decisión y pendientes

| Hallazgo | Severidad | Decisión |
|---|---|---|
| R267 — Mensaje visto que vuelve a contar tras vaciar | Media | Aplazable |
| R268 — Transición de Ajustes que cancela la navegación | Media | Aplazable |
| R269 — Reintentos de historial adelantados | Baja | Aplazable |
| R270 — Reconstrucción privada después de ocultar | Baja | Aplazable |

**Bloqueantes de mi revisión: ninguno.**

Priorizaría R267 y R268 en una tarea posterior, incorporando pruebas reproducibles que controlen expresamente el orden de las respuestas y las animaciones.

**Revisiones pendientes**

- Claude Code debe registrar este dictamen de Codex para la ronda 1.
- Google Antigravity debe emitir su revisión independiente del rango completo, incluido el dictamen expreso sobre cuenta, familia, renovación del token y persistencia tardía del rol.

> **[Agente: Codex | Modelo: GPT-6 | Esfuerzo: DESCONOCIDO | Nivel: H]**

**Cierre.** Dictamen favorable con reservas para el ámbito asignado a Codex. La aprobación global de la tarea H queda pendiente de la segunda revisión independiente y de las comprobaciones de gobernanza correspondientes. No autorizo ni realizo la integración en `main`.
