Commit: 9b4afd359926a2a33d7e23d2dd8aff4194effc10
Evidencia-SHA256: 4d97438e98fd2469e3641fd45f63ff4d4b59cad11b59b3ed12bc3f0b87b9d9be
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: GPT-6 | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `feat-2026-12-25-menu-escritorio-completo` · Ronda 1 de 3.

**Ningún hallazgo bloqueante en el rango revisado.** R309 queda cerrado para el escenario original. La corrección conserva el comportamiento de las aperturas desde la búsqueda. R310 queda resuelto para el lanzador agregado. La sustitución de la tarea anterior y la ampliación de su alcance son coherentes con las reglas del registro.

Quedan tres reservas que admiten tratamiento posterior. Los escenarios nuevos proceden del análisis estático. No los he reproducido personalmente en JavaFX.

## 1. Hallazgos

### R311 — Media — Una respuesta anterior puede sustituir una lista más reciente y cerrar una nota abierta

**Archivos** `MainWindow.java:503-521,650-656`, `NotesView.java:520-567`, `StockView.java:455-484`.

**Preexistente en `fad0ffb`.** La corrección de R309 no introduce esta condición de carrera, pero tampoco la elimina.

En Notas, `asked = changes` permite detectar modificaciones locales realizadas mientras se descargaba la lista. Dos consultas consecutivas sin modificaciones locales conservan el mismo valor. En Despensa tampoco se identifica individualmente cada consulta.

**Escenario concreto**

1. Ana abre Notas. La consulta N1 obtiene una lista que todavía no contiene la nota X, pero su respuesta queda retrasada.
2. Ana cambia de pantalla.
3. Otro miembro crea X y llega el aviso de actividad.
4. Ana vuelve a Notas. Se reconoce la novedad y se inicia N2.
5. N2 termina primero y muestra X. Ana abre la nota.
6. Llega N1. La familia sigue siendo la misma y `changes` no ha variado.
7. N1 sustituye la caché y la lista. `updateSheet()` cierra X porque no figura en la respuesta anterior.

La novedad ya se había reconocido. La nota sigue almacenada en el servidor, pero desaparece de la pantalla hasta otra actualización.

Despensa admite una sustitución equivalente de su lista. Recetas ya dispone de una protección mediante `round` en `RecipeListView.java:311-334,378-380`.

**Propuesta mínima.** Numerar las consultas de Notas y Despensa, descartando tanto los resultados como los errores de consultas superadas. Conservar además la comprobación de modificaciones locales de Notas.

Añadir un recorrido con N1 y N2 retenidas independientemente, liberando N2 antes que N1 y verificando la lista, la caché y la hoja abierta.

**No impide aprobar.** Es una condición anterior al cambio, sin pérdida demostrada de datos persistidos ni cruce de familias.

### R312 — Media — La entrada automática en Recetas reconoce novedades aunque falle la carga

**Archivos** `MainWindow.java:240,278-297,497-501`, `RecipeListView.java:326-343`, `ui/state/Unseen.java:21-31,69-73`.

**Introducido parcialmente por el nuevo inicio.** El reconocimiento previo al éxito de la descarga ya existía al navegar expresamente a una sección. Esta tarea lo extiende a la entrada automática en Recetas, que sustituye al antiguo Inicio.

**Escenario concreto**

1. Hay novedades de recetas pendientes al iniciar la aplicación.
2. `showMain()` abre automáticamente Recetas.
3. `seen()` registra la sección como abierta y solicita el marcado en el servidor.
4. El marcado tiene éxito, pero falla la descarga de la primera página.
5. La respuesta inicial de actividad tampoco recupera el aviso, porque `Unseen` considera Recetas una pantalla ya abierta.

El usuario puede quedarse sin indicación de la novedad aunque no haya conseguido consultar las recetas.

No es el intervalo temporal denunciado en R309. Aquí basta con que una petición tenga éxito y la otra falle.

**Propuesta mínima.** Condicionar el reconocimiento definitivo a una primera carga satisfactoria de la sección, conservando las novedades posteriores al comienzo de esa carga. Como mínimo, recuperar la indicación local cuando falle la primera consulta.

Añadir una prueba con marcado satisfactorio y descarga fallida, especialmente al entrar automáticamente en Recetas.

**No impide aprobar.** La receta permanece almacenada y la carga puede repetirse. Conviene corregirlo porque el nuevo inicio aumenta la frecuencia potencial del problema.

### R313 — Baja — Cuenta10 comprueba las aperturas de búsqueda sin recorrer la selección real de resultados

**Archivos** `recorridos/programas/Cuenta10.java:22-23,37-49`, `MainWindow.java:451-461`, `GlobalSearchView.java:36-98`.

**Limitación de la evidencia nueva.**

El recorrido invoca los consumidores `onNote`, `onStockItem` y `onRecipe` mediante reflexión, proporcionándoles objetos construidos por el propio recorrido.

Esto demuestra que la navegación y la apertura conservan el elemento seleccionado cuando se ejecuta el consumidor. También detecta la regresión consistente en volver a cerrar incondicionalmente la hoja en el primer `refresh()`.

Sin embargo, no comprueba que:

- La búsqueda real encuentre el elemento en la caché correspondiente.
- La fila presentada invoque el consumidor correcto con el objeto correcto.
- El resultado desaparezca al cambiar de familia.
- El marcado REST de actividad corresponda a la familia esperada durante esas aperturas.

En particular, `Cuenta10` utiliza `showSearchResults("a")` directamente, evitando el umbral de dos caracteres aplicado al campo de búsqueda en `MainWindow.java:104-112`.

**Propuesta mínima.** Mantener las comprobaciones actuales y añadir un recorrido que escriba una consulta válida en `globalSearch`, localice la fila real, la active y verifique el identificador abierto, la familia y las peticiones registradas.

**No impide aprobar.** La protección relevante de `NotesView` está cubierta y la evidencia resulta útil. Su alcance es más reducido que un recorrido completo de búsqueda.

## 2. Dictamen específico de R309

**Cerrado para el defecto original.**

El orden actual en `MainWindow.java:497-521,559-600` es correcto.

| Situación | Resultado del análisis |
|---|---|
| Navegación con animaciones | Se instala la pantalla, se reconoce la novedad y se inicia la consulta. |
| Navegación cancelada durante la salida | Se detiene la transición anterior. No se ejecutan su reconocimiento ni su consulta pendiente. |
| Ida y vuelta rápida | La última transición conservada ejecuta su `onShown()`. R311 cubre las consultas que ya habían comenzado. |
| Animaciones reducidas | `setCenterNow()` instala la pantalla y `onShown.run()` se ejecuta inmediatamente. |
| Cambio de familia durante el fundido | Se retira el centro y la navegación de la nueva familia detiene la transición anterior. |
| Cierre de sesión durante el fundido | Se invalida `visit`, se retira el menú y se detiene la transición. |
| Búsqueda sobre Notas sin estrenar | El primer `refresh()` conserva la hoja abierta. |
| Búsqueda sobre Recetas | `openedFromSearch` conserva la receta aunque no pertenezca a la primera página. |
| Búsqueda sobre Despensa | La primera asignación de `shownFamily` conserva el producto abierto. |

La modificación de `NotesView.java:522-527` es proporcionada. La inicialización de una pantalla se distingue de un cambio posterior de familia y `MainWindow.showMain()` crea nuevas instancias al reconstruir la ventana.

No he encontrado un orden nuevo de navegación que, por aplazar `refresh()` hasta `onShown`, deje instalada permanentemente una de las tres pantallas sin iniciar su consulta.

Tampoco encuentro un intervalo ordinario de renderizado entre la instalación de la pantalla y la ejecución del `refresh()` dentro del mismo callback de JavaFX. Esta conclusión es estática.

La evidencia anterior y posterior resulta consistente con la corrección. Sobre `e435823`, `Cuenta10` registra cinco comprobaciones fallidas relacionadas con R309. Sobre el código revisado, las 18 comprobaciones del recorrido figuran como favorables.

## 3. Revisión del rango completo

### Aislamiento entre cuentas y familias

He revisado la conservación de las protecciones del 4.2 y las modificaciones introducidas en este rango.

| Ámbito | Dictamen |
|---|---|
| Identidad de la estancia | Se conserva `visit` y se invalida al salir. |
| Pantallas de chat, privados, miembros y perfil | Conservan el `scope` capturado al construirse. |
| Cambio de familia | Se retira inmediatamente el contenido anterior y se reconstruyen las pantallas y el menú. |
| Cierre de sesión | Se retiran contenido y menú, se cierran las demás ventanas y se termina la actividad de las vistas correspondientes. |
| Actividad inicial tardía | La respuesta conserva la instancia de `Unseen` para la que fue solicitada. |
| Contadores de pestañas | Se reconstruyen visualmente desde el estado de la estancia actual. |
| Consultas de familias | Se mantienen `familiesAsked`, `familiesShown` y la comprobación de identidad del menú. |
| Conversaciones privadas sustituidas | `shutdown()` desconecta el consumidor del contador anterior, incluso si se vuelve a la misma familia. |
| Mensajes privados ocultos | Se descartan los mensajes en tiempo real cuando la conversación está cerrada y se vuelve a cargar al regresar. |
| Borradores privados | Se conserva la separación por conversación. |
| Cambio de servidor | No he encontrado una regresión nueva en las protecciones existentes. |

No he identificado un cruce nuevo de contenido, credenciales o acciones entre personas o familias causado por las modificaciones revisadas.

**Existe una excepción conocida en los contadores de privados.** `PrivateUnread.java:42-56` incluye las conversaciones cuya familia no ha podido determinarse tras fallar la consulta.

Una conversación perteneciente a otra familia de la misma persona puede, por tanto, incrementar provisionalmente el contador de la familia abierta cuando falla esa identificación.

Es el comportamiento conservador documentado en `HANDOFF.md:23-24` y comprobado expresamente en `PrivateUnreadTest` y en los recorridos R289/H254. La versión anterior sumaba directamente las conversaciones de todas las familias.

No lo reclasifico como bloqueante nuevo. Sí impide afirmar que el aislamiento de los contadores sea absoluto en condiciones de fallo de red. No he encontrado exposición del contenido de esos mensajes por este mecanismo.

### Reservas y correcciones anteriores

| Referencia | Resultado |
|---|---|
| R267 | Se conserva el conocimiento de identificadores anteriores al vaciado mediante `knownBefore`. |
| R268 | La reconstrucción de Ajustes comprueba la pantalla activa y protege la búsqueda. |
| R269 | Una notificación no adelanta el reintento programado. |
| R270 | Se evita volver a pintar una conversación privada oculta. |
| R289 | Clasificación por familia implantada, con la excepción documentada ante fallos de identificación. |
| R294 | Se comprueba la identidad de la cuenta antes de solicitar otra lista tras crear una familia. |
| R297 | Un fallo de recarga no inutiliza por sí solo el selector existente. |
| R298 | La dirección distinta de la predeterminada queda visible. Falta el recorrido específico con parámetro del sistema. |
| R299–R303 | Se mantienen las correcciones y las comprobaciones aportadas. |
| R305 | Una consulta anterior no publica conversaciones desconocidas que siguen pendientes de identificación. |
| R306 | Se oculta el desplegable anterior al sustituir las familias disponibles. |
| R307 | Una navegación cancelada antes de instalar la pantalla conserva la novedad. |
| R309 | Cerrado para el intervalo original. |
| R310 | Corregido en `todo.sh` para los fallos, códigos de salida y cantidades de comprobaciones previstos. |
| H259 | La evidencia aportada respalda que JavaFX cierra el desplegable al sustituir el menú y al salir. |

R295 y R296 permanecen en el sprint 6.2. No he encontrado una modificación del contrato de servidor que justifique cambiar su planificación.

## 4. Registro y sustitución

**Considero correcta la sustitución en el ámbito técnico revisado.**

He comprobado que:

- La tarea anterior figura como `SUSTITUIDA`.
- Su corte es `66f41dced92486214635df80017dd21332668589`.
- La plaza de Codex queda escalada en ronda 3 y conserva el informe correspondiente en el historial.
- La sucesora mantiene nivel H, implementador y base originales.
- Ambas incluyen `CONTINUAR.md`, `DESIGN.md` y `docs/roadmap.md`.
- La sucesora vuelve a exigir las dos revisiones independientes.
- La evidencia identifica expresamente la tarea sustituida.
- El registro no presenta la aprobación anterior como aprobación de la sucesora.

He comparado los 39 archivos del rango con los 34 `owned_paths` de la evidencia. Los cinco restantes corresponden al registro, el relevo y los tres artefactos de validación de la tarea anterior. Son las excepciones de coordinación y evidencia contempladas por el validador.

La ampliación del alcance anterior refleja cambios existentes. La sucesora aporta evidencia nueva sobre el rango completo. No encuentro una omisión adicional de archivos de implementación.

La estructura del registro se ha validado correctamente. La comprobación completa de autoría queda limitada por el entorno, según se detalla a continuación.

## 5. Validación

### Ejecutada personalmente

| Comprobación | Resultado |
|---|---|
| Rango Git `fad0ffb..9b4afd3` | 39 archivos, 2.335 inserciones y 1.804 eliminaciones. |
| Diferencia de escritorio desde `e435823` | Solo `MainWindow.java` y `NotesView.java`. |
| Diferencia entre el commit revisado y `HEAD` | Únicamente coordinación y artefactos de revisión. |
| SHA-256 de `evidencia.json` | Coincide. |
| SHA-256 de la evidencia versionada de la sucesora | Coincide. |
| `git diff --check` | Código de salida 0. |
| Estructura del registro | 32 tareas, sin errores estructurales. |
| Consultas de las tres colas | Ejecutadas. Solo aparece pendiente esta revisión de Codex. |
| Comparación del alcance con el rango | Sin rutas de implementación omitidas. |
| Recuento de `tests.txt` | 337 pruebas, una omitida, cero fallos o errores. |
| Recuento de `despues.txt` | 630 líneas `BIEN`, cero líneas `MAL`. |
| Recuento de mutaciones | 171 descripciones distintas con detección registrada. |
| Revisión OWASP aplicable | Revisión estática de aislamiento, sesión, autorización y tratamiento de respuestas tardías. |

El `HEAD` inspeccionado es `e393429fd87449c12151d91853e9abd00dbdcde6`. Su código de escritorio coincide con el commit solicitado.

### Limitación del validador

El comando de autoría completa se intentó ejecutar y terminó con código 1 por:

```text
EPERM: operation not permitted, mkdtemp
```

El entorno de solo lectura impide crear el directorio temporal utilizado para comprobar fusiones históricas.

Como comprobación complementaria ejecuté las funciones originales del validador tomando `fad0ffb` como inicio del historial analizado. Las dos tareas de este rango no produjeron errores. Las 30 tareas anteriores produjeron 72 diagnósticos al quedar fuera de su historial original.

Esta comprobación parcial no sustituye al `--authorship` completo. No declaro superado el gate de integración.

### Evidencia aportada, examinada sin repetir su ejecución

| Evidencia | Resultado registrado | Alcance |
|---|---|---|
| `tests.txt` | 337 pruebas, una omitida, cero fallos | La omisión pertenece a `TokenVaultTest`. |
| `antes.txt` | Cinco fallos de R309 | Confirma que el recorrido distingue el comportamiento anterior. |
| `despues.txt` | 630 comprobaciones favorables | Ventanas JavaFX con servidor simulado. |
| `Cuenta10` | 18 comprobaciones favorables | Transiciones, aperturas y cierre del desplegable. |
| `mutaciones.txt` | 171/171 detectadas | Incluye las cinco mutaciones específicas nuevas. |
| `modelo.txt` | 300.000 secuencias, cero discrepancias registradas | Reconciliación de mensajes contra el modelo. |
| `scan.txt` | Cero bloqueantes | Semgrep sin hallazgos y tres coincidencias no verificadas de TruffleHog en ejemplos. |

La simulación de chats aporta evidencia sobre reconciliación de mensajes. No demuestra el orden de las consultas de Notas y Despensa ni el aislamiento de todas las transiciones de la ventana.

El lanzador `todo.sh` comprueba ahora el número esperado de comprobaciones, la ausencia de líneas `MAL` y el código de salida por recorrido. La corrección es adecuada para R310. No he repetido el experimento de interrupción deliberada.

### No ejecutada personalmente

- Maven, Gradle, compilación y pruebas de escritorio.
- Recorridos JavaFX y servidor simulado.
- Mutaciones y simulación de mensajes.
- Semgrep y TruffleHog.
- Comprobación completa de autoría y gate de integración.
- Servidor real, instalador y lector de pantalla.
- Servidor fijado mediante parámetro del sistema.

No dispongo del `owasp-compliance-checker` indicado en las preferencias globales. La revisión de seguridad ha sido estática con `owasp-security`. No emito una certificación independiente de cumplimiento OWASP.

## 6. Decisión y seguimiento

**Impiden aprobar:** ninguno de los hallazgos identificados en el rango solicitado.

**Admiten una tarea posterior:**

| Referencia | Severidad | Actuación |
|---|---|---|
| R311 | Media | Descartar respuestas superadas de Notas y Despensa. |
| R312 | Media | Evitar reconocer definitivamente novedades cuando falla la carga inicial. |
| R313 | Baja | Recorrer la búsqueda real y verificar los marcados REST. |

Mantengo los residuos declarados y la planificación de R295 y R296. No reclasifico como regresiones nuevas problemas anteriores que esta tarea no modifica.

**Revisiones pendientes.** Google Antigravity consta como revisada favorablemente con reservas en ronda 1. Queda incorporar este informe de Codex al registro y ejecutar la validación completa de gobernanza en un entorno que permita sus directorios temporales.

No he modificado archivos, realizado commits ni lanzado subagentes. Esta revisión no autoriza la integración en `main`, publicación ni despliegue.

> **[Agente: Codex | Modelo: GPT-6 | Esfuerzo: DESCONOCIDO | Nivel: H]**
