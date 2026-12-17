import { execFile } from "node:child_process";
import { mkdtemp, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import path from "node:path";
import { promisify } from "node:util";

export const SHA = /^[a-f0-9]{40}$/;
const exec = promisify(execFile);

export function createGit(cwd) {
  const runWith = async (env, ...args) => (
    await exec("git", ["--no-optional-locks", "--no-replace-objects", ...args],
      { cwd, maxBuffer: 8 * 1024 * 1024, env: { ...process.env, ...env } })
  ).stdout;
  const run = (...args) => runWith({}, ...args);
  const words = (value) => value.trim().split(/\s+/).filter(Boolean);
  const paths = (value) => value.split("\0").filter(Boolean);
  const ranges = new Map();
  // Un merge es limpio si su árbol es exactamente la fusión automática de sus dos padres: no introduce cambios propios.
  // merge-tree escribe los objetos que calcula en un almacén temporal (el del repositorio solo se lee), así que no
  // depende de tener escritura. Código 1 = conflictos, luego no es limpio; cualquier otro fallo es un error, no un «no».
  const cleanMerge = async (hash, [first, second]) => {
    const objects = (await run("rev-parse", "--path-format=absolute", "--git-path", "objects")).trim();
    const scratch = await mkdtemp(path.join(tmpdir(), "recetas-merge-tree-"));
    try {
      let merged;
      try {
        merged = (await runWith({ GIT_OBJECT_DIRECTORY: scratch, GIT_ALTERNATE_OBJECT_DIRECTORIES: objects },
          "merge-tree", "--write-tree", first, second)).split("\n")[0].trim();
      } catch (error) {
        if (error.code === 1) return false;
        throw new Error(`merge-tree falló al comprobar el merge ${hash.slice(0, 10)}: ${error.message}`);
      }
      return merged === (await run("rev-parse", `${hash}^{tree}`)).trim();
    } finally {
      await rm(scratch, { recursive: true, force: true });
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
            // En un merge, -c lista las rutas cuyo resultado difiere de todos los padres: lo que la fusión combina de
            // ambas ramas (p. ej. una edición lateral llevada a una ruta renombrada), que diff-tree sin -c no muestra.
            const files = await run("diff-tree", ...(parents.length > 1 ? ["-c"] : []), "--no-commit-id", "--name-only",
              "--no-renames", "-r", "-z", hash, "--");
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
