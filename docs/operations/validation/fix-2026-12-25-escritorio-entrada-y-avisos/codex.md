Commit: 6bc5fb92bd616c162f39007b12618c789cb33345
Evidencia-SHA256: 6974e6ef6aa39a496efb8edb8df48ab030026c9b492c922e7f8e61086c998f75
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-25-escritorio-entrada-y-avisos`  
**Ronda:** 3 de 3.  
**Ámbito:** escritorio, correcciones de R285–R288 y efectos derivados.

## 1. Decisión

R285 queda corregido en los escenarios identificados en la ronda anterior. También quedan corregidos R286/H246 y R288 en su comportamiento funcional.

He encontrado **dos impedimentos para aprobar**.

- R290. La modificación que implementa R288 está fuera del alcance declarado de la tarea. He confirmado el rechazo mediante la función del propio validador.
- R291. Una excepción inesperada durante el cierre de sesión puede dejar permanentemente instalada la nueva pantalla de espera, sin posibilidad de volver a entrar desde la ventana.

R292 y R293 pueden resolverse posteriormente.

## 2. Hallazgos

### R290 — Bloqueante — Una modificación de R288 queda fuera del alcance y de los parches de revisión

**Archivos afectados**

- `.agents/review-ledger.yaml:1072-1106`
- `ui/UpdateNotificationService.java:73-107`
- `.superpowers/revision-57/evidencia.json:6-40`
- `scripts/agents/governance/validate-review-ledger.mjs:293,336,418`

**Escenario concreto**

El commit revisado modifica cinco archivos de escritorio respecto a `607c785`. El parche de corrección contiene cuatro.

El rango completo modifica 35 archivos de escritorio. El parche completo contiene 34.

En ambos casos falta exactamente la misma ruta.

```text
desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/UpdateNotificationService.java
```

Esta ruta tampoco figura en `owned_paths` del registro ni en el alcance de `evidencia.json`.

He recuperado directamente de Git la modificación omitida y he revisado la implementación de `checkNow` y `answer`.

Después he ejecutado en memoria `parseLedger` y `commitErrors`, importadas del validador del proyecto, utilizando el registro de `HEAD`, los trailers, el padre y los archivos reales del commit revisado.

Resultado literal:

```text
commit 6bc5fb92bd: ruta fuera del alcance de fix-2026-12-25-escritorio-entrada-y-avisos: desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/UpdateNotificationService.java
```

La huella suministrada es correcta. El problema es el alcance que acredita esa evidencia.

La suite de escritorio pudo compilar y probar el archivo pese a su ausencia en `owned_paths`. No cuestiono por ello los resultados de Maven.

**Origen.** Introducido en esta ronda al modificar `UpdateNotificationService`.

**Propuesta mínima.** Incorporar la ruta al alcance registrado, regenerar la evidencia y los dos parches incluyendo el archivo, y verificar la autoría completa antes de considerar integrable la tarea.

No requiere ningún cambio de servidor ni de contrato de la API.

### R291 — Alta — El cierre de sesión puede dejar la ventana permanentemente en «Cerrando sesión…»

**Archivos afectados**

- `ui/MainWindow.java:923-942`
- `data/repository/AuthRepository.java:79-86`
- `api/ApiClient.java:91-96,241-250,339-350`

**Escenario concreto**

1. La persona pulsa «Cerrar sesión».
2. `doLogout()` pone `visit` a `null`, retira el menú, cierra las demás ventanas e instala la pantalla de espera.
3. La solicitud de salida necesita renovar el token. La renovación recibe una respuesta HTTP satisfactoria cuyo cuerpo está vacío o contiene JSON malformado.
4. La deserialización puede producir una excepción de ejecución distinta de `ApiException`. Por ejemplo, una respuesta vacía puede dejar `authResp` a `null` antes de acceder a `authResp.accessToken()`.
5. `AuthRepository.logout()` limpia la sesión mediante su `finally`, pero únicamente captura `ApiException`.
6. La excepción se propaga al hilo virtual de `doLogout()`.
7. Ese hilo termina antes de ejecutar el `Platform.runLater` que debía instalar la entrada.

La sesión local puede estar ya borrada. La pantalla permanece esperando, sin menú y con los atajos desactivados. Para recuperar la entrada habrá que cerrar y volver a abrir la aplicación.

El mismo problema puede producirse si la respuesta satisfactoria del propio logout contiene un cuerpo que `gson.fromJson` no consigue interpretar.

Una desconexión ordinaria, traducida a `ApiException`, sí está contemplada. El problema requiere una excepción que escape de ese tratamiento.

**Origen.** La propagación de excepciones inesperadas ya era posible en `607c785`. La pantalla de espera sin salida y la retirada inmediata de todos los controles son consecuencias nuevas de esta ronda.

**Propuesta mínima.** Garantizar desde `doLogout()` que se programa la finalización de la salida mediante un `finally`, conservando la comprobación de identidad `root.getCenter() == leaving`. Registrar de manera segura la excepción inesperada sin mostrar datos técnicos al usuario.

Conviene mantener la separación entre la limpieza local y el resultado de la petición remota.

**Regresión necesaria.** Forzar una respuesta de renovación vacía o malformada durante la salida. Comprobar que se limpia la sesión, aparece la entrada y una finalización antigua sigue sin sustituir una estancia posterior.

**Validación del hallazgo.** Análisis estático del flujo de excepciones. No he reproducido dinámicamente este escenario.

### R292 — Media — Una lista de familias aplazada puede prevalecer sobre otra más reciente

**Aplazable.**

**Archivos afectados**

- `ui/MainWindow.java:270-295,434-487,491-524`
- `core/AppSession.java:103-105,127-133`
- `recorridos/Cuenta4.java:43-44`

**Escenario concreto**

1. La sesión conserva la familia A y hay un formulario abierto.
2. Una consulta devuelve B como alternativa porque A ya no figura entre las familias.
3. `showFamilyChoices()` aplaza la aplicación de B hasta que se cierre el formulario.
4. Otra consulta del mismo selector y de la misma estancia recibe información posterior. Por ejemplo, A vuelve a aparecer como válida y B deja de estar disponible.
5. La segunda respuesta puede aplicarse inmediatamente porque conserva A.
6. Al cerrar el formulario se ejecuta la primera respuesta aplazada. Siguen coincidiendo `visit`, el selector y la identidad de la cuenta.
7. Se selecciona B utilizando información que la segunda respuesta ya había contradicho.

También pueden quedar dos cambios aplazados. El primero que reconstruya la ventana sustituirá el selector y provocará que se descarte el segundo.

`AppSession.isCurrent(scope)` comprueba la identidad de la cuenta. Su contrato permite expresamente que haya cambiado la familia. Tampoco existe una generación de consulta que invalide una respuesta aplazada anterior.

El recorrido de R287 devuelve una lista constante y provoca posteriormente un fallo de red. Demuestra la recuperación solicitada en ese caso, pero no la precedencia entre dos listas incompatibles.

**Origen.** Las consultas concurrentes eran posibles anteriormente. La reutilización directa de la lista aplazada introduce esta forma concreta de reaplicar información obsoleta. Antes, el cierre del diálogo provocaba una consulta nueva.

No he demostrado una lectura autorizada por el servidor de datos de una familia ajena. El riesgo comprobado está en la selección local y en el rol instalado.

**Propuesta mínima.** Asociar las consultas del selector a un contador o identificador de generación. Invalidar una aplicación aplazada cuando ya se haya aceptado una respuesta posterior para ese selector. Mantener la recuperación sin segunda consulta cuando no existe información posterior que la contradiga.

### R293 — Baja — Tres programas de recorridos todavía pueden terminar correctamente después de una excepción

**Aplazable.**

**Archivos afectados**

- `recorridos/Cuenta.java:74-75`
- `recorridos/Cuenta2.java:78-79`
- `recorridos/Vida.java:191-192`
- `recorridos/Vida.java:23`
- `recorridos/mutaciones.mjs:119-123`

**Escenario concreto**

Una excepción inesperada interrumpe el recorrido antes de las últimas comprobaciones. El programa captura `Throwable`, imprime la excepción y termina mediante `System.exit(0)`.

Además, en la función compartida `check`, una discrepancia solo termina inmediatamente con código distinto de cero cuando está activada la propiedad `primero`. En la ejecución ordinaria se imprime `MAL` y se continúa.

`Cuenta3.java:51-52` y `Cuenta4.java:47-48` sí contienen el tratamiento nuevo para las excepciones que impiden terminar.

Los resultados aportados son favorables y no he encontrado líneas `MAL` en los registros posteriores. Sin embargo, la afirmación de que todos los programas devuelven un código distinto de cero si no llegan al final todavía no se cumple.

**Origen.** Anterior a esta ronda en los tres programas señalados. La corrección del tratamiento de excepciones se ha aplicado parcialmente.

**Propuesta mínima.** Aplicar el mismo tratamiento de `Cuenta4` a los programas restantes y acumular los fallos de comprobación para devolver un código distinto de cero al terminar, incluso cuando se quieran ejecutar todas las comprobaciones.

## 3. Contraste de las correcciones anteriores

| Hallazgo | Resultado | Evidencia y límites |
|---|---|---|
| R285 | Corregido en el escenario original | Retirada inmediata de pantalla y menú, invalidación de `visit`, cierre de ventanas y protección de la finalización. Queda R291. |
| R286 / H246 | Corregido | `ChatRepository.java:79-83` vacía la presencia y el test parte de una presencia no vacía. |
| R287 | Corregido para el fallo de la segunda consulta | Se reutiliza la lista recibida. Queda R292 para respuestas contradictorias. |
| R288 | Corregido funcionalmente | `UpdateNotificationService.answer()` comprueba la estancia en JavaFX antes de responder o abrir el aviso. Queda R290 sobre su registro. |
| R289 | Aplazamiento razonable | Consta expresamente en `HANDOFF.md:72`. No condiciono la aprobación a modificar la bandeja. |

### Cierre de ventanas

He revisado `MainWindow.closeOtherWindows()` y los usos relevantes de los diálogos de miembros, perfil, recetas, chat, cocina y avisos.

- Se recorre una copia de las ventanas, lo que evita modificar directamente la colección que se está iterando.
- La ventana principal se excluye por identidad.
- El cierre programático de las ventanas revisadas no ejecuta por sí mismo los botones de aceptación.
- Los diálogos de edición y confirmación examinados requieren un resultado o una selección favorable para iniciar la operación.
- El modo cocina detiene su reloj al ocultarse.
- Los cambios de familia pendientes vuelven a comprobar la estancia después de cerrarse el diálogo.
- Una respuesta de borrado perteneciente a otra estancia queda descartada por `showLoginFrom`.

No he encontrado otro recorrido concreto que acepte automáticamente una edición al ocultar estas ventanas.

La función también cierra avisos públicos de actualización. Este efecto está declarado y resulta aceptable para el alcance actual.

### Sincronización, rol y edición de recetas

Las comprobaciones nuevas de `visit` evitan que las respuestas identificadas en la ronda anterior reconstruyan la ventana durante una salida ordinaria.

La comprobación de `getScene() == null` en `RecipeDetailView.java:924` evita acceder a la ventana desde una vista retirada. Esta última corrección está verificada por inspección estática y carece del recorrido específico declarado por el implementador.

## 4. Validación ejecutada

He efectuado las siguientes comprobaciones en solo lectura.

| Comprobación | Resultado |
|---|---|
| Commit revisado frente al `HEAD` disponible | El escritorio coincide. Los cambios posteriores corresponden a coordinación y evidencia. |
| SHA-256 de `evidencia.json` | Coincide con la huella solicitada, la copia versionada y el registro. |
| Base y commit de la evidencia | Coinciden con el encargo. |
| Comparación del parche de corrección con Git | 4 de 5 archivos. Falta R290. |
| Comparación del parche completo con Git | 34 de 35 archivos de escritorio. Falta R290. |
| `commitErrors` del validador sobre el commit real | Rechazo confirmado por ruta fuera del alcance. |
| Consultas `--pending` de los tres agentes | Ejecutadas con Node 24.24.0. |
| `tests.txt` | 45 entradas de suites que suman 316 pruebas, una omitida, cero fallos y cero errores. |
| `recorridos/antes.txt` | 13 comprobaciones favorables y 15 desfavorables. |
| `recorridos/despues.txt` | 410 comprobaciones favorables y ninguna línea `MAL`. |
| `recorridos/vistas.txt` | 68 comprobaciones favorables y ninguna línea `MAL`. |
| `recorridos/mutaciones.mjs` y `mutaciones.txt` | 93 definiciones y 93 identificadores distintos registrados como detectados. Ningún identificador definido ausente. |
| `recorridos/modelo.txt` | Declara 300 000 secuencias y cero discrepancias. |
| `scan.txt` | Semgrep sin hallazgos. TruffleHog con tres URI de prueba no verificadas y ningún bloqueante registrado. |

Los recuentos anteriores proceden de la inspección y el contraste de los archivos aportados. No equivalen a una ejecución independiente de las suites.

Los recorridos utilizan ventanas JavaFX reales, transparentes y desplazadas fuera de pantalla, junto con un servidor simulado. Son evidencia útil de comportamiento programático. No acreditan una inspección visual manual.

## 5. Validación no ejecutada

- Maven, Gradle y compilación, por instrucción expresa.
- Recorridos JavaFX, mutaciones y servidor modelo.
- Reproducción dinámica de R291 y R292.
- Servidor real e instalador.
- Semgrep y TruffleHog independientes.
- Validación completa `--authorship` y `--gate`. He ejecutado directamente la comprobación de autoría aplicable al commit que confirma R290.
- `owasp-compliance-checker`, no disponible en esta sesión. He aplicado `owasp-security` al análisis de aislamiento y gestión de sesión. No emito una certificación OWASP.

No he modificado archivos, realizado commits ni lanzado subagentes.

## 6. Cierre de la ronda 3

**Impiden aprobar R290 y R291.** R292 y R293 pueden quedar registrados para trabajo posterior.

No condiciono la aprobación a resolver R267–R270, R289 ni los residuos anteriores expresamente delimitados en el encargo.

Al tratarse de la tercera ronda, corresponde aplicar el procedimiento de intervención humana previsto en `AGENTS.md` cuando se registre este veredicto. No procede abrir automáticamente una cuarta ronda.

**Revisión pendiente:** Google Antigravity, ronda 3, ámbito de diseño, riesgo y aislamiento, según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
