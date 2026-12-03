import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

import { checkPublicFrontendClosure } from "./check-public-frontend-closure.mjs";

const sourceRoot = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const rules = {
  include: ["src/**"],
  exclude: ["src/private/**"]
};

function fixture(t, files) {
  const base = mkdtempSync(join(tmpdir(), "l3-frontend-closure-"));
  t.after(() => rmSync(base, { recursive: true, force: true }));
  const root = join(base, "l3water");
  const web = join(base, "l3-web");
  mkdirSync(root, { recursive: true });
  mkdirSync(web, { recursive: true });
  for (const [name, content] of Object.entries(files)) {
    const file = join(web, name);
    mkdirSync(dirname(file), { recursive: true });
    writeFileSync(file, content);
  }
  const git = args => {
    const result = spawnSync("git", args, { cwd: web, encoding: "utf8" });
    assert.equal(result.status, 0, result.stderr);
  };
  git(["init", "-b", "main"]);
  git(["config", "user.name", "closure-test"]);
  git(["config", "user.email", "closure-test@example.invalid"]);
  git(["add", "."]);
  git(["commit", "-m", "fixture"]);
  return { base, root, web };
}

function check(root) {
  return checkPublicFrontendClosure(root, {
    webPath: "../l3-web",
    config: { repositories: { "l3-web": rules } }
  });
}

test("excluded alias imports fail the public frontend closure gate", t => {
  const { root } = fixture(t, {
    "src/router.ts": 'export const page = () => import("@/private/page.vue");\n',
    "src/private/page.vue": "<template><div /></template>\n"
  });
  const result = check(root);
  assert.equal(result.errors.length, 1);
  assert.match(result.errors[0], /private\/page\.vue/);
});

test("relative imports resolve public index files", t => {
  const { root } = fixture(t, {
    "src/router.ts": 'import Page from "./pages";\n',
    "src/pages/index.vue": "<template><div /></template>\n"
  });
  assert.deepEqual(check(root).errors, []);
});

test("missing relative dependencies fail instead of being ignored", t => {
  const { root } = fixture(t, {
    "src/router.ts": 'import Page from "./missing";\n'
  });
  const result = check(root);
  assert.equal(result.errors.length, 1);
  assert.match(result.errors[0], /\.\/missing/);
});

test("external package imports do not require public source files", t => {
  const { root } = fixture(t, {
    "src/main.ts": 'import { ref } from "vue";\nimport meta from "./meta.json";\n',
    "src/meta.json": "{}\n"
  });
  const result = check(root);
  assert.deepEqual(result.errors, []);
  assert.equal(result.imports, 1);
});

test("component globs cannot expose excluded commercial files", t => {
  const { root } = fixture(t, {
    "src/router.ts": 'const pages = import.meta.glob("/src/**/*.vue");\n',
    "src/modules/public.vue": "<template><div /></template>\n",
    "src/private/private.vue": "<template><div /></template>\n"
  });
  const result = check(root);
  assert.equal(result.errors.length, 1);
  assert.match(result.errors[0], /import\.meta\.glob.*private\/private\.vue/);
});

test("negative component glob patterns keep private files unreachable", t => {
  const { root } = fixture(t, {
    "src/router.ts": 'const pages = import.meta.glob(["/src/modules/**/*.{vue,tsx}", "!/src/modules/private/**"]);\n',
    "src/modules/public.vue": "<template><div /></template>\n",
    "src/modules/private/page.vue": "<template><div /></template>\n"
  });
  assert.deepEqual(check(root).errors, []);
});

test("real repository closure is checked through the CLI", t => {
  const result = spawnSync(process.execPath, [
    join(sourceRoot, "scripts", "check-public-frontend-closure.mjs"),
    "--root",
    sourceRoot
  ], { encoding: "utf8" });
  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /0 个缺失/);
});
