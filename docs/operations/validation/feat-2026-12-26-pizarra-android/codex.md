Commit: 70443cc33b6b11f9395b962b225dbf992e9987d8
Evidencia-SHA256: 174d0fce7792eb00077bbb4b53de0d3fcd7e417958226c88e938b96240ca684b
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 2 de 3.** R327 y R328 quedan cerrados en sus escenarios originales. El impedimento para aprobar es R330, por el riesgo de confirmar una operación sobre una conversación privada distinta de aquella en la que se inició. El mecanismo que permite el fallo es anterior a la tarea y permanece en la nueva implementación compartida del chat.

## 1. Dictamen sobre las correcciones

| Hallazgo | Dictamen |
|---|---|
| R327 | **Cerrado.** Las listas se filtran por familia antes de utilizarlas y la transición de la receta se reinicia al cambiar de familia. |
| R328 | **Cerrado.** El formulario admite desplazamiento vertical y la prueba alcanza ambos botones con letra al doble. |
| R329 | Sigue aplazado al sprint 3.2. No condiciono esta aprobación a resolverlo. |
| H277 | Corrección coherente con el problema. La prueba comprueba la distribución del texto y el truncamiento en el caso representado. |
| H278 | Corregido por inspección del código. Falta una prueba específica del ajuste de vibración. |

### R327 — Aislamiento de las listas

Referencias:

- `ui/SharedComposables.kt:36-39`
- `ui/RecetasViewModel.kt:190`
- `ui/RecetasApp.kt:411-423`
- `ui/RecipeBookScreen.kt:90-105,141-146,204-213`

`collectOf` descarta las filas cuya familia no coincide con la activa, incluso cuando el flujo conserva los resultados anteriores. El acceso directo al flujo de sesión elimina la copia intermedia que podía retrasar la identificación de la familia.

La combinación de `remember(activeFamilyId)` y `key(activeFamilyId)` elimina la selección anterior y su transición de salida. En el recorrido revisado, la retirada de `here` y `unattended()` está justificada.

Los mapas de portadas, favoritas e ingredientes se consultan mediante identificadores de recetas previamente filtradas. No he encontrado una vía nueva de exposición de la familia anterior mediante esos mapas.

### R328 — Acceso a los controles de notas

Referencias:

- `ui/NotesScreens.kt:269-293`
- `ui/MainSections.kt:67-85`
- `ui/FamilyChangeScreenTest.kt:419-434`

La incorporación de `verticalScroll` permite alcanzar los controles inferiores cuando las tarjetas de chat ocupan dos filas. La prueba distingue correctamente el formulario desplazable del anterior.

No he identificado un nuevo bloqueante causado por las correcciones posteriores a `5a5f8a6`.

## 2. Hallazgos del rango completo

Las rutas de producción siguientes son relativas a `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`.

### R330 — Alta — Una respuesta tardía puede trasladar un borrador o una confirmación de borrado a otro chat privado

**Impide aprobar. Mecanismo heredado y conservado en la reimplementación del chat.**

Archivos:

- `ui/ProfileScreen.kt:465,848-853`
- `ui/RecetasApp.kt:503-509,710-715`
- `ui/ConversationsScreen.kt:51-66`
- `ui/PrivateChatScreen.kt:14-28,46-54`
- `ui/ChatSheet.kt:180-196,246-248,286-288`
- `ui/RecetasViewModel.kt:1551-1562,1572-1577,1665-1684,1724-1729`

**Escenario concreto**

1. En Perfil, la persona pulsa el botón de mensaje privado de un miembro A.
2. La petición para crear o recuperar esa conversación tarda en contestar.
3. Antes de recibir respuesta, pulsa el botón de otro miembro B.
4. Contesta primero B. Se abre su conversación.
5. La persona abre «Borrar chat para mí» y deja pendiente la confirmación.
6. Contesta la petición anterior de A. La cuenta y la familia siguen siendo las mismas, por lo que supera las comprobaciones de `createOrGetConversation`.
7. `initialConversation` cambia a A. `ConversationsScreen` actualiza la conversación seleccionada y el `DisposableEffect` de `PrivateChatScreen` cambia la conexión.
8. `ChatSheet` permanece en la misma posición de composición. Su `confirmClear`, almacenado mediante `remember` sin identificador de conversación, continúa activo.
9. Al confirmar, `clearPrivateChat()` obtiene el chat privado vigente, que ahora es A. Se oculta el historial de A aunque la confirmación se inició en B.

El diálogo no identifica al destinatario.

Existe además una variante con el borrador y el selector de imágenes. El texto y el lanzador sobreviven al cambio de conversación. Si se devuelve una imagen cuando ya está conectada la conversación A, `sendPrivateImage()` toma la conversación vigente y puede enviar allí una imagen elegida desde B.

**Causa**

Se protege la identidad de la cuenta y de la familia, pero no la intención de navegación entre dos conversaciones de la misma cuenta y familia.

La numeración de `loadConversations()` ordena las respuestas de la bandeja. No ordena las peticiones de `createOrGetConversation()`.

El `DisposableEffect` identifica correctamente la conexión, pero los estados interactivos de `ChatSheet` carecen de esa misma frontera.

**Distinción respecto a la base**

He contrastado el comportamiento con `53ca3d3`. La implementación anterior ya conservaba el borrador y la confirmación mediante `remember` sin identificador de conversación, y admitía varias solicitudes de apertura pendientes.

No atribuyo a esta tarea el origen de la carrera. La considero relevante para su aprobación porque se ha sustituido la implementación de ambas pantallas de chat por `ChatSheet`, que vuelve a implementar esos estados y las conexiones con las acciones sensibles. El riesgo afecta directamente a la confidencialidad de los mensajes y al destinatario de una operación irreversible.

**Propuesta mínima**

1. Numerar las solicitudes de apertura de conversaciones privadas y descartar las respuestas que ya no correspondan a la última intención de navegación.
2. Componer el contenido privado con `key(conversation.conversationId)` para que un cambio de interlocutor elimine el borrador, los diálogos y el estado visual anteriores.
3. Vincular el resultado del selector de imágenes y la confirmación de vaciado a la conversación que los inició. Si ya no coincide, descartar la operación.

**Prueba de regresión necesaria**

- Retener mediante respuestas controladas las aperturas de A y B.
- Resolver primero B.
- Abrir la confirmación de vaciado en B.
- Resolver después A.
- Verificar que nunca se llama a `clear` sobre A desde aquella confirmación.
- Repetir con un borrador y con una imagen pendiente.
- Comprobar que la navegación deliberada posterior a A sigue funcionando.

Las pruebas de conversaciones actuales no cubren esta secuencia.

### R331 — Media — Una respuesta de edición anterior puede cerrar la edición de otro mensaje

**Aplazable al sprint de formularios o al de chat. Comportamiento heredado.**

Archivos:

- `ui/ChatSheet.kt:182,289-291,520-540`
- `ui/RecetasViewModel.kt:1691-1708,1878-1894`

**Escenario concreto**

1. Se edita el mensaje A y se pulsa Guardar.
2. La respuesta tarda. El diálogo continúa visible y Cancelar sigue disponible.
3. Se cancela el diálogo y se abre la edición del mensaje B.
4. Se empieza a escribir en B.
5. Llega la respuesta favorable de A.
6. Su callback ejecuta `editing = null` y cierra el diálogo de B, perdiendo su borrador.

El mismo recorrido es posible en el chat familiar y en el privado.

La protección del borrador de envío frente a respuestas tardías no se aplica al diálogo de edición.

**Propuesta mínima**

Asignar una identidad a cada apertura del editor y permitir que el callback de guardado cierre únicamente esa apertura. Desactivar los envíos repetidos de la misma edición mientras está pendiente.

Añadir una prueba que resuelva el guardado de A después de empezar a editar B y compruebe que B conserva el texto.

### R332 — Media — Una cantidad positiva puede guardarse como cero al cambiar las raciones

**Introducido por la nueva función «+ Lista». Aplazable.**

Archivos:

- `data/repository/RecipeInput.kt:40,45-47,58`
- `data/repository/Repositories.kt:118-121`
- `ui/RecipeKitchen.kt:14-15,26-28`
- `ui/RecipeDetailScreen.kt:133,263-264,465`
- `ui/RecetasViewModel.kt:974-978`

**Escenario concreto**

1. Una receta válida para cuatro raciones contiene `0,001 kg` de un ingrediente.
2. Se reduce a una ración.
3. La cantidad calculada es `0,00025 kg`.
4. El detalle conserva la indicación de cantidad positiva inferior a `0,01`.
5. Al pulsar «+ Lista», el redondeo a tres decimales produce `0,000`.
6. `validItemFields` admite cero. El producto puede quedar guardado con cantidad cero y se comunica que se ha añadido correctamente.

La precisión de tres decimales está justificada por el almacenamiento existente. Falta tratar expresamente las cantidades positivas inferiores a su resolución.

**Propuesta mínima**

Detectar el caso `quantity > 0 && rounded == 0.0` antes de guardar. Evitar la confirmación de una cantidad cero y comunicar que la cantidad requiere otra unidad o introducirse manualmente.

Añadir un caso de prueba para `0,001 / 4`, además de los redondeos ordinarios ya cubiertos.

### R333 — Baja — El selector de raciones no permite recuperar las 100 originales

**Introducido por el nuevo detalle. Aplazable.**

Archivos:

- `data/repository/RecipeInput.kt:40`
- `ui/RecipeDetailScreen.kt:394-402,423-431`

**Escenario concreto**

Una receta válida tiene 100 raciones. Al abrirla aparece 100. Se pulsa una vez «Una ración menos» y pasa a 99. La acción para volver a 100 queda deshabilitada porque el selector admite exclusivamente `1..99`.

Para recuperar la preparación original hay que salir y volver a abrir la receta, perdiendo el estado temporal de preparación.

**Propuesta mínima**

Alinear el intervalo del selector con el del formulario, `1..100`, y comprobar el recorrido `100 → 99 → 100`.

### R334 — Baja — El modo cocina deja de ser accesible para recetas sin pasos

**Cambio funcional introducido por esta tarea. Aplazable.**

Archivos:

- `ui/RecipeDetailScreen.kt:302-312,582-594`
- `ui/CookingScreen.kt:166,209,234,314-320`
- `data/repository/RecipeInput.kt:50-53`

En la base, una receta sin pasos permitía entrar en modo cocina. El nuevo detalle solo ofrece «Cocinar» cuando `steps.isNotEmpty()` y tampoco incluye esa acción en el menú.

Las recetas sin pasos siguen siendo válidas. Además, `CookingScreen` conserva el tratamiento de la ausencia de pasos, la consulta de ingredientes y la pantalla encendida.

**Escenario concreto**

Una familia guarda una receta con ingredientes y cantidades, sin instrucciones. Antes podía abrirla en modo cocina y mantener la pantalla encendida. Ahora ese recorrido ha desaparecido.

**Propuesta mínima**

Recuperar la acción cuando existan ingredientes aunque falten pasos, o documentar expresamente la decisión de reservar el modo cocina para recetas con instrucciones.

## 3. Qué demuestran las pruebas

### Pruebas que respaldan las correcciones

| Prueba | Valoración |
|---|---|
| `FamilyChangeScreenTest.kt:344-399` | Buena regresión de R327. Comprueba primero la presencia de datos de A, mantiene resultados anteriores durante el cambio y verifica la apertura posterior de una receta de B. |
| `FamilyChangeScreenTest.kt:403-417` | Comprueba la retirada de la receta durante los primeros fotogramas, sin esperar al final de la transición. |
| `RecipeDetailScreenTest.kt:207-230` | Comprueba que desaparecen el ingrediente interactivo y el menú de la receta anterior. |
| `FamilyChangeScreenTest.kt:419-434` | Demuestra que Guardar y Cancelar son alcanzables mediante desplazamiento en la composición ensayada. |
| `SpokenOnceTest.kt:128-145` | Comprueba los resultados de distribución del texto a escala doble, incluidos los puntos suspensivos. Es evidencia útil para H277. |
| `RecetasViewModelTest.kt:479-493` | Demuestra que una respuesta antigua de la bandeja no sustituye a otra posterior. No prueba el orden de apertura de interlocutores. |

Los resultados aportados de mutaciones refuerzan la evidencia de R327 y R328. En particular, los cambios deliberados `h1` a `h7`, `h9` y `h12` producen fallos en las pruebas relacionadas.

### Limitaciones de la evidencia

**La prueba de notas no reproduce toda la ventana de la aplicación.** Compone directamente `FamilyScreen` y `NotesScreen`, sin el `Scaffold` principal, sus barras ni el teclado real. Comprueba la accesibilidad de los botones en ese montaje, pero no demuestra un guardado completo con teclado abierto. Es suficiente para cerrar el defecto concreto de ausencia de desplazamiento.

**La prueba de cambio de familia no simula todas las capas de una sesión real.** Utiliza flujos controlados y datos inventados. Es apropiada para verificar la retención de listas que motivó R327, aunque no sustituye una prueba integrada con Room y cambio real de cuenta.

**Una prueba de privados tiene un alcance menor que su nombre.** En `RecetasViewModelTest.kt:496-511`, `un privado que se aclara tarde no cuenta en la familia siguiente` detiene y vuelve a arrancar el contador, pero no cambia explícitamente la familia activa. Además, `RecetasViewModelTest.kt:84-86` configura el getter de `familyId` con `returns familyIdFlow.value`, capturando el valor en el momento de configurar el mock. Demuestra la limpieza del contador, no por sí sola el rechazo de la respuesta por pertenecer a otra familia.

Conviene utilizar un getter dinámico y cambiar efectivamente de familia durante la petición. Esta limitación de cobertura no constituye por sí misma un fallo adicional de producción.

**Las pruebas de edición de chat comprueban el cierre de la edición iniciada**, pero no la coexistencia de una respuesta pendiente y una nueva edición.

**Los 73 errores deliberados detectados no acreditan la ausencia de otras carreras.** No he encontrado entre ellos un cambio de destinatario privado con una confirmación abierta.

## 4. Otros recorridos revisados

- **«+ Lista».** Se mantiene la familia explícita de destino, la comprobación de cuenta y permiso y la transacción conjunta. R324 continúa cerrado en su escenario original.
- **Avisos de novedades.** Se conserva la protección frente a respuestas anteriores y la eliminación de la confirmación diferida. R322 y R325 continúan cerrados en sus escenarios originales.
- **Búsqueda global.** La navegación por la barra inferior retira la búsqueda antes de marcar la sección. R326 continúa cerrado.
- **Valoraciones.** La comprobación de receta, familia y cuenta evita que una valoración guardada tarde se añada directamente a la lista de otra receta.
- **Formularios y compra.** R329 continúa siendo reproducible por la composición condicional de Menú y Compra. Está expresamente aplazado.
- **Control de acceso.** No he identificado una modificación del servidor, contrato de API o esquema Room dentro del rango Android revisado.

No convierto en bloqueantes los residuos previamente aceptados de sincronización, reconexión, filtros, escritorio y formularios.

## 5. Validación ejecutada

- Lectura del relevo, registro, contexto operativo, tabla de modelos y dictámenes anteriores.
- Consulta de las tres colas de revisión con Node `24.24.0`.
- Comprobación del commit revisado y de los cambios posteriores de coordinación.
- Verificación de que el árbol Android local coincide con `70443cc`.
- Comparación del contenido Android de ambos parches con sus respectivos rangos de Git. Coincidencia en ambos casos.
- Inventario de los 45 archivos Android modificados.
- `git diff --check` del rango Android, código de salida 0.
- Cálculo de SHA-256 de `evidencia.json`, coincidente con la huella solicitada.
- Inspección de las pruebas, el registro de mutaciones y el informe de escaneo.
- Revisión estática de aislamiento, autorización y tratamiento de respuestas asíncronas con los controles aplicables de `owasp-security`.

### Evidencia aportada por el implementador

| Comprobación | Resultado registrado |
|---|---:|
| Pruebas Android | 597 |
| Omitidas | 0 |
| Fallos o errores | 0 |
| Mutaciones detectadas | 73/73 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas, sin bloqueantes |
| Perfil Android de `evidencia.json` | Código de salida 0 |

### Validación no ejecutada

No he ejecutado Gradle, Maven, compilaciones, pruebas instrumentadas, mutaciones ni escáneres. Tampoco he ejecutado el validador de autoría, que necesita operaciones temporales incompatibles con este entorno de solo lectura.

No he probado teléfono físico, emulador, TalkBack, Android 15 o posterior, teclado real ni `Hyphens.Auto`. No he ejecutado un comprobador integral de cumplimiento OWASP.

Los escenarios R330–R334 proceden de análisis estático. No los presento como reproducciones experimentales.

No he modificado archivos, creado commits ni lanzado subagentes.

## 6. Condición para aprobar

**Resolver R330 y aportar una prueba de aperturas privadas con respuestas en orden inverso que proteja el destinatario, el borrador y la confirmación pendiente.**

R331, R332, R333 y R334 pueden pasar a tareas posteriores. R327 y R328 no necesitan otra corrección para los escenarios examinados.

La revisión independiente de Google Antigravity continúa pendiente según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
