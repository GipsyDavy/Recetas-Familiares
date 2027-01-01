Commit: abe9fb149a5033894f17fd92ba6cd7d94cd0b1bc
Evidencia-SHA256: ce44f9325f9017c4fedc14363225fb7db7ae414d1fbc3659671981cc9cbcbfe4
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2027-01-01-chat-sin-bucle` · Ronda 3 de 3.

**Rango revisado** `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..abe9fb149a5033894f17fd92ba6cd7d94cd0b1bc`.

Las correcciones resuelven los escenarios concretos de R425 a R431. La espera progresiva, el cierre durante una apertura pendiente y la recuperación rápida de la misma familia están correctamente encaminados.

Quedan dos recorridos que impiden aprobar el rango completo. Uno permite mantener indefinidamente una conexión rechazada en escritorio y otro puede perder una edición durante la expulsión.

**R432 y R433 impiden aprobar. R434 y R435 pueden tratarse posteriormente.**

Los escenarios nuevos proceden del análisis estático del código y sus dependencias. No los he reproducido ejecutando las aplicaciones.

## Hallazgos que impiden aprobar

### R432 — Alta — El escritorio puede reconectar indefinidamente con una suscripción de bandeja inválida

**Archivos** `ChatView.java:231-248,370-395`, `ChatRepository.java:279-305`, `ChatSocket.java:48,97,249-254,285-289,366-390`, `MainWindow.java:235,404-412`.

**Contrato del servidor** `ChatStompAuthChannelInterceptor.java:150-158`.

**Escenario**

1. La aplicación arranca con una sesión persistida válida que conserva la familia A, pero todavía carece de identificador de usuario. Este caso está contemplado expresamente en `UserRepository.java:19-24`.
2. `ensureUserIdThen()` intenta recuperar el identificador mediante `/users/me`. La primera petición falla por una interrupción de red.
3. La continuación ejecuta igualmente `openRealtime()`, porque la vista sigue perteneciendo a A y `expelled` es falso.
4. El repositorio construye el socket con `session.getUserId()` nulo. Su destino de bandeja queda fijado como `/topic/users/null/inbox`.
5. Al recuperarse la red, el servidor admite la conexión, pero rechaza esa suscripción porque el identificador del destino no coincide con el usuario autenticado.
6. El nuevo manejador de rechazo consulta las familias. La respuesta confirma A, por lo que `showFamilies()` conserva la vista y su socket.
7. La reconexión reutiliza el mismo objeto y el mismo destino inválido. Aunque posteriormente se recupere el identificador, `inboxTopic` es un campo `final`.

La espera llega a 30 segundos, pero el rechazo y la consulta de familias pueden repetirse indefinidamente. La persona sigue perteneciendo a la familia y no recupera una conexión estable.

**Origen.** La construcción del socket sin identificador y la conservación del destino son anteriores a la tarea. Esta tarea añade la consulta de familias en cada rechazo y deja ese ciclo sin una salida efectiva en el propio recorrido que modifica.

**Propuesta mínima.** No abrir el socket con un identificador nulo o vacío. Reintentar la resolución de identidad con espera controlada mientras la vista y la sesión sigan vigentes. Al obtener el identificador, abrir una única conexión. La expulsión, el cambio de cuenta y el cierre local deben cancelar también ese intento.

Añadir al arnés una primera respuesta fallida de `/users/me`, seguida de una válida, y hacer que el servidor simulado compruebe el destinatario de la bandeja. Verificar que se recupera una sola conexión estable y cesan las consultas provocadas por el rechazo.

`Arnes72.java:27,43-52` comprueba una respuesta retenida que finalmente tiene éxito después de la expulsión. No reproduce este fallo transitorio con permanencia en la familia.

### R433 — Alta — Guardar una edición durante la expulsión puede perder el texto en escritorio

**Archivos** `MainWindow.java:406-423,434-469,473-484`, `ChatView.java:257-268,627-679`, `PrivateChatView.java:267-279,515-569`.

**Contrato del servidor** `ChatService.java:185-191,285-288`, `PrivateChatService.java:226-232,358-366`.

**Escenario**

1. La persona abre «Editar mensaje» en el chat familiar o privado y modifica el contenido.
2. Se confirma la expulsión mientras el diálogo permanece abierto. `showFamilies()` desconecta los chats y aplaza la transición mediante `afterDialog()`.
3. La persona pulsa Guardar. El diálogo se cierra y entrega el contenido a `editMessage()`.
4. La edición familiar comprueba `closed`, pero todavía puede ser falso durante la transición. La privada comprueba que exista `conversationId`. Ninguna conserva el texto modificado como borrador pendiente de confirmación.
5. Se ejecuta la transición aplazada. `written()` y `unsent()` recogen la nota y los campos de composición, pero no el texto que acaba de salir del editor.
6. El servidor rechaza la edición por falta de pertenencia. El editor ya no existe y el contenido modificado no aparece en el aviso de recuperación.

Si no había otro texto pendiente, ni siquiera se muestra el aviso de recuperación. Si la transición termina antes de iniciar la edición, las comprobaciones de cierre pueden descartarla igualmente.

**Origen.** El editor que cierra antes de recibir la confirmación es anterior. La nueva recuperación automática de lo escrito y el cierre al quedarse sin familia introducen una transición que no conserva ese contenido. Esperar al cierre del diálogo protege el texto únicamente mientras este sigue abierto.

**Propuesta mínima.** Conservar temporalmente la edición pendiente, vinculada al mensaje y a su conversación original, hasta recibir confirmación. Al producirse la expulsión, incorporarla al aviso de recuperación si continúa pendiente. Si ya se conoce la expulsión al pulsar Guardar, evitar enviar una petición que exige pertenencia y ofrecer directamente la recuperación del texto.

Probar los chats familiar y privado con el editor real, pulsando Guardar después de confirmar la expulsión y también con la petición de edición en vuelo. Comprobar el resultado tanto al pasar a otra familia como al quedarse sin ninguna.

Los diálogos genéricos de `Arnes71` y `Arnes72` demuestran que se aplaza la transición, pero no ejercitan el resultado de Guardar en el editor de mensajes.

## Hallazgos que pueden tratarse posteriormente

### R434 — Media — El chat familiar cerrado conserva la posibilidad de pedir mensajes anteriores

**Archivos** `ChatView.java:147-157,272-287,422-425,457-489,1031-1035`, `ChatLog.java:67-77,106-115`.

**Escenario.** El historial contiene más de una página y el botón «Cargar mensajes anteriores» está visible. La persona se queda sin familia y `shutdown()` vacía el registro, deshabilita la escritura, el envío, los adjuntos, la exportación y el vaciado.

Sin embargo, conserva `hasMoreOlder`, `nextBefore` y la visibilidad del botón de paginación. `loadOlder()` tampoco comprueba `closed` ni `expelled`. `ChatLog.clear()` permite iniciar una carga nueva.

La persona puede provocar otra petición del historial de la familia anterior desde una vista que ya anuncia que está cerrada.

No he encontrado un reintento automático infinito por esta vía ni una forma de eludir la autorización del servidor.

**Origen.** La paginación es anterior. El cambio hace que una vista cerrada permanezca accesible al quedarse sin familia, lo que vuelve relevante el estado residual del botón.

**Propuesta mínima.** Restablecer `hasMoreOlder` y `nextBefore` al cerrar, actualizar la visibilidad del botón y proteger `loadOlder()` con `expelled`.

Añadir un recorrido con `hasMore=true` y cursor válido. Tras la expulsión, comprobar que el botón desaparece y no aumenta el contador de peticiones.

### R435 — Media — Una recuperación de familia en Android puede sobrescribir información posterior al esperar un aviso

**Archivos** `RecetasViewModel.kt:262-263,509-530,566-575,587-589`, `RecetasApp.kt:492-495`, `ProfileScreen.kt:371-415`.

**Escenario**

1. La aplicación está sin familia y tiene avisos pendientes de mostrar.
2. Una consulta recupera A. `enterFamily(A)` actualiza la sesión y `_familyInfo`.
3. `_userMessage.emit("Familia activa: …")` puede suspenderse cuando el consumidor continúa mostrando un aviso y el búfer adicional ya está ocupado.
4. Mientras espera, otra consulta válida o una selección manual establece B.
5. Al reanudarse la primera consulta, ejecuta `_familyInfo.value = active` con A, sin volver a comprobar la secuencia ni la cuenta.

La familia activa puede seguir siendo B mientras el perfil muestra el nombre, el papel o la fotografía de A. La comprobación de `familiesShown` ya se realizó antes del punto de suspensión.

**Origen.** La escritura posterior a `emit()` existía en el caso inicial sin identificador de familia. El cambio amplía ese recorrido mediante `back`, incluida la recuperación de una familia cuyo identificador se conservaba.

No he demostrado que este recorrido traslade un borrador de chat o cambie la conexión a otra cuenta. Su efecto directo comprobable en el código es la incoherencia de la información familiar.

**Propuesta mínima.** Completar todas las escrituras del estado familiar antes del aviso suspendible. `enterFamily()` ya establece `_familyInfo`, por lo que puede evitarse la asignación redundante de esa rama.

Añadir una prueba con el consumidor de avisos retenido y una segunda selección antes de liberar la emisión.

## Dictamen de R425 a R431

| Hallazgo | Estado | Fundamentación |
|---|---|---|
| R425 | Cerrado | `expelled` protege la entrada en `startRealtime()` y la continuación de `/users/me`. `Arnes72` reproduce ambas entradas. R432 corresponde a otro resultado de la consulta. |
| R426 | Cerrado | `chatsClosed` cambia incluso si la familia y `noFamily` recuperan sus valores iniciales antes de la recomposición. Se prueba con ambos chats. |
| R427 | Cerrado | La selección válida avanza la secuencia antes de entrar en la familia. La prueba nueva utiliza una sola consulta pendiente y dos respuestas antiguas distintas. R435 ocurre después de superar la comprobación inicial. |
| R428 | Cerrado en Android | `Editing` conserva el borrador y la última versión guardada. La captura incluye las modificaciones y distingue el mensaje nuevo de la edición. R433 corresponde al escritorio. |
| R429 | Cerrado | Los dos historiales comprueban `expelled` al iniciar la carga, incluidos los reintentos pendientes. `Arnes72` cuenta las peticiones durante 21 segundos. |
| R430 | Cerrado | Ambos avisos reconocen que un envío o guardado puede haber llegado. |
| R431 | Cerrado | Los borradores incluyen su procedencia y el nombre del destinatario. `LinkedHashMap` proporciona un orden estable. |

En cuanto a la observación sobre los arneses, `Arnes71.java:78-79` y `Arnes72.java:63-64` ya terminan con código 1 ante un fallo registrado. `Arnes61.java:47` sigue terminando con código 0, por lo que su salida textual continúa siendo necesaria.

## Evaluación del rango completo

| Comportamiento | Dictamen |
|---|---|
| Espera progresiva de 2, 4, 8, 16 y 30 segundos | Favorable en ambos clientes. |
| Reinicio tras 30 segundos de conexión estable | Favorable, incluida la frontera de 29 segundos. |
| Varios rechazos y cierre 1008 en una conexión | Favorable. |
| Rechazo de una conexión posterior | Favorable. |
| Caída ordinaria de red | Mantiene la espera sin activar directamente la consulta de familias. |
| Cierre local concurrente con la reconexión de escritorio | Favorable por la sincronización de `reconnect()` y `disconnect()`. |
| Respuestas de familias cruzadas y selección manual | Favorable para las respuestas pendientes. Queda R435. |
| Recuperación inmediata de la misma familia | Favorable en los escenarios aportados. |
| Expulsión con diálogo abierto | Favorable para la desconexión y los reintentos automáticos. Queda R433. |
| Recuperación de borradores ordinarios | Favorable para los casos ensayados. |
| Identidad pendiente con fallo de red | Queda R432. |
| Paginación tras el cierre | Queda R434. |
| Aislamiento entre familias y cuentas | No he encontrado un envío automático de borradores a otra familia ni una vulneración demostrada de la autorización del servidor en el rango. |

No he encontrado otra apertura duplicada introducida por las correcciones en los recorridos examinados. La separación entre el socket de avisos y los sockets de pantalla de Android ya existía.

La espera progresiva limita la frecuencia de los intentos cuando no puede confirmarse la pertenencia. Por sí sola no garantiza su terminación. La distinción resulta relevante en R432, donde una consulta correcta de familias tampoco soluciona la causa del rechazo.

## Qué demuestran las pruebas nuevas

- **`FamilyChangeScreenTest.kt:422-447`** entrega las dos respuestas en el mismo turno del hilo principal y comprueba los estados intermedios. Verifica la recuperación del texto y el cierre de la pantalla en ambos chats. Es una prueba adecuada para R426.
- **`FamilyInViewTest.kt:305-326`** precarga las familias, retiene una consulta, selecciona B y entrega después una respuesta antigua con A o vacía. Corrige la insuficiencia detectada en R427.
- **`FamilyChangeScreenTest.kt:459-497`** cubre una edición modificada, una edición simultánea con un mensaje nuevo y una modificación irrelevante de espacios. La prueba con otra familia modifica directamente `activeFamily`, por lo que su alcance es principalmente la interfaz.
- **`FamilyChangeScreenTest.kt:501-516`** mantiene abierto el aviso durante 15 segundos y comprueba que el motivo permanece pendiente hasta cerrarlo.
- **`FamilyInViewTest.kt:328-343`** comprueba que una conversación pendiente no se abre después del cierre.
- **`Arnes72.java:43-52`** retiene `/users/me`, confirma la expulsión y comprueba que la respuesta tardía y `onShown()` no reabren la conexión.
- **`Arnes72.java:53-62`** establece una referencia positiva de reintentos dentro de la familia y comprueba su interrupción durante 21 segundos después de salir. Es evidencia adecuada para R429.
- **`Arnes71.java:44-53,85-86`** comprueba la identificación y el orden de varios borradores privados. La preparación utiliza reflexión sobre `changeConversation()` y el encabezado, por lo que no reproduce íntegramente la navegación real entre conversaciones.

Las pruebas de espera, rechazo y cierre aportan evidencia favorable. Los arneses dependen de esperas temporales fijas y del comportamiento que implementa el servidor simulado. No validan todos los motivos reales de rechazo de una suscripción.

## Validación ejecutada

- Lectura del rango completo y de la corrección desde `7c797fc0`, los informes de la ronda 2, el relevo, el registro y las dependencias relevantes.
- Verificación de la base y del commit revisado. El commit posterior `2fabb756` modifica únicamente el registro, el relevo y la evidencia.
- Comparación de `diff-tarea.patch` y `diff-correccion.patch` con los diffs de Git correspondientes a las rutas declaradas. Ambos coinciden tras normalizar los finales de línea.
- Comparación de las **32 fuentes Java y Kotlin** adjuntas con el commit revisado. Todas coinciden.
- Verificación independiente de la huella SHA-256 de `evidencia.json` y del archivo de evidencia registrado. Ambas coinciden con la solicitada.
- `git diff --check` sobre el rango completo, con salida 0.
- Consulta de las tres colas de revisión con Node 24.24.0. Codex y Google Antigravity constan pendientes en la ronda 3.
- Recuento independiente de los resultados aportados.

| Evidencia aportada | Resultado cotejado |
|---|---:|
| Android | 855 pruebas, 0 omitidas, 0 fallos y errores |
| Escritorio | 361 pruebas, 1 omitida, 0 fallos y errores |
| Mutaciones Android | 49 de 49 identificadas como detectadas |
| Mutaciones escritorio | 50 de 50 identificadas como detectadas |
| Comprobaciones de expulsión y recuperación | 50 favorables |
| Recorridos generales | 650 favorables según el resumen aportado |
| Semgrep | 0 hallazgos según `scan.txt` |
| TruffleHog | 3 coincidencias no verificadas en ejemplos de prueba, sin bloqueantes según `scan.txt` |

He cotejado los 99 nombres de las mutaciones de los scripts definitivos con sus resultados de detección. Las cinco que escaparon inicialmente aparecen documentadas junto con las repeticiones y simplificaciones posteriores.

La revisión de seguridad se ha centrado en identidad, aislamiento familiar, tratamiento de respuestas tardías y condiciones de error, aplicando `owasp-security`. No se ha modificado el servidor.

## Validación no ejecutada

- Gradle, Maven, compilaciones, arneses, mutaciones y escaneos propios, conforme a la restricción de solo lectura.
- El validador `--authorship` se intentó ejecutar, pero no pudo completar la comprobación por `EPERM` al crear el directorio temporal `C:\tmp\recetas-merge-tree-XXXXXX`. No consta como superado en esta revisión.
- `owasp-compliance-checker` no está disponible en las ubicaciones consultadas. No se declara conformidad automática.
- Reproducción dinámica de R432 a R435.
- Expulsión contra el servidor real, teléfono físico, Android 15 o posterior, TalkBack, versión de publicación e instalador.
- No se han modificado archivos, realizado commits ni lanzado subagentes.

## Cierre de la ronda

**Impedimentos para aprobar:** R432 y R433.

**Reservas aplazables:** R434 y R435. Las reservas del sprint anterior asignadas al 6.2 quedan fuera del dictamen.

**Revisión pendiente:** Google Antigravity figura pendiente en el registro consultado, en su ámbito de diseño y riesgo.

Esta es la tercera y última ronda de Codex. Conforme a `AGENTS.md §4`, corresponde registrar el resultado y tramitar la intervención prevista para una revisión agotada sin aprobación. No procede abrir una cuarta ronda ordinaria.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
