import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";

import {
  compareVersions,
  discoverReleases,
  executeRelease,
  parseArgs,
  planRelease,
  sha256File
} from "./apply-migrations.mjs";

const checksum = "a".repeat(64);

function release(version = "0.1.0-m1", files = ["V1__change.sql"]) {
  return {
    version,
    precheck: `${version}/precheck.sql`,
    verify: `${version}/verify.sql`,
    scripts: files.map(file => ({ file, relative: `${version}/${file}`, path: `${version}/${file}`, order: Number(/^V(\d+)/.exec(file)[1]), sha256: checksum }))
  };
}

function temp(t) {
  const dir = mkdtempSync(join(tmpdir(), "l3-migration-test-"));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  return dir;
}

test("versions sort by numeric core and prerelease rules", () => {
  assert.ok(compareVersions("0.1.0-m2", "0.1.0-m10") < 0);
  assert.ok(compareVersions("0.1.0-m1", "0.1.0-m1") === 0);
  assert.ok(compareVersions("0.1.0-m1", "0.1.0") < 0);
  assert.ok(compareVersions("0.1.0-rc.2", "0.1.0-rc.10") < 0);
});

test("migration discovery orders releases and V scripts", t => {
  const dir = temp(t);
  for (const version of ["0.1.0-m10", "0.1.0-m2", "0.1.0-m1"]) {
    mkdirSync(join(dir, version), { recursive: true });
  }
  writeFileSync(join(dir, "0.1.0-m1", "V10__last.sql"), "SELECT 10;\n");
  writeFileSync(join(dir, "0.1.0-m1", "V2__first.sql"), "SELECT 2;\n");
  const releases = discoverReleases(dir);
  assert.deepEqual(releases.map(item => item.version), ["0.1.0-m1", "0.1.0-m2", "0.1.0-m10"]);
  assert.deepEqual(releases[0].scripts.map(item => item.file), ["V2__first.sql", "V10__last.sql"]);
  assert.equal(releases[0].scripts[0].sha256, sha256File(join(dir, "0.1.0-m1", "V2__first.sql")));
});

test("matching ledger records skip DDL and run verify only", () => {
  const item = release();
  const records = [{ VERSION: item.version, SCRIPT: "0.1.0-m1/V1__change.sql", CHECKSUM: checksum }];
  const calls = [];
  const inserts = [];
  const result = executeRelease({
    release: item,
    records,
    runSqlFile: (file, label) => calls.push(label),
    insertLedger: entry => inserts.push(entry)
  });
  assert.equal(result.action, "skip");
  assert.deepEqual(calls, ["0.1.0-m1 verify"]);
  assert.deepEqual(inserts, []);
});

test("unrecorded release runs precheck, V scripts, verify, then records", () => {
  const item = release();
  const calls = [];
  const inserts = [];
  const result = executeRelease({
    release: item,
    records: [],
    runSqlFile: (file, label) => calls.push(label),
    insertLedger: entry => inserts.push(entry)
  });
  assert.equal(result.action, "apply");
  assert.deepEqual(calls, ["0.1.0-m1 precheck", "0.1.0-m1/V1__change.sql", "0.1.0-m1 verify"]);
  assert.deepEqual(inserts, [{ version: item.version, script: "0.1.0-m1/V1__change.sql", checksum }]);
});

test("existing post-state skips forward DDL when probed", () => {
  const item = release();
  const calls = [];
  const inserts = [];
  const result = executeRelease({
    release: item,
    records: [],
    runSqlFile: (file, label) => calls.push(label),
    insertLedger: entry => inserts.push(entry),
    probeExisting: true
  });
  assert.equal(result.action, "skip-existing");
  assert.deepEqual(calls, ["0.1.0-m1 verify-existing"]);
  assert.deepEqual(inserts, []);
});

test("failed post-state probe runs the normal forward sequence", () => {
  const item = release();
  const calls = [];
  const result = executeRelease({
    release: item,
    records: [],
    runSqlFile: (file, label) => {
      calls.push(label);
      if (label.endsWith("verify-existing")) throw new Error("not applied");
    },
    insertLedger: () => {},
    probeExisting: true
  });
  assert.equal(result.action, "apply");
  assert.deepEqual(calls, [
    "0.1.0-m1 verify-existing",
    "0.1.0-m1 precheck",
    "0.1.0-m1/V1__change.sql",
    "0.1.0-m1 verify"
  ]);
});

test("checksum conflict stops before SQL or ledger writes", () => {
  const item = release();
  const records = [{ VERSION: item.version, SCRIPT: "0.1.0-m1/V1__change.sql", CHECKSUM: "b".repeat(64) }];
  const calls = [];
  const inserts = [];
  assert.throws(() => executeRelease({
    release: item,
    records,
    runSqlFile: (file, label) => calls.push(label),
    insertLedger: entry => inserts.push(entry)
  }), /checksum 冲突/);
  assert.deepEqual(calls, []);
  assert.deepEqual(inserts, []);
  assert.equal(records[0].CHECKSUM, "b".repeat(64));
});

test("partial ledger blocks automatic replay", () => {
  const item = release("0.1.0-m1", ["V1__first.sql", "V2__second.sql"]);
  const records = [{ VERSION: item.version, SCRIPT: "0.1.0-m1/V1__first.sql", CHECKSUM: checksum }];
  assert.throws(() => planRelease(item, records), /台账不完整/);
});

test("ledger entry for an unknown script blocks execution", () => {
  const item = release();
  const records = [{ VERSION: item.version, SCRIPT: "0.1.0-m1/V9__unknown.sql", CHECKSUM: checksum }];
  assert.throws(() => planRelease(item, records), /未知脚本/);
});

test("CLI requires exact schema confirmation and an explicit target", () => {
  const options = parseArgs([
    "apply", "--db", "l3_rehearsal_demo", "--confirm-db", "l3_rehearsal_demo",
    "--user", "root", "--to", "0.1.0-m1", "--dry-run"
  ]);
  assert.equal(options.db, "l3_rehearsal_demo");
  assert.equal(options.to, "0.1.0-m1");
  assert.equal(options.dryRun, true);
  assert.throws(() => parseArgs([
    "apply", "--db", "one", "--confirm-db", "two", "--user", "root", "--to", "0.1.0-m1"
  ]), /必须完全一致/);
  assert.throws(() => parseArgs([
    "apply", "--db", "one", "--confirm-db", "one", "--user", "root"
  ]), /必须提供 --to/);
});

test("CLI rejects command-line passwords", () => {
  assert.throws(() => parseArgs([
    "status", "--db", "demo", "--confirm-db", "demo", "--user", "root", "--password", "secret"
  ]), /MYSQL_PWD/);
});
