# Validación de la gobernanza

Procedimiento para validar y revisar las tareas de gobernanza (`scripts/agents/`, `AGENTS.md`, adaptadores y
`docs/operations/`). La norma está en [AGENTS.md](../../AGENTS.md); aquí están los pasos.

Requiere Node 24, Git y PowerShell 7. Ningún comando de este procedimiento usa red, llama a modelos ni lee otros
repositorios.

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

Ejecuta la suite completa, comprueba que ni el commit ni el árbol cambian durante la ejecución y escribe
`docs/operations/validation/<id>.json` con el commit probado, el comando, los recuentos y la duración (máximo 120 s).
Falla si hay fallos, omisiones o cancelaciones, en `main`, en `master` o con `HEAD` separado.

Después, en un commit de coordinación con el mismo `Task:` y `Agent:`:
- el JSON;
- en el ledger: `status: "VALIDADA"`, `validated_commit` (el del JSON) y `evidence_sha256` (SHA-256 del archivo tal
  como queda en Git);
- `HANDOFF.md` con el siguiente paso.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship
```

Cualquier cambio posterior dentro de `owned_paths` (que no sea ledger, relevo, evidencia o informes) caduca la
evidencia y obliga a repetir este paso y las revisiones.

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
`round` + 1 (máximo 3). Con todas las revisiones favorables y `blockers_open: 0`, la tarea pasa a `APROBADA`.

## 4. Límites conocidos

- Los trailers y el ledger los escribe el propio agente. El validador detecta errores y descuidos, no suplantaciones
  deliberadas; la barrera es la revisión independiente del diff y la autorización humana para integrar.
- El validador solo tiene perfil de evidencia para gobernanza. Las tareas de producto validan con los comandos de
  `AGENTS.md` §5 y adjuntan la salida real; un perfil mecánico por módulo es trabajo futuro.
- La CI de gobernanza (`.github/workflows/governance-pilot.yml`) es informativa, de solo lectura y no corre en `main`,
  cuyo historial anterior tiene merges sin trailers.
