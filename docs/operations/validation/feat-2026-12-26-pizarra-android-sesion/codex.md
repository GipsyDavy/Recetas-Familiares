Commit: 67db824e43cb2ae125e2f4e4ba8e76bf475c86d7
Evidencia-SHA256: 2d5bbc77682f94a5a6ca8fd555e5b4929f775fc961e24c05b60880e693f61c81
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-26-pizarra-android-sesion`  
**Ronda:** 3 de 3.  
**Modalidad:** revisión independiente en solo lectura.

## 1. Dictamen

**R343 y R344 quedan cerrados.** No encuentro un nuevo defecto bloqueante en la corrección de esta ronda.

La combinación de cancelación, exclusión mutua, comprobación de vigencia y limpieza condicionada a la identidad de sesión resuelve los dos órdenes de ejecución que impidieron aprobar la ronda anterior.

En el rango completo encuentro cuatro reservas de alcance acotado.

| Hallazgo | Severidad | Origen | Decisión |
|---|---|---|---|
| R347. Recuperación de una sesión incompleta al reiniciar el proceso | Media | Anterior, persiste en las rutas modificadas | Aplazable al 6.2 |
| R348. Las notas pueden quedar inaccesibles en horizontal con letra grande | Media | Introducido por la nueva distribución | Aplazable antes de publicar Android |
| R349. Una confirmación de compra puede sobrevivir a la pérdida de permisos | Media | Anterior, protección incompleta | Aplazable al 3.2 |
| R350. La prueba de tres accesos no distingue cuál de los dos últimos entró | Baja | Prueba nueva | Aplazable |

**Ninguno de estos cuatro hallazgos impide aprobar el commit para su integración.** La publicación de una versión Android requiere atender las reservas correspondientes y completar la validación física pendiente.

## 2. Cierre de los bloqueantes anteriores

### R343 — Alta — Cerrado

Archivos revisados:

- `data/repository/Repositories.kt:435-464`
- `ui/RecetasViewModel.kt:252-274`
- `core/SessionStore.kt:169-187,194-197`
- `data/remote/RequestSessionTest.kt:385-415`

La corrección cubre el caso en que la consulta de familias ya ha terminado excepcionalmente, pero su continuación todavía no se ha ejecutado cuando llega la cancelación.

El nuevo recorrido tiene las garantías necesarias:

1. Una `CancellationException` de la consulta se propaga.
2. Una excepción ordinaria permite continuar sin rol, conservando el comportamiento previsto ante problemas de conexión.
3. `currentCoroutineContext().ensureActive()` comprueba también la cancelación producida después de haberse entregado excepcionalmente la respuesta.
4. Si el intento está cancelado, `sessionStore.clear(session)` elimina exclusivamente la sesión que abrió ese intento.
5. `sessionStore.during(session)` impide establecer la familia si la sesión ya terminó.
6. El `ViewModel` comprueba `isActive` antes de comunicar un fallo.

Considero suficiente la comprobación de vigencia en el repositorio para el recorrido actual desde la pantalla de entrada. Entre esa comprobación y la publicación de `_isLoggedIn.value = true` no encuentro un punto de suspensión que permita intercalar otro toque en el hilo principal.

La prueba nueva cubre los dos puntos de espera y comprueba el estado final, la ausencia de token de acceso y familia, la ausencia de credenciales de Ana al comenzar el acceso de Luis y el único error comunicado.

La mutación `k10`, que elimina `ensureActive()`, figura como detectada precisamente por esa prueba.

**Conclusión:** queda corregido el escenario de R343.

### R344 — Alta — Cerrado

Archivos revisados:

- `ui/RecetasViewModel.kt:252-274,303-317`
- `data/repository/Repositories.kt:435-464`
- `core/AppContainer.kt:76-80`
- `data/remote/RequestSessionTest.kt:418-449`

El cambio de `cancelAndJoin()` por un `Mutex` compartido entre los intentos del mismo `ViewModel` elimina la dependencia de una cadena de esperas entre trabajos.

El recorrido relevante es el siguiente:

| Momento | Luis | Segundo intento | Tercer intento |
|---|---|---|---|
| Empieza el vaciado | Posee el cerrojo | — | — |
| Se pulsa nuevamente | Cancelado, aún vaciando | Espera el cerrojo | — |
| Se pulsa por tercera vez | Sigue poseyendo el cerrojo | Cancelado | Espera el cerrojo |
| Termina el vaciado | Sale y libera el cerrojo | No ejecuta el acceso | Puede comenzar |

La cancelación de quien espera no libera el cerrojo de quien está vaciando Room.

También se mantiene `wipeJob?.join()` dentro de la sección protegida para esperar un vaciado anterior provocado por el cierre de sesión.

No encuentro una dependencia circular entre `wipeJob`, `oneLogin` y `clearLocalData`. El vaciado de producción se ejecuta en `Dispatchers.IO` y no necesita adquirir `oneLogin` para terminar.

La prueba retiene deliberadamente el vaciado y comprueba que ningún intento posterior llega al servidor ni instala credenciales hasta su finalización. Repite el recorrido con el mismo propietario anterior y con uno distinto.

La mutación `k9`, que retira la exclusión mutua, figura como detectada.

**Conclusión:** queda corregido el escenario de R344. La reserva R350 afecta a la precisión de la prueba, sin invalidar la comprobación del vaciado.

## 3. Hallazgos nuevos

### R347 — Media — Una sesión incompleta puede aportar credenciales al acceso siguiente tras reiniciar el proceso

**Anterior a esta tarea. Aplazable al 6.2.**

Archivos:

- `core/SessionStore.kt:52-53,62-73`
- `data/repository/Repositories.kt:431-432,446-459`
- `data/remote/SessionCallFactory.kt:20-23`
- `data/remote/AuthInterceptor.kt:16-25`
- `data/remote/TokenRefreshAuthenticator.kt:31-39`

**Escenario concreto**

1. Ana supera `api.login()`.
2. `sessionStore.open()` persiste sus tokens y su identidad.
3. La consulta de familias sigue pendiente.
4. Android termina el proceso después de persistirse las preferencias y antes de establecerse la familia.
5. Al arrancar de nuevo, `SessionStore` reconstruye una identidad de sesión porque existe `accessToken`.
6. `AuthRepository.isLoggedIn` devuelve `false` porque falta `familyId`, de modo que se presenta la pantalla de entrada.
7. Luis intenta entrar en el mismo servidor.
8. `SessionCallFactory` puede etiquetar su petición con la sesión incompleta de Ana y `AuthInterceptor` añadir el token de Ana.

La terminación del proceso no garantiza la ejecución del `catch` que limpia una corrutina cancelada.

Además, ante un 401, la petición etiquetada puede activar la renovación de esa sesión anterior.

**Impacto**

La petición de acceso de Luis puede llevar una autorización perteneciente a Ana. No he encontrado evidencia de que esto permita entrar como Ana ni de que el servidor entregue datos de otra cuenta por ese motivo.

El defecto existía en la base. El repositorio ya persistía los tokens antes de consultar la familia y el interceptor anterior utilizaba el token disponible. La nueva identidad de sesión tampoco distingue una sesión reconstruida incompleta.

**Propuesta mínima**

- Impedir que el acceso público utilice credenciales de una sesión anterior.
- Descartar al arrancar las sesiones incompletas que tengan tokens pero carezcan de familia, preservando los datos necesarios para determinar el propietario de la caché y los vaciados pendientes.
- Añadir una prueba que reconstruya `SessionStore` desde las mismas preferencias después de `open()` y antes de `setActiveFamily()`, y compruebe la cabecera real del siguiente acceso.

No reabre R343, cuyo escenario requiere una cancelación dentro del proceso vivo.

### R348 — Media — Las notas pueden quedar inaccesibles en horizontal con letra grande

**Introducido por la nueva distribución. Aplazable para la integración. Conviene corregirlo antes de publicar Android.**

Archivos:

- `ui/MainSections.kt:67-85,90-102`
- `ui/RecetasApp.kt:587-625,700-705`
- `ui/NotesScreens.kt:96-98,124-149`
- `ui/FamilyChangeScreenTest.kt:467-482`

**Escenario concreto**

En un teléfono de 568 × 320 dp, en horizontal y con escala de letra de 2:

1. Se abre Familia.
2. La barra superior y la navegación inferior consumen parte de los 320 dp disponibles.
3. `FamilyScreen` dispone los chats en dos filas cuando `fontScale >= 1.4`.
4. Las dos tarjetas requieren como mínimo 120 dp, más separación y márgenes.
5. Debajo se coloca `NotesScreen`, con sus propios márgenes, buscador y separación anterior a la lista.

Solo las tarjetas y sus separaciones consumen un mínimo de 136 dp. Con la altura habitual de las dos barras de navegación de la aplicación queda un espacio residual insuficiente para el buscador y las notas, incluso antes de considerar todos los márgenes del sistema.

La columna exterior no se desplaza. La `LazyColumn` de notas únicamente puede desplazarse dentro del espacio que recibe.

La consecuencia es que una lista existente puede quedar sin altura útil para consultar sus notas.

En la base, Notas tenía una pestaña independiente y no reservaba permanentemente ese espacio para los chats.

**Límite de la prueba actual**

`conLetraGrandeSePuedeLlegarAGuardarUnaNota` comprueba 320 × 568 dp, en vertical y componiendo `FamilyScreen` directamente. No incluye las dos barras de `RecetasApp` ni prueba la consulta de una lista con notas en horizontal.

Por tanto, valida la corrección del formulario de R328, pero no descarta este escenario.

**Propuesta mínima**

Adaptar la disposición de los chats a la altura disponible o incorporarlos a la superficie desplazable de Familia cuando la altura sea limitada.

Añadir una prueba con `RecetasApp`, 568 × 320 dp y letra al doble que permita localizar y pulsar una nota existente, abrirla y volver.

Este hallazgo es una deducción estática de las restricciones de medida. No lo he reproducido en un dispositivo.

### R349 — Media — Las confirmaciones de compra sobreviven a la pérdida de permisos

**Anterior a la tarea. Aplazable al 3.2.**

Archivos:

- `ui/RecetasApp.kt:772-778,828-848,864-866,920-928`
- `ui/RecetasViewModel.kt:492-504,992-998`
- `data/repository/Repositories.kt:1618-1648`

**Escenario concreto**

1. Una administradora abre la confirmación de borrado de una lista.
2. Mientras permanece abierta, llega una actualización de las familias que cambia su rol a `MEMBER`.
3. `canEdit` pasa a `false`.
4. Desaparecen las opciones de administración de las filas, pero `confirmDelete` permanece porque su clave únicamente incluye `activeFamilyId`.
5. Todavía puede pulsarse «Borrar».
6. `deleteList()` comprueba que la lista pertenece a la familia activa, pero no vuelve a comprobar el permiso antes de marcarla como borrada localmente.

El mismo patrón existe en el cambio de nombre y en la edición de productos ya abierta.

**Impacto**

Una operación iniciada mientras se disponía de permisos puede modificar el estado local después de perderlos. El servidor conserva su control de autorización y puede rechazar la sincronización.

No he encontrado aquí una escritura autorizada en el servidor contra otra familia.

La base ya permitía que esos diálogos sobrevivieran a la pérdida de permisos. La modificación actual mejora el cambio de familia y mantiene este caso pendiente.

La función nueva de añadir ingredientes desde una receta sí comprueba el permiso durante la escritura, por lo que este hallazgo no invalida aquella corrección.

**Propuesta mínima**

- Retirar o invalidar las confirmaciones que estaban abiertas cuando se pierde `canEdit`.
- Volver a comprobar el permiso de administración antes de aplicar la escritura local.
- Probar la retirada del rol con los diálogos abiertos, verificando que no se genera una modificación local pendiente.

### R350 — Baja — La prueba de tres accesos no distingue el segundo intento del tercero

**Introducido en las pruebas de esta ronda. Aplazable.**

Archivo:

- `data/remote/RequestSessionTest.kt:432-447`

**Escenario concreto**

La prueba ejecuta dos veces consecutivas:

```kotlin
viewModel.login("ana", "clave") { }
```

Después comprueba que solo se registra una entrada de Ana y termina instalado `ana-1`.

Esto demuestra que, tras el vaciado retenido, únicamente uno de esos dos intentos alcanza el servidor. También demuestra que no empieza prematuramente.

Sin embargo, una implementación incorrecta que dejara continuar al segundo intento y descartara el tercero podría producir exactamente la misma secuencia y el mismo token final.

**Propuesta mínima**

Utilizar identidades diferentes para los dos intentos posteriores a Luis. Por ejemplo, solicitar primero Bea y después Ana, y comprobar que el registro no contiene ningún acceso de Bea y que termina instalado el token de Ana.

Mantendría las dos variantes sobre el propietario anterior de la caché.

## 4. Revisión del rango completo

### Sesión, servidor y renovación

Se mantienen las protecciones relevantes para la tarea:

- La identidad de sesión cambia con cada apertura, incluso para la misma persona.
- Las llamadas preparadas mediante Retrofit conservan la identidad capturada.
- Una petición preparada sin sesión no adquiere automáticamente la de una persona que entra después.
- Una petición etiquetada con una sesión terminada no obtiene los tokens de la nueva.
- Una renovación tardía no modifica ni elimina una sesión distinta.
- El cambio de servidor cancela el acceso pendiente y limpia primero la sesión.
- Se conserva el estado anterior de entrada antes de efectuar el cambio de servidor para decidir el vaciado.
- Los fallos de red durante la renovación no provocan por sí mismos el cierre de sesión.

No encuentro un bloqueo permanente introducido por el nuevo `Mutex`, ni un recorrido ordinario en el que el acceso vigente quede cancelado por el intento anterior.

La exclusión mutua cubre los accesos del mismo `ViewModel`. No permite declarar resuelto todo R26 para otros ciclos de vida o instancias.

Permanece R347 para la reconstrucción de una sesión incompleta.

### Familia, cuenta, sincronización y permisos

He revisado especialmente:

- `ui/SharedComposables.kt:36-39`
- `ui/RecetasApp.kt:411-448,683-705`
- `ui/RecipeBookScreen.kt:89-115,141-175`
- `ui/RecipeDetailScreen.kt:179-195,249-267`
- `ui/RecetasViewModel.kt:488-534,964-989,1246-1282`
- `data/repository/Repositories.kt:844-851,1650-1681`

Se conserva el filtrado por familia de las colecciones que pueden mantener temporalmente valores anteriores.

La selección de receta, el modo cocina y los elementos pendientes de borrado revisados se invalidan al cambiar de familia. La receta anterior deja de participar en la animación al cambiar la clave familiar.

La incorporación de ingredientes a la compra conserva explícitamente la familia de origen, comprueba la identidad de cuenta y el permiso, y agrupa la creación de la lista y de su primer producto en la misma transacción.

No encuentro una reaparición de R324 ni R327 en esos recorridos.

La vinculación de las llamadas de sincronización a la sesión conserva los controles anteriores de usuario y generación de caché. Continúan siendo necesarios los controles de aceptación de respuestas tardías ya previstos para el 6.2.

Permanece R349 para las operaciones anteriores de compra.

### Fotografías

Se mantiene la captura de la sesión antes de pasar a `Dispatchers.IO` en las cinco rutas examinadas:

- Chat familiar.
- Chat privado.
- Fotografía de receta.
- Fotografía de perfil.
- Imagen de grupo.

La subida de la fotografía de receta recibe ahora la familia explícita y comprueba la existencia de la receta en ella.

No encuentro una reaparición de R335, R338, H281 ni del falso éxito original de R341.

R340, R345 y R346 siguen siendo reservas diferenciadas y correctamente aplazadas. La protección de la petición saliente no garantiza por sí sola la vigencia de una respuesta que ya está llegando ni la del aviso posterior.

### Conversaciones y avisos

Se mantienen:

- La numeración de las solicitudes para abrir conversaciones.
- La separación de la composición por identificador de conversación.
- El destino explícito de los envíos, imágenes y vaciado privado.
- La comprobación de la identidad de apertura para las respuestas del historial.
- La invalidación de los eventos de conexiones cerradas.
- La separación de las consultas de novedades respecto a las aperturas posteriores de una sección.
- La retirada de los avisos familiares de compra al cambiar de familia.

No encuentro una reaparición demostrable de R325, R330 o R331.

Mantengo el aplazamiento de R336 y R337 al 3.2 y de las cuestiones conocidas de avisos y ciclo de sesión del chat al 6.2.

### Funciones y navegación

En el recorrido estático se conservan los accesos principales a recetas, cocina, menú, compra, despensa, notas, chats, perfil, servidor, gestión familiar y búsqueda global.

También permanece la posibilidad de abrir una receta desde el menú aunque esté oculta por el filtro de despensa.

La reserva funcional nueva es R348. La existencia de los controles en la composición no garantiza que reciban espacio suficiente en todas las configuraciones.

## 5. Qué demuestran realmente las pruebas

| Prueba o conjunto | Valoración |
|---|---|
| Fallo entregado antes de cancelar el acceso | Suficiente para R343 en los dos puntos de espera examinados |
| Tres intentos con vaciado retenido | Suficiente para R344. Falta distinguir los dos últimos intentos |
| Dos toques con servidor local | Complementa la comprobación de cancelación y publicación del último acceso |
| Cambio de servidor durante el acceso | Comprueba los escenarios simulados de cancelación. No constituye una prueba entre dos servidores independientes |
| Cinco rutas de fotografías | Comprueba la preparación anterior y posterior al cambio de cuenta, las solicitudes observadas y los avisos examinados |
| Fotografía de receta | Comprueba la familia utilizada y el tratamiento del fallo cuando la receta no existe |
| Formulario de notas con letra grande | Comprueba el formulario en vertical. No cubre R348 |
| Mutaciones `k2`, `k3`, `k8`, `k9` y `k10` | Los resultados aportados son coherentes con las protecciones que pretenden comprobar |

### Estabilización de `finish`

En `RequestSessionTest.kt:489-516`, la nueva espera añade una barrera práctica después de `joinAll()` ocupando los trabajadores de `Dispatchers.IO`.

Es una mejora frente a comprobar inmediatamente los mensajes tras la finalización del trabajo observado. Resulta coherente con la inestabilidad descrita.

Tiene dos límites:

- Depende de la configuración y del comportamiento del planificador de IO.
- No espera directamente una confirmación emitida por el colector de mensajes.

Considero aceptable la estabilización para esta ronda. Una futura mejora sería sincronizar explícitamente la recepción del mensaje esperado o controlar el dispatcher del colector.

El resultado comunicado de 0 fallos en 150 ejecuciones no lo he reproducido personalmente.

## 6. Validación ejecutada

He realizado las siguientes comprobaciones en solo lectura:

| Comprobación | Resultado |
|---|---|
| Existencia y resolución del commit solicitado | Correcta |
| Resolución de la base `53ca3d38` y la ronda anterior `02a04be` | Correcta |
| SHA-256 de `evidencia.json` | Coincide exactamente |
| Correspondencia del commit y la base declarados en la evidencia | Correcta |
| Comparación del código Android local con el commit solicitado | Sin diferencias |
| Correspondencia de rutas e índices Git del parche Android completo | 62 archivos, coincide |
| Correspondencia de rutas e índices Git de la corrección Android | 3 archivos, coincide |
| `git diff --check` del rango Android | Código de salida 0 |
| Consulta de las tres colas de revisión | Ejecutada |
| Consulta de la plaza de Codex | Pendiente, ronda 3 |
| Recuento independiente de `tests.txt` | 51 grupos, 633 pruebas, 0 omitidas y 0 fallos o errores |
| Recuento de los resultados de mutación | 116 entradas detectadas |
| Revisión de los cambios de sesión, peticiones, sincronización, navegación y pruebas | Ejecutada mediante análisis estático |
| Revisión de los informes anteriores y del escaneo aportado | Ejecutada |

El `HEAD` local es `7d946638a4adb53c03ef880f6d15a149d428350a`. Las diferencias posteriores al commit revisado corresponden al registro, relevo y evidencia de coordinación. El código Android coincide con el objeto de esta revisión.

### Evidencia de seguridad aportada

`scan.txt` declara:

- Semgrep con cinco paquetes locales y cero hallazgos.
- TruffleHog con tres coincidencias no verificadas en ejemplos de prueba o documentación.
- Cero hallazgos bloqueantes.

He aplicado los criterios pertinentes de `owasp-security` y VibeSec al análisis de autenticación, control de acceso, aislamiento familiar y tratamiento de errores.

El comprobador `owasp-compliance-checker` no está disponible en este entorno. No declaro un cumplimiento OWASP automatizado.

### Incidencia del validador de gobernanza

He intentado ejecutar:

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship
```

El proceso terminó con código 1 por falta de permiso para crear un directorio temporal mediante `mkdtemp` durante la comprobación de fusiones.

La restricción de solo lectura impide completar esa comprobación. No atribuyo este fallo al contenido del registro ni lo presento como una validación favorable.

## 7. Validación no ejecutada

- Gradle, Maven y compilaciones.
- Reejecución independiente de las 633 pruebas Android.
- Reejecución de las 116 mutaciones.
- Repetición de las 150 ejecuciones de estabilidad.
- Semgrep y TruffleHog independientes.
- Reproducción dinámica de R347 a R350.
- Pruebas contra dos servidores independientes.
- Teléfono físico, TalkBack y Android 15 o posterior.
- Comprobación física de `Hyphens.Auto`.
- Validación completa de autoría y `--gate`.

No he modificado archivos, generado commits, actualizado el registro, lanzado subagentes ni realizado operaciones de integración.

## 8. Decisión final

**Impide aprobar:** ningún hallazgo nuevo demostrado en el ámbito de esta revisión.

**Puede continuar en tareas posteriores:**

- **3.2:** R349, junto con R329, R336 y R337.
- **6.2:** R347, junto con las cuestiones anteriores de sesión, R340, R345, R346 y H282.
- **Antes de publicar Android:** R348 y las comprobaciones físicas de accesibilidad y disposición.
- **Mejora de pruebas:** R350.

Los demás aplazamientos documentados conservan su clasificación anterior.

**Revisión pendiente:** Google Antigravity, ronda 3, ámbito de diseño, accesibilidad y coherencia documental, según el registro consultado.

Mi revisión es favorable con reservas. R343 y R344 quedan cerrados. La aprobación global de la tarea H sigue dependiendo de la segunda revisión, del registro de los informes y de las comprobaciones de gobernanza correspondientes.
