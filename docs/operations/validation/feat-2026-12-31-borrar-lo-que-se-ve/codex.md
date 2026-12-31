Commit: 5d6c0a34490ce3fc1ef76ee40f96913eb716e985
Evidencia-SHA256: c06e4247369abfd242452e826035e888170af1c3a13dd11058bd4ed04d12e455
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `feat-2026-12-31-borrar-lo-que-se-ve` · Ronda 2 de 3.

**Impide aprobar R392**, de severidad Alta. La confirmación de borrado de una lista de la compra sobrevive a modificaciones de sus productos, incluso cuando Android ya ha recibido esos cambios. El borrado en cascada puede eliminar las modificaciones sin conflicto de versión.

R393, R394 y R395 son aplazables.

## 1. Dictamen sobre la ronda anterior

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R388 — Alta | **Cerrado** | `RecipeScreens.kt:135-168` deshabilita añadir, editar, eliminar, guardar y cancelar según el estado del envío. El formulario nuevo que podía cerrar la respuesta anterior queda protegido. |
| R389 — Alta | **Cerrado en las tres superficies originales** | Receta, nota y despensa invalidan la confirmación cuando cambia el contenido observado. La extensión de esta protección a Compra queda incompleta por R392. |
| R390 — Media | **Cerrado** | `rememberSending` comunica el fallo al desmontarse el diálogo y `forget()` evita repetirlo tras cancelar. |
| R391 — Baja | **Cerrado** | La prueba fuerza la sustitución por una instancia equivalente, comprueba la recomposición del contenido de prueba y distingue cambios exclusivos de versión. |

También considero corregido H308, resuelto H307 y atendida la parte del rótulo de H306.

Mantengo favorable la decisión de repetir al salir un error pendiente de resolución. Es coherente con R386 y evita silenciar fallos recibidos detrás de la búsqueda o fuera de la zona visible.

## 2. Hallazgos

### R392 — Alta · Se pueden borrar productos modificados después de abrir la confirmación de una lista

**Impide aprobar.**

El riesgo de borrado en cascada es anterior al rango. La protección incorporada en esta ronda cubre los campos propios de la lista, pero deja fuera el contenido que también se elimina.

**Ubicaciones**

| Archivo | Líneas | Función |
|---|---:|---|
| `RecetasApp.kt` | 809-813, 845-847, 869-883 | Captura y confirmación de la lista |
| `SharedComposables.kt` | 164-173 | Comparación mediante `OnlyIfUnchanged` y `seen()` |
| `RecetasViewModel.kt` | 849-851, 865-866, 1011-1013 | Flujos independientes de listas y productos |
| `Repositories.kt` | 1114-1158, 1313-1315, 1639-1646 | Descarga, versión de borrado y escritura local |
| `ShoppingListEntity.java` | 152-159 | Los cambios de productos conservan la versión de la lista |
| `SyncService.java` | 761-778, 821-829, 856 | Comprobación de versión y borrado en cascada |
| `DetailsAndDialogsTest.kt` | 300-319 | Cobertura actual |
| `CONTINUAR.md` | 7613 | Comportamiento declarado |

**Escenario concreto**

1. La lista «Compra» contiene arroz y leche.
2. Una persona abre su menú y pulsa «Borrar».
3. Mientras permanece abierto el diálogo, otro miembro añade un producto o modifica la cantidad de uno existente.
4. Una sincronización en curso incorpora ese cambio a Room.
5. La lista conserva su identificador, nombre, fechas planificadas, nota y estado de completada.
6. La confirmación permanece abierta.
7. La primera persona confirma y el servidor puede eliminar la lista con los productos actualizados.

La causa está en la combinación de tres decisiones comprobadas en el código.

La comparación de la interfaz utiliza exclusivamente la entidad padre.

```kotlin
OnlyIfUnchanged(
    list.seen(),
    lists.find { it.id == list.id }?.seen(),
    onChanged = { confirmDelete = null }
)
```

Su representación normalizada elimina precisamente la fecha que cambia al modificar sus productos.

```kotlin
internal fun ShoppingListEntity.seen() =
    copy(createdAt = "", updatedAt = "", syncVersion = 0)
```

Además, el servidor conserva deliberadamente la versión de la lista cuando cambia un producto.

`ShoppingListEntity.java:157-159`:

```java
public void markItemsChanged() {
    updatedAt = Instant.now();
}
```

Por último, `SyncService.java:761-778` comprueba la versión de la lista y, al aceptar el borrado, ejecuta `softDeleteShoppingListItems`.

Por tanto, **el control de concurrencia del servidor tampoco garantiza que este caso termine en conflicto**.

La pregunta avisa expresamente de que se borrarán todos los productos. La protección debe contemplar también esos productos.

**Diferencia respecto a H26 y a la ventana entre dibujo y toque**

Este escenario puede mantenerse indefinidamente después de que Android haya recibido y procesado el cambio. No requiere falta de conexión ni una escritura concurrente durante el toque.

La interfaz puede recomponerse todas las veces necesarias y seguir considerando equivalente la lista.

Por eso no considero que la aceptación de H26 cubra este caso.

**Propuesta mínima**

Incorporar a la confirmación una instantánea del contenido de la lista obtenida mediante el flujo existente `viewModel.itemsFor(list.id)`.

Comparar los productos por identificador y contenido relevante, incluyendo nombre, cantidad, unidad, nota, marcado y posición, excluyendo metadatos de sincronización.

Conviene distinguir una lista de productos todavía sin cargar de una lista ya cargada y vacía. La confirmación debe quedar vinculada a una lectura válida.

No recomiendo utilizar únicamente `updatedAt`, porque introduciría cancelaciones ante cambios exclusivamente técnicos y dejaría la protección dependiendo de cómo se actualice la entidad padre.

La corrección se puede realizar en Android sin modificar el contrato ni el servidor.

**Pruebas necesarias**

- Añadir un producto manteniendo idéntica la entidad padre.
- Modificar la cantidad o el nombre de un producto existente.
- Retirar un producto.
- Recibir los mismos productos con fechas y versiones distintas.
- Comprobar que una actualización de otra lista no cierra la pregunta.
- Verificar que la confirmación invalidada no ejecuta `deleteShoppingList` y que una nueva confirmación sí permite borrar.

La prueba actual modifica la versión de la lista y después su nombre. Ambos casos son útiles, pero ninguno modifica sus productos.

---

### R393 — Media · Un fallo tardío del guardado local de notas o despensa puede quedarse sin destinatario

**Aplazable. Regresión parcial introducida en el rango.**

**Ubicaciones**

- `NotesScreens.kt:108-125,282-306`.
- `StockScreens.kt:115-131,306-322,372-387`.
- `RecetasViewModel.kt:1183-1206`.
- `Repositories.kt:780-802,1811-1828`.
- `RecetasViewModelTest.kt:822-839`.

**Escenario concreto**

1. Se edita una nota o un producto.
2. Se pulsa «Guardar» mientras otra operación mantiene ocupada la transacción local.
3. Antes de recibir el resultado, se cancela el formulario o se confirma su salida.
4. La operación pendiente termina con un rechazo, por ejemplo porque el registro desapareció entretanto.
5. `onProblem(problem)` actualiza el estado de un formulario que ya se ha desmontado.

El guardado anterior comunicaba el rechazo mediante `_userMessage.emit(problem)`. El nuevo comportamiento lo entrega exclusivamente al callback local.

El indicador `saving` de `RecetasViewModel.kt:1188-1199` impide duplicar solicitudes, pero los formularios no reciben ese estado para proteger su salida.

También continúa siendo posible modificar los campos durante una escritura local pendiente. Un éxito posterior puede cerrar el formulario con cambios posteriores al envío. Esta última posibilidad ya existía antes del rango.

**Propuesta mínima**

Llevar un estado de guardado local al formulario, bloquear temporalmente la edición y la cancelación, y comunicarlo a `LeaveFormOnBack` mediante `busy`.

Si se permite abandonar una escritura pendiente, conservar la comunicación alternativa del fallo mediante el mecanismo ya utilizado en `Sending.leave`.

Añadir una prueba con respuesta diferida y desmontaje del formulario.

La prueba actual comprueba que un rechazo llama a `onProblem` y evita `onSaved`. No comprueba que el formulario destinatario siga montado cuando termina la operación.

Lo considero aplazable por tratarse de escrituras locales y requerir una coincidencia temporal considerablemente menos habitual que los envíos al servidor.

---

### R394 — Baja · El modo cocina puede recuperar el título antiguo de una receta recién actualizada

**Aplazable. Incoherencia introducida por la actualización parcial de la ficha.**

**Ubicaciones**

- `RecipeBookScreen.kt:92,106,139-142,165-180`.
- `RecipeDetailScreen.kt:220,228`.
- `CookingScreen.kt:210`.

**Escenario concreto**

1. Se abre una receta llamada «Lentejas».
2. Otra persona la renombra como «Potaje».
3. La ficha abierta recibe la actualización y muestra «Potaje».
4. Se pulsa «Cocinar».
5. El modo cocina vuelve a mostrar «Lentejas».
6. Al salir del modo cocina, la ficha recupera «Potaje».

La ficha utiliza la entidad actual:

```kotlin
val current = allRecipes.find { it.id == currentRecipe.id } ?: currentRecipe
```

El modo cocina continúa recibiendo la selección original:

```kotlin
recipe = selectedRecipe!!
```

Antes del rango ambas superficies conservaban el título antiguo. La inconsistencia entre ellas aparece ahora que la ficha sí se actualiza.

**Propuesta mínima**

Resolver también la receta vigente por identificador al entrar en `CookingScreen`, manteniendo el mismo `Preparation`.

Añadir una prueba que renombre la receta abierta, entre en cocina y vuelva, comprobando el título en las tres fases.

No propongo reiniciar `Preparation` ni modificar el comportamiento acordado para R371.

El problema de las raciones declarado en `HANDOFF.md` es anterior al rango y queda separado de este hallazgo.

---

### R395 — Baja · La prueba de actualización de la ficha comprueba la ausencia del título de otra receta

**Aplazable. Introducido en las pruebas de esta ronda.**

**Ubicación:** `DetailsAndDialogsTest.kt:83-84,323-355`.

Las entidades de prueba son:

```kotlin
private val lentils = recipe("r1", "Lentejas")
private val stew = recipe("r2", "Lentejas de la abuela")
```

La prueba abre `r1`, modifica su título a «Potaje» y comprueba:

```kotlin
compose.onNodeWithText("Lentejas de la abuela").assertDoesNotExist()
```

Ese texto corresponde a `r2`, que no es la receta abierta en este recorrido.

Además, la prueba cambia a la pestaña de recetas y actualiza el flujo inmediatamente, sin comprobar primero que se haya presentado la ficha original.

La comprobación posterior del campo de edición con «Potaje» sí tiene valor. Las mutaciones registradas también demuestran sensibilidad frente a utilizar la receta antigua. La reserva afecta a la afirmación específica de que el título visible se actualiza mientras la ficha permanece abierta.

**Propuesta mínima**

1. Esperar a que se muestre la ficha de «Lentejas».
2. Actualizar el flujo a «Potaje».
3. Comprobar la desaparición de «Lentejas».
4. Comprobar la presencia de «Potaje» antes de editar.
5. Mantener la comprobación del campo de edición.
6. Cancelar y comprobar de nuevo el título actualizado.

## 3. Revisión específica de R389

### Confirmaciones de borrado

| Superficie | Resultado |
|---|---|
| Receta | Favorable para los cambios recibidos de sus campos, ingredientes y pasos. |
| Nota | Favorable para modificaciones del título, cuerpo, fijación y demás campos conservados por `seen()`. |
| Despensa | Favorable para modificaciones del producto, incluso manteniendo el identificador. |
| Deslizamiento de nota y producto | Favorable. Se conserva la referencia al estado antes de limpiar la confirmación. |
| Lista de la compra | Favorable para la entidad padre. Insuficiente para sus productos por R392. |
| Mensaje | Favorable para cambios del cuerpo, eliminación y desaparición del mensaje. |
| Valoración | Favorable para sustitución de identificador, cambio de versión y cambio de contenido. |
| Foto | Favorable para la asociación de la confirmación a la fotografía mediante la clave `photo.id`. |

### Confirmaciones que se cierran sin motivo

No he encontrado otro cierre injustificado demostrado en los recorridos inspeccionados.

- `SharedComposables.kt:171-176` excluye fechas y versiones de las entidades locales consideradas.
- En recetas también excluye la autoría que puede completar el servidor.
- Los ingredientes y pasos excluyen sus identificadores, conservando el contenido y la posición.
- `RecipeDetailScreen.kt:196` no incorpora las fotografías ni las valoraciones a las claves de la confirmación de la receta. Su llegada, por sí sola, no invalida esa pregunta.

La descarga tardía de fotografías está respaldada por la inspección de las claves. No encontré una prueba específica que sustituya el flujo de fotografías mientras permanece abierto el diálogo.

La valoración sigue una política más estricta, coherente con R384 y R391. Un cambio exclusivo de `syncVersion` sí retira la pregunta. La prueba nueva comprueba expresamente ese comportamiento.

### Registro desaparecido

Acepto el comportamiento descrito para las entidades locales desaparecidas.

He comprobado que los repositorios vuelven a buscar la entidad vigente y abandonan la operación cuando ya no existe o está eliminada.

- Receta — `Repositories.kt:723-730`.
- Despensa — `Repositories.kt:810-817`.
- Nota — `Repositories.kt:1839-1846`.
- Lista — `Repositories.kt:1639-1646`.

La prueba `DetailsAndDialogsTest.kt:360-369` cubre el recorrido de despensa con un registro desaparecido.

### Ventana entre la última composición y la transacción

**No la considero un impedimento adicional para aprobar esta ronda.**

La ventana existe y la confirmación de interfaz no garantiza atomicidad. Una modificación incorporada después de la última comparación puede quedar incluida en el borrado.

He comprobado que `ConcurrentEditSyncTest.kt:124-151` contempla deliberadamente utilizar la versión vigente al borrar desde una copia antigua. También he leído la aceptación de H26 en `.agents/review-ledger.yaml:373`.

Exigir ahora una comparación transaccional del contenido supondría modificar la política existente de concurrencia de los repositorios. Es razonable estudiarlo en una tarea H independiente si se desea endurecer esa garantía.

Esta conclusión no amplía la aceptación de H26 a cualquier pérdida concurrente. R392 sigue siendo exigible porque la aplicación dispone de información suficiente para detectar el cambio mucho antes de confirmar.

## 4. Fichas abiertas, edición y navegación

La separación entre entidad visible y entidad capturada para editar está bien planteada.

| Pantalla | Comprobación |
|---|---|
| Receta | `RecipeBookScreen.kt:165-180` utiliza la versión vigente para mostrar, editar y solicitar el borrado. |
| Nota | `NotesScreens.kt:98,118-130` conserva la entidad con la que empezó la edición y vuelve a resolver la ficha al cancelar. |
| Despensa | `StockScreens.kt:107,125-137` aplica el mismo criterio. |
| Modo cocina | Reserva R394 por el título anterior. |

No he encontrado una regresión que sustituya automáticamente el borrador de edición cuando llegue una actualización de la lista mientras se escribe.

Los repositorios conservan su tratamiento previo de los campos que no se modificaron durante la edición. Esto es importante para evitar sobrescribir cambios ajenos al guardar.

Tampoco considero que la actualización de la ficha justifique reiniciar las raciones elegidas, los ingredientes marcados o el borrador de valoración ante cualquier emisión nueva de Room.

## 5. Resto del rango completo

| Área | Dictamen |
|---|---|
| Búsqueda global | Favorable para apertura mediante identificador, filtros, foco inicial y conservación de la pantalla cubierta. |
| Navegación con formularios | Favorable para `LocalUnfinished`, confirmación de descarte y bloqueo durante el guardado de recetas. Reserva R393 para guardados locales. |
| Compra y Menú | Favorable para la conservación de lo escrito mediante `SaveableStateProvider` y la clave de la lista. |
| Pérdida de permisos en Compra | Favorable para el cierre de las operaciones protegidas mediante `canEdit`. |
| Edición de mensajes | Favorable para conservar lo escrito durante el envío y distinguir respuestas tardías de ediciones diferentes. |
| Perfil y chat tardío | Favorable para las comprobaciones de pantalla activa y formulario ocupado. |
| Invitación | Favorable para el mensaje condicionado a la existencia de cuenta y la recarga de miembros. |
| Nombre de perfil | Favorable para la deshabilitación del lápiz durante la edición y la comunicación de fallos pendientes. |
| Valoraciones | Favorable para el estado compartido con `Preparation`, la espera, la recuperación del error y el cierre en éxito. |
| Memoria de pruebas | El aumento a 1 GB queda limitado a las pruebas unitarias. |
| Aislamiento familiar | No he identificado una nueva operación que permita modificar datos de otra familia en las rutas revisadas. |

El rango no modifica el servidor, los contratos compartidos, las migraciones ni el código de persistencia. He consultado esas dependencias únicamente para comprobar el efecto de las llamadas modificadas.

## 6. Valoración de las pruebas nuevas

### Cobertura de esta ronda

| Prueba | Valoración |
|---|---|
| `DetailsAndDialogsTest.kt:205-229,245-253` | Comprueba conservación ante cambios técnicos, retirada ante cambios de contenido y nueva confirmación con la entidad actualizada. |
| `DetailsAndDialogsTest.kt:232-242,256-266` | Comprueba la posición horizontal de las tarjetas después de retirar la pregunta. Adecuada. |
| `DetailsAndDialogsTest.kt:269-297` | Distingue cambios de identificadores, versiones, autoría, cantidades, instrucciones y título. Adecuada para los casos representados. |
| `DetailsAndDialogsTest.kt:300-319` | Adecuada para renombrado y versión de la lista. Falta R392. |
| `DetailsAndDialogsTest.kt:323-356` | Comprueba los campos de edición actuales. Reserva R395. |
| `DetailsAndDialogsTest.kt:924-963` | Comprueba el desmontaje por cambio de familia y la cancelación posterior a un fallo para ambos diálogos. Adecuada para R390. |
| `DetailsAndDialogsTest.kt:1035-1054` | Comprueba el fallo al borrar con el formulario abierto, la conservación de lo escrito y el rótulo del envío siguiente. |
| `DetailsAndDialogsTest.kt:1070-1088` | Corrige la debilidad de R391. Incluye una copia equivalente y un cambio exclusivo de versión. |
| `DetailsAndDialogsTest.kt:1092-1109` | Reproduce la desaparición de la valoración antes de la respuesta pendiente y comprueba tanto fallo como éxito. Adecuada para R388. |
| `ChatSheetScreenTest.kt:277-287` | Distingue la llegada de otro mensaje de la modificación del mensaje confirmado. |

En las pruebas de R389 convendría reforzar también las verificaciones negativas. El auxiliar `asksAgainIfChanged` recibe comprobaciones de borrado sobre una entidad concreta. Verificar adicionalmente cero llamadas con `any()` antes de volver a preguntar detectaría un borrado accidental de la copia antigua.

### Mutaciones

He contrastado estáticamente las definiciones de `mutaciones/errores.mjs`, los archivos del commit y `mutaciones/resultados.txt`.

| Comprobación | Resultado |
|---|---:|
| Casos definidos | 155 |
| Nombres distintos | 155 |
| Modificaciones de código distintas | 155 |
| Patrones aplicables al código revisado | 155 |
| Casos registrados como detectados | 155 |
| Casos con al menos una prueba fallida identificable en la clase correspondiente | 155 |
| Discrepancias encontradas en esas comprobaciones | 0 |

El caso duplicado señalado en la ronda anterior queda corregido.

He comprobado también que `8ec528b..5d6c0a3` modifica exclusivamente `DetailsAndDialogsTest.kt`, con seis inserciones y una eliminación. El cambio añade la comprobación del envío posterior al fallo de borrado.

El resultado de H306 figura registrado como detectado por `siFallaElBorradoDeMiValoracionSeDiceYNoSePierdeLoEscrito`.

**El recuento 155/155 es coherente con los artefactos entregados.** No he repetido las ejecuciones de las mutaciones. El resultado demuestra sensibilidad frente a los defectos seleccionados y deja fuera combinaciones como R392.

## 7. Validación ejecutada

He realizado directamente y en solo lectura las siguientes comprobaciones.

- Lectura del relevo, registro, instrucciones de gobernanza, contexto operativo y tabla de modelos.
- Consulta de las tres colas de revisión con Node `v24.24.0`.
- Comprobación del commit revisado y del rango solicitado.
- Comparación de `diff-tarea.patch` con Git para los **28 archivos** del ámbito declarado. Coinciden.
- Comparación de `diff-correccion.patch` con Git desde `726d925089c65c4edf34f63b83e89f12b68d1572` para sus **12 archivos**. Coinciden.
- Comprobación de que el código Android de `HEAD` coincide con el commit revisado.
- `git diff --check` sobre Android y los documentos de producto del ámbito, con salida 0.
- Cálculo SHA-256 de la evidencia entregada y de su copia registrada. Ambas coinciden con la huella solicitada.
- Comprobación de `base_commit`, `validated_commit`, ámbito y perfil ejecutado.
- Recuento independiente de las 54 clases consignadas en `tests.txt`.
- Contraste estático de las 155 mutaciones y sus resultados.
- Inspección de los recorridos de confirmación, sincronización, navegación, edición y respuestas pendientes.
- Revisión acotada de aislamiento familiar, tratamiento de datos y mensajes de error con `owasp-security`.

### Evidencia aportada por el implementador

| Evidencia | Resultado consignado |
|---|---|
| Piloto Android | Salida 0 |
| Pruebas | 773 |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas en ejemplos conocidos |
| Escaneo conjunto | Sin hallazgos bloqueantes |
| Mutaciones | 155/155 detectadas |

El recuento de las clases coincide con el total publicado.

### Limitación del validador de autoría

Intenté ejecutar `validate-review-ledger.mjs --authorship`. El entorno impidió crear el directorio temporal que necesita la comprobación del árbol de fusión.

El diagnóstico fue `EPERM: operation not permitted, mkdtemp`.

No considero superada esa comprobación en esta sesión. Las consultas de colas sí terminaron.

## 8. Validación no ejecutada

Por la restricción expresa de solo lectura y el alcance del encargo, no he ejecutado:

- Gradle ni Maven.
- Compilación debug o release.
- Pruebas Android, Robolectric o instrumentadas.
- Mutaciones.
- Semgrep ni TruffleHog.
- Emulador, teléfono físico, TalkBack ni Android 15 o posterior.
- Reproducción dinámica de los hallazgos con dos dispositivos y sincronización real.

Los hallazgos de esta revisión proceden del seguimiento estático de estados, flujos, callbacks y operaciones de persistencia.

No he realizado una auditoría OWASP completa ni dispongo de `owasp-compliance-checker` entre las herramientas de esta sesión. No emito un PASS de cumplimiento.

No he modificado archivos, creado commits ni lanzado subagentes.

## 9. Cierre de la ronda

**Para obtener mi aprobación en la ronda 3 es necesario resolver R392** y aportar evidencia vigente que demuestre la invalidación de la confirmación cuando cambian los productos de la lista.

Pueden pasar a una tarea posterior:

- **R393 — Media.** Comunicación del fallo tardío del guardado local tras abandonar el formulario.
- **R394 — Baja.** Coherencia del título entre detalle y modo cocina.
- **R395 — Baja.** Precisión de la comprobación del título visible en la prueba de actualización.
- La protección transaccional adicional entre la última composición y la escritura.
- Los residuos anteriores al rango declarados en `HANDOFF.md`.

**Revisiones pendientes según el registro leído:** Google Antigravity, ronda 2, ámbito de diseño y riesgo. La presente revisión de Codex queda pendiente de incorporación al registro por el agente coordinador.

La corrección de R388 a R391 es sustancial y suficiente en sus superficies originales. El impedimento restante es concreto y está localizado en la confirmación del borrado en cascada de Compra.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
