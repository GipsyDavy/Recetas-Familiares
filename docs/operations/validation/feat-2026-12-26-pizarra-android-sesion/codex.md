Commit: 02a04bec226c1e1afc05fc2d3da722332bb128cc
Evidencia-SHA256: a696f5abafb02b40126be3a946e2362418e584ced142b60751797c84bce6ecfe
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-26-pizarra-android-sesion`  
**Ronda:** 2 de 3.  
**Modalidad:** revisión independiente en solo lectura.

## 1. Dictamen

Las correcciones resuelven los escenarios principales de la ronda anterior. Queda una carrera en la cancelación del acceso que permite publicar una sesión cuyo intento ya se ha cancelado.

También queda una ventana en la serialización de tres accesos consecutivos mientras se vacía Room.

| Hallazgo anterior | Resultado |
|---|---|
| R338 — Captura tardía de sesión en los avatares | Cerrado |
| R339 — Acceso pendiente al cambiar de servidor | Cerrado en el escenario original. Corrección incompleta ante R343 y R344 |
| R340 — Descarga manual de imágenes del chat | Aplazable al 6.2 |
| R341 — Confirmación de fotografía no enviada | Corregido el falso éxito. Queda R346 |
| R342 — Prueba con espera temporal insuficiente | Cerrado |
| H280 — Vaciado omitido al cambiar de servidor | Corregido en el escenario original |
| H281 — Captura tardía de sesión | Cerrado junto con R338 |
| H282 — Nombre de perfil tardío | Aplazable al 6.2 |

| Hallazgo de esta ronda | Severidad | Decisión |
|---|---|---|
| R343. Un acceso cancelado puede terminar publicando su sesión | Alta | Impide aprobar |
| R344. Un tercer acceso puede saltarse la espera del primer vaciado | Alta | Impide aprobar |
| R345. Una respuesta de subida tardía puede repoblar Room | Media | Aplazable al 6.2 |
| R346. Confirmaciones de fotografías en otra familia | Media | Aplazable |

Los hallazgos de concurrencia proceden del análisis estático del código y de las garantías de las corrutinas. No los he reproducido dinámicamente.

## 2. Hallazgos

### R343 — Alta — Un acceso cancelado puede terminar publicando su sesión

**Impide aprobar. La nueva cancelación no cubre todos los órdenes de ejecución.**

**Archivos**

- `ui/RecetasViewModel.kt:255-274`
- `data/repository/Repositories.kt:435-458`
- `data/remote/SessionCallFactory.kt:20-23`
- `data/remote/AuthInterceptor.kt:16-25`
- `ui/RecetasApp.kt:261-267`

**Escenario concreto**

1. Ana pulsa «Entrar».
2. El servidor acepta sus credenciales y `sessionStore.open()` instala sus tokens.
3. Queda pendiente `api.families()`.
4. Esa consulta falla por un error de transporte o por una respuesta HTTP de error. Retrofit reanuda la continuación con una excepción, pero todavía no se ha ejecutado en el hilo principal.
5. Se procesa un segundo toque en «Entrar», con las credenciales de Luis y el mismo servidor.
6. El segundo trabajo ejecuta `previous?.cancelAndJoin()`.
7. La primera continuación se ejecuta con la excepción de red que ya había recibido.
8. En `Repositories.kt:454-456`, el `catch (_: Exception)` convierte el fallo en un rol nulo.
9. `sessionStore.during(session)` sigue siendo verdadero. El segundo acceso está esperando al primero y todavía no ha sustituido sus tokens.
10. El primer acceso establece la familia y continúa en el ViewModel, que publica `_isLoggedIn.value = true` y llama a `refresh()`.
11. Solo entonces comienza el acceso de Luis.

Si el segundo acceso falla, por ejemplo por falta de conexión o por un 503, puede permanecer publicada la sesión de Ana.

Además, la llamada de acceso de Luis puede prepararse mientras todavía están instaladas las credenciales de Ana y recibir su cabecera de autorización.

**Por qué es posible**

La cancelación de una corrutina es cooperativa. Cuando una continuación ya se ha reanudado excepcionalmente antes de cancelar el trabajo, puede prevalecer la excepción original sobre `CancellationException`.

Esta circunstancia está documentada en [suspendCancellableCoroutine](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/suspend-cancellable-coroutine.html) y aparece expresamente en la implementación de [DispatchedTask de kotlinx.coroutines 1.10.2](https://github.com/Kotlin/kotlinx.coroutines/blob/1.10.2/kotlinx-coroutines-core/common/src/internal/DispatchedTask.kt#L75-L92).

[Retrofit 3.0.0](https://github.com/square/retrofit/blob/3.0.0/retrofit/src/main/java/retrofit2/KotlinExtensions.kt#L29-L57) utiliza precisamente `resumeWithException()` para errores HTTP y de transporte.

El código actual presupone que todo acceso cancelado pasará por el `catch (e: CancellationException)`. Esa presuposición es incorrecta.

La comprobación `during(session)` protege frente a una sesión que ya se ha cerrado o sustituido. En este recorrido, la sesión sigue abierta y el trabajo que la instaló está cancelado.

**Distinción respecto a R339**

El cambio de servidor ejecuta también `sessionStore.clear()`, por lo que la comprobación de identidad impide recuperar aquella familia.

El segundo toque sobre el mismo servidor no realiza esa limpieza. Este es el recorrido pendiente.

**Propuesta mínima**

- Comprobar explícitamente la vigencia de la corrutina mediante `ensureActive()` después de consultar las familias, también cuando la consulta haya fallado.
- Incluir esa comprobación dentro del bloque cuya cancelación ejecuta `sessionStore.clear(session)`.
- Comprobar la vigencia del intento antes de publicar el estado autenticado en el ViewModel.
- Evitar que un intento cancelado comunique un error anterior al intento vigente.

**Prueba necesaria**

Con un dispatcher controlado:

1. Completar el primer acceso hasta `api.families()`.
2. Reanudar esa consulta con `IOException` o `HttpException` sin ejecutar todavía su continuación.
3. Iniciar el segundo acceso.
4. Ejecutar la continuación del primero.
5. Hacer fallar el segundo acceso.

Comprobar que nunca se publica la sesión de Ana, que no queda su token y que el segundo acceso no utiliza su autorización.

La prueba actual de los dos toques no cubre este orden.

---

### R344 — Alta — Un tercer acceso puede saltarse la espera del primer vaciado

**Impide aprobar la garantía de un único acceso dentro de la pantalla de entrada. Es una corrección incompleta de la concurrencia anterior de R26.**

**Archivos**

- `ui/RecetasViewModel.kt:253-263`
- `data/repository/Repositories.kt:435-446`
- `core/AppContainer.kt:76-80`
- `core/SessionStore.kt:136-167`
- `docs/roadmap.md:29`

El nuevo mecanismo conserva únicamente el último `loginJob`. Cada intento espera al inmediatamente anterior.

La espera de `cancelAndJoin()` también es cancelable, como establece la [documentación oficial de Kotlin](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/cancel-and-join.html).

**Escenario concreto**

1. El teléfono conserva la caché de Ana después de caducar su sesión.
2. Luis inicia un acceso válido. El repositorio detecta un cambio de propietario, incrementa `cacheGeneration` y comienza `clearLocalData()`.
3. El vaciado ya está ejecutándose en IO mediante `database.clearAllTables()`. Es una operación bloqueante.
4. Se inicia un segundo acceso. Cancela el primero y espera a que termine.
5. Antes de que termine el vaciado, se inicia un tercer acceso.
6. El tercero cancela al segundo, que estaba suspendido en `cancelAndJoin()` esperando al primero.
7. El segundo puede terminar por cancelación sin haber terminado el primero.
8. El tercero termina de esperar al segundo y continúa, aunque el vaciado del primero siga ejecutándose.

El problema se aprecia especialmente si el tercer intento vuelve a ser el de Ana. `lastKnownUserId` todavía puede identificarla y el vaciado por cambio de usuario no ha establecido previamente `pendingWipe = true`.

Por tanto, el tercer intento puede considerar innecesario realizar otro vaciado y publicar una sesión mientras sigue pendiente la operación destructiva anterior.

**Impacto**

Se pierde la garantía de que el vaciado anterior ha terminado antes de comenzar a utilizar la caché de la nueva sesión.

El resultado concreto sobre los datos depende de la planificación del hilo de IO y de la adquisición de los bloqueos internos de Room. No afirmo haber reproducido una pérdida efectiva de filas.

El solapamiento de los trabajos sí se deduce de la estructura de cancelación utilizada.

**Origen**

Los accesos concurrentes ya figuraban en R26. La nueva solución intenta resolverlos dentro del ViewModel y la hoja de ruta da esa parte por corregida.

El problema restante pertenece directamente a esa solución.

**Propuesta mínima**

Garantizar la exclusión mutua de la operación completa de acceso, incluido el vaciado, independientemente de cuántos intentos intermedios se cancelen.

Una posibilidad sencilla es mantener la cancelación del intento anterior y proteger el cuerpo del acceso mediante un `Mutex` compartido por los intentos del ViewModel.

Otra posibilidad es asegurar que la espera del trabajo anterior no pueda interrumpirse dejando atrás su vaciado, comprobando después que el intento que espera sigue vigente.

No haría no cancelable toda la operación de red.

**Prueba necesaria**

Retener el primer `clearLocalData()` después de que haya comenzado, lanzar dos intentos adicionales y comprobar que el tercero no puede instalar tokens, consultar familias ni publicar el acceso hasta liberar el vaciado.

Repetir con el último usuario igual al propietario anterior y con un usuario distinto.

---

### R345 — Media — Una respuesta de subida tardía puede volver a escribir en Room después del vaciado

**Aplazable al 6.2. Escritura anterior a esta tarea en una ruta que ahora se ha modificado.**

**Archivos**

- `data/repository/Repositories.kt:1906-1912`
- `ui/RecetasViewModel.kt:1226-1237`
- `ui/RecetasViewModel.kt:311-318`
- `data/local/Entities.kt:183-197`
- `data/local/Daos.kt:353-379`

**Escenario concreto**

1. Ana sube una fotografía de una receta.
2. La solicitud sale correctamente con su sesión y llega al servidor.
3. La respuesta queda retenida.
4. Ana cierra sesión. Se invalida la caché y termina `clearAllTables()`.
5. Entra Luis.
6. Llega la respuesta satisfactoria de la subida anterior.
7. `RecipePhotoRepository.upload()` ejecuta incondicionalmente `database.recipePhotoDao().upsertAll(...)`.

La comprobación de `account()` en el ViewModel evita comunicar el resultado a Luis. Se ejecuta después de la escritura.

La nueva protección de `SessionCallFactory` tampoco cubre este recorrido, porque la petición ya había salido legítimamente antes del cierre.

**Impacto**

Pueden quedar en el teléfono metadatos de una fotografía anterior, incluida su URL y, cuando exista, su descripción.

`RecipePhotoEntity` no declara una clave foránea que impida esa inserción si la receta ya se ha eliminado de Room.

Las consultas de fotografías unen la tabla con `recipes` y filtran por familia. No he demostrado mediante este escenario que una familia ajena pueda visualizar inmediatamente la fotografía ni descargar su contenido.

**Origen**

La escritura incondicional ya existía en `53ca3d3`. La ronda actual ha cambiado la procedencia de `familyId`, pero mantiene esa escritura.

Es una variante de las respuestas tardías que se están tratando como R18.

**Propuesta mínima**

Capturar la identidad de la caché al comenzar y comprobarla dentro de la transacción que realiza la escritura final, utilizando el mismo criterio de generación y propietario que corresponda al resto de descargas tardías.

Incluir expresamente las fotografías de recetas en el alcance del 6.2.

La prueba debe retener la respuesta HTTP después de recibir el POST, completar el vaciado y verificar que la respuesta tardía no repuebla la tabla.

---

### R346 — Media — Una fotografía de otra familia todavía puede confirmarse en la familia visible

**Aplazable. Comportamiento anterior conservado expresamente en las pruebas.**

**Archivos**

- `ui/RecetasViewModel.kt:578-590`
- `ui/RecetasViewModel.kt:1226-1237`
- `ui/RecetasApp.kt:438-448`
- `data/remote/RequestSessionTest.kt:301-315`
- `ui/FamilyInViewTest.kt:155-166`

**Escenario concreto**

1. Ana comienza a subir una fotografía de una receta de la familia A.
2. Mientras se prepara cambia a la familia B.
3. La petición se envía correctamente a la familia A.
4. La respuesta llega cuando Ana está viendo B.
5. `account()` coincide porque sigue siendo la misma persona.
6. Se publica «Foto añadida» mediante `_userMessage`.

El resultado es una confirmación ambigua atribuible visualmente a la familia B.

Existe el recorrido equivalente con «Imagen del grupo actualizada». En ese caso se protege correctamente `_familyInfo`, pero el aviso se sigue emitiendo fuera de la comprobación `isActive(familyId)`.

**Qué ha corregido R341**

Ya no se informa de una subida satisfactoria cuando la receta no existe en la familia de origen. La consulta del DAO exige además `deleted = 0`.

La fotografía tampoco cambia de familia durante la compresión.

La parte pendiente es que la confirmación siga correspondiendo a la familia visible.

La nueva prueba de `RequestSessionTest.kt:307-314` espera expresamente «Foto añadida» después de cambiar de `f` a `g`. Por tanto, demuestra el destino correcto del POST y conserva el aviso cruzado.

**Propuesta mínima**

Comprobar también `isActive(familyId)` antes de publicar el resultado y utilizar `familyMessage` para que se retire si la familia cambia mientras el aviso espera o permanece visible.

Modificar las pruebas para comprobar separadamente el destino de la operación y la pertinencia del aviso.

No considero este hallazgo un bloqueo de aislamiento de datos, porque los mensajes examinados son genéricos y la operación se dirige a la familia correcta.

## 3. Comprobación de las correcciones anteriores

### R338 y H281 — Cerrados

En `RecetasViewModel.kt:578-590,720-731,2091-2092`, ambas subidas utilizan ahora el auxiliar del ViewModel.

La secuencia efectiva es:

1. El ViewModel inicia la operación.
2. `SessionStore.asOneSession` captura la identidad de sesión.
3. El trabajo pasa a IO.
4. Se procesa la fotografía.
5. `SessionCallFactory` conserva la identidad capturada.
6. `AuthInterceptor` solicita los tokens correspondientes exclusivamente a esa identidad.

Si la sesión ha terminado antes de salir la petición, `tokensOf()` no proporciona los tokens de la persona siguiente.

He comprobado los llamadores de producción de los dos repositorios. No he encontrado otro recorrido que necesite conservar el envoltorio eliminado en `UserRepository` o `FamilyMemberRepository`.

La escritura del avatar de perfil sigue protegida mediante `sessionStore.during(session)`.

### R339 — Corregido el cambio de servidor original

En `RecetasViewModel.kt:420-437` se cancela el acceso pendiente y se cierra la sesión antes de modificar la dirección.

En `Repositories.kt:446-458` se conserva la identidad de la sesión abierta y se comprueba antes de establecer la familia.

Si el cambio de servidor ha limpiado esa sesión, una respuesta posterior de familias ya no puede volver a instalarla mediante el recorrido señalado en la primera ronda.

La cancelación ordinaria después de `open()` también limpia exclusivamente la sesión que abrió ese intento.

Quedan las variantes de R343 y R344.

### H280 — Corregido

`wasLoggedIn` se obtiene antes de `sessionStore.clear()`.

La emisión inmediata de `familyIdFlow` ya no puede eliminar la condición necesaria para llamar a `wipeLocalCaches()`.

La prueba de `RequestSessionTest.kt:371-385` utiliza un `SessionStore` real con `Dispatchers.Unconfined` y comprueba:

- Una llamada a `clearAllTables()`.
- Incremento de la generación.
- Finalización de `pendingWipe`.
- Ausencia de sesión y token.

Es evidencia adecuada para la regresión concreta de H280, con la limitación de que la base de datos está simulada.

### R341 — Corregido el falso éxito

En `Repositories.kt:1906-1907`, `checkNotNull` sustituye al retorno silencioso.

En `RecetasViewModel.kt:1228-1233` se conserva el identificador familiar anterior a la preparación de la imagen.

La prueba verifica la ruta HTTP de la familia original y la ausencia del POST cuando no se encuentra la receta.

Permanece R346.

### R342 — Cerrado

`RequestSessionTest.kt:403-414` identifica los trabajos nuevos del `viewModelScope` y espera su terminación mediante `joinAll()`.

El límite de veinte segundos hace fallar la prueba si los trabajos no terminan. Ya no se interpreta el transcurso de un segundo como demostración de que nunca se enviará la petición.

Además, `withBusyIO()` cubre la ventana anterior a la ejecución del trabajo en IO.

Las mutaciones `j6` y `j7` aportan evidencia adicional de que la prueba detecta la eliminación de la protección de los dos avatares.

La ocupación de IO depende del paralelismo predeterminado del dispatcher. Es una limitación de portabilidad de la prueba, pero no invalida el resultado aportado para este entorno.

## 4. Revisión del rango completo

### Identidad de sesión, peticiones y renovación

He contrastado los cambios de:

- `core/SessionStore.kt:48-84,169-197`
- `core/AppContainer.kt:48-80`
- `data/remote/SessionCallFactory.kt:10-23`
- `data/remote/AuthInterceptor.kt:16-30`
- `data/remote/TokenRefreshAuthenticator.kt:31-105`

La identidad de cada apertura distingue incluso dos accesos consecutivos de la misma persona.

La renovación satisfactoria tardía no sustituye los tokens de otra sesión. El rechazo tardío tampoco debería cerrar la sesión siguiente mediante `clear(session)`.

La conservación de la sesión frente a determinados errores de transporte y del servidor es coherente con el objetivo declarado.

No he encontrado otro recorrido independiente que permita a una petición Retrofit correctamente etiquetada adquirir los tokens de una sesión posterior.

Mantengo la reserva conocida de R340 para la descarga manual que emplea directamente el cliente HTTP.

### Sincronización

`Repositories.kt:836-846,870,1156` conserva la exclusión mutua y vincula las llamadas de cada operación de sincronización a la identidad capturada.

Se mantienen las comprobaciones anteriores de usuario y generación para aceptar respuestas y confirmaciones de sincronización.

No he identificado una regresión adicional demostrable en los cambios de `pullOnce()` o `pushThenPull()`.

La comprobación de la sesión de la petición no sustituye las comprobaciones de vigencia necesarias al persistir respuestas. R345 ilustra esa diferencia.

### Cambio de familia, permisos y compra

Se conservan las protecciones anteriores de:

- Filtrado de las colecciones por familia mediante `SharedComposables.kt:36-39`.
- Cierre de la selección de recetas y modo cocina al cambiar de familia.
- Identificación familiar del estado de despensa y compra.
- Comprobación de propietario y permiso antes y después de la escritura de «+ Lista».
- Creación conjunta de lista y producto dentro de la transacción.
- Retirada de los mensajes familiares al cambiar de familia.

En `RecetasViewModel.kt:965-990` y `Repositories.kt:1645-1675`, la familia de destino permanece explícita durante la operación.

No he encontrado una reaparición de R324, R327 ni del fallo de escritura conjunta de la lista y su primer producto.

Mantengo los aplazamientos anteriores relativos a formularios, borrados y actualización de consultas de miembros, presencia, estadísticas y ranking.

### Conversaciones, mensajes y avisos

Se mantienen los controles introducidos sobre:

- Identidad de apertura del chat familiar y privado.
- Separación de conversaciones en la composición.
- Destino explícito de mensajes, fotografías y vaciado privado.
- Invalidación de consultas de historial anteriores al vaciado.
- Descarte de respuestas de conversaciones correspondientes a otra cuenta.
- Descarte de eventos de conexiones cerradas.
- Orden de las consultas de novedades y de aperturas de conversaciones.

No he identificado una reaparición demostrable de R330 o R331.

En los avisos de actividad se conserva la decisión de no confirmar tardíamente una sección que se abrió sin conocer su novedad.

R336 y R337 siguen siendo aplazables al 3.2. R340 continúa correspondiendo al 6.2.

### Funciones y navegación

En el recorrido estático de los cinco apartados permanecen accesibles las funciones principales de recetas, menú, compra, despensa, notas, chats y perfil.

He comprobado también la conservación del acceso a la carga de más recetas, la búsqueda global, las opciones de servidor, la verificación de correo, la gestión de miembros y la apertura de recetas desde el menú.

No he identificado otra función inequívocamente perdida en el rango revisado.

La comprobación visual en dispositivos reales queda fuera de lo ejecutado.

## 5. Qué demuestran realmente las pruebas nuevas

| Prueba | Alcance efectivo |
|---|---|
| `RequestSessionTest.kt:266-299` | Las cinco subidas con sesión estable, cambio durante la apertura de la imagen y cambio antes de ejecutar IO. Comprueba los POST, los avisos y el avatar almacenado. |
| `RequestSessionTest.kt:301-315` | Destino familiar de la fotografía y rechazo de una receta inexistente. Conserva el aviso descrito en R346. |
| `RequestSessionTest.kt:318-343` | Cancelación durante el acceso y durante la consulta de familias, con cambio de dirección, restauración y ausencia de cambio. |
| `RequestSessionTest.kt:345-369` | Dos intentos de la misma cuenta con la primera respuesta de acceso retenida. Comprueba que solo el segundo consulta las familias. |
| `RequestSessionTest.kt:371-385` | Ejecución del vaciado con notificación inmediata del cierre de sesión. |
| `RequestSessionTest.kt:437-459` | Utilización de la fábrica protegida en el montaje real de `AppContainer`. |
| `AuthRepositoryUserChangeTest.kt:114-126` | Rechazo de una sesión terminada durante la consulta de familias, tanto con respuesta como con excepción. |
| `AuthRepositoryUserChangeTest.kt:128-137` | Limpieza de los tokens cuando la consulta lanza explícitamente `CancellationException`. |
| `SessionChangeSyncTest.kt:220-242` | Conservación de la etiqueta de sesión durante las dos operaciones de sincronización examinadas. |

### Limitaciones relevantes

**El cambio de servidor no se prueba entre dos destinos HTTP reales.**

En `RequestSessionTest.kt:97,461-483`, el cliente utiliza un servidor local fijo y `serverUrlStore.baseUrl` está simulado.

La prueba demuestra la cancelación y el estado resultante del acceso. No demuestra experimentalmente que ninguna credencial alcance un segundo servidor mediante `DynamicBaseUrlInterceptor`.

El orden de limpieza y cambio de dirección sí tiene respaldo en el código y en las pruebas específicas anteriores.

**El vaciado no se ejecuta sobre Room real en esta prueba.**

En `RequestSessionTest.kt:80,475-476` se utilizan una base simulada y un callback de limpieza vacío para `AuthRepository`.

La prueba de H280 verifica la invocación del vaciado desde el ViewModel. No demuestra la serialización de un vaciado bloqueante con tres intentos consecutivos.

**La prueba de dos accesos no cubre R343.**

Utiliza la misma identidad de usuario y retiene la respuesta de `login`. No enfrenta una excepción de familias ya reanudada con la cancelación del intento.

**Las pruebas de fotografías cubren el período anterior al POST.**

No comprueban la escritura de una respuesta satisfactoria posterior al vaciado de Room.

**Las mutaciones detectadas son útiles y suficientes para los fallos que introducen deliberadamente.** No incluyen los órdenes de ejecución descritos en R343 y R344.

## 6. Validación

### Ejecutada en esta revisión

- Inspección en solo lectura de los cambios Android del rango `53ca3d3..02a04be`.
- Contraste específico del tramo `6b45a32..02a04be`.
- Lectura de los informes anteriores de Codex y Antigravity y del relevo.
- Comprobación de que ambos parches aportados contienen exactamente las diferencias Android correspondientes de Git.
- Verificación de que el árbol Android del `HEAD` disponible, `579df91`, coincide con el del commit revisado. Ambos tienen el árbol `d2812c18415ec806e932627a2fad5a0db47861a7`.
- Verificación de la huella SHA-256 de `evidencia.json` y del archivo de validación registrado. Ambas coinciden con la solicitada.
- Comprobación de base, commit, perfil Android, tareas sustituidas y estado `VALIDADA` del registro.
- Recuento independiente de **51 clases, 631 pruebas, 0 omitidas, 0 fallos y 0 errores** en `tests.txt`.
- Recuento independiente de **114 identificadores distintos de mutaciones detectadas**.
- Inspección de las mutaciones relativas a fotografías, acceso, cancelación y vaciado.
- Lectura de `scan.txt`.
- `git diff --check` del rango Android, código de salida 0.
- Consulta de las tres colas de revisión, código de salida 0.
- Contraste de la semántica de cancelación con las fuentes oficiales de Kotlin y Retrofit, sin enviar datos del proyecto.
- Comprobación final del estado de archivos versionados sin modificaciones.

### Evidencia aportada por el implementador

| Comprobación | Resultado registrado |
|---|---|
| `gradle testDebugUnitTest --rerun-tasks` | Código de salida 0 |
| Pruebas Android | 631 satisfactorias |
| Pruebas omitidas | 0 |
| Mutaciones | 114/114 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas en ejemplos de prueba, 0 verificadas |
| Bloqueantes del escaneo | 0 |

Estos resultados proceden de los archivos aportados y no de una nueva ejecución de las suites durante esta revisión.

### No ejecutada o no completada

- Gradle y Maven, por instrucción expresa.
- Compilación independiente de Android.
- Reejecución de pruebas, mutaciones, Semgrep o TruffleHog.
- Reproducción dinámica de R343 a R346.
- Pruebas con dos servidores HTTP independientes.
- Prueba del solapamiento de accesos con Room real.
- Teléfono físico, emulador, TalkBack y Android 15 o posterior.
- Comprobación de `Hyphens.Auto` en dispositivo.
- Validación completa de `--authorship`. El comando terminó con código 1 por `EPERM` al intentar crear el directorio temporal de comprobación de los merges en el entorno de solo lectura.
- `--gate`, integración, publicación y despliegue.

He aplicado `owasp-security` al análisis de autenticación, aislamiento, autorización y tratamiento de respuestas concurrentes. No declaro un cumplimiento OWASP global ni un resultado de `owasp-compliance-checker`, que no está disponible en esta sesión.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Condiciones para aprobar

**Imprescindibles para la ronda 3**

1. **R343.** Impedir que un intento cancelado publique su sesión cuando la consulta de familias ya se había reanudado con una excepción.
2. **R344.** Garantizar que ningún acceso posterior pueda adelantarse al vaciado iniciado por otro intento, aunque haya cancelaciones intermedias.
3. Incorporar pruebas deterministas de ambos órdenes de ejecución, incluyendo el fallo del último acceso en R343 y la retención del vaciado en R344.
4. Regenerar la evidencia sobre el commit corregido.

**Aplazables**

- R345 al 6.2, ampliando expresamente el tratamiento de respuestas tardías a las fotografías de recetas.
- R346 como corrección de los avisos familiares.
- R340 y H282 al 6.2.
- Los demás aplazamientos delimitados en el encargo.

**Revisiones pendientes:** nueva ronda de Codex sobre la corrección de los bloqueantes y revisión independiente de Google Antigravity según el registro.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

**Cierre de la ronda 2.** No recomiendo integrar todavía. Las correcciones de las cinco fotografías son válidas respecto a la identidad de la petición. El impedimento principal para aprobar sigue estando en la coordinación de los accesos y sus cancelaciones.
