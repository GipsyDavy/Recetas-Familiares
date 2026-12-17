import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { copyFileSync, linkSync, mkdirSync, mkdtempSync, readFileSync, rmSync, symlinkSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { isHighRiskPath } from "./risk-surfaces.mjs";
import { createGit } from "./git.mjs";
import { pilotContext, registerEvidence, runPilot, runResult } from "./pilot.mjs";
import { commitErrors, gateErrors, main, parseLedger, PROFILES, requiredProfiles, SUITE, validateHistory,
  validateStructure } from "./validate-review-ledger.mjs";

const start = "a".repeat(40);
const work = "b".repeat(40);
const head = "c".repeat(40);
const handoff = "**Tarea activa:** `piloto`\n";
const root = new URL("../../../", import.meta.url);
const read = (file) => readFileSync(new URL(file, root), "utf8").replaceAll("\r\n", "\n");
const source = `version: 2
tasks:
  - id: "piloto"
    name: "Piloto"
    risk: "H"
    subsystem: "gobernanza"
    status: "IMPLEMENTADA"
    implementer: "Codex"
    base_commit: "${start}"
    blockers_open: 0
    owned_paths:
      - "scripts/agents"
    reviews:
      - agent: "Claude Code"
        scope: "Integración"
        status: "PENDIENTE"
        requested_by: "Codex"
      - agent: "Google Antigravity"
        scope: "Riesgos"
        status: "PENDIENTE"
        requested_by: "Codex"
`;
const governanceRun = { profile: "gobernanza", command: SUITE, exit_code: 0, duration_ms: 1000, test_count: 21,
  passed: 21, failed: 0, skipped: 0, todo: 0, cancelled: 0 };
const validReport = JSON.stringify({ commit: work, ran_at: "2026-12-16T17:00:00Z",
  scope: { base_commit: start, owned_paths: ["scripts/agents"], supersedes: [] }, runs: [governanceRun] });
const LEDGER = ".agents/review-ledger.yaml";
// Versiones del registro en la cadena de primeros padres, derivadas de los commits que devuelva el doble de Git.
async function ledgerCommits(base, end) {
  return (await this.commits(base, end)).filter((commit) => commit.files.includes(LEDGER)).reverse()
    .map((commit) => commit.hash);
}
const digest = createHash("sha256").update(validReport).digest("hex");
const reviewReport = `Commit: ${work}\nVeredicto: APROBADA\nEvidencia-SHA256: ${digest}\n`;
const implemented = () => parseLedger(source);
const validated = () => parseLedger(source.replace('"IMPLEMENTADA"', '"VALIDADA"')
  .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${digest}"\n    owned_paths:`));
const changes = (overrides = {}) => ({
  hash: work, parents: [start], tasks: ["piloto"], authors: ["Codex"],
  files: ["scripts/agents/example.mjs"], ...overrides,
});
const fakeGit = (commits = [changes()], later = [], blob = validReport) => ({
  ancestor: async () => true,
  ledgerCommits,
  commits: async (base) => base === work ? later : commits,
  blob: async () => {
    if (blob === null) throw new Error("archivo ausente");
    return blob;
  },
});

test("admite tareas planificadas sin implementación y valida un relevo único", async () => {
  const ledger = parseLedger(source.replace('"IMPLEMENTADA"', '"PLANIFICADA"'));
  assert.deepEqual(validateStructure(ledger, handoff), []);
  assert.deepEqual(await validateHistory(ledger, fakeGit([]), start, start), []);
  assert.match(validateStructure(ledger, handoff + handoff).join(), /única tarea/);
});

test("rechaza estados duplicados en la tarea y en una revisión", () => {
  assert.match(validateStructure(parseLedger(source.replace(
    '    status: "IMPLEMENTADA"', '    status: "PLANIFICADA"\n    status: "IMPLEMENTADA"')), handoff).join(), /campo duplicado status/);
  assert.match(validateStructure(parseLedger(source.replace(
    '        status: "PENDIENTE"', '        status: "PENDIENTE"\n        status: "PENDIENTE"')), handoff).join(), /campo duplicado status/);
});

test("rechaza una ruta de alcance no canónica y los bloques duplicados", () => {
  assert.match(validateStructure(parseLedger(source.replace('"scripts/agents"', '"scripts/../agents"')), handoff).join(), /owned_paths inválidas/);
  assert.match(validateStructure(parseLedger(source.replace("    owned_paths:", "    owned_paths:\n    owned_paths:")), handoff).join(), /campo duplicado owned_paths/);
});

test("VALIDADA requiere evidencia y rechaza revisión sobre otro commit", () => {
  const noEvidence = parseLedger(source.replace('"IMPLEMENTADA"', '"VALIDADA"'));
  assert.match(validateStructure(noEvidence, handoff).join(), /falta evidencia/);
  const ledger = validated();
  Object.assign(ledger.tasks[0].reviews[0], { status: "REVISADA", verdict: "APROBADA", reviewed_commit: head });
  assert.match(validateStructure(ledger, handoff).join(), /no coincide/);
});

test("rechaza autorrevisión, duplicidad de revisores y cierre prematuro", () => {
  const ledger = validated();
  Object.assign(ledger.tasks[0], { status: "APROBADA", blockers_open: 1 });
  for (const review of ledger.tasks[0].reviews) review.agent = "Codex";
  const output = validateStructure(ledger, handoff).join();
  assert.match(output, /no independiente/);
  assert.match(output, /revisiones pendientes/);
  assert.match(output, /cero bloqueantes/);
});

test("aplica clasificación H a las superficies reales y conserva documentación ligera", () => {
  for (const file of [".github/workflows/backend-ci-cd.yml", "scripts/backend/deploy-backend-ci.sh",
    "android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/RecetasDatabase.kt",
    "android/app/schemas/org.example.Room/3.json", "docs/operations/validation/task.json",
    "desktop/src/main/java/org/example/api/dto/StockDtos.java", "ios/gradle/libs.versions.toml",
    "infra/backend/recetas-backend.service", "HANDOFF.md", "database/example.sql",
    "android/app/src/main/AndroidManifest.xml", "ios/Info.plist", "ios/project.pbxproj", "ios/app.entitlements",
    "backend/Dockerfile", "android/local.properties", "android/app/src/main/res/xml/network_security_config.xml",
    ".env", "ops/ca.pem", "ops/key.key", "ios/signing.p12",
    "android/app/src/main/java/org/example/data/remote/RecetasApi.kt", "android/app/src/main/java/org/example/data/local/RecipeDao.kt",
    "desktop/src/main/java/org/example/service/TokenStore.java", "backend/src/main/java/org/example/config/CorsConfig.java",
    "backend/src/main/java/org/example/chat/ChatHandler.java", "backend/src/main/java/org/example/config/WebSocketConfig.java",
    "herztner/notas.txt", "infra/wg0.conf", "ios/composeApp/src/iosMain/kotlin/KeychainStore.kt"]) assert.ok(isHighRiskPath(file), file);
  for (const file of ["docs/guia.md", "docs/gradle.md", "docs/media/guia.md", "docs/family/flujos.md", "docs/exampleDto.md",
    "docs/chat/guia.md", "android/app/src/main/java/org/example/ui/RecipeCard.kt"]) {
    assert.equal(isHighRiskPath(file), false, file);
  }
  const ledger = implemented();
  ledger.tasks[0].risk = "M";
  assert.match(validateStructure(ledger, handoff).join(), /ruta de nivel H/);
});

test("rechaza cambios H declarados L, commits sin trazabilidad y merges", () => {
  assert.match(commitErrors([changes({ tasks: ["L"] })], []).join(), /tarea L/);
  assert.match(commitErrors([changes({ authors: [] })], []).join(), /Task y Agent/);
  assert.match(commitErrors([changes({ parents: [start, work] })], []).join(), /lineal/);
  assert.deepEqual(commitErrors([changes({ tasks: ["L"], files: ["docs/guia.md"] })], []), []);
});

test("exige un commit propio para una tarea implementada", async () => {
  const errors = await validateHistory(implemented(), fakeGit([]), head, start);
  assert.match(errors.join(), /no hay commits de implementación/);
});

test("rechaza cambios fuera del alcance y autores ajenos en el commit de la tarea", () => {
  const errors = commitErrors([changes({
    authors: ["Claude Code"], files: ["scripts/agents/example.mjs", "docs/no-previsto.md"],
  })], implemented().tasks);
  assert.match(errors.join(), /fuera del alcance/);
  assert.match(errors.join(), /autor no habilitado/);
});

test("no atribuye al piloto un commit de otra tarea con ámbito independiente", async () => {
  const ledger = validated();
  ledger.tasks.push({ ...implemented().tasks[0], id: "otra", owned_paths: ["docs/guia.md"], status: "IMPLEMENTADA" });
  const other = changes({ hash: head, tasks: ["otra"], files: ["docs/guia.md"] });
  assert.deepEqual(await validateHistory(ledger, fakeGit([changes(), other], [other]), head, start), []);
});

test("rechaza evidencia ausente, alterada o declarada sobre una revisión ajena", async () => {
  const ledger = validated();
  assert.match((await validateHistory(ledger, fakeGit([changes()], [], null), head, start)).join(), /falta evidencia regular/);
  assert.match((await validateHistory(ledger, fakeGit([changes()], [], validReport + " "), head, start)).join(), /huella/);
  ledger.tasks[0].validated_commit = head;
  assert.match((await validateHistory(ledger, fakeGit(), head, start)).join(), /no es una implementación/);
});

test("rechaza evidencia obsoleta aunque el cambio posterior llegue con otra etiqueta", async () => {
  const later = changes({ hash: head, tasks: ["otra"] });
  const errors = await validateHistory(validated(), fakeGit([changes()], [later]), head, start);
  assert.match(errors.join(), /evidencia obsoleta/);
});

test("cambios en los insumos de la suite caducan la evidencia y la base no puede excluir commits", async () => {
  const ledger = validated();
  const workflow = changes({ hash: head, tasks: ["otra"], files: [".github/workflows/backend-ci-cd.yml"] });
  assert.match((await validateHistory(ledger, fakeGit([changes()], [workflow]), head, start)).join(), /evidencia obsoleta/);
  ledger.tasks[0].base_commit = work;
  assert.match((await validateHistory(ledger, fakeGit([changes()]), head, start)).join(), /base_commit excluye/);
});

test("la coordinación posterior no invalida un resultado técnico", async () => {
  const ledger = validated();
  const coordination = changes({ hash: head, files: [".agents/review-ledger.yaml", "HANDOFF.md",
    "docs/operations/validation/piloto.json"] });
  const git = fakeGit([changes(), coordination], [coordination]);
  git.blob = async (_ref, file) => file === ".agents/review-ledger.yaml" ? source : validReport;
  assert.deepEqual(await validateHistory(ledger, git, head, start), []);
});

test("una suite de gobernanza no valida un cambio de aplicación y una ruta H sin perfil no se valida", async () => {
  const ledger = validated();
  ledger.tasks[0].owned_paths = ["android/app"];
  const git = fakeGit([changes({ files: ["android/app/example.kt"] })]);
  assert.match((await validateHistory(ledger, git, head, start)).join(), /perfiles exigidos/);
  ledger.tasks[0].owned_paths = ["infra/backend"];
  assert.match((await validateHistory(ledger, fakeGit([changes({ files: ["infra/backend/x"] })]), head, start)).join(),
    /sin perfil de evidencia: infra\/backend/);
  // Un ámbito amplio validado por gobernanza no cubre un script de despliegue que esa suite no prueba.
  ledger.tasks[0].owned_paths = ["scripts"];
  const deploy = changes({ files: ["scripts/agents/example.mjs", "scripts/backend/deploy-backend-ci.sh"] });
  assert.match((await validateHistory(ledger, fakeGit([deploy]), head, start)).join(),
    /sin perfil de evidencia: scripts\/backend\/deploy-backend-ci.sh/);
});

test("cada parte del repositorio exige su perfil y la documentación ligera no exige ninguno", () => {
  const ids = (paths) => requiredProfiles({ owned_paths: paths }).profiles?.map((profile) => profile.id);
  assert.deepEqual(ids(["backend", "docs/guia.md"]), ["backend"]);
  assert.deepEqual(ids(["android/app", "desktop/src", "scripts"]), ["gobernanza", "desktop", "android"]);
  assert.deepEqual(ids(["docs/guia.md"]), []);
  assert.match(requiredProfiles({ owned_paths: ["ios/composeApp/src/iosMain/kotlin/KeychainStore.kt"] }).error, /KeychainStore/);
  assert.match(requiredProfiles({ owned_paths: [".github/workflows/backend-ci-cd.yml"] }).error, /sin perfil/);
});

test("una tarea de producto se valida con la ejecución de su perfil", async () => {
  const ledger = validated();
  ledger.tasks[0].owned_paths = ["backend"];
  const backend = PROFILES.find((profile) => profile.id === "backend");
  const report = JSON.stringify({ commit: work, ran_at: "2026-12-16T17:00:00Z",
    scope: { base_commit: start, owned_paths: ["backend"], supersedes: [] },
    runs: [{ profile: "backend", command: backend.command, exit_code: 0, duration_ms: 90000 }] });
  const digestOf = createHash("sha256").update(report).digest("hex");
  ledger.tasks[0].evidence_sha256 = digestOf;
  const git = fakeGit([changes({ files: ["backend/src/Example.java"] })], [], report);
  assert.deepEqual(await validateHistory(ledger, git, head, start), []);
  const failed = report.replace('"exit_code":0', '"exit_code":1');
  ledger.tasks[0].evidence_sha256 = createHash("sha256").update(failed).digest("hex");
  assert.match((await validateHistory(ledger, fakeGit([changes({ files: ["backend/src/Example.java"] })], [], failed),
    head, start)).join(), /perfiles exigidos/);
  // Una M de solo documentación liga el commit sin suite, pero no puede colar una ejecución que no se le exige.
  Object.assign(ledger.tasks[0], { risk: "M", owned_paths: ["docs/guia.md"] });
  const bare = JSON.stringify({ commit: work, ran_at: "2026-12-16T17:00:00Z",
    scope: { base_commit: start, owned_paths: ["docs/guia.md"], supersedes: [] }, runs: [] });
  ledger.tasks[0].evidence_sha256 = createHash("sha256").update(bare).digest("hex");
  assert.deepEqual(await validateHistory(ledger, fakeGit([changes({ files: ["docs/guia.md"] })], [], bare), head, start), []);
  ledger.tasks[0].evidence_sha256 = digestOf;
  assert.match((await validateHistory(ledger, fakeGit([changes({ files: ["docs/guia.md"] })], [], report), head, start)).join(),
    /perfiles exigidos/);
});

test("Git conserva la atribución por commit y detecta renombres como rutas antiguas y nuevas", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-gobernanza-"));
  try {
    const run = (...args) => execFileSync("git", [
      "-c", "user.name=Piloto local", "-c", "user.email=piloto@example.invalid", "-c", "commit.gpgsign=false",
      "-c", `core.hooksPath=${path.join(fixture, "sin-hooks")}`, ...args,
    ], { cwd: fixture, encoding: "utf8" }).trim();
    run("init", "--quiet", "--template=");
    writeFileSync(path.join(fixture, "archivo base.md"), "base\n");
    run("add", "--", "archivo base.md");
    run("commit", "--quiet", "-m", "Base");
    const base = run("rev-parse", "HEAD");
    run("mv", "--", "archivo base.md", "archivo nuevo.md");
    run("commit", "--quiet", "-m", "Cambio", "-m", "Agent: Codex\nTask: piloto");
    const end = run("rev-parse", "HEAD");
    const git = createGit(fixture);
    const [commit] = await git.commits(base, end);
    assert.deepEqual(commit.tasks, ["piloto"]);
    assert.deepEqual(commit.authors, ["Codex"]);
    assert.deepEqual(commit.files.sort(), ["archivo base.md", "archivo nuevo.md"]);
    assert.equal(await git.blob(end, "archivo nuevo.md"), "base\n");
    await assert.rejects(() => git.blob(end, "archivo base.md"), /archivo regular/);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("un informe exacto vinculado al commit y a la evidencia acredita la revisión sin firma", async () => {
  const ledger = validated();
  const review = ledger.tasks[0].reviews[0];
  Object.assign(review, { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  const git = fakeGit();
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : reviewReport;
  assert.deepEqual(await validateHistory(ledger, git, head, start), []);
  git.blob = async (_head, file) => {
    if (file.endsWith(".json")) return validReport;
    throw new Error("archivo ausente");
  };
  assert.match((await validateHistory(ledger, git, head, start)).join(), /falta informe de Claude Code/);
});

test("el informe de un revisor solo lo commitea su propio agente", () => {
  const task = validated().tasks[0];
  const reportFile = "docs/operations/validation/piloto/claude-code.md";
  assert.deepEqual(commitErrors([changes({ authors: ["Claude Code"], files: [reportFile] })], [task]), []);
  assert.match(commitErrors([changes({ files: [reportFile] })], [task]).join(), /autor no habilitado/);
});

const mediumTask = (review) => {
  const ledger = implemented();
  Object.assign(ledger.tasks[0], { risk: "M", implementer: "Claude Code", owned_paths: ["docs/guia.md"] });
  ledger.tasks[0].reviews = [{ agent: "Codex", scope: "Scripts", status: "PENDIENTE", requested_by: "Claude Code", ...review }];
  return ledger;
};

test("un suplente de la cadena revisa con motivo y nunca es el implementador ni otro revisor", () => {
  const substitute = { acting_agent: "Google Antigravity", substitution_reason: "cuota agotada" };
  assert.deepEqual(validateStructure(mediumTask(substitute), handoff), []);
  assert.match(validateStructure(mediumTask({ ...substitute, acting_agent: "Claude Code" }), handoff).join(), /no independiente/);
  assert.match(validateStructure(mediumTask({ ...substitute, acting_agent: "Codex" }), handoff).join(), /fuera de la cadena/);
  assert.match(validateStructure(mediumTask({ ...substitute, substitution_reason: " " }), handoff).join(), /sin motivo/);
  assert.match(validateStructure(mediumTask({ substitution_reason: "cuota" }), handoff).join(), /sin suplente/);
  const high = implemented();
  Object.assign(high.tasks[0].reviews[1], { acting_agent: "Claude Code", substitution_reason: "cuota agotada" });
  assert.match(validateStructure(high, handoff).join(), /ya revisa otro ámbito/);
});

test("el informe del suplente lo commitea el suplente, no el titular", () => {
  const [task] = mediumTask({ acting_agent: "Google Antigravity", substitution_reason: "cuota agotada" }).tasks;
  const reportFile = "docs/operations/validation/piloto/antigravity.md";
  assert.deepEqual(commitErrors([changes({ authors: ["Google Antigravity"], files: [reportFile] })], [task]), []);
  assert.match(commitErrors([changes({ authors: ["Codex"], files: [reportFile] })], [task]).join(), /autor no habilitado/);
  assert.match(commitErrors([changes({ authors: ["Claude Code"], files: ["docs/operations/otro.md"] })], [task]).join(), /fuera del alcance/);
});

test("las rondas se limitan a tres y una escalada exige motivo y no admite veredicto", () => {
  const ledger = implemented();
  const review = ledger.tasks[0].reviews[0];
  review.round = 4;
  assert.match(validateStructure(ledger, handoff).join(), /ronda fuera/);
  review.round = 3;
  assert.deepEqual(validateStructure(ledger, handoff), []);
  review.status = "PENDIENTE_INTERVENCION_HUMANA";
  assert.match(validateStructure(ledger, handoff).join(), /escalada sin motivo/);
  review.escalation_reason = "sin suplente elegible";
  assert.deepEqual(validateStructure(ledger, handoff), []);
  review.verdict = "";
  assert.match(validateStructure(ledger, handoff).join(), /escalada sin motivo o con veredicto/);
  delete review.verdict;
  delete review.requested_by;
  assert.match(validateStructure(ledger, handoff).join(), /sin requested_by/);
});

test("un titular no ocupa dos plazas aunque una tenga suplente", () => {
  const ledger = implemented();
  Object.assign(ledger.tasks[0].reviews[1], { agent: "Claude Code", acting_agent: "Google Antigravity",
    substitution_reason: "cuota agotada" });
  assert.match(validateStructure(ledger, handoff).join(), /titular duplicado/);
});

test("el informe solo lo escribe su revisor dentro de su propia tarea, y la evidencia su implementador", () => {
  const tasks = validated().tasks;
  tasks.push({ ...tasks[0], id: "ajena", owned_paths: ["docs/operations"], implementer: "Claude Code" });
  const report = "docs/operations/validation/piloto/codex.md";
  const errors = commitErrors([changes({ tasks: ["ajena"], authors: ["Google Antigravity"], files: [report] })], tasks);
  assert.match(errors.join(), /artefacto de otra tarea/);
  assert.match(commitErrors([changes({ authors: ["Google Antigravity"], files: [report] })], tasks).join(), /autor no habilitado/);
  assert.deepEqual(commitErrors([changes({ files: [report] })], tasks), []);
  assert.match(commitErrors([changes({ authors: ["Claude Code"], files: ["docs/operations/validation/piloto.json"] })], tasks).join(),
    /autor no habilitado/);
  assert.match(commitErrors([changes({ files: ["docs/operations/validation/piloto/desconocido.md"] })], tasks).join(),
    /autor no habilitado/);
});

test("aprobación completa con dos informes comprometidos por sus revisores, y fallo si uno llega con otra autoría", async () => {
  const ledger = validated();
  Object.assign(ledger.tasks[0], { status: "APROBADA" });
  for (const review of ledger.tasks[0].reviews) Object.assign(review, { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  const files = { "docs/operations/validation/piloto.json": validReport,
    "docs/operations/validation/piloto/claude-code.md": reviewReport,
    "docs/operations/validation/piloto/antigravity.md": reviewReport };
  const reports = (antigravity) => [changes(),
    changes({ hash: "d".repeat(40), authors: ["Claude Code"], files: ["docs/operations/validation/piloto/claude-code.md"] }),
    changes({ hash: "e".repeat(40), authors: [antigravity], files: ["docs/operations/validation/piloto/antigravity.md"] })];
  const git = (commits) => ({ ancestor: async () => true, ledgerCommits, commits: async (base) => base === work ? commits.slice(1) : commits,
    blob: async (_ref, file) => {
      if (!(file in files)) throw new Error("archivo ausente");
      return files[file];
    } });
  assert.deepEqual(await validateHistory(ledger, git(reports("Google Antigravity")), head, start), []);
  assert.match((await validateHistory(ledger, git(reports("Codex")), head, start)).join(), /autor no habilitado/);
});

test("el registro no reabre una revisión en la misma ronda ni desplaza el corte de una sustitución", async () => {
  const ledgerAt = new Map();
  const commit = (hash, text) => {
    ledgerAt.set(hash, text);
    return changes({ hash, files: [".agents/review-ledger.yaml"] });
  };
  const reviewed = source.replace('"IMPLEMENTADA"', '"VALIDADA"')
    .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${digest}"\n    owned_paths:`)
    .replace('        status: "PENDIENTE"\n        requested_by: "Codex"\n      - agent: "Google Antigravity"',
      `        status: "REVISADA"\n        requested_by: "Codex"\n        round: 3\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "${work}"\n      - agent: "Google Antigravity"`);
  const reopened = reviewed.replace(/        status: "REVISADA"\n        requested_by: "Codex"\n        round: 3\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "[a-f0-9]+"\n/,
    '        status: "PENDIENTE"\n        requested_by: "Codex"\n        round: 3\n');
  const history = [commit("1".repeat(40), reopened), commit("2".repeat(40), reviewed), changes()];
  const git = { ancestor: async () => true, ledgerCommits, commits: async () => history,
    blob: async (ref, file) => ledgerAt.get(ref) ?? (file.endsWith(".json") ? validReport : reviewReport) };
  assert.match((await validateHistory(parseLedger(reopened), git, head, start)).join(), /ronda posterior/);
  const later = reopened.replace("round: 3", "round: 4");
  assert.match((await validateHistory(parseLedger(later), git, head, start)).join(), /ronda fuera/);
  // Pasar por una escalada no borra la ronda ya resuelta.
  const escalated = reopened.replace('        status: "PENDIENTE"\n        requested_by: "Codex"\n        round: 3\n',
    '        status: "PENDIENTE_INTERVENCION_HUMANA"\n        requested_by: "Codex"\n        round: 3\n        escalation_reason: "cuota"\n');
  const viaEscalation = [commit("1".repeat(40), reopened), commit("3".repeat(40), escalated), commit("2".repeat(40), reviewed), changes()];
  git.commits = async () => viaEscalation;
  assert.match((await validateHistory(parseLedger(reopened), git, head, start)).join(), /ronda posterior/);
  // Un registro ilegible en el historial gobernado es un error, no se salta.
  ledgerAt.set("4".repeat(40), "no es un registro");
  git.commits = async () => [changes({ hash: "4".repeat(40), files: [".agents/review-ledger.yaml"] }), ...viaEscalation];
  assert.match((await validateHistory(parseLedger(reopened), git, head, start)).join(), /registro ilegible/);
});

test("la sucesora cubre base, ámbito y corte de la tarea sustituida", async () => {
  const replacement = `  - id: "nueva"
    name: "Nueva"
    risk: "H"
    subsystem: "gobernanza"
    status: "PLANIFICADA"
    implementer: "Claude Code"
    base_commit: "${start}"
    blockers_open: 0
    inherited_review: "Auditado el tramo heredado del piloto"
    owned_paths:
      - "scripts"
    reviews:
      - agent: "Codex"
        scope: "Scripts"
        status: "PENDIENTE"
        requested_by: "Claude Code"
      - agent: "Google Antigravity"
        scope: "Riesgos"
        status: "PENDIENTE"
        requested_by: "Claude Code"
`;
  const closed = (end) => source.replace('"IMPLEMENTADA"', '"SUSTITUIDA"')
    .replace("    owned_paths:", `    superseded_by: "nueva"\n    end_commit: "${end}"\n    owned_paths:`) + replacement;
  const active = "**Tarea activa:** `nueva`\n";
  assert.deepEqual(validateStructure(parseLedger(closed(work)), active), []);
  assert.match(validateStructure(parseLedger(closed(work).replace('      - "scripts"', '      - "AGENTS.md"')), active).join(),
    /no cubre el ámbito/);
  const ledgerAt = new Map([["1".repeat(40), closed(work)]]);
  const history = [changes({ hash: "1".repeat(40), files: [".agents/review-ledger.yaml"] }), changes()];
  const git = { ancestor: async (base, end) => !(base === work && end === start), ledgerCommits,
    commits: async () => history, blob: async (ref) => ledgerAt.get(ref) ?? validReport };
  assert.deepEqual(await validateHistory(parseLedger(closed(work)), git, head, start), []);
  assert.match((await validateHistory(parseLedger(closed(head)), git, head, start)).join(), /desplaza su end_commit/);
  const late = parseLedger(closed(work).replace(`    base_commit: "${start}"\n    blockers_open: 0\n    inherited_review: "Auditado el tramo heredado del piloto"\n    owned_paths:\n      - "scripts"`,
    `    base_commit: "${work}"\n    blockers_open: 0\n    inherited_review: "Auditado el tramo heredado del piloto"\n    owned_paths:\n      - "scripts"`));
  git.ancestor = async (base, end) => !(base === work && end === start);
  assert.match((await validateHistory(late, git, head, start)).join(), /no cubre los cambios heredados/);
  git.ancestor = async (base, end) => !(base === start && end === work);
  assert.match((await validateHistory(parseLedger(closed(work)), git, head, start)).join(), /anterior a base_commit/);
});

test("una tarea SUSTITUIDA exige destino existente sin ciclos, sale de la cola y no admite más commits", async () => {
  const replacement = `  - id: "nueva"
    name: "Nueva"
    risk: "H"
    subsystem: "gobernanza"
    status: "PLANIFICADA"
    implementer: "Claude Code"
    base_commit: "${start}"
    blockers_open: 0
    inherited_review: "Auditado el tramo heredado del piloto"
    owned_paths:
      - "scripts"
    reviews:
      - agent: "Codex"
        scope: "Scripts"
        status: "PENDIENTE"
        requested_by: "Claude Code"
      - agent: "Google Antigravity"
        scope: "Riesgos"
        status: "PENDIENTE"
        requested_by: "Claude Code"
`;
  const closed = source.replace('"IMPLEMENTADA"', '"SUSTITUIDA"')
    .replace("    owned_paths:", `    superseded_by: "nueva"\n    end_commit: "${work}"\n    owned_paths:`);
  const ledger = parseLedger(closed + replacement);
  const active = "**Tarea activa:** `nueva`\n";
  assert.deepEqual(validateStructure(ledger, active), []);
  assert.match(validateStructure(ledger, handoff).join(), /no sustituida/);
  assert.match(validateStructure(parseLedger(closed.replace('"nueva"', '"inexistente"') + replacement), active).join(), /inexistente/);
  assert.match(validateStructure(parseLedger(source.replace("    owned_paths:", `    end_commit: "${work}"\n    owned_paths:`)), handoff).join(), /solo caben/);
  const cyclic = parseLedger(closed + replacement.replace('"PLANIFICADA"', '"SUSTITUIDA"')
    .replace('    owned_paths:\n      - "scripts"', `    superseded_by: "piloto"\n    end_commit: "${work}"\n    owned_paths:\n      - "scripts"`));
  assert.match(validateStructure(cyclic, active).join(), /ciclo/);
  const git = fakeGit([changes()]);
  git.commits = async (_base, end) => end === work ? [changes()] : [changes(), changes({ hash: head })];
  assert.match((await validateHistory(ledger, git, head, start)).join(), /no admite más commits/);
  git.commits = async () => [changes()];
  assert.deepEqual(await validateHistory(ledger, git, head, start), []);
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-sustituida-"));
  try {
    mkdirSync(path.join(fixture, ".agents"));
    writeFileSync(path.join(fixture, ".agents/review-ledger.yaml"), closed + replacement);
    writeFileSync(path.join(fixture, "HANDOFF.md"), active);
    const lines = [];
    const original = console.log;
    console.log = (line) => lines.push(line);
    try {
      await main(["--pending", "Google Antigravity"], fixture);
    } finally {
      console.log = original;
    }
    assert.deepEqual(lines, ["nueva · Google Antigravity · Riesgos"]);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("una H solo se sustituye por otra H y lo heredado exige auditoría propia y un revisor ajeno a la cadena", () => {
  const replacement = `  - id: "nueva"
    name: "Nueva"
    risk: "H"
    subsystem: "gobernanza"
    status: "PLANIFICADA"
    implementer: "Claude Code"
    base_commit: "${start}"
    blockers_open: 0
    inherited_review: "Auditado el tramo heredado del piloto"
    owned_paths:
      - "scripts"
    reviews:
      - agent: "Codex"
        scope: "Tramo nuevo"
        status: "PENDIENTE"
        requested_by: "Claude Code"
      - agent: "Google Antigravity"
        scope: "Rango completo"
        status: "PENDIENTE"
        requested_by: "Claude Code"
`;
  const closed = source.replace('"IMPLEMENTADA"', '"SUSTITUIDA"')
    .replace("    owned_paths:", `    superseded_by: "nueva"\n    end_commit: "${work}"\n    owned_paths:`);
  const active = "**Tarea activa:** `nueva`\n";
  assert.deepEqual(validateStructure(parseLedger(closed + replacement), active), []);
  assert.match(validateStructure(parseLedger(closed + replacement.replace('    risk: "H"', '    risk: "M"')), active).join(),
    /solo se sustituye por otra H/);
  assert.match(validateStructure(parseLedger(closed + replacement.replace(/    inherited_review: .*\n/, "")), active).join(),
    /falta inherited_review/);
  // Cadena previa (Antigravity) → piloto (Codex) → nueva (Claude Code): sus dos revisores ya implementaron algo.
  const chained = parseLedger(closed + replacement);
  chained.tasks.push({ ...chained.tasks[0], id: "previa", implementer: "Google Antigravity", superseded_by: "piloto" });
  assert.match(validateStructure(chained, active).join(), /revisor ajeno a toda la cadena/);
  const plain = implemented();
  plain.tasks[0].inherited_review = "nada que heredar";
  assert.match(validateStructure(plain, handoff).join(), /solo cabe en una sucesora/);
});

test("una tarea APROBADA congela su evidencia en la aprobación, no admite más commits y no cambia en el registro", async () => {
  const approvedText = source.replace('"IMPLEMENTADA"', '"APROBADA"')
    .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${digest}"\n    owned_paths:`)
    .replaceAll('        status: "PENDIENTE"\n        requested_by: "Codex"\n',
      `        status: "REVISADA"\n        requested_by: "Codex"\n        verdict: "APROBADA"\n        reviewed_commit: "${work}"\n`);
  const other = `  - id: "otra"
    name: "Otra"
    risk: "H"
    subsystem: "gobernanza"
    status: "PLANIFICADA"
    implementer: "Codex"
    base_commit: "${start}"
    blockers_open: 0
    owned_paths:
      - "scripts/agents"
`;
  const ledgerAt = new Map();
  const approval = "5".repeat(40);
  ledgerAt.set(approval, approvedText + other);
  const approve = changes({ hash: approval, files: [LEDGER] });
  const chain = (list) => async (base, end) => {
    const hashes = list.map((commit) => commit.hash);
    const from = base === start ? 0 : hashes.indexOf(base) + 1;
    const to = hashes.includes(end) ? hashes.indexOf(end) + 1 : list.length;
    return list.slice(from, to).reverse();
  };
  const git = (list) => ({ ancestor: async () => true, ledgerCommits, commits: chain(list),
    blob: async (ref, file) => file === LEDGER ? ledgerAt.get(ref) : file.endsWith(".json") ? validReport : reviewReport });
  const ledger = parseLedger(approvedText + other);
  assert.deepEqual(await validateHistory(ledger, git([changes(), approve]), head, start), []);
  // Otra tarea trabaja después sobre las mismas rutas: sin evidencia propia vigente, el cambio se rechaza; con ella, la
  // evidencia aprobada no caduca con retroactividad.
  const successor = changes({ hash: head, tasks: ["otra"] });
  assert.match((await validateHistory(ledger, git([changes(), approve, successor]), head, start)).join(),
    /cambio posterior a la aprobación sin evidencia/);
  const otherReport = JSON.stringify({ commit: head, ran_at: "2026-12-16T18:00:00Z",
    scope: { base_commit: start, owned_paths: ["scripts/agents"], supersedes: [] }, runs: [governanceRun] });
  const validatedOther = parseLedger(approvedText + other.replace('"PLANIFICADA"', '"VALIDADA"')
    .replace("    owned_paths:", `    validated_commit: "${head}"\n    evidence_sha256: "${createHash("sha256").update(otherReport).digest("hex")}"\n    owned_paths:`));
  const withOther = git([changes(), approve, successor]);
  const blob = withOther.blob;
  withOther.blob = async (ref, file) => file.endsWith("/otra.json") ? otherReport : blob(ref, file);
  assert.deepEqual(await validateHistory(validatedOther, withOther, head, start), []);
  // Evidencia de la otra tarea anterior al cambio: no lo cubre.
  withOther.ancestor = async (descendant, ancestorOf) => !(descendant === head && ancestorOf === head);
  assert.match((await validateHistory(validatedOther, withOther, head, start)).join(), /cambio posterior a la aprobación sin evidencia/);
  assert.match((await validateHistory(ledger, git([changes(), approve, changes({ hash: head })]), head, start)).join(),
    /APROBADA no admite más commits/);
  const edited = parseLedger((approvedText + other).replace('name: "Piloto"', 'name: "Piloto retocado"'));
  assert.match((await validateHistory(edited, git([changes(), approve]), head, start)).join(), /APROBADA no cambia/);
});

test("la evidencia o el informe de otra tarea no caducan la evidencia propia", async () => {
  const report = JSON.stringify({ commit: work, ran_at: "2026-12-16T17:00:00Z",
    scope: { base_commit: start, owned_paths: ["scripts/agents", "docs/operations"], supersedes: [] }, runs: [governanceRun] });
  const ledger = parseLedger(source.replace('"IMPLEMENTADA"', '"VALIDADA"')
    .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${createHash("sha256").update(report).digest("hex")}"\n    owned_paths:`)
    .replace('      - "scripts/agents"', '      - "scripts/agents"\n      - "docs/operations"'));
  ledger.tasks.push({ ...ledger.tasks[0], id: "otra", risk: "M", status: "PLANIFICADA", owned_paths: ["docs/guia.md"],
    reviews: [], validated_commit: undefined, evidence_sha256: undefined });
  const foreign = changes({ hash: head, tasks: ["otra"], files: ["docs/operations/validation/otra.json"] });
  assert.deepEqual(await validateHistory(ledger, fakeGit([changes(), foreign], [foreign], report), head, start), []);
});

test("un merge de PR solo se admite si no añade nada a la fusión automática y el registro conserva sus versiones intermedias", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-merge-"));
  try {
    const run = (...args) => execFileSync("git", [
      "-c", "user.name=Piloto local", "-c", "user.email=piloto@example.invalid", "-c", "commit.gpgsign=false",
      "-c", `core.hooksPath=${path.join(fixture, "sin-hooks")}`, ...args,
    ], { cwd: fixture, encoding: "utf8" }).trim();
    const write = (file, text) => {
      mkdirSync(path.dirname(path.join(fixture, file)), { recursive: true });
      writeFileSync(path.join(fixture, file), text);
    };
    const commit = (message) => run("commit", "--quiet", "-m", message, "-m", "Agent: Codex\nTask: piloto");
    const side = [];
    run("init", "--quiet", "--template=");
    write("base.md", "base\n");
    run("add", "--all");
    run("commit", "--quiet", "-m", "Base");
    const base = run("rev-parse", "HEAD");
    const trunk = run("branch", "--show-current");
    run("switch", "--quiet", "-c", "tema");
    for (const step of ["1", "2"]) {
      write(LEDGER, `version: 2\n# ${step}\n`);
      run("add", "--all");
      commit(`Registro ${step}`);
      side.push(run("rev-parse", "HEAD"));
    }
    run("switch", "--quiet", trunk);
    write("otro.md", "otro\n");
    run("add", "--all");
    commit("Otro");
    run("merge", "--quiet", "--no-ff", "--no-edit", "tema");
    const clean = run("rev-parse", "HEAD");
    const git = createGit(fixture);
    const merged = (await git.commits(base, clean)).find((item) => item.hash === clean);
    assert.equal(merged.cleanMerge, true);
    assert.deepEqual(commitErrors([merged], []), []);
    // Las dos versiones de la rama lateral cuentan, en orden: el merge no oculta la intermedia.
    const versions = await git.ledgerCommits(base, clean);
    assert.deepEqual(versions.filter((hash) => side.includes(hash)), side);
    run("reset", "--quiet", "--hard", "HEAD^");
    run("merge", "--quiet", "--no-ff", "--no-commit", "tema");
    write("oculto.md", "cambio sin revisar\n");
    run("add", "--all");
    run("commit", "--quiet", "--no-edit");
    const evil = run("rev-parse", "HEAD");
    const hidden = (await git.commits(base, evil)).find((item) => item.hash === evil);
    assert.equal(hidden.cleanMerge, false);
    assert.match(commitErrors([hidden], []).join(), /lineal/);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("la cola de un suplente la ve el suplente, no el titular", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-suplente-"));
  try {
    mkdirSync(path.join(fixture, ".agents"));
    writeFileSync(path.join(fixture, LEDGER), `version: 2
tasks:
  - id: "piloto"
    name: "Piloto"
    risk: "M"
    subsystem: "producto"
    status: "IMPLEMENTADA"
    implementer: "Claude Code"
    base_commit: "${start}"
    blockers_open: 0
    owned_paths:
      - "docs/guia.md"
    reviews:
      - agent: "Codex"
        scope: "Textos"
        status: "PENDIENTE"
        requested_by: "Claude Code"
        acting_agent: "Google Antigravity"
        substitution_reason: "cuota agotada"
`);
    writeFileSync(path.join(fixture, "HANDOFF.md"), handoff);
    const queue = async (agent) => {
      const lines = [];
      const original = console.log;
      console.log = (line) => lines.push(line);
      try {
        await main(["--pending", agent], fixture);
      } finally {
        console.log = original;
      }
      return lines;
    };
    assert.deepEqual(await queue("Google Antigravity"), ["piloto · Google Antigravity · Textos"]);
    assert.deepEqual(await queue("Codex"), []);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("un informe contradictorio o un veredicto desfavorable nunca acreditan una aprobación", async () => {
  const ledger = validated();
  const review = ledger.tasks[0].reviews[0];
  Object.assign(review, { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  const git = fakeGit();
  for (const line of ["Veredicto: RECHAZADA", "Veredicto: APROBADA", `Commit: ${work}`, `Evidencia-SHA256: ${digest}`,
    "\tveredicto : RECHAZADA", `  COMMIT: ${head}`, ` evidencia-sha256 : ${digest}`]) {
    git.blob = async (_head, file) => file.endsWith(".json") ? validReport : `${reviewReport}${line}\n`;
    assert.match((await validateHistory(ledger, git, head, start)).join(), /informe ambiguo/);
  }
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : reviewReport.replaceAll("\n", "\r") + "veredicto: RECHAZADA\r";
  assert.match((await validateHistory(ledger, git, head, start)).join(), /informe ambiguo/);
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : reviewReport.replace(digest, "a".repeat(64));
  assert.match((await validateHistory(ledger, git, head, start)).join(), /informe ambiguo/);
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : reviewReport;
  assert.deepEqual(await validateHistory(ledger, git, head, start), []);
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : reviewReport.replace("Veredicto:", "veredicto:");
  assert.match((await validateHistory(ledger, git, head, start)).join(), /informe ambiguo/);
  ledger.tasks[0].status = "APROBADA";
  Object.assign(ledger.tasks[0].reviews[1], { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  for (const verdict of ["RECHAZADA", "CAMBIOS_REQUERIDOS"]) {
    review.verdict = verdict;
    assert.match(validateStructure(ledger, handoff).join(), /veredictos favorables/);
  }
});

test("la evidencia solo se genera en una rama de trabajo con el árbol limpio", () => {
  assert.doesNotThrow(() => pilotContext("gov/adaptacion-recetas", ""));
  for (const branch of ["main", "master", ""]) assert.throws(() => pilotContext(branch, ""), /rama de trabajo/);
  assert.throws(() => pilotContext("gov/adaptacion-recetas", " M AGENTS.md"), /árbol limpio/);
});

test("el resultado TAP exige un total único, cero omisiones y tiempo dentro del límite", () => {
  const stdout = "# tests 3\n# pass 3\n# fail 0\n# cancelled 0\n# skipped 0\n# todo 0\n";
  const [governance] = PROFILES;
  assert.equal(runResult(governance, { status: 0, stdout }, 30).passed, 3);
  assert.throws(() => runResult(governance, { status: 0, stdout: stdout + "# pass 3\n" }, 30), /declarar.*una vez/);
  assert.throws(() => runResult(governance, { status: 0, stdout: stdout.replace("# skipped 0", "# skipped 1") }, 30), /incumple/);
  assert.throws(() => runResult(governance, { status: 0, stdout }, 120001), /incumple/);
  assert.throws(() => runResult(governance, { status: 1, stdout }, 30), /no terminó/);
  const android = PROFILES.find((profile) => profile.id === "android");
  assert.deepEqual(runResult(android, { status: 0 }, 5000),
    { profile: "android", command: android.command, exit_code: 0, duration_ms: 5000 });
  assert.throws(() => runResult(android, { status: 1 }, 5000), /android no terminó/);
});

test("el piloto renueva la evidencia y rechaza cambios concurrentes o destinos enlazados", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-piloto-"));
  try {
    const directory = path.join(fixture, "docs/operations/validation");
    mkdirSync(directory, { recursive: true });
    const record = path.join(directory, "piloto.json");
    mkdirSync(path.join(fixture, ".agents"));
    writeFileSync(path.join(fixture, LEDGER), source.replace('      - "scripts/agents"', '      - "scripts/agents"\n      - "android/app"'));
    const ran = [];
    const runSuite = (profile) => {
      ran.push(profile.id);
      return { status: 0, stdout: "# tests 1\n# pass 1\n# fail 0\n# cancelled 0\n# skipped 0\n# todo 0\n" };
    };
    const git = { run: async (cmd) => cmd === "branch" ? "gov/adaptacion-recetas" : "", head: async () => work };
    await runPilot(fixture, git, "piloto", runSuite);
    const first = JSON.parse(readFileSync(record, "utf8"));
    assert.equal(first.commit, work);
    assert.deepEqual(ran, ["gobernanza", "android"]);
    assert.deepEqual(first.runs.map((run) => run.profile), ["gobernanza", "android"]);
    assert.deepEqual(first.scope, { base_commit: start, owned_paths: ["scripts/agents", "android/app"], supersedes: [] });
    await assert.rejects(() => runPilot(fixture, git, "otra", runSuite), /no está en un registro/);
    git.head = async () => head;
    await runPilot(fixture, git, "piloto", runSuite);
    assert.equal(JSON.parse(readFileSync(record, "utf8")).commit, head);
    let calls = 0;
    git.head = async () => ++calls === 1 ? work : head;
    await assert.rejects(() => runPilot(fixture, git, "piloto", runSuite), /commit cambió/);
    git.head = async () => work;
    git.run = async (cmd, ...args) => cmd === "branch" ? "gov/adaptacion-recetas"
      : args.includes("--untracked-files=all") ? "?? sin-seguimiento.txt" : "";
    await assert.rejects(() => runPilot(fixture, git, "piloto", runSuite), /árbol limpio/);
    rmSync(record);
    const elsewhere = path.join(fixture, "protegido.json");
    writeFileSync(elsewhere, "protegido");
    linkSync(elsewhere, record);
    await assert.rejects(() => registerEvidence(fixture, "piloto", { commit: work }), /sin enlaces/);
    assert.equal(readFileSync(elsewhere, "utf8"), "protegido");
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("la CLI lee el relevo y la cola solo con una identidad completa del agente", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-cola-"));
  try {
    mkdirSync(path.join(fixture, ".agents"));
    writeFileSync(path.join(fixture, ".agents/review-ledger.yaml"), source);
    writeFileSync(path.join(fixture, "HANDOFF.md"), handoff);
    await assert.rejects(() => main(["--pending", "co"], fixture), /uso:/);
    await main(["--pending", "Claude Code"], fixture);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("el workflow de gobernanza es informativo, sin permisos de escritura ni acceso a despliegue", () => {
  const workflow = read(".github/workflows/governance-pilot.yml");
  assert.match(workflow, /^permissions:\n  contents: read\n\njobs:/m);
  assert.match(workflow, /^  push:\n    branches-ignore:\n      - main$/m);
  assert.match(workflow, /^    if: github.ref != 'refs\/heads\/main'$/m);
  assert.match(workflow, /persist-credentials: false/);
  assert.match(workflow, /validate-review-ledger\.mjs --informative/);
  assert.doesNotMatch(workflow, /pull_request_target|write-all|: write|secrets\.|environment:|upload-artifact|git push|scripts\/backend/);
  const deploy = read(".github/workflows/backend-ci-cd.yml");
  assert.match(deploy, /^  push:\n    branches:\n      - main\n    paths:/m);
  assert.match(deploy, /^  deploy:\n(?:    [^\n]+\n)*?    if: github.event_name == 'push' && github.ref == 'refs\/heads\/main'\n    environment: production$/m);
});

test("el lanzador solo tiene el modo restringido y el binding deniega escritura y reanudación", () => {
  const launcher = read("scripts/agents/Invoke-ClaudeCode.ps1");
  assert.match(launcher, /--restricted --tools '' --strict-mcp-config/);
  assert.match(launcher, /\[IO\.FileMode\]::CreateNew/);
  assert.doesNotMatch(launcher, /bypassPermissions|skip-permissions|--resume|acceptEdits/);
  // La CI de Ubuntu también ofrece PowerShell 7 preinstalado.
  for (const option of ["-Write", "-Resume"]) {
    const result = spawnSync("pwsh", ["-NoProfile", "-NonInteractive", "-File", "scripts/agents/Invoke-ClaudeCode.ps1",
      "-Name", "prueba-gobernanza", "-Risk", "H", "-ApprovedSha256", "a".repeat(64), option],
    { cwd: fileURLToPath(root), encoding: "utf8", timeout: 10000 });
    assert.equal(result.error, undefined);
    assert.notEqual(result.status, 0);
    assert.match(result.stderr, new RegExp(`['"]${option.slice(1)}['"]`, "i"));
  }
});

test("el lanzador deniega rutas enlazadas, nombres inválidos, tamaño excesivo y huella incorrecta sin invocar un modelo", () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-lanzador-"));
  try {
    const scripts = path.join(fixture, "scripts", "agents");
    mkdirSync(scripts, { recursive: true });
    const script = path.join(scripts, "Invoke-ClaudeCode.ps1");
    copyFileSync(new URL("scripts/agents/Invoke-ClaudeCode.ps1", root), script);
    const check = (name, message) => {
      const result = spawnSync("pwsh", ["-NoProfile", "-NonInteractive", "-File", script,
        "-Name", name, "-Risk", "L", "-ApprovedSha256", "a".repeat(64)], { encoding: "utf8", timeout: 10000 });
      assert.equal(result.error, undefined);
      assert.notEqual(result.status, 0);
      assert.match(result.stderr, message);
    };
    const real = path.join(fixture, "directorio");
    mkdirSync(path.join(real, "agent-consultations"), { recursive: true });
    const build = path.join(fixture, ".gradle");
    symlinkSync(real, build, "junction");
    check("resumen", /no atravesar enlaces/);
    rmSync(build);
    const consultations = path.join(build, "agent-consultations");
    mkdirSync(consultations, { recursive: true });
    check("../invalido", /Name/);
    const prompt = path.join(consultations, "resumen.txt");
    writeFileSync(prompt, "x".repeat(32769));
    check("resumen", /hasta 32 KiB/);
    writeFileSync(prompt, "contenido local");
    check("resumen", /huella aprobada no coincide/);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

// Ronda 4: hallazgos de la ronda 2 de Codex y Google Antigravity.
const sha = (text) => createHash("sha256").update(text).digest("hex");
const versioned = () => {
  const ledgerAt = new Map();
  const at = (hash, text) => {
    ledgerAt.set(hash, text);
    return changes({ hash, files: [LEDGER] });
  };
  const git = (history) => ({ ancestor: async () => true, ledgerCommits, commits: async () => history,
    blob: async (ref, file) => ledgerAt.get(ref) ?? (file.endsWith(".json") ? validReport : reviewReport) });
  return { at, git };
};

test("el registro no rebaja una H ni borra la plaza de un revisor", async () => {
  const { at, git } = versioned();
  const history = [changes(), at("1".repeat(40), source)];
  assert.deepEqual(await validateHistory(parseLedger(source), git(history), head, start), []);
  assert.match((await validateHistory(parseLedger(source.replace('    risk: "H"', '    risk: "M"')), git(history), head, start)).join(),
    /una tarea H no baja de nivel/);
  const removed = source.replace('      - agent: "Google Antigravity"\n        scope: "Riesgos"\n        status: "PENDIENTE"\n        requested_by: "Codex"\n', "");
  assert.match((await validateHistory(parseLedger(removed), git(history), head, start)).join(),
    /Google Antigravity: una revisión registrada no desaparece/);
});

test("agotada la tercera ronda, escalar al usuario no es reabrir; antes de la tercera sí", async () => {
  const { at, git } = versioned();
  const resolvedIn = (n) => source.replace('        status: "PENDIENTE"\n        requested_by: "Codex"\n      - agent: "Google Antigravity"',
    `        status: "REVISADA"\n        requested_by: "Codex"\n        round: ${n}\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "${work}"\n      - agent: "Google Antigravity"`);
  const escalatedIn = (n) => source.replace('        status: "PENDIENTE"\n        requested_by: "Codex"\n      - agent: "Google Antigravity"',
    `        status: "PENDIENTE_INTERVENCION_HUMANA"\n        requested_by: "Codex"\n        round: ${n}\n        escalation_reason: "rondas agotadas"\n      - agent: "Google Antigravity"`);
  // El doble de Git, como git log, devuelve primero lo más reciente.
  const rounds = [at("1".repeat(40), resolvedIn(3)), at("8".repeat(40), resolvedIn(2)), at("7".repeat(40), resolvedIn(1)), changes()];
  assert.deepEqual(await validateHistory(parseLedger(escalatedIn(3)), git(rounds), head, start), []);
  assert.match((await validateHistory(parseLedger(escalatedIn(2)), git([at("2".repeat(40), resolvedIn(2)), at("7".repeat(40), resolvedIn(1)), changes()]), head, start)).join(),
    /ronda posterior/);
});

test("una H no se valida sin suite: iOS, código que el clasificador no reconoce o código heredado", async () => {
  assert.match(requiredProfiles({ risk: "H", owned_paths: ["ios/composeApp"] }).error, /ios\/composeApp/);
  assert.deepEqual(requiredProfiles({ risk: "M", owned_paths: ["ios/composeApp/src/commonMain/kotlin/Pantalla.kt"] }).profiles, []);
  assert.deepEqual(requiredProfiles({ risk: "H", owned_paths: ["docs/guia.md", "backend"] }).profiles.map((p) => p.id), ["backend"]);
  const ledger = validated();
  ledger.tasks[0].owned_paths = ["scripts"];
  const inherited = changes({ hash: "9".repeat(40), tasks: ["previa"], files: ["scripts/tools/limpieza.py"] });
  assert.match((await validateHistory(ledger, fakeGit([changes(), inherited]), head, start)).join(),
    /sin perfil de evidencia: scripts\/tools\/limpieza\.py/);
});

test("cambiar el build de un módulo caduca la evidencia aunque quede fuera del ámbito de la tarea", async () => {
  const ledger = validated();
  ledger.tasks[0].owned_paths = ["desktop/src"];
  const desktop = PROFILES.find((profile) => profile.id === "desktop");
  const report = JSON.stringify({ commit: work, ran_at: "2026-12-16T17:00:00Z",
    scope: { base_commit: start, owned_paths: ["desktop/src"], supersedes: [] },
    runs: [{ profile: "desktop", command: desktop.command, exit_code: 0, duration_ms: 60000 }] });
  ledger.tasks[0].evidence_sha256 = sha(report);
  const implementation = changes({ files: ["desktop/src/main/java/Example.java"] });
  assert.deepEqual(await validateHistory(ledger, fakeGit([implementation], [], report), head, start), []);
  const pom = changes({ hash: head, tasks: ["otra"], files: ["desktop/pom.xml"] });
  assert.match((await validateHistory(ledger, fakeGit([implementation, pom], [pom], report), head, start)).join(),
    /evidencia obsoleta/);
});

test("la configuración de servidor y la sesión de los clientes son H, y una M sin registro no toca rutas H", () => {
  for (const file of ["android/app/src/main/java/org/example/core/ServerUrlStore.kt",
    "desktop/src/main/java/org/example/core/ServerConfig.java",
    "ios/composeApp/src/commonMain/kotlin/org/example/core/ServerUrlPreference.kt",
    "ios/composeApp/src/iosMain/kotlin/org/example/core/ServerUrlPreference.ios.kt",
    "ios/composeApp/src/iosMain/kotlin/org/example/core/SessionStore.ios.kt",
    "ios/composeApp/src/commonMain/kotlin/org/example/data/AppDatabase.kt"]) assert.ok(isHighRiskPath(file), file);
  assert.deepEqual(commitErrors([changes({ tasks: ["M"], files: ["docs/guia.md"] })], []), []);
  assert.match(commitErrors([changes({ tasks: ["M"], files: ["backend/pom.xml"] })], []).join(), /tarea M no puede afectar rutas H/);
});

test("el gate de integración exige APROBADA en toda tarea abierta y corre en las PR hacia main sin filtro de rutas", () => {
  const ledger = validated();
  assert.match(gateErrors(ledger).join(), /piloto: VALIDADA, sin aprobar/);
  ledger.tasks[0].status = "APROBADA";
  assert.deepEqual(gateErrors(ledger), []);
  ledger.tasks[0].status = "SUSTITUIDA";
  assert.deepEqual(gateErrors(ledger), []);
  const workflow = read(".github/workflows/governance-pilot.yml");
  assert.match(workflow, /^  pull_request:\n    branches:\n      - main$/m);
  assert.match(workflow, /if: github\.event_name == 'pull_request'\n        run: node scripts\/agents\/governance\/validate-review-ledger\.mjs --gate$/m);
  assert.doesNotMatch(workflow, /^\s+paths(?:-ignore)?:/m);
});

test("un cambio posterior a una APROBADA hecho por una tarea luego sustituida lo cubre la evidencia de su sucesora", async () => {
  const approvedText = source.replace('"IMPLEMENTADA"', '"APROBADA"')
    .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${digest}"\n    owned_paths:`)
    .replaceAll('        status: "PENDIENTE"\n        requested_by: "Codex"\n',
      `        status: "REVISADA"\n        requested_by: "Codex"\n        verdict: "APROBADA"\n        reviewed_commit: "${work}"\n`);
  const middle = "6".repeat(40);
  const third = JSON.stringify({ commit: head, ran_at: "2026-12-16T18:00:00Z",
    scope: { base_commit: start, owned_paths: ["scripts/agents"], supersedes: ["otra"] }, runs: [governanceRun] });
  const later = (successorStatus) => `  - id: "otra"
    name: "Otra"
    risk: "H"
    subsystem: "gobernanza"
    status: "SUSTITUIDA"
    implementer: "Codex"
    base_commit: "${start}"
    blockers_open: 0
    superseded_by: "tercera"
    end_commit: "${middle}"
    owned_paths:
      - "scripts/agents"
  - id: "tercera"
    name: "Tercera"
    risk: "H"
    subsystem: "gobernanza"
    status: "${successorStatus}"
    implementer: "Claude Code"
    base_commit: "${start}"
    blockers_open: 0
    validated_commit: "${head}"
    evidence_sha256: "${sha(third)}"
    owned_paths:
      - "scripts/agents"
`;
  const ledgerAt = new Map([["5".repeat(40), approvedText]]);
  const list = [changes(), changes({ hash: "5".repeat(40), files: [LEDGER] }),
    changes({ hash: middle, tasks: ["otra"] }), changes({ hash: head, tasks: ["tercera"], authors: ["Claude Code"] })];
  const git = { ancestor: async () => true, ledgerCommits,
    commits: async (base, end) => {
      const hashes = list.map((commit) => commit.hash);
      const from = base === start ? 0 : hashes.indexOf(base) + 1;
      const to = hashes.includes(end) ? hashes.indexOf(end) + 1 : list.length;
      return list.slice(from, to).reverse();
    },
    blob: async (ref, file) => file === LEDGER ? ledgerAt.get(ref)
      : file.endsWith("/tercera.json") ? third : file.endsWith(".json") ? validReport : reviewReport };
  assert.deepEqual(await validateHistory(parseLedger(approvedText + later("VALIDADA")), git, head, start), []);
  assert.match((await validateHistory(parseLedger(approvedText + later("IMPLEMENTADA").replace(/    validated_commit: .*\n    evidence_sha256: .*\n/, "")),
    git, head, start)).join(), /cambio posterior a la aprobación sin evidencia de su tarea: 6666666666/);
});

test("comprobar un merge no escribe objetos en el repositorio", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-merge-aislado-"));
  try {
    const run = (...args) => execFileSync("git", [
      "-c", "user.name=Piloto local", "-c", "user.email=piloto@example.invalid", "-c", "commit.gpgsign=false",
      "-c", `core.hooksPath=${path.join(fixture, "sin-hooks")}`, ...args,
    ], { cwd: fixture, encoding: "utf8" }).trim();
    const commitFile = (file, message) => {
      writeFileSync(path.join(fixture, file), `${file}\n`);
      run("add", "--all");
      run("commit", "--quiet", "-m", message, "-m", "Agent: Codex\nTask: piloto");
      return run("rev-parse", "HEAD");
    };
    run("init", "--quiet", "--template=");
    const base = commitFile("base.md", "Base");
    const left = commitFile("izquierda.md", "Izquierda");
    run("switch", "--quiet", "-c", "derecha", base);
    const right = commitFile("derecha.md", "Derecha");
    // Merge forjado con el árbol de un solo lado: su fusión automática es un árbol que nunca existió.
    const forged = run("commit-tree", `${right}^{tree}`, "-p", left, "-p", right, "-m", "Merge forjado");
    const loose = () => run("count-objects").split(" ")[0];
    const before = loose();
    const merge = (await createGit(fixture).commits(base, forged)).find((item) => item.hash === forged);
    assert.equal(merge.cleanMerge, false);
    assert.equal(loose(), before);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

// Tarea sucesora: ronda 3 de Codex y Google Antigravity sobre 5ef42ca.
test("el control por familia del backend y la conexión de los clientes son H aunque estén organizados por capas", () => {
  for (const file of ["backend/src/main/java/org/example/recipes/RecipeService.java",
    "backend/src/main/java/org/example/recipes/RecipeRepository.java",
    "backend/src/main/java/org/example/notes/FamilyNoteEntity.java",
    "desktop/src/main/java/org/example/api/ApiClient.java",
    "desktop/src/main/java/org/example/data/repository/AuthRepository.java",
    "desktop/src/main/java/org/example/data/repository/SyncRepository.java",
    "desktop/src/main/java/org/example/core/ImageCache.java",
    "android/app/src/main/java/org/example/data/remote/AuthInterceptor.kt",
    "android/app/src/main/java/org/example/data/remote/ChatSocket.kt",
    "ios/composeApp/src/commonMain/kotlin/org/example/network/ApiClient.kt"]) assert.ok(isHighRiskPath(file), file);
  for (const file of ["desktop/src/main/java/org/example/data/repository/MenuRepository.java",
    "android/app/src/main/java/org/example/ui/RecipeDetailScreen.kt",
    "ios/composeApp/src/commonMain/kotlin/org/example/menu/MenuRepository.kt"]) assert.ok(!isHighRiskPath(file), file);
  assert.match(commitErrors([changes({ tasks: ["M"], files: ["backend/src/main/java/org/example/recipes/RecipeService.java"] })], []).join(),
    /tarea M no puede afectar rutas H/);
});

const scopedReport = (scope) => JSON.stringify({ commit: work, ran_at: "2026-12-16T17:00:00Z", scope, runs: [governanceRun] });
const pilotScope = { base_commit: start, owned_paths: ["scripts/agents"], supersedes: [] };
const scopedLedger = (report, edit = (text) => text) => parseLedger(edit(source.replace('"IMPLEMENTADA"', '"VALIDADA"')
  .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${sha(report)}"\n    owned_paths:`)));

test("la evidencia liga el alcance: cambiar base, ámbito o sustituciones después la invalida", async () => {
  const report = scopedReport(pilotScope);
  const git = fakeGit([changes()], [], report);
  assert.deepEqual(await validateHistory(scopedLedger(report), git, head, start), []);
  const wider = scopedLedger(report, (text) => text.replace('      - "scripts/agents"\n', '      - "scripts/agents"\n      - "docs/operations"\n'));
  assert.match((await validateHistory(wider, git, head, start)).join(), /la evidencia no liga el alcance actual/);
  const moved = scopedLedger(report, (text) => text.replace(`    base_commit: "${start}"`, `    base_commit: "${"d".repeat(40)}"`));
  assert.match((await validateHistory(moved, git, head, start)).join(), /la evidencia no liga el alcance actual/);
  const absorbed = scopedLedger(report, (text) => `${text}  - id: "absorbida"
    name: "Absorbida"
    risk: "H"
    subsystem: "gobernanza"
    status: "SUSTITUIDA"
    implementer: "Codex"
    base_commit: "${start}"
    blockers_open: 0
    superseded_by: "piloto"
    end_commit: "${work}"
    owned_paths:
      - "scripts/agents"
`);
  assert.match((await validateHistory(absorbed, git, head, start)).join(), /la evidencia no liga el alcance actual/);
  const unscoped = JSON.stringify({ commit: work, ran_at: "2026-12-16T17:00:00Z", runs: [governanceRun] });
  assert.match((await validateHistory(scopedLedger(unscoped), fakeGit([changes()], [], unscoped), head, start)).join(),
    /la evidencia no liga el alcance actual/);
});

// Versión del registro con la evidencia vigente en ese momento.
const withEvidence = (text, evidence = digest) => text.replace("    owned_paths:",
  `    validated_commit: "${work}"\n    evidence_sha256: "${evidence}"\n    owned_paths:`);
// Tarea aprobada: Claude Code favorable y la plaza de Google Antigravity con los campos dados.
const acceptedText = (antigravityFields) => source.replace('"IMPLEMENTADA"', '"APROBADA"')
  .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${digest}"\n    owned_paths:`)
  .replace('        status: "PENDIENTE"\n        requested_by: "Codex"\n      - agent: "Google Antigravity"',
    `        status: "REVISADA"\n        requested_by: "Codex"\n        verdict: "APROBADA"\n        reviewed_commit: "${work}"\n      - agent: "Google Antigravity"`)
  .replace('        scope: "Riesgos"\n        status: "PENDIENTE"\n        requested_by: "Codex"\n', `        scope: "Riesgos"\n${antigravityFields}`);
const acceptedRisk = (extra) => parseLedger(acceptedText(
  `        status: "PENDIENTE_INTERVENCION_HUMANA"\n        requested_by: "Codex"\n        round: 3\n        escalation_reason: "rondas agotadas"\n${extra}`));

test("el usuario puede aceptar el riesgo de una plaza escalada y solo de una escalada", () => {
  assert.deepEqual(validateStructure(acceptedRisk('        risk_accepted: "Orden del usuario: integrar con los Alta como riesgo residual"\n'), handoff), []);
  assert.match(validateStructure(acceptedRisk(""), handoff).join(), /veredictos favorables|pendientes/);
  const onPending = parseLedger(source.replace('        requested_by: "Codex"\n      - agent: "Google Antigravity"',
    '        requested_by: "Codex"\n        risk_accepted: "x"\n      - agent: "Google Antigravity"'));
  assert.match(validateStructure(onPending, handoff).join(), /risk_accepted solo cabe en una revisión escalada/);
  assert.match(gateErrors(parseLedger("version: 2\n")).join(), /^$/);
});

test("las rondas avanzan de una en una desde la primera y escalar en la última es definitivo", async () => {
  const { at, git } = versioned();
  const reviewIn = (fields) => source.replace('        status: "PENDIENTE"\n        requested_by: "Codex"\n      - agent: "Google Antigravity"',
    `${fields}      - agent: "Google Antigravity"`);
  const resolved = (n) => reviewIn(`        status: "REVISADA"\n        requested_by: "Codex"\n        round: ${n}\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "${work}"\n`);
  const escalated = reviewIn('        status: "PENDIENTE_INTERVENCION_HUMANA"\n        requested_by: "Codex"\n        round: 3\n        escalation_reason: "rondas agotadas"\n');
  const afterVerdict = [at("3".repeat(40), escalated), at("2".repeat(40), resolved(3)), at("8".repeat(40), resolved(2)),
    at("7".repeat(40), resolved(1)), changes()];
  assert.match((await validateHistory(parseLedger(resolved(3)), git(afterVerdict), head, start)).join(),
    /escalada en la última ronda es definitiva/);
  assert.match((await validateHistory(parseLedger(resolved(3)), git([changes(), at("4".repeat(40), source)]), head, start)).join(),
    /las rondas avanzan de una en una/);
  assert.match((await validateHistory(parseLedger(resolved(2)), git([changes()]), head, start)).join(),
    /las rondas avanzan de una en una/);
});

test("las plantillas de trailer admiten las tareas M sin registro", () => {
  assert.match(read("AGENTS.md"), /Task: <id \| L \| M>/);
  assert.match(read(".agents/rules/antigravity.md"), /Task: <id \| L \| M>/);
});

// Hallazgo del plugin de seguridad sobre 52ec510: risk_accepted no puede servir para aprobarse a sí mismo.
test("aceptar el riesgo exige una revisión favorable real y una plaza que agotó la última ronda con veredicto", async () => {
  const allAccepted = parseLedger(source.replace('"IMPLEMENTADA"', '"APROBADA"')
    .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${digest}"\n    owned_paths:`)
    .replaceAll('        status: "PENDIENTE"\n        requested_by: "Codex"\n',
      '        status: "PENDIENTE_INTERVENCION_HUMANA"\n        requested_by: "Codex"\n        round: 3\n        escalation_reason: "rondas agotadas"\n        risk_accepted: "orden"\n'));
  assert.match(validateStructure(allAccepted, handoff).join(), /al menos una revisión favorable/);
  const { at, git } = versioned();
  const antigravity = (fields) => source.replace('        scope: "Riesgos"\n        status: "PENDIENTE"\n        requested_by: "Codex"\n',
    `        scope: "Riesgos"\n${fields}`);
  const resolved = (n) => withEvidence(antigravity(`        status: "REVISADA"\n        requested_by: "Codex"\n        round: ${n}\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "${work}"\n`));
  const exhausted = [at("1".repeat(40), resolved(3)), at("8".repeat(40), resolved(2)), at("7".repeat(40), resolved(1)), changes()];
  // Tras el commit validado solo llegan versiones del registro: no caducan la evidencia.
  const afterValidation = git(exhausted);
  afterValidation.commits = async (base) => base === work ? exhausted.filter((commit) => commit.files.includes(LEDGER)) : exhausted;
  const blob = afterValidation.blob;
  afterValidation.blob = async (ref, file) => file.endsWith("/antigravity.md")
    ? `Commit: ${work}\nVeredicto: CAMBIOS_REQUERIDOS\nEvidencia-SHA256: ${digest}\n` : blob(ref, file);
  assert.deepEqual(await validateHistory(acceptedRisk('        risk_accepted: "orden"\n'), afterValidation, head, start), []);
  const escalated = '        status: "PENDIENTE_INTERVENCION_HUMANA"\n        requested_by: "Codex"\n        escalation_reason: "sin cuota"\n';
  const early = parseLedger(acceptedText(`${escalated}        risk_accepted: "orden"\n`));
  assert.match((await validateHistory(early, git([at("9".repeat(40), antigravity(escalated)), changes()]), head, start)).join(),
    /risk_accepted solo tras agotar la última ronda con veredicto/);
});

// Ronda 1 de gov-2026-12-16-cierre (Codex y Google Antigravity sobre 3532430).
test("la composición de clientes Android y la subida de fotos de Desktop son H", () => {
  for (const file of ["android/app/src/main/java/org/example/core/AppContainer.kt",
    "android/app/src/main/java/org/example/data/repository/Repositories.kt",
    "desktop/src/main/java/org/example/data/repository/RecipeRepository.java"]) assert.ok(isHighRiskPath(file), file);
  assert.match(commitErrors([changes({ tasks: ["M"], files: ["android/app/src/main/java/org/example/core/AppContainer.kt"] })], []).join(),
    /tarea M no puede afectar rutas H/);
});

test("el riesgo aceptado se liga al informe de la ronda agotada y a la evidencia vigente", async () => {
  const { at, git } = versioned();
  const antigravity = (fields) => source.replace('        scope: "Riesgos"\n        status: "PENDIENTE"\n        requested_by: "Codex"\n',
    `        scope: "Riesgos"\n${fields}`);
  const resolved = (n, commit = work, evidence = digest, acting = "") => withEvidence(antigravity(`        status: "REVISADA"\n        requested_by: "Codex"\n        round: ${n}\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "${commit}"\n${acting}`), evidence);
  const run = async (third, reports) => {
    const history = [at("1".repeat(40), third), at("8".repeat(40), resolved(2)), at("7".repeat(40), resolved(1)), changes()];
    const fake = git(history);
    fake.commits = async (base) => base === work ? history.filter((commit) => commit.files.includes(LEDGER)) : history;
    const blob = fake.blob;
    fake.blob = async (ref, file) => file.endsWith("/antigravity.md") ? reports(ref) : blob(ref, file);
    return (await validateHistory(acceptedRisk('        risk_accepted: "orden"\n'), fake, head, start)).join();
  };
  const unfavourable = `Commit: ${work}\nVeredicto: CAMBIOS_REQUERIDOS\nEvidencia-SHA256: ${digest}\n`;
  assert.equal(await run(resolved(3), () => unfavourable), "");
  assert.match(await run(resolved(3), () => { throw new Error("ausente"); }), /falta el informe de la ronda agotada de Google Antigravity/);
  assert.match(await run(resolved(3), () => reviewReport), /falta el informe de la ronda agotada de Google Antigravity/);
  assert.match(await run(resolved(3, "e".repeat(40)), () => unfavourable), /Google Antigravity: el riesgo aceptado no cubre la evidencia vigente/);
  // Misma evidencia renovada (otra huella sobre el mismo commit): la decisión era sobre la anterior.
  assert.match(await run(resolved(3, work, "f".repeat(64)), () => unfavourable), /Google Antigravity: el riesgo aceptado no cubre la evidencia vigente/);
  // La ronda agotada la firmó otro agente efectivo (aquí, quien ocupa la otra plaza): no cuenta para esta plaza.
  const foreign = resolved(3, work, digest, '        acting_agent: "Claude Code"\n        substitution_reason: "sin cuota"\n');
  assert.match(await run(foreign, () => unfavourable), /Google Antigravity: el autor de la ronda agotada no es el de la plaza/);
});

test("sustituirse a sí mismo tras revisiones terminadas exige haber agotado una ronda, y el destino queda fijado", async () => {
  const { at, git } = versioned();
  const own = (status, by = "piloto") => `  - id: "previa"
    name: "Previa"
    risk: "H"
    subsystem: "gobernanza"
    status: "${status}"
    implementer: "Codex"
    base_commit: "${start}"
    blockers_open: 1
    validated_commit: "${work}"
    evidence_sha256: "${digest}"
${status === "SUSTITUIDA" ? `    superseded_by: "${by}"\n    end_commit: "${work}"\n` : ""}    owned_paths:
      - "scripts/agents"
    reviews:
      - agent: "Claude Code"
        scope: "Integración"
        status: "REVISADA"
        requested_by: "Codex"
        verdict: "CAMBIOS_REQUERIDOS"
        reviewed_commit: "${work}"
      - agent: "Google Antigravity"
        scope: "Riesgos"
        status: "PENDIENTE"
        requested_by: "Codex"
`;
  const history = [at("2".repeat(40), source + own("VALIDADA")), changes()];
  assert.match((await validateHistory(parseLedger(source + own("SUSTITUIDA")), git(history), head, start)).join(),
    /previa: sustituirse a sí mismo tras revisiones terminadas exige haber agotado la última ronda/);
  const moved = [at("3".repeat(40), source + own("SUSTITUIDA")), changes()];
  assert.match((await validateHistory(parseLedger(source + own("SUSTITUIDA", "otra")), git(moved), head, start)).join(),
    /no se reabre ni desplaza su end_commit ni su sucesora/);
});

test("una escalada por cuota en la última ronda, sin veredicto, puede volver a pendiente", async () => {
  const { at, git } = versioned();
  const antigravity = (fields) => source.replace('        scope: "Riesgos"\n        status: "PENDIENTE"\n        requested_by: "Codex"\n',
    `        scope: "Riesgos"\n${fields}`);
  const pending3 = antigravity('        status: "PENDIENTE"\n        requested_by: "Codex"\n        round: 3\n');
  const quota = antigravity('        status: "PENDIENTE_INTERVENCION_HUMANA"\n        requested_by: "Codex"\n        round: 3\n        escalation_reason: "sin cuota"\n');
  const second = antigravity(`        status: "REVISADA"\n        requested_by: "Codex"\n        round: 2\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "${work}"\n`);
  const first = second.replace("        round: 2\n", "        round: 1\n");
  const history = [at("4".repeat(40), quota), at("5".repeat(40), pending3), at("6".repeat(40), second), at("7".repeat(40), first), changes()];
  assert.deepEqual(await validateHistory(parseLedger(pending3), git(history), head, start), []);
});

test("el control de familia activa y el avatar de Desktop son H", () => {
  for (const file of ["desktop/src/main/java/org/example/core/AppContext.java",
    "desktop/src/main/java/org/example/data/repository/UserRepository.java"]) assert.ok(isHighRiskPath(file), file);
});

// gov-2026-12-17-merges: riesgo aceptado en la ronda 3 de Codex de gov-2026-12-16-cierre.
test("un merge que combina las dos ramas en una ruta H lista esa ruta y no se admite como limpio", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-merge-renombrado-"));
  try {
    const run = (...args) => execFileSync("git", [
      "-c", "user.name=Piloto local", "-c", "user.email=piloto@example.invalid", "-c", "commit.gpgsign=false",
      "-c", `core.hooksPath=${path.join(fixture, "sin-hooks")}`, ...args,
    ], { cwd: fixture, encoding: "utf8" }).trim();
    const write = (file, text) => {
      mkdirSync(path.dirname(path.join(fixture, file)), { recursive: true });
      writeFileSync(path.join(fixture, file), text);
    };
    run("init", "--quiet", "--template=");
    write("docs/guia.md", "uno\ndos\ntres\ncuatro\ncinco\n");
    run("add", "--all");
    run("commit", "--quiet", "-m", "Base");
    const base = run("rev-parse", "HEAD");
    const trunk = run("branch", "--show-current");
    // Rama lateral L: corrige el documento en su ruta antigua, que no es H.
    run("switch", "--quiet", "-c", "tema");
    write("docs/guia.md", "uno\ndos\ntres\ncuatro\ncinco corregido\n");
    run("commit", "--quiet", "--all", "-m", "Corrige", "-m", "Task: L\nAgent: Codex");
    run("switch", "--quiet", trunk);
    // Tronco: una tarea mueve el documento a una ruta H.
    mkdirSync(path.join(fixture, "docs/operations"), { recursive: true });
    run("mv", "docs/guia.md", "docs/operations/guia.md");
    run("commit", "--quiet", "-m", "Mueve", "-m", "Task: piloto\nAgent: Codex");
    run("merge", "--quiet", "--no-ff", "--no-edit", "tema");
    const merge = run("rev-parse", "HEAD");
    const commits = await createGit(fixture).commits(base, merge);
    const merged = commits.find((item) => item.hash === merge);
    const side = commits.find((item) => item.tasks.includes("L"));
    assert.deepEqual(side.files, ["docs/guia.md"]);
    assert.equal(merged.cleanMerge, true);
    assert.deepEqual(merged.files, ["docs/operations/guia.md"]);
    assert.match(commitErrors([merged], []).join(), /merge que combina las dos ramas en rutas H/);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("una plaza solo pasa de ronda tras un veredicto en la anterior", async () => {
  const { at, git } = versioned();
  const reviewIn = (fields) => source.replace('        status: "PENDIENTE"\n        requested_by: "Codex"\n      - agent: "Google Antigravity"',
    `${fields}      - agent: "Google Antigravity"`);
  const pending = (n) => reviewIn(`        status: "PENDIENTE"\n        requested_by: "Codex"\n        round: ${n}\n`);
  const resolved = (n) => reviewIn(`        status: "REVISADA"\n        requested_by: "Codex"\n        round: ${n}\n        verdict: "CAMBIOS_REQUERIDOS"\n        reviewed_commit: "${work}"\n`);
  const skipped = await validateHistory(parseLedger(pending(2)), git([at("2".repeat(40), pending(2)), at("8".repeat(40), source), changes()]), head, start);
  assert.match(skipped.join(), /Claude Code: una plaza solo pasa de ronda tras un veredicto en la anterior/);
  const ordered = await validateHistory(parseLedger(pending(2)), git([at("2".repeat(40), pending(2)), at("8".repeat(40), resolved(1)), changes()]), head, start);
  assert.doesNotMatch(ordered.join(), /solo pasa de ronda/);
  // Una REVISADA sin veredicto (ronda 1 de Codex de gov-2026-12-17-merges) no cuenta como resuelta.
  const silent = reviewIn(`        status: "REVISADA"\n        requested_by: "Codex"\n        reviewed_commit: "${work}"\n`);
  const unresolved = await validateHistory(parseLedger(pending(2)), git([at("2".repeat(40), pending(2)), at("8".repeat(40), silent), changes()]), head, start);
  assert.match(unresolved.join(), /Claude Code: una plaza solo pasa de ronda tras un veredicto en la anterior/);
});
