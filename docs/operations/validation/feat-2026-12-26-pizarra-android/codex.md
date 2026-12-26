Commit: 5a5f8a64a3b96e038aef15692bb8083e4205a6bf
Evidencia-SHA256: 52110bbad7c9dad1b00398876ed13c962d0d959d5a30a7c4ad4297e610eacecd
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 1 de 3.** R324, R325 y R326 quedan cerrados en sus escenarios originales. Impide aprobar R327, por aislamiento entre familias. R328 y R329 pueden tratarse por separado.

## 1. Revisión de las correcciones anteriores

| Hallazgo | Dictamen |
|---|---|
| R324 | **Cerrado.** La familia de destino se transmite explícitamente a las dos inserciones. La comprobación final de autorización provoca el rollback si falla. |
| R325 | **Cerrado.** Se elimina la confirmación diferida. Abrir sin aviso conocido no genera después una petición de marcado. |
| R326 | **Cerrado.** Pulsar un apartado elimina la búsqueda y su consulta, permitiendo presentar el contenido seleccionado. |
| R322 | Sigue cerrado el escenario de confirmación redundante asociado a la consulta pendiente. |

La extracción de `insertList` e `insertItem` conserva las comprobaciones de pertenencia de las operaciones existentes. No he identificado una regresión de aislamiento causada directamente por esta extracción.

## 2. Hallazgos del rango completo

### R327 — Alta — La pizarra de hoy puede mostrar datos de la familia anterior y permitir abrir su receta

**Introducido por esta tarea en la nueva pizarra. Impide aprobar.**

Archivos de `android/app/src/main/java/org/gipsybuho/recetasfamiliares/`:

- `ui/RecetasViewModel.kt:133-145,189-190,818-823`
- `data/repository/Repositories.kt:412-416`
- `ui/RecipeBookScreen.kt:87-105,150-164,200-220`
- `ui/RecipeBook.kt:36-52,63-71`
- `ui/RecipeBookPieces.kt:84-100,109-121`
- `ui/RecipeDetailScreen.kt:187-190,211-223,454-457`

**Escenario concreto**

1. La familia A tiene una receta programada para hoy y un producto que caduca mañana.
2. El recetario recibe los datos de A y construye su pizarra.
3. Cambia la familia activa a B, por selección o por actualización de la pertenencia familiar.
4. El flujo de familia activa ya entrega B. Las consultas de recetas, menú y despensa de B todavía no han emitido sus primeros resultados.
5. Los `StateFlow` conservan entretanto las últimas listas de A. La pizarra calcula `todayMeals` y `useSoon` con esas listas sin comprobar su `familyId`.
6. En B pueden aparecer el plato programado y el nombre del producto de A.
7. Si se pulsa ese plato durante el intervalo, `onOpenRecipe` encuentra la receta en `allRecipes` y la asigna a `selectedRecipe`.
8. Cuando llegan las listas de B, la selección puede permanecer abierta. `remember(activeFamilyId)` ya se inicializó con B antes de la pulsación y no vuelve a reiniciarse al cambiar las listas.

El detalle detecta que `here` es falso y aplica `unattended()`. Esto bloquea la interacción y elimina la semántica accesible, pero continúa dibujando el título, la descripción y otros datos del objeto recibido. Además, `fullScreen` puede seguir ocultando las barras de navegación de la aplicación.

**Causa**

`flatMapLatest` sustituye la consulta observada, pero el `stateIn` conserva el último valor hasta recibir otro. No hay una emisión vacía obligatoria entre dos familias válidas.

El mecanismo de conservación de las listas existía anteriormente. Esta tarea añade un consumidor que presenta conjuntamente información del menú y de la despensa en el recetario, junto con una nueva ruta para abrir recetas desde esos datos.

La protección introducida para `household` resuelve precisamente este tipo de desfase en el detalle. Falta su equivalente en la pizarra.

**Propuesta mínima**

- Filtrar las recetas, el menú y la despensa utilizados por el recetario mediante la familia activa antes de construir la pizarra.
- Comprobar la pertenencia al seleccionar una receta, incluida la apertura mediante `openRecipeId`.
- Impedir que una receta de otra familia siga constituyendo una selección válida, aunque se reciba después de cambiar la clave de `remember`.
- Evitar utilizar únicamente la desaparición visual mediante animación como mecanismo de aislamiento.

**Prueba de regresión necesaria**

Construir una prueba con emisiones controladas:

1. Entregar recetas, menú y despensa de A.
2. Cambiar la familia activa a B.
3. Mantener suspendidas las tres consultas de B.
4. Comprobar que no aparecen el plato, el producto ni una acción que abra la receta de A.
5. Entregar las listas de B y comprobar que el recetario continúa siendo utilizable.

`FamilyChangeScreenTest.kt:156-173` comprueba el cierre de una receta previamente abierta. No comprueba una selección realizada con datos retenidos después del cambio de familia.

---

### R328 — Media — Las tarjetas de chat reducen el espacio disponible para guardar notas

**Regresión de espacio introducida por la nueva composición. Puede tratarse en la tarea de formularios 3.1.**

- `ui/MainSections.kt:75-85,90-103`
- `ui/NotesScreens.kt:94-106,267-290`
- `ui/theme/AppTheme.kt:646,650`

**Escenario concreto**

1. Abrir Familia en un teléfono de poca altura o con letra grande.
2. Con escala de fuente igual o superior a 1,4, las dos tarjetas de chat pasan a ocupar dos filas de al menos 60 dp cada una, además de sus separaciones.
3. Abrir «Nueva nota».
4. El formulario mantiene un título, dos campos, seis líneas mínimas para el contenido, la casilla de fijación y los botones finales.
5. Las tarjetas permanecen encima y el formulario carece de desplazamiento vertical propio.

Cuando la altura restante es insuficiente, los controles finales pueden quedar fuera del espacio disponible sin una vía de desplazamiento para alcanzarlos.

El formulario sin desplazamiento es anterior. La nueva distribución reduce adicionalmente su espacio útil.

**Propuesta mínima**

Dar desplazamiento vertical al formulario de nota o retirar temporalmente las tarjetas de chat mientras se crea o edita una nota.

**Cobertura pendiente**

`NewItemFormsRenderTest.kt:47-48` monta `NotesScreen` de forma aislada. `SpokenOnceTest.kt:148-154` monta `FamilyScreen` sin contenido de notas. Ninguna de esas pruebas demuestra que «Guardar» sea alcanzable en la composición completa con letra grande.

No he reproducido visualmente este caso en un dispositivo. El hallazgo procede de las restricciones de la composición.

---

### R329 — Media — Consultar el menú descarta el producto que se estaba escribiendo en Compra

**Nueva ruta de navegación dentro de Planificar. Puede aplazarse a la tarea de conservación de formularios.**

- `ui/MainSections.kt:47-61`
- `ui/RecetasApp.kt:693,768-777,890-892`
- `ui/ShoppingEditors.kt:71-89`

**Escenario concreto**

1. Entrar en Planificar → Compra.
2. Abrir una lista.
3. Escribir un producto en «Añadir producto», sin enviarlo.
4. Pulsar «Menú» para consultar los platos previstos.
5. Esperar a que termine el `Crossfade`.
6. Volver a «Compra».

La rama anterior deja de estar compuesta. Tanto `selectedListId` como el texto del producto viven en estados `remember` de esa rama. Se pierde la selección y, al volver a abrir la lista, también el texto pendiente.

El descarte al abandonar una pantalla ya era posible con la navegación anterior. La nueva interfaz lo permite entre los dos controles de un mismo apartado, precisamente al consultar el menú mientras se prepara la compra.

**Propuesta mínima**

Conservar la lista seleccionada y el borrador durante el cambio interno de Menú a Compra, vinculándolos a la familia, la cuenta y la lista correspondientes. Una alternativa más pequeña es solicitar confirmación al abandonar un borrador no vacío.

Añadir una prueba que cambie de segmento, espere la finalización de la animación y vuelva a la lista. Debe comprobar también que el borrador no reaparece en otra familia.

## 3. Valor de las pruebas nuevas

| Área | Evaluación |
|---|---|
| R324 | **Adecuada.** `ConcurrentEditSyncTest.kt:747-789` comprueba la autorización al obtener la transacción, el cambio durante la escritura, el rollback y el destino explícito de las inserciones. |
| R325 | **Adecuada.** `RecetasViewModelTest.kt:304-344` distingue abrir con aviso de abrir sin aviso y verifica el número de llamadas al repositorio. |
| Respuestas desordenadas | **Adecuada para los escenarios representados.** Las respuestas suspendidas permiten controlar el orden de llegada y comprobar que una antigua no sobrescribe otra posterior. |
| R326 | **Adecuada para la navegación.** `FamilyChangeScreenTest.kt:332-343` comprueba que desaparece la búsqueda y aparece Familia. No verifica conjuntamente la petición al servidor. |
| Cambio de familia | **Parcial.** Comprueba el cierre de varios contenidos abiertos. Falta la ventana de datos retenidos descrita en R327. |
| Reloj y letra grande | **Mejorada.** `SpokenOnceTest.kt:43,83-125` utiliza gráficos nativos y comprueba el resultado de la medición. La prueba horizontal reproduce un ancho de 231 dp. |
| Accesibilidad | **Parcial.** Las comprobaciones semánticas aportan evidencia sobre etiquetas y duplicaciones. No equivalen a una sesión real con TalkBack. |
| Mutaciones | **Útiles dentro de su alcance.** Detectar los 64 errores preparados acredita sensibilidad frente a esos errores concretos. No cubre automáticamente otros órdenes de ejecución. |

No he encontrado motivos para invalidar globalmente las pruebas nuevas. La carencia relevante para este dictamen es la ausencia de cobertura del desfase entre la familia activa y las distintas listas observadas.

## 4. Validación ejecutada

- Revisión estática del rango `53ca3d3..5a5f8a6` y contraste de la corrección desde `e7d2e40`.
- Comprobación de los 45 archivos Android modificados en el rango mediante el inventario de Git.
- Verificación de que el árbol Android disponible coincide con el commit revisado.
- Lectura de los dictámenes anteriores, evidencia, resultados de pruebas, escaneo y resultados de mutaciones.
- SHA-256 de `evidencia.json` coincidente con el indicado en el encargo.
- `git diff --check` del rango Android sin errores.
- Consulta de las colas de gobernanza con Node 24.24.0.
- Revisión de aislamiento y autorización conforme a los controles aplicables de `owasp-security`.

**Incidencia del entorno:** `validate-review-ledger.mjs --authorship` terminó con código 1 por `EPERM` al intentar crear un directorio temporal para `merge-tree`. No puedo certificar esa validación. El error observado corresponde a la restricción de escritura del entorno.

## 5. Evidencia aportada y validación no ejecutada

La evidencia facilitada registra:

- Android: 594 pruebas, 0 omitidas, 0 fallos y 0 errores.
- Semgrep: 0 hallazgos.
- TruffleHog: 3 coincidencias no verificadas en ejemplos de prueba y documentación, sin bloqueantes.
- Mutaciones: 64 detectadas de 64. La primera pasada detectó 63 y la prueba añadida en `5a5f8a6` detectó la restante.

No he ejecutado Gradle, Maven, compilaciones, mutaciones ni escáneres. Tampoco he ejecutado pruebas en emulador, teléfono físico, Android 15 o posterior, TalkBack ni comprobaciones de `Hyphens.Auto`. No he ejecutado un comprobador integral de cumplimiento OWASP.

Los escenarios nuevos son conclusiones de revisión estática, sin atribuirles una reproducción experimental que no he realizado.

## 6. Condición para aprobar

**Corregir R327 y aportar una prueba que mantenga los datos anteriores mientras se retrasa la primera emisión de la nueva familia.**

R328 y R329 pueden registrarse para una tarea posterior de formularios y navegación. Tampoco condiciono la aprobación a resolver los asuntos anteriores expresamente aplazados en el encargo.

La revisión independiente de Google Antigravity continúa pendiente según el registro consultado.

No he modificado archivos, creado commits ni lanzado subagentes.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
