# Gobernanza multiagente de Recetas Familiares

Documento común para Claude Code, Codex y Google Antigravity, en cualquier herramienta. Manda siempre la instrucción
explícita del usuario en la sesión actual. Los adaptadores ([CLAUDE.md](CLAUDE.md), [GEMINI.md](GEMINI.md) y
[.agents/rules/antigravity.md](.agents/rules/antigravity.md)) solo añaden lo propio de cada herramienta.

Recetas Familiares guarda recetas, menús, stock, listas de la compra, fotos, notas y chat **de una familia**. No trata
datos de alto riesgo, pero sí datos personales: emails, contraseñas cifradas, fotos y conversaciones familiares. El
riesgo central del producto es que **una familia vea o cambie datos de otra**, o que un cliente pierda datos al
sincronizar. La gobernanza se dimensiona a eso: rigor en lo que puede romper el aislamiento familiar, la
sincronización o el servidor, y poca ceremonia en el resto.

Este sistema es independiente de cualquier otro proyecto. No lee, importa ni ejecuta nada de fuera de este repositorio.

## 1. Al empezar una sesión

1. Leer [HANDOFF.md](HANDOFF.md), el [registro](.agents/review-ledger.yaml), [CONTINUAR.md](CONTINUAR.md) (estado del
   producto) y [las lecciones operativas](docs/operations/LECCIONES_OPERATIVAS.md). Las decisiones permanentes del
   usuario están en [CONTEXTO_PERMANENTE_AGENTES.md](docs/operations/CONTEXTO_PERMANENTE_AGENTES.md).
2. Si la rama tiene upstream: `git fetch` y `git pull --ff-only`.
3. Consultar las colas (Node 24):

   ```powershell
   node scripts/agents/governance/validate-review-ledger.mjs --authorship
   node scripts/agents/governance/validate-review-ledger.mjs --pending "Claude Code"
   node scripts/agents/governance/validate-review-ledger.mjs --pending "Codex"
   node scripts/agents/governance/validate-review-ledger.mjs --pending "Google Antigravity"
   ```

4. Atender primero la cola propia por prioridad H. Después, continuar con la tarea activa.
5. Comprobar modelo y esfuerzo (§6) antes de empezar la tarea.

## 2. Niveles L, M y H

Cada tarea se clasifica antes de actuar. Ante la duda, el nivel superior. El implementador no puede rebajar el nivel.

| Nivel | Ejemplos en Recetas | Participación | Cierre |
|---|---|---|---|
| **L** | Erratas, textos de UI o ayuda, comentarios, estilos sin lógica, recetas de ejemplo, un test aislado | Un agente | Comprobación proporcional. Commit con `Task: L`. Sin registro. |
| **M** | Pantalla o componente sin datos sensibles, viewmodel local, refactor acotado, mejora de UX | Implementador y revisor especializado si afecta a otra plataforma o a un contrato | Tests del módulo en verde. Registro solo si se pide revisión; sin registro, commit con `Task: M` y sin rutas H. |
| **H** | Ver lista siguiente | Los tres roles: diseño, implementación y revisión independiente | Evidencia vigente, **dos revisiones independientes favorables**, cero bloqueantes y autorización del usuario para integrar. |

**Siempre H, aunque el diff sea pequeño:**
- aislamiento entre familias: ownership, roles, invitaciones y cualquier consulta filtrada por familia;
- autenticación y sesión: JWT, refresh, logout, borrado de cuenta y almacenamiento de tokens (DPAPI, Keystore, Keychain);
- fotos y archivos: subida, validación, almacenamiento, borrado y URLs;
- sincronización offline: `syncVersion`, soft delete, conflictos y cachés locales (Room, SQLDelight);
- persistencia: migraciones Flyway, DDL de PostgreSQL y esquemas Room;
- contratos de API y DTO compartidos entre Backend, Android, Desktop e iOS;
- servidor y conexión: despliegue en Hetzner, WireGuard, TLS, CORS y configuración de red de los clientes;
- chat y tiempo real: WebSocket, STOMP y cualquier canal entre miembros de una familia;
- envío de datos a servicios externos, incluida cualquier IA (OCR, sugerencias): exige consentimiento explícito;
- build, firma, instaladores, CI (`.github/`) y dependencias nuevas;
- la propia gobernanza: este archivo, los adaptadores, `.agents/`, `scripts/agents/` y `docs/operations/`.

`scripts/agents/governance/risk-surfaces.mjs` clasifica las rutas conocidas: en el backend, todo servicio y repositorio;
en los clientes, lo que nombra autenticación, sesión, chat, familia, sincronización, cliente de API, socket o caché de
imágenes, más algunos archivos de nombre neutro con control H dentro (`AppContainer.kt` y `Repositories.kt` de Android;
`AppContext.java`, `RecipeRepository.java` y `UserRepository.java` de Desktop). Es una heurística por nombre y se complementa con el juicio del impacto real: un cambio en una ruta «normal»
que toque cualquiera de los puntos anteriores es H.

## 3. Roles y orden en H

| Capacidad | Agente preferente |
|---|---|
| Dirección técnica, integración entre plataformas, UI y UX, gate final | Claude Code |
| Persistencia, sincronización, seguridad de bajo nivel, scripts, build y regresiones | Codex |
| Contexto amplio, modelo de dominio familiar, threat modeling y desafío de diseño | Google Antigravity |

Son preferencias, no dependencias. Lidera quien asigne el usuario o el relevo; sin asignación, Claude Code. Orden
mínimo en H:

1. El líder fija alcance, nivel, contratos y `owned_paths`.
2. Antigravity, o el agente de contexto, desafía el diseño antes de codificar cuando el diseño sea nuevo.
3. Un único implementador escribe y aporta la evidencia ejecutada.
4. Revisan los otros dos, cada uno en su ámbito, en solo lectura.
5. Se resuelven los hallazgos y la tarea pasa a `APROBADA`. Integrar en `main` sigue requiriendo la orden del usuario.

## 4. Registro, estados y relevos

[.agents/review-ledger.yaml](.agents/review-ledger.yaml) es la única fuente de verdad de tareas M con revisión y de todas
las H. `HANDOFF.md` solo guarda la tarea activa, el punto de corte y la siguiente acción. `CONTINUAR.md` guarda el
estado del producto. Ninguno copia colas ni veredictos.

```text
PLANIFICADA → IMPLEMENTADA → VALIDADA → REVISADA → APROBADA        (y el estado terminal SUSTITUIDA)
```

- `VALIDADA`: evidencia ejecutada y vinculada al commit (`validated_commit` y `evidence_sha256`).
- `REVISADA`: terminaron las revisiones programadas, aunque haya hallazgos por resolver.
- `APROBADA`: veredictos favorables (`APROBADA` o `APROBADA_CON_RESERVAS`) y `blockers_open: 0`.
- `SUSTITUIDA`: cierre terminal de una tarea reemplazada por otra (`superseded_by`, `end_commit`). No aprueba nada,
  sale de las colas y no admite más commits. El corte queda fijado la primera vez y desciende de `base_commit`. La
  sucesora cubre todo lo heredado: es H si la sustituida lo era, su `owned_paths` incluye el de la sustituida y su
  `base_commit` es el de esta o uno anterior. Si cambia el implementador, la sucesora declara `inherited_review` (la
  auditoría del código heredado que hizo su nuevo implementador) y al menos un revisor no ha implementado nada en la
  cadena de sustituciones. El implementador anterior, si revisa la sucesora, revisa solo el tramo nuevo; el revisor
  ajeno a la cadena cubre el rango completo.
- `APROBADA` congela la tarea: su entrada del registro ya no cambia, no admite más commits y su evidencia se comprueba
  en el commit que la aprobó. Seguir trabajando en las mismas rutas es otra tarea, y cada commit posterior que las
  cambie necesita la evidencia vigente de esa otra tarea (`VALIDADA` o más; si se sustituyó, la de su sucesora) o,
  fuera de rutas H, `Task: L` o `Task: M`.
- Una tarea H no baja de nivel en el registro, y una plaza de revisión no desaparece ni cambia de titular: quien
  revisa en lugar del titular va en `acting_agent`.
- «Cerrada», «completada» o «hecha» solo describen una H en `APROBADA`.

**Revisiones.** Cada una declara `agent`, `scope`, `status` y `requested_by`; al terminar, `verdict` y
`reviewed_commit`. El informe vive en `docs/operations/validation/<tarea>/<agente>.md` y contiene exactamente una línea
de cada tipo: `Commit: <sha>`, `Evidencia-SHA256: <sha256>` y `Veredicto: <valor>`. Lo commitea el agente que revisó, con
su trailer, o Claude Code en su nombre con `Agent: <revisor>` y la nota en el cuerpo. La ruta fija la autoría: cada
informe, solo con `Task: <tarea>` y `Agent: <agente del archivo>`; la evidencia, solo con el implementador de su tarea.
Un revisor nunca revisa trabajo propio y un titular no ocupa dos plazas. Máximo **3 rondas** por revisor (`round`,
1 si falta), que avanzan de una en una desde la primera y solo tras un veredicto en la anterior: una revisión
terminada solo vuelve a `PENDIENTE` con la ronda siguiente; terminada la 3 sin aprobar, su única salida es `PENDIENTE_INTERVENCION_HUMANA` en esa misma ronda, y esa
escalada es definitiva. El validador compara las versiones sucesivas del registro para comprobarlo.

**Suplentes por cuota agotada** (solo cuando se comprueba que el titular no tiene cuota):

| Titular | Suplente 1 | Suplente 2 |
|---|---|---|
| Codex | Claude Code | Google Antigravity |
| Claude Code | Codex | Google Antigravity |
| Google Antigravity | Claude Code | Codex |

El suplente se registra con `acting_agent` y `substitution_reason`. No puede ser el implementador ni quien ya revisa
otro ámbito de la tarea. En una H con dos revisores casi nunca queda suplente elegible: entonces la revisión pasa a
`PENDIENTE_INTERVENCION_HUMANA` con `escalation_reason`, y decide el usuario: esperar a la cuota (la plaza vuelve a
`PENDIENTE` en esa ronda) o abrir una sucesora. Aceptar el riesgo solo cabe tras agotar la ronda 3 con veredicto.
El validador comprueba la estructura: suplente de la cadena, motivo y ausencia de veredicto en la escalada.

**Decisión del usuario sobre una escalada.** Tiene dos salidas:
- aceptar el riesgo: se añade a la plaza escalada `risk_accepted` con su orden literal y el motivo, que solo la registra
  Claude Code con esa orden dada en la sesión actual. Esa plaza cuenta entonces como favorable para `APROBADA`, y el
  validador lo muestra siempre en `--authorship` y `--gate`. Solo cabe en una plaza que agotó la ronda 3 con un
  veredicto registrado sobre la evidencia vigente (mismo commit y misma huella), emitido por quien ocupa hoy la plaza y
  cuyo informe sigue versionado; si después cambia el código o la evidencia, hace falta otra decisión. La tarea necesita además al menos una revisión favorable real. El campo lo escribe un agente:
  no prueba por sí solo la decisión del usuario. La barrera es que integrar en `main` también la decide y la hace el
  usuario;
- corregir: con su orden, la tarea se cierra como `SUSTITUIDA` y una sucesora H retoma el trabajo con rondas nuevas.
  Con el mismo implementador y revisiones ya terminadas, el validador solo lo admite si alguna plaza agotó la ronda 3:
  sustituirse a sí mismo no reinicia el contador a voluntad. La sucesora y el corte quedan fijados al registrarse.

**Relevo por cuota o especialización.** Antes de que se agote la cuota, o al entregar el trabajo:

1. Dejar el código compilando y las pruebas en un estado coherente.
2. Actualizar `HANDOFF.md`: punto de corte exacto, archivos tocados y pendientes, pruebas ejecutadas y no
   ejecutadas, siguiente acción y modelo y esfuerzo recomendados para ella.
3. Registrar en el ledger lo que quede `PENDIENTE` con `requested_by`.
4. Commit local con los trailers. Quien retoma empieza por §1.

Cambiar de implementador a mitad de una tarea H no se hace en la misma tarea: se cierra como `SUSTITUIDA` y se abre
otra con su nuevo implementador, para que siempre queden dos revisores independientes.

## 5. Escritura, commits y validación

- Un solo escritor por archivo a la vez. Toda tarea declara `owned_paths` y `base_commit` antes de editar.
- Trabajo en ramas de trabajo; en paralelo, worktrees distintos. Nunca escribir en `main` sin orden del usuario.
- Integración en `main` solo por PR con **merge commit**; nada de squash ni rebase, que reescriben los commits con sus
  trailers. El validador admite un merge sin trailers solo si su árbol es la fusión automática de sus dos padres; un
  merge con cambios propios se rechaza. También un merge que combina cambios de las dos ramas en una ruta H (lo que
  difiere de ambos padres, p. ej. una edición lateral llevada a un archivo renombrado): ningún Task ni evidencia lo
  cubre, así que se rebasa la rama sobre `main` antes de la PR (los commits conservan sus trailers) o se rehace el
  cambio en un commit lineal con su Task. Repasa todas las versiones del registro, también las de la rama fusionada, en
  orden topológico: editar el registro en dos ramas paralelas falla cerrado.
- Antes de integrar: `node scripts/agents/governance/validate-review-ledger.mjs --gate`, que además del historial exige
  que toda tarea no sustituida esté `APROBADA`. La CI lo ejecuta en cada PR hacia `main`; solo bloquea la integración
  si el usuario lo marca como check obligatorio en el ruleset de `main`.
- Todo commit desde la base gobernada lleva **un** `Task: <id | L | M>` y **un** `Agent: <Claude Code | Codex | Google
  Antigravity>`. Una tarea L o M sin registro no toca rutas H. Los trailers detectan descuidos, no suplantaciones: la barrera real es
  la revisión independiente del diff.
- Commit y push: con petición del usuario o autorización permanente acotada (ver el contexto permanente).
- La validación del módulo afectado es obligatoria y se declara lo que no se ejecutó:

| Módulo | Pruebas | Compilación |
|---|---|---|
| Backend | `mvn -B -f backend/pom.xml test` (necesita `DB_TEST_*`) | `mvn -B -f backend/pom.xml -DskipTests package` |
| Desktop (JavaFX) | `mvn -B -f desktop/pom.xml test` | `mvn -B -f desktop/pom.xml -DskipTests compile` |
| Android | `gradle testDebugUnitTest --rerun-tasks` desde `android/` | `gradle :app:clean assembleDebug` desde `android/` |
| iOS | Proyecto Gradle separado en `ios/`, `:composeApp`; requiere macOS | Declarar siempre si no se ejecutó |
| Gobernanza | `node --test scripts/agents/governance/governance.test.mjs` | `node scripts/agents/governance/validate-review-ledger.mjs --authorship` |

- Evidencia de una tarea M con revisión o H: `node scripts/agents/governance/pilot.mjs --task <id>` con el árbol limpio y
  en una rama de trabajo. Ejecuta los perfiles que exigen sus `owned_paths` (gobernanza, backend, desktop y android,
  con los comandos de pruebas de la tabla) y genera `docs/operations/validation/<id>.json`, que se registra en un commit
  de coordinación con su SHA-256. El validador la da por caducada si cambia después cualquier ruta de la tarea. Una
  ruta H sin perfil (iOS, `infra/`, el workflow de despliegue) no puede llegar a `VALIDADA`: se valida a mano y se
  declara, o se añade antes su perfil. En una tarea H, todo lo que no sea `.md`, también lo heredado de una tarea
  sustituida, necesita perfil. Una tarea M solo documental liga el commit sin suite. La evidencia caduca si cambian
  después su ámbito o los insumos de build de sus perfiles (`pom.xml`, `.mvn`, los `*.gradle.kts`, `gradle/`).
- Seguridad: lo que exige `CLAUDE.md` (Semgrep y TruffleHog en cada sprint, `/VibeSec` y `/security-review` en H de
  seguridad) rige para los tres agentes con sus herramientas equivalentes.

## 6. Modelo, esfuerzo y comunicación

- La tabla por agente y nivel está en [modelos-multiagente.md](docs/operations/modelos-multiagente.md). L usa un modelo
  ligero, M uno medio o alto, y H el máximo recomendado. La calidad prevalece sobre el ahorro de cuota.
- La tabla se **lee en cada tarea y en cada encargo, no se recuerda de memoria**: el catálogo y la cuota cambian. Sirve
  para los tres agentes y su fecha de revisión consta en la cabecera; si tiene más de 30 días, se avisa al usuario.
- **Antes de cada tarea** el agente compara el modelo y el esfuerzo seleccionados con la tabla. Si coinciden, sigue sin
  preguntar. Si difieren, recomienda ambos con su motivo en una línea y no empieza hasta que el usuario confirme el
  cambio. Si el host no permite comprobar el esfuerzo, lo declara `DESCONOCIDO` y sigue cuando el usuario ya ha dicho
  que lo tiene seleccionado.
- **Excepción, solo Claude Code** (orden del usuario del 2026-12-22): si su host le permite cambiar su propio modelo y
  esfuerzo, aplica él mismo los de la tabla sin esperar confirmación y lo anuncia en una línea. Nunca baja con una H a
  medias ni usa modelos de pago aparte. Condiciones en
  [modelos-multiagente.md](docs/operations/modelos-multiagente.md#cambio-automático-de-modelo-y-esfuerzo). Codex y
  Google Antigravity siguen recomendando y esperando.
- Si el modelo o el esfuerzo efectivos de una H quedan por debajo del mínimo, también si los cambia el host por su cuenta
  (por ejemplo, un filtro de seguridad del proveedor), lo hecho así no vale: se vuelve al perfil de la tabla, se declara
  y se repite.
- Nunca se baja de modelo ni de esfuerzo para cerrar una H. Cada agente usa solo modelos de su proveedor.
- No participan funciones del host que lancen trabajo fuera del registro (subagentes paralelos, automatizaciones,
  ramas o PR automáticas, búsquedas externas con datos del proyecto) sin orden expresa. Ningún modelo recibe datos
  reales de las familias, secretos ni el contenido de `herztner/`.

Distintivo al inicio y al cierre de una tarea, al cambiar de rol y en turnos H relevantes:

```text
> **[Agente: <Nombre> | Modelo: <Modelo o DESCONOCIDO> | Esfuerzo: <Nivel o DESCONOCIDO> | Nivel: L|M|H]**
```

En el chat y en los encargos entre agentes solo se escribe: bloqueos, evidencia (incluido lo no ejecutado), riesgos,
decisiones, revisiones pendientes (tarea, ámbito y agente, o «Ninguna») y un cierre breve. Informe de revisión:
veredicto, hallazgos con severidad y `archivo:línea` con propuesta mínima, validación ejecutada y no ejecutada.

## 7. Canales entre agentes

- **Codex:** por el plugin oficial de Codex de Claude Code cuando está disponible en la sesión (revisión en solo
  lectura). Si no lo está, un bloque autocontenido para el chat del IDE de Codex.
- **Google Antigravity:** su CLI sin interfaz, lanzada por Claude Code en modo `plan` y `--sandbox`, con una lista de
  comandos permitidos y nunca `--dangerously-skip-permissions`. Cualquier comando fuera de la lista aborta la
  ejecución, así que Claude Code prepara antes el diff, el log y la salida de las pruebas en archivos y Antigravity solo
  lee. Claude Code commitea el informe literal en su nombre y lo declara. De respaldo, un bloque autocontenido para su
  IDE, donde Antigravity commitea él mismo con su trailer.
- **Claude Code desatendido:** `scripts/agents/Invoke-ClaudeCode.ps1`, consulta restringida sin herramientas y con
  huella SHA-256 del resumen aprobado por el usuario.
- Todo encargo indica agente, tarea, nivel, modelo y esfuerzo recomendados, alcance, restricción de solo lectura,
  criterios, formato de respuesta y la prohibición de modificar archivos si es una revisión.

## 8. Decisiones reservadas al usuario

Solo con orden expresa en la sesión en curso:
- fusionar en `main`, publicar una release o repartir APK e instaladores a la familia;
- desplegar en Hetzner, tocar su configuración, WireGuard o el firewall, o aplicar migraciones en producción;
- crear, rotar o mover credenciales y secretos (las contraseñas y la firma las introduce el usuario);
- borrados o conversiones en la base de datos de producción, siempre con copia previa;
- aceptar el riesgo de una revisión escalada.

Los agentes sí preparan builds, checksums, notas y borradores, y se detienen antes de publicar o desplegar. Toda
pantalla nueva o rediseño sustantivo necesita un diseño o unos criterios visuales aprobados por el usuario antes de
codificar; quedan exentas las correcciones, la accesibilidad, los textos y las tareas L.

## 9. Contradicciones

Si dos documentos, o un documento y el código, se contradicen: el hecho técnico del repositorio manda sobre la
documentación, que se corrige. Si la contradicción afecta a arquitectura, producto, seguridad o UX, se detiene la
tarea y se pide decisión al usuario con este formato:

```text
Archivo A / Archivo B / Contradicción / Impacto / Propuesta mínima
```

## 10. Principio

> ¿Esto ayuda a que una familia guarde y comparta su cocina de forma sencilla, sin perder datos y sin que nadie de
> fuera los vea?
