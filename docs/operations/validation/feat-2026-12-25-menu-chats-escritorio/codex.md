Commit: e435823ae5be45f6e1c431d57ba2bc5e529a546f
Evidencia-SHA256: 2f32c86d3e483b3d93076c0f870b71dad69ac1ae8c58c0fea7104db381d3600d
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: GPT-6 | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `feat-2026-12-25-menu-chats-escritorio` · Ronda 3 de 3.

**Ningún hallazgo bloqueante en el ámbito revisado.** R305 y R306 quedan resueltos. R307 corrige el escenario denunciado, aunque introduce una condición de carrera distinta, documentada en R309. R308 queda resuelto.

Las dos reservas siguientes pueden trasladarse a una tarea posterior.

## 1. Hallazgos

### R309 — Media — Una novedad recibida durante el fundido puede darse por vista sin aparecer en los datos

**Archivos** `MainWindow.java:278-295,497-515,554-579`, `NotesView.java:528-546`, `ChatRepository.java:145-163`.

**Introducido por la corrección de R307 en esta ronda.**

El marcado de la sección como vista se ha trasladado correctamente a `onShown()`. Sin embargo, la petición de actualización de los datos sigue iniciándose inmediatamente después de programar la transición.

Esto deja un intervalo entre la consulta de los datos y el reconocimiento de la actividad.

**Escenario concreto**

1. Ana está en otra pantalla y selecciona Notas con las animaciones activadas.
2. Comienza el fundido de salida de 180 ms.
3. `notesView.refresh()` solicita las notas y obtiene una lista que todavía no contiene una nota nueva.
4. Otro miembro crea una nota.
5. Antes de finalizar el fundido, llega el aviso de actividad `NOTE`. El repositorio registra la novedad.
6. Finaliza el fundido y `onShown()` ejecuta `seen("notes", "NOTE")`.
7. `markSectionSeenLocally()` elimina la novedad y se solicita el marcado en el servidor.
8. La pantalla muestra la lista obtenida en el paso 3, sin la nota nueva y sin indicación de que falta algo.

El servidor confirma la última actividad disponible mediante `FamilyActivityService.java:91-93` y `UserSectionLastSeenRepository.java:38-44`. Por tanto, si el marcado REST tiene éxito, tampoco está garantizado que la novedad reaparezca al volver a entrar.

El mismo orden es aplicable a Recetas y Despensa.

En `408b80b` el marcado local precedía a la petición de actualización. Un aviso recibido después de esa petición permanecía pendiente. La corrección actual abre este intervalo adicional.

**Propuesta mínima.** Coordinar el inicio de la actualización y el marcado con la instalación efectiva de la pantalla. Como primera medida, ejecutar también `refresh()` dentro de `onShown()`, inmediatamente después del marcado, conservando el comportamiento de las aperturas desde la búsqueda. Si se necesita una garantía más fuerte, conservar los avisos posteriores al comienzo de la carga mediante una generación de actividad por sección.

Añadir un recorrido que fuerce el orden anterior, comprobando tanto los datos visibles como el indicador y la petición de marcado.

**No impide aprobar.** Puede perderse una indicación de actividad, pero no se elimina la nota almacenada ni se vulnera el aislamiento familiar. La ventana temporal es acotada y el contenido puede recuperarse actualizando.

### R310 — Baja — El lanzador agregado puede terminar correctamente con recorridos incompletos

**Archivos** `.superpowers/revision-61r3/recorridos/lanzadores/todo.sh:2-4`, `lanzadores/vida3.sh:3-4`, `programas/Vida.java:251-252`.

**Limitación del paquete de validación. No afecta al código distribuido del escritorio.**

Los lanzadores paralelos esperan a que terminen los procesos y resumen sus salidas, pero no comprueban individualmente sus códigos de terminación ni exigen el número esperado de comprobaciones.

Además, `Vida.java` captura una excepción al final del recorrido, imprime su traza y termina con `System.exit(0)`.

**Escenario concreto**

1. Se ejecuta `todo.sh`.
2. Una de las partes de Vida termina antes de completar sus comprobaciones, por excepción o por tiempo agotado.
3. El agregador cuenta las líneas `BIEN` que alcanzaron a escribirse.
4. Los restantes recorridos terminan correctamente.
5. El lanzador puede finalizar con código satisfactorio pese a faltar parte de la ejecución.

La salida reducida permite detectar algunos de estos problemas mediante inspección manual. No garantiza que una automatización los rechace.

**Propuesta mínima.** Recoger el resultado de cada proceso, hacer que Vida termine con error ante cualquier excepción y exigir que cada recorrido produzca su señal de finalización o su número esperado de comprobaciones.

**No impide aprobar.** En esta entrega he comprobado que los doce grupos aportados suman efectivamente las 612 comprobaciones declaradas. No he encontrado evidencia de una ejecución truncada.

## 2. Dictamen de R305 a R308

| Hallazgo | Dictamen | Fundamentación |
|---|---|---|
| R305 | **Cerrado** | Las conversaciones pendientes de identificación quedan fuera del total. Una lista anterior ya no adelanta su publicación. |
| R306 | **Cerrado** | El selector conserva el desplegable vigente y lo cierra al aceptar otra lista, incluida una vacía. |
| R307 | **Cerrado para el escenario original** | Una navegación cancelada antes de instalar la pantalla conserva la novedad. R309 recoge una condición distinta. |
| R308 | **Cerrado** | El paquete contiene `partir.mjs`, los lanzadores y las fuentes necesarias para dividir Vida. |

### R305 — Contadores de privados

He revisado conjuntamente `PrivateUnread`, `ConversationsView` y la publicación de contadores en `MainWindow`.

La separación entre conversaciones propias, ajenas y pendientes cuya identificación ha fallado corrige el problema de la ronda anterior.

He comprobado estáticamente los siguientes órdenes de llegada.

- Una lista solicitada antes del aviso termina mientras continúa pendiente su identificación.
- Una conversación propia conocida recibe mensajes mientras se identifica otra.
- Una consulta falla después de que otra haya clasificado correctamente la conversación.
- Una lista posterior aclara una conversación cuya identificación había fallado.
- Una consulta termina después de retirar la pantalla y volver a la misma familia.

`ConversationsView.shutdown()` desactiva el destinatario anterior del contador. La comprobación de ámbito y la sustitución del destinatario siguen protegiendo la nueva pantalla.

**Reserva ya conocida y aceptada en el encargo.** Si falla la identificación, `unresolved` permite contar provisionalmente mensajes que podrían corresponder a otra familia de la misma persona. El comportamiento está documentado y probado. No he encontrado una vía nueva que publique esos mensajes antes del fallo mediante el escenario de R305.

### R306 — Selector de familias

`SideMenu.java:156-178` cierra el desplegable anterior antes de construir el siguiente. El cierre también se ejecuta cuando desaparecen todas las familias.

`Cuenta9.java:40-42` comprueba el desplegable real, su desaparición y las opciones de la nueva apertura.

No he identificado un recorrido ordinario que permita seleccionar desde la interfaz una opción retirada después de esta sustitución.

### R307 — Novedades

La actualización inmediata de las pestañas se mantiene en `navigateTo()`, por lo que la corrección no revierte R299.

El marcado local y REST se realizan desde `seen()`. Si se cancela la transición antes de instalar la pantalla, no se ejecuta ese reconocimiento.

`Cuenta9.java:43-44` reproduce correctamente el escenario original. No cubre el aviso recibido entre la consulta de datos y la instalación de la pantalla, motivo de R309.

### R308 — Reproducción de recorridos

He comprobado la presencia y sintaxis de `partir.mjs`, así como los puntos de división que busca dentro de `Vida.java`.

Continúan siendo necesarias las adaptaciones de rutas locales documentadas en `LEEME.txt`. El programa ausente en la ronda anterior ya está incluido.

## 3. Otros puntos solicitados

| Punto | Resultado |
|---|---|
| H257 | Corregido. `MainWindow.java:787-795` asigna título y resumen al texto accesible y lo limpia al reutilizar una celda vacía. |
| H258 | Corregido para el texto accesible. `SideMenu.java:110-113` incluye el estado deshabilitado entre las dependencias del enlace. |
| R298 | La inspección de `LoginView.java:89-104` confirma que el servidor fijado por parámetro utiliza la misma comparación con la dirección predeterminada y deja el campo sin edición. Sigue sin recorrido específico. |
| R295 y R296 | Fuera del alcance de esta ronda. Permanecen para el sprint 6.2. |

No he identificado una regresión nueva de aislamiento entre cuentas, familias o visitas anteriores atribuible a las correcciones examinadas.

## 4. Valoración de las pruebas y recorridos

### Comparación antes y después

He recontado las comprobaciones de `Cuenta9` en los archivos aportados.

| Resultado | Sobre `408b80b` | Sobre `e435823` |
|---|---:|---:|
| Comprobaciones satisfactorias | 7 | 16 |
| Comprobaciones fallidas | 9 | 0 |
| Total | 16 | 16 |

Las nueve diferencias corresponden a los problemas que se pretendía corregir. Las siete comprobaciones que ya funcionaban sirven como controles de regresión.

### Cobertura de los escenarios

| Área | Qué demuestra la evidencia | Qué queda sin demostrar |
|---|---|---|
| R305 | Orden de respuestas, conversación propia y ajena, publicación inmediata de las conocidas. | Todas las intercalaciones posibles de red. |
| R306 | Cierre del desplegable, sustitución de opciones y lista vacía. | Ejecución con todas las combinaciones de diálogos y cambios de pertenencia. |
| R307 | Cancelación antes de instalar la vista y apagado al abrirla. | R309 y comprobación explícita de las peticiones REST de marcado. |
| H257 y H258 | Valores de las propiedades accesibles de JavaFX. | Lectura efectiva mediante tecnología de asistencia real. |
| R308 | Disponibilidad del programa de división y sus fuentes. | Ejecución completa desde una máquina limpia. |

Los recorridos utilizan la ventana JavaFX real con servidor simulado. Constituyen evidencia útil de integración de la interfaz. Las 612 líneas satisfactorias son **612 comprobaciones**, no necesariamente 612 recorridos independientes.

### Mutaciones y modelo

- `mutaciones.txt` contiene 166 detecciones registradas.
- `mut61.mjs ver` confirma 166 mutaciones aplicables y cero no aplicables.
- Las mutaciones nuevas incluyen el adelanto del contador, la espera indebida de mensajes propios, el selector abierto, el marcado anticipado, los errores de accesibilidad y la resolución tardía de conversaciones.
- `modelo.txt` registra 300 000 secuencias y cero discrepancias.

La simulación aporta evidencia sobre la reconciliación de mensajes. No verifica la coordinación temporal del selector ni el reconocimiento de actividad de R309.

El resultado de las mutaciones acredita la detección de los errores concretos introducidos en ese catálogo. No demuestra ausencia de otros defectos.

## 5. Validación ejecutada personalmente

| Comprobación | Resultado |
|---|---|
| SHA-256 de `evidencia.json` | Coincide |
| SHA-256 de la evidencia versionada | Coincide |
| Commit y base declarados en la evidencia | Coinciden |
| `diff-tarea.patch` frente a Git | Coincide |
| `diff-correccion.patch` frente a Git | Coincide |
| Rutas declaradas frente al rango del escritorio | 30 de 30 coincidentes |
| Diferencias del escritorio entre el commit revisado y `HEAD` | Ninguna |
| `git diff --check` del escritorio | Sin incidencias |
| Consultas de las tres colas con Node 24 | Ejecutadas |
| Sintaxis de `partir.mjs`, `mut61.mjs`, `m59tab.mjs` y `m8tab.mjs` | Correcta |
| `node mut61.mjs ver` | 166 aplicables, 0 no aplicables |
| Recuento de `tests.txt` | 337 pruebas, 1 omitida, 0 fallos, 0 errores |
| Recuento de `despues.txt` | 612 satisfactorias, 0 fallidas |
| Recuento de `mutaciones.txt` | 166 detecciones |
| Revisión estática de aislamiento mediante `owasp-security` | Sin nuevos bloqueantes identificados |

El `HEAD` consultado es `8f7624e6a8a3584200d2988e6adc1989b7c8115f`. Sus diferencias respecto al commit revisado afectan exclusivamente al registro, al relevo y a la evidencia de validación.

### Evidencia aportada por el implementador

La evidencia registra la ejecución de Maven con código de salida cero.

`scan.txt` informa de cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a URI de ejemplo. Ningún hallazgo bloqueante registrado.

He inspeccionado y contrastado estos resultados. No he repetido su ejecución.

### Validación no ejecutada personalmente

- Maven, Gradle y compilación.
- Suite Java y recorridos JavaFX.
- Ejecución de las 166 mutaciones.
- Simulación de las 300 000 secuencias.
- Reproducción dinámica de R309.
- Semgrep y TruffleHog.
- Servidor real, instalador y lector de pantalla real.
- Validadores `--authorship` y `--gate`.
- Comprobación automatizada `/owasp`, no disponible en esta sesión.

No declaro cumplimiento OWASP general.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 6. Decisión final

**Impide aprobar:** ningún hallazgo dentro del alcance revisado.

**Puede pasar a una tarea posterior:**

- **R309 — Media.** Evitar reconocer novedades posteriores a la consulta de datos durante el fundido.
- **R310 — Baja.** Hacer que los lanzadores agregados detecten automáticamente ejecuciones incompletas.

R295 y R296 conservan su planificación anterior. Los demás residuos declarados en el encargo no se reclasifican en esta revisión.

**Revisión pendiente:** Google Antigravity, ronda 3, en su ámbito de diseño, accesibilidad y aislamiento, según el registro consultado.

Mi dictamen es favorable con las reservas indicadas. No constituye por sí solo la aprobación global de la tarea H ni una autorización de integración.
