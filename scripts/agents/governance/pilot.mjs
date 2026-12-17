import { spawnSync } from "node:child_process";
import { randomUUID } from "node:crypto";
import { lstat, readFile, realpath, rename, unlink, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createGit } from "./git.mjs";
import { EVIDENCE_DIR, evidenceScope, parseLedger, requiredProfiles } from "./validate-review-ledger.mjs";

const PROTECTED = new Set(["", "main", "master"]);
const TASK_ID = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

// La evidencia solo se genera en una rama de trabajo (nunca main, master ni HEAD separado) con el árbol limpio.
export function pilotContext(branch, dirty) {
  if (PROTECTED.has(branch)) throw new Error("la evidencia solo se genera en una rama de trabajo, nunca en main, master ni HEAD separado");
  if (dirty) throw new Error("se requiere un árbol limpio para vincular la evidencia al commit");
}

async function checkContext(git) {
  const branch = (await git.run("branch", "--show-current")).trim();
  // --untracked-files=all: status.showUntrackedFiles=no no puede ocultar archivos sin seguimiento.
  const dirty = (await git.run("status", "--porcelain", "--untracked-files=all")).trim();
  pilotContext(branch, dirty);
}

// Resultado de un perfil. Los perfiles TAP (gobernanza) además declaran sus totales una sola vez y sin omisiones.
export function runResult(profile, execution, duration) {
  if (execution.error || execution.status !== 0) throw new Error(`la suite ${profile.id} no terminó correctamente`);
  const run = { profile: profile.id, command: profile.command, exit_code: execution.status, duration_ms: duration };
  if (!Number.isInteger(duration) || duration < 0 || duration > profile.maxMs) {
    throw new Error(`el resultado de ${profile.id} incumple los criterios de la suite`);
  }
  if (!profile.tap) return run;
  const count = (name) => {
    const raw = [...(execution.stdout ?? "").matchAll(new RegExp(`^# ${name} (\\d+)\\r?$`, "gm"))];
    if (raw.length !== 1) throw new Error(`el resultado TAP debe declarar ${name} una vez`);
    return Number(raw[0][1]);
  };
  Object.assign(run, { test_count: count("tests"), passed: count("pass"), failed: count("fail"),
    cancelled: count("cancelled"), skipped: count("skipped"), todo: count("todo") });
  if (!run.test_count || run.passed !== run.test_count || run.failed || run.cancelled || run.skipped || run.todo) {
    throw new Error(`el resultado de ${profile.id} incumple los criterios de la suite`);
  }
  return run;
}

export async function registerEvidence(root, taskId, report) {
  if (!TASK_ID.test(taskId)) throw new Error("identificador de tarea inválido");
  const evidence = `${taskId}.json`;
  const canonicalRoot = await realpath(root);
  const directory = path.join(canonicalRoot, EVIDENCE_DIR);
  if (await realpath(directory) !== directory) throw new Error("el directorio de evidencia atraviesa un enlace");
  const record = path.join(directory, evidence);
  try {
    const existing = await lstat(record);
    if (!existing.isFile() || existing.nlink !== 1) throw new Error("la evidencia existente debe ser un archivo regular sin enlaces");
  } catch (error) {
    if (error.code !== "ENOENT") throw error;
  }
  const temporary = path.join(directory, `.${evidence}.${randomUUID()}.tmp`);
  try {
    await writeFile(temporary, JSON.stringify(report, null, 2) + "\n", { flag: "wx" });
    await rename(temporary, record);
  } finally {
    await unlink(temporary).catch((error) => { if (error.code !== "ENOENT") throw error; });
  }
}

export async function runPilot(root, git, taskId, runSuite) {
  if (!TASK_ID.test(taskId ?? "")) throw new Error("uso: pilot.mjs --task <id>");
  await checkContext(git);
  const ledger = parseLedger(await readFile(path.join(root, ".agents/review-ledger.yaml"), "utf8"));
  const task = ledger.tasks?.find((item) => item.id === taskId);
  if (ledger.errors.length || !task) throw new Error(`la tarea ${taskId} no está en un registro válido`);
  const { profiles, error } = requiredProfiles(task);
  // Sin perfiles (p. ej. solo documentación) la evidencia liga el commit sin ejecutar ninguna suite.
  if (error) throw new Error(error);
  const commit = await git.head();
  const ranAt = new Date();
  const runs = [];
  for (const profile of profiles) {
    const started = Date.now();
    const execution = await runSuite(profile);
    runs.push(runResult(profile, execution, Date.now() - started));
  }
  if (commit !== await git.head()) throw new Error("el commit cambió durante la ejecución");
  await checkContext(git);
  const report = { commit, ran_at: ranAt.toISOString(), scope: evidenceScope(task, ledger.tasks), runs };
  await registerEvidence(root, taskId, report);
  return report;
}

// Los comandos salen de la tabla constante PROFILES, nunca de la entrada ni del registro.
function execute(root, profile) {
  const cwd = path.join(root, profile.cwd);
  const [program, ...args] = profile.command.split(" ");
  if (profile.tap) {
    const execution = spawnSync(process.execPath, args, {
      cwd, encoding: "utf8", timeout: profile.maxMs, maxBuffer: 1024 * 1024,
    });
    if (execution.stdout) process.stdout.write(execution.stdout);
    if (execution.stderr) process.stderr.write(execution.stderr);
    return execution;
  }
  // Windows solo lanza los .cmd de mvn y gradle a través de cmd.exe; fuera de Windows no hay shell.
  const options = { cwd, stdio: "inherit", timeout: profile.maxMs };
  // Falso positivo de Semgrep (detect-child-process) en las dos llamadas: programa y argumentos son constantes de
  // PROFILES, sin entrada externa.
  if (process.platform === "win32") return spawnSync(profile.command, { ...options, shell: true }); // nosemgrep
  return spawnSync(program, args, options); // nosemgrep
}

async function main(root, args) {
  const taskId = args.length === 2 && args[0] === "--task" ? args[1] : undefined;
  const report = await runPilot(root, createGit(root), taskId, (profile) => execute(root, profile));
  const summary = report.runs.map((run) => `${run.profile} ${run.duration_ms} ms`).join(", ");
  console.log(`Evidencia de ${taskId} registrada sobre ${report.commit}: ${summary}.`);
}

const script = fileURLToPath(import.meta.url);
if (process.argv[1] && path.resolve(process.argv[1]) === script) {
  main(path.resolve(path.dirname(script), "../../.."), process.argv.slice(2)).catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
