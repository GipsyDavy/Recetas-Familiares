Commit: d4924b7d9702ecfd2b65818f3eed845e40bebda3
Evidencia-SHA256: 6606b4c99446a3b6866ff11134059caa3dbecbff0a871d5739cfcc6c285e1f6d
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-31-compra-desde-el-menu` · Ronda 1 de 3.

**Impiden aprobar R400, R401, R402, R403 y R404.** Los demás hallazgos son aplazables. He revisado el rango completo solicitado, incluidas las reservas del sprint anterior.

Los escenarios de concurrencia descritos a continuación proceden de la inspección del código. No los he reproducido ejecutando las aplicaciones.

## Hallazgos que impiden aprobar

### R400 — Bloqueante · El escritorio puede enviar el POST con la cuenta de otra persona

**Localización**

- `ShoppingListRepository.java:112-117,132-136`
- `ApiClient.java:91-96,271-289`
- `AppSession.java:110-121`
- `WeeklyMenuView.java:510-514,532-536`

**Escenario**

1. Una administradora solicita la lista de su familia.
2. `generateFromMenu()` comprueba que la generación de caché sigue vigente.
3. El hilo queda suspendido después de esa comprobación.
4. La administradora sale y entra otra persona que también administra esa familia.
5. El hilo continúa y ejecuta `api.post()`.
6. `ApiClient.authorized()` obtiene la sesión actual mediante `account()` y utiliza el token de la segunda persona.

La familia permanece fijada en la URL. La identidad que autoriza la escritura se resuelve posteriormente.

La comprobación de generación al recibir el resultado evita mostrarlo en la sesión nueva, pero la escritura ya puede haberse realizado.

El servidor aceptaría esa petición si la segunda persona también es `OWNER` o `ADMIN` de la familia.

**Origen.** El patrón existía en `createList()`. Esta tarea lo reutiliza para una nueva escritura y, por tanto, introduce el riesgo en la generación desde el menú.

**Propuesta mínima.** Capturar también `AppSession.Scope` al pulsar y utilizar `api.as(scopeDeSesion)` para las peticiones de la operación. Conservar la generación para invalidar resultados y cachés.

El mecanismo ya existe en `ApiClient.java:64-67`.

**Prueba necesaria.** Intercalar un cambio real de cuenta después de superar la comprobación de generación y antes de construir la petición HTTP. Comprobar que ninguna petición sale con las credenciales de la segunda persona.

Las pruebas de `ShoppingListRepositoryHttpTest.java:113-130` comprueban cambios de familia y generación, pero no esta intercalación.

### R401 — Alta · Android puede comprobar los duplicados después de sincronizar otra familia

**Localización**

- `RecetasViewModel.kt:983-1002`
- `Repositories.kt:846-851,1175-1185,1622-1631`
- `SessionCallFactory.kt:14-23`

**Escenario**

1. Se solicita la lista de la familia A. En el teléfono todavía falta descargar una lista de esa semana.
2. Otra sincronización mantiene ocupado `syncMutex`.
3. Mientras la generación espera, se cambia a la familia B.
4. Al conseguir el mutex, `syncing()` consulta `sessionStore.familyId` y sincroniza B.
5. `syncUntilComplete()` devuelve `true`.
6. `listOfWeek(family, monday)` consulta A, cuya descarga sigue incompleta.
7. Si no encuentra la lista localmente, el POST genera otra en A.

También puede ocurrir entre dos rondas de `syncUntilComplete()` cuando la primera alcanza el límite de páginas.

`asOneSession` protege correctamente la identidad de la sesión. El cambio de familia dentro de esa misma sesión sigue siendo posible.

`stillHere()` se comprueba después del POST. Evita abrir la lista en B, pero llega tarde para impedir la duplicación en A.

**Origen.** La sincronización de la familia activa es anterior. La nueva operación utiliza su resultado como garantía de que se ha descargado completamente una familia concreta.

**Propuesta mínima.** Vincular las sincronizaciones previa y posterior a la familia capturada, incluidas todas las rondas y la espera del mutex. Si se decide cancelar al cambiar de familia, efectuar esa comprobación dentro de la sincronización y antes de generar.

**Prueba necesaria.** Bloquear la primera sincronización, cambiar de familia mientras espera y comprobar que la lista existente en A impide el POST. Repetir el cambio entre rondas de descarga.

`MenuShoppingListTest.kt:200-212` cambia de familia dentro de la generación simulada. Para entonces ya ha terminado la comprobación de duplicados.

### R402 — Alta · La paginación del escritorio puede repetir una lista y omitir precisamente la que se busca

**Localización**

- `ShoppingListRepository.java:53-66`
- `WeeklyMenuView.java:512-526`
- `ShoppingListService.java:55-65` del servidor existente.
- `ShoppingListRepositoryHttpTest.java:309-334`

**Escenario**

1. Una familia tiene 51 listas. La correspondiente a la semana solicitada ocupa la posición 51.
2. El escritorio descarga las primeras 50.
3. Otro dispositivo modifica la lista número 51. Su `updatedAt` pasa a situarla al principio.
4. La segunda página devuelve la antigua número 50.
5. El escritorio acumula 51 elementos, pero solo 50 identificadores distintos.
6. La lista de la semana queda fuera del resultado y se genera otra sin preguntar.

El servidor pagina por desplazamiento y ordena únicamente por `updatedAt DESC`. El cliente añade todos los resultados sin comprobar identificadores repetidos, número de página ni coherencia con `totalItems`.

Este caso puede producirse con una sola solicitud de generación. Basta con editar una lista existente durante la consulta.

**Origen.** El criterio de ordenación del servidor es anterior. Esta tarea introduce la lectura multipágina y utiliza su resultado para autorizar una creación automática.

**Propuesta mínima.** Comprobar la coherencia de las páginas, los identificadores únicos y los totales. Si hay indicios de desplazamiento, repetir la lectura de forma acotada o cancelar la generación con aviso.

Eliminar duplicados sin verificar la integridad del resultado seguiría permitiendo perder la lista buscada.

**Prueba necesaria.** Simular el desplazamiento de la lista 51 a la primera página entre peticiones. Verificar que no se genera otra automáticamente.

La prueba `cambiarDeFamiliaAMediasNoMezclaLasListas()` devuelve precisamente el mismo identificador en ambas páginas y comprueba las URL, sin comprobar el resultado acumulado.

### R403 — Alta · Android puede interrumpir una selección de plato después de abandonar el menú y volver

**Localización**

- `RecetasApp.kt:690-698,712-736`
- `MainSections.kt:67-69`
- `MenuScreen.kt:110-114,146,167-188`
- `MenuShoppingScreenTest.kt:194-287`

**Escenario**

1. Se solicita una lista y se demora la respuesta.
2. Se cambia al apartado Familia y se espera a que termine la animación.
3. Se vuelve a Planificar y se empieza a elegir un plato.
4. Llega la respuesta de la solicitud original.

El callback conserva `free` de la primera instancia de `MenuScreen`. Esa instancia ya salió de la composición. La nueva tiene sus propios estados `assigning` y `options`.

Por tanto, `waiting()` puede encontrar el apartado Planificar activo y el antiguo `free()` disponible aunque haya un selector abierto en el menú actual.

Si la lista es nueva, puede cambiar a Compra y cerrar el selector. Si ya existía, el callback puede escribir en el antiguo `alreadyMade`, sin mostrar la pregunta ni emitir el aviso.

El cambio entre Menú y Compra y el regreso al Menú también permite recrear ese estado local.

**Origen.** Introducido por los callbacks de generación de esta tarea.

**Propuesta mínima.** Asociar cada solicitud a la instancia vigente del menú. Invalidar la disposición a navegar al salir de la composición y utilizar el aviso cuando la instancia ya no sea la original. Otra opción es mantener la disponibilidad de la pantalla en un estado compartido actualizado por la instancia activa.

**Prueba necesaria.** Solicitar, salir, esperar a que desaparezca el menú original, regresar, abrir el selector y entregar la respuesta. Comprobar las dos ramas, lista existente y lista nueva.

Las pruebas actuales cubren permanecer fuera del apartado y abrir un selector en la misma instancia. Falta combinar ambos recorridos.

### R404 — Media · El escritorio puede cancelar una navegación ya iniciada durante el fundido

**Localización**

- `WeeklyMenuView.java:542-563`
- `MainWindow.java:209-211,481-497,562-589`

**Escenario**

1. La petición de generación está pendiente.
2. La persona pulsa Notas, Recetas u otro apartado.
3. `navigateTo()` cambia inmediatamente `activeView`.
4. Durante los siguientes 180 ms, el menú anterior sigue conectado a la escena mientras se desvanece.
5. Llega la lista generada.
6. `stillHere()` devuelve `true` porque `getScene()` sigue siendo distinto de `null`.
7. La apertura de Compra inicia otra navegación y cancela la transición que se había solicitado.

La misma ventana temporal permite presentar la pregunta de lista existente cuando la persona ya ha elegido otro apartado.

**Origen.** La animación es anterior. La nueva operación utiliza la presencia en la escena como indicador de que se sigue esperando el resultado.

**Propuesta mínima.** Comprobar también el apartado lógico activo mediante una condición proporcionada por `MainWindow`, o invalidar la solicitud de navegación inmediatamente al abandonar el menú.

**Prueba necesaria.** Con animaciones activas, entregar la respuesta después de solicitar el cambio de apartado y antes de finalizar el primer fundido.

Lo considero necesario para aprobar porque afecta directamente al requisito explícito de respetar la navegación en curso.

## Hallazgos aplazables

### R405 — Media · El botón de Android puede permanecer en «Preparando la lista…» después de fallar la operación

**Localización**

- `RecetasViewModel.kt:257-258,1006-1017`
- `RecetasApp.kt:457-460,485-504`
- `MenuScreen.kt:145-155`

En la rama de error se ejecuta `_userMessage.emit()` antes de alcanzar el `finally` que libera `_makingShoppingList`.

El flujo dispone de una posición adicional de búfer. Su consumidor espera a que termine `showSnackbar()`. Además, el aviso de actualización puede permanecer indefinidamente en ese mismo `SnackbarHostState`.

Con el consumidor ocupado y el búfer lleno, la emisión de otro error puede quedar suspendida. Durante esa espera, la operación de red ya ha terminado y el botón sigue deshabilitado.

**Origen.** La infraestructura de avisos es anterior. La dependencia entre la entrega del aviso y la liberación del nuevo botón se introduce aquí.

**Propuesta mínima.** Liberar el estado de preparación antes de una emisión potencialmente suspendida, conservando el `finally` para cancelaciones y excepciones.

**Prueba propuesta.** Mantener ocupado el consumidor de mensajes, llenar el búfer y provocar un fallo de generación. Comprobar que el botón vuelve a estar disponible sin tener que cerrar otros avisos.

Es aplazable porque existe una vía de recuperación y no compromete los datos.

### R406 — Baja · El escritorio puede abandonar silenciosamente la operación antes de crear la lista

**Localización**

- `WeeklyMenuView.java:512-538,546-549`
- `HANDOFF.md`, apartado «No interrumpe».
- `CONTINUAR.md`, apartado del sprint 5 de escritorio.

La operación tiene dos etapas. La primera consulta el menú y las listas existentes. La segunda realiza el POST.

Si se abandona el apartado durante la primera etapa, `shoppingStep()` descarta el resultado y ejecuta `shoppingDone()`. Incluso cuando la semana tenía recetas y ninguna lista previa, nunca se inicia el POST.

Esto limita la afirmación documental de que, al cambiar de apartado, la lista queda en Compra.

**Origen.** Introducido en esta tarea.

**Propuesta mínima.** Diferenciar la autorización para continuar la operación de la autorización para navegar. Si la semana no tenía lista y siguen vigentes la familia y la sesión, puede continuarse sin abrir Compra. También sería admisible documentar expresamente que abandonar el menú durante la comprobación inicial cancela la solicitud.

### R407 — Baja · La corrección de R398 depende del orden de las emisiones

**Localización**

- `RecipeBookScreen.kt:101-106,182`
- `RecipeDetailScreen.kt:190-193,331-337`
- `RecetasViewModel.kt:865-875`
- `DetailsAndDialogsTest.kt:337-352`

La nueva comprobación de existencia funciona cuando la colección de recetas refleja primero la desaparición.

Ingredientes, pasos y recetas se observan mediante flujos independientes. Si los pasos desaparecen antes de que `allRecipes` deje de contener la receta, la comparación todavía recibe `exists = true` y puede emitir el aviso de modificación.

La prueba elimina primero la receta, espera expresamente a que Compose quede en reposo y después vacía los pasos. Ese orden demuestra la corrección de una rama, pero deja abierta la inversa.

**Origen.** Residuo de R398 y H312. El nuevo código mejora el comportamiento anterior.

**Propuesta mínima.** Confirmar la existencia actual de la receta antes de comunicar el cambio detectado en sus componentes, o utilizar una lectura coherente del conjunto para esta decisión. Añadir la prueba con las emisiones en orden inverso.

El impacto continúa siendo un aviso impreciso, sin pérdida de datos.

### R408 — Baja · La evidencia de mutaciones del escritorio no es completamente autocontenida

**Localización**

- `.superpowers/revision-70/mutaciones/mutad6.mjs:5,14-18`
- `.superpowers/revision-70/mutaciones/mutad6.txt`
- `.superpowers/revision-70/mutaciones/mutad6b.txt`

El generador incorpora parte de las mutaciones desde `C:/tmp/mut5d.mjs` y utiliza un arnés externo en `C:/tmp/w5-arnes/run2.sh`. Esos archivos no están incluidos en el paquete entregado.

Además, la detección del escritorio admite cualquier línea coincidente con `Exception`. Entre los resultados figuran una `NoSuchElementException`, una `NullPointerException` y una prueba HTTP terminada con error tras unos 30 segundos.

Esos resultados acreditan que las variantes alteraron la ejecución. Por sí solos no demuestran que cada variante haya sido detectada mediante la comprobación funcional concreta que se pretendía evaluar.

**Origen.** Evidencia auxiliar de esta tarea.

**Propuesta mínima.** Adjuntar las definiciones y el arnés necesarios para reproducir la tanda, diferenciando fallos de aserción, excepciones esperadas y errores de infraestructura.

No invalida la evidencia oficial firmada por la huella indicada.

## Dictamen de las reservas anteriores

| Reserva | Dictamen | Fundamentación |
|---|---|---|
| R396 | **Cerrada con el residuo declarado** | Se distinguen las fotografías conocidas al preguntar y las de la descarga inicial. Una fotografía posterior ajena a ambos conjuntos invalida la confirmación. |
| R397 | **Cerrada** | Se compara el identificador, la URL de imagen y la miniatura. Los cambios exclusivamente de sincronización no invalidan la pregunta. |
| R398 | **Parcialmente cerrada** | Resuelta la primera lectura tardía de ingredientes y pasos. La desaparición de la receta conserva el caso de R407. |
| H312 | **Parcialmente cerrada** | Misma reserva que R407. |
| R399 | **Cerrada en implementación** | La comparación conserva el identificador del producto. La prueba de confirmación ordinaria mantiene ese identificador. Falta una prueba aislada de sustitución exclusiva del ID. |

### R396

`Repositories.kt:1918-1925`, `RecetasViewModel.kt:1311-1316`, `RecipeDetailScreen.kt:205-209,331-337` y `DetailsAndDialogsTest.kt:306-335`.

La prueba contempla fotografías que llegan antes y después de terminar la descarga, una retirada, una incorporación posterior y una sustitución de imagen.

Acepto el residuo declarado mientras la descarga inicial permanece pendiente. También es coherente que retirar una fotografía no invalide el borrado de la receta.

### R397

`RecipeScreens.kt:56-70`, `SharedComposables.kt:183` y `DetailsAndDialogsTest.kt:383-400`.

La comparación mediante `Triple(id, url, thumbnailUrl)` responde al caso solicitado. La prueba cambia la imagen y después la miniatura bajo el mismo identificador.

### R398 y H312

`DetailsAndDialogsTest.kt:356-379` comprueba los dos órdenes de llegada inicial de ingredientes y pasos. Esa parte queda resuelta.

La desaparición de la receta tiene la limitación descrita en R407.

### R399

`SharedComposables.kt:179`, `DetailsAndDialogsTest.kt:434-482`, `SyncService.java:838-847` y `ShoppingListItemEntity.java:75-85`.

He contrastado el comportamiento del servidor. Recibe `item.id()` y solo genera otro identificador si el recibido es nulo.

La corrección se ajusta al contrato. Recomiendo añadir una variante que sustituya exclusivamente el identificador manteniendo exactamente el mismo producto, posición y contenido.

## Contrato, permisos y decisiones de diseño

| Decisión | Dictamen |
|---|---|
| POST `generate-from-menu` | Compatible en ambos clientes. |
| Fechas de lunes a domingo | Correctas, incluido el cambio de mes y de año. |
| Nombre y nota opcional | Compatibles con el DTO del servidor. |
| Permiso de escritura | Correctamente exigido por el servidor para `OWNER` y `ADMIN`. |
| Android cancela ante descarga incompleta | Decisión favorable, pendiente de R401. |
| Android utiliza `asOneSession` | Favorable respecto a la identidad de la petición. |
| Escritorio utiliza `Scope` | Insuficiente para garantizar la identidad por R400. |
| Dos dispositivos generan simultáneamente | Residuo previo del servidor, aplazable. |
| Paginación de listas del escritorio | La URL mantiene la familia durante el recorrido. Falta detectar resultados incoherentes, R402. |
| No interrumpir otras actividades | Parcialmente conseguido. Pendientes R403 y R404. |
| Liberación del botón | Correcta en las salidas ordinarias, con la reserva R405. |

El servidor existente comprueba los permisos en `ShoppingListService.java:85-87,262-270`, utiliza las fechas recibidas y agrupa los ingredientes por nombre y unidad normalizados.

La carrera entre dos dispositivos que comprueban simultáneamente la ausencia de lista y después generan una cada uno requiere una garantía atómica del servidor si se quiere eliminar completamente. Acepto aplazarla. Es distinta de las duplicaciones evitables descritas en R401 y R402.

No he encontrado cambios de servidor, migraciones ni modificaciones del esquema local en el rango.

## Validación ejecutada

### Integridad y alcance

- Comprobado el rango `f8ecd1f891d2911dc645fe0e8bd7213141d316cb..d4924b7d9702ecfd2b65818f3eed845e40bebda3`.
- Revisados los cuatro commits del rango.
- Comprobados los 38 archivos modificados, con 1.269 inserciones y 110 eliminaciones.
- Contrastados los 36 archivos del parche entregado con el diff de Git. Coinciden. Los dos archivos adicionales del rango son el registro y `HANDOFF.md`.
- Comprobado que el commit posterior `a174b8bc` únicamente modifica coordinación y evidencia.
- Contrastadas las copias entregadas de fuentes Java y Kotlin con las del repositorio.
- Verificada la huella SHA-256 de `evidencia.json`, de la evidencia del repositorio y de su contenido versionado.
- `git diff --check` del rango, salida 0.
- Consultadas las tres colas de revisión con Node 24.24.0.
- Revisado el contrato y el control de acceso del servidor existente.
- Inspeccionada la captura del diálogo de lista existente.
- Comprobado el estado final del árbol mediante `git status --porcelain`, sin cambios listados.

### Pruebas registradas

He recalculado los totales a partir de las entradas individuales de `tests.txt`.

| Plataforma | Clases registradas | Pruebas | Omitidas | Fallos | Errores |
|---|---:|---:|---:|---:|---:|
| Android | 56 | 806 | 0 | 0 | 0 |
| Escritorio | 49 | 344 | 1 | 0 | 0 |
| **Total** | **105** | **1.150** | **1** | **0** | **0** |

La omitida pertenece a `TokenVaultTest` del escritorio.

La evidencia oficial contiene los dos perfiles con código de salida 0 y está vinculada al commit solicitado.

### Mutaciones

He comprobado los resultados disponibles de las tandas originales y repeticiones.

| Grupo | Detectadas inicialmente | Resultado acumulado |
|---|---:|---:|
| Android, generación | 38/39 | 39/39 |
| Android, reservas de borrado | 12/14 | 14/14 |
| Escritorio | 21/22 | 22/22 |
| **Total** | **71/75** | **75/75** |

Los registros contienen 76 detecciones y 75 nombres distintos. Una mutación del escritorio se repitió adicionalmente. Las cuatro que escaparon inicialmente aparecen posteriormente como detectadas.

**La cifra de 75/75 concuerda con los registros**, con las limitaciones de R408. No demuestra cobertura de las intercalaciones de concurrencia señaladas en esta revisión.

### Seguridad

Revisión estática centrada en aislamiento familiar, identidad de sesión, autorización, integridad de sincronización y tratamiento de errores.

El `scan.txt` aportado registra:

- Semgrep, cero hallazgos.
- TruffleHog, tres coincidencias no verificadas en ejemplos de prueba y documentación.
- Cero bloqueantes detectados por el escaneo.

Esas coincidencias están fuera de las modificaciones funcionales revisadas. El escaneo no descarta R400, que depende del orden de ejecución entre hilos.

## Validación no ejecutada

- Gradle y Maven, conforme a la restricción expresa de solo lectura.
- Compilaciones, instalación y ejecución de los clientes.
- Reejecución de las mutaciones y de los recorridos JavaFX.
- Reproducción dinámica de los escenarios R400 a R407.
- Semgrep, TruffleHog y comprobador automático de cumplimiento OWASP.
- Teléfono real, Android 15 o posterior, TalkBack, versión de publicación, instalador y servidor de producción.
- El recorrido de emulador del 24 de diciembre no se considera validación de los últimos cambios.

`validate-review-ledger.mjs --authorship` no pudo completar su ejecución. El entorno de solo lectura rechazó la creación del directorio temporal `recetas-merge-tree-*` con `EPERM`. No atribuyo un resultado favorable a esa comprobación.

No he modificado archivos, creado commits ni lanzado subagentes.

## Condiciones para la segunda ronda

1. **R400.** Vincular la generación del escritorio a la identidad original de la sesión hasta la construcción de la petición HTTP.
2. **R401.** Garantizar que la sincronización utilizada para descartar duplicados corresponde a la familia solicitada.
3. **R402.** Impedir la creación automática cuando la paginación entregue un conjunto incoherente.
4. **R403.** Invalidar los callbacks de navegación asociados a instancias del menú que ya han desaparecido.
5. **R404.** Respetar inmediatamente el cambio de apartado durante las transiciones JavaFX.
6. Incorporar pruebas deterministas de esos escenarios y generar evidencia vigente del nuevo commit.

R405 a R408 pueden quedar registrados para una tarea posterior.

**Revisiones pendientes:** nueva ronda de Codex sobre las correcciones y revisión independiente de Google Antigravity sobre su ámbito.

**Cierre de ronda 1:** no recomiendo integrar este commit. Los riesgos de identidad, duplicación y navegación justifican solicitar cambios antes de aprobar la tarea H.
