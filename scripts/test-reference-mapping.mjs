import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import {
  mkdtempSync,
  readFileSync,
  rmSync,
  writeFileSync
} from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const cli = join(root, "scripts", "reference-mapping.mjs");
const fixture = join(root, "examples", "reference-mapping");

function temp(t) {
  const dir = mkdtempSync(join(tmpdir(), "l3-reference-cli-"));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  return dir;
}

function run(args) {
  return spawnSync(process.execPath, [cli, ...args], { cwd: root, encoding: "utf8" });
}

function publish(dir, version, release, expected, file = `mapping-v${version}.yaml`) {
  return run([
    "publish",
    "--dir", dir,
    "--file", join(fixture, file),
    "--id", "orchard-work-order",
    "--version", String(version),
    "--release", release,
    "--published-by", "cli-test",
    "--expected-active-version", String(expected)
  ]);
}

function pointer(dir) {
  return join(dir, ".releases", "orchard-work-order", "active.json");
}

test("shipped fixture passes the structural check", () => {
  const result = run(["check"]);
  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /夹具结构检查通过/);
});

test("publish and rollback write a verified nine-field pointer", t => {
  const dir = temp(t);
  assert.equal(publish(dir, 1, "release-1", 0).status, 0);
  assert.equal(publish(dir, 2, "release-2", 1).status, 0);

  const rollback = run([
    "rollback",
    "--dir", dir,
    "--id", "orchard-work-order",
    "--version", "1",
    "--release", "release-1",
    "--published-by", "cli-test",
    "--expected-active-version", "2"
  ]);
  assert.equal(rollback.status, 0, rollback.stderr);

  const active = JSON.parse(readFileSync(pointer(dir), "utf8"));
  const payload = readFileSync(join(dir, ".releases", "orchard-work-order", "release-1.yaml"));
  assert.equal(Object.keys(active).length, 9);
  assert.equal(active.action, "ROLLBACK");
  assert.equal(active.releaseId, "release-1");
  assert.equal(active.version, 1);
  assert.equal(active.expectedActiveVersion, 2);
  assert.equal(active.state, "COMMITTED");
  assert.equal(active.sha256, createHash("sha256").update(payload).digest("hex"));
});

test("immutable payload cannot be replaced under the same release id", t => {
  const dir = temp(t);
  assert.equal(publish(dir, 1, "release-1", 0).status, 0);
  const result = publish(dir, 2, "release-1", 1);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /不可变载荷已存在且内容不同/);
  assert.equal(JSON.parse(readFileSync(pointer(dir), "utf8")).releaseId, "release-1");
});

test("expected active version mismatch leaves the pointer unchanged", t => {
  const dir = temp(t);
  assert.equal(publish(dir, 1, "release-1", 0).status, 0);
  const before = readFileSync(pointer(dir), "utf8");
  const result = publish(dir, 2, "release-2", 0);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /expectedActiveVersion=0 与当前 1 不一致/);
  assert.equal(readFileSync(pointer(dir), "utf8"), before);
});

test("corrupt pointer is not silently overwritten", t => {
  const dir = temp(t);
  assert.equal(publish(dir, 1, "release-1", 0).status, 0);
  writeFileSync(pointer(dir), "{broken", "utf8");
  const result = publish(dir, 2, "release-2", 1);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /活动指针已损坏/);
  assert.equal(readFileSync(pointer(dir), "utf8"), "{broken");
});

test("semantically invalid pointer is not silently overwritten", t => {
  const dir = temp(t);
  assert.equal(publish(dir, 1, "release-1", 0).status, 0);
  const active = JSON.parse(readFileSync(pointer(dir), "utf8"));
  const invalid = JSON.stringify({ ...active, state: "DRAFT", extra: true });
  writeFileSync(pointer(dir), invalid, "utf8");
  const result = publish(dir, 2, "release-2", 1);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /活动指针结构非法/);
  assert.equal(readFileSync(pointer(dir), "utf8"), invalid);
});
