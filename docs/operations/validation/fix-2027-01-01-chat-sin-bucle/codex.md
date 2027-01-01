Commit: 7c797fc0fb0ad089745c1199f9030bab33286b6c
Evidencia-SHA256: 207a0e22ac9dfc0a977c3d4fafe32c4d6d3ab6b86d0c2d4cf7125086f00817a3
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2027-01-01-chat-sin-bucle` · Ronda 2 de 3.

**Rango revisado** `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..7c797fc0fb0ad089745c1199f9030bab33286b6c`.

La espera progresiva, la deduplicación de rechazos y el cierre de conexiones han mejorado. Sin embargo, quedan recorridos que permiten reanudar los intentos después de confirmar una expulsión, dejar inoperativo un chat recuperado o perder texto.

**R425 a R429 impiden aprobar.** R430 y R431 pueden tratarse posteriormente.

Los escenarios siguientes proceden del análisis estático del código. No los he reproducido ejecutando las aplicaciones.

## Hallazgos que impiden aprobar

### R425 — Alta — Escritorio puede volver a abrir el socket después de confirmar la expulsión

**Archivos** `MainWindow.java:404-412,594-596,631-653`, `ChatView.java:219-248,262-267,367-392`.

**Escenario**

1. Una sesión persistida conserva la familia A, pero todavía necesita recuperar el identificador de usuario mediante `fetchMe()`.
2. `startRealtime()` queda esperando esa respuesta.
3. Hay un diálogo modal abierto y la consulta de familias confirma que A ya no pertenece a la cuenta.
4. `showFamilies()` establece `expelled = true` y llama a `chatView.disconnect()`. Todavía no existe socket que desconectar.
5. Termina `fetchMe()`. Su continuación comprueba `closed`, que sigue siendo falso mientras se espera al diálogo, y abre el socket de A.
6. Los siguientes rechazos vuelven a consultar las familias. Como `expelled` ya es verdadero, `showFamilies()` no vuelve a desconectarlo.

Existe otra entrada al mismo problema si queda pendiente el `onShown()` de una transición hacia Chat cuando se produce el corte. `startRealtime()` admite otra apertura porque `socket == null` y `closed == false`.

La recuperación del identificador en sesiones antiguas está prevista expresamente en `UserRepository.java:19-24`.

**Origen.** La apertura diferida es anterior. La nueva separación entre `disconnect()` y `shutdown()` deja una ventana en la que la conexión puede resucitar.

**Propuesta mínima.** Marcar la vista como definitivamente desconectada de esa familia al confirmar la expulsión. Comprobar esa marca tanto al entrar en `startRealtime()` como inmediatamente antes de `openRealtime()`. La ventana reconstruida tendrá una vista nueva.

Añadir al arnés una respuesta de `/users/me` retenida hasta después del corte, con diálogo abierto, y comprobar que el número de conexiones permanece estable.

### R426 — Alta — Android puede quedarse con el chat visible pero desconectado al recuperar rápidamente la misma familia

**Archivos** `RecetasViewModel.kt:521-535,548-569,1773-1782,1985-1997`, `RecetasApp.kt:463-467,551-569`, `ChatScreen.kt:21-24`, `PrivateChatScreen.kt:22-26`.

**Escenario**

1. Está abierto el chat de A.
2. Hay dos consultas de familias en vuelo.
3. La primera devuelve una lista vacía. Se cierran las conexiones y `noFamily` pasa a verdadero.
4. La segunda devuelve A, recuperada entretanto, antes de que Compose recomponga la pantalla.
5. `enterFamily(A)` vuelve a establecer `noFamily = false` y abre el socket de avisos.
6. Compose puede observar directamente el estado final `(A, false)`, idéntico al inicial.

`StateFlow` y la recomposición no garantizan que la interfaz represente cada valor intermedio. En este recorrido, las claves de `remember` no cambian desde la última composición. El chat sigue visible y su `DisposableEffect` no vuelve a ejecutarse.

El resultado es una pantalla sin su conexión propia. En el chat familiar tampoco queda el sondeo de respaldo, porque `closeChat()` lo canceló.

**Origen.** Introducido por la recuperación automática de la misma familia y la dependencia de un booleano transitorio para cerrar la navegación.

**Propuesta mínima.** Exponer una generación observable de la navegación del chat que avance cada vez que `leaveFamily()` invalide los chats. Incorporarla a las claves de navegación y recuperación del texto.

Probar las dos respuestas consecutivas sin permitir una recomposición entre ambas, con el chat familiar y el privado inicialmente abiertos.

### R427 — Alta — La selección manual de familia no invalida una consulta anterior en Android

**Archivos** `RecetasViewModel.kt:506-538,571-582`, `FamilyInViewTest.kt:283-301`.

**Escenario**

1. La aplicación conserva en memoria una lista con A y B.
2. Se inicia una consulta de familias F1, cuya respuesta queda retenida.
3. La persona elige B utilizando la lista existente.
4. `switchActiveFamily(B)` ejecuta `enterFamily(B)` sin incrementar `familiesAsked` ni modificar `familiesShown`.
5. Llega F1 con una fotografía anterior que todavía no incluye la reincorporación a B.
6. La respuesta supera `asked < familiesShown` y puede devolver al usuario a A o cerrar todos los chats si la lista estaba vacía.

La prueba nueva introduce una segunda consulta que devuelve ambas familias **antes** de seleccionar B. Es esa segunda respuesta la que invalida F1. La selección manual por sí sola no produce esa invalidación.

**Origen.** El selector existía anteriormente. La numeración añadida en esta tarea resuelve las respuestas HTTP invertidas, pero deja incompleta la protección solicitada en R418.

**Propuesta mínima.** Invalidar las consultas anteriores al confirmar una selección manual válida, utilizando la misma secuencia o una generación independiente.

La prueba debe precargar A y B, iniciar una única consulta retenida, seleccionar B desde la caché y entregar después la respuesta antigua.

### R428 — Alta — Android pierde el texto de un mensaje que se estaba editando

**Archivos** `ChatSheet.kt:185-193,210-213,306-310,540-570`, `RecetasApp.kt:189-194`.

**Escenario**

1. La persona abre «Editar mensaje» en un chat familiar o privado.
2. Modifica el contenido sin pulsar Guardar.
3. Se confirma la expulsión y se cierra el chat.
4. `KeepWritten()` recupera exclusivamente el `draft` del campo de composición principal.
5. El texto modificado en `EditDialog` desaparece. Si el campo principal estaba vacío, tampoco se muestra el aviso de recuperación.

El diálogo mantiene un `draft` independiente mediante `remember(line.id)`. Ese contenido nunca llega a `Unfinished.written`.

**Origen.** La gestión local del editor es anterior. El cambio añade un cierre automático y una protección del texto que solo cubre la composición de mensajes nuevos.

**Propuesta mínima.** Incorporar el borrador modificado del editor a la captura de texto pendiente, distinguiéndolo del mensaje nuevo si existen ambos. Conservar únicamente los cambios que todavía no se hayan confirmado.

Probar la expulsión con una edición abierta, con otra familia disponible y sin ninguna.

### R429 — Media — Escritorio mantiene los reintentos HTTP del chat privado mientras espera al diálogo

**Archivos** `MainWindow.java:406-422,497-504`, `PrivateChatView.java:97,120,244-256,309-349,661-676`, `PrivateChatService.java:358-366`.

**Escenario**

1. La persona abre una conversación privada y queda pendiente la carga de su historial.
2. Abre, por ejemplo, la confirmación «Borrar chat para mí».
3. Es expulsada de la familia.
4. `showFamilies()` desconecta el WebSocket compartido y aplaza `closeChats()` hasta que termine el diálogo.
5. El historial privado recibe un error porque el servidor ya no admite su pertenencia.
6. El manejador de error conserva `open == true` y la sesión continúa iniciada. Programa otro intento a los diez segundos.
7. Mientras permanezca abierto el diálogo, el mismo error puede repetirse indefinidamente.

La comprobación del servidor devuelve `NOT_FOUND` cuando la persona ya no es miembro. El cliente no distingue ese caso de una caída temporal en esta ruta.

**Origen.** El reintento HTTP privado es anterior. La corrección de R419 detiene el transporte compartido, pero deja activo este segundo mecanismo de reintento durante la transición automática.

**Propuesta mínima.** Detener también los reintentos y las cargas pendientes del chat privado cuando se confirme la expulsión, conservando el texto hasta que pueda mostrarse el aviso. La respuesta HTTP que llegue después debe quedar invalidada.

Añadir al arnés un contador de solicitudes del historial privado y mantener el diálogo abierto durante al menos dos intervalos de reintento.

## Hallazgos que pueden tratarse posteriormente

### R430 — Media — Android asegura que un mensaje no se envió cuando todavía puede estar en vuelo

**Archivos** `RecetasApp.kt:189-203`, `ChatSheet.kt:275-278`, `RecetasViewModel.kt:1808-1825,1999-2018`.

**Escenario.** La persona pulsa Enviar, el servidor acepta el mensaje y la respuesta tarda. Entretanto se confirma la expulsión. El campo todavía contiene el texto porque se vacía al recibir la confirmación.

El nuevo aviso afirma «no se ha enviado ni guardado». En ese momento el cliente puede desconocer el resultado real. La persona podría copiarlo y enviarlo otra vez.

**Origen.** El envío asíncrono es anterior. La afirmación categórica del aviso es nueva.

**Propuesta mínima.** Utilizar un texto que admita el estado desconocido, por ejemplo «Este texto estaba en el chat cuando se cerró. Si habías pulsado Enviar, comprueba si llegó antes de repetirlo».

### R431 — Media — Escritorio reúne borradores privados sin identificar sus conversaciones

**Archivos** `MainWindow.java:432-460`, `PrivateChatView.java:266-276`.

**Escenario.** Hay una nota modificada, un mensaje familiar pendiente y borradores para dos conversaciones privadas. Al cambiar de familia, se recuperan como cadenas sin identificación y se concatenan con líneas en blanco en un único campo.

Se conserva el contenido, pero se pierde la asociación visible con cada destinatario. Además, el orden de los borradores almacenados depende de la iteración de un `HashMap`.

No he encontrado un envío automático a otra conversación. El riesgo es confundir los textos al recuperarlos manualmente.

**Origen.** Introducido por el mecanismo nuevo de recuperación.

**Propuesta mínima.** Presentar bloques identificados como nota, chat familiar y conversación privada correspondiente. Evitar trasladar automáticamente cualquiera de ellos a la familia nueva.

## Dictamen de la ronda anterior

| Hallazgo | Estado | Motivo |
|---|---|---|
| R417 | Parcialmente resuelto | Se bloquean las tres aperturas cuando `noFamily` es verdadero. Queda R426 en la recuperación rápida. |
| R418 | Parcialmente resuelto | Funciona la ordenación entre consultas terminadas. Falta invalidar las anteriores a una selección manual, R427. |
| R419 | Parcialmente resuelto | Se corta el socket existente. Quedan la apertura diferida y el reintento privado, R425 y R429. |
| R420 | Resuelto | `AtomicBoolean` deduplica los rechazos y se restablece al conectar. |
| R421 | Parcialmente resuelto | Se recuperan los borradores ordinarios. Falta la edición de mensajes en Android, R428. |
| R422 | Resuelto | La primera respuesta vacía avisa cuando existe un identificador familiar previo. |
| R423 | Resuelto | `reconnect()` y `disconnect()` utilizan el mismo monitor y se vuelve a comprobar el cierre. |
| R424 | Resuelto | `onCleared()` desconecta también el socket de avisos. |

## Qué demuestran las pruebas nuevas

| Comportamiento | Evaluación |
|---|---|
| Espera progresiva de 2, 4, 8, 16 y 30 segundos | Cubierto en ambos clientes. |
| Reinicio tras 30 segundos y conservación a los 29 | Cubierto. |
| Varios `ERROR` y cierre 1008 en una conexión | Cubierto. |
| Nuevo aviso en la conexión siguiente | Cubierto. |
| Rechazo posterior al cierre local | Cubierto en los recorridos ensayados. |
| Respuestas HTTP invertidas en Android | Cubierto. |
| Segunda consulta fallida y primera respuesta válida | Cubierto. |
| Selección manual sin otra consulta intermedia | No demostrado. |
| Bloqueo de chats tras confirmar ausencia de familia | Cubierto. |
| Recuperación de A sin recomposición intermedia | No demostrado. |
| Destrucción del ViewModel con conexiones activas | Cubierto. |
| Expulsión con diálogo y socket ya conectado | Cubierto en `Arnes71.java`. |
| Expulsión con apertura de socket pendiente | No demostrado. |
| Reintentos HTTP privados durante el diálogo | No demostrado. |
| Recuperación del texto ordinario familiar y privado | Cubierto en los casos aportados. |
| Edición de un mensaje durante la expulsión | No demostrado. |
| Recuperación de varios borradores privados distintos | No demostrado por el arnés aportado. |

Observaciones sobre la evidencia:

- `ChatRejectedTest.java:101-112` ensaya la carrera de reconexión utilizando el monitor del socket. Los resultados de las mutaciones correspondientes aportan evidencia favorable. La prueba depende de tiempos fijos.
- `FamilyInViewTest.kt:242-265` comprueba el estado final del ViewModel, pero no mantiene una pantalla de chat Compose abierta durante las respuestas consecutivas.
- `FamilyChangeScreenTest.kt:375-416` comprueba el contenido recuperado y el portapapeles. La prueba privada utiliza una conversación y una lista final vacía.
- `Arnes71.java:35-45` establece previamente el identificador de usuario y espera a que se complete la conexión. Por ello no reproduce R425.
- `Arnes71.java:75` prepara el borrador privado mediante reflexión. No recorre el cambio real entre varias conversaciones con borradores.
- Ambos arneses imprimen `MAL` y terminan mediante `System.exit(0)`. Para evaluar sus resultados hay que comprobar la salida textual. El código de salida por sí solo resulta insuficiente.

## Validación ejecutada

- Lectura del rango completo, las correcciones desde `456298ca`, los informes de la ronda anterior y las dependencias relevantes.
- Verificación de que `diff-tarea.patch` y `diff-correccion.patch` coinciden con los diffs de Git para las rutas declaradas, normalizando finales de línea.
- Comparación de las **32 fuentes Java y Kotlin** adjuntas con el commit revisado. Todas coinciden tras normalizar finales de línea.
- Verificación independiente de la huella SHA-256 de `evidencia.json` y del archivo registrado en `ef2ca270`. Ambas coinciden con la solicitada.
- Comprobación de que el commit posterior de coordinación solo modifica el registro, el relevo y la evidencia.
- `git diff --check` sobre el rango solicitado, con salida 0.
- Consulta de las tres colas de revisión con Node 24.24.0.
- Recuento independiente de las entradas de `tests.txt`.

| Plataforma | Clases registradas | Pruebas | Omitidas | Fallos | Errores |
|---|---:|---:|---:|---:|---:|
| Android | 58 | 848 | 0 | 0 | 0 |
| Escritorio | 51 | 361 | 1 | 0 | 0 |

- Cotejo de los nombres de las mutaciones con `resultados.txt`. Las 39 de Android y las 36 de escritorio tienen una entrada de detección cada una. Cuatro resultados corresponden a repeticiones posteriores a la ampliación de las pruebas.
- Recuento de los recorridos de expulsión y recuperación. Hay **33 comprobaciones `BIEN`** entre ambos arneses.
- Los recorridos generales registran inicialmente 648 de 650 comprobaciones correctas. `cuenta7` y `cuenta10` fallaron en esa ejecución y figuran correctos en tres repeticiones individuales cada uno. La evidencia no acredita una ejecución conjunta posterior de 650 de 650.
- Lectura de `scan.txt`. Semgrep registra cero hallazgos. TruffleHog registra tres coincidencias no verificadas en ejemplos ajenos al cambio. Ningún bloqueante registrado.
- Revisión manual de los controles aplicables de OWASP A01, A06, A07 y A10. No he identificado un envío automático de borradores a otra familia ni una lectura cruzada de mensajes entre cuentas introducida por el rango.

## Validación no ejecutada

- Gradle, Maven, compilaciones, mutaciones, arneses JavaFX y escáneres de seguridad. Se ha examinado la evidencia aportada sin repetir estas ejecuciones.
- Reproducción dinámica de R425 a R431.
- `--authorship`, porque su implementación crea un directorio temporal para comprobar los merges y el encargo exige solo lectura.
- `owasp-compliance-checker`, no disponible en este entorno. No se declara cumplimiento automático.
- Expulsión contra servidor real, teléfono real, Android 15 o posterior, TalkBack, versión de publicación e instalador.

No he modificado archivos, creado commits ni lanzado subagentes.

Las reservas R410 a R412, R414 a R416, H322, H323 y H325 quedan fuera de este dictamen, conforme al alcance solicitado para el sprint 6.1.

**Revisiones pendientes.** Google Antigravity, ronda 2, ámbito de diseño y riesgo según el registro consultado. Codex deberá revisar las correcciones y la evidencia actualizada en la ronda 3.

**Conclusión.** Mantener la tarea sin aprobar hasta resolver R425–R429. La corrección del algoritmo de espera y de R420, R422, R423 y R424 es favorable. Los recorridos pendientes afectan directamente al cierre efectivo de los chats y a la conservación de lo escrito.
