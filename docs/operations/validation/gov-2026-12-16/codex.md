Commit: 5ef42caa25c71bbc44e510a224a714218ffa3aea
Evidencia-SHA256: 21609e48bb6cb2481a17a79501ab233ae6129ff8322b27c13a939d13cc6955ba
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.2-sol, esfuerzo high]

## Estado de los seis hallazgos de la ronda 2

1. **Comprobación antes del merge — Resuelto.** `--gate` valida el historial y falla si queda alguna tarea sin aprobar. El workflow lo invoca en las PR hacia `main`. Su obligatoriedad depende del ruleset, cuyo estado queda sin verificar.
2. **Configuración de servidor de los clientes — Resuelto para las rutas señaladas.** Verifiqué que `ServerConfig`, `ServerUrlStore` y las dos variantes de `ServerUrlPreference` se clasifican como H. El primer hallazgo nuevo identifica otros archivos de conexión y sesión que siguen fuera de la clasificación.
3. **Rutas H heredadas sin perfil — Resuelto.** `checkEvidence` comprueba todo `base_commit..validated_commit` dentro del ámbito, incluidos los cambios heredados. Una ruta no documental de una H exige un perfil que la cubra.
4. **Cambios de build fuera de `owned_paths` — Resuelto para los insumos declarados.** El validador comprueba los `inputs` de cada perfil hasta el commit de aprobación. La prueba de regresión confirma que un cambio en `desktop/pom.xml` caduca la evidencia de una tarea acotada a `desktop/src`.
5. **Identidad de plaza, rondas y escalada — Resuelto para los dos casos reportados.** El historial impide retirar o cambiar al titular, y admite escalar una tercera ronda resuelta sin abrir una cuarta. Queda una reserva sobre las transiciones descrita abajo.
6. **Escritura de `merge-tree` en el almacén de Git — Resuelto por inspección estática.** El cálculo usa un almacén temporal y distingue el código 1 por conflicto de los demás errores. La prueba de integración correspondiente quedó sin ejecutar por la restricción de escritura temporal.

## Hallazgos nuevos

- [Severidad: Alta] `scripts/agents/governance/risk-surfaces.mjs:5` y `scripts/agents/governance/validate-review-ledger.mjs:296` — El filtro deja fuera archivos que ya implementan controles siempre H. Verifiqué que devuelve `false` para `RecipeService.java`, que comprueba membresía y filtra por familia en la línea 60, y para `network/ApiClient.kt` de iOS, que gestiona tokens y su renovación desde la línea 56. Un cambio en esos controles puede entrar como `Task: M` sin registro, evidencia ni revisiones, incluso con `--gate`. **Propuesta mínima:** añadir al clasificador estas rutas y las de `ApiClient.java` y `AuthRepository.java` de Desktop, también verificadas, y cubrirlas con pruebas negativas de `Task: M`. Mantener la revisión humana para cambios de riesgo semántico que el clasificador no pueda determinar por ruta.
- [Severidad: Alta] `scripts/agents/governance/validate-review-ledger.mjs:320` y `scripts/agents/governance/validate-review-ledger.mjs:485` — Los informes vinculan el commit y el JSON de evidencia, pero el alcance queda congelado solo al aprobar. Una H ya revisada puede ampliar `owned_paths`, adelantar `base_commit` y absorber otra H del mismo implementador cuyos cambios ya estaban en el árbol validado. Si ambas usan el mismo perfil, la huella y los dos informes siguen siendo válidos para el gate, aunque las revisiones se encargaron sobre un tramo que excluía el cambio heredado. **Propuesta mínima:** vincular la evidencia al alcance efectivo, incluido `base_commit`, `owned_paths` y la cadena de sustituciones, y exigir evidencia y revisiones nuevas cuando cambie ese alcance.
- [Severidad: Media] `scripts/agents/governance/validate-review-ledger.mjs:331` y `scripts/agents/governance/pilot.mjs:32` — En Backend, Desktop y Android basta con que el comando devuelva código 0. Un resultado sin pruebas ejecutadas puede acreditarse como evidencia válida. **Propuesta mínima:** registrar y comprobar el total de pruebas ejecutadas a partir de los informes de Maven o Gradle.
- [Severidad: Baja] `scripts/agents/governance/validate-review-ledger.mjs:495` — La transición admite volver de la escalada de ronda 3 a `REVISADA` si se recuperan el mismo veredicto y commit. También acepta saltos de ronda. Recuperar un veredicto desfavorable sigue bloqueando la aprobación. **Propuesta mínima:** exigir rondas consecutivas y conservar la escalada de una tercera ronda desfavorable como estado terminal de la plaza.

## Validación ejecutada

- Revisé el rango `eeea02e..5ef42ca` en el ámbito asignado y las correcciones desde `4ce69e8`. `git diff --check` terminó con código 0.
- Recalculé el SHA-256 del JSON versionado en `ee76553`. Coincide con la cabecera del informe y el JSON apunta a `5ef42ca`. El artefacto registra 50 pruebas aprobadas en la ejecución del implementador.
- Con Node `24.24.0`, el subconjunto de solo lectura pasó **41 de 41** pruebas. En el primer intento, el filtro no excluyó nueve casos. Ocho quedaron bloqueados al intentar crear directorios temporales y uno al intentar arrancar `pwsh`. Repetí con exclusión explícita.
- Sobre `ee76553`, `--authorship` devolvió **0** y `--gate` devolvió **1** por `gov-2026-12-16` en `VALIDADA`. Entre ese `HEAD` y el commit revisado solo cambian el registro, el relevo y el JSON de evidencia.

## Validación no ejecutada

Quedaron sin verificar la suite completa, la comprobación de un merge real, GitHub Actions, el ruleset remoto y las suites de producto. No ejecuté `pilot.mjs`. La revisión no modificó archivos, commits ni ramas.

Los dos hallazgos de severidad alta afectan a la cobertura de revisión exigida para cambios H. Al ser la tercera ronda, corresponde escalar la decisión al usuario.

---
Canal: plugin de Codex en Claude Code (subagente codex:codex-rescue, solo lectura). Texto literal del informe; lo commitea Claude Code en nombre de Codex. Claude Code verificó el primer hallazgo Alta: el clasificador devuelve false para RecipeService.java, ApiClient.java y AuthRepository.java de Desktop y ApiClient.kt de iOS.