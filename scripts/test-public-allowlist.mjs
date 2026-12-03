import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

import {
  checkPublicAllowlist,
  loadPublicAllowlist,
  matchesPublicPattern,
  publicGitPathspecs,
  selectPublicFiles
} from "./check-public-allowlist.mjs";

function write(file, content) {
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, content);
}

function git(cwd, args) {
  const result = spawnSync("git", args, { cwd, encoding: "utf8" });
  assert.equal(result.status, 0, result.stderr);
  return result.stdout;
}

function fixture(t) {
  const root = mkdtempSync(join(tmpdir(), "l3-allowlist-test-"));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  const repo = join(root, "l3water");
  for (const file of [
    "README.md",
    "pom.xml",
    "src/main/App.java",
    "src/test/AppTest.java",
    "docs/public.md",
    "docs/internal-plan.md",
    ".verify/probe.mjs",
    ".env",
    "l3-commercial/License.java"
  ]) write(join(repo, file), "fixture\n");
  git(repo, ["init", "-b", "main"]);
  git(repo, ["config", "user.name", "allowlist-test"]);
  git(repo, ["config", "user.email", "allowlist-test@example.invalid"]);
  git(repo, ["add", "."]);
  git(repo, ["commit", "-m", "fixture"]);
  const rules = {
    include: ["README.md", "pom.xml", "src/**", "docs/*.md"],
    exclude: ["docs/internal-plan.md", "**/.verify/**", "**/l3-commercial/**"]
  };
  const manifest = join(root, "allowlist.json");
  writeFileSync(manifest, JSON.stringify({ schemaVersion: 1, repositories: { l3water: rules } }));
  return { root, repo, rules, manifest };
}

test("glob matching supports root files and recursive directories", () => {
  assert.equal(matchesPublicPattern("README.md", "README.md"), true);
  assert.equal(matchesPublicPattern("src/main/App.java", "src/**"), true);
  assert.equal(matchesPublicPattern("src/App.java", "src/**"), true);
  assert.equal(matchesPublicPattern("other/src/App.java", "src/**"), false);
  assert.equal(matchesPublicPattern("docs/internal-plan.md", "docs/*.md"), true);
});

test("selection is default deny and exclusions win", t => {
  const { repo, rules } = fixture(t);
  const result = selectPublicFiles(repo, rules);
  assert.deepEqual(result.selected, [
    "README.md",
    "docs/public.md",
    "pom.xml",
    "src/main/App.java",
    "src/test/AppTest.java"
  ]);
  assert.ok(result.excludedTracked.includes(".env"));
  assert.ok(result.excludedTracked.includes("docs/internal-plan.md"));
  assert.ok(result.excludedTracked.includes("l3-commercial/License.java"));
  const pathspecSelection = git(repo, ["ls-files", "-z", "--", ...publicGitPathspecs(rules)])
    .split("\0")
    .filter(Boolean);
  assert.deepEqual(pathspecSelection, result.selected);
});

test("git pathspecs preserve literal files and glob exclusions", () => {
  const rules = { include: ["README.md", "src/**"], exclude: ["src/private/**", ".env"] };
  assert.deepEqual(publicGitPathspecs(rules), [
    ":(literal)README.md",
    ":(glob)src/**",
    ":(exclude,glob)src/private/**",
    ":(exclude,literal).env"
  ]);
});

test("invalid allowlist patterns are rejected", t => {
  const { root, manifest } = fixture(t);
  const config = loadPublicAllowlist(root, manifest);
  config.repositories.l3water.include.push("../outside");
  writeFileSync(manifest, JSON.stringify(config));
  assert.throws(() => loadPublicAllowlist(root, manifest), /模式越界/);
});

test("missing repository is a gate failure", t => {
  const { root, manifest } = fixture(t);
  const result = checkPublicAllowlist(root, { manifestPath: manifest, repositories: ["missing"] });
  assert.ok(result.errors.some(error => error.includes("缺少仓：missing")));
});

test("absent optional repository is skipped only in default scope", t => {
  const { repo, manifest } = fixture(t);
  const config = loadPublicAllowlist(repo, manifest);
  config.repositories["l3-mobile"] = { optional: true, include: ["README.md"] };
  writeFileSync(manifest, JSON.stringify(config));

  const defaultResult = checkPublicAllowlist(repo, { manifestPath: manifest });
  assert.deepEqual(defaultResult.errors, []);
  assert.deepEqual(defaultResult.skipped, [
    {
      name: "l3-mobile",
      sourcePath: "../l3-mobile",
      reason: "optional-repository-absent"
    }
  ]);

  const explicitResult = checkPublicAllowlist(repo, {
    manifestPath: manifest,
    repositories: ["l3-mobile"]
  });
  assert.ok(explicitResult.errors.some(error => error.includes("l3-mobile 不是 git 仓")));
});

test("strict mode rejects tracked files outside the public allowlist", t => {
  const { repo, manifest } = fixture(t);
  const result = checkPublicAllowlist(repo, { manifestPath: manifest, strict: true });
  assert.ok(result.errors.some(error =>
    error.includes("不在公开 allowlist 的已跟踪文件 4 个")
  ));
  assert.ok(result.errors.some(error => error.includes("docs/internal-plan.md")));
});

test("strict mode is enforced by the CLI", t => {
  const { repo, manifest } = fixture(t);
  const script = join(dirname(fileURLToPath(import.meta.url)), "check-public-allowlist.mjs");
  const result = spawnSync(process.execPath, [
    script,
    "--root", repo,
    "--manifest", manifest,
    "--strict"
  ], { encoding: "utf8" });
  assert.equal(result.status, 1);
  assert.match(result.stderr, /不在公开 allowlist 的已跟踪文件/);
});
