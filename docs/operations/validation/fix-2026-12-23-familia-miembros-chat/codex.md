Commit: f5101bac7fbbc014d928d5ce7ed707a0dbf83eab
Evidencia-SHA256: b2928b562ab0faca4426916507ade1ab4374adb44ddba32eb35523f2707c22b2
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `fix-2026-12-23-familia-miembros-chat` · Ronda 1 de 3.

La propagación explícita de la familia a los repositorios corrige buena parte de H151 y C1. Sin embargo, quedan respuestas tardías capaces de modificar el estado de otra familia o sesión. También hay una regresión en los indicadores de carga.

## Hallazgos que impiden aprobar

### R210 — Alta — El WebSocket anterior todavía puede modificar el estado de la familia nueva

**Ubicación:** `RecetasViewModel.kt:1313-1327,1397,1405-1406,1588-1590,1596-1597` y `ChatSocket.kt:96-103,118-121,172-189`.

**Origen:** Parcialmente anterior. La protección incorporada en esta tarea es incompleta.

**Escenario concreto.** Se cambia de A a B. El socket de A se desconecta, pero todavía tiene una devolución de llamada pendiente.

- Una actualización de presencia de A sustituye `_onlineUserIds` de B.
- Un aviso privado de A incrementa los contadores de B.
- Un fallo tardío del socket anterior puede marcar como desconectado el chat nuevo.
- Los mensajes sí tienen una comprobación nueva, pero se comprueba la identidad antes de actualizar el flujo desde el hilo de OkHttp. Entre ambas operaciones puede cambiar la familia.

`disconnect()` no garantiza que hayan terminado todas las devoluciones de llamada. `@Volatile` tampoco convierte la comprobación y la escritura en una operación indivisible.

**Propuesta mínima.** Identificar cada apertura de socket, invalidarla antes de desconectar y procesar sus devoluciones en el hilo principal, comprobando allí que la apertura sigue vigente. Aplicarlo también al socket de avisos, presencia, conexión y mensajes privados.

Añadir pruebas que entreguen eventos del socket anterior después del cambio y del cierre.

### R211 — Alta — Una respuesta de familias puede reactivar datos después del logout

**Ubicación:** `RecetasViewModel.kt:243-253,446-468,474-486`.

**Origen:** El problema de aceptar la respuesta anterior ya existía. Esta tarea amplía sus consecuencias al introducir `enterFamily()` en el cambio automático.

**Escenario concreto.**

1. `loadFamilyInfo()` inicia la consulta de familias de la sesión A.
2. La persona cierra sesión. Se limpia la sesión y el estado familiar.
3. Termina la consulta anterior.
4. `currentFamilyId` es ahora `null`, por lo que se selecciona la primera familia devuelta.
5. `enterFamily()` vuelve a establecer la familia y arranca las cargas de datos.

También puede suceder después de iniciar sesión con otra cuenta, si la respuesta anterior llega suficientemente tarde.

La comprobación de `_isLoggedIn` en `startChatBadge()` solo protege el arranque de ese socket. No protege la escritura de `_families`, `_familyInfo` ni `setActiveFamily()`.

**Propuesta mínima.** Vincular la consulta a la sesión que la inició y descartar su resultado antes de cualquier escritura si esa sesión ha terminado o se ha sustituido. Invalidar también las aperturas de ambos chats directamente al cerrar sesión.

Añadir una prueba con `CompletableDeferred`, logout y entrega posterior de la lista antigua.

### R212 — Alta — La identidad del chat no distingue dos aperturas sucesivas

**Ubicación:** `RecetasViewModel.kt:1265,1377-1392,1405-1406,1425-1431,1570-1584,1596-1597,1698-1701,1711-1714`.

**Origen:** El riesgo de respuestas antiguas era anterior. Las comprobaciones nuevas no cubren la reapertura del mismo chat.

**Escenario concreto.** Se abre el chat de A, se inicia una carga, se cierra y se vuelve a abrir A. La segunda carga termina primero. Después llega la primera.

La condición `chatFamilyId == family` vuelve a cumplirse y el historial antiguo puede sustituir al nuevo, incluidos sus cursores. En privado sucede lo mismo porque `OpenPrivateChat` es una `data class` cuya igualdad compara familia y conversación.

El caso también afecta a un recorrido A → B → A y a una limpieza pendiente que termine después de reabrir el chat.

**Propuesta mínima.** Crear una identidad distinta para cada apertura. Comparar esa identidad en todas las respuestas que modifiquen mensajes, paginación o carga. En privado puede emplearse identidad referencial de una instancia nueva por apertura.

Probar la entrega en orden inverso de dos cargas de la misma conversación.

### R213 — Alta — Las exportaciones tardías siguen abriendo el selector de compartir

**Ubicación:** `RecetasViewModel.kt:1531-1536,1721-1744`, `ChatScreen.kt:183,643-648` y `PrivateChatScreen.kt:185`.

**Origen:** Anterior, pendiente de resolver en las operaciones de chat modificadas.

**Escenario concreto.** Se solicita exportar una conversación privada de A, se cierra, se cambia de familia o se cierra sesión y finalmente llega la respuesta.

`onExported` y `onReady` se ejecutan sin comprobar que siga vigente la apertura original. La interfaz llama directamente a `shareChatText`, que abre un selector del sistema con el contenido anterior en `Intent.EXTRA_TEXT`.

No se produce un envío automático, pero sí se vuelve a ofrecer contenido privado después de abandonar su contexto.

**Propuesta mínima.** Comprobar la identidad de apertura y sesión inmediatamente antes de invocar el callback de exportación. Descartar el resultado si se ha cerrado o sustituido el chat.

### R214 — Media — Los indicadores de carga pueden permanecer activados después del cierre

**Ubicación:** `RecetasViewModel.kt:1382-1392,1409-1414,1421-1431,1574-1584,1600-1607`.

**Origen:** Regresión introducida en esta tarea.

**Escenario concreto.** Se abre un chat, comienza la petición y se cierra antes de recibir respuesta.

El cierre invalida `chatFamilyId` o `privateChat`, pero no restablece `_chatLoading` o `_privateChatLoading`. Cuando llega la respuesta, la nueva comprobación evita que se desactive la carga.

El estado queda en `true` hasta que otra apertura consiga terminar su propia carga. En privado también afecta a la paginación pendiente.

No he demostrado un indicador visible permanente durante la siguiente apertura, porque una carga nueva correcta puede restablecerlo. El estado incorrecto tras el cierre sí se deduce directamente del código.

**Propuesta mínima.** Restablecer los respectivos indicadores en `closeChat()` y `closePrivateChat()`. Limpiar también los cursores privados y `hasMore` al cambiar de conversación, para no conservar la paginación anterior si falla la carga nueva.

Ampliar las pruebas existentes con aserciones inmediatamente después del cierre y después de entregar la respuesta tardía.

## Hallazgos que pueden ir a una tarea posterior

### R215 — Media — La restauración de la foto tras la muerte del proceso no está demostrada de extremo a extremo

**Ubicación:** `ProfileScreen.kt:363-369,404`, `RecetasApp.kt:379,684` y `FamilyInViewTest.kt:137-150`.

**Origen:** La conservación de la familia es nueva. La navegación mediante `remember` ya existía.

`rememberSaveable` conserva correctamente el identificador de la familia para la que se abrió el selector. Sin embargo, `MainShell` mantiene la pestaña mediante `remember`, con `RECIPES` como valor inicial.

Si Android termina el proceso mientras está abierto el selector, al recrear la actividad puede no componerse Perfil y, por tanto, no registrarse inmediatamente su launcher.

La prueba nueva invoca directamente `uploadFamilyAvatar(A, ...)`. Demuestra que el ViewModel utiliza A y evita sustituir la información de B. No demuestra la restauración del selector ni la entrega del resultado tras recrear la actividad.

**Propuesta mínima.** Restaurar la pestaña o mantener el launcher en un nivel de composición estable. Añadir una prueba de recreación y entrega del resultado pendiente.

Es aplazable respecto al aislamiento familiar porque no he encontrado en esta ruta una sustitución automática de A por B. Debe limitarse la afirmación de que la recuperación completa ya está verificada.

### R216 — Media — El aviso del cambio automático puede perderse al cerrar un chat

**Ubicación:** `RecetasViewModel.kt:455-459`, `RecetasApp.kt:384-387,406-413,454-465` y `FamilyInViewTest.kt:153-177`.

**Origen:** Interacción nueva entre el aviso de `enterFamily()` y el tratamiento anterior de los mensajes.

Si cambia automáticamente la familia mientras hay un chat abierto, se emite el aviso al cambiar el estado familiar. El colector principal descarta los mensajes mientras considera abierto el chat. La propia pantalla del chat está a punto de desaparecer.

Existe una ventana en la que el aviso puede consumirse sin permanecer visible después de volver a la pantalla principal.

La prueba comprueba la emisión en el flujo, pero no su presentación después del cambio.

**Propuesta mínima.** Conservar el aviso de cambio automático hasta que pueda mostrarlo la pantalla principal. Verificarlo mediante una prueba de interfaz con el chat abierto.

## Comprobaciones favorables

- Las operaciones de invitar, cambiar rol, editar y expulsar reciben explícitamente la familia desde Perfil hasta la API.
- La subida de la foto conserva la familia seleccionada antes de abrir la galería.
- Los repositorios de chat reciben la familia explícitamente en historial, envío, imágenes, edición, borrado, limpieza y exportación.
- `enterFamily()` reúne la entrada elegida y la automática, incluyendo el cierre del chat privado que faltaba anteriormente.
- Las respuestas HTTP de historial y envío de A quedan descartadas en los casos probados de cambio a B y de cambio a otra conversación.
- Los diálogos y las aperturas de chat utilizan la familia como clave de composición.

## Evaluación de las pruebas

| Comprobación | Evidencia |
|---|---|
| Operaciones de miembros dirigidas a A mientras está activa B | Cubierta |
| Lista de miembros de B protegida frente a cambios de A | Cubierta |
| Cierre de diálogos al cambiar de familia | Cubierta |
| Entrada automática con otra familia disponible | Cubierta |
| Historial y envío HTTP tardíos entre familias o conversaciones distintas | Cubierta |
| Familia transmitida a la subida de foto | Cubierta mediante doble de repositorio |
| Eventos tardíos del WebSocket anterior | No cubierta |
| Logout con consultas pendientes | No cubierta |
| Reapertura del mismo chat con respuestas desordenadas | No cubierta |
| Restablecimiento de indicadores de carga al cerrar | No cubierta |
| Exportación tardía tras cerrar o cambiar de sesión | No cubierta |
| Recuperación real del selector tras muerte del proceso | No cubierta |

En `FamilyInViewTest.kt:59-65`, el doble de socket conserva el callback de conexión, pero no los de mensajes, presencia o avisos. Por tanto, las pruebas nuevas no demuestran el descarte de esos eventos tardíos.

En `FamilyChangeScreenTest.kt:108-127`, se comprueba el cierre del chat familiar y de la bandeja privada. No se llega a abrir una conversación privada concreta.

## Validación ejecutada

- Revisado el rango `af379d1c5302352dc71bf832a549ed9886f5e8c3..f5101bac7fbbc014d928d5ce7ed707a0dbf83eab`.
- Confirmada la coincidencia del parche Android facilitado con el diff del rango.
- Comprobadas las 11 rutas Android declaradas en la evidencia.
- Verificada la coincidencia de la huella SHA-256 de `evidencia.json`, la evidencia versionada y el registro.
- `git diff --check` terminó con código 0.
- Contrastados los resultados de `tests.txt`. Las 42 suites suman **474 pruebas, 0 omitidas, 0 fallos y 0 errores**.
- Revisado `scan.txt`. Semgrep registra cero hallazgos y TruffleHog tres resultados no verificados en ejemplos, sin bloqueantes según el informe.
- Consultadas las colas de revisión con Node 24.24.0.
- Revisión estática de los aspectos aplicables de OWASP relativos al aislamiento de datos, sesión y gestión de estados excepcionales.

## Validación no ejecutada o incompleta

- `--authorship` no pudo finalizar. El entorno de solo lectura rechazó la creación del directorio temporal `recetas-merge-tree` con `EPERM`.
- No ejecuté Gradle, Maven, compilaciones ni pruebas Android, conforme al encargo.
- No repetí Semgrep ni TruffleHog.
- No pude verificar independientemente los 40 errores introducidos deliberadamente. Los resultados detallados de esas mutaciones no constan en las entradas facilitadas.
- Sin pruebas en emulador, dispositivo físico, compilación release ni muerte real del proceso.
- Sin verificación OWASP automatizada adicional. No se declara un PASS.
- Sin modificaciones de archivos, commits ni subagentes.

## Cierre

**Impiden aprobar R210, R211, R212, R213 y R214.** R215 y R216 pueden registrarse para una tarea posterior con las limitaciones señaladas.

Recomiendo corregir los cinco primeros mediante una identificación común de cada apertura y sesión, invalidación explícita al cerrar y pruebas deterministas de respuestas tardías.

Queda pendiente la revisión independiente de Google Antigravity y, tras las correcciones y la renovación de la evidencia, la ronda 2 de Codex.
