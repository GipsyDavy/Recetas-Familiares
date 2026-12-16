import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createGit, reviewerTrust, SHA } from "./git.mjs";
import { isHighRiskPath } from "./risk-surfaces.mjs";

export const START = "d40e83a2121df53090581043d36a6491422614ec";
export const EVIDENCE_DIR = "docs/operations/validation";
export const SUITE = "node --test --test-reporter=tap scripts/agents/governance/governance.test.mjs";
const statuses = ["PLANIFICADA", "IMPLEMENTADA", "VALIDADA", "REVISADA", "APROBADA"];
const agents = new Map([["Claude Code", "claude-code"], ["Codex", "codex"], ["Google Antigravity", "antigravity"]]);
const verdicts = new Set(["APROBADA", "APROBADA_CON_RESERVAS", "CAMBIOS_REQUERIDOS", "RECHAZADA"]);
const coordination = new Set([".agents/review-ledger.yaml", "HANDOFF.md"]);
const pilotScope = ["AGENTS.md", "CLAUDE.md", "GEMINI.md", ".agents", "scripts/agents",
  ".github/workflows/governance-pilot.yml", "docs/operations"];
const suiteInputs = new Set([".github/workflows/backend-ci-cd.yml"]);
const scalarTask = new Set(["name", "risk", "subsystem", "status", "implementer", "base_commit", "blockers_open", "validated_commit", "evidence_sha256"]);
const scalarReview = new Set(["scope", "status", "verdict", "requested_by", "reviewed_commit"]);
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
  for (const [index, raw] of text.replace(/^\uFEFF/, "").split(/\r?\n/).entries()) {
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
const evidencePath = (task) => `${EVIDENCE_DIR}/${task.id}.json`;
const reportPath = (task, reviewer) => `${EVIDENCE_DIR}/${task.id}/${agents.get(reviewer.agent)}.md`;
const authorshipPath = (task) => `${EVIDENCE_DIR}/${task.id}/autoria-sin-firma.txt`;
const custodian = "Responsable";

function checkReviews(task, add) {
  const reviewers = task.reviews ?? [];
  if (task.risk === "H" && reviewers.length < 2) add("una tarea H requiere dos revisores");
  const seen = new Set();
  for (const review of reviewers) {
    if (!agents.has(review.agent) || !nonempty(review.scope)) add("revisor o alcance inválido");
    if (review.agent === task.implementer || seen.has(review.agent)) add("revisión no independiente");
    seen.add(review.agent);
    if (review.status === "PENDIENTE") {
      if (!agents.has(review.requested_by) || review.verdict || review.reviewed_commit) add("revisión pendiente inconsistente");
    } else if (review.status === "REVISADA") {
      if (!advanced(task) || !verdicts.has(review.verdict) || review.reviewed_commit !== task.validated_commit) {
        add("revisión sin veredicto o sobre un commit que no coincide con la validación");
      }
    } else add("estado de revisión inválido");
  }
  if (["REVISADA", "APROBADA"].includes(task.status) && reviewers.some((review) => review.status !== "REVISADA")) {
    add("quedan revisiones pendientes");
  }
  if (task.status === "APROBADA" && (task.blockers_open !== 0 || !reviewers.length ||
      reviewers.some((review) => !["APROBADA", "APROBADA_CON_RESERVAS"].includes(review.verdict)))) {
    add("la aprobación exige cero bloqueantes y veredictos favorables");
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
        !["M", "H"].includes(task.risk) || !statuses.includes(task.status) ||
        !Number.isSafeInteger(task.blockers_open) || task.blockers_open < 0 || !SHA.test(task.base_commit)) {
      add("metadatos obligatorios inválidos");
    }
    const scope = task.owned_paths ?? [];
    if (!scope.length || scope.some((file) => !canonical(file)) || new Set(scope).size !== scope.length) add("owned_paths inválidas");
    if (task.risk !== "H" && scope.some((file) => typeof file === "string" && isHighRiskPath(file))) add("ruta de nivel H");
    if (advanced(task) && (!SHA.test(task.validated_commit) || !digestPattern.test(task.evidence_sha256))) {
      add("falta evidencia vinculada al commit o su SHA-256");
    }
    checkReviews(task, add);
  }
  const markers = [...handoff.matchAll(/^\*\*Tarea activa:\*\* `([a-z0-9-]+)`\s*$/gm)];
  if (markers.length !== 1 || !ids.has(markers[0][1])) errors.push("HANDOFF.md requiere una única tarea activa registrada");
  return errors;
}

function sameTaskFile(task, file) {
  return covers(file, task.owned_paths) || coordination.has(file) ||
    file === evidencePath(task) || file === authorshipPath(task) ||
    task.reviews?.some((review) => reportPath(task, review) === file);
}

function changesImplementation(task, file) {
  return !coordination.has(file) && file !== evidencePath(task) && file !== authorshipPath(task) &&
    !task.reviews?.some((review) => reportPath(task, review) === file);
}

export function commitErrors(commits, tasks) {
  const errors = [];
  const taskMap = new Map(tasks.map((task) => [task.id, task]));
  for (const commit of commits) {
    const add = (error) => errors.push(`commit ${commit.hash.slice(0, 10)}: ${error}`);
    if (commit.parents.length !== 1 || commit.tasks.length !== 1 || commit.authors.length !== 1 ||
        (!agents.has(commit.authors[0]) && commit.authors[0] !== custodian)) {
      add("se requiere un commit lineal con un único Task y Agent reconocidos");
      continue;
    }
    const [taskId] = commit.tasks;
    const [author] = commit.authors;
    if (taskId === "L") {
      if (author === custodian) add("el responsable solo registra constancias de autoría");
      if (commit.files.some(isHighRiskPath)) add("una tarea L no puede afectar rutas H");
      continue;
    }
    const task = taskMap.get(taskId);
    if (!task) {
      add(`Task desconocida ${taskId}`);
      continue;
    }
    if (author === custodian && (commit.files.length !== 1 || commit.files[0] !== authorshipPath(task))) {
      add("el responsable solo registra la constancia de autoría de la tarea");
    }
    for (const file of commit.files) {
      if (!sameTaskFile(task, file)) add(`ruta fuera del alcance de ${taskId}: ${file}`);
      if (!coordination.has(file) && task.risk !== "H" && isHighRiskPath(file)) add(`ruta de nivel H: ${file}`);
      const report = task.reviews?.find((review) => reportPath(task, review) === file);
      const expected = file === authorshipPath(task) ? custodian : report?.agent ?? task.implementer;
      if (!coordination.has(file) && author !== expected) {
        add(`autor no habilitado para ${file}`);
      }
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

export function unsignedStatement(task, unsigned) {
  return [`Task: ${task.id}`, `Implementador: ${task.implementer}`, `Base: ${task.base_commit}`,
    `Validado: ${task.validated_commit}`, ...[...unsigned].sort().map((commit) => `Commit sin firma: ${commit}`), ""].join("\n");
}

async function checkImplementationIdentity(task, git, head, own, trust) {
  if (!trust) throw new Error("falta un ancla confiable para acreditar autoría y revisión");
  const unsigned = await git.unsignedImplementation(own, task.implementer, agents.get(task.implementer), trust);
  if (!unsigned.length) return;
  const file = authorshipPath(task);
  const statement = await git.blob(head, file).catch(() => null);
  if (statement?.replaceAll("\r\n", "\n") !== unsignedStatement(task, unsigned) ||
      !(await git.attestedFile(head, file, custodian, "responsable", trust))) {
    throw new Error("los commits sin firma requieren una constancia exacta y firmada por el responsable");
  }
}

async function checkEvidence(task, git, head, own, add, { trust, informative }) {
  if (task.subsystem !== "gobernanza" || task.owned_paths.some((file) => !covers(file, pilotScope))) {
    add("el piloto solo admite evidencia de gobernanza; falta un perfil autorizado para este módulo");
    return;
  }
  if (!own.some((commit) => commit.hash === task.validated_commit)) {
    add("el commit validado no es una implementación de esta tarea");
    return;
  }
  try {
    const evidence = await git.blob(head, evidencePath(task));
    const record = JSON.parse(evidence);
    if (createHash("sha256").update(evidence).digest("hex") !== task.evidence_sha256 ||
        record.commit !== task.validated_commit || record.command !== SUITE || record.exit_code !== 0 ||
        !Number.isFinite(Date.parse(record.ran_at)) || !Number.isInteger(record.test_count) ||
        record.test_count < 1 || record.passed !== record.test_count || record.failed !== 0 ||
        record.skipped !== 0 || record.todo !== 0 || record.cancelled !== 0 ||
        !Number.isInteger(record.duration_ms) || record.duration_ms < 0 || record.duration_ms > 120000) {
      add("la evidencia no coincide con el commit, la huella o los criterios del piloto");
    }
  } catch {
    add("falta evidencia regular y versionada");
  }
  const later = await git.commits(task.validated_commit, head);
  if (later.some((commit) => commit.files.some((file) =>
    suiteInputs.has(file) || (covers(file, task.owned_paths) && changesImplementation(task, file))))) {
    add("evidencia obsoleta por cambios posteriores");
  }
  const completed = (task.reviews ?? []).filter((review) => review.status === "REVISADA");
  if (completed.length && !informative) {
    try {
      await checkImplementationIdentity(task, git, head, own, trust);
    } catch (error) {
      add(`autoría no acreditada: ${error.message}`);
    }
  }
  for (const review of completed) {
    const file = reportPath(task, review);
    try {
      const report = await git.blob(head, file);
      if (!matchingReview(report, review, task.evidence_sha256)) add(`informe ambiguo o discrepante de ${review.agent}`);
      else if (!informative && !(await git.attestedFile(head, file, review.agent, agents.get(review.agent), trust))) {
        add(`revisión sin firma confiable de ${review.agent}`);
      }
    } catch {
      add(`falta informe de ${review.agent}`);
    }
  }
}

export async function validateHistory(ledger, git, head, start = START, reviewPolicy = {}) {
  if (!(await git.ancestor(start, head))) return ["el historial no contiene la base de adopción"];
  const commits = await git.commits(start, head);
  const errors = commitErrors(commits, ledger.tasks);
  for (const task of ledger.tasks) {
    const add = (error) => errors.push(`tarea ${task.id}: ${error}`);
    if (!(await git.ancestor(start, task.base_commit)) || !(await git.ancestor(task.base_commit, head))) {
      add("base_commit fuera del historial gobernado");
      continue;
    }
    const tagged = commits.filter((commit) => commit.tasks.includes(task.id));
    const range = new Set((await git.commits(task.base_commit, head)).map((commit) => commit.hash));
    if (tagged.some((commit) => !range.has(commit.hash))) add("base_commit excluye commits etiquetados con la tarea");
    const own = tagged.filter((commit) => range.has(commit.hash) && commit.files.some((file) => changesImplementation(task, file)));
    if (task.status !== "PLANIFICADA" && !own.length) add("no hay commits de implementación para la tarea");
    if (advanced(task)) await checkEvidence(task, git, head, own, add, reviewPolicy);
  }
  return errors;
}

export async function main(args, root) {
  const git = createGit(root);
  const informative = args.length === 1 && args[0] === "--informative";
  const trustPath = args[0] === "--authorship" && args[1] === "--trust-file" && args.length === 3 ? args[2] : null;
  const history = informative || (args[0] === "--authorship" && (args.length === 1 || trustPath));
  const name = args[1]?.trim().toLowerCase();
  const pending = args.length === 2 && args[0] === "--pending" && [...agents.keys()].some((agent) => agent.toLowerCase() === name);
  if (args.length && !history && !pending) throw new Error("uso: validate-review-ledger.mjs [--authorship [--trust-file ARCHIVO] | --informative | --pending AGENTE]");
  const head = history ? await git.head() : undefined;
  const load = (file) => history ? git.blob(head, file) : readFile(path.join(root, file), "utf8");
  const ledger = parseLedger(await load(".agents/review-ledger.yaml"));
  const errors = validateStructure(ledger, await load("HANDOFF.md"));
  if (history && !errors.length) {
    const trust = trustPath ? await reviewerTrust(trustPath, root, git) : undefined;
    errors.push(...await validateHistory(ledger, git, head, START, { informative, trust }));
  }
  if (errors.length) throw new Error(errors.join("\n"));
  if (pending) {
    for (const task of ledger.tasks) {
      for (const review of task.reviews ?? []) {
        if (review.status === "PENDIENTE" && review.agent.toLowerCase() === name) {
          console.log(`${task.id} · ${review.agent} · ${review.scope}`);
        }
      }
    }
  } else if (informative) {
    console.log(`Comprobación informativa en ${head}: historial, evidencia y formato de informes. Firmas de revisión no verificadas.`);
  } else console.log(`Gobernanza: ${ledger.tasks.length} tarea(s). ${history ? "Historial y evidencia comprobados en " + head : "Estructura comprobada."}`);
}

const script = fileURLToPath(import.meta.url);
if (process.argv[1] && path.resolve(process.argv[1]) === script) {
  main(process.argv.slice(2), path.resolve(path.dirname(script), "../../..")).catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
