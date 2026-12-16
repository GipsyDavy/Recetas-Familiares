import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { copyFileSync, linkSync, mkdirSync, mkdtempSync, readFileSync, rmSync, symlinkSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { isHighRiskPath } from "./risk-surfaces.mjs";
import { createGit, OPENSSH_KEYGEN, reviewerTrust } from "./git.mjs";
import { pilotContext, pilotResult, PILOT_BRANCH, registerEvidence, runPilot } from "./pilot.mjs";
import { commitErrors, main, parseLedger, SUITE, unsignedStatement, validateHistory, validateStructure } from "./validate-review-ledger.mjs";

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
  commits: async (base) => base === work ? later : commits,
  blob: async () => {
    if (blob === null) throw new Error("archivo ausente");
    return blob;
  },
  unsignedImplementation: async () => [],
  attestedFile: async () => false,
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
    ".env", "ops/ca.pem", "ops/key.key", "ios/signing.p12"]) assert.ok(isHighRiskPath(file), file);
  for (const file of ["docs/guia.md", "docs/gradle.md", "docs/media/guia.md", "docs/family/flujos.md", "docs/exampleDto.md"]) {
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
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : reviewReport;
  const policy = { trust: {} };
  assert.match((await validateHistory(ledger, git, head, start, policy)).join(), /firma confiable/);
  git.attestedFile = async () => true;
  assert.deepEqual(await validateHistory(ledger, git, head, start, policy), []);
  assert.match((await validateHistory(ledger, git, head, start)).join(), /falta un ancla confiable/);
});

test("un informe contradictorio o un veredicto desfavorable nunca acreditan una aprobación", async () => {
  const ledger = validated();
  const review = ledger.tasks[0].reviews[0];
  Object.assign(review, { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  const git = fakeGit();
  git.attestedFile = async () => true;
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
  assert.deepEqual(await validateHistory(ledger, git, head, start, { informative: true }), []);
  git.blob = async (_head, file) => file.endsWith(".json") ? validReport : reviewReport.replace("Veredicto:", "veredicto:");
  assert.match((await validateHistory(ledger, git, head, start, { informative: true })).join(), /informe ambiguo/);
  ledger.tasks[0].status = "APROBADA";
  Object.assign(ledger.tasks[0].reviews[1], { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  for (const verdict of ["RECHAZADA", "CAMBIOS_REQUERIDOS"]) {
    review.verdict = verdict;
    assert.match(validateStructure(ledger, handoff).join(), /veredictos favorables/);
  }
});

test("una revisión de implementación sin firma necesita una constancia exacta e independiente", async () => {
  const ledger = validated();
  const task = ledger.tasks[0];
  const proofFile = "docs/operations/validation/piloto/autoria-sin-firma.txt";
  Object.assign(task.reviews[0], { status: "REVISADA", verdict: "APROBADA", reviewed_commit: work });
  const proofCommit = changes({ hash: head, authors: ["Responsable"], files: [proofFile] });
  const git = fakeGit([changes(), proofCommit], [proofCommit]);
  // Solo el responsable puede registrar la constancia y no puede usar ese rol para tocar implementación.
  assert.deepEqual(commitErrors([proofCommit], [task]), []);
  assert.match(commitErrors([changes({ files: [proofFile] })], [task]).join(), /autor no habilitado/);
  assert.match(commitErrors([changes({ authors: ["Responsable"] })], [task]).join(), /solo registra la constancia/);
  git.unsignedImplementation = async () => [work];
  git.attestedFile = async (_head, _file, _name, principal) => principal === "claude-code";
  let proof = unsignedStatement(task, [work]);
  git.blob = async (_head, file) => file === proofFile ? proof : file.endsWith(".json") ? validReport : reviewReport;
  const policy = { trust: {} };
  assert.match((await validateHistory(ledger, git, head, start, policy)).join(), /constancia exacta y firmada/);
  git.attestedFile = async (_head, _file, _name, principal) => ["responsable", "claude-code"].includes(principal);
  assert.deepEqual(await validateHistory(ledger, git, head, start, policy), []);
  proof = proof.replace(work, head);
  assert.match((await validateHistory(ledger, git, head, start, policy)).join(), /constancia exacta y firmada/);
});

test("Git real comprueba identidad SSH, ancla externa, claves únicas y separación del firmante", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-firma-"));
  const repository = path.join(fixture, "repo");
  mkdirSync(repository);
  try {
    const run = (...args) => execFileSync("git", [
      "-c", "user.name=Prueba", "-c", "user.email=prueba@example.invalid",
      "-c", "commit.gpgsign=false", "-c", `core.hooksPath=${path.join(fixture, "sin-hooks")}`, ...args,
    ], { cwd: repository, encoding: "utf8" }).trim();
    const generate = (name) => {
      const key = path.join(fixture, name);
      execFileSync(OPENSSH_KEYGEN, ["-q", "-t", "ed25519", "-N", "", "-f", key]);
      return { key, publicKey: readFileSync(key + ".pub", "utf8").trim().split(/\s+/).slice(0, 2).join(" ") };
    };
    const reviewer = generate("revisor");
    const other = generate("otro");
    const owner = generate("responsable");
    const anchor = path.join(fixture, "allowed-signers");
    run("init", "--quiet", "--template=");
    const git = createGit(repository);
    writeFileSync(anchor, `claude-code ${reviewer.publicKey}\ncodex ${other.publicKey}\n`);
    const trust = await reviewerTrust(anchor, repository, git);
    const report = "review.md";
    let number = 0;
    const commit = (signer, agents = "Agent: Claude Code", file = report, content = `Informe ${++number}\n`) => {
      writeFileSync(path.join(repository, file), content);
      run("add", "--", file);
      const signing = signer ? ["-c", "gpg.format=ssh", "-c", `gpg.ssh.program=${OPENSSH_KEYGEN}`,
        "-c", `user.signingkey=${signer.key}`, "commit", "-S"] : ["commit"];
      run(...signing, "--quiet", "-m", "Informe", "-m", `${agents}\nTask: piloto`);
      return run("rev-parse", "HEAD");
    };
    const attest = (revision, anchorTrust = trust) =>
      git.attestedFile(revision, report, "Claude Code", "claude-code", anchorTrust);
    const unsigned = commit(null);
    assert.equal(await attest(unsigned), false);
    const foreign = commit(other, "Agent: Codex");
    assert.equal(await attest(foreign), false);
    const signed = commit(reviewer);
    assert.equal(await attest(signed), true);
    writeFileSync(anchor, `antigravity ${other.publicKey}\n`);
    const withoutReviewer = await reviewerTrust(anchor, repository, git);
    assert.equal(await attest(signed, withoutReviewer), false);
    writeFileSync(anchor, `claude-code ${other.publicKey}\n`);
    const wrongKey = await reviewerTrust(anchor, repository, git);
    assert.equal(await attest(signed, wrongKey), false);
    writeFileSync(anchor, `claude-code ${reviewer.publicKey}\ncodex ${other.publicKey}\n`);
    await assert.rejects(() => git.unsignedImplementation([{ hash: signed }], "Codex", "codex", trust), /no confiable/);
    assert.deepEqual(await git.unsignedImplementation([{ hash: foreign }, { hash: unsigned }], "Codex", "codex", trust), [unsigned]);
    assert.equal(await attest(commit(reviewer, "Agent: Google Antigravity")), false);
    assert.equal(await attest(commit(reviewer, "Agent: Claude Code\nAgent: Claude Code")), false);
    const localAnchor = path.join(repository, "allowed-signers");
    copyFileSync(anchor, localAnchor);
    await assert.rejects(() => reviewerTrust(localAnchor, repository, git), /fuera de todos/);
    const linked = path.join(fixture, "worktree enlazado");
    run("worktree", "add", "--quiet", "--detach", linked);
    const linkedAnchor = path.join(linked, "allowed-signers");
    copyFileSync(anchor, linkedAnchor);
    await assert.rejects(() => reviewerTrust(linkedAnchor, repository, git), /fuera de todos/);
    const linkedOutside = path.join(fixture, "ancla-enlazada");
    linkSync(localAnchor, linkedOutside);
    await assert.rejects(() => reviewerTrust(linkedOutside, repository, git), /sin enlaces/);
    rmSync(linkedOutside);
    const alias = path.join(fixture, "directorio-enlazado");
    symlinkSync(repository, alias, "junction");
    await assert.rejects(() => reviewerTrust(path.join(alias, "allowed-signers"), repository, git), /atravesar enlaces/);
    writeFileSync(anchor, `responsable ${owner.publicKey}\nclaude-code ${reviewer.publicKey}\ncodex ${other.publicKey}\n`);
    const ownerTrust = await reviewerTrust(anchor, repository, git);
    const proof = "autoria-sin-firma.txt";
    const text = unsignedStatement({ ...validated().tasks[0], validated_commit: unsigned }, [unsigned]);
    const authority = commit(owner, "Agent: Responsable", proof, text);
    assert.equal(await git.blob(authority, proof), text);
    assert.equal(await git.attestedFile(authority, proof, "Responsable", "responsable", ownerTrust), true);
    const untrusted = commit(reviewer, "Agent: Responsable", proof, text + "\n");
    assert.equal(await git.attestedFile(untrusted, proof, "Responsable", "responsable", ownerTrust), false);
    writeFileSync(anchor, `claude-code ${reviewer.publicKey}\nantigravity ${reviewer.publicKey}\n`);
    await assert.rejects(() => reviewerTrust(anchor, repository, git), /duplicados/);
  } finally {
    rmSync(fixture, { recursive: true, force: true });
  }
});

test("el proceso del piloto se limita a su rama local sin upstream y a un árbol limpio", () => {
  assert.doesNotThrow(() => pilotContext(PILOT_BRANCH, "", ""));
  assert.throws(() => pilotContext("main", "", ""), /rama local autorizada/);
  assert.throws(() => pilotContext(PILOT_BRANCH, "", "refs/remotes/origin/piloto"), /sin upstream/);
  assert.throws(() => pilotContext(PILOT_BRANCH, " M AGENTS.md", ""), /árbol limpio/);
});

test("el resultado TAP exige un total único, cero omisiones y tiempo dentro del límite", () => {
  const stdout = "# tests 3\n# pass 3\n# fail 0\n# cancelled 0\n# skipped 0\n# todo 0\n";
  const time = new Date();
  assert.equal(pilotResult({ status: 0, stdout }, work, time, 30).passed, 3);
  assert.throws(() => pilotResult({ status: 0, stdout: stdout + "# pass 3\n" }, work, time, 30), /declara.*una vez/);
  assert.throws(() => pilotResult({ status: 0, stdout: stdout.replace("# skipped 0", "# skipped 1") }, work, time, 30), /incumple/);
  assert.throws(() => pilotResult({ status: 0, stdout }, work, time, 120001), /incumple/);
  assert.throws(() => pilotResult({ status: 1, stdout }, work, time, 30), /no completó/);
});

test("el piloto renueva la evidencia y rechaza cambios concurrentes o destinos enlazados", async () => {
  const fixture = mkdtempSync(path.join(tmpdir(), "recetas-piloto-"));
  try {
    const directory = path.join(fixture, "docs/operations/validation");
    mkdirSync(directory, { recursive: true });
    const record = path.join(directory, "gov-2026-09-17.json");
    const runSuite = () => ({ status: 0, stdout: "# tests 1\n# pass 1\n# fail 0\n# cancelled 0\n# skipped 0\n# todo 0\n" });
    const git = { run: async (cmd) => cmd === "branch" ? PILOT_BRANCH : "", head: async () => work };
    await runPilot(fixture, git, runSuite);
    assert.equal(JSON.parse(readFileSync(record, "utf8")).commit, work);
    git.head = async () => head;
    await runPilot(fixture, git, runSuite);
    assert.equal(JSON.parse(readFileSync(record, "utf8")).commit, head);
    let calls = 0;
    git.head = async () => ++calls === 1 ? work : head;
    await assert.rejects(() => runPilot(fixture, git, runSuite), /commit cambió/);
    rmSync(record);
    const elsewhere = path.join(fixture, "protegido.json");
    writeFileSync(elsewhere, "protegido");
    linkSync(elsewhere, record);
    await assert.rejects(() => registerEvidence(fixture, { commit: work }), /sin enlaces/);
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

test("el workflow del piloto es informativo, sin permisos de escritura ni acceso a despliegue", () => {
  const workflow = read(".github/workflows/governance-pilot.yml");
  assert.match(workflow, /^permissions:\n  contents: read\n\njobs:/m);
  assert.match(workflow, new RegExp(`^      - ${PILOT_BRANCH}$`, "m"));
  assert.match(workflow, new RegExp(`^    if: github.ref == 'refs/heads/${PILOT_BRANCH}'$`, "m"));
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
