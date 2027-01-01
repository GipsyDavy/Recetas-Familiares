Commit: 456298cafe15f276eb1461197eb44c2e64450885
Evidencia-SHA256: 9d5d72f9a17e44ef29033104196889dec38c5444af7acc58912323b24934be48
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2027-01-01-chat-sin-bucle` · Ronda 1 de 3.

La espera progresiva está correctamente planteada en ambas aplicaciones. Sin embargo, quedan recorridos en los que se vuelve a intentar indefinidamente, se aplica una respuesta desactualizada o se pierde un borrador. Considero necesarios los cambios R417 a R421 antes de aprobar.

Los escenarios siguientes proceden de la lectura del código. No los he ejecutado.

## Hallazgos que impiden aprobar

### R417 — Bloqueante — Android permite volver a abrir el chat de una familia de la que se ha expulsado al usuario

**Archivos:** `RecetasViewModel.kt:524-543,1599-1605,1928-1940,2187-2198`, `RecetasApp.kt:428-432,469-475,755-759`, `ChatRepository.kt:101-111`.

**Escenario:**

1. La persona está en A, su única familia.
2. Recibe el cierre 1008. La consulta devuelve una lista vacía.
3. `leaveFamily()` desconecta los sockets, pero conserva `sessionStore.familyId` con el identificador de A.
4. La persona entra en Familia y pulsa Chat familiar.
5. `openChat()` acepta el identificador conservado y crea otro socket. Este no recibe el callback `onRejected`.
6. El servidor rechaza las suscripciones. El socket vuelve a intentarlo indefinidamente, hasta cada 30 segundos. También queda activo el sondeo REST cada 15 segundos.

Hay otra consecuencia si el chat ya estaba abierto. Como `activeFamilyId` no cambia, Compose conserva `chatOpen`. El aviso de que ya no hay familia queda esperando a que se cierre la pantalla. Si vuelve a entrar en A sin salir de ella, `enterFamily()` recupera el socket de avisos, pero `DisposableEffect(Unit)` del chat visible no se vuelve a ejecutar.

**Origen:** la conservación del identificador y las aperturas independientes son anteriores. El nuevo tratamiento de la ausencia de familia no impide que esas rutas deshagan el cierre que acaba de realizar.

**Propuesta mínima:** hacer observable la ausencia confirmada de familia e impedir que `startChatBadge()`, `openChat()` y `openPrivateChat()` abran conexiones mientras dure. Cerrar también la navegación del chat cuando se confirme esa ausencia. Al recuperar una familia, restaurar una sola vez las conexiones correspondientes.

Añadir una prueba que intente abrir el chat tras recibir la lista vacía y otra que compruebe la vuelta a la misma familia con la pantalla de chat inicialmente abierta.

### R418 — Alta — Android acepta respuestas antiguas de familias que pueden cerrar el chat recuperado

**Archivo:** `RecetasViewModel.kt:499-532,1602-1624`.

**Escenario:**

1. El primer rechazo inicia la consulta F1. El servidor obtiene una lista vacía, pero la respuesta tarda.
2. El socket vuelve a conectar y recibe otro rechazo. Se inicia F2.
3. La persona vuelve a pertenecer a A. F2 devuelve A y se procesa correctamente.
4. Llega F1 con la lista vacía anterior.
5. La cuenta sigue siendo la misma, por lo que supera la única comprobación de la respuesta.
6. Se ejecuta `leaveFamily()` y se cierran los chats de una persona que ya pertenece a A.

No queda un socket de avisos que provoque otra comprobación. La recuperación depende de una consulta posterior iniciada por otra acción.

La comprobación `whileOpen` protege el comienzo de la consulta. No protege su resultado una vez suspendida la llamada HTTP.

**Origen:** la falta de ordenación de respuestas es anterior. El cambio introduce una nueva fuente de consultas concurrentes y hace que una respuesta vacía cierre todos los chats.

**Propuesta mínima:** numerar las consultas y descartar respuestas anteriores a la última ya aplicada, incorporando también la identidad de la familia o conexión que motivó la consulta cuando proceda. El escritorio ya utiliza un criterio semejante con `familiesAsked` y `familiesShown`.

Probar las dos órdenes de respuesta con `CompletableDeferred`, incluyendo un cambio manual de familia mientras espera la consulta del rechazo.

### R419 — Alta — Escritorio sigue reconectando mientras un diálogo aplaza el cambio de familia

**Archivo:** `MainWindow.java:233,392-430,447-455`.

**Escenario:**

1. La persona está en A y tiene abierto un formulario modal.
2. Es expulsada de A, pero conserva B.
3. El servidor cierra el socket y la consulta devuelve únicamente B.
4. `showFamilies()` aplaza `switchActiveFamily()` mediante `afterDialog()`.
5. Mientras el diálogo permanece abierto, el socket de A continúa reconectando. Cada rechazo vuelve a consultar las familias y puede registrar otro listener de cierre del diálogo.
6. Si el formulario queda abierto durante horas, continúan los intentos y las consultas durante ese tiempo.

La comprobación de `familiesShown` evita aplicar numerosas respuestas antiguas al cerrar el diálogo, pero no evita el trabajo previo.

**Origen:** el aplazamiento de la navegación es anterior. La nueva consulta automática tras cada rechazo introduce este recorrido repetido.

**Propuesta mínima:** cuando la respuesta válida confirme que A ha desaparecido, detener inmediatamente su conexión y sus reintentos. Mantener aplazado únicamente el cambio visual que podría destruir el formulario. Conservar una sola transición pendiente y resolverla con la respuesta vigente.

Ampliar `Arnes61.java` con el formulario abierto **antes de la expulsión**, dejando otra familia disponible y comprobando que se estabilizan tanto las conexiones como las consultas.

### R420 — Media — Ambas aplicaciones pueden avisar varias veces por la misma conexión

**Archivos:** `ChatSocket.kt:99-111,129-132,204-207`, `ChatSocket.java:191-209,282-285,363-368`.

**Escenario:**

Una conexión recibe dos tramas `ERROR` antes de finalizar el cierre, o recibe `ERROR` seguido de un cierre 1008. Cada evento ejecuta `reject()`.

El único filtro es `closedByClient`. La llamada a `webSocket.close()` después de `ERROR` no establece ese indicador. Por tanto, pueden iniciarse varias consultas de familias para la misma conexión.

Los dos analizadores admiten varias tramas STOMP en un mismo mensaje. No he comprobado que el servidor actual produzca esa combinación durante una expulsión normal.

**Origen:** introducido por este cambio.

**Propuesta mínima:** registrar que el rechazo ya se notificó para ese intento físico de conexión. Restablecer el indicador al iniciar el siguiente intento y asegurar que la comprobación y el marcado sean indivisibles frente a callbacks concurrentes.

Añadir pruebas de `ERROR + ERROR`, `ERROR + 1008` y una nueva conexión que sí debe poder volver a avisar.

### R421 — Alta — El cambio automático puede borrar mensajes que se estaban escribiendo

**Archivos:** `MainWindow.java:405-413,433-459`, `ChatView.java:256-270`, `PrivateChatView.java:259-262`, `RecetasApp.kt:428-432,521-533`, `ChatSheet.kt:188-193`.

**Escenario:**

- **Escritorio:** la persona escribe un mensaje sin enviarlo. La expulsión provoca una lista vacía. `closeChats()` termina en `ChatView.shutdown()`, que ejecuta `input.clear()`. En privado, `shutdown()` vacía también los borradores. Si queda otra familia, reconstruir la ventana produce el mismo resultado. El editor normal del chat no es un diálogo modal.
- **Android:** la persona escribe en A y la consulta devuelve B. El cambio de `activeFamilyId` desmonta el chat. El borrador está en un `remember` local y se pierde. La protección de salida mediante Atrás no interviene en ese cambio automático.

**Origen:** los métodos de destrucción y la gestión local del borrador son anteriores. Este cambio añade una causa automática de ejecución mientras la persona escribe y, en escritorio, el cierre adicional al quedarse sin familia.

**Propuesta mínima:** separar la desconexión inmediata del transporte de la destrucción del texto pendiente. Ofrecer conservar o copiar el borrador antes de descartarlo, vinculado exclusivamente a su sesión, familia y conversación originales. Nunca trasladarlo automáticamente al chat de la familia nueva. El cierre de sesión debe seguir eliminándolo.

Probar con texto pendiente en los chats familiar y privado, tanto al quedarse sin familia como al pasar a otra.

## Hallazgos que pueden tratarse posteriormente

### R422 — Media — Android puede omitir el aviso si la primera consulta ya devuelve una lista vacía

**Archivo:** `RecetasViewModel.kt:487,525-529`.

Si la persona fue expulsada mientras la aplicación estaba cerrada, al volver puede conservar el identificador de A en la sesión, pero `_familyInfo.value` empieza en `null`. Si la primera consulta devuelve una lista vacía, tampoco se genera «Ya no estás en ninguna familia».

**Origen:** introducido por la condición nueva del aviso.

**Propuesta mínima:** distinguir una familia previa conocida por la sesión de una ausencia de familia ya comunicada. Probar el arranque con identificador persistido y primera respuesta vacía.

### R423 — Media — El cierre de escritorio puede coincidir con una reconexión ya iniciada

**Archivo:** `ChatSocket.java:107-123,370-384`.

El trabajo programado puede comprobar `!closedByClient`, quedar interrumpido antes de entrar en `connect()`, y reanudarse después de que `disconnect()` haya cancelado el trabajo y cerrado el planificador. `connect()` vuelve a establecer `closedByClient = false` y puede crear una conexión adicional.

La cancelación con `cancel(false)` no garantiza detener una tarea que ya está ejecutándose.

**Origen:** anterior a este rango. `ReconnectDelay` no introduce la carrera. La nueva ruta de cierre automático también queda expuesta a ella.

**Propuesta mínima:** ejecutar la comprobación y el inicio de la reconexión bajo el mismo monitor que `disconnect()`, comprobando también que el planificador siga activo. Una prueba con barreras permitiría reproducir el orden exacto.

### R424 — Media — Android no desconecta el socket de avisos al destruir el ViewModel

**Archivo:** `RecetasViewModel.kt:1599-1625,1646-1659,2212-2216`.

`onCleared()` cierra el chat familiar y el privado, pero omite `stopChatBadge()`. Si se destruye el ViewModel conservando proceso y sesión, el socket de avisos puede seguir reconectando. Su nuevo callback utiliza un `viewModelScope` ya cancelado y no podrá aplicar la consulta de recuperación. Un ViewModel posterior puede abrir otra conexión.

Pasar simplemente a segundo plano no implica necesariamente la destrucción del ViewModel.

**Origen:** omisión anterior al cambio. El nuevo mecanismo de recuperación depende ahora de ese socket.

**Propuesta mínima:** llamar a `stopChatBadge()` desde `onCleared()` y comprobar que no quedan reconexiones pendientes tras destruir el propietario del ViewModel.

## Qué demuestran las pruebas

| Comportamiento | Evaluación |
|---|---|
| Espera de 2, 4, 8, 16 y 30 segundos | Cubierto en ambos clientes. |
| Reinicio después de 30 segundos y conservación a los 29 | Cubierto en ambos clientes. |
| Caída ordinaria sin aviso de rechazo | Cubierto. |
| Cierre 1008 y trama `ERROR` por separado | Cubierto. |
| Un solo aviso ante varios rechazos de la misma conexión | No demostrado. |
| Descartar avisos tras cierre local | Cubierto en recorridos secuenciales. |
| Respuestas HTTP de familias desordenadas en Android | No demostrado. |
| Cierre y reapertura del socket de avisos en Android | Cubierto. |
| Recuperación del chat visible y bloqueo de nuevas aperturas sin familia | No demostrado. |
| Cambio de familia con formulario modal ya abierto en escritorio | No demostrado. |
| Conservación del borrador durante la expulsión | No demostrado. |
| Carreras entre cierre, reconexión y destrucción del propietario | No demostrado. |

En particular:

- `ChatSocketReconnectTest.kt:87-97,138-146` utiliza un 1008 y un `ERROR` seguido de 1002 en conexiones distintas.
- `ChatRejectedTest.java:61-74` comprueba esos mismos casos por separado.
- `FamilyInViewTest.kt:188-208` demuestra la recuperación del socket de avisos. No abre simultáneamente el chat visible.
- `FamilyInViewTest.kt:643-666` comprueba una respuesta tardía después del cierre de sesión. No reproduce dos respuestas invertidas dentro de la misma cuenta.
- `Arnes61.java:38-45` abre el formulario al recuperar la misma familia, después de haber detenido las conexiones. No reproduce R419.

Las 34 mutaciones aportadas fueron detectadas según sus resultados. He cotejado los 17 nombres de cada script con las 34 entradas correspondientes. Ninguna demuestra los recorridos pendientes anteriores.

## Validación ejecutada

- Lectura del rango completo y de las dependencias relevantes de Android, escritorio y servidor.
- Comprobación de que `diff-tarea.patch` coincide con el diff de las rutas declaradas en la evidencia, normalizando finales de línea.
- Comprobación del contenido de las 24 fuentes Java y Kotlin adjuntas frente al commit revisado, normalizando finales de línea.
- Verificación de la huella SHA-256 de la evidencia adjunta y de la registrada en el repositorio. Coinciden con la solicitada.
- `git diff --check` sobre el rango solicitado, con salida 0.
- Recuento independiente de `tests.txt`.

| Plataforma | Pruebas registradas | Omitidas | Fallos | Errores |
|---|---:|---:|---:|---:|
| Android | 834 | 0 | 0 | 0 |
| Escritorio | 358 | 1 | 0 | 0 |

- Lectura del resultado de Semgrep y TruffleHog. Cero bloqueantes registrados y tres coincidencias no verificadas en ejemplos ajenos al cambio.
- Lectura del recorrido de expulsión y vuelta con servidor simulado. El archivo aportado contiene once líneas `BIEN`, incluida la comprobación inicial de `connectedAt`.
- Revisión manual de los controles de sesión, pertenencia familiar y tratamiento de errores aplicables a OWASP A01, A07 y A10. No he identificado una lectura cruzada de mensajes entre familias introducida por el diff.
- Consulta de las colas de revisión. Codex y Google Antigravity figuraban pendientes para esta tarea.

## Validación no ejecutada

- Gradle, Maven, compilaciones, mutaciones, arnés JavaFX y escáneres de seguridad. Se han revisado las evidencias aportadas sin repetir su ejecución.
- No he podido contrastar individualmente las 650 comprobaciones generales ni las repeticiones de `cuenta10` con una salida detallada en las entradas facilitadas.
- `--authorship` no pudo completar la comprobación porque el entorno rechazó la creación del directorio temporal `recetas-merge-tree-*` con `EPERM`.
- `owasp-compliance-checker` no está disponible en este entorno. No se declara cumplimiento automático.
- Sin expulsión contra servidor real, teléfono real, Android 15 o posterior, TalkBack, versión de publicación ni instalador.

No he modificado archivos, creado commits ni lanzado subagentes.

**Revisión pendiente:** Google Antigravity, ámbito de diseño y riesgo de esta misma tarea. Codex deberá revisar las correcciones y la evidencia actualizada en la siguiente ronda.

**Conclusión:** mantener la tarea sin aprobar hasta resolver R417–R421. R422–R424 pueden quedar registrados para seguimiento posterior. Las reservas anteriores asignadas al sprint 6.2 quedan fuera de este informe.
