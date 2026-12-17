# Validación de tareas registradas

Procedimiento para validar y revisar las tareas del registro: gobernanza (`scripts/agents/`, `AGENTS.md`, adaptadores
y `docs/operations/`) y producto (backend, Desktop y Android). La norma está en [AGENTS.md](../../AGENTS.md); aquí
están los pasos.

Requiere Node 24, Git y PowerShell 7; los perfiles de producto, además, Maven o Gradle. Ningún comando de gobernanza
usa red, llama a modelos ni lee otros repositorios.

## 1. Implementar

1. Registrar la tarea en el ledger con `status: "PLANIFICADA"`, `base_commit` (SHA completo), `owned_paths` y las dos
   revisiones `PENDIENTE` con `requested_by`.
2. Escribir el cambio dentro de `owned_paths`, en una rama de trabajo.
3. Commit con exactamente `Task: <id>` y `Agent: <implementador>`. Pasar la tarea a `IMPLEMENTADA` en ese mismo
   commit o en uno de coordinación.

## 2. Generar la evidencia

Con el árbol limpio:

```powershell
node scripts/agents/governance/pilot.mjs --task <id>
```

Ejecuta, en este orden, los perfiles que exigen las `owned_paths` de la tarea (`PROFILES` en
`validate-review-ledger.mjs`):

| Perfil | Rutas | Comando | Límite |
|---|---|---|---|
| gobernanza | `AGENTS.md`, `CLAUDE.md`, `GEMINI.md`, `MACRO-PROMPT-RECETAS-FAMILIA.md`, `.agents`, `scripts/agents`, workflow de gobernanza, `docs/operations` | suite de Node con TAP (recuentos exactos) | 120 s |
| backend | `backend` | `mvn -B -f backend/pom.xml test` | 1 h |
| desktop | `desktop` | `mvn -B -f desktop/pom.xml test` | 1 h |
| android | `android` | `gradle testDebugUnitTest --rerun-tasks` en `android/` | 1 h |

Comprueba que ni el commit ni el árbol cambian durante la ejecución y escribe `docs/operations/validation/<id>.json`
con `commit`, `ran_at`, `scope` (`base_commit`, `owned_paths` y las tareas que sustituye) y una entrada en `runs` por perfil (comando, código de salida, duración y, en gobernanza, los
recuentos). Falla si un perfil falla o se pasa de tiempo, en `main`, en `master` o con `HEAD` separado. Una ruta H que
ningún perfil prueba (iOS, `infra/`, despliegue) bloquea la evidencia, igual que, en una tarea H, cualquier archivo que
no sea `.md` sin perfil, también el heredado. Una tarea M solo documental la genera sin suite.

Después, en un commit de coordinación con el mismo `Task:` y `Agent:`:
- el JSON;
- en el ledger: `status: "VALIDADA"`, `validated_commit` (el del JSON) y `evidence_sha256` (SHA-256 del archivo tal
  como queda en Git);
- `HANDOFF.md` con el siguiente paso.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship
```

Cualquier cambio posterior dentro de `owned_paths` (que no sea ledger, relevo, evidencia o informes) o en los insumos de
build de sus perfiles (`pom.xml`, `.mvn`, los `*.gradle.kts`, `gradle/`) caduca la evidencia y obliga a repetir este
paso y las revisiones. Lo mismo si cambia el alcance de la tarea en el registro (base, ámbito o tareas sustituidas): la
evidencia ya no lo liga.

## 3. Revisar

Cada revisor recibe un encargo con la tarea, el rango `base_commit..validated_commit`, su ámbito, el modelo y el
esfuerzo recomendados y la prohibición de modificar archivos. Su informe, en
`docs/operations/validation/<id>/<claude-code|codex|antigravity>.md`, lleva exactamente:

```text
Commit: <validated_commit>
Evidencia-SHA256: <evidence_sha256>
Veredicto: <APROBADA | APROBADA_CON_RESERVAS | CAMBIOS_REQUERIDOS | RECHAZADA>
```

seguido de los hallazgos (severidad, `archivo:línea`, propuesta mínima) y de la validación ejecutada y no ejecutada.
La revisión pasa a `REVISADA` con `verdict` y `reviewed_commit`. El informe lo commitea el revisor o, en su nombre,
Claude Code con `Agent: <revisor>`.

Con hallazgos: `blockers_open` > 0, el implementador corrige, se renueva la evidencia y se reabre la revisión con
`round` + 1 (máximo 3). Con todas las revisiones favorables y `blockers_open: 0`, la tarea pasa a `APROBADA`. Si la
ronda 3 no aprueba, la revisión pasa a `PENDIENTE_INTERVENCION_HUMANA` en esa ronda y decide el usuario: aceptar el
riesgo (`risk_accepted` en esa plaza, con su orden literal; exige otra revisión favorable) o una tarea H sucesora (ver
`AGENTS.md` §4).

## 4. Integrar en `main`

Por PR con merge commit. Antes, y en la CI de cada PR hacia `main`:

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --gate
```

Falla si el historial no es válido o si alguna tarea no sustituida no está `APROBADA`. Solo bloquea la integración si el
usuario lo marca como check obligatorio en el ruleset de `main`.

## 5. Límites conocidos

- Los trailers y el ledger los escribe el propio agente. El validador detecta errores y descuidos, no suplantaciones
  deliberadas; la barrera es la revisión independiente del diff y la autorización humana para integrar.
- Los perfiles de producto solo registran el código de salida y la duración; los recuentos de Maven y Gradle no se
  analizan, así que una ejecución con cero pruebas pasaría (riesgo residual aceptado; hallazgo Media de Codex en la
  ronda 3 de `gov-2026-12-16`). iOS no tiene perfil (requiere macOS).
- La clasificación H por ruta es heurística: el validador la aplica a `Task: L` y `Task: M`, pero no deduce el impacto
  semántico de un archivo con nombre neutro.
- Los perfiles de backend y Desktop necesitan `mvn` en el `PATH`, y el de Android, `gradle`. Si falta la herramienta,
  el perfil falla y no se genera evidencia (fallo cerrado). A 16-12-2026, en el PC del usuario `mvn` no está en el `PATH`.
- Una tarea `APROBADA` queda congelada en el commit de la aprobación: el validador comprueba su evidencia ahí y
  rechaza commits posteriores con su `Task:`. Un cambio posterior en sus rutas exige la evidencia vigente de la tarea
  que lo hace.
- Integración en `main` solo por PR con merge commit. El validador acepta el merge si su árbol es la fusión automática
  de sus padres (`git merge-tree --write-tree`, que escribe en un almacén temporal y no en el del repositorio) y repasa
  todas las versiones del registro en orden topológico, incluidas las de la rama fusionada. De un merge se miran las
  rutas cuyo resultado difiere de ambos padres (`git diff-tree -c`); si alguna es H, se rechaza (rebasar la rama).
- La CI de gobernanza (`.github/workflows/governance-pilot.yml`) es de solo lectura y no corre en pushes a `main`, cuyo
  historial anterior tiene merges sin trailers. En ramas de trabajo es informativa; en las PR hacia `main`, ejecuta el
  gate.
