# Modelo y esfuerzo por agente y encargo

Revisada el 2026-12-16. La norma común está en [AGENTS.md §6](../../AGENTS.md). Aquí está la tabla práctica. Se busca
la mejor calidad para el encargo con el menor gasto compatible; ante conflicto, prevalece la calidad.

Los identificadores son los observados en cada host en la fecha indicada y **deben confirmarse en la sesión**: el
catálogo cambia y puede diferir entre la aplicación, el IDE y la CLI de un mismo agente. Si el host no confirma el
modelo o el esfuerzo efectivo, se declara `DESCONOCIDO`.

## Claude Code

| Encargo | Modelo | Esfuerzo |
|---|---|---|
| H: diseño, integración, contratos, gate final, seguridad y revisiones H | `claude-opus-5-5` | `high` (`xhigh` solo con incertidumbre documentada) |
| M: implementación normal, revisión acotada, regresión delimitada | `claude-sonnet-5-5` | `high` |
| L: texto, comprobación o trabajo mecánico | `claude-haiku-5-5` | `medium` |

- Mínimo para H: `claude-opus-5-5` con `high`.
- Sesión interactiva: el usuario elige el modelo en la aplicación y el esfuerzo con `/effort`. Antes de cada tarea,
  Claude Code compara lo seleccionado con esta tabla: si coincide, sigue; si no, recomienda el cambio en una línea y
  espera. El lanzador desatendido aplica el perfil con `-Risk`.

## Codex

| Encargo | Modelo titular | Suplente de modelo | Esfuerzo |
|---|---|---|---|
| H de seguridad o bajo nivel: aislamiento familiar, JWT, Flyway, sincronización, servidor | `gpt-6.3-astra` | `gpt-6-astra` | `high` |
| H de gobernanza, contratos, scripts, build; implementación H | `gpt-6.2-sol` | `gpt-6.1-sol` | `high` |
| M: revisión enfocada o implementación normal | `gpt-6.2-sol` | `gpt-6.1-sol` | `medium` |
| L: documentación o renombrados | `gpt-6-luna` | — | `medium` |

- Mínimo para H: familia Sol o Astra con `high`. Luna y Terra no cierran una H. `gpt-6.1-terra` solo para apoyo visual
  con capturas.
- La cuota de Codex suele ser común a sus modelos: el suplente de modelo sirve cuando el titular no está en el
  catálogo, no cuando se agota la cuota. Con la cuota agotada rige la cadena de suplentes de agente.
- Excluidos: familia `gpt-5.6` (retirada por el proveedor), `ultra`, `codex-auto-review`, Codex Cloud y las
  automatizaciones, que trabajan fuera del registro.

## Google Antigravity

| Encargo | Modelo titular | Suplente si falta cuota |
|---|---|---|
| H de diseño, normativa, gobernanza o cruce de varios documentos | `gemini-4-carbon` · `high` | `gemini-4-neon` · `high` |
| H adversarial, threat modeling o revisión de código | `gemini-4-neon` · `high` | `gemini-4-carbon` · `high` |
| H de código crítico de varios pasos (sincronización, auth, migraciones) | `gemini-4-neon` · `xhigh` | `gemini-4-carbon` · `high` |
| M: revisión acotada | `gemini-4-neon` · `medium` | `gemini-4-hydrogen` · `high` |
| L | `gemini-4-hydrogen` · `medium` | `gemini-4-hydrogen` · `low` |

- Mínimo para H: Neon con `high` o `xhigh`, o Carbon con `high`. Hydrogen no cierra una H.
- Excluidos: Gemini 4 Argon y 3.8 Flash (retirados), los modelos de otros proveedores dentro de Antigravity (romperían
  la independencia entre revisores), el Orquestador, `/swarm`, `/schedule`, los agentes personalizados y Browser QA
  con datos reales.

## Registro

El encargo indica el modelo y el esfuerzo recomendados. El informe declara los usados y el modelo efectivo si el host
lo informa. Una discrepancia se anota; si queda por debajo del mínimo de H, la revisión no vale salvo aceptación
expresa del usuario. Nunca se sustituye a un revisor por el implementador ni se reduce el mínimo para cerrar.
