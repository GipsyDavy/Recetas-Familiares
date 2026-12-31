Commit: 5bd17ac0629c276321fc6ad5cf8d97f6e2d9a076
Evidencia-SHA256: d4324ad03cab26060e93f3da6e238ac7401f56b7712157acb094addeb20b5ba4
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-atras-y-giro`. Ronda 1 de 3.

**Impiden aprobar R351 y R352.** Ambos permiten perder el estado correcto de una operación iniciada por el usuario. Las demás reservas son aplazables.

## 1. Hallazgos

### R351 — Alta — El temporizador puede arrancar automáticamente en otro paso tras sincronizar

**Regresión introducida. Impide aprobar.**

Archivos afectados

- `ui/CookingScreen.kt:130-136,158-167`
- `ui/BackAndRotationTest.kt:312-327,374`
- `data/local/Daos.kt:101-107`

El estado `ticking` se conserva mediante `remember(index)`. El temporizador se reconstruye mediante `remember(index, step?.timerMinutes)`. Ninguna de las dos claves identifica el paso concreto.

Escenario reproducible por inspección del código:

1. Se inicia el temporizador de cinco minutos del primer paso.
2. Otra persona reordena los pasos o elimina el primero.
3. La sincronización coloca en la primera posición otro paso de ocho minutos.
4. El índice sigue siendo cero. El temporizador nuevo hereda `running = true` y comienza a contar ocho minutos sin intervención del usuario.

También puede conservarse la intención de estar en marcha cuando desaparecen los minutos y reaparecen posteriormente.

La base ya confundía pasos distintos que coincidían en índice y duración. **La regresión consiste en transmitir ahora la marcha incluso cuando cambia la duración y se construye otro temporizador.**

La prueba nueva presenta además un problema significativo. Su función auxiliar construye el identificador con `"paso-$minutes"`. Cambiar de cinco a ocho minutos cambia también la identidad del paso. Por tanto, la prueba exige que continúe funcionando precisamente en un caso que debería distinguirse de la edición del mismo paso.

**Propuesta mínima.** Incorporar `step?.id` a las claves de la marcha y del temporizador. Reiniciar la marcha cuando desaparezca un temporizador válido. Mantener el identificador estable en la prueba de edición de minutos y añadir otra prueba que sustituya el paso por otro identificador en la misma posición.

### R352 — Alta — «Atrás» descarta el mensaje que se está escribiendo en ambos chats

**Regresión en la navegación del sistema. Impide aprobar.**

Archivos afectados

- `ui/ChatSheet.kt:180,188,257-264`
- `ui/ConversationsScreen.kt:62-72`
- `ui/RecetasApp.kt:501-513`
- `ui/BackAndRotationTest.kt:118-134`

El nuevo `BackHandler(onBack = onClose)` cierra directamente la conversación. El borrador reside exclusivamente en un `remember` de `ChatSheet`.

Escenario:

1. Se escribe un mensaje familiar o privado sin enviarlo.
2. Se oculta el teclado.
3. Se pulsa «Atrás».
4. Se vuelve a abrir la conversación.

El mensaje ha desaparecido sin confirmación.

La flecha de cierre ya tenía ese comportamiento. El cambio lo extiende al botón y al gesto del sistema. En Android 12 y posteriores, la salida predeterminada desde una actividad raíz de lanzamiento puede dejar la tarea en segundo plano conservando su estado. El nuevo manejador desmonta expresamente el chat. [Comportamiento documentado por Android](https://developer.android.com/guide/components/activities/tasks-and-back-stack).

Las dos pruebas nuevas comprueban el cierre de conversaciones vacías mediante un contador. No escriben mensajes ni comprueban qué queda al volver.

**Propuesta mínima.** Aplicar la confirmación de salida al borrador no vacío, reutilizando `LeaveFormOnBack` o una guarda equivalente. Mantener la salida inmediata cuando esté vacío. Probar ambos chats con «Seguir editando» y «Salir sin guardar».

Esto es independiente del problema anterior de edición de mensajes reservado para el sprint 3.2.

### R353 — Media — La barra de navegación puede recuperar colores incorrectos al cambiar el modo del sistema

**Consecuencia nueva de gestionar `uiMode` sin recrear la actividad. Aplazable.**

Archivos afectados

- `AndroidManifest.xml:22`
- `ui/theme/Theme.kt:36-55,69-85`
- `ui/theme/Pizarra.kt:92-99,127-140`
- `ui/RecetasApp.kt:591-600`
- `ui/RecipeDetailScreen.kt:141-161`

El tema Compose sí consulta `isSystemInDarkTheme()` y actualiza su paleta.

El problema está en los efectos que escriben sobre la ventana. `RecetasTheme` vuelve a configurar las barras al cambiar el modo. Sin embargo, `BoardSystemBar` conserva un `DisposableEffect(window, color, darkIcons)` cuyos argumentos pueden permanecer idénticos, porque la pizarra sigue siendo oscura también durante el día.

Al pasar de oscuro a claro con la navegación principal visible, el efecto general puede imponer iconos oscuros y sobrescribir la configuración específica de la pizarra. En el detalle también se restauran valores de la ventana capturados antes del cambio de tema.

**Propuesta mínima.** Hacer que la configuración específica de las barras se reaplique al cambiar el modo efectivo y comprobar que al abandonar el detalle se restaura el tema vigente.

Hallazgo estático, sin reproducción visual independiente. Conviene comprobarlo antes de publicar Android.

### R354 — Baja — El umbral de desplazamiento de la portada conserva la densidad anterior

**Consecuencia nueva de gestionar `density` sin recrear la actividad. Aplazable.**

Archivos afectados

- `AndroidManifest.xml:22`
- `ui/RecipeDetailScreen.kt:201-204,301`

`pastPhoto` captura `density` dentro de un `remember` sin claves.

Si cambia la densidad con una receta abierta, los elementos se vuelven a medir, pero el cálculo que decide cuándo mostrar el fondo de la barra superior puede seguir convirtiendo los 220 dp con la densidad anterior.

**Propuesta mínima.** Utilizar `remember(list, density)` para el estado derivado o calcular el umbral en píxeles antes de recordarlo y emplearlo como clave.

### R355 — Media — En Familia, el gesto descendente sobre las notas puede activar la actualización antes de recuperar los chats

**Riesgo introducido por el desplazamiento anidado. Aplazable.**

Archivos afectados

- `ui/SharedComposables.kt:125-133`
- `ui/MainSections.kt:75-85`
- `ui/NotesScreens.kt:99-101,151-152`
- `ui/FamilyChangeScreenTest.kt:492-517`

En Familia, el orden de los componentes es:

`verticalScroll` exterior → `PullToRefreshBox` → `LazyColumn` de notas.

Con los chats completamente desplazados hacia arriba y la lista de notas en su inicio, el arrastre descendente sobre la lista puede ser consumido por `PullToRefreshBox` antes de alcanzar el desplazamiento exterior. La implementación de [Material 3](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/pulltorefresh/PullToRefresh.kt) consume el desplazamiento descendente disponible durante `onPostScroll`.

La prueba actual solo desplaza hacia arriba desde la cabecera. No comprueba el recorrido inverso.

No he demostrado que los chats resulten completamente inaccesibles. El gesto iniciado fuera de la lista puede permitir recuperarlos.

**Propuesta mínima.** Comprobar el desplazamiento de vuelta desde una nota con la lista en su inicio. Si se reproduce la interferencia, situar la actualización alrededor del conjunto desplazable o impedir que consuma el gesto mientras quede cabecera por recuperar.

### R356 — Baja — Las pruebas de giro acreditan configuración y recomposición parcial

**Limitación de las pruebas nuevas. Aplazable.**

Archivos afectados

- `ui/BackAndRotationTest.kt:329-342`
- `ui/FamilyChangeScreenTest.kt:521-531`

La primera prueba consulta las banderas del manifiesto mediante `PackageManager`. Detecta correctamente la eliminación de cualquiera de las nueve declaraciones, pero no gira una instancia de `MainActivity`.

La segunda modifica una altura de 600 a 200 dp y vuelve a 600 dp. Comprueba realmente que se conserva el texto y el foco de una nota. No comprueba que el campo enfocado siga visible, la posición desplazada de la cabecera, la apertura real del teclado ni la conservación del formulario de Compra.

**Propuesta mínima.** Conservar ambas pruebas, precisar sus nombres y añadir una comprobación de visibilidad del campo enfocado y otra de conservación de texto y foco en `ShoppingAddBar` al cruzar el umbral.

## 2. Comprobaciones sin hallazgos adicionales

| Ámbito | Resultado de la revisión |
|---|---|
| Nota y producto | El manejador del detalle deja de componerse durante la edición. Cancelar la edición recupera el detalle. |
| Receta y cocina | El detalle excluye su manejador durante el modo cocina. La salida de cocina conserva la receta abierta. |
| Guardado de receta | El manejador adicional consume «Atrás» durante el guardado. La prueba cubre esta situación. |
| Confirmación de salida | Se comparan valores originales y actuales, incluidos ingredientes, pasos, fijación de notas y campos avanzados de despensa. |
| Conversaciones privadas | El retorno anticipado evita que la lista mantenga simultáneamente su propio manejador con el del chat privado. |
| Búsqueda y pestañas | La búsqueda tiene prioridad sobre el retorno general a Recetas en el recorrido comprobado. |
| Avisos descartados | El identificador `occurrence` se genera mediante UUID por aviso en `Repositories.kt:953`. No encontré una ruta normal que produzca claves repetidas. |
| «Más tarde» | El estado permanece fuera de la composición del diálogo y de los chats. El giro gestionado por el manifiesto conserva dicha composición. |
| `HeaderAndList` | Mantiene los mismos puntos de composición y proporciona altura finita a la lista interior. No encontré medición vertical infinita. |
| Recursos y widgets | No encontré recursos alternativos de orientación o modo nocturno que requieran reinflado manual. Los widgets mantienen sus propios receptores. |
| Activity Result | No encontré cambios que invaliden los registros de selección de imágenes o permisos durante los cambios gestionados. |
| R350 | Corregida. La prueba distingue los intentos de Bea y Ana y comprueba la secuencia y la identidad final. |

La declaración de `configChanges` es compatible con la actualización de las lecturas reactivas de Compose. No garantiza por sí sola la actualización de valores capturados dentro de efectos o estados recordados, como muestran R353 y R354. [Documentación de Android sobre cambios de configuración](https://developer.android.com/guide/topics/resources/runtime-changes).

## 3. Reservas anteriores y alcance

- **R348:** la prueba nueva y las capturas aportan evidencia favorable para alcanzar las primeras notas y productos con letra grande. Queda la reserva de interacción inversa de R355. Las hojas de capturas suministradas no incluyen el detalle de Compra.
- **R350:** corregida sin reservas adicionales.
- La pérdida de formularios al cambiar de pestaña o introducir una búsqueda que sustituye su contenido es anterior. No la contabilizo como regresión de esta ronda.
- El botón «Cancelar» durante el guardado de recetas, el formulario de despensa sin desplazamiento propio y la pérdida de estado por destrucción del proceso también son anteriores.
- No se ha revisado funcionalidad ajena al rango solicitado.

## 4. Validación ejecutada

| Comprobación | Resultado |
|---|---|
| Tabla de modelos, relevo y registro de la tarea | Consultados |
| Rango Git solicitado | Revisado |
| Código Android del árbol actual frente al commit solicitado | Idéntico |
| `diff-tarea.patch` frente al diff Git de sus rutas | Coincidente |
| SHA-256 de `evidencia.json` | Coincidente |
| SHA-256 de la evidencia versionada | Coincidente |
| `git diff --check` sobre Android | Sin errores |
| Recuento independiente de `tests.txt` | 52 clases, 657 pruebas, 0 omitidas, 0 fallos y 0 errores declarados |
| Resultados de mutaciones | 34 detecciones registradas de 34 |
| Inspección de ambas hojas de capturas | Ejecutada |
| Consulta de las tres colas de revisión | Ejecutada |
| Validador `--authorship` | Interrumpido por `EPERM` al crear el directorio temporal `recetas-merge-tree-*` |

El escaneo suministrado declara cero hallazgos de Semgrep y tres detecciones no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún bloqueante registrado.

La evidencia oficial corresponde al commit solicitado y declara una ejecución de pruebas Android con salida cero. **Las pruebas y mutaciones son evidencia aportada, no ejecuciones independientes de esta revisión.**

## 5. Validación no ejecutada

- Gradle, Maven, compilaciones y repetición de mutaciones, conforme a la restricción de solo lectura.
- Emulador, teléfono físico, TalkBack y compilación release.
- Reproducción dinámica de R351 a R355.
- Nueva ejecución de Semgrep, TruffleHog o auditoría OWASP. El encargo se limita a navegación, configuración, temporizador y pruebas, sin cambios de autorización, servidor o persistencia.
- Validación completa de autoría, por la restricción del entorno indicada anteriormente.

Sin modificaciones de archivos, commits ni subagentes.

## 6. Condiciones para la segunda ronda

1. **R351.** Vincular la marcha del temporizador a la identidad del paso y demostrar por separado la edición de minutos y la sustitución del paso.
2. **R352.** Evitar que «Atrás» descarte silenciosamente un borrador de chat familiar o privado.
3. Regenerar la evidencia sobre el commit corregido y aportar las pruebas de regresión correspondientes.

R353 a R356 pueden registrarse para una tarea posterior.

**Revisión independiente pendiente:** Google Antigravity, ronda 1, diseño y riesgo según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

**No recomiendo aprobar esta ronda hasta resolver R351 y R352.**
