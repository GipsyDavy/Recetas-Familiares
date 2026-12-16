# Gobernanza multiagente de Recetas Familiares

Claude Code coordina e integra. Codex aporta revisión técnica o implementación. Google Antigravity aporta revisión transversal. Cada tarea tiene un solo implementador y revisores con permisos efectivos de solo lectura. Declarar el nivel, el modelo y el esfuerzo de acuerdo con la [política de modelos](docs/operations/modelos-multiagente.md).

Al empezar, leer [HANDOFF.md](HANDOFF.md), el [registro](.agents/review-ledger.yaml), [CONTINUAR.md](CONTINUAR.md) y el contexto relevante. El registro gobierna estados y revisiones. El relevo indica el corte y la siguiente acción. CONTINUAR conserva el estado del producto. Las reglas técnicas específicas de Claude y la plantilla de consulta complementan este documento.

| Nivel | Ejemplos | Cierre |
|---|---|---|
| L | Erratas, texto y cambios aislados sin efecto en contratos ni controles | Comprobación proporcional. Un agente y trailer `Task: L`. |
| M | Funcionalidad ordinaria o refactor local | Evidencia del módulo y revisión especializada cuando afecte otra plataforma o contrato. |
| H | Seguridad, autenticación, aislamiento familiar, datos, persistencia, sincronización, contratos compartidos, build, firma, CI, despliegue y gobernanza | Evidencia vigente, dos revisiones independientes, cero bloqueantes y autorización humana para integrar. |

El clasificador H cubre rutas conocidas y se complementa con la evaluación del impacto. Si hay duda, aplicar H. El implementador no puede decidir una rebaja de riesgo. Una discrepancia o un bloqueo se eleva al responsable humano y queda pendiente.

### Trabajo y validación

- Trabajar en una rama de alcance declarado. Si hay concurrencia entre tareas, usar worktrees distintos. Registrar `owned_paths` y la base de Git antes de editar. El alcance se revisa antes de ampliarlo.
- Registrar cada commit con un solo `Task: <id>` y `Agent: <nombre>`. Son trazabilidad declarada. Las revisiones completadas requieren un informe inequívoco vinculado al commit y a la evidencia, y firmado con una clave SSH acreditada. El responsable custodia el ancla sin enlaces, fuera de Git y de todos los worktrees. La autoría se demuestra mediante firmas SSH acreditadas del implementador o mediante una constancia firmada por el responsable para los commits sin firma. Las claves del implementador, del responsable y de los revisores son distintas.
- Una tarea nueva empieza `PLANIFICADA`. `IMPLEMENTADA` exige commits propios, `VALIDADA` exige evidencia, `REVISADA` exige las revisiones programadas y `APROBADA` exige veredictos favorables y cero bloqueantes. Los cambios posteriores dentro del alcance o en los insumos de la suite requieren renovar la evidencia y las revisiones antes del cierre. La integración requiere además autorización humana expresa y separada.
- La cola de cada agente se consulta con `node scripts/agents/governance/validate-review-ledger.mjs --pending "Claude Code"` o el nombre correspondiente. Ante indisponibilidad, usar un relevo humano auditable sin relajar permisos. No enviar código, secretos ni datos familiares a servicios externos sin autorización para esa información.
- Ejecutar la validación del módulo afectado. Backend y Desktop usan `mvn -B -f backend/pom.xml test` y `mvn -B -f desktop/pom.xml test`. Android usa `gradle testDebugUnitTest` y `gradle assembleDebug` desde `android/`. iOS es un proyecto Gradle separado en `ios/`, módulo `:composeApp`. Declarar cuáles de sus compilaciones, pruebas y comprobaciones en macOS, simulador o dispositivo se ejecutaron.
- La gobernanza se prueba con [el procedimiento del piloto](docs/operations/piloto-gobernanza.md). Publicar, fusionar a una rama de producción, desplegar o cambiar permisos remotos requiere la autorización correspondiente.
