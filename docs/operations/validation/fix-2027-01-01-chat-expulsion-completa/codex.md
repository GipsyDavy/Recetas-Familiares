Commit: 24510ae9368575a538180aeb05296ac07e03094a
Evidencia-SHA256: 552cd44701fc410f98540ee118476b8a663ae8f18b870d6a8ddfc4848777de08
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2027-01-01-chat-expulsion-completa` · Ronda 2 de 3.

**Rango revisado** `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..24510ae9368575a538180aeb05296ac07e03094a`.

Las correcciones resuelven los escenarios originales de R436 a R439. He encontrado dos secuencias adicionales que cumplen el criterio acordado para impedir la aprobación.

**R440 y R441 impiden aprobar. R442 y R443 pueden ir a una tarea posterior.**

Los hallazgos proceden del análisis estático del código, sus dependencias y las pruebas aportadas. No los he reproducido ejecutando las aplicaciones.

## Hallazgos que impiden aprobar

### R440 — Alta — Android identifica al propietario del texto recuperado sin distinguir el servidor

**Archivos** `RecetasApp.kt:215-219,291-305,545-548`, `RecetasViewModel.kt:202,426-455`, `Repositories.kt:436-450`, `SessionStore.kt:63-72,150-151`.

**Clasificación** OWASP A01, control de acceso incorrecto.

La corrección de R436 guarda el texto asociado a `myUserId` y comprueba su igualdad antes de mostrarlo.

```kotlin
val me = viewModel.myUserId
var kept by rememberSaveable { mutableStateOf(me to "") }
fun lost() = if (kept.first == me) kept.second else ""
```

El identificador pertenece al servidor que autentica a la persona. La aplicación permite elegir otro servidor desde la propia pantalla de acceso.

**Escenario reproducible con dos servidores de prueba**

1. La persona A inicia sesión en el servidor S1 con identificador `u-1`.
2. Se recupera un mensaje privado durante una expulsión.
3. Android conserva el estado de la actividad y destruye el proceso con el aviso abierto.
4. La sesión caduca y se restaura la pantalla de acceso, como en la prueba nueva de R436.
5. La persona B selecciona el servidor S2 e inicia sesión con una cuenta cuyo identificador también es `u-1`.
6. `MainShell` recupera el par guardado por A.
7. La comparación `kept.first == me` resulta verdadera y B puede ver y copiar el texto de A.

No es necesario que ambos servidores compartan usuarios ni que exista acceso a la base de datos de S1.

El propio repositorio de autenticación ya reconoce esta separación. En `Repositories.kt:436-447` invalida la caché cuando cambia el servidor incluso si coincide el identificador de usuario. Esa limpieza de Room no elimina el estado restaurable de Compose.

**Origen.** La selección de servidor es anterior. Esta tarea introduce la recuperación persistente de mensajes y la corrección de la ronda 2 limita su propiedad al identificador de usuario.

**Impacto.** Exposición de contenido privado entre cuentas pertenecientes a servidores distintos. Cumple el criterio de privacidad acordado.

**Propuesta mínima.** Guardar como propietario el servidor normalizado y el identificador de usuario. Exigir que ambos coincidan con los de la sesión autenticada antes de mostrar el texto. Descartar la recuperación si falta una identidad válida.

Ampliar `FamilyChangeScreenTest.kt:1021-1055` con una restauración que mantenga `userId` y cambie el servidor. Comprobar que no aparecen el mensaje ni el aviso.

### R441 — Alta — Una respuesta tardía de vaciado puede eliminar una edición posterior de un mensaje nuevo

**Archivos** `ChatView.java:553-584,648-725,831-850`, `PrivateChatView.java:437-465,523-599,714-737`, `PendingEdits.java:34-44,60-71`.

**Dependencias** `ChatService.java:241-254`, `PrivateChatService.java:257-269`, `ApiClient.java:48-52`.

La limpieza incorporada para H341 elimina todas las ediciones pendientes del chat cuando llega la respuesta satisfactoria del vaciado.

En el familiar se ejecuta:

```java
pendingEdits.clear();
```

En el privado:

```java
pendingEdits.forgetChat(targetConversation);
```

Ninguna de las dos operaciones distingue lo que existía al solicitar el vaciado de lo escrito después.

El servidor establece el límite temporal del vaciado al procesar la petición. El cliente recibe su confirmación posteriormente. Durante esa espera siguen disponibles el envío y la edición.

**Escenario**

1. Se solicita «Borrar chat para mí».
2. El servidor aplica el vaciado. La respuesta HTTP se retrasa varios segundos.
3. Entretanto, la persona envía un mensaje nuevo, «Pan». El envío termina correctamente y el mensaje aparece en el chat.
4. Edita ese mensaje a «Pan integral» y pulsa Guardar.
5. La modificación falla, por ejemplo, con un error temporal del servidor. `PendingEdits` conserva correctamente «Pan integral» y la aplicación anuncia que podrá recuperarlo al volver a editar.
6. Llega la confirmación atrasada del vaciado del paso 2.
7. `clear()` o `forgetChat()` elimina también «Pan integral».
8. La recarga devuelve «Pan», porque fue enviado después del vaciado y continúa en el servidor.
9. Al volver a editarlo, «Pan integral» ha desaparecido. Tampoco aparece en la recuperación por expulsión ni provoca la pregunta de salida.

También sucede si la respuesta del vaciado llega mientras se guarda la modificación y esta falla después. `failed()` únicamente retira la marca de guardado y no reconstruye el texto eliminado.

La propia recarga de `ChatView.java:848` y `PrivateChatView.java:732` contempla expresamente que puedan existir mensajes posteriores al vaciado.

**Origen.** La posibilidad de seguir utilizando el chat durante un vaciado ya existía. La eliminación indiscriminada de las ediciones recuperables se incorpora en esta ronda para resolver H341.

**Impacto.** Pérdida de una modificación posterior que la persona no ha autorizado descartar. La confirmación del vaciado anterior no cubre ese texto nuevo.

**Propuesta mínima.** Identificar las ediciones existentes al iniciar el vaciado y retirar al confirmarlo únicamente aquellas que sigan correspondiendo a esos mismos intentos. Otra solución acotada es impedir temporalmente los nuevos envíos y ediciones de esa conversación hasta resolver el vaciado, recuperando los controles también si falla.

Añadir al arnés la secuencia con respuesta de vaciado retenida, mensaje posterior y modificación fallida, tanto familiar como privada.

## Hallazgos aplazables

### R442 — Baja — Una edición privada obsoleta puede reaparecer en la recuperación al cambiar de conversación

**Archivos** `PendingEdits.java:27-30,65-77`, `PrivateChatView.java:236-249,280-289,411-424,568-570`.

**Escenario**

1. Falla una modificación privada y queda pendiente.
2. Desde otro dispositivo se cambia correctamente el mismo mensaje. El escritorio recibe y muestra la versión más reciente.
3. Sin volver a abrir el editor ni consultar los textos pendientes, la persona pasa a otra conversación.
4. `open()` vacía el historial local mediante `log.clear()`.
5. Posteriormente se produce una expulsión o se intenta cerrar la ventana.
6. `forgetOutdated()` consulta la versión del mensaje anterior. Como ya no está en el historial visible, `versionOf()` devuelve cero y conserva la edición obsoleta.

El aviso puede recuperar un texto que ya había quedado superado o preguntar por una modificación que debería haberse olvidado.

**Origen.** Residuo de la corrección de H341. La comprobación de versiones se hace al consultar las ediciones pendientes, mientras que el historial puede descartarse antes.

**Impacto.** Recuperación innecesaria de un texto antiguo de la misma persona. No he identificado un envío automático, una sobrescritura del servidor ni una exposición a otra cuenta en esta secuencia.

**Propuesta mínima.** Comprobar las ediciones obsoletas antes de descartar el historial de la conversación o al incorporar una versión posterior confirmada.

El recorrido de `Arnes75.java:71-75` consulta inmediatamente los pendientes después de recibir la versión nueva, por lo que no cubre este orden.

### R443 — Baja — La recuperación tardía de identidad no actualiza inmediatamente las burbujas privadas ya dibujadas

**Archivos** `PrivateChatView.java:122,769-776,943-947`, `ChatView.java:410-415`, `mutaciones/Arnes75.java:77`.

**Escenario**

1. El escritorio arranca sin conocer todavía `userId`.
2. Se abre una conversación privada y se dibujan mensajes propios mientras sigue pendiente la consulta de identidad.
3. La consulta termina correctamente y se actualiza la sesión.
4. `ChatView` vuelve a dibujar sus mensajes familiares, pero los privados ya dibujados mantienen la presentación anterior hasta la siguiente actualización de su vista.

La nueva implementación de `isMine()` obtiene correctamente la identidad cuando vuelve a ejecutarse. La prueba de `Arnes75` llama directamente a ese método mediante reflexión y demuestra esa parte.

**Origen.** H342 era anterior a la tarea. Esta ronda corrige la lectura de identidad, aunque permanece el retraso visual descrito.

**Impacto.** Puede ser necesario actualizar o volver a abrir la conversación para que aparezcan las opciones de edición. No impide aprobar según el criterio acordado.

**Propuesta mínima.** Actualizar la conversación privada visible cuando termine la recuperación de identidad y comprobar las opciones reales de una burbuja ya existente.

## Resultado de la ronda anterior

| Hallazgo | Dictamen |
|---|---|
| R436 | Resuelto para cuentas con identificadores diferentes. Permanece la variante entre servidores descrita en R440. |
| R437 | Cerrado. Se impide abrir otra edición del mismo mensaje mientras su guardado está pendiente. |
| R438 | Cerrado en los recorridos originales. Las cuatro salidas voluntarias consultan los textos pendientes. |
| R439 | Cerrado en el recorrido solicitado. El arnés cuenta exactamente una suscripción válida y ninguna ajena. |
| H341 | Corregido en los recorridos ordinarios de actualización, borrado y vaciado. Quedan R441 y R442. |
| H342 | Corregida la consulta tardía de identidad. Queda la reserva visual R443. |

### Preguntas de salida y cambios automáticos

He contrastado `MainWindow.java:397-425,436-500,503-525,799-824,1331-1365`.

- El cambio manual de familia, el cierre de sesión, el cambio de servidor y el cierre de ventana comprueban `written()`.
- Cancelar la pregunta permite permanecer en la aplicación.
- La comprobación `sideMenu == asking` invalida la aceptación si se ha reconstruido la ventana durante el diálogo.
- La expulsión desconecta los chats y aplaza la transición mientras exista un diálogo modal.
- La salida retira el menú antes de esperar la respuesta de cierre de sesión.
- La sesión caducada mantiene la posibilidad de consultar lo escrito mientras la visita siga abierta.
- El cierre de una ventana que ya está mostrando el acceso no vuelve a preguntar por datos de la visita anterior.

No he encontrado otro escenario bloqueante de salida imposible, duplicación de guardados del mismo mensaje o mezcla de textos entre conversaciones en estos recorridos.

## Evaluación de las pruebas nuevas

| Prueba | Qué demuestra | Límite |
|---|---|---|
| `FamilyChangeScreenTest.kt:1021-1055` | Conservación tras restauración y separación entre identificadores distintos. | Mantiene fijo el servidor. No cubre R440. |
| `PendingEditsTest.java:15-83` | Conservación ante fallo, retirada al guardar o cancelar, versiones posteriores y separación entre conversaciones. | No intercala un vaciado anterior con una edición posterior. |
| `Arnes74.java:22-25,43-49` | Una conexión observada, una suscripción correcta y cero incorrectas. Retira conexiones en `onClosing`. | No comprueba una terminación abrupta mediante `onFailure`. |
| `Arnes75.java:45-65` | Exclusión de guardados simultáneos, recuperación tras fallo, cancelación de salidas y cambio confirmado de familia. | No reproduce la reconstrucción automática de la ventana con la pregunta delante. |
| `Arnes75.java:66-77` | Actualización, borrado y vaciado ordinarios, respuestas privadas tardías y consulta de identidad. | No cubre R441, R442 ni la actualización visual de R443. |
| `Arnes75.java:79-80` | Cierre de sesión confirmado y cierre posterior sin pregunta. | No prueba el cierre confirmado de la ventana con una edición todavía pendiente. |

Las pruebas aportan evidencia útil y las mutaciones demuestran sensibilidad ante numerosos fallos concretos. Los huecos adicionales de cobertura, por sí solos, no justifican otra ronda.

## Validación ejecutada

- Comprobado el commit completo solicitado y su relación con el commit posterior de coordinación `a53a3193`.
- Verificado que dicho commit posterior solo modifica el registro, el relevo y la evidencia.
- Comparados `diff-correccion.patch` y `diff-tarea.patch` con los respectivos diffs generados directamente por Git. Ambos coinciden tras normalizar los finales de línea.
- Calculado el SHA-256 de `evidencia.json` y del archivo de evidencia registrado. Ambos coinciden con la huella solicitada.
- Contrastados `base_commit`, `validated_commit`, alcance y ronda con el registro.
- Ejecutado `git diff --check` sobre Android y escritorio, con salida 0.
- Comprobada la ausencia de cambios en backend e infraestructura dentro del rango.
- Consultadas las tres colas con Node 24.24.0. Codex y Google Antigravity figuran pendientes de ronda 2.
- Recalculados los totales a partir de las entradas individuales de `tests.txt` y de los resultados de mutaciones y recorridos.

### Evidencia aportada por el implementador, contrastada documentalmente

| Validación | Resultado registrado |
|---|---:|
| Android | 858 pruebas, 0 omitidas, 0 fallos |
| Escritorio | 368 pruebas, 1 omitida, 0 fallos |
| Mutaciones Android | 55/55 detectadas |
| Mutaciones escritorio | 99/99 detectadas |
| Recorridos específicos | 116 comprobaciones correctas |
| Recorridos generales | 650 comprobaciones correctas |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas en ejemplos conocidos, 0 bloqueantes |

La prueba omitida pertenece a `TokenVaultTest`.

## Validación no ejecutada o incompleta

- `--authorship` se intentó ejecutar, pero terminó con `EPERM` al crear el directorio temporal `recetas-merge-tree-XXXXXX`. No queda validado por esta revisión.
- No ejecuté Gradle, Maven, compilaciones, mutaciones, arneses JavaFX ni escáneres de seguridad.
- No reproduje dinámicamente R440 a R443.
- No se ejecutó `owasp-compliance-checker`, que no está disponible en esta sesión. No declaro una certificación OWASP.
- Sin pruebas con expulsión en servidor real, teléfono físico, Android 15 o posterior, TalkBack, versión de publicación ni instalador.
- No modifiqué archivos, no realicé commits y no lancé subagentes.

## Cierre

**Solicito corregir únicamente R440 y R441 antes de aprobar.** Ambos afectan directamente a la propiedad o conservación del texto recuperado.

R442 y R443 pueden aplazarse. Las reservas del sprint 6 expresamente excluidas permanecen fuera de esta revisión.

**Revisión pendiente:** Google Antigravity, ronda 2, ámbito de diseño y riesgo según el registro.
