# Relevo operativo

**Tarea activa:** `gov-2026-09-17`

## Retomar aquí · 16 de diciembre de 2026

**Sprint de gobernanza H. Estado VALIDADA. Cero bloqueantes técnicos y dos acreditaciones PENDIENTES.** El usuario ha pedido documentar el corte por cuota. La continuidad con un solo responsable sigue pendiente de su decisión. No se ha iniciado trabajo de producto.

1. Abrir la rama local `codex/piloto-gobernanza-sin-despliegue` en el worktree de Recetas Familiares bajo `.codex/worktrees/0383`. Este relevo solo está en esa rama. Respetar los cambios previos del checkout principal. No integrar, publicar, desplegar, configurar upstream ni acceder a Nemeterial. Los proyectos son independientes.
2. Leer [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md), el [registro](.agents/review-ledger.yaml), [CONTINUAR.md](CONTINUAR.md) para el producto y el [procedimiento](docs/operations/piloto-gobernanza.md). El registro gobierna estados y alcance. Este relevo resume las consultas sin depender del chat ni de archivos personales.
3. En cada tarea o cambio de fase indicar `[Modelo recomendado: modelo · esfuerzo]` según la [tabla por agente y riesgo](docs/operations/modelos-multiagente.md). Si ya está seleccionado, indicarlo y continuar. Si difiere o se desconoce, preguntar al usuario si lo ha cambiado y esperar confirmación. No inferir el modelo activo del catálogo.
4. Comprobar la rama, el historial y las dos colas con los comandos siguientes desde la raíz. Requieren Git y Node 24. Si hay discrepancias, aclararlas antes de editar. El corte esperado tiene evidencia vigente y una revisión pendiente por revisor. Estas consultas no ejecutan el piloto ni consumen llamadas a modelos.

```powershell
git status --short --branch
git log -3 --oneline
node scripts/agents/governance/validate-review-ledger.mjs --authorship
node scripts/agents/governance/validate-review-ledger.mjs --pending "Claude Code"
node scripts/agents/governance/validate-review-ledger.mjs --pending "Google Antigravity"
```

### Decisión humana pendiente

El usuario confirmó que no dispone de tres custodias independientes. Claude Code (Opus 5.5, alto) y Google Antigravity (Gemini 4 Carbon, alto) analizaron por separado un resumen anónimo de diseño. Codex coincide con ambos. **Propuesta aún sin autorizar** para plantear al responsable si sigue pendiente al retomar el trabajo.

> ¿Autorizas continuar únicamente el desarrollo local con un responsable humano, aceptando las reservas de este corte y manteniendo los requisitos de firma para el cierre formal?

- Si acepta, registrar por separado la decisión, fecha, alcance, commit, huellas y reservas. Mantener `VALIDADA` y ambas acreditaciones pendientes. Trabajar solo en tareas locales expresamente encargadas. Si no acepta o no responde, conservar el corte. No generar claves para simular tres custodias ni convertir borradores en informes firmados.
- La propuesta solo cubre la base revisada. Reevaluarla si cambia la implementación, la evidencia, los informes, las reservas o el alcance, o si aparecen fallos o bloqueantes. Cada tarea nueva requiere su propia validación. La integración siempre requiere autorización independiente.
- El verificador solo admite evidencia de gobernanza. Para ampliar al producto, acordar primero módulo, alcance, pruebas y criterios con el usuario. Definir después un perfil específico autorizado y probar que rechaza evidencias de otros módulos. No hay módulo elegido ni ampliación autorizada.

### Qué quedó implementado

| Componente | Función y límite |
|---|---|
| [Registro v2](.agents/review-ledger.yaml) y [validador](scripts/agents/governance/validate-review-ledger.mjs) | Estados, colas, alcance, implementación propia, historial lineal, un `Task` y un `Agent` por commit, separación de revisores, veredictos y caducidad de evidencia. |
| [Riesgo](scripts/agents/governance/risk-surfaces.mjs) y [Git](scripts/agents/governance/git.mjs) | Rutas H, atribución de cambios y renombres, firmas SSH Ed25519, claves distintas y ancla externa sin enlaces, fuera de Git y de los worktrees. La clasificación por ruta se complementa con el impacto real. |
| [Lanzador de Claude](scripts/agents/Invoke-ClaudeCode.ps1) | Consulta restringida, perfil por riesgo, control de ruta, tamaño y SHA-256 del resumen autorizado. Sin escritura ni reanudación desatendida. Una huella por sí sola no autoriza el envío. |
| [Ejecutor](scripts/agents/governance/pilot.mjs) y [pruebas](scripts/agents/governance/governance.test.mjs) | Rama sin upstream, árbol limpio, controles antes y después, casos positivos y negativos, resultado TAP y renovación del JSON. Criterios acordados de 100 % de obligatorios, cero falsos bloqueos y hasta 120 s por ejecución. |
| [Workflow](.github/workflows/governance-pilot.yml) | Preparado para CI informativa de solo lectura. Sin acreditación de firmas en ese modo. Sin ejecución remota ni comprobación de la política de producción. |

Claude coordina, Codex implementa este piloto y Antigravity revisa transversalmente. Para ahorrar cuota, usar un agente en L, revisión especializada según impacto en M y dos revisiones independientes en H. Reutilizar la evidencia vigente. Evitar repetir consultas o ejecutar `pilot.mjs` solo por relevo, pues sustituye el JSON. Ante cambios de alcance técnico o insumos, renovar pruebas y revisiones conforme al procedimiento. Limitar los envíos al contenido expresamente autorizado, sin secretos ni datos familiares.

### Referencias verificables del corte

Base `d40e83a`. Los tres commits de implementación `d974900`, `7e4425a` y `84cc71b` carecen de firma. La vía formal requiere la constancia de autoría firmada por el responsable y los informes firmados por los dos revisores acreditados. No se aprovisionaron firmantes. El [procedimiento](docs/operations/piloto-gobernanza.md) contiene el formato exacto. Los borradores externos carecen de validez formal.

El commit validado es `84cc71bda3f4e088d015e39bc8cf7033b433926a`. Los commits posteriores `3e89cbd` y `a3bf9ca` registraron la evidencia y el resumen de revisiones. Este relevo es coordinación. Las huellas identifican los archivos comparados, sin demostrar la identidad de sus autores.

| Archivo | SHA-256 |
|---|---|
| [Resultado versionado](docs/operations/validation/gov-2026-09-17.json) | `3c0416b195a97546bc19aa5a29a28260c44a2542cf1dfa54f6ba102dd6ad09bb` |
| Copia local externa `review-84cc71b/Claude-Code.md` | `a1901ee5c413d1e364336a9aaccea97b9a868006505464d11729d30385b0025e` |
| Copia local externa `review-84cc71b/Google-Antigravity.md` | `acf27c1d575d50d6da7d61dc5890dcf27d164c7dcfc52d5569eb3add685f6006` |

## Historial del sprint

Rama local `codex/piloto-gobernanza-sin-despliegue`. Codex es el único implementador. Claude Code y Google Antigravity ratificaron el diseño y conservan sus revisiones de implementación en la cola del [registro](.agents/review-ledger.yaml).

El primer piloto completó 19 casos obligatorios en 4,577 s sobre `d974900`. Claude Code emitió `APROBADA_CON_RESERVAS` y Google Antigravity `CAMBIOS_REQUERIDOS`. La repetición sobre `7e4425a` completó 26 casos sin fallos ni omisiones en 10,298 s. Git conserva esos resultados en `cc17ef0` y `f56e689`, respectivamente.

El registro conserva ambas revisiones pendientes de acreditación. La CI de GitHub y la política del entorno de producción quedan fuera de esta ejecución local. Aplicar la [selección de modelos y esfuerzo](docs/operations/modelos-multiagente.md) al encargo.

## Segunda revisión del piloto

Claude Code (Opus 5.5, esfuerzo alto) y Google Antigravity (Gemini 4 Neon, esfuerzo alto) emitieron `APROBADA_CON_RESERVAS` sobre `7e4425a`. Ambos cerraron los bloqueantes de la primera ronda. Revisaron el diff en solo lectura y citaron la ejecución local de Codex como evidencia comunicada. El usuario autorizó en este turno tanto la corrección como la documentación de modelos y esfuerzo.

Las reservas de confianza de esa ronda motivaron la validación del ancla contra enlaces y otros worktrees, el requisito de una constancia del responsable para commits sin firma y la detección de encabezados ambiguos. La repetición sobre `84cc71b` completó 27 casos sin fallos ni omisiones en 13,139 s. El registro apunta a esa [evidencia vigente](docs/operations/validation/gov-2026-09-17.json). Las firmas operativas, la ampliación de superficies H y la confirmación de perfiles de otros hosts quedan fuera de esta actuación.

## Revisión de los controles de confianza

Claude Code (Opus 5.5, esfuerzo alto) y Google Antigravity (Gemini 4 Neon, esfuerzo alto) emitieron `APROBADA_CON_RESERVAS` sobre `84cc71b`, sin bloqueantes. Los dos dieron por cubiertos el aislamiento frente a enlaces y otros worktrees, el rechazo de las variantes de encabezados señaladas y la constancia de autoría para commits sin firma. La revisión fue estática. La ejecución local de 27 pruebas se registró después del commit revisado.

Las reservas nuevas se refieren a la custodia del ancla entre la comprobación y su uso por Git, a encabezados decorados con Markdown y a la separación operativa entre el responsable y los revisores. Las consultas y la evidencia del piloto no equivalen a informes firmados. El registro sigue en `VALIDADA`.

La comprobación de permisos se hizo con OWASP y VibeSec, más las pruebas negativas del piloto. El escaneo auxiliar quedó inconcluso. Semgrep falló al validar las reglas en su motor y TruffleHog terminó con error sin un resultado verificable en la ejecución directa sin verificación externa.
