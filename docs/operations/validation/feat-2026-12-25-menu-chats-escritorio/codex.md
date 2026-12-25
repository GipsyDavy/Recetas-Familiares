Commit: 3ea63fd0897d5115f6a64f44f0c95121fee89e3b
Evidencia-SHA256: c9eb2806ce20a7410716085b460dbf9238c7b2e8556847c048015329d0c6ca2e
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `feat-2026-12-25-menu-chats-escritorio` · Ronda 1 de 3.

Impiden aprobar R298, R299 y R300. Los tres afectan al aislamiento o a la vigencia de información presentada al usuario. Los demás hallazgos admiten corrección posterior.

Los escenarios siguientes proceden de revisión estática del código. No los he ejecutado personalmente en JavaFX.

## Hallazgos

### R298 — Bloqueante — La entrada oculta el servidor al que se envían las credenciales

**Archivos** `LoginView.java:88-102,275-296`, `ServerConfig.java:101-122`, `ApiClient.java:32,219-220`.

**Introducido por este cambio.**

Antes, la dirección del servidor estaba visible en el formulario. Ahora `show(serverRow, false)` la oculta inicialmente, incluso cuando hay una dirección personalizada guardada. El enlace permite volver a ocultarla después de editarla.

**Escenario**

1. Una persona utiliza un servidor personalizado en un ordenador compartido.
2. Cierra sesión y deja la aplicación preparada para la siguiente persona.
3. La siguiente persona ve el formulario de entrada sin indicación del destino configurado.
4. Introduce sus credenciales pensando que está accediendo al servidor habitual.
5. `doSubmit()` conserva la dirección oculta y `AuthRepository` envía las credenciales a ese servidor.

También sucede con la creación de cuenta. La validación de HTTPS no acredita que el servidor sea el que pretendía utilizar la persona que entra.

**Propuesta mínima.** Mantener visible la dirección efectiva cuando sea distinta de la predeterminada, incluido el caso de configuración impuesta por parámetro. Si se permite plegar el editor, conservar visible el destino personalizado. No permitir que una edición pendiente quede oculta sin ninguna indicación.

Añadir un recorrido con servidor personalizado, cierre de sesión y entrada de otra persona, comprobando el destino que muestra el formulario antes de enviar nada.

### R299 — Alta — Las pestañas pueden conservar avisos de la cuenta o familia anterior

**Archivos** `MainWindow.java:73,175-189,233-240,669-673`, `SectionTabs.java:32-49`.

**Introducido por este cambio.**

`showMain()` crea otro `SideMenu` y otro `Unseen`, pero conserva la misma instancia de `SectionTabs`. Sus botones mantienen el texto de los avisos anteriores.

`SectionTabs.show(view, unseen)` únicamente vuelve a aplicar los avisos cuando necesita reconstruir los botones.

**Escenario**

1. Ana entra en Familia y deja construidas sus pestañas.
2. Recibe tres mensajes privados. La pestaña muestra «Privados 3».
3. Entra en Perfil y cierra sesión. Las pestañas se ocultan, pero conservan sus botones.
4. Entra Berta. Su `Unseen` empieza vacío y su menú lateral también.
5. La consulta inicial de actividad se retrasa o falla.
6. Berta abre Familia directamente, sin pasar por Planificar.
7. `tabs.containsKey("chat")` devuelve `true`. Se selecciona Chat sin actualizar los textos de las demás pestañas.

Puede aparecer «Privados 3» en la ventana de Berta, aunque su apartado Familia no tenga mensajes pendientes. El mismo problema puede producirse al cambiar de familia dentro de una misma cuenta.

No he identificado exposición del contenido de los mensajes por este mecanismo. Sí se expone el contador anterior.

**Propuesta mínima.** Ejecutar `show(unseen)` siempre que se muestran las pestañas, fuera del bloque que decide si hay que construirlas. También es válido reiniciar sus botones al crear una nueva ventana principal.

El recorrido debe comprobar el texto real de las pestañas con la actividad inicial retenida o fallida. `Vida.java:94` comprueba el menú nuevo y luego abre Planificar, lo que reconstruye las pestañas y enmascara este caso.

### R300 — Alta — Una respuesta antigua de privados puede sobrescribir los avisos actuales al volver a la misma familia

**Archivos** `ConversationsView.java:199-224,236-242`, `MainWindow.java:218-223`, `AppSession.java:33,110-117`.

**Introducido por la solución de R289.**

La comprobación de `announceUnread()` compara cuenta y familia. La identidad de la cuenta se conserva durante un cambio de familia y volver a la familia inicial produce de nuevo un `Scope` igual.

La consulta iniciada por `updateUnread()` conserva el `PrivateUnread` y el listener de la pantalla anterior, incluso después de `shutdown()`.

**Escenario**

1. En la familia A llega un aviso privado desconocido. Se retiene la respuesta de `listConversations()`.
2. El usuario cambia a B y después vuelve a A, sin cerrar sesión.
3. La nueva pantalla de A recibe otros avisos y muestra el contador actualizado.
4. Termina la consulta de la primera pantalla de A.
5. `scope.equals(context.getSession().scope())` vuelve a cumplirse.
6. El listener antiguo llama a `MainWindow.updatePrivateChatBadge()` con su contador anterior y sustituye el vigente.

Puede reaparecer un aviso ya leído o desaparecer parte de los avisos actuales. El problema afecta tanto a la respuesta correcta como a la rama de error.

**Propuesta mínima.** Invalidar el listener en `ConversationsView.shutdown()` o comprobar además que la instancia que publica sigue siendo la `conversationsView` activa. Mantener la comprobación de `scope`.

Añadir un recorrido A → B → A con respuesta retenida y cantidades distintas. `Cuenta7.java:28` cubre A → B, pero no el regreso a A.

### R301 — Media — Una lista de familias vacía conserva opciones que ya no son válidas

**Archivos** `MainWindow.java:344-349,366-386`, `SideMenu.java:143-162`.

**Regresión respecto a 4.2.**

`activeOf()` devuelve `null` ante una lista vacía. `loadFamily()` retorna sin actualizar el menú y sin avanzar `familiesShown`.

**Escenario**

1. El menú contiene dos familias y permite cambiar entre ellas.
2. Una recarga correcta devuelve una lista vacía porque la cuenta ya no tiene pertenencias activas.
3. Permanecen el nombre anterior y las opciones antiguas del selector.
4. Una respuesta anterior todavía pendiente puede aplicarse después, puesto que la lista vacía tampoco quedó registrada como la más reciente.

En 4.2, `showFamilyChoices()` vaciaba las opciones, deshabilitaba el selector e indicaba que no había familias disponibles.

Esto es diferente del fallo de red contemplado en R297, donde conservar el menú anterior es deliberado.

**Propuesta mínima.** Procesar también las listas vacías en el hilo de JavaFX, aplicando las mismas guardas de menú, sesión y numeración. Deshabilitar el selector e indicar que no existen familias disponibles.

No atribuyo a este defecto acceso efectivo a información del servidor tras perder la pertenencia.

### R302 — Media — La actividad inicial puede borrar una novedad de Recetas recibida en tiempo real

**Archivos** `MainWindow.java:253-265,483-489,664-667`, `Unseen.java:21-23`.

**Problema anterior de orden de respuestas, agravado por este cambio.**

La carga inicial de actividad descarta siempre `activity.recipe()` porque Recetas es ahora la pantalla inicial. Posteriormente sustituye el conjunto completo de novedades.

**Escenario**

1. Se abre la aplicación y queda pendiente la consulta inicial de actividad.
2. El usuario pasa a Planificar.
3. Otra persona modifica una receta. El aviso en tiempo real marca Recetas.
4. Termina la consulta inicial, incluso pudiendo traer `recipe=true`.
5. Se construye `news` exclusivamente con Notas y Despensa. Desaparece la marca de Recetas sin que el usuario haya vuelto a abrirla.

En 4.2 existía la posibilidad de sobrescribir actividad con una respuesta antigua, pero sí se consideraba `activity.recipe()`.

**Propuesta mínima.** Evitar que la respuesta inicial sustituya novedades posteriores. Conservar, como mínimo, las recibidas desde que empezó la consulta y distinguir las secciones visitadas entretanto.

Añadir un recorrido con la respuesta de actividad retenida y un aviso de receta posterior a la navegación.

### R303 — Baja — El número de miembros no respeta la numeración de las recargas

**Archivo** `MainWindow.java:341-354,372-383`.

**Introducido por este cambio.**

La lista de familias comprueba `asked` y `familiesShown`. La respuesta de estadísticas ejecuta directamente `asking.showMembers(members)`.

**Escenario**

1. Una primera consulta obtiene cuatro miembros y su respuesta queda retrasada.
2. Se añade un miembro.
3. Una segunda consulta muestra correctamente cinco miembros.
4. La primera respuesta termina después y vuelve a mostrar cuatro.

La referencia al menú evita modificar el de otra familia, pero no distingue solicitudes sucesivas del mismo menú.

**Propuesta mínima.** Aplicar las estadísticas únicamente cuando `sideMenu == asking` y la petición siga correspondiendo a `familiesShown`.

### R304 — Media — El paquete de mutaciones entregado no se puede reproducir tal como está

**Archivos** `.superpowers/revision-61/recorridos/mutaciones.mjs:1,121-123,156-160,205`, `mutaciones.txt:131-134`.

**Limitación de la evidencia entregada.** No es un defecto funcional del escritorio.

He ejecutado únicamente la comprobación sintáctica del programa de mutaciones.

```text
node --check .superpowers/revision-61/recorridos/mutaciones.mjs
```

Resultado con Node 24.24.0:

```text
SyntaxError: Identifier 'fs' has already been declared
```

El archivo reúne varios programas con declaraciones repetidas. Además, el lanzador importa módulos de `C:/tmp/` y depende de otros lanzadores externos al paquete.

El registro contiene 133 líneas `cazado`. De ellas, 130 incluyen la comprobación que detectó el error. Las tres últimas, `l1`, `n7` y `n10`, indican que se repitieron, sin mostrar la comprobación que falló.

**Propuesta mínima.** Entregar los módulos separados con sus imports relativos, incluir los lanzadores necesarios y conservar la salida concreta de las tres repeticiones.

No hay fundamento para afirmar que las 133 detecciones sean falsas. El paquete permite contrastar parcialmente esa afirmación, pero no reproducirla íntegramente.

## Dictamen de los hallazgos anteriores

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R267 | Cerrado | `ChatLog.java:83-89,169-170` conserva los identificadores conocidos, incluidos los retenidos, y los excluye del nuevo recuento. |
| R268 | Cerrado | `MainWindow.java:1133-1138` comprueba la estancia, la pantalla activa y la búsqueda antes de reconstruir Ajustes. |
| R269 | Cerrado | `ChatView.java:435-438` y `PrivateChatView.java:341-344` respetan el reintento programado ante los avisos entrantes. |
| R270 | Cerrado | `PrivateChatView.java:384-386,694-697` descarta avisos cuando está cerrada y evita volver a pintar la conversación oculta. |
| R289 | Parcialmente cerrado | Se filtran las conversaciones ajenas identificadas correctamente. Persisten R299 y R300. El recuento conservador ante fallo de red sigue siendo una limitación explícita. |
| R294 | Cerrado | `FamilyMembersView.java:354-360` comprueba la identidad de entrada. Permite la recarga tras cambiar de familia dentro de la misma cuenta. |
| R297 | Cerrado para el fallo de red | La recarga fallida conserva el selector utilizable. R301 corresponde a una respuesta correcta vacía. |

No reabro R295 ni R296, asignados expresamente al sprint 6.2.

## Navegación y conservación de funciones

He comprobado estáticamente la correspondencia entre `Section`, `SectionTabs`, `SideMenu` y `MainWindow.navigateTo()`.

- Recetas conserva el recetario y la pizarra Hoy.
- Planificar permite alcanzar Menú y Compra.
- Despensa conserva su acceso directo.
- Familia permite alcanzar Chat, Privados, Notas y Miembros.
- Perfil contiene los ajustes, Ayuda y Cerrar sesión.
- La sincronización manual permanece disponible mediante la línea inferior.
- Las estadísticas familiares siguen presentes en Perfil.
- Los chats conservan exportación, vaciado, imágenes y acciones sobre mensajes propios.
- Miembros conserva las acciones de administración y el acceso al mensaje privado.

No he encontrado otra función perdida dentro del alcance solicitado. La retirada de Inicio y Salir está expresamente documentada.

## Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Rango Git solicitado | Revisado desde `fad0ffb` hasta `3ea63fd`. |
| Correspondencia del parche | Coincidencia exacta con el diff de los 29 archivos de escritorio. Los otros cinco archivos del rango son documentación y registro. |
| Cambios posteriores del escritorio | Ninguno entre `3ea63fd` y el HEAD disponible, `e133901`. |
| SHA-256 de la evidencia | Coincide con la huella solicitada y con el JSON versionado. |
| `git diff --check` | Sin incidencias. |
| Colas de los tres agentes | Consultadas. Codex y Google Antigravity tienen pendiente esta revisión. |
| `--authorship` | No completado. `EPERM` al intentar crear el directorio temporal `recetas-merge-tree-*`. |
| `node --check` de las mutaciones | Fallo sintáctico documentado en R304. |
| Revisión OWASP | Manual, centrada en aislamiento, autenticación, destino de credenciales y respuestas asíncronas. |

### Contraste de las pruebas aportadas

- **Escritorio.** La suma independiente de `tests.txt` da 332 pruebas, una omitida en `TokenVaultTest`, cero fallos y cero errores. `evidencia.json` registra la ejecución de Maven con código de salida 0.
- **Ventanas reales.** `despues.txt` contiene 545 comprobaciones `BIEN` y ninguna `MAL`. Los diez subtotales suman 545. Son comprobaciones individuales, algunas pertenecientes al mismo recorrido.
- **R289.** `antes.txt` documenta los fallos anteriores y `despues.txt` recoge la corrección de los casos representados. Faltan los órdenes de pasos de R299 y R300.
- **Modelo de chats.** `modelo.txt` declara 300.000 secuencias y cero discrepancias. No he encontrado en el paquete el programa generador que permita contrastar independientemente ese resultado.
- **Mutaciones.** El registro declara 133 de 133. La reproducibilidad queda limitada por R304.
- **Seguridad.** `scan.txt` declara cero hallazgos de Semgrep y tres URI de ejemplo no verificadas por TruffleHog, sin bloqueantes.

La huella del JSON vincula la ejecución registrada de Maven al commit. No acredita por sí sola los recorridos, las mutaciones ni el escaneo externo.

## Validación no ejecutada

No he ejecutado Maven, Gradle, compilación, ventanas JavaFX, mutaciones, servidor modelo, Semgrep ni TruffleHog. Tampoco he probado el servidor real ni el instalador.

`owasp-compliance-checker` no está disponible en este entorno. No declaro un PASS automatizado de cumplimiento OWASP.

No he modificado archivos, realizado commits ni lanzado subagentes.

## Condiciones para aprobar en la siguiente ronda

1. **R298.** Hacer visible el destino personalizado de las credenciales.
2. **R299.** Garantizar que las pestañas no conservan avisos de otra cuenta o familia.
3. **R300.** Invalidar las publicaciones de contadores procedentes de pantallas sustituidas, incluido el regreso A → B → A.
4. Aportar evidencia vigente sobre el nuevo commit y recorridos específicos de esos tres escenarios.

R301, R302 y R303 pueden quedar registrados para una corrección posterior. R304 puede resolverse al preparar el siguiente paquete de validación.

**Revisión independiente pendiente:** Google Antigravity, según el registro consultado.

**Cierre de ronda 1:** cambios requeridos. No recomiendo integrar este commit en `main`.
