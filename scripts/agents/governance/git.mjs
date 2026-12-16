import { execFile } from "node:child_process";
import { promisify } from "node:util";

export const SHA = /^[a-f0-9]{40}$/;
const exec = promisify(execFile);

export function createGit(cwd) {
  const run = async (...args) => (
    await exec("git", ["--no-optional-locks", ...args], { cwd, maxBuffer: 8 * 1024 * 1024 })
  ).stdout;
  const words = (value) => value.trim().split(/\s+/).filter(Boolean);
  const paths = (value) => value.split("\0").filter(Boolean);
  const ranges = new Map();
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
    async attestedReview(head, file, agent) {
      try {
        const commit = (await run("log", "-1", "--format=%H", head, "--", `:(literal)${file}`)).trim();
        if (!SHA.test(commit)) return false;
        const [status, fingerprint, author] = (await run("show", "-s", "--format=%G?%x1f%GF%x1f%(trailers:key=Agent,valueonly)", commit)).trim().split("\x1f");
        const anchors = (await run("config", "--local", "--get-all", "recetas.governance.reviewer")).trim().split(/\r?\n/);
        const matches = anchors.filter((entry) => entry.endsWith(`|${fingerprint}`));
        return status === "G" && Boolean(fingerprint) && author === agent &&
          matches.length === 1 && matches[0] === `${agent}|${fingerprint}`;
      } catch {
        return false;
      }
    },
  };
}
