import { spawnSync } from "node:child_process";
import { writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createGit } from "./git.mjs";
import { EVIDENCE_DIR, SUITE } from "./validate-review-ledger.mjs";

export const PILOT_BRANCH = "codex/piloto-gobernanza-sin-despliegue";

export function pilotContext(branch, dirty, upstream) {
  if (branch !== PILOT_BRANCH) throw new Error("el piloto solo se ejecuta en su rama local autorizada");
  if (upstream) throw new Error("el piloto local requiere una rama sin upstream");
  if (dirty) throw new Error("el piloto requiere un árbol limpio para vincular la evidencia al commit");
}

async function main(root) {
  const git = createGit(root);
  const branch = (await git.run("branch", "--show-current")).trim();
  const dirty = (await git.run("status", "--porcelain")).trim();
  const upstream = (await git.run("for-each-ref", "--format=%(upstream)", `refs/heads/${PILOT_BRANCH}`)).trim();
  pilotContext(branch, dirty, upstream);
  const commit = await git.head();
  const timestamp = new Date();
  const execution = spawnSync(process.execPath, SUITE.split(" ").slice(1), {
    cwd: root, encoding: "utf8", timeout: 120000, maxBuffer: 1024 * 1024,
  });
  if (execution.stdout) process.stdout.write(execution.stdout);
  if (execution.stderr) process.stderr.write(execution.stderr);
  if (execution.error || execution.status !== 0) throw new Error("la suite no completó satisfactoriamente el piloto");
  const count = (name) => {
    const raw = execution.stdout.match(new RegExp(`^# ${name} (\\d+)\\r?$`, "m"));
    if (!raw) throw new Error(`el resultado TAP no declara ${name}`);
    return Number(raw[1]);
  };
  const report = {
    commit, command: SUITE, ran_at: timestamp.toISOString(), exit_code: execution.status,
    test_count: count("tests"), passed: count("pass"), failed: count("fail"),
    cancelled: count("cancelled"), skipped: count("skipped"), todo: count("todo"),
    duration_ms: Date.now() - timestamp.getTime(),
  };
  if (!report.test_count || report.passed !== report.test_count ||
      report.failed || report.cancelled || report.skipped || report.todo || report.duration_ms > 120000) {
    throw new Error("el resultado incumple los criterios del piloto");
  }
  if (commit !== await git.head() || (await git.run("status", "--porcelain")).trim()) {
    throw new Error("el árbol cambió durante el piloto");
  }
  const record = path.join(root, EVIDENCE_DIR, "gov-2026-09-17.json");
  await writeFile(record, JSON.stringify(report, null, 2) + "\n", { flag: "wx" });
  console.log(`Evidencia registrada sobre ${commit} en ${report.duration_ms} ms.`);
}

const script = fileURLToPath(import.meta.url);
if (process.argv[1] && path.resolve(process.argv[1]) === script) {
  main(path.resolve(path.dirname(script), "../../..")).catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
