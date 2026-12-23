Commit: 0ee8af22d4c46f140222cc9bc5219d3220d2dbe8
Evidencia-SHA256: f9467c6184a380c6b01f4bd987f7e4a560f931768d6082f943f6f89c52343c78
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-aviso-novedades-sync` · Ronda 2 de 3.

Los tres hallazgos que impedían aprobar en la primera ronda están resueltos. No he encontrado una regresión bloqueante introducida por las correcciones. Quedan riesgos de concurrencia relacionados con las marcas de lectura y algunas limitaciones de cobertura que pueden abordarse posteriormente.

## 1. Hallazgos nuevos

### R43 · Media · Una visita concurrente puede dar por vista actividad todavía sin confirmar

**Ubicación:** `FamilyActivityService.java:46-53,85-88,99-102`, `UserSectionLastSeenRepository.java:18-23`, `SyncService.java:338`.

**Origen:** comportamiento anterior en REST, extendido ahora a la sincronización. El bloqueo nuevo resuelve la concurrencia entre escritores, pero las visitas explícitas siguen utilizando un reloj independiente.

**Escenario concreto**

1. A sube una receta. El servidor obtiene el instante `t1` bajo el bloqueo de actividad.
2. La transacción de A todavía no ha confirmado. Puede estar registrando otra sección del mismo lote.
3. B consulta recetas y recibe el estado anterior, que todavía no contiene el cambio de A.
4. B marca la sección como vista. `markSeen` guarda `t2 > t1` sin comprobar qué actividad era visible.
5. A confirma su transacción.
6. La consulta posterior de B compara `t1` con `t2` y devuelve `false`.

B puede quedarse sin aviso persistente de una modificación que todavía no podía consultar cuando marcó la sección.

La señal en vivo posterior podría compensarlo, pero depende de la conexión del cliente.

**Propuesta mínima:** hacer que la visita explícita registre la última actividad confirmada visible para esa familia y sección, evitando adelantar la lectura mediante el reloj de pared. Añadir una prueba con dos transacciones independientes y una escritura retenida antes del commit.

El reconocimiento exacto de lo que realmente descargó el cliente requeriría estudiar el contrato por separado.

**Destino:** tarea posterior de coherencia de avisos. No impide aprobar esta corrección.

### R44 · Baja · La actualización atómica de la última visita permite retroceder su marca temporal

**Ubicación:** `UserSectionLastSeenRepository.java:18-23`, `FamilyActivityService.java:46-50,85-88`.

**Origen:** la posibilidad de sobrescribir una lectura más reciente existía anteriormente. La sentencia nativa resuelve la colisión de inserciones, pero conserva esa posibilidad.

**Escenario concreto**

1. Dos dispositivos del mismo usuario marcan la sección como vista.
2. El primero obtiene `t1` y queda temporalmente detenido antes de ejecutar la sentencia.
3. El segundo obtiene `t2 > t1` y confirma.
4. El primero ejecuta posteriormente su `ON CONFLICT DO UPDATE`.
5. `EXCLUDED.last_seen_at` reemplaza `t2` por `t1`.

Si existe actividad entre ambos instantes, puede reaparecer un aviso ya descartado.

**Propuesta mínima:** conservar el mayor de ambos instantes en la actualización.

```sql
ON CONFLICT (user_id, family_id, section)
DO UPDATE SET last_seen_at = GREATEST(
    user_section_last_seen.last_seen_at,
    EXCLUDED.last_seen_at
)
```

Añadir una prueba que aplique deliberadamente las marcas en orden temporal inverso.

Conviene resolverlo conjuntamente con R43 para mantener una semántica uniforme.

**Destino:** posterior. No afecta a la integridad de las recetas ni provoca una colisión de clave primaria.

### R45 · Baja · La prueba concurrente no reproduce el recorrido completo REST frente a sincronización

**Ubicación:** `FamilyActivityControllerTest.java:194-227`.

**Origen:** prueba incorporada en esta ronda.

El comentario describe una subida y un cambio directo simultáneos. La prueba ejecuta dos llamadas a `FamilyActivityService.recordActivity`, preparando manualmente la fila y el bloqueo de la primera transacción.

La prueba aporta evidencia útil sobre la serialización del servicio común, tanto con actividad inicial como existente. Sin embargo:

- No ejecuta simultáneamente `SyncService.push` y una escritura REST.
- No reproduce la combinación completa de bloqueos de familia, receta, sección y última visita.
- El segundo participante tiene el rol `MEMBER`, aunque las rutas reales de escritura exigen `OWNER` o `ADMIN`.
- El vencimiento de 500 ms comprueba que la segunda operación no ha terminado, pero por sí solo no demuestra que haya alcanzado el bloqueo de PostgreSQL.

**Escenario concreto:** una futura modificación que invirtiera el orden de adquisición de los bloqueos en `RecipeService` podría introducir un interbloqueo sin que esta prueba lo detectara.

**Propuesta mínima:** conservar esta prueba y añadir otra con propietario y administrador, dos recetas distintas y llamadas reales a los servicios de sincronización y REST. Comprobar que ambas confirman, que persisten las dos modificaciones y que ambos usuarios conservan el aviso ajeno.

**Destino:** posterior. La inspección del orden actual de los llamadores no revela esa inversión.

## 2. Resolución de los hallazgos de la ronda 1

| ID | Estado | Comprobación |
|---|---|---|
| R37 | **Resuelto** | La decisión sobre novedades pendientes se toma utilizando la fila de actividad bloqueada. El instante se obtiene después de adquirir el bloqueo. |
| R38 | **Resuelto** | La selección de secciones ya no depende de la fecha del ACK. Un borrado repetido de fotografía, ingrediente o paso no activa por sí mismo el aviso. |
| R39 | **Resuelto** | Cada publicación captura y registra las excepciones de ejecución. El fallo de mensajería no se propaga al llamador ni interrumpe las demás publicaciones. |
| R40 | **Pendiente declarado** | El reenvío de un alta idéntica sobre una fila viva sigue reescribiéndola y activando el aviso. |
| R41 | **Resuelto** | Las dos inserciones iniciales tienen tratamiento atómico de conflictos sobre sus claves primarias respectivas. |
| R42 | **Resuelto** | Se ha eliminado la comparación entre el inicio del lote y las fechas de sus respuestas. |
| H38 | **Resuelto** | El `EnumSet` recoge directamente las operaciones relevantes. Las modificaciones indirectas de la fecha del padre han dejado de determinar el aviso. |
| H39 | **Parcialmente resuelto** | El relevo de coordinación posterior al commit revisado precisa los reenvíos y el efecto en REST. `docs/roadmap.md:19` sigue describiendo únicamente las recetas. |
| H40 | **Resuelto en su alcance** | Se serializan las escrituras sobre la actividad y se eliminan las consultas duplicadas señaladas. Persisten los límites temporales indicados en R43 y R44. |
| H41 | **Parcialmente resuelto** | Hay integración con dos editores, rechazo 409 y prueba unitaria de ausencia de última visita. Sigue faltando cobertura específica de algunos casos negativos y de ediciones y borrados de despensa y notas. |

La parte pendiente de H39 y H41 no impide aprobar.

## 3. Comportamiento funcional

Comprobado mediante inspección del código del commit solicitado.

| Operación aceptada por `push` | Actividad resultante |
|---|---|
| Alta o edición de receta | `RECIPE` |
| Alta o edición de ingrediente o paso, incluso sin incluir la receta en el lote | `RECIPE` |
| Borrado efectivo de receta | `RECIPE` |
| Borrado efectivo de ingrediente o paso | `RECIPE` |
| Alta, edición o borrado efectivo de despensa | `STOCK` |
| Alta, edición o borrado efectivo de nota | `NOTE` |
| Borrado desconocido | Ninguna |
| Borrado repetido sin conflicto de versión | Ninguna por esa operación |
| Alta reenviada sobre una fila borrada, sin versión base | Ninguna por esa operación |
| Alta idéntica reenviada sobre una fila viva | Vuelve a avisar, R40 |
| Fotografías, favoritos, compra o menús exclusivamente | Ninguna |
| Varios cambios en la misma sección | Una anotación de actividad |
| Lote con cambios en las tres secciones | Una anotación por sección |
| Lote rechazado con 409 o 400 | Ninguna actividad confirmada |
| Usuario sin permiso de escritura | Rechazo antes de registrar actividad |

Referencias principales en `SyncService.java:269-352,390-530,650-692,984-1019,1046-1059,1118-1126`.

### Borrados y cascadas

`SyncService.java:400-407,556-563` conserva el borrado en cascada de ingredientes, pasos y fotografías. El aviso se registra por la transición efectiva de la receta viva a borrada.

Los borrados repetidos de ingredientes y pasos todavía pueden modificar `updatedAt` del padre mediante `touchRecipe`. Es un comportamiento anterior que ya no causa el falso aviso de R38.

Una versión base obsoleta puede producir 409 incluso en un borrado repetido, porque la comprobación de conflicto precede a la comprobación del estado borrado. Se conserva la política de sincronización existente.

### Conservación de novedades pendientes

En `FamilyActivityService.java:42-53`:

- Si quien escribe ya estaba al día, su última visita avanza junto con la actividad.
- Si tenía novedades pendientes, conserva su última visita.
- Si nunca había visitado la sección y existía actividad previa, conserva el aviso.
- Si es la primera actividad, la inicialización con `Instant.EPOCH` permite dejar al autor al día.

La regla se aplica tanto a sincronización como a los llamadores REST existentes.

## 4. SQL nativo y contexto de persistencia

### Claves únicas

He contrastado las sentencias con `V20__create_family_activity_schema.sql:1-17`.

| Tabla | Clave primaria | Corrección |
|---|---|---|
| `family_section_activity` | `(family_id, section)` | Coincide con `ON CONFLICT` |
| `user_section_last_seen` | `(user_id, family_id, section)` | Coincide con `ON CONFLICT` |

Las columnas obligatorias están cubiertas. Las fechas son `timestamptz` y las secciones se escriben mediante `section.name()`, coherente con `EnumType.STRING`.

Las sentencias utilizan parámetros enlazados. No requieren modificación del esquema.

### Entidades gestionadas

`FamilySectionActivityRepository.java:20-32` y `UserSectionLastSeenRepository.java:18-28`.

La sentencia nativa de última visita puede dejar desactualizada una instancia de `UserSectionLastSeenEntity` que ya estuviera en el contexto de persistencia.

He comprobado el recorrido actual:

1. Se consulta la última visita.
2. Se ejecuta, cuando procede, la actualización nativa.
3. No se vuelve a consultar ni modificar esa instancia para la misma sección dentro del recorrido.
4. La actividad se actualiza mediante la entidad gestionada y bloqueada.
5. El `EnumSet` evita repetir la misma sección en el lote.

No encuentro una sobrescritura posterior de la última visita ni una lectura obsoleta que afecte al resultado actual.

No recomiendo añadir `clearAutomatically = true` indiscriminadamente. Podría desvincular otras entidades gestionadas durante la transacción de sincronización.

Esta conclusión depende de los llamadores actuales. Si en el futuro se reutiliza la última visita dentro de la misma transacción después de la sentencia nativa, habrá que revisar su sincronización con el contexto.

## 5. Transacciones, bloqueos y relojes

### Orden de bloqueos

| Recorrido | Orden observado |
|---|---|
| `SyncService.push` | Familia → filas de negocio → actividad por sección → última visita cuando corresponda |
| `RecipeService` | Escritura de receta y contenido → actividad → última visita |
| `StockItemService` | Escritura de despensa → actividad → última visita |
| `FamilyNoteService` | Escritura de nota → actividad → última visita |
| Visita explícita | Última visita |

Referencias:

- `SyncService.java:269-279,337-352,362-388`.
- `RecipeService.java:79-97,106-120,123-135`.
- `StockItemService.java:53-69,78-107`.
- `FamilyNoteService.java:62-76,86-103`.
- `FamilyActivityService.java:39-53,85-88`.

Las operaciones REST revisadas tienen transacción de escritura y registran la actividad al final. No he encontrado una adquisición posterior explícita de bloqueos de negocio que invierta el orden.

Los `push` de una misma familia mantienen la serialización previa mediante `findLockedById`. Para las secciones, `EnumSet` proporciona el orden estable de `FamilySection.java:3-6`, `RECIPE`, `NOTE`, `STOCK`.

La inicialización con `ON CONFLICT DO NOTHING`, seguida de lectura bloqueada, evita depender de una consulta previa que pudiera observar simultáneamente la ausencia de fila.

El análisis estático es favorable. La ausencia de interbloqueos bajo todas las combinaciones reales no queda demostrada por las pruebas aportadas, como recoge R45.

### Relojes y precisión

La corrección de R42 es efectiva. La decisión de registrar actividad ha dejado de depender de una comparación temporal entre el inicio del lote y sus ACK.

El cálculo persistente de novedades sigue utilizando `Instant.now()` e `isAfter`, como anteriormente.

Dos instantes iguales a la precisión almacenada por PostgreSQL o un retroceso del reloj del servidor podrían impedir que una nueva actividad resulte estrictamente posterior a una visita anterior.

Obtener la hora después del bloqueo reduce el problema de orden entre escritores, pero no convierte el reloj de pared en monótono.

Es un límite anterior del modelo temporal de actividad. Puede abordarse posteriormente junto con R43 y R44 mediante una política coherente de marcas crecientes.

### Confirmación y publicación

`FamilyActivityService.java:63-82`.

La publicación se registra mediante `afterCommit` cuando existe sincronización transaccional. En los recorridos revisados, actividad y modificación de negocio comparten la transacción.

- Un rollback no debe ejecutar la publicación posterior a la confirmación.
- Un fallo de mensajería queda aislado por sección.
- La actividad persistente permite recuperar el aviso por consulta aunque falle la señal.
- La publicación continúa siendo síncrona después del commit. Una demora de mensajería todavía puede retrasar la respuesta.

No se introduce una garantía de entrega de la señal en vivo. Tampoco se requiere para resolver esta tarea.

## 6. Permisos, aislamiento y compatibilidad

He comprobado los siguientes puntos:

- `SyncController.java:43` utiliza la identidad autenticada.
- `SyncService.java:539-547` exige pertenencia activa con rol `OWNER` o `ADMIN`.
- La actividad recibe el identificador de familia del recorrido autorizado.
- Las consultas y las claves de actividad incluyen la familia.
- `FamilyActivityController.java:28-58` comprueba pertenencia activa al consultar o marcar novedades.
- `ChatStompAuthChannelInterceptor.java:124-128,168-183` contempla la suscripción al canal de actividad familiar.
- `FamilyActivityRealtimePublisher.java:19-24` publica la sección en el canal de la familia, sin incluir el contenido de recetas, despensa o notas.

No he identificado un cambio en el aislamiento familiar atribuible al parche.

Se conserva el contrato de sincronización y el esquema de base de datos. El cambio funcional afecta también a las aplicaciones publicadas que utilicen estas rutas, especialmente a la conservación de avisos pendientes tras una escritura REST.

La recepción de la señal propia permanece fuera del alcance acordado para esta tarea.

La compatibilidad práctica con 1.4.1 y 1.5.0 continúa sin verificarse en ejecución.

## 7. Coste

El coste adicional de actividad está acotado por el número de secciones, con un máximo de tres por lote.

Por sección se realizan previsiblemente:

- Una inicialización nativa con tratamiento de conflicto.
- Una lectura bloqueada de actividad.
- Una lectura de última visita.
- Una actualización nativa de última visita cuando el autor estaba al día.
- Una actualización de actividad al persistir los cambios.

Esto supone aproximadamente cuatro o cinco sentencias por sección, sujetas al comportamiento de Hibernate y al vaciado del contexto de persistencia.

No aparece una consulta adicional de actividad por cada ingrediente, paso o elemento del lote.

La principal contrapartida es la retención del bloqueo de actividad hasta el final de la transacción y la posible espera entre escrituras REST y sincronización. Es razonable para el volumen familiar previsto. No dispongo de mediciones de carga.

## 8. Evaluación de las pruebas

| Prueba | Qué demuestra | Límite |
|---|---|---|
| `FamilyActivityControllerTest.java:104-128` | Avisos por sección y por usuario para varias altas y borrados | No cubre todas las ediciones ni los borrados de despensa y notas |
| `:131-145` | Reenvío de receta borrada, borrado desconocido y compra sin aviso | No cubre todos los tipos de reenvío |
| `:148-157` | Ambos editores conservan novedades después de dos subidas sucesivas | Comprueba el resultado mediante el servicio |
| `:160-173` | Conflicto 409 después de procesar una receta sin dejar aviso visible | No comprueba directamente la ausencia de la receta ni la publicación |
| `:177-192` | Reenvío de receta borrada combinado con borrado repetido de ingrediente | Reproduce una variante de R38, no específicamente la fotografía |
| `:196-227` | Serialización de actividad inicial y existente | Limitación descrita en R45 |
| `FamilyActivityServiceTest.java:42-55` | Conservación de novedades con visita anterior o inexistente | Prueba unitaria con repositorios simulados |
| `:58-68` | Autor previamente al día | Prueba unitaria |
| `:78-95` | Dos publicaciones fallidas no propagan la excepción | Invoca manualmente los callbacks, sin una confirmación HTTP real |

Las pruebas nuevas respaldan las correcciones principales. No considero demostrado mediante ejecución específica el conjunto completo de combinaciones de 400, 403, lotes mixtos positivos, actividades simultáneas REST y `push`, y visitas concurrentes.

La estructura transaccional y el recorrido del código respaldan los casos de rechazo examinados.

## 9. Validación ejecutada y no ejecutada

### Ejecutada por Codex

- Lectura del commit solicitado y comparación con la base y con `cf94c8f`.
- Comparación de los dos parches aportados con los diffs de Git correspondientes al backend. Ambos coinciden tras normalizar los finales de línea.
- `git diff --check` del rango para `backend/`, sin incidencias.
- Comprobación del SHA-256 de `evidencia.json`, coincidente con el solicitado.
- Comprobación de que la evidencia aportada coincide con el objeto registrado en Git y con el commit validado del registro.
- Comprobación de los ocho archivos de backend declarados.
- Comprobación de que el commit posterior de coordinación no modifica el backend.
- Recuento de `tests.txt` con **294 pruebas en 41 clases, cero omitidas, cero fallos y cero errores**.
- Lectura de `scan.txt` con cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a URI de ejemplo.
- Consulta de las tres colas de revisión.
- Revisión estática de servicios, repositorios, entidades, migración V20, llamadores REST, publicación y pruebas.

El validador `--authorship` no pudo finalizar. El entorno de solo lectura rechazó la creación de su directorio temporal con `EPERM`. No atribuyo este fallo al parche.

### Evidencia aportada por el implementador

El fichero de evidencia registra la ejecución de Maven sobre el commit solicitado, con código de salida cero y duración de 739.384 ms.

Los resultados aportados son coherentes con el resumen de 294 pruebas. No he reproducido independientemente esa ejecución.

### No ejecutada por Codex

- Pruebas Maven del servidor ni compilación.
- Pruebas independientes contra PostgreSQL.
- Reproducción de los trece errores introducidos deliberadamente.
- Semgrep, TruffleHog ni un comprobador OWASP independiente.
- Pruebas con emulador sobre la segunda ronda.
- Pruebas con las aplicaciones publicadas 1.4.1 y 1.5.0.
- Pruebas de carga, inversión del reloj o concurrencia adicional.
- Gate de integración, despliegue o comprobaciones de producción.

iOS queda fuera del ámbito solicitado.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 10. Decisión de cierre de la revisión

**Bloqueantes abiertos por Codex: 0.**

Pueden pasar a una tarea posterior:

- **R40:** aviso duplicado por reenvío de un alta viva.
- **R43:** visita simultánea con actividad todavía sin confirmar.
- **R44:** retroceso de la última visita.
- **R45:** cobertura concurrente completa REST y sincronización.
- Ajustes pendientes de documentación y cobertura de H39 y H41.

Recomiendo conservar R43 y R44 junto al trabajo posterior de coherencia de avisos y añadir la prueba de R45 antes de ampliar los recorridos que registran actividad.

**Revisión pendiente:** Google Antigravity, ronda 2, ámbito de diseño, privacidad, aplicaciones publicadas y despliegue. El registro consultado mantiene ambas plazas pendientes hasta incorporar sus informes.

La aprobación con reservas corresponde al ámbito de corrección de Codex. La integración y el despliegue quedan sujetos al cierre de la gobernanza del proyecto.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
