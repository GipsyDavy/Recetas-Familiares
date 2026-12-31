Commit: 7bd4a326fb9ae66cbe411d5fffb411f59be8916d
Evidencia-SHA256: 3d8e0ea7cd1fda3a815b4aac0aeaf7ff7db1a527eb5e0f90a8fb0e0fccf080d9
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 3 de 3.** R330 a R334 quedan cerrados en sus escenarios originales. El impedimento para aprobar es R335, por la posibilidad de enviar una imagen y su texto con la identidad de otra cuenta. El mecanismo es anterior a la tarea y permanece en la ruta de envío modificada para resolver R330.

R336 y R337 son aplazables.

## 1. Dictamen sobre las correcciones

| Hallazgo | Dictamen |
|---|---|
| R330 | **Cerrado.** Se protege el orden de apertura, la composición de cada conversación y el destinatario de las acciones indicadas. |
| R331 | **Cerrado en su escenario original.** Una respuesta anterior ya no cierra otra apertura del editor, incluso si corresponde al mismo mensaje. Queda una variante distinta en R336. |
| R332 | **Cerrado.** Una cantidad positiva inferior a la resolución de almacenamiento se apunta con `0,001`. |
| R333 | **Cerrado.** Se puede volver de 99 a 100 raciones. |
| R334 | **Cerrado.** Una receta con ingredientes y sin pasos permite entrar en modo cocina. |

### R330 — Conversaciones privadas

Referencias de producción relativas a `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`.

- `ui/RecetasViewModel.kt:1550-1567,1577-1582,1650-1654,1674-1676,1733-1735,1788-1792`
- `ui/ConversationsScreen.kt:52-71`
- `ui/PrivateChatScreen.kt:20-26,47-54`
- `ui/RecetasApp.kt:710-716`

La numeración de peticiones mediante `chatVisit` cubre las respuestas en orden inverso. Abrir otro privado o el chat familiar invalida igualmente la petición anterior.

`key(current.conversationId)` separa los estados interactivos de cada conversación. El borrador y la pregunta de vaciado dejan de sobrevivir al cambio de destinatario.

La comprobación adicional del identificador en el `ViewModel` evita que un callback de una conversación anterior envíe texto, inicie el envío de una foto o vacíe la conversación actualmente abierta.

La condición de Perfil evita que una respuesta tardía tape otro apartado. Su alcance dentro del propio Perfil se analiza en R337.

### R331 — Edición de mensajes

En `ui/ChatSheet.kt:278,289-292`, la copia de la línea y la comparación por identidad distinguen dos aperturas del mismo mensaje.

El escenario solicitado en la ronda anterior queda resuelto. La respuesta de una edición cancelada no cierra otra edición posterior.

### R332 a R334 — Recetas

En `ui/RecetasViewModel.kt:974-978`, el redondeo conserva una cantidad positiva mínima. El ejemplo de `0,001 / 4` cumple el nuevo criterio.

Existe una decisión funcional que conviene conservar documentada. En ese ejemplo se necesitan `0,00025 kg` y se apuntan `0,001 kg`. Se evita guardar cero a costa de aumentar la cantidad. Es coherente con la decisión comunicada para esta ronda.

En `ui/RecipeDetailScreen.kt:302-312,397-406`, el límite coincide con las 100 raciones admitidas por `RecipeInput.kt:40` y el botón de cocina aparece cuando hay pasos o ingredientes.

No he encontrado una regresión nueva provocada por estas tres correcciones.

## 2. Hallazgos del rango completo

### R335 — Alta — Una imagen privada puede enviarse con la identidad de la cuenta siguiente

**Impide aprobar. Mecanismo heredado que permanece en la ruta modificada de envío de imágenes.**

Archivos Android:

- `ui/ChatSheet.kt:193-197`
- `ui/PrivateChatScreen.kt:47-49`
- `ui/RecetasViewModel.kt:251-258,271-289,1390-1395,1650,1674-1697,2076-2100`
- `data/repository/PrivateChatRepository.kt:51-75`
- `data/remote/AuthInterceptor.kt:15-23`
- `core/AppContainer.kt:51-56`

Dependencias del servidor consultadas para verificar la autoría:

- `backend/src/main/java/org/gipsybuho/recetasfamiliares/dm/PrivateChatController.java:76-86`
- `backend/src/main/java/org/gipsybuho/recetasfamiliares/dm/PrivateChatService.java:168-191,214-218`

**Escenario concreto**

1. Ana y Luis pertenecen a la misma familia y tienen una conversación privada entre ambos.
2. Ana, desde un teléfono compartido, abre esa conversación, escribe un texto y elige una fotografía.
3. El selector devuelve la URI. `sendPrivateImage()` comprueba correctamente la conversación abierta y la conexión.
4. La lectura o decodificación de la imagen tarda. Por ejemplo, la URI corresponde a un proveedor de contenido que todavía debe recuperar la fotografía.
5. Mientras continúa la operación en `Dispatchers.IO`, Ana cierra el chat y cierra su sesión.
6. Luis inicia sesión en el mismo teléfono.
7. Termina la compresión pendiente de Ana. La operación continúa y llama a `privateChatRepository.sendImages()` con la familia y la conversación originales.
8. `AuthInterceptor` obtiene el token vigente, que ahora pertenece a Luis.
9. Luis es participante legítimo de esa conversación. El servidor admite la solicitud y obtiene el autor de `authentication.getName()`.

El resultado posible es una imagen y un texto elegidos por Ana que quedan publicados **como si Luis los hubiera enviado**.

No requiere que el servidor admita a una persona ajena a la conversación. Precisamente por eso el caso de los dos participantes legítimos es relevante.

**Causa**

La nueva comprobación de `privateChatIn(conversationId)` se realiza antes de iniciar la preparación de la imagen.

La operación de preparación y envío vive en `viewModelScope`. Cerrar el chat o terminar la sesión limpia el estado visible, pero no cancela esa operación pendiente.

Después de `compressImage()` falta comprobar que la identidad que inició el envío sigue correspondiendo a la sesión que lo autorizará.

`OpenPrivateChat` ya conserva la cuenta. Esa información se utiliza para decidir si se muestra una respuesta, pero no protege la autorización de este envío.

La ruta familiar equivalente de `RecetasViewModel.kt:1862-1885` presenta el mismo mecanismo. En ese caso basta con que ambas cuentas pertenezcan a la familia correspondiente.

**Distinción respecto a la base**

He contrastado `sendPrivateImage()` con `53ca3d3`. La preparación asíncrona y la llamada posterior al repositorio ya existían.

La corrección de esta ronda protege el identificador de conversación al comenzar la acción. No introduce la carrera de cambio de cuenta, pero tampoco la cierra en la ruta que acaba de modificar.

Lo considero dentro del ámbito solicitado porque afecta directamente al envío privado de imágenes protegido por R330 y al supuesto explícito de cambiar de cuenta con una operación a medias.

**Propuesta mínima**

1. Vincular la operación de preparación y envío a la sesión que la inició.
2. Cancelar las operaciones pendientes de esa sesión al terminarla.
3. Comprobar de nuevo la identidad después de preparar la imagen y antes de enviarla.
4. Impedir que una solicitud pendiente pueda adquirir las credenciales de una sesión distinta al ejecutarse o reintentarse.

La comprobación posterior a la compresión reduce la ventana principal. La vinculación de la autorización a la sesión original es necesaria para cubrir también una petición que todavía espera su ejecución en la capa HTTP.

Añadir una prueba determinista que suspenda la preparación de la fotografía, cambie entre los dos participantes de la misma conversación y libere después la preparación. Debe comprobar que no sale una petición autorizada como la segunda persona.

No he reproducido experimentalmente esta secuencia. El hallazgo procede del recorrido estático completo desde el selector hasta la asignación del autor en el servidor.

### R336 — Media — Guardar una edición puede perder lo escrito después dentro del mismo diálogo

**Aplazable al sprint de formularios o al de chat. Comportamiento heredado.**

Archivos:

- `ui/ChatSheet.kt:289-292,521-540`
- `ui/RecetasViewModel.kt:1700-1717,1888-1905`

**Escenario concreto**

1. Se abre un mensaje que contiene «Pan».
2. Se escribe «Pan y leche» y se pulsa Guardar.
3. La respuesta tarda.
4. El campo continúa habilitado. Sin cancelar ni cerrar el diálogo, se añade «y huevos».
5. Llega la respuesta favorable del primer guardado.
6. La comparación `editing === line` es verdadera porque sigue siendo la misma apertura.
7. Se cierra el diálogo y se pierde «y huevos».

También se puede pulsar Guardar otra vez mientras sigue pendiente la primera petición. No existe una protección que ordene esos dos guardados dentro del editor.

La corrección de R331 funciona para aperturas diferentes. Este recorrido conserva la misma apertura.

**Propuesta mínima**

Desactivar temporalmente el campo y el botón Guardar mientras se procesa la petición, recuperándolos si falla. Otra opción es conservar una versión del borrador y cerrar únicamente cuando siga coincidiendo con la versión enviada.

Añadir una prueba que modifique el texto después de pulsar Guardar y antes de resolver el callback.

### R337 — Media — Una respuesta privada tardía puede descartar un formulario abierto dentro de Perfil

**Aplazable al sprint 3.2. Variante heredada que la nueva condición de navegación cubre parcialmente.**

Archivos:

- `ui/RecetasApp.kt:503-510,707-718`
- `ui/ProfileScreen.kt:110,175-183,421-429,668-699`
- `ui/RecetasViewModel.kt:1554-1567`

**Escenario concreto**

1. Una persona administradora pulsa el botón de mensaje privado de un miembro.
2. La petición tarda.
3. Sin abandonar Perfil, abre «Crear familia».
4. Empieza a escribir el nombre.
5. Llega la respuesta de la conversación pendiente.
6. `tab == MainTab.PROFILE` sigue siendo verdadero y se abre la conversación.
7. `MainShell` deja de componer `ProfileScreen`. El diálogo y su nombre, almacenados mediante `remember`, se descartan.
8. Al cerrar el chat, el formulario anterior ya no está.

El mismo principio afecta a otros editores locales de Perfil que permitan comenzar una interacción mientras queda pendiente la apertura del privado.

No he identificado aquí un envío a un destinatario incorrecto. El impacto es la pérdida de un borrador.

**Propuesta mínima**

Invalidar la apertura pendiente cuando se inicia otra interacción modal en Perfil, o mantener un identificador de la solicitud asociado a la interacción concreta de Miembros y comprobar que continúa vigente antes de navegar.

Añadir una prueba equivalente a `unChatQueTardaEnAbrirseNoTapaOtroApartado`, manteniendo Perfil y abriendo un formulario antes de completar la respuesta.

## 3. Qué demuestran las pruebas nuevas

Las referencias de pruebas son relativas a `android/app/src/test/java/org/gipsybuho/recetasfamiliares/`.

| Prueba | Valoración |
|---|---|
| `ui/FamilyInViewTest.kt:344-380` | Comprueba respuestas inversas, una nueva petición intencionada, apertura de otro privado, apertura del familiar y cambio de usuario con la petición pendiente. Respalda R330. |
| `ui/FamilyInViewTest.kt:382-398` | Comprueba que las acciones identificadas con una conversación distinta se rechazan. La comprobación de imagen ocurre antes de prepararla. No cubre R335. |
| `ui/FamilyChangeScreenTest.kt:427-443` | Comprueba que desaparecen el borrador y la confirmación de vaciado al cambiar de conversación. No ejecuta un selector real de fotografías. |
| `ui/FamilyChangeScreenTest.kt:446-465` | Demuestra que la respuesta pendiente no tapa Despensa y que una solicitud posterior desde Perfil sí abre el chat. No cubre R337. |
| `ui/ChatSheetScreenTest.kt:157-178` | Comprueba una edición distinta y una nueva apertura del mismo mensaje frente a una respuesta anterior. Respalda R331. No modifica el borrador dentro de la misma apertura pendiente. |
| `ui/RecetasViewModelTest.kt:896-908` | Verifica que `0,001 / 4` se entrega al repositorio como `0,001`. Respalda R332 en el límite entre el `ViewModel` y el repositorio. |
| `ui/RecipeDetailScreenTest.kt:189-198` | Comprueba el recorrido 100 → 99 → 100. Respalda R333. |
| `ui/RecipeDetailScreenTest.kt:201-205` | Pulsa Cocinar y comprueba la pantalla sin pasos. Respalda R334. |
| `ui/FamilyChangeScreenTest.kt:348-405` | Amplía la comprobación de aislamiento a las cifras locales de Perfil mientras siguen pendientes los datos de la familia nueva. |

### Cambio de familia y cambio de cuenta en los privados

La corrección del simulador en `RecetasViewModelTest.kt:84-86` es válida. El getter de `familyId` consulta ahora el valor vigente del flujo.

En `RecetasViewModelTest.kt:496-512` existe un cambio efectivo de familia, con la respuesta de la consulta anterior todavía pendiente.

Hay un matiz de cobertura. `stopChatBadge()` también vacía `unreadOfAll`. Por ello, comprobar únicamente que el contador final está vacío no demuestra de manera aislada que se haya rechazado la respuesta antigua. La prueba complementaria de `FamilyInViewTest.kt:418-430` comprueba directamente que aquella respuesta tampoco rellena la bandeja de la familia nueva.

La nueva prueba de `RecetasViewModelTest.kt:515-531` cubre el cambio de persona manteniendo la familia y comprueba la limpieza de los contadores anteriores. El resultado comunicado de la mutación `a10` respalda la utilidad de esa prueba.

### Mutaciones

He comprobado las definiciones de `i1` a `i12` y sus resultados registrados.

Las mutaciones cubren las defensas principales de esta ronda, incluida la identidad de cada apertura del editor y la separación de las conversaciones en Compose.

Las 85 mutaciones detectadas aportan evidencia útil sobre las condiciones modificadas deliberadamente. No cubren la adquisición de credenciales después de una preparación de imagen suspendida ni las otras dos secuencias descritas en este informe.

## 4. Otros recorridos revisados

**Compra desde una receta.** La familia explícita, la identidad de la cuenta, la comprobación de permisos y la transacción conjunta de lista y producto mantienen las defensas incorporadas en las rondas anteriores. No he encontrado otro bloqueante en esa ruta.

**Avisos de actividad.** La numeración de las consultas y el registro de los cambios posteriores a cada petición impiden que una respuesta anterior sustituya las novedades protegidas por esos cambios. La búsqueda se cierra al pulsar el apartado antes de marcarlo como visto.

**Cambio de familia.** Se mantienen el filtrado de las colecciones, la retirada de la transición de la receta, la separación de las hojas del menú y la limpieza del estado de los chats. No he encontrado una reaparición de R327.

**Formularios.** R329 continúa aplazado al sprint 3.2. No lo vuelvo a registrar ni condiciono la aprobación a su resolución.

**Aplazamientos anteriores.** Mantengo fuera de este dictamen los trabajos de escritorio, la normalización pendiente del filtro de despensa, la numeración de las consultas ya identificadas, la reconexión y los demás residuos declarados que esta tarea no modifica.

## 5. Validación

### Ejecutada en esta revisión

- Inspección en solo lectura de los cambios Android entre `53ca3d3` y `7bd4a32`, con revisión específica del tramo desde `70443cc`.
- Contraste con la implementación de la base para distinguir mecanismos heredados.
- Comprobación de que el árbol Android disponible coincide con el commit solicitado. El `HEAD` local es `49e55a8`, cuyos cambios posteriores son de coordinación y evidencia.
- Cálculo del SHA-256 de `evidencia.json` y del archivo de validación registrado. Ambos coinciden con la huella solicitada.
- Comprobación del commit, base, tarea sustituida y código de salida del perfil Android en la evidencia.
- Recuento independiente de las 50 clases de pruebas registradas en `tests.txt`, con un total de **606 pruebas**.
- Recuento de los **85 resultados de mutación** registrados.
- Inspección de `scan.txt` y de las pruebas relacionadas con los hallazgos.
- `git diff --check` sobre el rango Android, sin incidencias.
- Revisión estática de aislamiento de cuentas, autorización, persistencia y operaciones asíncronas con los criterios aplicables de `owasp-security`.

### Evidencia aportada por el implementador

| Validación | Resultado registrado |
|---|---|
| Android | 606 pruebas, 0 omitidas, 0 fallos, 0 errores |
| Perfil Android del piloto | Código de salida 0 |
| Mutaciones | 85 de 85 detectadas |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 URI de ejemplo no verificadas, 0 bloqueantes |

### No ejecutada

- Gradle, Maven, compilación independiente y pruebas unitarias, por la restricción expresa de solo lectura.
- Ejecución independiente de mutaciones, Semgrep o TruffleHog.
- Reproducción dinámica de R335, R336 y R337.
- Pruebas en teléfono real, TalkBack, Android 15 o posterior y diccionarios reales de `Hyphens.Auto`.
- Validación del diálogo de edición a 411 dp. Se mantiene la limitación declarada de Robolectric.
- Inspección visual independiente de las capturas.
- `owasp-compliance-checker`, no disponible en esta sesión. No emito un PASS de cumplimiento OWASP.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 6. Condición para aprobar y estado de la ronda

**R335 impide aprobar.** Debe garantizarse que una fotografía preparada durante una sesión no pueda publicarse bajo la identidad de la siguiente, con una prueba que fuerce ese cambio durante la preparación.

R336 y R337 pueden pasar a una tarea posterior.

No solicito reabrir R330 a R334. Sus escenarios originales están corregidos.

Al haberse agotado la ronda 3 de Codex, corresponde aplicar el procedimiento de `PENDIENTE_INTERVENCION_HUMANA` establecido en `AGENTS.md`. No procede una cuarta ronda ordinaria ni doy por aceptado el riesgo.

**Revisión pendiente:** Google Antigravity, ronda 3, según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
