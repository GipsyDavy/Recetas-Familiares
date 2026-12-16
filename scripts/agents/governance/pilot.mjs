import { spawnSync } from "node:child_process";
import { randomUUID } from "node:crypto";
import { lstat, realpath, rename, unlink, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createGit } from "./git.mjs";
import { EVIDENCE_DIR, SUITE } from "./validate-review-ledger.mjs";

export const PILOT_BRANCH = "codex/piloto-gobernanza-sin-despliegue";
const evidence = "gov-2026-09-17.json";

export function pilotContext(branch, dirty, upstream) {
  if (branch !== PILOT_BRANCH) throw new Error("el piloto solo se ejecuta en su rama local autorizada");
  if (upstream) throw new Error("el piloto local requiere una rama sin upstream");
  if (dirty) throw new Error("el piloto requiere un árbol limpio para vincular la evidencia al commit");
}

async function checkContext(git) {
  const branch = (await git.run("branch", "--show-current")).trim();
  const dirty = (await git.run("status", "--porcelain")).trim();
  const upstream = (await git.run("for-each-ref", "--format=%(upstream)", `refs/heads/${PILOT_BRANCH}`)).trim();
  pilotContext(branch, dirty, upstream);
}

export function pilotResult(execution, commit, timestamp, duration) {
  if (execution.error || execution.status !== 0) throw new Error("la suite no completó satisfactoriamente el piloto");
  const count = (name) => {
    const raw = [...execution.stdout.matchAll(new RegExp(`^# ${name} (\\d+)\\r?$`, "gm"))];
    if (raw.length !== 1) throw new Error(`el resultado TAP debe declarar ${name} una vez`);
    return Number(raw[0][1]);
  };
  const report = {
    commit, command: SUITE, ran_at: timestamp.toISOString(), exit_code: execution.status,
    test_count: count("tests"), passed: count("pass"), failed: count("fail"),
    cancelled: count("cancelled"), skipped: count("skipped"), todo: count("todo"),
    duration_ms: duration,
  };
  if (!report.test_count || report.passed !== report.test_count ||
      report.failed || report.cancelled || report.skipped || report.todo ||
      !Number.isInteger(duration) || duration < 0 || duration > 120000) {
    throw new Error("el resultado incumple los criterios del piloto");
  }
  return report;
}

export async function registerEvidence(root, report) {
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

export async function runPilot(root, git, runSuite) {
  await checkContext(git);
  const commit = await git.head();
  const timestamp = new Date();
  const execution = await runSuite();
  const result = pilotResult(execution, commit, timestamp, Date.now() - timestamp.getTime());
  if (commit !== await git.head()) throw new Error("el commit cambió durante el piloto");
  await checkContext(git);
  await registerEvidence(root, result);
  return result;
}

async function main(root) {
  const report = await runPilot(root, createGit(root), () => {
    const execution = spawnSync(process.execPath, SUITE.split(" ").slice(1), {
      cwd: root, encoding: "utf8", timeout: 120000, maxBuffer: 1024 * 1024,
    });
    if (execution.stdout) process.stdout.write(execution.stdout);
    if (execution.stderr) process.stderr.write(execution.stderr);
    return execution;
  });
  console.log(`Evidencia registrada sobre ${report.commit} en ${report.duration_ms} ms.`);
}

const script = fileURLToPath(import.meta.url);
if (process.argv[1] && path.resolve(process.argv[1]) === script) {
  main(path.resolve(path.dirname(script), "../../..")).catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
