# Selección de modelo y esfuerzo

Referencia de operación para Recetas Familiares, revisada el 16 de diciembre de 2026. La selección busca la mejor calidad para el encargo con el menor gasto compatible. Los identificadores son candidatos por herramienta. Confirmar que el host los ofrece en la sesión y declarar el modelo efectivo cuando el proveedor lo devuelva. El catálogo del entorno de agentes Codex, el de su aplicación interactiva y el de su CLI pueden diferir.

| Nivel y encargo | Claude Code | Codex | Google Antigravity |
|---|---|---|---|
| L, texto, comprobación o trabajo mecánico | `claude-haiku-5-5` · `medium` | `gpt-6-luna` · `medium` | `gemini-4-hydrogen` · `medium` |
| M, revisión enfocada, implementación normal o regresión delimitada | `claude-sonnet-5-5` · `high` | `gpt-6.2-sol` · `medium` | `gemini-4-neon` · `medium` |
| H, gobernanza, contratos o revisión técnica independiente | `claude-opus-5-5` · `high` | `gpt-6.2-sol` · `high` | `gemini-4-neon` · `high` para código, `gemini-4-carbon` · `high` para normativa o diseño |
| H, seguridad o bajo nivel con incertidumbre real | `claude-opus-5-5` · `high` | `gpt-6.3-astra` · `high` | `gemini-4-neon` · `high`, `xhigh` si la revisión requiere varios pasos complejos |

- En Codex, si el host ofrece la generación anterior, `gpt-6.1-sol` sirve para M/H con el mismo esfuerzo y `gpt-6-astra` para H de seguridad. Las alternativas modernas `gpt-6.2-sol` y `gpt-6.3-astra` figuran en el host consultado. Su ahorro o mejora relativa frente a las anteriores sigue sin medirse aquí. `gpt-6.1-terra` queda para apoyo visual. La familia GPT-5.6 se excluye de la política aunque algún host aún muestre variantes.
- En Antigravity, Hydrogen `high` puede cubrir M si Neon no está disponible. H exige Neon `high` o `xhigh`, o Carbon `high`. Argon y Gemini 3.8 Flash quedan fuera. Cuando ACP permita elegir modelo y esfuerzo por separado, confirmar ambos antes de enviar el encargo.
- En Claude, el lanzador selecciona el perfil por `-Risk`. En una sesión interactiva, ajustar la selección solo cuando el nivel o la especialidad lo justifiquen. El prefijo recomendado no certifica el modelo de una ejecución.
- Reservar `xhigh` o un modelo más costoso para incertidumbre técnica documentada. Compartir con cada revisor el diff autorizado y el contexto estrictamente necesario. Reutilizar la evidencia común sin convertir una segunda lectura en una repetición de la implementación.
- Registrar agente, nivel, modelo y esfuerzo solicitados, modelo efectivo si el host lo informa, y resultado. La cuota y las diferencias de coste se declaran desconocidas cuando el host no aporta una medición. Ante un fallo de disponibilidad o cuota confirmado, usar a lo sumo un reemplazo de capacidad equivalente anunciado por el host. Nunca reducir silenciosamente el mínimo de una tarea H ni sustituir a un revisor por el implementador.

Recetas Familiares mantiene esta política y su configuración localmente. La selección se apoyó en una referencia consultada en solo lectura y en la disponibilidad observada en los hosts. El flujo no lee otros repositorios en ejecución.
