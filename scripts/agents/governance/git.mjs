import { execFile } from "node:child_process";
import { createHash } from "node:crypto";
import { lstat, readFile, realpath } from "node:fs/promises";
import path from "node:path";
import { promisify } from "node:util";

export const SHA = /^[a-f0-9]{40}$/;
export const OPENSSH_KEYGEN = process.platform === "win32"
  ? path.join(process.env.SystemRoot ?? "C:\\Windows", "System32", "OpenSSH", "ssh-keygen.exe")
  : "ssh-keygen";
const exec = promisify(execFile);

function contains(directory, file) {
  const relative = path.relative(directory, file);
  return relative === "" || (!path.isAbsolute(relative) && relative !== ".." && !relative.startsWith(`..${path.sep}`));
}

export async function reviewerTrust(file, root, git) {
  if (!path.isAbsolute(file)) throw new Error("el ancla debe usar una ruta absoluta");
  const stat = await lstat(file);
  if (!stat.isFile() || stat.nlink !== 1) throw new Error("el ancla debe ser un archivo regular sin enlaces");
  for (let directory = path.dirname(file); directory !== path.dirname(directory); directory = path.dirname(directory)) {
    if ((await lstat(directory)).isSymbolicLink()) throw new Error("la ruta del ancla no puede atravesar enlaces");
  }
  const resolved = await realpath(file);
  const gitDir = (await git.run("rev-parse", "--path-format=absolute", "--git-common-dir")).trim();
  const worktrees = (await git.run("worktree", "list", "--porcelain", "-z")).split("\0")
    .filter((entry) => entry.startsWith("worktree ")).map((entry) => entry.slice(9));
  if (!worktrees.length || worktrees.some((directory) => !path.isAbsolute(directory))) {
    throw new Error("no se pudo identificar la lista de worktrees");
  }
  for (const directory of new Set([root, gitDir, ...worktrees])) {
    if (contains(directory, resolved)) throw new Error("el ancla debe estar fuera de todos los worktrees y de Git");
    try {
      if (contains(await realpath(directory), resolved)) throw new Error("el ancla debe estar fuera de todos los worktrees y de Git");
    } catch (error) {
      if (error.code !== "ENOENT") throw error;
    }
  }
  const fingerprints = new Map();
  for (const line of (await readFile(resolved, "utf8")).split(/\r?\n/)) {
    if (!line.trim() || line.trimStart().startsWith("#")) continue;
    const match = /^(claude-code|antigravity|codex|responsable)[ \t]+ssh-ed25519[ \t]+([A-Za-z0-9+/]+={0,2})$/.exec(line.trimEnd());
    if (!match) throw new Error("entrada de firmante inválida en el ancla");
    const [, principal, encoded] = match;
    const publicKey = Buffer.from(encoded, "base64");
    if (publicKey.length !== 51 || publicKey.readUInt32BE(0) !== 11 ||
        publicKey.subarray(4, 15).toString() !== "ssh-ed25519" || publicKey.readUInt32BE(15) !== 32) {
      throw new Error("clave pública Ed25519 inválida");
    }
    const fingerprint = `SHA256:${createHash("sha256").update(publicKey).digest("base64").replace(/=+$/, "")}`;
    if (fingerprints.has(principal) || [...fingerprints.values()].includes(fingerprint)) throw new Error("firmante o clave duplicados");
    fingerprints.set(principal, fingerprint);
  }
  if (!fingerprints.size) throw new Error("ancla sin firmantes");
  return { file: resolved, fingerprints };
}

export function createGit(cwd) {
  const run = async (...args) => (
    await exec("git", ["--no-optional-locks", "--no-replace-objects", ...args], { cwd, maxBuffer: 8 * 1024 * 1024 })
  ).stdout;
  const words = (value) => value.trim().split(/\s+/).filter(Boolean);
  const paths = (value) => value.split("\0").filter(Boolean);
  const ranges = new Map();
  async function signature(commit, trust) {
    const object = await run("cat-file", "commit", commit);
    const headers = object.split("\n\n", 1)[0];
    if (!/^gpgsig(?:-sha256)? /m.test(headers)) return null;
    if (!/^gpgsig -----BEGIN SSH SIGNATURE-----$/m.test(headers)) return { status: "E" };
    const result = await run("-c", "gpg.format=ssh", "-c", `gpg.ssh.program=${OPENSSH_KEYGEN}`,
      "-c", `gpg.ssh.allowedSignersFile=${trust.file}`, "show", "-s",
      "--format=%G?%x1f%GS%x1f%GF%x1f%(trailers:key=Agent,valueonly,separator=%x1e)", commit);
    const [status, principal, fingerprint, author] = result.trimEnd().split("\x1f");
    return { status, principal, fingerprint, author };
  }
  function trustedSignature(signed, agent, principal, trust) {
    const expected = trust?.fingerprints.get(principal);
    return signed?.status === "G" && signed.principal === principal && signed.author === agent &&
      Boolean(expected) && signed.fingerprint === expected;
  }
  return {
    run,
    head: async () => (await run("rev-parse", "HEAD")).trim(),
    async ancestor(base, end) {
      try {
        await run("merge-base", "--is-ancestor", base, end);
        return true;
      } catch {
        return false;
      }
    },
    commits(base, end) {
      const range = `${base}..${end}`;
      if (!ranges.has(range)) {
        ranges.set(range, (async () => {
          const output = await run("log", "--format=%H%x1f%P%x1f%(trailers:key=Task,valueonly,separator=%x1e)%x1f%(trailers:key=Agent,valueonly,separator=%x1e)%x1d", range, "--");
          return Promise.all(output.trim().split("\x1d").filter((line) => line.trim()).map(async (line) => {
            const [hash, parents, tasks, authors] = line.trimStart().split("\x1f");
            const files = await run("diff-tree", "--no-commit-id", "--name-only", "--no-renames", "-r", "-z", hash, "--");
            return { hash, parents: words(parents), tasks: tasks.split("\x1e").filter(Boolean),
              authors: authors.split("\x1e").filter(Boolean), files: paths(files) };
          }));
        })());
      }
      return ranges.get(range);
    },
    async blob(ref, file) {
      const mode = await run("ls-tree", ref, "--", `:(literal)${file}`);
      if (!/^100(?:644|755) blob /.test(mode)) throw new Error(`No es un archivo regular en ${ref}: ${file}`);
      return run("show", `${ref}:${file}`);
    },
    async unsignedImplementation(implementation, agent, principal, trust) {
      const unsigned = [];
      for (const { hash } of implementation) {
        const signed = await signature(hash, trust);
        if (signed === null) unsigned.push(hash);
        else if (!trustedSignature(signed, agent, principal, trust)) {
          throw new Error(`firma de implementación no confiable en ${hash}`);
        }
      }
      return unsigned;
    },
    async attestedFile(head, file, agent, principal, trust) {
      if (!trust?.fingerprints.has(principal)) return false;
      try {
        const commit = (await run("log", "-1", "--format=%H", head, "--", `:(literal)${file}`)).trim();
        if (!SHA.test(commit)) return false;
        return trustedSignature(await signature(commit, trust), agent, principal, trust);
      } catch {
        return false;
      }
    },
  };
}
