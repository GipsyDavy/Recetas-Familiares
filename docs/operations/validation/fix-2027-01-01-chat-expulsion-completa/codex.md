Commit: 09cec2c3e3d94bec6988e901c9093cbc337d5708
Evidencia-SHA256: 4692c21480ee8ed52c1a63d6f05c0e3276138506e4dfc44a5e8f3e49e1da446f
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2027-01-01-chat-expulsion-completa` · Ronda 1 de 3.

**Rango revisado** `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..09cec2c3e3d94bec6988e901c9093cbc337d5708`.

Las correcciones resuelven los escenarios concretos de R432 a R435. La reconexión progresiva, la recuperación de identidad y el cierre tras confirmar la expulsión están correctamente encaminados.

Quedan tres problemas que impiden aprobar el rango completo. Uno afecta al aislamiento entre cuentas en Android y dos a la conservación de ediciones en escritorio.

**R436, R437 y R438 impiden aprobar. R439 puede tratarse posteriormente.**

Los escenarios nuevos proceden del análisis estático del código y sus dependencias. No los he reproducido ejecutando las aplicaciones.

## Hallazgos que impiden aprobar

### R436 — Alta — El texto recuperado en Android puede restaurarse en otra cuenta

**Archivos** `RecetasApp.kt:156-184,189-211,544-545`, `MainActivity.kt:26-38`, `RecetasViewModel.kt:303-312,880-889`.

**Dependencias** `SyncWorker.kt:27-32`, `TokenRefreshAuthenticator.kt:65-74`, `SessionStore.kt:169-188`.

**Escenario**

1. La persona A está escribiendo un mensaje privado cuando se confirma su expulsión.
2. `KeepWritten` recupera el texto y lo guarda en `lost`, declarado mediante `rememberSaveable`.
3. La aplicación pasa a segundo plano con el aviso abierto. Android conserva el estado de la actividad y posteriormente destruye el proceso.
4. Una sincronización en segundo plano encuentra la sesión caducada y el servidor rechaza su renovación. El autenticador limpia la sesión.
5. Se restaura la actividad mostrando el acceso. `MainShell` todavía no se compone.
6. La persona B inicia sesión en ese dispositivo. Al componerse `MainShell`, `rememberSaveable` puede consumir el texto restaurado de A y `KeepWritten` mostrarlo a B.

El texto se guarda sin identificador de cuenta ni comprobación de propiedad. `sessionEnded()` tampoco puede limpiar el contenido guardado en el estado de la actividad destruida.

La implementación de [rememberSaveable](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/runtime/runtime-saveable/src/commonMain/kotlin/androidx/compose/runtime/saveable/RememberSaveable.kt) recupera el valor mediante su clave de composición. La restauración tampoco valida los argumentos anteriores de `inputs`. El registro conserva los valores restaurables hasta que se consumen mediante [SaveableStateRegistry](https://developer.android.com/reference/kotlin/androidx/compose/runtime/saveable/SaveableStateRegistry).

**Origen.** Introducido por esta tarea. La caducidad en segundo plano ya existía. La incorporación del contenido familiar y privado a `rememberSaveable` crea el nuevo riesgo.

**Impacto.** Una persona podría ver y copiar texto privado de otra cuenta en un dispositivo compartido. No requiere que el servidor entregue datos ajenos.

**Propuesta mínima.** Mantener el texto recuperado en memoria, asociado a la sesión del `ViewModel`, y eliminarlo en `sessionEnded()`. Si se decide conservarlo tras la destrucción del proceso, guardar también su propietario y comprobarlo explícitamente antes de mostrarlo. Añadir únicamente `rememberSaveable(userId)` resulta insuficiente.

Probar la restauración con `StateRestorationTester`, incluyendo una restauración inicial sin sesión y el acceso posterior de otra persona. El proyecto ya dispone de ese mecanismo en `FamilyChangeScreenTest.kt:1008-1017`.

### R437 — Alta — Una confirmación antigua puede borrar una edición posterior del mismo mensaje

**Archivos** `ChatView.java:658-689,692-713`, `PrivateChatView.java:531-563,566-588`.

**Dependencias** `ChatLog.java:194-203,242-243`, `ChatRepository.java:234-248`, `PrivateChatRepository.java:80-92`.

**Escenario**

1. Se cambia un mensaje a «Pan integral». El servidor guarda el cambio, pero su respuesta HTTP tarda.
2. Se vuelve a editar el mismo mensaje y se guarda «Pan de centeno». Esta segunda operación termina correctamente.
3. Se edita nuevamente y se escribe «Pan integral». La tercera petición queda en camino.
4. Llega la respuesta de la primera petición.
5. En el chat familiar, `unsavedEdits.remove(message.id(), body)` elimina la tercera edición porque coincide su contenido. En el privado sucede lo mismo mediante `saved.text().equals(body)`.
6. Se confirma la expulsión. La tercera petición falla y el aviso de recuperación ya no contiene «Pan integral». La última versión guardada sigue siendo «Pan de centeno».

La comprobación de `syncVersion` de `ChatLog` protege el historial frente a respuestas antiguas, pero la eliminación del borrador ocurre antes de esa comprobación.

Además, mientras una modificación está en camino, volver a abrir el editor recupera el texto pendiente y permite pulsar Guardar nuevamente si todavía difiere del mensaje visible. Pueden salir dos peticiones iguales.

**Origen.** La posibilidad de solapar ediciones existía anteriormente. Esta tarea introduce la identificación del guardado pendiente exclusivamente mediante su contenido, lo que permite retirar una modificación distinta que todavía necesita recuperación.

**Propuesta mínima.** Asignar una identidad única a cada intento de guardado y retirar el pendiente únicamente cuando la respuesta corresponde a ese intento. En el privado, el identificador de `Draft` debería identificar la operación, en lugar de reutilizar `message.id()`.

Impedir también dos guardados simultáneos del mismo mensaje, o serializarlos si se quiere permitir una modificación posterior mientras se guarda la primera.

Añadir al arnés los dos recorridos, familiar y privado, con respuestas retenidas y la secuencia de textos A → B → A. Verificar el contenido recuperado, el número de peticiones y la versión final visible.

### R438 — Alta — Las ediciones pendientes se pierden al cambiar manualmente de familia, cerrar sesión o cerrar la ventana

**Archivos** `MainWindow.java:210,417-423,434-446,485-518,775-784,843`, `SideMenu.java:167-175`, `ChatView.java:289-303`, `PrivateChatView.java:267-271`, `DesktopApp.java:21-24`.

**Escenario**

1. La persona modifica un mensaje y pulsa Guardar.
2. Una interrupción de red provoca el fallo de la petición. El aviso indica que podrá recuperar lo cambiado al volver a editar.
3. El texto queda correctamente guardado en `unsavedEdits`.
4. La persona selecciona otra familia desde el menú lateral.
5. `switchActiveFamily()` llama directamente a `enterFamily()`, que reconstruye la ventana mediante `showMain()`.
6. `closeViews()` termina llamando a los dos `shutdown()`, que vacían `unsavedEdits` sin preguntar ni enseñar el contenido.

El cierre de sesión presenta el mismo problema. `doLogout()` llama directamente a `closeViews()`. Tampoco he encontrado una comprobación equivalente al cerrar la ventana principal.

`keepingWritten()` protege la transición automática por expulsión. Sus dos invocaciones están en `showFamilies()`. Los recorridos manuales no pasan por esa protección.

**Origen.** El cierre destructivo de las vistas es anterior. Los mapas de ediciones pendientes y la posibilidad de recuperar una modificación fallida son nuevos. La consecuencia anunciada en el encargo de preguntar también al cerrar, salir o cambiar de familia no está implementada en este commit.

**Propuesta mínima.** Comprobar `written()` antes de las tres transiciones voluntarias. Si existe contenido pendiente, permitir permanecer en la vista o confirmar expresamente su descarte. Realizar la comprobación antes de cambiar la sesión o de destruir la ventana.

Mantener la recuperación automática actual para las expulsiones.

Añadir recorridos con edición fallida y edición en camino, cancelando primero la salida y confirmándola después. Comprobar que ninguna edición aparece en la cuenta o familia siguiente.

## Hallazgo aplazable

### R439 — Baja — Arnes74 no demuestra que exista exactamente una suscripción válida a la bandeja

**Archivo** `mutaciones/Arnes74.java:22-25,43-49`.

El servidor simulado incrementa `nobody` cuando encuentra una suscripción de usuario incorrecta. Las comprobaciones posteriores exigen una conexión y cero suscripciones incorrectas.

Si se elimina completamente la suscripción a la bandeja, `nobody` también permanece en cero. Si se envían dos suscripciones correctas, ocurre igualmente.

Además, `live` registra conexiones recibidas y no elimina las que terminan. Su tamaño acredita aperturas acumuladas, sin demostrar por sí mismo que la conexión siga viva.

**Origen.** Limitación del arnés nuevo. El código de producción sí envía la suscripción en `ChatSocket.java:249-254`.

**Propuesta mínima.** Contar explícitamente los `SUBSCRIBE` destinados a `/topic/users/u-1/inbox`, exigir exactamente uno y registrar los cierres de las conexiones. Como comprobación adicional, enviar un aviso de bandeja y verificar su recepción.

Puede pasar a una tarea posterior.

## Dictamen de la ronda anterior

| Hallazgo | Estado | Fundamentación |
|---|---|---|
| R432 | Cerrado | `ChatView.java:239-261,391-423` exige identidad, comparte la consulta y espera antes de repetir. La expulsión invalida la continuación. |
| R433 | Cerrado en los escenarios originales | Los dos editores registran el contenido antes de cerrarse y evitan enviar tras la expulsión. R437 y R438 afectan a recorridos adicionales. |
| R434 | Cerrado | Se restablece la paginación y ambos `loadOlder()` comprueban `expelled`. |
| R435 | Cerrado | `RecetasViewModel.kt:521-530` establece la ficha antes del aviso suspendible y evita sobrescribir la elección posterior. |
| H339 | Cerrado en el escenario original | El editor conserva el texto al pulsar Guardar durante la expulsión. |
| H340 | Cerrado | `RecetasApp.kt:544-555` sitúa la recuperación antes del efecto del aviso y vuelve a comprobar si está cubierto. |

## Evaluación del rango completo

| Comportamiento | Dictamen |
|---|---|
| Espera progresiva de 2, 4, 8, 16 y 30 segundos | Favorable en ambos clientes. |
| Reinicio tras 30 segundos de conexión estable | Favorable, incluida la frontera de 29 segundos. |
| Varios rechazos y cierre 1008 en una conexión | Favorable. El aviso se limita a una vez por conexión. |
| Caída ordinaria de red | Favorable. No activa directamente la consulta de familias. |
| Reconexión concurrente con cierre en escritorio | Favorable por la sincronización de `reconnect()` y `disconnect()`. |
| Identidad desconocida al arrancar | Favorable en el recorrido corregido. |
| Expulsión con diálogo abierto | Favorable para la desconexión y la recuperación de una edición individual. |
| Recuperación inmediata de la misma familia | Favorable en los escenarios aportados. |
| Respuestas antiguas de familias y selección manual | Favorable para el estado familiar revisado. |
| Ediciones repetidas | Pendiente R437. |
| Cambio manual de familia y salida | Pendiente R438. |
| Caducidad de sesión y restauración en Android | Pendiente R436. |

No he identificado otro recorrido nuevo que mantenga indefinidamente las reconexiones por expulsión después de recibir una lista válida de familias.

Cuando la consulta de familias falla por falta de red, permanece la espera progresiva hasta poder comprobar la pertenencia. Es un comportamiento razonable.

En Android, la consulta de familias ante el rechazo se canaliza a través de la conexión del contador de mensajes, `RecetasViewModel.kt:1624-1649`. Las conexiones de las pantallas familiar y privada no incorporan individualmente ese manejador. La evaluación favorable corresponde al funcionamiento conjunto revisado con dicha conexión activa.

No he encontrado una modificación del servidor, de las migraciones ni una elusión de la autorización remota en el rango.

## Evaluación de las pruebas nuevas

**Arnes73.** Demuestra la recuperación desde los editores reales, la ausencia de envío al confirmar una expulsión, la conservación tras un error, el descarte al cancelar y la retirada después de un guardado satisfactorio. También comprueba peticiones retenidas y recuperación conjunta de mensajes familiares y privados.

No ejercita dos guardados simultáneos del mismo mensaje con respuestas desordenadas. Tampoco comprueba las salidas voluntarias de R438.

**Arnes74.** Demuestra el fallo inicial de identidad, la ausencia de conexiones prematuras, la consulta compartida, la recuperación posterior y el cese de los intentos tras la expulsión. También cubre la paginación familiar y privada. Queda la limitación R439.

**Android.** `FamilyInViewTest.kt:330-354` reproduce adecuadamente la suspensión del aviso seguida de otra selección. La mutación que vuelve a colocar la ficha después del aviso proporciona evidencia adicional de R435.

`FamilyChangeScreenTest.kt:501-521` examina treinta fotogramas, mantiene el aviso pendiente durante quince segundos y comprueba su aparición después de cerrar la recuperación. Es evidencia suficiente para H340.

Las pruebas de recuperación de texto cubren ambos chats, las ediciones y la vuelta inmediata a la misma familia. Falta la restauración del texto recuperado con cambio de cuenta descrita en R436.

**Mutaciones.** He contado 127 resultados marcados como detectados. Los resultados adjuntos identifican fallos de pruebas o comprobaciones de los arneses. No cubren necesariamente los órdenes de ejecución nuevos descritos en este informe.

**Arnes61.** He leído su salida textual. Sus once comprobaciones aparecen como `BIEN`. Continúa terminando incondicionalmente con código 0 en la línea 47.

## Validación ejecutada

- Comprobación de los identificadores completos de la base y del commit revisado.
- Comparación de `diff-tarea.patch` y `diff-correccion.patch` con los respectivos rangos de Git. Coinciden para los archivos incluidos.
- Comprobación de que el `HEAD` posterior, `12eb3248`, no modifica Android ni escritorio respecto al commit revisado.
- Cálculo SHA-256 de `evidencia.json` y del archivo oficial de validación. Ambos coinciden con la huella solicitada.
- `git diff --check` del rango completo, con salida 0.
- Consulta de las tres colas de revisión mediante Node 24.24.0.
- Lectura del registro, relevo, informes anteriores, código afectado, dependencias directas, pruebas, arneses, mutaciones y resultados.
- Revisión OWASP enfocada en aislamiento familiar, sesiones, protección del contenido privado y tratamiento de respuestas tardías.

He recalculado los siguientes totales desde los resultados aportados.

| Evidencia | Resultado registrado |
|---|---:|
| Android | 856 pruebas, 0 omitidas, 0 fallos |
| Escritorio | 361 pruebas, 1 omitida, 0 fallos |
| Mutaciones Android | 53/53 detectadas |
| Mutaciones escritorio | 74/74 detectadas |
| Comprobaciones específicas de los arneses | 82 favorables |
| Comprobaciones generales | 650 favorables |

La prueba omitida pertenece a `TokenVaultTest`.

El escaneo aportado registra cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog en ejemplos de prueba o documentación. Cero bloqueantes registrados.

## Validación no ejecutada

- El validador `--authorship` se intentó ejecutar y quedó bloqueado por `EPERM` al crear un directorio temporal para `merge-tree`. No puedo declararlo superado.
- Gradle, Maven, compilaciones, arneses, mutaciones y escáneres no se ejecutaron nuevamente. Se revisó la evidencia suministrada.
- No se ejecutó `owasp-compliance-checker`, que no está disponible en esta sesión. No se declara una certificación OWASP.
- No se reprodujeron dinámicamente R436, R437 ni R438.
- Sin pruebas con expulsión en el servidor real, teléfono físico, Android 15 o posterior, TalkBack, versión de publicación ni instalador.
- No se modificaron archivos, no se realizaron commits y no se lanzaron subagentes.

## Cierre

**Impiden aprobar** R436, R437 y R438.

**Aplazable** R439.

Las reservas anteriores asignadas al sprint 6.2 permanecen fuera de este dictamen.

**Revisión independiente pendiente según el registro consultado** Google Antigravity, ronda 1, diseño y riesgo del rango completo.

Recomiendo corregir los tres recorridos de pérdida o exposición de contenido, aportar sus pruebas de regresión y renovar la evidencia antes de solicitar la siguiente ronda.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
