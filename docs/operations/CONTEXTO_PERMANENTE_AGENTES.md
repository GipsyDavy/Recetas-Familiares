# Contexto permanente para los agentes

Decisiones del usuario que siguen vigentes entre sesiones. Se añade una entrada con fecha cuando el usuario decide
algo; se retira cuando deja de aplicar. Sin secretos.

## Decisiones del 2026-12-16

- **Gobernanza:** el sistema multiagente debe parecerse en su forma de trabajar (relevos, suplentes, modelos y
  esfuerzo, colas y revisiones) al de otro proyecto del usuario, pero adaptado a Recetas Familiares y **totalmente
  independiente**: sin archivos, scripts, rutas, credenciales ni servicios compartidos.
- Base adoptada: la variante de Codex. La de Antigravity queda archivada en `archivo/gov-antigravity-2026-09-17`.
- Se retiran las firmas SSH y las tres custodias. Una H se cierra con evidencia, dos revisiones independientes y la
  autorización del usuario para integrar.
- **Modelo y esfuerzo:** antes de cada tarea, indicar los adecuados. Si no son los seleccionados, esperar a que el
  usuario los cambie; si ya lo son, seguir sin pedir confirmación. Desde el 2026-12-22, Claude Code los cambia él mismo
  (ver abajo).
- **Canales:** Codex por el plugin de Claude Code cuando esté disponible. Antigravity lo invoca Claude Code por su CLI
  sin interfaz (orden del usuario del 16-12), en modo `plan` y sin omitir permisos; el bloque para su IDE queda de
  respaldo.
- **Integración en `main`:** por PR con merge commit, sin squash ni rebase. La fusión la ordena el usuario.
- **Revisiones:** cumplirlas estrictamente según `AGENTS.md`.
- **Prioridad del producto:** la aplicación debe estar lista pronto. Después de la gobernanza va la revisión de la
  conexión (revisada el 16-12: Desktop y Android usan por defecto la URL pública HTTPS; WireGuard queda para
  administración y base de datos).
- Los datos de despliegue de Hetzner están en la carpeta del proyecto (no versionada) y los agentes están autorizados a
  leerlos para revisar la seguridad. Nunca se copian a documentos, encargos ni respuestas.

## Decisiones del 2026-12-22

- **Claude Code cambia su propio modelo y esfuerzo** cuando la tarea lo pide, sin esperar confirmación y avisando al
  usuario. El criterio es la calidad del proyecto primero y el máximo ahorro de cuota después. Plan: Claude Pro. Reglas y
  modelos disponibles en [modelos-multiagente.md](modelos-multiagente.md).

## Permanentes

- Datos de las familias: los agentes no los envían a ningún servicio externo ni modelo. Pruebas siempre con cuentas
  `.test` que se dan de baja al terminar.
- Producción (Hetzner, base de datos, WireGuard, firewall): solo con orden expresa en la sesión en curso.
- Commit local en ramas de trabajo: permitido cuando el usuario encarga la tarea. El push al cerrar cada sesión está
  pendiente de su decisión. Fusionar en `main` y publicar o repartir versiones: solo el usuario.
