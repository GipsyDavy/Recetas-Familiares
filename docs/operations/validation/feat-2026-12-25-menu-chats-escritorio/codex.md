Commit: 408b80b29a783ebef6de7bfbb2bfa193d10f0859
Evidencia-SHA256: 17af9f15151d3386e36bc77086b5c38f8a38104e9c233c7c26ec1752c8b6a748
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: GPT-6 | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea** `feat-2026-12-25-menu-chats-escritorio` · Ronda 2 de 3.

**Impiden aprobar R305 y R306.** He identificado dos órdenes de ejecución que permiten presentar información de otra familia o conservar opciones de una lista sustituida. R307 y R308 admiten corrección posterior.

Los escenarios nuevos proceden del análisis estático. No los he ejecutado personalmente en JavaFX.

## Hallazgos

### R305 — Alta — Una lista de privados anterior puede publicar avisos de otra familia mientras se identifica una conversación

**Archivos** `ConversationsView.java:108-122,203-229`, `ui/state/PrivateUnread.java:19-24,33-45`.

**Introducido por la corrección de H254 en esta ronda**, sobre el mecanismo de clasificación incorporado para R289.

`loadList()` conserva las conversaciones conocidas al iniciar la petición. Al terminar, llama a `listed(known, conversations)`, que publica inmediatamente el total actual.

El problema es que `PrivateUnread.total()` incluye todas las conversaciones que todavía no se han clasificado como ajenas, incluso las que llegaron después de solicitar esa lista.

**Escenario**

1. Ana está en la familia A y abre Privados. La lista L1 queda pendiente. Todavía no hay avisos.
2. Llega un mensaje privado de la familia B. Su conversación es desconocida.
3. `updateUnread()` guarda el mensaje y solicita una segunda lista L2 para identificarlo.
4. Termina L1 correctamente mientras L2 continúa pendiente.
5. `listed()` recibe un conjunto `known` vacío. Por tanto, no clasifica la conversación de B.
6. `announceUnread()` publica el total actual. Aparece un mensaje pendiente en Familia y en Privados de A.
7. Cuando termina L2 correctamente, desaparece el aviso.

No hace falta que falle la red. Basta con que las dos respuestas lleguen en ese orden.

La publicación puede durar hasta que termine la segunda consulta. No he identificado exposición del contenido del mensaje por este mecanismo.

Es distinto del comportamiento conservador aceptado cuando falla la identificación por problemas de red. Aquí se publica el contador antes de conocer el resultado de esa identificación.

**Propuesta mínima.** Distinguir las conversaciones pendientes de identificación de aquellas cuya identificación ha fallado. Publicar las propias conocidas y aplicar la excepción conservadora únicamente a las que hayan fallado. Una respuesta anterior no debe adelantar la publicación de conversaciones desconocidas posteriores.

Añadir un recorrido con L1 y L2 retenidas independientemente, comprobando el menú y la pestaña después de liberar L1 y antes de liberar L2. Repetirlo con una conversación propia para comprobar que finalmente se anuncia.

### R306 — Alta — El selector desplegado conserva familias de una lista sustituida

**Archivos** `SideMenu.java:155-176`, `MainWindow.java:377-390,409-420`, `AppSession.java:138-144`.

**Introducido por el nuevo selector de esta tarea. R301 queda cerrado parcialmente.**

Cada ejecución de `showFamilies()` crea un `ContextMenu` nuevo y sustituye la acción del botón. El menú que ya estuviera desplegado no se guarda, se cierra ni se invalida explícitamente.

Además, las acciones de sus elementos conservan los objetos `FamilyResponse` de la lista antigua.

**Escenario**

1. El selector contiene las familias A, B y C. Está activa A.
2. Se inicia una recarga de familias y se retiene su respuesta.
3. El usuario despliega el selector.
4. La respuesta nueva devuelve únicamente A y C porque B ya no pertenece a la cuenta.
5. `showFamilies()` instala otro menú con A y C. El botón sigue habilitado.
6. El menú anterior desplegado conserva la opción B y su acción.
7. Si se selecciona B, se llama a `switchActiveFamily()` con el objeto antiguo.

`AppSession.switchFamily()` comprueba la identidad de la sesión, pero no la pertenencia del identificador recibido a la última lista aceptada.

El mismo defecto de invalidación afecta a una respuesta vacía, aunque en ese caso se deshabilite el botón.

El riesgo acreditado es presentar opciones obsoletas y aceptar localmente un cambio basado en información sustituida. No afirmo que el servidor permita consultar datos de una familia cuya pertenencia haya sido revocada.

**Propuesta mínima.** Mantener el `ContextMenu` vigente como campo de `SideMenu`, cerrar el anterior antes de sustituirlo e invalidar las acciones que ya no correspondan a la lista vigente. También puede reutilizarse un único menú actualizando sus elementos.

Añadir dos recorridos con el selector realmente desplegado durante la recarga:

- A, B y C pasan a A y C.
- A y B pasan a lista vacía.

Comprobar que desaparecen las opciones antiguas y que no pueden provocar un cambio de familia.

### R307 — Media — Una navegación interrumpida da por vista una novedad que nunca llegó a mostrarse

**Archivo** `MainWindow.java:472-496,502-505,514-516,554-582,590-595`, `ui/state/Unseen.java:29-31,70-73`.

**Comportamiento anterior en el marcado REST, ampliado por la nueva gestión de novedades iniciales.**

`navigateTo()` ejecuta `unseen.opened(view)` y `markSectionSeen()` antes de que termine el fundido de salida de la pantalla anterior.

**Escenario**

1. Hay una novedad inicial en Notas.
2. El usuario selecciona Notas con las animaciones activadas.
3. Antes de que terminen los 180 ms del fundido de salida, selecciona otra pantalla.
4. `stopCenterTransition()` cancela la transición anterior.
5. Notas nunca ocupa el centro de la ventana.
6. La novedad ya se ha eliminado localmente y se ha solicitado al servidor que la marque como vista.

También sucede si la actividad inicial llega después de esa navegación interrumpida. `opened` ya contiene `notes` y la novedad queda descartada.

El propio tratamiento del chat utiliza `onShown` para evitar este problema.

**Propuesta mínima.** Trasladar el marcado de Recetas, Despensa y Notas al callback `onShown` que ya admite `setCenterWithFade()`. Mantener la actualización inmediata de las pestañas necesaria para R299.

Añadir un recorrido que interrumpa la transición antes de instalar la vista y compruebe que se conserva la novedad.

Puede tratarse posteriormente porque el marcado anticipado ya existía antes de esta tarea. Conviene corregirlo junto con las novedades iniciales.

### R308 — Baja — Falta el programa que divide los recorridos de Vida

**Archivos** `.superpowers/revision-61r2/recorridos/lanzadores/todo.sh:2`, `lanzadores/vida3.sh:2-3`, `lanzadores/vida-1.sh:3`, `LEEME.txt:1-6`.

**Limitación de la evidencia entregada. R304 mejora sustancialmente, pero la reproducción completa sigue incompleta.**

`todo.sh` ejecuta `vida3.sh`. Este último necesita:

```text
/c/tmp/w4-arnes/partir.mjs
```

Ese programa no está en el paquete entregado. Tampoco están las tres carpetas de fuentes ya divididas que utilizan `vida-1.sh`, `vida-2.sh` y `vida-3.sh`.

El aviso del LEEME sobre las rutas locales es correcto, pero cambiar las rutas no proporciona el programa ausente.

Sí están `Vida.java`, `MemPrefs.java` y el lanzador individual `vida.sh`, lo que permite preparar una ejecución sin dividir. Por ello, considero que la gravedad ha disminuido respecto a R304.

**Propuesta mínima.** Incluir `partir.mjs` o documentar un lanzador completo que ejecute directamente `Vida.java` sin la división externa.

No cuestiono por este motivo los resultados registrados de los recorridos.

## Dictamen de R298 a R304

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R298 | Cerrado | `LoginView.java:89-105` muestra el destino personalizado desde el principio. El enlace desaparece al mostrarlo y la configuración impuesta queda en solo lectura. |
| R299 | Cerrado | `MainWindow.java:487-489` actualiza las pestañas incluso cuando se reutilizan sus botones. |
| R300 | Cerrado | `ConversationsView.java:243-248` invalida el listener antiguo. La respuesta retenida ya no puede publicar su contador al regresar a A. |
| R301 | Parcialmente cerrado | Se procesa correctamente la lista vacía, se respeta la numeración y se limpia el tamaño. Persiste el selector previamente desplegado descrito en R306. |
| R302 | Cerrado para el escenario original | `Unseen` separa la actividad inicial y la recibida en directo. La respuesta inicial se aplica a la instancia que la solicitó. R307 describe otro orden de navegación. |
| R303 | Cerrado | `MainWindow.java:354-358` exige que la petición coincida con `familiesShown`. Una respuesta antigua no sobrescribe el recuento nuevo. |
| R304 | Parcialmente cerrado | Los tres módulos son sintácticamente válidos, sus imports son relativos y las 157 mutaciones resultan aplicables. R308 limita la reproducción del conjunto de recorridos. |

No he encontrado otro mecanismo introducido por la corrección de R298 que permita ocultar el destino personalizado al iniciar sesión o crear una cuenta.

## Valoración de las pruebas y los recorridos

### Evidencia vinculada al commit

He comprobado que:

- La huella SHA-256 de `evidencia.json` coincide exactamente con la solicitada.
- El commit, la base y las 30 rutas de escritorio coinciden con la evidencia y con el registro.
- `diff-tarea.patch` coincide línea por línea con el diff de escritorio entre `fad0ffb` y `408b80b`.
- `diff-correccion.patch` coincide línea por línea con el diff de escritorio entre `3ea63fd` y `408b80b`.
- No hay diferencias de escritorio entre `408b80b` y `HEAD`.
- El registro mantiene la tarea en `VALIDADA`, con ambas revisiones pendientes en ronda 2.

### Pruebas y resultados aportados

| Evidencia | Resultado contrastado | Alcance |
|---|---|---|
| `tests.txt` | 336 pruebas, 1 omitida, 0 fallos o errores | La suma de los resultados individuales coincide. La omitida pertenece a `TokenVaultTest`. |
| `antes.txt` | 29 comprobaciones fallidas registradas | Documenta regresiones anteriores a las correcciones. |
| `despues.txt` | 596 líneas `BIEN`, ninguna `MAL` | Coincide con los subtotales de los once bloques. |
| `mutaciones.txt` | 157 detecciones distintas | Todas incluyen una comprobación concreta que falló. |
| `modelo.txt` | 300 000 secuencias, 0 incorrectas | Resultado aportado del modelo de `ChatLog`. |
| `scan.txt` | Semgrep sin hallazgos y TruffleHog con tres coincidencias no verificadas | Ningún bloqueante registrado. |

Los 596 resultados son **comprobaciones de los recorridos**, no 596 escenarios independientes. La ventana utilizada es la implementación real de `MainWindow`, con servidor simulado y llamadas de prueba que incluyen reflexión y eventos inyectados.

### Cobertura de Cuenta8

`recorridos/programas/Cuenta8.java:34-66` proporciona evidencia relevante sobre las correcciones de esta ronda.

- **R298.** Comprueba visibilidad, dirección personalizada y desaparición del enlace. No he encontrado una comprobación específica equivalente del campo fijado por parámetro y su propiedad `editable`.
- **R299.** Comprueba el texto efectivo de la pestaña después de cambiar de persona y de familia, con actividad inicial retenida.
- **R300.** Comprueba A → B → A tanto con respuesta satisfactoria como fallida. Es una mejora significativa respecto a la ronda anterior.
- **R301.** Comprueba el botón, nombre, tamaño y rechazo de una lista antigua. Falta el selector previamente desplegado.
- **R302.** Comprueba la coexistencia de novedades iniciales y en directo, la apertura anterior a la respuesta y el regreso a la familia inicial. Falta la navegación cancelada.
- **R303.** Comprueba expresamente que cuatro miembros no sobrescriben un recuento posterior de cinco.
- **H254.** Comprueba la recuperación después de un fallo de red. No cubre la publicación prematura descrita en R305.

Las pruebas unitarias de `PrivateUnread` y `Unseen` son coherentes con sus respectivos modelos. No demuestran por sí solas el orden de publicación entre dos peticiones concurrentes y la interfaz.

Las 300 000 secuencias de `Sim.java` aportan evidencia sobre el historial de mensajes y su reconciliación. No validan el selector de familias ni la coordinación entre `PrivateUnread`, `ConversationsView` y `MainWindow`.

## Validación ejecutada personalmente

| Comprobación | Resultado |
|---|---|
| Huella SHA-256 de la evidencia | Coincide |
| Comparación de ambos parches con Git | Coinciden |
| Comparación de rutas declaradas y modificadas | Coinciden |
| `git diff --check` del escritorio | Sin incidencias |
| Consultas de las tres colas | Ejecutadas |
| `node --check` de `m59tab.mjs` | Correcto |
| `node --check` de `m8tab.mjs` | Correcto |
| `node --check` de `mut61.mjs` | Correcto |
| `node mut61.mjs ver` | 157 errores previstos, 0 no aplicables |
| Recuento de pruebas, recorridos y mutaciones | Coincide con los totales aportados |
| Validador `--authorship` | Bloqueado por el entorno de solo lectura al intentar crear un directorio temporal |

La comprobación de autoría terminó con `EPERM` en `mkdtemp` para `recetas-merge-tree`. No constituye un veredicto desfavorable sobre el registro, pero tampoco puedo declararla superada.

### Validación no ejecutada

- Maven, Gradle y compilación.
- Suite Java y recorridos JavaFX.
- Ejecución de las 157 mutaciones.
- Simulación de las 300 000 secuencias.
- Semgrep y TruffleHog.
- Servidor real, instalador y lector de pantalla real.
- Comprobación OWASP automatizada mediante `/owasp`, no disponible en esta sesión.

He aplicado revisión estática con `owasp-security` al aislamiento familiar y al destino de las credenciales. No declaro un cumplimiento OWASP general.

No he modificado archivos, realizado commits ni lanzado subagentes.

## Condiciones para aprobar

**Antes de la ronda 3 deben resolverse:**

1. **R305.** Evitar que una lista anterior publique avisos de conversaciones posteriores todavía pendientes de identificación.
2. **R306.** Invalidar las opciones de un selector desplegado cuando se acepta una lista nueva.

Ambos necesitan recorridos que reproduzcan el orden concreto de los acontecimientos.

**Pueden quedar para una tarea posterior:**

- R307, marcado anticipado durante una transición cancelada.
- R308, dependencia ausente del lanzador de recorridos.

R295 y R296 permanecen fuera del alcance de esta revisión, conforme a la planificación del sprint 6.2.

**Revisiones pendientes:** Google Antigravity, ronda 2, según el registro consultado. Codex necesitará revisar la evidencia actualizada en ronda 3 tras las correcciones.

> **[Agente: Codex | Modelo: GPT-6 | Esfuerzo: DESCONOCIDO | Nivel: H]**

**Cierre:** cambios requeridos por R305 y R306. No recomiendo integrar este commit todavía.
