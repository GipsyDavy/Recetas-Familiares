# Modelo y esfuerzo por agente y encargo

Revisada el 2026-12-20. La norma común está en [AGENTS.md §6](../../AGENTS.md). Aquí está la tabla práctica. Se busca
la mejor calidad para el encargo con el menor gasto compatible; ante conflicto, prevalece la calidad.

Esta tabla la leen los tres agentes: Claude Code desde `CLAUDE.md`, Codex desde `AGENTS.md` y Google Antigravity
desde `GEMINI.md`. Los tres enlazan aquí; no se copia la tabla en otro sitio.

Planes de referencia: Claude Pro, ChatGPT Plus y Google AI Pro. En los tres la cuota es de ventana de 5 horas más
límite semanal. Las páginas de Anthropic y Google consultadas no dan cifras de cuota para estos planes. De OpenAI solo
se ha leído la tabla de Business Standard; las cifras de Plus de este documento las aportó Codex y no están
contrastadas. Los identificadores son los observados en cada host en la fecha indicada y **deben confirmarse en la sesión**: el catálogo cambia y puede
diferir entre la aplicación, el IDE y la CLI de un mismo agente. Si el host no confirma el modelo o el esfuerzo
efectivo, se declara `DESCONOCIDO`.

## Claude Code

Esfuerzos disponibles (CLI, `--effort`): `low`, `medium`, `high`, `xhigh`, `max`.

| Encargo | Modelo | Esfuerzo |
|---|---|---|
| H: diseño, integración, contratos, gate final, seguridad y revisiones H | `claude-opus-5-5` | `high` (`xhigh` solo con incertidumbre documentada) |
| M: implementación normal, revisión acotada, regresión delimitada | `claude-sonnet-5-5` | `medium` (`high` en regresiones con casos límite, en contratos internos que siguen siendo M o cuando importa verificar; los contratos de API y DTO compartidos son siempre H) |
| L: texto, comprobación o trabajo mecánico | `claude-haiku-5-5` | `low` si es mecánico; `medium` si hay que cotejar fuentes |

- Mínimo para H: `claude-opus-5-5` con `high`. `max` no se usa: gasta cuota sin garantía de mejor resultado.
- Ahorro: Opus consume varias veces más cuota por turno que Sonnet, y Sonnet más que Haiku. Opus se reserva para
  las tareas H, completas; las M van en Sonnet y las L en Haiku. La cuota se comparte con la aplicación de Claude.
- `/model opusplan` (Opus planifica y Sonnet ejecuta) solo para tareas M que necesitan un plan previo. Una H va
  entera, también su implementación, en Opus `high`.
- Los subagentes heredan el modelo de la sesión. Al lanzar uno, se fija su `model` (Haiku o Sonnet para búsqueda y
  lectura; nunca heredar Opus por defecto) o se usa la variable `CLAUDE_CODE_SUBAGENT_MODEL`.
- Sesión: `/clear` entre tareas distintas y `/compact` en las largas. Indicar rutas concretas en vez de pegar
  archivos completos.
- Los valores por defecto de los modelos 5.5 son `medium`. El lanzador desatendido (`Invoke-ClaudeCode.ps1`) no
  distingue lo mecánico de lo que no lo es, así que conserva sus perfiles previos: L `medium`, M `high`, H `high`.
- Fuera de la tabla: `claude-fable-5-2`. Según la documentación de modelos de Claude Code puede facturarse con
  créditos de uso en lugar de la cuota del plan; no se usa sin orden expresa.
- Sesión interactiva: el usuario elige el modelo en la aplicación y el esfuerzo con `/effort`. Antes de cada tarea,
  Claude Code compara lo seleccionado con esta tabla: si coincide, sigue; si no, recomienda el cambio en una línea y
  espera. El lanzador desatendido aplica el perfil con `-Risk`.

## Codex

Esfuerzos: `low` (se muestra como Light), `medium`, `high`, Extra High y `max`. `max` solo se usa con
orden expresa y `ultra` (reparte trabajo entre subagentes) está excluido. La disponibilidad exacta depende del cliente y del plan: se
comprueba con `/model` en la CLI o en Power → Advanced de Codex Desktop. En Plus, Astra puede ofrecer solo Light y
Medium en el selector predeterminado, y `max` aparece al elegir el modelo directamente.

| Encargo | Modelo titular | Suplente de modelo | Esfuerzo |
|---|---|---|---|
| H de seguridad o bajo nivel: aislamiento familiar, JWT, Flyway, sincronización, servidor | `gpt-6.3-astra` | `gpt-6-astra` | `high` |
| H de gobernanza, contratos, scripts, build; implementación H | `gpt-6.2-sol` | `gpt-6.1-sol` | `high` |
| M: revisión enfocada o implementación normal | `gpt-6.2-sol` | `gpt-6.1-sol` | `medium` |
| L: documentación o renombrados | `gpt-6-luna` | — | `medium` (`low` si es mecánico) |

- Mínimo para H: familia Sol o Astra con `high`. Luna y Terra no cierran una H. Si el selector no ofrece
  `gpt-6.3-astra` con `high` para una H de seguridad, se prueba `gpt-6-astra` con `high`; si tampoco está, el encargo
  queda pendiente y decide el usuario. Sol no lo sustituye y no se rebaja el esfuerzo para cerrar.
- `gpt-6.1-terra` solo para apoyo visual con capturas, «si aparece» en el selector. La ayuda de OpenAI del
  2026-12-20 solo cita `GPT-5.6 Terra`: confirmarlo en el catálogo de la sesión.
- Uso: Astra para código complejo, investigación y análisis; Sol para equilibrio en código y trabajo profesional;
  Luna para tareas rápidas y baratas. Luna en `low` para lo mecánico (erratas, resumir un relevo, extraer
  resultados de pruebas) y en `medium` si hay que cotejar varias fuentes.
- Ahorro: la cuota de ChatGPT Plus es común a ChatGPT y Codex. Lo contrastado con la ayuda de OpenAI (tabla de
  Business Standard, mensajes locales por ventana de 5 h): Astra 5–45, Sol 6.1 15–160, Luna 350–3.000. Lo que sigue lo
  aportó Codex como estimación de OpenAI para Plus y **no está contrastado**: Luna 350–3.000, Sol 6.2 17–180, Astra
  6.3 18–150; con créditos y a igualdad de tokens, Sol 6.2 cuesta cuatro veces menos que Astra 6.3; Astra 6.3 ofrece
  aproximadamente el triple de uso incluido que Astra 6.2 en Standard. No se ha medido el consumo de este repositorio.
- Velocidad `Standard` siempre. En Plus, según Codex (sin contrastar), `Fast` consume el doble con Sol y Astra y 2,5
  veces con Luna; `Ultrafast` tampoco se usa. Para ahorrar, se da al agente el diff, el módulo afectado y la evidencia vigente en
  vez de dejarle recorrer las cuatro plataformas.
- Las preguntas de texto sin trabajo en el repositorio pueden hacerse en ChatGPT Instant, que no cuenta para la
  cuota compartida si esa modalidad está habilitada (se comprueba en Ajustes → Uso). No lleva datos del proyecto.
- OpenAI indica que Astra con esfuerzo bajo puede superar a Sol con esfuerzo alto. Eso no cambia nada aquí: el mínimo
  de una H sigue siendo `high` y no se rebaja el esfuerzo de una H para ahorrar cuota.
- La cuota de Codex suele ser común a sus modelos: el suplente de modelo sirve cuando el titular no está en el
  catálogo, no cuando se agota la cuota. Con la cuota agotada rige la cadena de suplentes de agente.
- Excluidos: familia `gpt-5.6` (retirada por el proveedor para la mayoría de usuarios de Codex), `ultra`,
  `codex-auto-review`, Codex Cloud y las automatizaciones, que trabajan fuera del registro.

## Google Antigravity

Esfuerzos disponibles según Antigravity para el plan Google AI Pro: Hydrogen, Helium y Neon con `low`, `medium`,
`high` y `xhigh`; Carbon con `low`, `medium` y `high`. Confirmado el 2026-12-20 con `agy models` (catálogo real de
la CLI, que además lista Claude Opus 5.5 y Sonnet 5.5, excluidos aquí). La documentación pública de planes no detalla
esfuerzos ni consumo por modelo; esa parte viene de la respuesta del propio Antigravity, aportada por el usuario.
Identificadores en la CLI: `gemini-4-neon`, `gemini-4-carbon`, `gemini-4-hydrogen` y `gemini-helium` (sin el 4).
En `agy --model` el esfuerzo va en el propio identificador: `gemini-4-carbon-high`.

| Encargo | Modelo titular | Suplente si falta cuota |
|---|---|---|
| H de diseño, normativa, gobernanza o cruce de varios documentos | `gemini-4-carbon` · `high` | `gemini-4-neon` · `high` |
| H adversarial, threat modeling o revisión de código | `gemini-4-neon` · `high` | `gemini-4-carbon` · `high` |
| H de código crítico de varios pasos (sincronización, auth, migraciones) | `gemini-4-neon` · `xhigh` | `gemini-4-carbon` · `high` |
| M: revisión acotada | `gemini-4-neon` · `medium` | `gemini-helium` · `high` |
| L | `gemini-helium` · `medium` (`low` si es mecánico) | `gemini-4-hydrogen` · `medium` |

- Mínimo para H: Neon con `high` o `xhigh`, o Carbon con `high`. Helium e Hydrogen no cierran una H.
- Uso: Hydrogen para cambios acotados y textos sencillos. Helium para trabajo diario rápido: mejor relación
  calidad/cuota. Neon para depuración, diseño de lógica compleja y revisión de seguridad. Carbon para decisiones de
  arquitectura o auditorías profundas puntuales.
- Ahorro: Carbon es el más caro en cuota: solo en H de diseño o normativa. En Neon, `xhigh` se reserva para fallos
  persistentes o código crítico de varios pasos; el resto, `high` o `medium`. Si la cuota de Gemini se agota, rige
  la cadena de suplentes de agente; no se pasa a un modelo de otro proveedor dentro de Antigravity.
- Excluidos: Gemini 4 Argon y 3.8 Flash (retirados), los modelos de otros proveedores dentro de Antigravity
  (romperían la independencia entre revisores, aunque Antigravity ofrezca Claude Sonnet 5.5 como alternativa), el
  Orquestador (además gasta de más en cambios pequeños), `/swarm`, `/schedule`, los agentes personalizados y
  Browser QA con datos reales.

## Registro

El encargo indica el modelo y el esfuerzo recomendados. El informe declara los usados y el modelo efectivo si el host
lo informa. Una discrepancia se anota; si queda por debajo del mínimo de H, la revisión no vale salvo aceptación
expresa del usuario. Nunca se sustituye a un revisor por el implementador ni se reduce el mínimo para cerrar.

## Fuentes (consultadas el 2026-12-20)

- [Antigravity: planes](https://antigravity.google/docs/plans)
- [OpenAI: uso con GPT-6 Astra](https://help.openai.com/en/articles/20001516-managing-usage-with-gpt-6-astra-in-work-and-codex)
- [OpenAI: límites compartidos de ChatGPT y Codex](https://help.openai.com/en/articles/20001625-understanding-chatgpt-and-codex-shared-usage-limits)
- [OpenAI: elegir modelo y esfuerzo](https://help.openai.com/en/articles/20001354-choosing-a-model-in-chatgpt) y
  [cuota y tarifas de Codex](https://learn.chatgpt.com/docs/pricing): cifras de Plus aportadas por Codex el
  2026-12-20, sin contrastar.
- [Claude Code: modelos, uso y límites](https://support.claude.com/en/articles/14552983-claude-code-models-usage-and-limits)
