import { execFile } from "node:child_process";
import { promisify } from "node:util";

export const SHA = /^[a-f0-9]{40}$/;
const exec = promisify(execFile);

export function createGit(cwd) {
  const run = async (...args) => (
    await exec("git", ["--no-optional-locks", "--no-replace-objects", ...args], { cwd, maxBuffer: 8 * 1024 * 1024 })
  ).stdout;
  const words = (value) => value.trim().split(/\s+/).filter(Boolean);
  const paths = (value) => value.split("\0").filter(Boolean);
  const ranges = new Map();
  // Un merge es limpio si su árbol es exactamente la fusión automática de sus dos padres: no introduce cambios propios.
  const cleanMerge = async (hash, [first, second]) => {
    try {
      const merged = (await run("merge-tree", "--write-tree", first, second)).split("\n")[0].trim();
      return merged === (await run("rev-parse", `${hash}^{tree}`)).trim();
    } catch {
      return false;
    }
  };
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
            const [hash, parentList, tasks, authors] = line.trimStart().split("\x1f");
            const parents = words(parentList);
            const files = await run("diff-tree", "--no-commit-id", "--name-only", "--no-renames", "-r", "-z", hash, "--");
            return { hash, parents, tasks: tasks.split("\x1e").filter(Boolean),
              authors: authors.split("\x1e").filter(Boolean), files: paths(files),
              cleanMerge: parents.length === 2 && await cleanMerge(hash, parents) };
          }));
        })());
      }
      return ranges.get(range);
    },
    // Todos los commits que cambian el registro, también los de ramas fusionadas, en orden topológico del más antiguo
    // al más reciente: un merge no puede ocultar versiones intermedias del registro.
    async ledgerCommits(base, end) {
      return words(await run("log", "--full-history", "--topo-order", "--reverse", "--format=%H", `${base}..${end}`, "--",
        ".agents/review-ledger.yaml"));
    },
    async blob(ref, file) {
      const mode = await run("ls-tree", ref, "--", `:(literal)${file}`);
      if (!/^100(?:644|755) blob /.test(mode)) throw new Error(`No es un archivo regular en ${ref}: ${file}`);
      return run("show", `${ref}:${file}`);
    },
  };
}
