Commit: 6b45a32dea1902079e5ffe7e4465b418512d1202
Evidencia-SHA256: aae12e418ad411b2a7c8a87f436f4ba7b24d89642ea76d2f6b8d35422c7afb5d
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 1 de 3.** Revisión independiente del rango completo `53ca3d3..6b45a32`.

## 1. Dictamen

**R335 queda corregido en su escenario original de envío de imágenes privadas y familiares.** La protección también funciona durante la preparación de una fotografía de receta.

Sin embargo, la garantía que se extiende a las cinco rutas todavía presenta una ventana de cambio de identidad en las fotografías de perfil y grupo. Además, el nuevo tratamiento del cambio de servidor permite completar un acceso cuya sesión ya se ha invalidado.

| Hallazgo | Severidad | Decisión |
|---|---|---|
| R338. Captura tardía de sesión en las fotos de perfil y grupo | Alta | Impide aprobar |
| R339. Un acceso pendiente puede publicar una sesión invalidada al cambiar de servidor | Alta | Impide aprobar |
| R340. La descarga manual de imágenes del chat puede adquirir otra sesión | Media | Aplazable al 6.2 |
| R341. Una fotografía de receta puede confirmarse sin haberse enviado | Media | Aplazable |
| R342. La prueba principal admite un falso positivo por tiempo de espera | Media | Corregir junto con R338 |

Los escenarios siguientes proceden del recorrido estático del código. No los he reproducido dinámicamente.

Las rutas indicadas son relativas a `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`, salvo las pruebas, que pertenecen a la ruta equivalente de `src/test/java/`.

## 2. Hallazgos

### R338 — Alta — Las fotos de perfil y grupo capturan la sesión después de cambiar de hilo

**Impide aprobar. Mecanismo heredado que la corrección actual deja parcialmente abierto.**

**Archivos**

- `ui/RecetasViewModel.kt:571-584,713-724,2081-2084`
- `data/repository/UserRepository.kt:40-47`
- `data/repository/Repositories.kt:573-581`
- `data/remote/SessionCallFactory.kt:13-23`
- `data/remote/AuthInterceptor.kt:16-25`

**Escenario**

1. Ana elige una fotografía para su perfil.
2. `uploadAvatar()` captura correctamente `account()` y programa el trabajo en `Dispatchers.IO`.
3. La ejecución del bloque de IO queda pendiente. Todavía no se ha entrado en `UserRepository.uploadAvatar()`.
4. Termina la sesión de Ana y Luis inicia sesión.
5. Se ejecuta el bloque pendiente.
6. El repositorio entra en `sessionStore.asOneSession` y captura la sesión de Luis.
7. La fotografía elegida por Ana se procesa y se envía con el token de Luis.
8. La comprobación de `account()` del ViewModel descarta la actualización visual, pero la modificación remota ya se ha realizado.

En la foto del grupo existe la misma ventana. Basta con que ambas cuentas tengan permiso sobre la familia correspondiente.

El intervalo requiere que el trabajo de IO se demore antes de empezar. Es más estrecho que el de R335 original, pero el código no establece una garantía de orden que lo excluya.

**Causa**

Las tres rutas protegidas desde el ViewModel utilizan este orden:

```kotlin
container.sessionStore.asOneSession {
    withContext(Dispatchers.IO) { block() }
}
```

Perfil y grupo utilizan el orden inverso. Primero cambian de contexto y después capturan la sesión dentro del repositorio.

La identidad guardada en `account()` únicamente condiciona el tratamiento de la respuesta.

**Propuesta mínima**

Usar el `asOneSession` existente del ViewModel también en `uploadAvatar()` y `uploadFamilyAvatar()`, antes de despachar el trabajo de IO.

El anidamiento con la protección de los repositorios es compatible con la implementación actual, porque `sessionOfThisWork.get()` conserva la sesión exterior.

Añadir una prueba que retenga el trabajo **antes de entrar en el repositorio**, sustituya la sesión y permita después su ejecución. Comprobar que no sale ningún POST y que tampoco se modifica el avatar almacenado de la segunda cuenta.

La prueba actual cambia de persona durante la lectura de la URI, cuando ambas rutas ya han capturado la sesión. Por tanto, no cubre esta ventana.

### R339 — Alta — Un acceso pendiente puede publicar una sesión invalidada al cambiar de servidor

**Impide aprobar. Variante expuesta por el cambio actual sobre una concurrencia anterior, relacionada con R26.**

**Archivos**

- `ui/RecetasApp.kt:238-287`
- `ui/RecetasViewModel.kt:252-268,404-435`
- `data/repository/Repositories.kt:430-456`
- `core/SessionStore.kt:61-73,127-134,175-189`
- `data/remote/DynamicBaseUrlInterceptor.kt:15-28`
- `data/remote/AuthInterceptor.kt:16-25`

**Escenario específico de esta corrección**

1. Ana inicia sesión en el servidor A.
2. `api.login()` devuelve correctamente la respuesta.
3. `AuthRepository.login()` ejecuta `sessionStore.open()` y empieza `api.families()`.
4. La consulta de familias tarda. El ViewModel todavía mantiene `_isLoggedIn` a `false` y la pantalla de acceso continúa disponible.
5. Se cambia la dirección al servidor B mediante la recuperación de contraseña. No hace falta iniciar un segundo acceso.
6. El nuevo `useServer()` ejecuta `sessionStore.clear()` y guarda B.
7. Termina la consulta de familias de A, correctamente o con excepción.
8. Ambas ramas del repositorio ejecutan `setActiveFamily()` con la familia de A.
9. El ViewModel continúa el acceso y publica `_isLoggedIn.value = true`.

El resultado es una aplicación que puede declarar iniciada una sesión sin usuario ni tokens, con una familia recuperada del acceso invalidado y otra dirección seleccionada.

Si Room conserva datos de esa familia, los flujos locales vuelven a tener un identificador con el que consultarlos. Una petición posterior puede devolver la aplicación a la pantalla de acceso, pero eso no evita el estado incoherente intermedio.

**Distinción respecto a R26**

El informe anterior de `fix-2026-12-22-subida-y-sesion`, `codex.md:265-300`, ya identifica la posibilidad de cambiar la dirección durante un acceso y la suspensión de `api.families()`.

La novedad del rango revisado es que `useServer()` ahora limpia también la sesión cuando `_isLoggedIn` todavía es `false`. El acceso pendiente continúa publicando la familia y el estado autenticado después de esa limpieza.

Existe además el recorrido anterior a `open()` documentado en R26. Si la respuesta de A llega después de guardar B, todavía puede instalar los tokens de A, y la siguiente petición de familias puede dirigirse a B. `SessionStore.open()` guarda el servidor en las preferencias, pero `tokensOf()` no comprueba su correspondencia con el destino efectivo.

No considero demostrado que cambiar de servidor impida en todos los órdenes de ejecución que las credenciales anteriores lleguen al nuevo destino.

**Propuesta mínima**

- Invalidar el intento de acceso pendiente cuando cambia el servidor.
- Comprobar su vigencia antes de `open()` y después de `api.families()`, también en la rama de excepción.
- Utilizar la identidad que devuelve `open()` para impedir que una sesión terminada vuelva a publicar su familia.
- Publicar `_isLoggedIn = true` únicamente si el acceso sigue siendo el vigente y conserva una sesión completa.

Alternativamente, impedir guardar otro servidor durante un acceso activo, garantizando que la restricción se cumple en el ViewModel.

Probar con respuestas retenidas en los dos puntos de suspensión, verificando el destino HTTP, el token, la familia y el estado de acceso resultante.

La serialización general de todos los accesos puede conservarse en el 6.2. La invalidación del acceso que acaba de cancelar `useServer()` debe quedar resuelta en esta corrección.

### R340 — Media — La descarga manual de imágenes del chat puede adquirir la sesión siguiente

**Aplazable al 6.2. Mecanismo anterior presente en una acción de la nueva hoja compartida.**

**Archivos**

- `ui/ChatSheet.kt:297,549-575`
- `ui/ChatScreen.kt:52`
- `ui/PrivateChatScreen.kt:55`
- `ui/RecetasViewModel.kt:1993-2006`
- `data/remote/AuthInterceptor.kt:19-24`

**Escenario**

1. Ana solicita guardar en la galería una imagen del chat.
2. La descarga queda pendiente en IO.
3. Se cierra su sesión y entra Luis.
4. El trabajo construye una petición mediante `container.httpClient.newCall(request)`.
5. La petición no pasa por `SessionCallFactory`.
6. El interceptor utiliza la sesión vigente de Luis.

Si Luis tiene acceso legítimo al adjunto, puede ejecutarse la descarga iniciada por Ana utilizando sus credenciales. Si no tiene acceso, corresponde al servidor rechazarla. No afirmo que este recorrido permita eludir la autorización del servidor.

Además, la escritura en la galería y los mensajes de resultado no comprueban la identidad que inició la operación.

Es una tercera utilización directa del cliente HTTP, además de Coil y WebSocket.

**Propuesta mínima**

Vincular la descarga explícita a la sesión que pidió guardar la imagen, preparar la llamada mediante la fábrica protegida y comprobar la vigencia antes de publicar el resultado o escribirlo en la galería.

El alcance aplazado de las descargas tardías y los avisos del chat permite tratarlo en el 6.2.

### R341 — Media — Se confirma una fotografía de receta aunque no se haya enviado

**Aplazable. Comportamiento anterior que permanece en la ruta modificada.**

**Archivos**

- `ui/RecipeDetailScreen.kt:196-198`
- `ui/RecetasViewModel.kt:1219-1228`
- `data/repository/Repositories.kt:1904-1912`

**Escenario**

1. Ana elige una fotografía para una receta de la familia A.
2. La preparación tarda.
3. Cambia la familia activa a B sin cambiar de cuenta.
4. `RecipePhotoRepository.upload()` consulta la familia activa y comprueba la receta en B.
5. Al no encontrarla, termina mediante `return`.
6. `runCatching` considera la operación satisfactoria.
7. Como `account()` sigue siendo el mismo, se muestra «Foto añadida».

No se ha producido ninguna subida.

La nueva protección de sesión impide atribuir la petición a otra cuenta durante la compresión, pero el cambio de familia no modifica esa sesión.

**Propuesta mínima**

Capturar la familia de la receta, devolver un resultado explícito cuando no se pueda realizar la subida y emitir la confirmación únicamente si se recibió una respuesta satisfactoria y sigue correspondiendo a la familia visible.

Añadir una prueba de cambio de familia durante la lectura de la imagen, manteniendo la misma cuenta.

### R342 — Media — La prueba principal admite falsos positivos por su espera temporal

**Introducido en las pruebas de esta tarea. Corregir junto con R338.**

**Archivo**

- `data/remote/RequestSessionTest.kt:275-303`

La prueba de las cinco rutas constituye evidencia útil, especialmente porque utiliza el proveedor de contenido, la compresión, los repositorios y Retrofit.

Sin embargo, en los casos donde cambia la cuenta:

1. Espera a que se abra la imagen.
2. Espera hasta un segundo buscando peticiones POST.
3. Comprueba que todavía no ha llegado ninguna.
4. Cancela el trabajo del ViewModel.

No espera a que termine la operación de subida ni comprueba una señal terminal de rechazo por sesión caducada.

Una implementación defectuosa que tarde más de un segundo en intentar el POST podría superar ese caso y ser cancelada antes de manifestar el fallo.

Los controles positivos y las mutaciones detectadas reducen esta posibilidad en las ejecuciones aportadas, pero no la eliminan.

**Propuesta mínima**

Sincronizar la prueba con la finalización de la operación concreta. Mantener el límite temporal como protección contra bloqueos y fallar si el trabajo no alcanza el estado terminal esperado.

Cubrir separadamente los cambios de sesión:

- Antes de que comience el trabajo en IO.
- Durante la apertura de la URI.
- Después de preparar la llamada HTTP y antes de ejecutarla.

## 3. Estado de R335 y de la renovación

| Recorrido | Evaluación |
|---|---|
| Imagen privada durante la compresión | Corregido |
| Imagen familiar durante la compresión | Corregido |
| Imagen de receta durante la compresión | Corregido respecto a la identidad de cuenta |
| Avatar de perfil y grupo durante la compresión | Corregido desde la entrada en el repositorio |
| Avatar de perfil y grupo antes de empezar IO | Pendiente R338 |
| Petición Retrofit preparada con una sesión que termina antes de ejecutarse | Protegida mediante la etiqueta y `tokensOf()` |
| Misma persona que vuelve a entrar | La nueva identidad de sesión permite distinguir ambos accesos |
| Renovación tardía satisfactoria o rechazada de otra sesión | Protegida mediante `renew()` y `clear(session)` |
| Cambio de servidor durante un acceso | Pendiente R339 |

### Renovaciones concurrentes

En `TokenRefreshAuthenticator.kt:31-87`, la exclusión mediante `refreshLock` y la lectura de los tokens dentro de la sección sincronizada permiten reutilizar el token que haya renovado otra petición.

La sustitución de sesión durante la renovación queda protegida al instalar los tokens. El rechazo tardío tampoco limpia indiscriminadamente la sesión siguiente.

No he encontrado otro recorrido independiente que permita al autenticador reutilizar deliberadamente las credenciales de una identidad diferente para una petición Retrofit correctamente etiquetada.

### Falta de red y errores del servidor

La conservación de la sesión ante errores de transporte, 429, 503 o respuestas de renovación ilegibles es coherente con evitar cierres provocados por fallos transitorios.

Hay una limitación inherente a la rotación del token. Si el servidor completa la renovación y se pierde la respuesta, el teléfono conserva el token anterior. Una renovación posterior puede ser rechazada y exigir otro acceso. Las pruebas aportadas no demuestran recuperación transparente en esa situación.

También conviene precisar que el autenticador conserva otras causas de cierre, además del rechazo 400, 401 o 403 de la renovación. Entre ellas están el segundo 401 de la cadena y la ausencia de refresh token.

## 4. Revisión del rango completo

### Sincronización y trabajo en segundo plano

He revisado `Repositories.kt:833-868,1154-1176,1332-1410` y la interacción con `SyncWorker.kt`.

La nueva envoltura mantiene la identidad HTTP durante el trabajo protegido por el mutex, incluidas las llamadas posteriores de una misma ejecución y la sección `NonCancellable` del envío.

Se conserva la distinción existente entre la sesión HTTP y la generación de Room para aceptar confirmaciones de cambios cuando caduca la sesión y la caché sigue siendo válida.

No he identificado una pérdida adicional demostrable de cambios pendientes causada directamente por esta envoltura.

`syncUntilComplete()` obtiene de nuevo la sesión en cada ronda de `pushThenPull()`. Por tanto, la garantía comprobada corresponde a cada ejecución protegida por el mutex. No afirmaría que todas las rondas posibles de `syncUntilComplete()` comparten necesariamente la misma identidad.

Mantengo separados R18, R23 y R25.

### Cambio de familia, permisos y compra

Se conservan los controles relevantes del rango anterior:

- Filtrado de las colecciones por familia activa.
- Retirada inmediata de la receta anterior y de sus transiciones.
- Separación de los diálogos del menú.
- Comprobación de cuenta, familia y permiso al añadir ingredientes a la compra.
- Transacción conjunta para crear la lista y añadir el producto.
- Retirada de los avisos que incluyen nombres de productos y listas al cambiar de familia.

No he encontrado una reaparición de los escenarios anteriores de R327 ni una regresión adicional demostrable en la escritura de «+ Lista».

### Conversaciones y avisos

Se mantiene la protección de R330 mediante la identidad de la conversación, el orden de apertura y la separación de la composición de cada conversación privada.

También se mantiene la corrección de R331 para aperturas distintas del editor.

La numeración de las consultas de actividad protege las novedades recibidas después de iniciar una consulta y las secciones abiertas entretanto.

R336 y R337 permanecen aplazables al 3.2, junto con R329.

### Recetas y modo cocina

R332, R333 y R334 mantienen sus correcciones.

H279 queda corregido en `CookingScreen.kt:171`. La prueba `RecipeDetailScreenTest.kt:200-205` comprueba expresamente que una receta con ingredientes y sin pasos permite entrar en modo cocina y que no muestra la pista de deslizar.

No he identificado otra función inequívocamente perdida en el recorrido estático de los cinco apartados. La accesibilidad efectiva y el alcance visual de los controles requieren la validación correspondiente de interfaz.

## 5. Qué demuestran las pruebas nuevas

| Prueba | Alcance efectivo |
|---|---|
| `RequestSessionTest.kt:105-141` | Comprueba llamadas preparadas antes del cierre, llamadas sin sesión y conservación de la sesión de un trabajo. |
| `RequestSessionTest.kt:143-175` | Comprueba respuestas 401 y renovaciones tardías tras sustituir la cuenta. |
| `RequestSessionTest.kt:177-209` | Comprueba renovación correcta, cliente directo y reutilización de un token que ya ha cambiado. |
| `RequestSessionTest.kt:211-253` | Comprueba rechazos y determinados errores transitorios. |
| `RequestSessionTest.kt:255-307` | Comprueba las cinco rutas durante la apertura de la imagen, con las limitaciones de R338 y R342. |
| `RequestSessionTest.kt:309-331` | Comprueba que el montaje real de `AppContainer` utiliza la fábrica de llamadas protegida. |
| `SessionChangeSyncTest.kt:220-242` | Comprueba la identidad de la etiqueta al preparar una llamada desde la sincronización. |
| `UserRepositoryTest.kt:53-60` | Comprueba que determinadas respuestas tardías no escriben datos personales en las preferencias de otra sesión. |
| `RecetasViewModelTest.kt:533-550` | Comprueba el orden entre limpiar la sesión y guardar otra dirección. No prueba un acceso real pendiente. |

La prueba de renovación simultánea de `RequestSessionTest.kt:202-209` simula que otra petición ya renovó el token. Es válida para esa rama. No ejecuta dos autenticadores concurrentes reales ni demuestra mediante concurrencia efectiva que solo salga una renovación.

La prueba de sincronización utiliza una API simulada y consulta la etiqueta de una llamada creada expresamente. No constituye por sí misma una prueba HTTP integral de subida, descarga y conflicto con cambio de sesión.

## 6. Validación

### Ejecutada en esta revisión

- Inspección en solo lectura del rango completo y del tramo de corrección desde `7bd4a32`.
- Contraste con la implementación de `53ca3d3` y los informes anteriores.
- Verificación de que el árbol Android del `HEAD` disponible, `f3e0a74`, coincide con el del commit revisado. Ambos tienen el árbol `59b053bc853ca8fcfaa27f81d685309969476517`.
- Verificación del SHA-256 de `evidencia.json` y del archivo de validación registrado. Ambos coinciden con la huella solicitada.
- Comprobación de la base, commit, tareas sustituidas y perfil Android de la evidencia.
- Recuento independiente de **51 clases y 625 pruebas**, con cero omitidas, fallos y errores registrados.
- Recuento de **106 identificadores distintos de mutaciones detectadas**.
- Inspección de las mutaciones de sesión y de `scan.txt`.
- `git diff --check` del rango Android, código de salida 0.
- Consulta de las tres colas de revisión con Node 24.
- Revisión estática de autenticación, aislamiento, autorización y tratamiento de errores siguiendo los criterios aplicables de `owasp-security`.

La validación histórica `--authorship` no pudo terminar. El entorno de solo lectura denegó la creación del directorio temporal que necesita el validador para comprobar las fusiones. No doy esa comprobación por superada.

### Evidencia aportada por el implementador

| Validación | Resultado registrado |
|---|---|
| Android | 625 pruebas, 0 omitidas, 0 fallos, 0 errores |
| Perfil Android del piloto | Código de salida 0 |
| Mutaciones | 106 de 106 detectadas |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 URI de ejemplo no verificadas, 0 bloqueantes |

### No ejecutada

- Gradle, Maven, compilación y pruebas independientes.
- Reproducción dinámica de R338 a R342.
- Ejecución independiente de mutaciones, Semgrep o TruffleHog.
- Pruebas sobre teléfono real, TalkBack, Android 15 o posterior y diccionarios reales de `Hyphens.Auto`.
- Validación del diálogo de edición a 411 dp.
- Inspección visual independiente de las capturas.
- `owasp-compliance-checker`, no disponible en esta sesión. No emito un PASS de cumplimiento OWASP.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 7. Condiciones para aprobar

1. **R338.** Capturar la sesión de perfil y grupo antes de despachar el trabajo de IO.
2. **R339.** Impedir que un acceso invalidado por un cambio de servidor vuelva a publicar credenciales, familia o estado autenticado.
3. **R342.** Incorporar una prueba determinista de la ventana de R338 y esperar a la finalización efectiva del trabajo.

R340 y R341 pueden pasar a tareas posteriores. Mantengo los aplazamientos anteriores expresamente delimitados en el encargo.

**Revisión pendiente:** Google Antigravity, ronda 1, según el registro consultado.

**Decisión final:** no recomiendo integrar este commit en `main`. La corrección del envío privado original es válida, pero la garantía de identidad de las cinco rutas y la invalidación durante el cambio de servidor todavía necesitan cambios.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
