Commit: de79490052c1fb1b0ca3d9a58b5fc6e6b8c2b261
Evidencia-SHA256: 0436a75c8ceca92d7565f2c737289e23aad73c9417aed099734365469f98ac34
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 1 de 3.** Impiden aprobar R314, R315, R316 y R317. R318 puede aplazarse.

## Hallazgos

### R314 — Bloqueante — «+ Lista» no conserva la identidad de origen

**Introducido por este cambio.**

- `RecipeDetailScreen.kt:254`
- `RecetasViewModel.kt:930-952`
- `RecipeBookScreen.kt:136-170`

La acción recibe nombre, cantidad y unidad. Obtiene la familia activa cuando se ejecuta, sin comprobar que coincida con `recipe.familyId`. Tampoco conserva la cuenta que inició la operación.

**Escenario.**

1. Una persona tiene abierta una receta de A con ingredientes pendientes.
2. Una actualización de familias cambia automáticamente a B.
3. Durante la transición de salida del detalle se pulsa «+ Lista» sobre un ingrediente de A.
4. Si el manejador todavía está disponible, captura B como familia de origen. La comprobación de la línea 942 acepta B y puede apuntar allí el ingrediente de A.

Hay además un problema independiente de la animación. Una operación que espera el `Mutex` puede continuar después de cambiar de cuenta dentro de la misma familia. La comprobación de familia sigue siendo favorable. La rama de duplicados incluso emite el nombre del ingrediente y de la lista antes de comprobar la familia.

El repositorio comprueba que la lista pertenece a la familia activa, pero desconoce la procedencia del ingrediente.

**Propuesta mínima.** Pasar la familia de la receta y conservar la identidad de sesión al iniciar la acción. Comprobar ambas al entrar en el `Mutex`, después de las suspensiones y antes de escribir o emitir mensajes. Desactivar las acciones del detalle saliente cuando deje de corresponder a la familia activa.

Añadir pruebas con cambio de cuenta dentro de la misma familia, operación en espera del `Mutex` y pulsación durante la transición.

La posibilidad de pulsar durante la animación requiere confirmación instrumental. La ausencia de vinculación con la cuenta y la receta sí está comprobada en el código.

### R315 — Alta — Un miembro sin permisos puede modificar la compra localmente desde una receta

**Introducido por este cambio.**

- `RecipeDetailScreen.kt:242-255,478-486`
- `RecetasViewModel.kt:930-952`
- `RecetasApp.kt:756-757,807,850`

La pantalla de compra restringe las modificaciones a `OWNER` y `ADMIN`. El nuevo botón del detalle prescinde de esa comprobación.

**Escenario.**

1. Un `MEMBER` abre una receta con un ingrediente ausente de la despensa.
2. Sin conexión, pulsa «+ Lista».
3. Se crea una lista local si hace falta y se guarda el producto.
4. La aplicación confirma la incorporación. Al recuperar la conexión, el servidor rechaza la escritura.

He comprobado que `SyncService.java:271,539-546` exige permisos de edición. El problema afecta al estado local y a la confirmación que recibe la persona. No he encontrado una evasión de la autorización del servidor.

**Propuesta mínima.** Aplicar la misma restricción que en Compra al mostrar «+ Lista» y comprobar el rol vigente en el `ViewModel` antes de escribir.

Añadir pruebas para `MEMBER`, para pérdida de permisos mientras espera la operación y para `OWNER` y `ADMIN`.

### R316 — Alta — Una respuesta antigua puede confirmar novedades que nadie ha abierto

**Introducido por este cambio.**

- `RecetasViewModel.kt:1392-1399,1410-1419`
- `FamilyActivityService.java:91-93`
- `UserSectionLastSeenRepository.java:37-44`

`activityChangedAt` registra tanto aperturas como respuestas del servidor. Cuando llega una respuesta antigua con novedades y la sección está apagada, el código interpreta que la persona la abrió y llama a `tellSectionSeen()`.

Esa interpretación no siempre es válida.

**Escenario.**

1. Se solicita una primera consulta de novedades que devuelve `NOTE=true`, pero su respuesta queda retrasada.
2. Otro dispositivo abre las notas.
3. Una segunda consulta devuelve `NOTE=false` y se aplica antes que la primera.
4. Se publica una nueva nota mientras el móvil carece de conexión en tiempo real.
5. Llega la primera respuesta atrasada. El móvil envía una confirmación de lectura aunque aquí nadie haya abierto las notas.

El servidor utiliza `markLatestSeen`, que confirma la actividad más reciente cuando recibe la petición. Por tanto, puede quedar vista también la tercera novedad.

**Propuesta mínima.** Separar el orden de las aperturas explícitas del orden de las respuestas aplicadas. Una respuesta superada por otra consulta debe descartarse sin producir una escritura. Solo debe confirmarse una apertura realmente registrada y todavía pertinente.

Añadir una prueba con dos respuestas invertidas y verificar expresamente que no se invoca `markSectionSeen()` cuando nadie abrió el apartado.

### R317 — Media — Ya no se puede eliminar la última foto de una receta

**Regresión confirmada.**

- `RecipeDetailScreen.kt:265-271,319-322,563-575`
- `RecipeScreens.kt:53-64`
- Base anterior `RecipeScreens.kt:593-597`

Antes se mostraban las miniaturas cuando existía al menos una foto. Ahora solo aparecen cuando `photos.size > 1`.

**Escenario.**

1. Abrir una receta con una sola foto.
2. Intentar eliminarla mediante pulsación prolongada.
3. La portada carece de esa acción, la miniatura no se compone y el menú únicamente permite añadir fotos o eliminar la receta completa.

También sucede al borrar una de las dos últimas fotos.

**Propuesta mínima.** Recuperar `photos.isNotEmpty()` para las miniaturas o proporcionar la misma acción de eliminación sobre la portada.

Añadir una prueba con una sola foto y otra que compruebe la transición de dos fotos a una.

Aunque su severidad sea Media, recomiendo corregirlo antes de aprobar porque desaparece una función existente y la corrección es pequeña.

### R318 — Media — «+ Lista» desaparece cuando la despensa está completamente vacía

**Introducido por este cambio. Aplazable.**

- `RecipeDetailScreen.kt:242-254,452,478`
- `RecipeKitchen.kt:39-46`
- `HelpContent.kt:33`

Si `stock.isEmpty()`, se construye un mapa vacío. Todos los ingredientes reciben `pantry=null` y ninguno ofrece la acción de compra.

**Escenario.** Una familia comienza a utilizar la aplicación, tiene recetas y todavía no ha registrado ningún producto en la despensa. No puede añadir ingredientes desde la receta. Basta registrar un producto cualquiera para que aparezca la acción en los demás ingredientes ausentes.

**Propuesta mínima.** Distinguir una despensa pendiente de carga de una despensa cargada y vacía. Permitir añadir ingredientes en este último estado, respetando los permisos de R315.

Si se decidió ocultar deliberadamente la integración hasta que exista inventario, conviene documentarlo y adaptar la ayuda.

## Valoración de las pruebas

La evidencia aportada es favorable para los escenarios que realmente se han probado.

| Área | Qué demuestra | Qué queda sin demostrar |
|---|---|---|
| Chats compartidos | Edición, borrado, confirmaciones, conservación del borrador durante el envío y bloqueo sin conexión | Recorridos completos con conexiones reales y cambios de sesión durante operaciones pendientes |
| Privados | Filtrado por familia, consulta pendiente, fallo de consulta y respuesta antigua de la bandeja | Reconexión real y comportamiento integral con el servidor |
| Novedades | Conservación de avisos posteriores a una petición y apertura durante una consulta | Dos consultas invertidas con efectos de escritura sobre el servidor, R316 |
| Cambio de familia | Cierre de detalles, cocina, chats y diálogos una vez estabilizada la composición | Interacción durante la transición y correspondencia entre los datos visibles y la familia activa |
| «+ Lista» | Redondeo, duplicado existente, creación serializada y cambio de familia durante una consulta | Cambio de cuenta, permisos, duplicado concurrente del mismo ingrediente y despensa vacía |
| Modo cocina | Salida al cambiar de familia y cálculos auxiliares | Temporizador, pausa, reinicio, volumen y gestos mediante recorridos completos |

Hay dos limitaciones particularmente relevantes.

- `FamilyChangeScreenTest.kt:144-183` espera a que Compose quede inactivo. Además, vuelve a pulsar la receta de A después de cambiar a B porque mantiene una lista fija. Demuestra el reinicio del modo cocina, pero no demuestra el aislamiento de las recetas mostradas.
- `RecetasViewModelTest.kt:772-789` realiza dos pulsaciones con **ingredientes distintos**, Harina y Leche. Demuestra que se crea una sola lista. No demuestra que dos pulsaciones concurrentes sobre el mismo ingrediente produzcan un único artículo.

Las veinte mutaciones detectadas aportan evidencia útil sobre las condiciones modificadas. No cubren los escenarios anteriores.

## Problemas anteriores y tareas posteriores

**R311 y R312.** Mantendría su tratamiento separado. En Android ya se marcaba la sección como vista al pulsarla y la actualización de datos dependía de la sincronización. No considero que esta tarea deba resolver por completo ese comportamiento anterior.

R316 sí corresponde a esta ronda porque introduce una nueva confirmación de lectura provocada por una respuesta obsoleta.

También mantendría en las tareas previstas los borradores al retroceder o girar, los formularios, la reconexión y los problemas anteriores de sesión del chat.

No he identificado otra regresión demostrable en la conexión independiente de los dos chats ni en el acceso a los cinco apartados.

## Validación ejecutada

- Revisado el rango Git solicitado y contrastado con el estado anterior.
- Verificada la huella SHA-256 de la evidencia entregada y de su copia versionada.
- Comprobado que el commit posterior `6135088` únicamente cambia coordinación y evidencia.
- Contrastado `diff-tarea.patch` con Git. Coincide con el rango excluyendo `HANDOFF.md` y `.agents/review-ledger.yaml`. El parche contiene 43 de los 45 archivos del rango y recoge todos los cambios Android.
- Recalculados los totales de las 48 clases recogidas en `tests.txt`. **550 pruebas, cero omitidas, cero fallos y cero errores.**
- Revisados los resultados aportados de las mutaciones, 10/10 de avisos y 10/10 de cambio de familia.
- Revisado `scan.txt`. Semgrep sin hallazgos y TruffleHog con tres URI de ejemplo no verificadas, sin bloqueantes.
- `git diff --check` sin incidencias observadas.
- Consultadas las colas de revisión con Node 24.
- Revisión estática de aislamiento, autorización y tratamiento de respuestas asíncronas conforme a `owasp-security`.

## Validación no ejecutada

- Gradle, Maven, compilación y repetición de las pruebas o mutaciones.
- Repetición independiente de Semgrep y TruffleHog.
- Emulador, teléfono físico, TalkBack y Android 15 o posterior.
- Validación completa de autoría. `--authorship` terminó con `EPERM` al intentar crear el directorio temporal de comprobación de merges en este entorno de solo lectura.
- `owasp-compliance-checker` no está disponible en esta sesión. No declaro un cumplimiento automatizado.

No he modificado archivos del proyecto, realizado commits ni lanzado subagentes.

**Cierre de ronda.** Solicito corregir R314–R317 y aportar las regresiones correspondientes antes de la segunda revisión. R318 puede quedar registrado para una tarea posterior. Continúa pendiente la revisión independiente de Google Antigravity.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
