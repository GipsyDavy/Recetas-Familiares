import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { isHighRiskPath } from "./risk-surfaces.mjs";
import { createGit } from "./git.mjs";
import { pilotContext, PILOT_BRANCH } from "./pilot.mjs";
import { commitErrors, parseLedger, SUITE, validateHistory, validateStructure } from "./validate-review-ledger.mjs";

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
const validReport = JSON.stringify({
  commit: work, command: SUITE, ran_at: "2026-12-16T17:00:00Z", exit_code: 0, test_count: 21,
  passed: 21, failed: 0, skipped: 0, todo: 0, cancelled: 0, duration_ms: 1000,
});
const digest = createHash("sha256").update(validReport).digest("hex");
const implemented = () => parseLedger(source);
const validated = () => parseLedger(source.replace('"IMPLEMENTADA"', '"VALIDADA"')
  .replace("    owned_paths:", `    validated_commit: "${work}"\n    evidence_sha256: "${digest}"\n    owned_paths:`));
const changes = (overrides = {}) => ({
  hash: work, parents: [start], tasks: ["piloto"], authors: ["Codex"],
  files: ["scripts/agents/example.mjs"], ...overrides,
});
const fakeGit = (commits = [changes()], later = [], blob = validReport) => ({
  ancestor: async () => true,
  commits: async (base) => base === work ? later : commits,
  blob: async () => {
    if (blob === null) throw new Error("archivo ausente");
    return blob;
  },
  attestedReview: async () => false,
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
    "infra/backend/recetas-backend.service", "HANDOFF.md", "database/example.sql"]) assert.ok(isHighRiskPath(file), file);
  assert.equal(isHighRiskPath("docs/guia.md"), false);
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

test("la coordinación posterior no invalida un resultado técnico", async () => {
  const ledger = validated();
  const coordination = changes({ hash: head, files: [".agents/review-ledger.yaml", "HANDOFF.md",
    "docs/operations/validation/piloto.json"] });
  assert.deepEqual(await validateHistory(ledger, fakeGit([changes(), coordination], [coordination]), head, start), []);
});

test("una suite de gobernanza no valida un cambio de aplicación", async () => {
  const ledger = validated();
  ledger.tasks[0].owned_paths = ["android/app"];
  const git = fakeGit([changes({ files: ["android/app/example.kt"] })]);
  assert.match((await validateHistory(ledger, git, head, start)).join(), /falta un perfil autorizado/);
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

test("un veredicto declarado o un trailer sin firma no acredita a un revisor", async () => {
  const ledger = validated();
  const review = ledger.tasks[0].reviews[0];
  Object.assign(review, { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  const git = fakeGit();
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : `Commit: ${work}\nVeredicto: APROBADA\n`;
  assert.match((await validateHistory(ledger, git, head, start)).join(), /firma confiable/);
  git.attestedReview = async () => true;
  assert.deepEqual(await validateHistory(ledger, git, head, start), []);
});

test("el proceso del piloto se limita a su rama local sin upstream y a un árbol limpio", () => {
  assert.doesNotThrow(() => pilotContext(PILOT_BRANCH, "", ""));
  assert.throws(() => pilotContext("main", "", ""), /rama local autorizada/);
  assert.throws(() => pilotContext(PILOT_BRANCH, "", "refs/remotes/origin/piloto"), /sin upstream/);
  assert.throws(() => pilotContext(PILOT_BRANCH, " M AGENTS.md", ""), /árbol limpio/);
});

test("el workflow del piloto es informativo, sin permisos de escritura ni acceso a despliegue", () => {
  const workflow = read(".github/workflows/governance-pilot.yml");
  assert.match(workflow, /^permissions:\n  contents: read\n\njobs:/m);
  assert.match(workflow, new RegExp(`^      - ${PILOT_BRANCH}$`, "m"));
  assert.match(workflow, new RegExp(`^    if: github.ref == 'refs/heads/${PILOT_BRANCH}'$`, "m"));
  assert.match(workflow, /persist-credentials: false/);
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
      "-Name", "prueba-gobernanza", option], { cwd: fileURLToPath(root), encoding: "utf8", timeout: 10000 });
    assert.equal(result.error, undefined);
    assert.notEqual(result.status, 0);
    assert.match(result.stderr, new RegExp(`parameter.*'${option.slice(1)}'`, "is"));
  }
});
