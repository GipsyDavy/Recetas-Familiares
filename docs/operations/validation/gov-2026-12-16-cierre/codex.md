Commit: 353243070f7c1be9f08d417a811d19d5b80b625a
Evidencia-SHA256: 089b1bcf88b239ad20289d3da893a9fffc8d2ed83d683a48b75329ccee59a466
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.2-sol, esfuerzo high]

## Estado de los cuatro hallazgos de la ronda 3

1. **Alta · Clasificación H · Resuelto para las cuatro rutas señaladas.** Verifiqué que `RecipeService.java` del backend, `ApiClient.java` y `AuthRepository.java` de Desktop y `ApiClient.kt` de iOS se clasifican como H. Siguen fuera otras rutas críticas concretas, detalladas abajo.
2. **Alta · Alcance ligado a la evidencia · Resuelto para la evidencia ordinaria.** Cambiar `base_commit`, `owned_paths` o el conjunto de tareas absorbidas, incluidas las indirectas, invalida el JSON anterior. Los informes ordinarios quedan ligados a la huella de la evidencia, así que también deben renovarse. La excepción `risk_accepted` conserva un hueco distinto.
3. **Media · Maven y Gradle sin recuento · Residual documentado y aceptable para esta entrega.** Un perfil de producto puede devolver código 0 sin ejecutar pruebas. La evidencia de esta tarea usa el perfil de gobernanza, que exige un recuento positivo y cero omisiones.
4. **Baja · Saltos de ronda y reapertura de la escalada · Resuelto para los casos reportados.** El historial rechaza empezar después de la ronda 1, saltar números y volver a `REVISADA` desde una escalada de ronda 3. La sucesión abre rondas nuevas bajo otro identificador y tiene el límite de autorización descrito abajo.

## Hallazgos nuevos

- [Severidad: Alta] `scripts/agents/governance/validate-review-ledger.mjs:399`, `:464` y `:527` — **`risk_accepted` permite aprobar una H con un solo informe independiente acreditado.** `exhausted` conserva únicamente la tarea y el titular. El historial puede dar por agotada una plaza a partir de estados escritos en el ledger sin comprobar que la tercera ronda tuvo un informe versionado y atribuible al revisor. Tras la escalada, la plaza sale del bucle que comprueba informes. Además, el agotamiento sigue contando aunque se renueve la evidencia por cambios de código o de alcance. La prueba de `governance.test.mjs:1119` comprueba el rechazo sin una revisión favorable y admite el caso positivo sin exigir un informe de tercera ronda para la plaza escalada. **Propuesta mínima** — Comprobar el informe desfavorable de ronda 3 en el historial, con su autoría, commit y huella. Ligar la aceptación a la evidencia y al alcance aprobados, y exigir una decisión nueva si cambian. La orden del usuario sigue siendo una comprobación humana.
- [Severidad: Alta] `scripts/agents/governance/risk-surfaces.mjs:8` — **El filtro sigue excluyendo archivos que ya contienen controles siempre H.** Verifiqué que devuelve `false` para `AppContainer.kt` de Android, que configura la URL, los interceptores y la renovación de tokens desde la línea 50, y para `Repositories.kt` de Android, que limpia los datos locales al cambiar de usuario desde la línea 127. También devuelve `false` para `RecipeRepository.java` de Desktop, que sube y borra fotos con peticiones autenticadas desde las líneas 185 y 218. Un cambio en esos bloques puede pasar como `Task: M` sin evidencia ni revisión H. **Propuesta mínima** — Añadir esas tres rutas por nombre exacto y comprobar que el validador rechaza `Task: M` cuando las toca. La revisión humana sigue cubriendo cambios cuyo riesgo dependa del contenido.
- [Severidad: Media] `scripts/agents/governance/validate-review-ledger.mjs:426` y `:512` — **La autorización para reiniciar rondas mediante una sucesora queda como control humano.** `AGENTS.md:136` exige la orden del usuario y el ledger de esta tarea deja constancia de ella en la línea 78. El validador comprueba el corte, la base, el ámbito y el nivel H, pero admite la sustitución tras una escalada aunque falte esa constancia. La sucesora sigue necesitando evidencia y revisiones nuevas. **Propuesta mínima** — Exigir una referencia a la orden al registrar una sustitución posterior a la escalada, fijar el destino junto con `end_commit` y documentar que el gate comprueba la constancia, cuya autenticidad verifica el usuario antes de integrar.

## Validación ejecutada

- Revisé el rango asignado `eeea02e..3532430` y las correcciones `5ef42ca..3532430`. `git diff --check` devolvió **0** en ambos rangos.
- Recalculé el SHA-256 del JSON de evidencia. Coincide con la cabecera y el artefacto apunta a `3532430`. El JSON registra **56 pruebas aprobadas** en la ejecución del implementador.
- Con Node `24.24.0` pasaron **47 de 47** pruebas del subconjunto de solo lectura, incluidas las de alcance, clasificación, rondas y `risk_accepted`.
- En `68b1d42`, `--authorship` devolvió **0** y `--gate` devolvió **1** porque `gov-2026-12-16-cierre` sigue en `VALIDADA`. Entre el commit revisado y ese `HEAD` solo cambian el registro, el relevo y el JSON de evidencia.

## Validación no ejecutada

Excluí nueve casos que usan archivos temporales o lanzan PowerShell. Quedaron sin verificar la suite completa en esta sesión, la integración con un merge real, GitHub Actions, el ruleset remoto y las suites de producto. No ejecuté `pilot.mjs`, Semgrep ni TruffleHog. La revisión se realizó en solo lectura, sin cambios de archivos, commits, rama ni push.

---
Canal: plugin de Codex en Claude Code (subagente codex:codex-rescue, solo lectura). Texto literal del informe; lo commitea Claude Code en nombre de Codex. Claude Code verificó el segundo hallazgo Alta: el clasificador devuelve false para AppContainer.kt y Repositories.kt de Android y RecipeRepository.java de Desktop.