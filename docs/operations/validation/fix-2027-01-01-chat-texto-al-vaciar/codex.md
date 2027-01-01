Commit: b610033548b6964639c7794a8bccdd51c2ec3ccb
Evidencia-SHA256: 7dd5e896569c1e4577f0a4322a48a3c28923d2fe3e7ebd0ac18681e268fb6424
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2027-01-01-chat-texto-al-vaciar` · Ronda 1 de 3.

**Rango:** `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..b610033548b6964639c7794a8bccdd51c2ec3ccb`.

## Dictamen

**R444 queda cerrado en los dos chats de escritorio.** No he encontrado ningún escenario reproducible introducido por la corrección que impida aprobar conforme al criterio acordado.

| Hallazgo | Resultado |
|---|---|
| R444 | Cerrado en familiar y privados. |
| R445 | Cerrado. Se comprueba el contenido exacto y su recuperación. |
| R446 | Baja. Precisión de una mutación. Aplazable. |
| R447 | Baja. Segunda confirmación de vaciado sin efecto. Aplazable. |
| R442, R443 y H343 | Reservas anteriores que se mantienen. |

**Bloqueantes abiertos por esta revisión: 0.**

## Comprobación de R444

### Chat familiar

`ChatView.java:648-695,835-865`  
`PendingEdits.java:43-64`

He seguido la secuencia que provocaba la pérdida de texto en la ronda anterior.

1. Falla una edición y queda pendiente.
2. La persona confirma el vaciado.
3. `emptying(scope.familyId())` registra el vaciado antes de lanzar la petición.
4. Mientras espera, intentar editar el mismo mensaje o uno nuevo encuentra `isEmptying()` y termina antes de construir el editor.
5. Si el servidor confirma, `emptied()` elimina los pendientes de ese chat y libera la marca.
6. Si falla, `notEmptied()` libera la marca y conserva los pendientes.

La edición posterior que provocaba R444 ya no puede introducirse durante la espera.

En la respuesta favorable existe una salida anticipada por `closed` antes de liberar la marca. He comprobado `ChatView.java:287-306`. Esa vista se ha cerrado definitivamente, limpia sus pendientes y se sustituye por otra con su propio `PendingEdits`. La marca antigua no bloquea la vista nueva.

### Chats privados

`PrivateChatView.java:522-569,718-749`

La protección es equivalente y utiliza el identificador de conversación.

Es especialmente relevante que `pendingEdits.emptied(targetConversation)` se ejecute **antes** de comprobar si la conversación visible sigue siendo la misma.

Por tanto, si se vacía A, se cambia a B y llega la respuesta de A:

- Se libera la marca de A.
- Se eliminan únicamente los pendientes de A.
- Los pendientes de B permanecen.
- El historial visible de B no se vacía.
- Al regresar a A se puede volver a editar.

El camino de error también conserva el identificador original y libera su marca.

### Órdenes de ejecución adicionales

| Escenario | Resultado del análisis |
|---|---|
| Dos solicitudes de vaciado simultáneas del mismo chat | La segunda no genera otra petición. |
| Vaciado de A y edición de B | Permitida. |
| Llega un mensaje nuevo durante el vaciado | Su edición espera igualmente. |
| Falla el vaciado | Se recupera la posibilidad de editar y se conserva el pendiente vigente. |
| Falla un guardado iniciado antes del vaciado confirmado | No recupera un pendiente que la persona ya autorizó descartar. |
| Cambio de familia o cierre definitivo de la vista | La marca pertenece a la instancia anterior. |

Los cambios de estado se realizan en el hilo de JavaFX. Los dos diálogos utilizan `showAndWait()` y no he encontrado otra entrada de interfaz que permita introducir una edición saltándose la comprobación.

**Matiz sobre los tiempos de espera.** `ApiClient.java:44-52` configura límites de conexión y lectura. No configura un plazo máximo global mediante `callTimeout`. Por ello, no se puede afirmar que toda operación termine necesariamente en 30 segundos. No he identificado un escenario realista de bloqueo permanente atribuible a esta corrección.

## Hallazgos nuevos, aplazables

### R446 — Baja — Una mutación no aísla el bloqueo de las demás conversaciones

**Archivos**

- `.superpowers/revision-73/mutaciones/escritorio.mjs:75,90-91`
- `.superpowers/revision-73/mutaciones/resultados.txt:70`
- `.superpowers/revision-73/mutaciones/Arnes75.java:50-51,82-85`

**Origen.** Mutación incorporada para esta corrección.

La mutación `11 privado bloquea los demás` sustituye la condición por:

```java
pendingEdits.isEmptying(conversationId) || true
```

Esto impide cualquier edición privada, incluso cuando no se está vaciando ninguna conversación.

**Escenario comprobado en la evidencia**

1. El recorrido intenta guardar una edición privada ordinaria.
2. La condición mutada impide abrir el editor.
3. No se produce la segunda petición de guardado esperada.
4. El resultado registra `privado: tampoco: null 1 (esperado null 2)`.
5. La mutación queda contabilizada como detectada antes del escenario específico de vaciar A y editar B.

El resultado **12/12 detectadas es correcto**, pero esta mutación concreta aporta una demostración menos específica de lo que indica su nombre.

El recorrido sin mutar sí comprueba que se puede editar otra conversación y que su texto pendiente sobrevive al vaciado de la primera.

**Propuesta mínima.** Sustituir esa mutación por otra que haga global el bloqueo únicamente mientras exista algún vaciado en curso. Comprobar que falla precisamente `privado: en otra conversación sí`.

No impide aprobar.

### R447 — Baja — Se puede confirmar un segundo vaciado que después se ignora sin aviso

**Archivos**

- `ChatView.java:149-151,820-841`
- `PrivateChatView.java:135-138,700-725`

**Origen.** Consecuencia nueva de impedir solicitudes duplicadas. La disponibilidad del menú durante la petición ya existía.

**Escenario**

1. La persona confirma «Borrar chat para mí».
2. La primera petición tarda en responder.
3. Vuelve a utilizar la misma opción del menú.
4. Aparece otra confirmación y pulsa aceptar.
5. `emptying()` devuelve `false` y `doClear()` termina silenciosamente.

La protección frente a duplicados funciona correctamente. La segunda confirmación resulta innecesaria y puede hacer creer que se ha solicitado otro vaciado.

**Propuesta mínima.** Comprobar `isEmptying()` antes de mostrar la confirmación e informar de que el borrado ya está en curso. Mantener la comprobación actual en `doClear()`.

No he encontrado pérdida de texto ni bloqueo permanente por este comportamiento. Puede corregirse después de publicar.

## Evaluación de las pruebas nuevas

### R445 — Cerrado

`Arnes75.java:82-86`

He comprobado que el recorrido privado ahora verifica:

- La imposibilidad de volver a editar el mismo mensaje durante el vaciado.
- La imposibilidad de editar uno nuevo durante esa espera.
- El aviso mostrado.
- La posibilidad de editar otra conversación.
- La conservación del pendiente de esa otra conversación.
- El contenido exacto de `Pan integral` después de finalizar el vaciado.
- La recuperación de `Pan integral` en el editor tras fallar otro vaciado con HTTP 503.

Estas comprobaciones responden a la carencia señalada en R445.

### Alcance real de la evidencia

`PendingEditsTest.java:76-103` comprueba la separación por conversación, la exclusión de solicitudes duplicadas, la liberación tras éxito y error y la conservación del texto cuando falla.

`Arnes75.java:71-86` complementa las pruebas unitarias con los diálogos JavaFX y el servidor simulado.

Existe una limitación que conviene conservar en la interpretación de los resultados. El arnés utiliza reflexión para invocar `doClear()`, abrir determinados editores y cambiar directamente `conversationId`. Comprueba la lógica y los diálogos correspondientes, pero no reproduce íntegramente la navegación manual por los menús y la selección de conversaciones.

La modalidad de los diálogos y las rutas reales de entrada se han contrastado mediante lectura del código.

## Validación ejecutada personalmente

- Verificación del commit revisado y del rango solicitado.
- Comparación de `diff-tarea.patch` con el diff de Git de las 26 rutas declaradas en la evidencia. Coinciden.
- Comparación de `diff-correccion.patch` con el diff desde `76bd06b` sobre las rutas declaradas. Coinciden.
- Confirmación de que desde la ronda anterior solo cambian cuatro archivos de código y pruebas, todos de escritorio.
- Cálculo independiente del SHA-256 de `evidencia.json` y del archivo de evidencia registrado en el repositorio. Ambos coinciden con la huella solicitada.
- `git diff --check` sobre Android y escritorio, código de salida 0.
- Lectura de las revisiones anteriores, implementación, pruebas unitarias, arnés, mutaciones y resultados.
- Consulta de las tres colas de revisión con Node 24.
- Revisión manual de concurrencia, aislamiento de conversaciones, ciclo de vida de las vistas y tratamiento de errores con los criterios aplicables de `owasp-security` y `vibesec`.

El checkout está en `9345fa83`, posterior al commit revisado. He comprobado que la diferencia posterior se limita al registro, relevo y evidencia de validación. El análisis del código se ha realizado sobre `b610033`.

### Evidencia aportada y contrastada

| Validación | Resultado registrado |
|---|---|
| Android | 859 pruebas, 0 omitidas, 0 fallos |
| Escritorio | 369 pruebas, 1 omitida, 0 fallos |
| `PendingEditsTest` | 8 pruebas, 0 fallos |
| Mutaciones del vaciado | 12/12 detectadas, con la reserva R446 |
| Recorridos específicos | 132 comprobaciones favorables |
| Recorridos generales simultáneos | 649/650 |
| Repetición aislada de `cuenta10` | 5/5 recorridos completos, 18/18 cada uno |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 URI de ejemplo no verificadas, 0 bloqueantes |

El fallo registrado de R309 no corresponde al flujo modificado. Las cinco repeticiones aisladas favorables respaldan que sea un problema de temporización, aunque no demuestran por sí solas su causa.

## Validación no ejecutada

- No he ejecutado Gradle, Maven, compilaciones, arneses JavaFX, mutaciones ni escáneres. Los resultados anteriores proceden de la evidencia aportada.
- `validate-review-ledger.mjs --authorship` no pudo terminar porque el entorno de solo lectura rechazó la creación de su directorio temporal con `EPERM`.
- No he ejecutado `--gate`.
- `owasp-compliance-checker` no está disponible. No se declara una certificación OWASP.
- Sin pruebas propias contra el servidor real, teléfono físico, Android 15 o posterior, TalkBack, versión de publicación ni instalador.

No he modificado archivos, realizado commits ni lanzado subagentes.

## Cierre

**Apruebo con reservas el rango completo solicitado.** R444 y R445 quedan cerrados. R446 y R447 pueden incorporarse a la lista posterior a la publicación junto con R442, R443 y H343.

No solicito otra ronda por estas reservas.

**Revisión pendiente:** Google Antigravity, ronda 1 de `fix-2027-01-01-chat-texto-al-vaciar`, según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
