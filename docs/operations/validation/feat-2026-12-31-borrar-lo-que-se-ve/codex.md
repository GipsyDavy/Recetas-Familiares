Commit: 2a19f8d69fd1e85875a80d8cf38728f3136523a2
Evidencia-SHA256: 436e66a9fdca3fd8addd862d2441adc403fa37156930f13604713e500b06880e
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Ronda 3 de 3. Ningún hallazgo impide aprobar el rango completo.** R392, R393, R394 y R395 quedan cerrados. Identifico cuatro reservas aplazables, una de severidad Media y tres de severidad Baja.

## 1. Dictamen sobre la ronda anterior

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R392 — Alta | **Cerrado** | La confirmación espera la primera lectura de productos y compara su contenido ordenado con las emisiones posteriores. |
| R393 — Media | **Cerrado** | Los formularios permanecen abiertos durante el guardado. El rechazo por otro guardado simultáneo también recibe respuesta. |
| R394 — Baja | **Cerrado** | La ficha y el modo cocina reciben la receta vigente y conservan el mismo `Preparation`. |
| R395 — Baja | **Cerrado** | La prueba comprueba el título original, su desaparición y el título actualizado en ficha y edición. |
| H309 | **Corregido con reserva** | Se comunica la retirada de la confirmación. Queda una imprecisión al desaparecer una receta, recogida en R398. |
| H310 | **Cerrado** | Corresponde a R395. |
| H311 | **Parcialmente corregido** | El título queda resuelto. Acepto aplazar el tratamiento de fotografías con la reserva R396. |

## 2. Hallazgos

### R396 — Media · Una fotografía añadida durante la confirmación puede borrarse con la receta

**Localización**

- `RecipeDetailScreen.kt:187-203,326-335`
- `Repositories.kt:723-730,1023,1904-1909`
- `RecipeEntity.java:234-240`
- `SyncService.java:390-407,555-562`

**Escenario**

1. Una persona abre la confirmación para eliminar una receta.
2. Otra persona añade una fotografía.
3. Android recibe la fotografía mientras mantiene abierta la confirmación.
4. La comparación conserva la igualdad porque incluye la receta, sus ingredientes y sus pasos, pero excluye las fotografías.
5. La primera persona confirma y el servidor elimina también la fotografía nueva.

He comprobado que `RecipeEntity.markContentChanged()` modifica `updatedAt` sin incrementar `syncVersion`. La versión de la receta, por tanto, no garantiza un conflicto que impida este borrado.

**Origen.** El borrado en cascada y la política de versiones son anteriores a la tarea. La nueva confirmación deja expresamente fuera las fotografías.

**Dictamen.** Acepto aplazarlo. La descarga inicial mediante `loadPhotos()` justifica evitar que la mera llegada de fotografías cierre una confirmación válida. Incluir indiscriminadamente todas las emisiones produciría cierres injustificados.

El riesgo residual es real y merece conservarse documentado. La prueba añadida acredita el comportamiento elegido, pero también fija su limitación.

**Propuesta mínima.** En una tarea posterior, distinguir la carga inicial de fotografías de los cambios posteriores. Una vez establecida la referencia inicial, invalidar la confirmación ante altas, sustituciones o eliminaciones relevantes. Mantener el comportamiento seguro cuando la descarga inicial falle o no haya conexión.

### R397 — Baja · La confirmación de una fotografía individual sobrevive a una sustitución de imagen con el mismo identificador

**Localización**

- `RecipeScreens.kt:56-76`
- `RecipeDetailScreen.kt:286-290`
- `Repositories.kt:1920-1924`
- `RecipePhotoController.java:77-85`
- `RecipePhotoService.java:80-100`

**Escenario**

Se pregunta por una fotografía y, antes de confirmar, llega otra versión del mismo registro con una URL de imagen diferente.

La clave de `LazyRow` conserva el componente por `photo.id`. El estado `confirming` utiliza `remember` sin claves adicionales. La confirmación permanece abierta y el borrado se dirige al mismo identificador, cuya imagen ya puede ser distinta.

El servidor admite esa actualización mediante `PUT`. No he encontrado una llamada equivalente en los clientes actuales de Android, escritorio o iOS.

**Origen.** La capacidad de modificar los metadatos de la fotografía y el borrado por identificador son anteriores. El estado de confirmación que sobrevive a esa sustitución se introduce en esta tarea.

**Dictamen.** Aplazable. No encuentro un recorrido ordinario en los clientes actuales que produzca la sustitución descrita. No lo clasifico como Alta.

**Propuesta mínima.** Vincular la confirmación individual al identificador y a la identidad visual de la fotografía, incluyendo `url` y `thumbnailUrl`. Añadir una prueba que mantenga el identificador, cambie la imagen y compruebe que no se llama a `deletePhoto`.

Esto es independiente de R396. Una fotografía individual ya se encuentra en pantalla cuando se solicita eliminarla.

### R398 — Baja · Una receta desaparecida puede generar el aviso de modificación

**Localización**

- `RecipeBookScreen.kt:106,167-180`
- `RecipeDetailScreen.kt:187-188,326-330`
- `Repositories.kt:982-992,1107-1111`

**Escenario**

1. Se abre la confirmación para eliminar una receta con ingredientes o pasos.
2. Otro dispositivo elimina la receta.
3. La sincronización retira la receta de la colección activa y marca como eliminado su contenido.
4. `current(opened)` conserva la receta inicial mediante `?: opened`.
5. La comparación recibe esa receta junto con las nuevas colecciones vacías.

El resultado puede ser la retirada de la confirmación y el aviso «Ha cambiado mientras tanto. Revísalo antes de borrar.», aunque la receta haya desaparecido.

Hay otra variante menor. Una primera emisión tardía de ingredientes o pasos puede invalidar la comparación iniciada con `emptyList()` sin que nadie haya editado la receta.

**Origen.** La conservación de la ficha abierta y la carga asíncrona tienen antecedentes. La comparación del contenido y el aviso automático introducen el comportamiento observado.

**Impacto.** Una interrupción y un aviso impreciso. No provoca un borrado indebido.

**Propuesta mínima.** Conservar por separado la existencia actual de la receta y la copia utilizada para mostrar la ficha. Aplicar la excepción de `OnlyIfUnchanged` cuando haya desaparecido. Distinguir también la primera lectura de ingredientes y pasos de una colección realmente vacía.

Añadir pruebas de desaparición con contenido y de primera emisión tardía.

### R399 — Baja · La justificación para excluir el identificador del producto de Compra no coincide con la sincronización actual

**Localización**

- `SharedComposables.kt:178`
- `DetailsAndDialogsTest.kt:357-375`
- `Repositories.kt:1289-1294,1483-1488,1661-1663`
- `SyncService.java:838-847`
- `ShoppingListItemEntity.java:75-85`

**Escenario**

La prueba simula que el producto `i1` pasa a ser `s1` al recibir la confirmación del servidor.

En el recorrido actual que he inspeccionado, Android genera un UUID y lo envía en `SyncShoppingListItemPushItemDto`. El servidor construye el producto con `item.id()` y `prePersist()` únicamente genera otro UUID si el identificador es nulo.

Por tanto, no he encontrado respaldo para afirmar que la confirmación ordinaria de un producto creado sin conexión sustituya su identificador.

**Origen.** La exclusión del identificador y su prueba se incorporan en esta ronda. El protocolo inspeccionado es anterior.

**Dictamen.** Aplazable. Dos productos con contenido y posición idénticos siguen representando lo mismo ante la persona que confirma. No considero que esta diferencia reabra R392.

**Propuesta mínima.** Corregir la explicación documental y separar en las pruebas la confirmación real, conservando el UUID, de la decisión funcional de considerar equivalentes dos filas visualmente idénticas. Si se exige identidad estricta, conservar `id` en `seen()` para Compra.

## 3. Revisión específica de R392

**Resultado favorable.**

He seguido el recorrido desde la apertura de la pregunta hasta la escritura local.

| Comprobación | Resultado |
|---|---|
| Primera lectura pendiente | No presenta la confirmación. |
| Lista realmente vacía | Permite preguntar tras recibir la colección vacía. |
| Producto añadido o eliminado | Invalida la confirmación. |
| Nombre, cantidad, unidad, nota o marcado modificados | La comparación incluye esos campos. |
| Posición u orden modificados | La comparación conserva ambos. |
| Fechas o versión modificadas | Se excluyen correctamente. |
| Productos de otra lista | La consulta utiliza el identificador solicitado. |
| Pérdida de permisos | Se descarta el estado de confirmación. |
| Cambio de familia | Se descarta el estado asociado a la familia anterior. |

Referencias principales:

- `RecetasApp.kt:807-813,869-892`
- `SharedComposables.kt:165-181`
- `RecetasViewModel.kt:865-866`
- `Repositories.kt:414-418,1591-1595,1639-1647`
- `Daos.kt:223-230`

La consulta de Room une los productos con su lista y filtra por la familia activa. También ordena por posición e identificador.

La confirmación conserva una instantánea del contenido recibido. Al cambiar los productos, el diálogo deja de componerse y se comunica el motivo.

### Límite de concurrencia

Permanece la ventana entre la última composición y la transacción local. El repositorio vuelve a leer la entidad vigente al borrar y no compara allí la instantánea confirmada.

Es una limitación anterior y declarada. No la considero un impedimento adicional en esta ronda. R392 queda resuelto para los cambios recibidos y representados por la interfaz antes de confirmar.

## 4. Revisión específica de R393

**Resultado favorable. No he encontrado un bloqueo sin respuesta en los recorridos ordinarios inspeccionados.**

| Situación | Comportamiento |
|---|---|
| Guardado en curso | `Sending.inProgress` bloquea la edición y la salida ordinaria. |
| Segundo toque | `Sending.send()` evita duplicar la petición. |
| Otro guardado activo | `save()` responde inmediatamente mediante `onProblem(NOT_SAVED)`. |
| Error devuelto por el repositorio | Se presenta el motivo y se recupera la interacción. |
| Excepción ordinaria de escritura | Se convierte en `NOT_SAVED`. |
| Guardado correcto | El componente propietario cierra el formulario. |
| Cambio de familia durante la edición | Se conserva el formulario y el repositorio comprueba la pertenencia correspondiente. |

Referencias:

- `NotesScreens.kt:108-125,283-308`
- `StockScreens.kt:115-132,316-391`
- `SharedComposables.kt:184-209,273-310`
- `RecetasViewModel.kt:1183-1209,1223-1233`

El callback de éxito de `Sending` no se utiliza en estos dos formularios. Es coherente con la implementación actual porque el éxito desmonta el formulario mediante `onSaved`.

La cancelación de la corrutina conserva su tratamiento específico. No he encontrado un temporizador o una cancelación ordinaria del repositorio que deje el formulario montado permanentemente en estado de guardado.

El botón «Más opciones» de despensa sigue operativo durante el guardado (`StockScreens.kt:364`). Permite desplegar u ocultar campos deshabilitados, sin modificar los datos enviados. No lo considero un defecto relevante.

La pérdida del borrador por recreación de la actividad sigue siendo una limitación anterior y declarada.

## 5. Resto del rango completo

| Superficie | Dictamen |
|---|---|
| Recetas, notas y despensa | Favorable para invalidación por cambios de contenido, con R398. |
| Fotografías | Favorable con las reservas R396 y R397. |
| Valoraciones | Favorable para sustitución, cambio de versión, desaparición, errores y bloqueo durante el borrado. |
| Mensajes familiares y privados | Favorable para modificación del cuerpo, desaparición y conservación de lo escrito durante el guardado. |
| Búsqueda global | Favorable para apertura por identificador, recursos ocultos por filtros y conservación del contenido cubierto. |
| Navegación con formularios | Favorable para descarte, bloqueo y separación entre ventanas. |
| Compra | Favorable para R329, R349 y R392, con la precisión R399. |
| Perfil e invitaciones | Favorable para espera, comunicación de errores y mensaje que evita revelar la existencia de cuentas. |
| Modo cocina | Favorable. El cambio funcional de esta ronda utiliza el título vigente. |
| Configuración de pruebas | El aumento de memoria se limita al proceso de pruebas. |

No he identificado una regresión nueva de aislamiento familiar en las rutas modificadas.

El rango contiene 26 archivos de Android modificados. Los demás cambios corresponden a documentación, registro y evidencia. No contiene migraciones, cambios de servidor ni modificaciones del contrato compartido.

## 6. Valoración de las pruebas

### Pruebas nuevas y corregidas

| Prueba | Valoración |
|---|---|
| `DetailsAndDialogsTest.kt:205-220` | Comprueba que la pregunta existe antes de modificar los datos y verifica la reapertura posterior. |
| `DetailsAndDialogsTest.kt:223-269` | Comprueba cambios de despensa y notas, incluidas las tarjetas deslizadas. |
| `DetailsAndDialogsTest.kt:272-306` | Comprueba ingredientes, pasos, título, metadatos y recepción de fotografías. Quedan fuera R396 y R398. |
| `DetailsAndDialogsTest.kt:309-331` | Comprueba el renombrado y la reapertura de la lista. |
| `DetailsAndDialogsTest.kt:335-381` | Demuestra la corrección principal de R392 y distingue la espera inicial de una lista vacía. |
| `DetailsAndDialogsTest.kt:385-403` | Comprueba el aviso al cambiar la valoración y su ausencia al desaparecer. |
| `DetailsAndDialogsTest.kt:407-423` | Demuestra R394 mediante ficha, cocina y regreso. |
| `DetailsAndDialogsTest.kt:427-462` | Demuestra R395 utilizando los títulos correctos. |
| `BackAndRotationTest.kt:251-285` | Comprueba campos, botones, Atrás, fallo tardío y recuperación de la interacción en ambos formularios. |
| `RecetasViewModelTest.kt:822-864` | Comprueba los cuatro recorridos de guardado y la respuesta al segundo intento concurrente. |
| `ChatSheetScreenTest.kt:275-289` | Comprueba que otro mensaje no invalida la pregunta y que una edición sí lo hace, conservando el aviso. |

La prueba de productos separa correctamente el cambio de orden de los cambios de contenido. El cambio de marcado podría aislarse mejor, porque en esa transición también cambia la cantidad de otro producto. Nombre, unidad y nota tampoco tienen una transición individual dedicada. La implementación conserva esos campos y no considero imprescindible ampliar esa matriz para aprobar.

La prueba de renombrado de lista, `DetailsAndDialogsTest.kt:309-331`, todavía verifica únicamente el argumento final `party`. Conviene añadir `verify(exactly = 0) { viewModel.deleteShoppingList(any()) }` antes de volver a preguntar. La prueba específica de productos ya contiene esa comprobación.

### Mutaciones

He contrastado las definiciones de `errores.mjs` con el código revisado y con `resultados.txt`, sin ejecutar el programa de mutaciones.

| Comprobación independiente | Resultado |
|---|---:|
| Mutaciones definidas | 197 |
| Transformaciones distintas | 197 |
| Transformaciones inaplicables detectadas | 0 |
| Resultados con nombres distintos | 197 |
| Definiciones sin resultado | 0 |
| Resultados sin definición | 0 |
| Resultados sin marcador `FAILED` | 0 |

Las 41 mutaciones identificadas específicamente con esta ronda se distribuyen así:

| Grupo | Cantidad |
|---|---:|
| R392 | 9 |
| R393 | 21 |
| R394 | 1 |
| H309 | 9 |
| H311 | 1 |

**El recuento 197/197 es coherente con los artefactos entregados.**

No puedo certificar una ejecución conjunta de las 197 mutaciones sobre el commit final. Los resultados proceden de las tandas declaradas y no conservan los ocho intentos inicialmente supervivientes. Sí he comprobado que las 197 transformaciones siguen siendo aplicables al código final.

## 7. Validación ejecutada

He realizado directamente, en solo lectura:

- Verificación de la existencia del commit solicitado y de su base.
- Comparación de `diff-tarea.patch` y `diff-correccion.patch` con los respectivos rangos reales de Git. Ambos coinciden en las rutas entregadas y contienen todos los cambios de Android correspondientes.
- Verificación de que los cambios posteriores hasta `HEAD` no modifican Android.
- `git diff --check` sobre Android, con salida 0.
- Comprobación SHA-256 de `evidencia.json` y del archivo oficial versionado. Ambas huellas coinciden con la solicitada.
- Comprobación del commit, base, ámbito y ejecución de Android registrados en la evidencia.
- Recuento independiente de los resultados de `tests.txt`.
- Contraste estático de las 197 mutaciones.
- Consulta de las tres colas de revisión.
- Revisión dirigida con `owasp-security` de pertenencia familiar, integridad de las operaciones y tratamiento de errores.

### Evidencia aportada por el implementador

| Validación | Resultado aportado y contrastado |
|---|---|
| Android, 54 clases de pruebas | 777 pruebas |
| Omitidas | 0 |
| Fallos | 0 |
| Errores | 0 |
| Piloto oficial de Android | Salida 0 |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 URI de ejemplo sin verificar, 0 verificadas |
| Escaneo conjunto | Sin bloqueantes |

### Limitación del validador de autoría

He intentado ejecutar `validate-review-ledger.mjs --authorship`. El proceso terminó con `EPERM` al intentar crear el directorio temporal `recetas-merge-tree-XXXXXX`.

La restricción de solo lectura impide completar esa validación. **No declaro superada la comprobación de autoría.** El error observado tampoco constituye por sí mismo un incumplimiento del registro.

## 8. Validación no ejecutada

- Gradle, Maven, compilación y ejecución independiente de las 777 pruebas.
- Ejecución o repetición de mutaciones.
- Semgrep y TruffleHog independientes.
- Emulador, teléfono físico, TalkBack y Android 15 o posterior.
- Compilación de publicación.
- Pruebas de concurrencia contra un servidor real.
- `--gate` de integración.
- `owasp-compliance-checker`, no disponible en este entorno. No emito una certificación de cumplimiento OWASP.

No he modificado archivos, realizado commits, iniciado subagentes ni efectuado operaciones contra producción.

## 9. Cierre de la ronda

**Impide aprobar:** ningún hallazgo identificado.

**Puede pasar a una tarea posterior:**

- **R396 — Media.** Distinguir la descarga inicial de fotografías de modificaciones posteriores durante el borrado de la receta.
- **R397 — Baja.** Invalidar la confirmación individual al sustituirse la imagen bajo el mismo identificador.
- **R398 — Baja.** Evitar avisos de modificación por desaparición de la receta o primera carga tardía de su contenido.
- **R399 — Baja.** Ajustar la justificación y las pruebas sobre la identidad de productos sincronizados.

R392, que impedía aprobar la ronda anterior, queda cerrado. No encuentro fundamento técnico para exigir otra tarea sucesora por los residuos descritos.

**Revisión independiente de Codex favorable con reservas. Cero bloqueantes abiertos por esta revisión.** La integración sigue sujeta al procedimiento de gobernanza y a la autorización correspondiente.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
