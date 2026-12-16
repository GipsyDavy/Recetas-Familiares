# Revisión de Codex · gov-2026-12-16 · ronda 2

Commit: 4ce69e85ddca7f93b9381756e1f330d00cf19546
Evidencia-SHA256: 7573afdeb849a721913fc95b5448a0cda94703af16bf689c29fb6fc3f3f6c9c0
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.2-sol, esfuerzo high]

Revisión de `gov-2026-12-16`, ronda 2, tramo `eeea02e..4ce69e8`. Quedan bloqueantes en la comprobación previa a la integración, la clasificación de cambios de conexión y la vigencia de la evidencia.

## Hallazgos de la ronda 1

| Hallazgo | Estado en la ronda 2 |
|---|---|
| Autoría de informes y escritura desde otra tarea | **Resuelto.** La ruta fija la tarea y el agente del informe. Los commits con un `Task` ajeno o un `Agent` incorrecto se rechazan. La evidencia queda atribuida al implementador. |
| Sucesora que podía dejar fuera código heredado | **Resuelto para el alcance de revisión.** Se exige que la sucesora cubra las rutas heredadas y parta de una base igual o anterior. Una H requiere una sucesora H. Si cambia el implementador, se exige `inherited_review` y un revisor ajeno a la cadena. La cobertura de los perfiles de evidencia heredados tiene un hueco distinto, detallado abajo. |
| Desplazamiento de `end_commit` | **Resuelto.** El historial fija el primer corte y el validador exige que descienda de `base_commit`. |
| Titulares duplicados y atribución histórica al suplente actual | **Resuelto.** Se comprueba por separado la unicidad de titulares y revisores efectivos. Los informes históricos se atribuyen por ruta, con independencia del suplente actual. |
| Reapertura en la misma ronda y `requested_by` ausente | **Parcialmente resuelto.** Se exige un `requested_by` válido y se detecta la reapertura del mismo titular tras un veredicto, incluso a través de una escalada. Quedan pendientes el cambio de asignación y la escalada al agotar la tercera ronda. |
| Archivos sin seguimiento ocultos por configuración de Git | **Resuelto.** El piloto pide `--untracked-files=all` al comprobar el árbol antes y después de las suites. |
| Pruebas de aprobación, atribución, corte y tercera ronda | **Resuelto para los casos solicitados.** Hay un caso positivo con dos informes, casos negativos de autoría y tarea ajena, y pruebas del corte y de la reapertura en la tercera ronda. |

## Hallazgos nuevos

- [Severidad: Alta] `.github/workflows/governance-pilot.yml:6` y `scripts/agents/governance/validate-review-ledger.mjs:416` — La CI se ejecuta en ramas de trabajo y es informativa. `--authorship` acepta una H `IMPLEMENTADA` sin evidencia, como corresponde en una rama de trabajo, pero no existe una comprobación equivalente para el cierre de una PR hacia `main`. El control posterior a `APROBADA` solo cubre rutas de tareas ya aprobadas. **Propuesta mínima:** añadir una comprobación previa al merge sobre el resultado de integrar la PR, que exija evidencia vigente y aprobación para las H que incorpora. Hacerla obligatoria en el ruleset con autorización del usuario.
- [Severidad: Alta] `scripts/agents/governance/risk-surfaces.mjs:1` — La conexión al servidor es siempre H según `AGENTS.md`, pero `isHighRiskPath` devuelve `false` para `ServerConfig.java` de Desktop, `ServerUrlStore.kt` de Android y las dos variantes de `ServerUrlPreference` de iOS. Un cambio de URL o de política de conexión en esos archivos puede pasar la clasificación como L. **Propuesta mínima:** incluir las rutas reales de configuración de servidor por cliente y cubrirlas con pruebas de clasificación.
- [Severidad: Alta] `scripts/agents/governance/validate-review-ledger.mjs:338` — La comprobación de rutas H sin perfil solo inspecciona los commits propios de la tarea que presenta evidencia. Una sucesora puede heredar una ruta H sin perfil bajo un ámbito amplio como `scripts` y alcanzar `VALIDADA` con la suite de gobernanza. El perfil se selecciona por el ámbito declarado y el historial de la tarea sustituida queda fuera de esta comprobación. **Propuesta mínima:** aplicar la comprobación de rutas H sin perfil a la implementación propia y al código heredado que sigue presente en el commit validado.
- [Severidad: Media] `scripts/agents/governance/validate-review-ledger.mjs:354` — La vigencia depende de `owned_paths` y de una lista global que solo incluye el workflow de backend. Una tarea Desktop acotada a `desktop/src` puede conservar evidencia tras cambiar `desktop/pom.xml` en otra tarea, aunque su suite se ejecutó con el POM anterior. **Propuesta mínima:** declarar los insumos de cada perfil y comprobar también sus cambios hasta el commit de aprobación o el `HEAD`, según el estado.
- [Severidad: Media] `scripts/agents/governance/validate-review-ledger.mjs:461` — El historial de rondas se identifica por titular. Cambiar de titular deja la nueva asignación sin el historial de la plaza anterior. Además, el paso de `REVISADA` en ronda 3 a `PENDIENTE_INTERVENCION_HUMANA` se interpreta como reapertura, y la ronda 4 excede el máximo. **Propuesta mínima:** conservar la identidad de la plaza y su contador cuando cambie la asignación. Admitir la escalada como salida de una tercera ronda resuelta y mantener el bloqueo de nuevas rondas de revisión.
- [Severidad: Media] `scripts/agents/governance/git.mjs:17` — `git merge-tree --write-tree` puede escribir objetos en el almacén de Git. En un checkout de solo lectura, un merge limpio que necesite crear objetos puede quedar clasificado como no limpio porque el error de escritura se absorbe. **Propuesta mínima:** usar un almacén de objetos temporal y aislado para ese cálculo y distinguir los errores operativos de un merge que incorpora cambios propios. Documentar el requisito de escritura temporal.

## Seguridad del piloto y calidad de las pruebas

La CLI selecciona los comandos de la tabla fija `PROFILES`. El identificador de tarea y los campos del ledger no se interpolan en el comando. La suite TAP usa `process.execPath` con un vector de argumentos. Maven y Gradle usan shell solo en Windows para lanzar sus `.cmd`. La inspección estática no encontró un flujo de entrada variable hacia el comando del shell.

Las pruebas negativas cubren la atribución de informes, las evidencias obsoletas, las sustituciones y el rechazo de merges con cambios propios. Faltan casos que comprueben la decisión previa al merge para una H sin aprobar, la evidencia de una sucesora con rutas heredadas sin perfil y la escalada posterior a la tercera ronda.

## Validación

- **Ejecutada.** Inspección estática de `eeea02e..4ce69e8`, contraste con la ronda 1 y verificación del SHA-256 sobre el JSON versionado en `618d936`. El JSON vincula `4ce69e8` y declara 42 pruebas aprobadas en la ejecución registrada.
- **Ejecutada.** `node scripts/agents/governance/validate-review-ledger.mjs --authorship` devolvió código 0 sobre `618d936`. Entre `4ce69e8` y ese `HEAD` solo difieren el registro, el relevo y el JSON de evidencia. Consulté las tres colas y comprobé la clasificación de las rutas reales de conexión citadas.
- **Ejecutada.** Con Node `24.24.0`, pasaron las 34 pruebas del subconjunto de solo lectura. En el primer intento, el filtro de inclusión no excluyó los ocho casos previstos. Siete se detuvieron al intentar crear un directorio temporal (`EPERM`) y uno al intentar arrancar `pwsh` (`ENOENT`). Repetí con un filtro de exclusión explícito y obtuve 34 aprobadas y cero fallos.
- **Pendiente de verificar.** Suite completa en un entorno con escritura temporal y PowerShell 7, ejecución de `pilot.mjs`, comprobación del merge en GitHub Actions y suites de producto. El historial local revisado no contiene merges desde la base de adopción, por lo que `--authorship` no ejercitó `merge-tree`. Sin cambios en archivos, commits, push ni cambios de rama.

---

Canal: plugin de Codex de Claude Code, en solo lectura. Claude Code registra el informe literal en su nombre.
