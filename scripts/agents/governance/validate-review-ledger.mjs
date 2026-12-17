import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createGit, SHA } from "./git.mjs";
import { isHighRiskPath } from "./risk-surfaces.mjs";

export const START = "d40e83a2121df53090581043d36a6491422614ec";
export const EVIDENCE_DIR = "docs/operations/validation";
export const SUITE = "node --test --test-reporter=tap scripts/agents/governance/governance.test.mjs";
export const MAX_ROUNDS = 3;
const statuses = ["PLANIFICADA", "IMPLEMENTADA", "VALIDADA", "REVISADA", "APROBADA"];
const terminal = "SUSTITUIDA";
const agents = new Map([["Claude Code", "claude-code"], ["Codex", "codex"], ["Google Antigravity", "antigravity"]]);
// Cadena de suplentes por cuota agotada del titular, en orden de preferencia.
export const SUBSTITUTES = new Map([
  ["Codex", ["Claude Code", "Google Antigravity"]],
  ["Claude Code", ["Codex", "Google Antigravity"]],
  ["Google Antigravity", ["Claude Code", "Codex"]],
]);
const verdicts = new Set(["APROBADA", "APROBADA_CON_RESERVAS", "CAMBIOS_REQUERIDOS", "RECHAZADA"]);
const coordination = new Set([".agents/review-ledger.yaml", "HANDOFF.md"]);
const unregistered = new Set(["L", "M"]);
// Perfiles de evidencia: qué suite valida cada parte del repositorio. La tabla vive aquí para que pilot.mjs (que
// ejecuta) y el validador (que comprueba) no puedan divergir. Una ruta H sin perfil no puede llegar a VALIDADA.
// `inputs`: archivos que cambian el resultado de la suite aunque queden fuera del ámbito de la tarea (build y
// configuración); si cambian después del commit validado, la evidencia caduca.
export const PROFILES = [
  { id: "gobernanza", paths: ["AGENTS.md", "CLAUDE.md", "GEMINI.md", "MACRO-PROMPT-RECETAS-FAMILIA.md", ".agents", "scripts/agents",
    ".github/workflows/governance-pilot.yml", "docs/operations"], inputs: [".github/workflows/backend-ci-cd.yml"],
    command: SUITE, cwd: ".", tap: true, maxMs: 120000 },
  { id: "backend", paths: ["backend"], inputs: ["backend/pom.xml", "backend/.mvn"],
    command: "mvn -B -f backend/pom.xml test", cwd: ".", maxMs: 3600000 },
  { id: "desktop", paths: ["desktop"], inputs: ["desktop/pom.xml", "desktop/.mvn"],
    command: "mvn -B -f desktop/pom.xml test", cwd: ".", maxMs: 3600000 },
  { id: "android", paths: ["android"], inputs: ["android/build.gradle.kts", "android/settings.gradle.kts",
    "android/gradle.properties", "android/gradle", "android/app/build.gradle.kts"],
    command: "gradle testDebugUnitTest --rerun-tasks", cwd: "android", maxMs: 3600000 },
];
const scalarTask = new Set(["name", "risk", "subsystem", "status", "implementer", "base_commit", "blockers_open",
  "validated_commit", "evidence_sha256", "superseded_by", "end_commit", "inherited_review"]);
const scalarReview = new Set(["scope", "status", "verdict", "requested_by", "reviewed_commit", "round",
  "acting_agent", "substitution_reason", "escalation_reason", "risk_accepted"]);
const sections = new Set(["owned_paths", "reviews"]);

function scalar(raw) {
  if (/^"[^"\\\u0000-\u001f]*"$/.test(raw)) return raw.slice(1, -1);
  if (/^(?:0|[1-9][0-9]*)$/.test(raw)) return Number(raw);
  throw new Error("se esperaba texto entre comillas o un entero");
}

function put(object, key, value) {
  if (Object.hasOwn(object, key)) throw new Error(`campo duplicado ${key}`);
  object[key] = value;
}

function setTaskField(task, key, raw) {
  if (sections.has(key) && raw === "") put(task, key, []);
  else if (scalarTask.has(key)) put(task, key, scalar(raw));
  else throw new Error(`campo de tarea desconocido ${key}`);
}

// Subconjunto deliberado de YAML. El mismo documento se interpreta de una sola forma.
export function parseLedger(text) {
  const ledger = { errors: [] };
  let task;
  let section;
  let review;
  for (const [index, raw] of text.replace(/^﻿/, "").split(/\r?\n/).entries()) {
    if (!raw.trim() || raw.trimStart().startsWith("#")) continue;
    const line = raw.trimEnd();
    try {
      let match;
      if ((match = line.match(/^(version|tasks):(?: (.*))?$/))) {
        if (task || (match[1] === "tasks" && match[2] !== undefined)) throw new Error("cabecera fuera de lugar");
        put(ledger, match[1], match[1] === "tasks" ? [] : scalar(match[2] ?? ""));
      } else if (ledger.tasks && (match = line.match(/^  - id: (.+)$/))) {
        task = { id: scalar(match[1]) };
        ledger.tasks.push(task);
        section = review = undefined;
      } else if (task && (match = line.match(/^    ([a-z0-9_]+):(?: (.*))?$/))) {
        setTaskField(task, match[1], match[2] ?? "");
        section = match[1];
        review = undefined;
      } else if (section === "owned_paths" && (match = line.match(/^      - (.+)$/))) {
        task.owned_paths.push(scalar(match[1]));
      } else if (section === "reviews" && (match = line.match(/^      - agent: (.+)$/))) {
        review = { agent: scalar(match[1]) };
        task.reviews.push(review);
      } else if (review && (match = line.match(/^        ([a-z_]+): (.+)$/)) && scalarReview.has(match[1])) {
        put(review, match[1], scalar(match[2]));
      } else throw new Error("campo o sangría no reconocidos");
    } catch (error) {
      ledger.errors.push(`línea ${index + 1}: ${error.message}`);
    }
  }
  return ledger;
}

const idPattern = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
const digestPattern = /^[a-f0-9]{64}$/;
const nonempty = (value) => typeof value === "string" && Boolean(value.trim());
const covers = (file, scope) => scope.some((item) => file === item || file.startsWith(`${item}/`));
const canonical = (file) => nonempty(file) && file === file.trim() &&
  !/[\\:*?"<>|\u0000-\u001f]/.test(file) && file.split("/").every((part) =>
    part && part !== "." && part !== ".." && part.toLowerCase() !== ".git");
const advanced = (task) => statuses.indexOf(task.status) >= statuses.indexOf("VALIDADA");
const actor = (review) => review.acting_agent ?? review.agent;
const evidencePath = (task) => `${EVIDENCE_DIR}/${task.id}.json`;
const reportPath = (task, review) => `${EVIDENCE_DIR}/${task.id}/${agents.get(actor(review))}.md`;
const agentBySlug = new Map([...agents].map(([agent, slug]) => [slug, agent]));
const round = (review) => review.round ?? 1;
// Evidencia (<tarea>.json) o informe (<tarea>/<agente>.md). La ruta fija la tarea y el autor, con independencia de
// cómo esté hoy el registro: así un informe de una ronda anterior conserva su autoría.
const artifactPattern = new RegExp(`^${EVIDENCE_DIR}/([a-z0-9]+(?:-[a-z0-9]+)*)(?:\\.json|/([a-z-]+)\\.md)$`);

function artifactOf(file) {
  const match = file.match(artifactPattern);
  return match && { task: match[1], agent: match[2] === undefined ? undefined : agentBySlug.get(match[2]) ?? null };
}

// Ruta que necesita una suite: toda ruta H y, en una tarea H, todo lo que no sea documentación (.md). Así una H de
// iOS o de código H que el clasificador no reconoce no llega a VALIDADA sin ejecutar nada.
const needsSuite = (task, file) => isHighRiskPath(file) || (task.risk === "H" && !file.endsWith(".md"));

// Perfiles que exige una tarea por sus owned_paths, o el error de la primera ruta que necesita suite y no tiene perfil.
export function requiredProfiles(task) {
  const scope = task.owned_paths ?? [];
  const missing = scope.find((file) => needsSuite(task, file) &&
    !PROFILES.some((profile) => covers(file, profile.paths) || profile.paths.some((item) => covers(item, [file]))));
  if (missing) return { error: `ruta H sin perfil de evidencia: ${missing}` };
  return { profiles: PROFILES.filter((profile) => scope.some((file) =>
    covers(file, profile.paths) || profile.paths.some((item) => covers(item, [file])))) };
}

// Tareas sustituidas, directa o indirectamente, por esta.
function supersededBy(task, tasks) {
  const found = [];
  const pending = [task.id];
  const seen = new Set();
  while (pending.length) {
    const id = pending.pop();
    if (seen.has(id)) continue;
    seen.add(id);
    for (const item of tasks.filter((candidate) => candidate.status === terminal && candidate.superseded_by === id)) {
      found.push(item);
      pending.push(item.id);
    }
  }
  return found;
}

// Agentes que implementaron alguna tarea sustituida, directa o indirectamente, por esta.
const chainImplementers = (task, tasks) => new Set(supersededBy(task, tasks).map((item) => item.implementer));

// Alcance que la evidencia liga: base, ámbito y tareas absorbidas. Si cambia, la huella y los informes dejan de valer.
export function evidenceScope(task, tasks) {
  return { base_commit: task.base_commit, owned_paths: [...(task.owned_paths ?? [])],
    supersedes: supersededBy(task, tasks).map((item) => item.id).sort() };
}

// Una plaza escalada cuyo riesgo aceptó el usuario cuenta como favorable para aprobar.
const acceptedRisk = (review) => review.status === "PENDIENTE_INTERVENCION_HUMANA" && nonempty(review.risk_accepted);

function checkReviews(task, add) {
  const reviewers = task.reviews ?? [];
  if (task.risk === "H" && reviewers.length < 2) add("una tarea H requiere dos revisores");
  const holders = new Set(reviewers.map((review) => review.agent));
  if (holders.size !== reviewers.length) add("titular duplicado en las revisiones");
  const seen = new Set();
  for (const review of reviewers) {
    if (!agents.has(review.agent) || !nonempty(review.scope)) add("revisor o alcance inválido");
    if (review.acting_agent !== undefined) {
      if (!SUBSTITUTES.get(review.agent)?.includes(review.acting_agent) || !nonempty(review.substitution_reason)) {
        add("suplente fuera de la cadena o sin motivo declarado");
      }
      if (holders.has(review.acting_agent)) add("el suplente ya revisa otro ámbito de la tarea");
    } else if (review.substitution_reason !== undefined) add("motivo de suplencia sin suplente");
    const acting = actor(review);
    if (acting === task.implementer || seen.has(acting)) add("revisión no independiente");
    seen.add(acting);
    if (review.round !== undefined &&
        (!Number.isSafeInteger(review.round) || review.round < 1 || review.round > MAX_ROUNDS)) {
      add(`ronda fuera de 1..${MAX_ROUNDS}: escalar al usuario`);
    }
    if (review.risk_accepted !== undefined && review.status !== "PENDIENTE_INTERVENCION_HUMANA") {
      add("risk_accepted solo cabe en una revisión escalada");
    }
    if (!agents.has(review.requested_by)) add("revisión sin requested_by válido");
    const absent = (...fields) => fields.every((field) => review[field] === undefined);
    if (review.status === "PENDIENTE") {
      if (!absent("verdict", "reviewed_commit", "escalation_reason")) add("revisión pendiente inconsistente");
    } else if (review.status === "PENDIENTE_INTERVENCION_HUMANA") {
      if (!nonempty(review.escalation_reason) || !absent("verdict", "reviewed_commit")) {
        add("escalada sin motivo o con veredicto");
      }
    } else if (review.status === "REVISADA") {
      if ((!advanced(task) && task.status !== terminal) || !verdicts.has(review.verdict) ||
          review.reviewed_commit !== task.validated_commit || !absent("escalation_reason")) {
        add("revisión sin veredicto o sobre un commit que no coincide con la validación");
      }
    } else add("estado de revisión inválido");
  }
  if (["REVISADA", "APROBADA"].includes(task.status) &&
      reviewers.some((review) => review.status !== "REVISADA" && !acceptedRisk(review))) {
    add("quedan revisiones pendientes");
  }
  if (task.status === "APROBADA" && (task.blockers_open !== 0 || !reviewers.length ||
      reviewers.some((review) => !acceptedRisk(review) && !["APROBADA", "APROBADA_CON_RESERVAS"].includes(review.verdict)))) {
    add("la aprobación exige cero bloqueantes y veredictos favorables");
  }
  // El riesgo aceptado nunca sustituye a todas las revisiones: queda al menos una favorable de un revisor.
  if (task.status === "APROBADA" && !reviewers.some((review) => review.status === "REVISADA")) {
    add("la aprobación exige al menos una revisión favorable además del riesgo aceptado");
  }
}

function checkSuperseded(tasks, errors) {
  const byId = new Map(tasks.map((task) => [task.id, task]));
  for (const task of tasks.filter((item) => item.status === terminal)) {
    const successor = byId.get(task.superseded_by);
    if (successor && (task.owned_paths ?? []).some((file) => !covers(file, successor.owned_paths ?? []))) {
      errors.push(`tarea ${task.id}: la sucesora no cubre el ámbito de la tarea sustituida`);
    }
    if (successor && task.risk === "H" && successor.risk !== "H") {
      errors.push(`tarea ${task.id}: una H solo se sustituye por otra H`);
    }
    const visited = new Set([task.id]);
    for (let next = task.superseded_by; next !== undefined; next = byId.get(next)?.superseded_by) {
      if (!byId.has(next)) {
        errors.push(`tarea ${task.id}: superseded_by apunta a una tarea inexistente`);
        break;
      }
      if (visited.has(next)) {
        errors.push(`tarea ${task.id}: ciclo de sustituciones`);
        break;
      }
      visited.add(next);
    }
  }
}

export function validateStructure(ledger, handoff) {
  const errors = [...ledger.errors];
  if (ledger.version !== 2 || !ledger.tasks?.length) errors.push("registro versión 2 sin tareas válidas");
  const ids = new Set();
  for (const task of ledger.tasks ?? []) {
    const add = (error) => errors.push(`tarea ${task.id}: ${error}`);
    if (!idPattern.test(task.id) || ids.has(task.id)) add("identificador inválido o duplicado");
    ids.add(task.id);
    if (!nonempty(task.name) || !nonempty(task.subsystem) || !agents.has(task.implementer) ||
        !["M", "H"].includes(task.risk) || ![...statuses, terminal].includes(task.status) ||
        !Number.isSafeInteger(task.blockers_open) || task.blockers_open < 0 || !SHA.test(task.base_commit)) {
      add("metadatos obligatorios inválidos");
    }
    if (task.status === terminal) {
      if (!SHA.test(task.end_commit) || !nonempty(task.superseded_by) || task.superseded_by === task.id) {
        add("SUSTITUIDA exige end_commit y superseded_by hacia otra tarea");
      }
    } else if (task.superseded_by !== undefined || task.end_commit !== undefined) {
      add("superseded_by y end_commit solo caben en una tarea SUSTITUIDA");
    }
    const scope = task.owned_paths ?? [];
    if (!scope.length || scope.some((file) => !canonical(file)) || new Set(scope).size !== scope.length) add("owned_paths inválidas");
    if (task.risk !== "H" && scope.some((file) => typeof file === "string" && isHighRiskPath(file))) add("ruta de nivel H");
    if (advanced(task) && (!SHA.test(task.validated_commit) || !digestPattern.test(task.evidence_sha256))) {
      add("falta evidencia vinculada al commit o su SHA-256");
    }
    checkReviews(task, add);
    if (task.status !== terminal) {
      // El código heredado de otros implementadores necesita también dos miradas ajenas a quien lo escribió: la
      // auditoría declarada del nuevo implementador y un revisor que no haya implementado nada en la cadena.
      const inherited = chainImplementers(task, ledger.tasks);
      inherited.delete(task.implementer);
      if (inherited.size) {
        if (!nonempty(task.inherited_review)) add("falta inherited_review: el implementador debe auditar el código heredado");
        if (!(task.reviews ?? []).some((review) => !inherited.has(actor(review)))) {
          add("falta un revisor ajeno a toda la cadena de sustituciones");
        }
      } else if (task.inherited_review !== undefined) add("inherited_review solo cabe en una sucesora de otro implementador");
    }
  }
  checkSuperseded(ledger.tasks ?? [], errors);
  const markers = [...handoff.matchAll(/^\*\*Tarea activa:\*\* `([a-z0-9-]+)`\s*$/gm)];
  const active = ledger.tasks?.find((task) => task.id === markers[0]?.[1]);
  if (markers.length !== 1 || !active || active.status === terminal) {
    errors.push("HANDOFF.md requiere una única tarea activa registrada y no sustituida");
  }
  return errors;
}

function sameTaskFile(task, file) {
  return covers(file, task.owned_paths) || coordination.has(file) || artifactOf(file)?.task === task.id;
}

// Ni la coordinación ni la evidencia o los informes de cualquier tarea son implementación.
function changesImplementation(task, file) {
  return !coordination.has(file) && !artifactOf(file);
}

export function commitErrors(commits, tasks) {
  const errors = [];
  const taskMap = new Map(tasks.map((task) => [task.id, task]));
  for (const commit of commits) {
    const add = (error) => errors.push(`commit ${commit.hash.slice(0, 10)}: ${error}`);
    // Merge de una PR: se admite si no añade nada a la fusión automática. Sus commits se validan uno a uno. Pero lo
    // que la fusión combina de las dos ramas en una ruta H no lo cubre ningún Task ni evidencia: se rebasa la rama o
    // se rehace la combinación en un commit lineal con su tarea.
    if (commit.parents.length === 2 && commit.cleanMerge === true) {
      if (commit.files.some(isHighRiskPath)) add("un merge que combina las dos ramas en rutas H requiere un commit lineal con su Task");
      continue;
    }
    if (commit.parents.length !== 1 || commit.tasks.length !== 1 || commit.authors.length !== 1 ||
        !agents.has(commit.authors[0])) {
      add("se requiere un commit lineal con un único Task y Agent reconocidos");
      continue;
    }
    const [taskId] = commit.tasks;
    const [author] = commit.authors;
    // L, y M sin revisión pedida, no se registran: basta su trailer y no pueden tocar rutas H.
    if (unregistered.has(taskId)) {
      if (commit.files.some(isHighRiskPath)) add(`una tarea ${taskId} no puede afectar rutas H`);
      continue;
    }
    const task = taskMap.get(taskId);
    if (!task) {
      add(`Task desconocida ${taskId}`);
      continue;
    }
    for (const file of commit.files) {
      const artifact = artifactOf(file);
      if (artifact && artifact.task !== taskId) {
        add(`artefacto de otra tarea: ${file}`);
        continue;
      }
      if (!sameTaskFile(task, file)) add(`ruta fuera del alcance de ${taskId}: ${file}`);
      if (changesImplementation(task, file) && task.risk !== "H" && isHighRiskPath(file)) add(`ruta de nivel H: ${file}`);
      const expected = artifact?.agent === undefined ? task.implementer : artifact.agent;
      if (!coordination.has(file) && author !== expected) add(`autor no habilitado para ${file}`);
    }
  }
  return errors;
}

function matchingReview(report, review, evidenceDigest) {
  const lines = report.split(/\r\n?|\n/);
  const commits = lines.filter((line) => /^\s*Commit\s*:/i.test(line));
  const verdict = lines.filter((line) => /^\s*Veredicto\s*:/i.test(line));
  const hashes = lines.filter((line) => /^\s*Evidencia-SHA256\s*:/i.test(line));
  return commits.length === 1 && commits[0] === `Commit: ${review.reviewed_commit}` &&
    hashes.length === 1 && hashes[0] === `Evidencia-SHA256: ${evidenceDigest}` &&
    verdict.length === 1 && verdict[0] === `Veredicto: ${review.verdict}`;
}

// Una ejecución por perfil exigido, en el orden de PROFILES, con el comando exacto y sin fallos ni omisiones.
function runMatches(run, profile) {
  if (!run || run.profile !== profile.id || run.command !== profile.command || run.exit_code !== 0 ||
      !Number.isInteger(run.duration_ms) || run.duration_ms < 0 || run.duration_ms > profile.maxMs) return false;
  if (!profile.tap) return true;
  return Number.isInteger(run.test_count) && run.test_count >= 1 && run.passed === run.test_count && run.failed === 0 &&
    run.skipped === 0 && run.todo === 0 && run.cancelled === 0;
}

async function checkEvidence(task, tasks, git, ceiling, own, add) {
  const { profiles, error } = requiredProfiles(task);
  if (error) {
    add(error);
    return;
  }
  if (!own.some((commit) => commit.hash === task.validated_commit)) {
    add("el commit validado no es una implementación de esta tarea");
    return;
  }
  // Un owned_paths amplio (p. ej. «scripts») no permite cambiar una ruta H que ninguno de sus perfiles prueba. Se mira
  // todo el rango base_commit..validated_commit dentro del ámbito, también lo heredado de una tarea sustituida.
  const untested = (await git.commits(task.base_commit, task.validated_commit)).flatMap((commit) => commit.files)
    .find((file) => covers(file, task.owned_paths) && changesImplementation(task, file) && needsSuite(task, file) &&
      !profiles.some((profile) => covers(file, profile.paths)));
  if (untested) add(`ruta H sin perfil de evidencia: ${untested}`);
  try {
    const evidence = await git.blob(ceiling, evidencePath(task));
    const record = JSON.parse(evidence);
    if (createHash("sha256").update(evidence).digest("hex") !== task.evidence_sha256 ||
        record.commit !== task.validated_commit || !Number.isFinite(Date.parse(record.ran_at)) ||
        !Array.isArray(record.runs) || record.runs.length !== profiles.length ||
        profiles.some((profile, index) => !runMatches(record.runs[index], profile))) {
      add("la evidencia no coincide con el commit, la huella o los perfiles exigidos");
    }
    if (JSON.stringify(record.scope) !== JSON.stringify(evidenceScope(task, tasks))) {
      add("la evidencia no liga el alcance actual de la tarea (base, ámbito o sustituciones): renovarla y revisar de nuevo");
    }
  } catch {
    add("falta evidencia regular y versionada");
  }
  // Una tarea APROBADA congela su comprobación en el commit de la aprobación: lo posterior ya es otra tarea.
  const later = await git.commits(task.validated_commit, ceiling);
  const inputs = profiles.flatMap((profile) => profile.inputs);
  if (later.some((commit) => commit.files.some((file) =>
    covers(file, inputs) || (covers(file, task.owned_paths) && changesImplementation(task, file))))) {
    add("evidencia obsoleta por cambios posteriores");
  }
  // Sin firmas: el informe exacto vinculado al commit y a la evidencia, la autoría por ruta y trailer, y la revisión
  // independiente del diff son la barrera. Los trailers detectan errores, no suplantaciones deliberadas.
  for (const review of (task.reviews ?? []).filter((item) => item.status === "REVISADA")) {
    try {
      if (!matchingReview(await git.blob(ceiling, reportPath(task, review)), review, task.evidence_sha256)) {
        add(`informe ambiguo o discrepante de ${actor(review)}`);
      }
    } catch {
      add(`falta informe de ${actor(review)}`);
    }
  }
}

export async function validateHistory(ledger, git, head, start = START) {
  if (!(await git.ancestor(start, head))) return ["el historial no contiene la base de adopción"];
  const commits = await git.commits(start, head);
  const errors = commitErrors(commits, ledger.tasks);
  const transitions = await ledgerTransitions(ledger, git, start, head);
  errors.push(...transitions.errors);
  for (const task of ledger.tasks) {
    const add = (error) => errors.push(`tarea ${task.id}: ${error}`);
    if (!(await git.ancestor(start, task.base_commit)) || !(await git.ancestor(task.base_commit, head))) {
      add("base_commit fuera del historial gobernado");
      continue;
    }
    const tagged = commits.filter((commit) => commit.tasks.includes(task.id));
    const range = new Set((await git.commits(task.base_commit, head)).map((commit) => commit.hash));
    if (tagged.some((commit) => !range.has(commit.hash))) add("base_commit excluye commits etiquetados con la tarea");
    if (task.status === terminal) {
      if (!(await git.ancestor(task.end_commit, head)) || !(await git.ancestor(task.base_commit, task.end_commit))) {
        add("end_commit fuera del historial o anterior a base_commit");
        continue;
      }
      // La sucesora revisa desde la base de la sustituida: así nada de lo heredado queda fuera de su revisión.
      const successor = ledger.tasks.find((item) => item.id === task.superseded_by);
      if (!successor) {
        add("superseded_by apunta a una tarea inexistente");
        continue;
      }
      if (!(await git.ancestor(successor.base_commit, task.base_commit))) {
        add("la sucesora no cubre los cambios heredados: su base_commit debe ser la de la sustituida o anterior");
      }
      // Una sucesora abre rondas nuevas: con el mismo implementador y revisiones ya terminadas, solo tras agotar la
      // última ronda de alguna plaza (la escalada que decide el usuario), para no reiniciar el contador a voluntad.
      if (successor.implementer === task.implementer && transitions.reviewed.has(task.id) &&
          ![...transitions.exhausted.keys()].some((key) => key.startsWith(`${task.id}\u0000`))) {
        add("sustituirse a sí mismo tras revisiones terminadas exige haber agotado la última ronda de una plaza");
      }
      const closed = new Set((await git.commits(task.base_commit, task.end_commit)).map((commit) => commit.hash));
      if (tagged.some((commit) => !closed.has(commit.hash))) add("una tarea SUSTITUIDA no admite más commits");
      continue;
    }
    const approvedAt = task.status === "APROBADA" ? transitions.approvedAt.get(task.id) : undefined;
    if (approvedAt) {
      const sealed = new Set((await git.commits(task.base_commit, approvedAt)).map((commit) => commit.hash));
      if (tagged.some((commit) => !sealed.has(commit.hash))) add("una tarea APROBADA no admite más commits");
      // Su evidencia se congela, pero lo que cambie después en sus rutas debe llevar evidencia vigente de otra tarea.
      for (const commit of await git.commits(approvedAt, head)) {
        const changed = commit.files.filter((file) => covers(file, task.owned_paths) && changesImplementation(task, file));
        if (!changed.length || commit.tasks.includes(task.id)) continue;
        if (commit.tasks.length === 1 && unregistered.has(commit.tasks[0]) && !changed.some(isHighRiskPath)) continue;
        // Si la tarea del commit se sustituyó, responde su sucesora activa, que cubre todo lo heredado.
        let owner = ledger.tasks.find((item) => item.id === commit.tasks[0] && commit.tasks.length === 1);
        for (const visited = new Set(); owner?.status === terminal && !visited.has(owner.id);) {
          visited.add(owner.id);
          owner = ledger.tasks.find((item) => item.id === owner.superseded_by);
        }
        if (!owner || owner.status === terminal || !advanced(owner) || !(await git.ancestor(commit.hash, owner.validated_commit))) {
          add(`cambio posterior a la aprobación sin evidencia de su tarea: ${commit.hash.slice(0, 10)}`);
        }
      }
    }
    const own = tagged.filter((commit) => range.has(commit.hash) && commit.files.some((file) => changesImplementation(task, file)));
    if (task.status !== "PLANIFICADA" && !own.length) add("no hay commits de implementación para la tarea");
    if (advanced(task)) await checkEvidence(task, ledger.tasks, git, approvedAt ?? head, own, add);
    // Aceptar el riesgo solo cabe en una plaza que agotó la última ronda con un veredicto registrado: no sirve para
    // saltarse una revisión que nunca se hizo.
    for (const review of (task.reviews ?? []).filter(acceptedRisk)) {
      const done = transitions.exhausted.get(`${task.id}\u0000${review.agent}`);
      if (!done) {
        add(`${review.agent}: risk_accepted solo tras agotar la última ronda con veredicto`);
        continue;
      }
      // El riesgo aceptado es el que el revisor señaló sobre esta evidencia: con otro commit u otra huella, otra
      // decisión. Y lo señaló quien ocupa la plaza, cuya independencia comprueba el registro vigente.
      if (done.reviewed_commit !== task.validated_commit || done.evidence_sha256 !== task.evidence_sha256) {
        add(`${review.agent}: el riesgo aceptado no cubre la evidencia vigente`);
        continue;
      }
      if (actor(done) !== actor(review)) {
        add(`${review.agent}: el autor de la ronda agotada no es el de la plaza`);
        continue;
      }
      let report = "";
      try {
        report = await git.blob(approvedAt ?? head, reportPath(task, done));
      } catch {
        report = "";
      }
      if (!matchingReview(report, done, task.evidence_sha256)) add(`falta el informe de la ronda agotada de ${actor(done)}`);
    }
  }
  return errors;
}

// Recorre todas las versiones del registro en orden topológico, incluidas las de ramas fusionadas (ediciones paralelas
// del registro en ramas distintas fallan cerradas): el
// corte de una sustitución se fija la primera vez, una tarea APROBADA no cambia y, una vez que una revisión termina en
// una ronda, solo se reabre con una ronda mayor, pase por los estados que pase.
async function ledgerTransitions(ledger, git, start, head) {
  const errors = [];
  const versions = [];
  for (const hash of await git.ledgerCommits(start, head)) {
    let version;
    try {
      version = parseLedger(await git.blob(hash, ".agents/review-ledger.yaml"));
    } catch {
      version = { errors: ["sin registro"] };
    }
    if (version.errors.length || !version.tasks?.length) {
      errors.push(`commit ${hash.slice(0, 10)}: registro ilegible en el historial gobernado`);
    } else versions.push({ hash, ledger: version });
  }
  versions.push({ hash: undefined, ledger });
  const closed = new Map();
  const approved = new Map();
  const approvedAt = new Map();
  const previous = new Map();
  const resolved = new Map();
  const highRisk = new Set();
  const holders = new Map();
  const exhausted = new Map();
  const reviewed = new Set();
  for (const { hash, ledger: version } of versions) {
    for (const task of version.tasks) {
      const add = (error) => errors.push(`tarea ${task.id}: ${error}`);
      // Una H no baja de nivel y una plaza de revisión no desaparece ni cambia de titular (el suplente va en
      // acting_agent): así nadie aprueba con un solo revisor borrando al que pidió cambios.
      if (highRisk.has(task.id) && task.risk !== "H") add("una tarea H no baja de nivel");
      if (task.risk === "H") highRisk.add(task.id);
      const current = new Set((task.reviews ?? []).map((review) => review.agent));
      for (const agent of holders.get(task.id) ?? []) {
        if (!current.has(agent)) add(`${agent}: una revisión registrada no desaparece ni cambia de titular`);
      }
      holders.set(task.id, new Set([...(holders.get(task.id) ?? []), ...current]));
      const cut = closed.get(task.id);
      if (cut !== undefined && (task.status !== terminal || `${task.end_commit}\u0000${task.superseded_by}` !== cut)) {
        add("una tarea SUSTITUIDA no se reabre ni desplaza su end_commit ni su sucesora");
      } else if (cut === undefined && task.status === terminal) closed.set(task.id, `${task.end_commit}\u0000${task.superseded_by}`);
      const sealed = approved.get(task.id);
      if (sealed !== undefined && JSON.stringify(task) !== sealed) add("una tarea APROBADA no cambia en el registro");
      else if (sealed === undefined && task.status === "APROBADA") {
        approved.set(task.id, JSON.stringify(task));
        if (hash) approvedAt.set(task.id, hash);
      }
      for (const review of task.reviews ?? []) {
        const key = `${task.id}\u0000${review.agent}`;
        const before = previous.get(key);
        const done = resolved.get(key);
        // Agotada la última ronda, la única salida distinta del veredicto es escalar al usuario en esa misma ronda.
        const escalatedAtLimit = done && round(done) === MAX_ROUNDS && round(review) === MAX_ROUNDS &&
          review.status === "PENDIENTE_INTERVENCION_HUMANA";
        if (escalatedAtLimit) exhausted.set(key, done);
        const reopened = done && !escalatedAtLimit && round(review) <= round(done) && (review.status !== "REVISADA" ||
          round(review) < round(done) || review.verdict !== done.verdict || review.reviewed_commit !== done.reviewed_commit);
        if ((before && round(review) < round(before)) || reopened) {
          add(`${review.agent}: una revisión solo se reabre en una ronda posterior`);
        }
        if (round(review) > (before ? round(before) : 0) + 1) {
          add(`${review.agent}: las rondas avanzan de una en una desde la primera`);
        } else if (round(review) > 1 && round(review) > (before ? round(before) : 0) && (!done || round(done) !== round(review) - 1)) {
          add(`${review.agent}: una plaza solo pasa de ronda tras un veredicto en la anterior`);
        }
        // Definitiva solo la escalada que siguió a un veredicto de la última ronda; la de cuota puede volver a pendiente.
        if (before?.status === "PENDIENTE_INTERVENCION_HUMANA" && exhausted.has(key) &&
            review.status !== "PENDIENTE_INTERVENCION_HUMANA") {
          add(`${review.agent}: la escalada en la última ronda es definitiva`);
        }
        if (round(review) > MAX_ROUNDS) add(`${review.agent}: ronda fuera de 1..${MAX_ROUNDS}: escalar al usuario`);
        previous.set(key, review);
        if (review.status === "REVISADA") reviewed.add(task.id);
        // Solo un veredicto válido resuelve la ronda: una REVISADA sin él no la consume.
        if (review.status === "REVISADA" && verdicts.has(review.verdict) && (!done || round(review) > round(done))) {
          resolved.set(key, { ...review, evidence_sha256: task.evidence_sha256 });
        }
      }
    }
  }
  return { errors: [...new Set(errors)], approvedAt, exhausted, reviewed };
}

// Condición para integrar en main, además de un historial válido: ninguna tarea abierta sin aprobar.
export function gateErrors(ledger) {
  return (ledger.tasks ?? []).filter((task) => task.status !== terminal && task.status !== "APROBADA")
    .map((task) => `tarea ${task.id}: ${task.status}, sin aprobar: no se integra en main`);
}

export async function main(args, root) {
  const git = createGit(root);
  // --informative se conserva como alias de --authorship para la CI. --gate es la comprobación previa a integrar en
  // main: además del historial, exige que toda tarea no sustituida esté APROBADA.
  const gate = args.length === 1 && args[0] === "--gate";
  const history = gate || (args.length === 1 && ["--authorship", "--informative"].includes(args[0]));
  const name = args[1]?.trim().toLowerCase();
  const pending = args.length === 2 && args[0] === "--pending" && [...agents.keys()].some((agent) => agent.toLowerCase() === name);
  if (args.length && !history && !pending) {
    throw new Error("uso: validate-review-ledger.mjs [--authorship | --informative | --gate | --pending AGENTE]");
  }
  const head = history ? await git.head() : undefined;
  const load = (file) => history ? git.blob(head, file) : readFile(path.join(root, file), "utf8");
  const ledger = parseLedger(await load(".agents/review-ledger.yaml"));
  const errors = validateStructure(ledger, await load("HANDOFF.md"));
  if (history && !errors.length) errors.push(...await validateHistory(ledger, git, head, START));
  const open = (ledger.tasks ?? []).filter((task) => task.status !== terminal);
  if (gate) errors.push(...gateErrors(ledger));
  if (errors.length) throw new Error(errors.join("\n"));
  if (history && !gate) {
    const unapproved = open.filter((task) => task.status !== "APROBADA").map((task) => `${task.id} (${task.status})`);
    if (unapproved.length) console.log(`Sin aprobar (no integrable en main): ${unapproved.join("; ")}`);
  }
  if (pending) {
    for (const task of open) {
      for (const review of task.reviews ?? []) {
        if (review.status === "PENDIENTE" && actor(review).toLowerCase() === name) {
          console.log(`${task.id} · ${actor(review)} · ${review.scope}`);
        }
      }
    }
    return;
  }
  const escalated = open.flatMap((task) => (task.reviews ?? [])
    .filter((review) => review.status === "PENDIENTE_INTERVENCION_HUMANA" && !acceptedRisk(review)).map((review) => `${task.id} · ${review.agent}`));
  console.log(`Gobernanza: ${ledger.tasks.length} tarea(s). ${history ? "Historial y evidencia comprobados en " + head : "Estructura comprobada."}`);
  if (escalated.length) console.log(`Pendiente de decisión del usuario: ${escalated.join("; ")}`);
  const accepted = open.flatMap((task) => (task.reviews ?? []).filter(acceptedRisk)
    .map((review) => `${task.id} · ${review.agent}: ${review.risk_accepted}`));
  if (accepted.length) console.log(`Riesgo aceptado por el usuario: ${accepted.join("; ")}`);
}

const script = fileURLToPath(import.meta.url);
if (process.argv[1] && path.resolve(process.argv[1]) === script) {
  main(process.argv.slice(2), path.resolve(path.dirname(script), "../../..")).catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
