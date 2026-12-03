import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import test from "node:test";

import { checkPublicContent, publicReport } from "./check-public-content.mjs";

function write(file, content) {
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, content);
}

function git(cwd, args) {
  const result = execFileSync("git", args, { cwd, encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] });
  return result;
}

function fixture(t, files = {}) {
  const root = mkdtempSync(join(tmpdir(), "l3-public-content-"));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  const repo = root;
  const content = {
    "README.md": "community release\n",
    "src/App.java": "class App {}\n",
    ...files
  };
  for (const [file, text] of Object.entries(content)) write(join(repo, file), text);
  write(join(root, "scripts/public-allowlist.json"), JSON.stringify({
    schemaVersion: 1,
    repositories: {
      l3water: {
        include: ["README.md", "src/**"],
        exclude: ["docs/private.md"]
      }
    }
  }));
  git(repo, ["init", "-b", "main"]);
  git(repo, ["config", "user.name", "public-content-test"]);
  git(repo, ["config", "user.email", "public-content-test@example.invalid"]);
  git(repo, ["add", "."]);
  git(repo, ["commit", "-m", "fixture"]);
  return { root, repo };
}

test("clean public selection passes", t => {
  const { root } = fixture(t);
  const result = checkPublicContent(root);
  assert.deepEqual(result.errors, []);
  assert.deepEqual(result.totals, { "credential-format": 0, "internal-path": 0 });
  assert.equal(result.repositories[0].scannedFiles, 2);
});

test("credential formats fail without exposing the value in the report", t => {
  const { root, repo } = fixture(t);
  const token = `gh${"p"}_${"A".repeat(40)}`;
  write(join(repo, "README.md"), `token=${token}\n`);
  const result = checkPublicContent(root);
  assert.equal(result.totals["credential-format"], 1);
  assert.equal(result.repositories[0].details[0].rule, "github-token");
  const report = publicReport(result);
  assert.equal(report.status, "failed");
  assert.ok(!JSON.stringify(report).includes(token));
});

test("workstation absolute paths fail closed", t => {
  const { root, repo } = fixture(t);
  const authorPath = `C:${String.fromCharCode(92)}fixture${String.fromCharCode(92)}source`;
  write(join(repo, "README.md"), `source=${authorPath}\n`);
  const result = checkPublicContent(root);
  assert.equal(result.totals["internal-path"], 1);
  assert.equal(result.repositories[0].details[0].rule, "windows-absolute-path");
});

test("excluded private evidence is not scanned as public content", t => {
  const { root } = fixture(t, { "docs/private.md": "private fixture\n" });
  const result = checkPublicContent(root);
  assert.deepEqual(result.errors, []);
  assert.equal(result.repositories[0].selectedFiles, 2);
  assert.equal(result.repositories[0].scannedFiles, 2);
});
