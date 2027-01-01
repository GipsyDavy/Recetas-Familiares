Commit: 76bd06b833b86f5ca5d51130757a34550fe2a880
Evidencia-SHA256: 6bd9905528fa3d9298fa697462370035375dc3f653e124e9aec0419a6be9e1f7
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2027-01-01-chat-expulsion-completa` · Ronda 3 de 3.

**Rango:** `1a029d18c6432788a47cd978f9d4ad8ae4b7751f..76bd06b833b86f5ca5d51130757a34550fe2a880`.

## Dictamen

| Hallazgo | Resultado |
|---|---|
| R440 | Cerrado. La recuperación distingue servidor y usuario. |
| R441 | Cerrado en su escenario original de mensaje nuevo. Persiste una variante de pérdida de texto recogida en R444. |
| R444 | **Alta. Impide aprobar por pérdida de datos.** |
| R445 | Baja. Aplazable. |
| R442, R443 y H343 | Se mantienen como reservas anteriores. |

He reproducido R444 ejecutando en memoria el código de `PendingEdits` del commit revisado. La secuencia completa de interfaz se ha comprobado mediante análisis del código.

## Hallazgo que impide aprobar

### R444 — Alta — El vaciado puede eliminar una edición nueva del mismo mensaje

**Archivos**

- `PendingEdits.java:34-35,46-49,65-67`
- `ChatView.java:652-660,680-691,699-724,831-851`
- `PrivateChatView.java:526-534,554-565,573-599,714-735`
- `MainWindow.java:435-455,489-490`

**Origen.** La eliminación indiscriminada existía en la ronda 2 dentro de esta tarea. La corrección actual protege los mensajes con identificadores nuevos, pero conserva el problema cuando se sustituye una edición pendiente del mismo mensaje.

`emptying()` guarda los identificadores existentes:

```java
Set<String> before = new HashSet<>(edits.keySet());
before.removeIf(messageId -> !edits.get(messageId).chatId().equals(chatId));
return () -> edits.keySet().removeAll(before);
```

Mientras tanto, `keep()` puede sustituir el contenido correspondiente a uno de esos identificadores.

```java
edits.put(messageId, new Edit(chatId, text, where,
        versionOf.applyAsLong(messageId)));
```

La confirmación del vaciado elimina también esa sustitución posterior.

**Escenario concreto**

1. La persona intenta cambiar un mensaje propio de «Pan» a «Pan integral». El guardado falla y queda pendiente.
2. Pulsa «Borrar chat para mí» y confirma.
3. El servidor procesa el vaciado, pero su respuesta tarda varios segundos.
4. Mientras espera, el mensaje continúa visible y permite pulsar «Editar». El primer guardado ya terminó, por lo que `isSaving()` devuelve `false`.
5. La persona vuelve a editar ese mensaje, escribe «Pan integral sin sal» y pulsa Guardar.
6. Esta modificación falla. `PendingEdits` conserva correctamente el texto nuevo y la aplicación anuncia que podrá recuperarlo.
7. Llega la confirmación del vaciado solicitado en el paso 2.
8. `removeAll(before)` elimina «Pan integral sin sal» porque comparte identificador con la edición anterior.
9. El texto desaparece también de `unsentTexts()`. Una expulsión posterior ya no lo recupera y cerrar la aplicación tampoco pregunta por él.

El fallo de edición puede producirse por un error temporal del servidor o por haber superado los 15 minutos permitidos para editar, según `ChatService.java:32,193-195` y `PrivateChatService.java:34,234-236`.

Ambas vistas mantienen disponible la edición durante la espera. El cliente HTTP admite hasta 30 segundos de espera de lectura (`ApiClient.java:48-52`).

**Reproducción ejecutada**

He cargado en JShell el código de `PendingEdits.java` extraído directamente del commit revisado, sin modificar archivos. He utilizado una versión constante del mensaje para aislar el comportamiento del vaciado.

| Pendiente anterior | Edición posterior | Orden de respuestas | Resultado final |
|---|---|---|---|
| Sí | Otro mensaje | Falla edición → vaciado | Conservada |
| Sí | Otro mensaje | Vaciado → falla edición | Conservada |
| Sí | Mismo mensaje | Falla edición → vaciado | **Perdida** |
| Sí | Mismo mensaje | Vaciado → falla edición | **Perdida** |
| No | Mismo mensaje | Falla edición → vaciado | Conservada |

En el tercer caso, `texts()` devolvió `[Chat B]` después del fallo y `[]` después de confirmar el vaciado. `textOr()` devolvió el contenido original.

La segunda edición se había escrito después de autorizar el vaciado. La persona no había confirmado descartar ese texto nuevo.

**Propuesta mínima.** Conservar en la instantánea la identidad de cada instancia de `Edit` pendiente y eliminarla únicamente si sigue siendo la misma instancia al confirmarse el vaciado. También debe garantizarse que el texto posterior pueda copiarse si su mensaje ha quedado oculto.

Como alternativa acotada, impedir que se vuelva a editar un mensaje afectado mientras se confirma el vaciado, recuperando la disponibilidad si la operación falla.

Añadir una prueba con dos llamadas a `keep()` sobre el mismo identificador, separadas por `emptying()`, y comprobar ambos órdenes de respuesta.

**Este hallazgo impide aprobar por pérdida efectiva de texto posterior a la confirmación del usuario.**

## Hallazgo aplazable

### R445 — Baja — El recorrido privado no comprueba la recuperación del contenido al volver a editar

**Archivo:** `.superpowers/revision-72r3/mutaciones/Arnes75.java:71-81`.

**Origen.** Cobertura incorporada en esta ronda.

El recorrido familiar comprueba el contenido pendiente y vuelve a abrir el editor para verificar «Pan integral».

En el privado se comprueba:

```java
check("privado: el de después del vaciado sigue",
      1, fx(() -> w3.unsentTexts()).size());
```

Después se solicita otro vaciado y se comprueba que desaparece el pendiente.

**Escenario.** Una regresión que conservara un único pendiente privado con contenido incorrecto, o que impidiera recuperarlo desde el editor, podría superar esta comprobación.

La mutación que elimina indiscriminadamente los pendientes privados sí resulta detectada. La prueba aporta evidencia válida para esa pérdida concreta.

**Propuesta mínima.** Comprobar el texto exacto del pendiente privado y reabrir el editor antes del segundo vaciado, igual que hace el recorrido familiar.

Puede aplazarse. No he encontrado evidencia de que falle esa recuperación para el mensaje nuevo en la implementación actual.

## Cierre de R440 y R441

### R440 — Cerrado

**Archivos:** `RecetasViewModel.kt:202-205`, `RecetasApp.kt:545-552`, `FamilyChangeScreenTest.kt:1020-1064`.

La identidad utilizada para recuperar el texto incorpora ahora `serverUrlStore.baseUrl` y `myUserId`.

He comprobado que:

- `ServerUrlStore` normaliza la dirección y rechaza espacios.
- `SessionStore.open()` guarda el identificador de usuario junto con los datos de sesión.
- `lost()` exige coincidencia del propietario completo.
- Tanto el diálogo de recuperación como la gestión del aviso de cierre utilizan el resultado filtrado.

La prueba nueva utiliza el mismo identificador en otro servidor, restaura el estado, simula el acceso y comprueba la ausencia del texto y del aviso. También comprueba que se ha alcanzado la pantalla principal.

La mutación que vuelve a utilizar únicamente el identificador provoca el fallo de esa prueba concreta.

**Conclusión.** La prueba demuestra el escenario solicitado dentro del entorno simulado de Compose. H343 permanece como mejora de limpieza del estado retenido, sin exposición acreditada a otra persona.

### R441 — Cerrado en el escenario original

**Archivos:** `PendingEdits.java:46-49`, `PendingEditsTest.java:77-95`, `ChatView.java:836-849`, `PrivateChatView.java:720-733`.

La instantánea se obtiene antes de lanzar la petición. Al recibir una respuesta satisfactoria, se eliminan únicamente los identificadores capturados de esa conversación.

La prueba unitaria verifica que una edición posterior de otro mensaje sobrevive al vaciado. También se mantiene la separación entre conversaciones.

El arnés retiene la respuesta HTTP después de aplicar el vaciado simulado, incorpora un mensaje mediante la ruta de recepción en tiempo real y provoca un fallo de edición.

Las mutaciones que recuperan el borrado indiscriminado fallan en ambos chats.

Mi reproducción independiente confirma que el mensaje nuevo conserva su edición en los dos órdenes de respuesta.

**Conclusión.** El escenario original está corregido. La protección sigue siendo insuficiente para distinguir intentos sucesivos sobre un mismo mensaje, como demuestra R444.

## Reservas anteriores

Se mantienen para después de publicar, sin reabrir su revisión.

| Referencia | Severidad | Reserva |
|---|---|---|
| R442 | Baja | Recuperación de una edición privada obsoleta al cambiar de conversación. |
| R443 | Baja | Actualización visual tardía de la identidad en mensajes privados ya dibujados. |
| H343 | Baja | Permanencia en memoria del estado recuperado de otra cuenta, aunque quede oculto. |

## Validación ejecutada

**Comprobaciones propias**

- Existencia del commit y correspondencia con el registro.
- SHA-256 de `evidencia.json` y del archivo de evidencia oficial. Ambas huellas coinciden con la solicitada.
- Cotejo de `diff-tarea.patch` y `diff-correccion.patch` con los respectivos diffs de Git, normalizando los saltos de línea. Coincidencia exacta en las 26 rutas declaradas.
- Comprobación de que el commit posterior al revisado solo modifica el registro, el relevo y la evidencia.
- `git diff --check` sobre el código afectado, sin errores.
- Consulta de las tres colas de revisión con Node 24.
- Inspección de las correcciones, sus dependencias directas, las pruebas y las mutaciones relacionadas.
- Ejecución en memoria de cinco secuencias sobre `PendingEdits` mediante JShell.
- Comprobación final del árbol de trabajo, sin modificaciones.

**Evidencia aportada y contrastada**

| Comprobación | Resultado |
|---|---|
| Android | 859 pruebas, 0 omitidas, 0 fallos |
| Escritorio | 369 pruebas, 1 omitida, 0 fallos |
| `FamilyChangeScreenTest` | 45 pruebas |
| `PendingEditsTest` | 8 pruebas |
| Mutaciones de esta ronda | 9/9 detectadas |
| Recorridos específicos | 121 comprobaciones correctas |
| Recorridos generales | 650 comprobaciones correctas en la pasada individual |
| Semgrep | 0 hallazgos |
| TruffleHog | 3 coincidencias no verificadas en ejemplos conocidos, 0 bloqueantes |

He recalculado los totales de pruebas y recorridos desde los archivos aportados. La prueba omitida corresponde a `TokenVaultTest`.

Las cinco incidencias temporales de la primera pasada general constan en el relevo. No he comprobado independientemente su causa.

## Validación no ejecutada

- Gradle, Maven, compilaciones completas, suites, mutaciones, arneses JavaFX y escáneres de seguridad.
- Reproducción completa de R444 con ventana JavaFX y servidor simulado. La reproducción ejecutada cubre su componente de estado.
- `--authorship` y `--gate`, cuyo recorrido del historial requiere crear un directorio temporal incompatible con la restricción de solo lectura.
- `owasp-compliance-checker`, no disponible en esta sesión. Se ha realizado revisión manual con `owasp-security`, sin declarar certificación OWASP.
- Expulsión en servidor real, teléfono físico, Android 15 o posterior, TalkBack, versión de publicación e instalador.

No he modificado archivos, realizado commits ni lanzado subagentes.

## Cierre

**Únicamente R444 impide aprobar el rango completo.** R445, R442, R443 y H343 pueden aplazarse.

Se ha agotado la tercera ronda de Codex. Conforme a la gobernanza, corresponde escalar la decisión prevista para una revisión desfavorable en ronda 3.

**Revisión pendiente:** Google Antigravity, ronda 3, ámbito de diseño y riesgo según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
