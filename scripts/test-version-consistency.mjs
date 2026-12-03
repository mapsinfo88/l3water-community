import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import test from "node:test";

import { checkVersionConsistency, REQUIRED_PUBLIC_ASSETS } from "./check-version-consistency.mjs";

const VERSION = "0.1.0-m0";
const CONTRACT_VERSION = "0.11.0-valveplan";

function write(root, file, content) {
  const path = join(root, file);
  mkdirSync(dirname(path), { recursive: true });
  writeFileSync(path, content);
}

function fixture(t) {
  const base = mkdtempSync(join(tmpdir(), "l3-version-test-"));
  t.after(() => rmSync(base, { recursive: true, force: true }));
  const root = join(base, "l3water");
  const web = join(base, "l3-web");

  write(root, "pom.xml", `<project><modules><module>l3-core</module></modules><version>${VERSION}</version></project>\n`);
  write(root, "l3-core/pom.xml", `<project><parent><version>${VERSION}</version></parent><artifactId>l3-core</artifactId><version>${VERSION}</version></project>\n`);
  write(root, "examples/extensions/pom.xml", `<project><parent><version>${VERSION}</version></parent><artifactId>l3-extension-example</artifactId><version>${VERSION}</version></project>\n`);
  write(root, "DEPLOY.md", `# deploy\n\nl3-demo-${VERSION}.sql\n`);
  write(root, "contracts/VERSION", `${CONTRACT_VERSION}\n`);
  write(root, "contracts/demo.openapi.yaml", "openapi: 3.0.0\n");
  write(web, "contracts/demo.openapi.yaml", "openapi: 3.0.0\n");
  write(root, "db-backup/l3-demo-0.1.0-m0.sql", "-- demo\n");
  write(root, "scripts/gen-demo-backup.mjs", `const OUT = "db-backup/l3-demo-${VERSION}.sql";\n`);
  write(root, "scripts/release-manifest.json", JSON.stringify({
    release: {
      id: VERSION,
      tag: `v${VERSION}`,
      pomVersion: VERSION,
      frontendVersion: VERSION,
      contractVersionPath: "../l3-web/contracts/VERSION",
      expectedContractVersion: CONTRACT_VERSION,
      schemaVersion: `demo-${VERSION}`
    },
    repositories: [
      { name: "l3water", path: ".", requiredArchiveFiles: REQUIRED_PUBLIC_ASSETS },
      { name: "l3-web", path: "../l3-web" }
    ],
    assets: []
  }, null, 2));
  write(web, "package.json", JSON.stringify({ name: "l3-web", version: VERSION }));
  write(web, "contracts/VERSION", `${CONTRACT_VERSION}\n`);

  for (const file of REQUIRED_PUBLIC_ASSETS) write(root, file, "fixture\n");
  write(root, "contracts/VERSION", `${CONTRACT_VERSION}\n`);
  for (const file of ["RELEASE-POLICY.md", "SUPPORT.md", "UPGRADE.md", "docs/INTEGRATOR-ACCEPTANCE.md", "docs/STABLE-API-SPI.md"]) {
    write(root, file, `version ${VERSION}\n${file === "RELEASE-POLICY.md" ? `contract ${CONTRACT_VERSION}\n` : ""}`);
  }
  write(root, "COMMERCIAL-COMPATIBILITY.md", `version ${VERSION}\ncontract ${CONTRACT_VERSION}\n`);
  for (const file of ["README.md", "precheck.sql", "V1__change.sql", "verify.sql", "ROLLBACK.md"]) {
    write(root, `db/migration/_TEMPLATE/${file}`, "template\n");
  }
  for (const file of ["README.md", "precheck.sql", "V1__change.sql", "verify.sql", "ROLLBACK.md"]) {
    write(root, `db/migration/0.1.0-m1/${file}`, "migration\n");
  }
  for (const release of ["0.1.0-m0", "0.1.0-m1"]) {
    for (const file of ["precheck.sql", "verify.sql"]) {
      write(root, `db/migration/${release}/${file}`,
        "CREATE PROCEDURE `assert_fixture`() BEGIN SIGNAL SQLSTATE '45000'; END; CALL `assert_fixture`();\n");
    }
    write(root, `db/migration/${release}/V1__change.sql`, "CREATE TABLE `fixture` (`ID` VARCHAR(64));\n");
  }

  return { root, web };
}

function errors(root) {
  return checkVersionConsistency(root).errors;
}

test("consistent platform, contract, backup and migration fixture passes", t => {
  const { root } = fixture(t);
  assert.deepEqual(errors(root), []);
});

test("root POM mismatch is rejected", t => {
  const { root } = fixture(t);
  write(root, "pom.xml", `<project><modules><module>l3-core</module></modules><version>9.9.9</version></project>\n`);
  assert.ok(errors(root).some(message => message.includes("根 POM 版本")));
});

test("module POM mismatch is rejected", t => {
  const { root } = fixture(t);
  write(root, "l3-core/pom.xml", "<project><version>9.9.9</version></project>\n");
  assert.ok(errors(root).some(message => message.includes("l3-core/pom.xml 版本")));
});

test("direct module version overrides a matching parent version", t => {
  const { root } = fixture(t);
  write(root, "l3-core/pom.xml", `<project><parent><version>${VERSION}</version></parent><artifactId>l3-core</artifactId><version>9.9.9</version></project>\n`);
  assert.ok(errors(root).some(message => message.includes("l3-core/pom.xml 版本必须为 0.1.0-m0，实际：9.9.9")));
});

test("module POM may inherit a matching parent version", t => {
  const { root } = fixture(t);
  write(root, "l3-core/pom.xml", `<project><parent><version>${VERSION}</version></parent><artifactId>l3-core</artifactId></project>\n`);
  assert.deepEqual(errors(root), []);
});

test("inherited module version mismatch is rejected", t => {
  const { root } = fixture(t);
  write(root, "l3-core/pom.xml", "<project><parent><version>9.9.9</version></parent><artifactId>l3-core</artifactId></project>\n");
  assert.ok(errors(root).some(message => message.includes("l3-core/pom.xml 版本必须为 0.1.0-m0，实际：9.9.9")));
});

test("missing declared module POM is rejected", t => {
  const { root } = fixture(t);
  rmSync(join(root, "l3-core/pom.xml"));
  assert.ok(errors(root).some(message => message.includes("缺少模块 POM：l3-core/pom.xml")));
});

test("contract mirror drift is rejected", t => {
  const { root } = fixture(t);
  write(root, "contracts/demo.openapi.yaml", "openapi: 3.1.0\n");
  assert.ok(errors(root).some(message => message.includes("契约镜像与真源一致：contracts/demo.openapi.yaml")));
});

test("migration checks without failure assertions are rejected", t => {
  const { root } = fixture(t);
  write(root, "db/migration/0.1.0-m1/precheck.sql", "SELECT 1;\n");
  assert.ok(errors(root).some(message => message.includes("precheck.sql 必须通过存储过程断言")));
});

test("frontend package mismatch is rejected", t => {
  const { root, web } = fixture(t);
  write(web, "package.json", JSON.stringify({ name: "l3-web", version: "9.9.9" }));
  assert.ok(errors(root).some(message => message.includes("前端 package.json 版本")));
});

test("tag mismatch is rejected", t => {
  const { root } = fixture(t);
  const path = join(root, "scripts/release-manifest.json");
  const manifest = JSON.parse(readFileSync(path, "utf8"));
  manifest.release.tag = "v9.9.9";
  writeFileSync(path, `${JSON.stringify(manifest, null, 2)}\n`);
  assert.ok(errors(root).some(message => message.includes("manifest tag")));
});

test("empty contract version is rejected", t => {
  const { root, web } = fixture(t);
  write(web, "contracts/VERSION", "\n");
  assert.ok(errors(root).some(message => message.includes("契约版本文件存在且非空")));
});

test("missing versioned backup is rejected", t => {
  const { root } = fixture(t);
  rmSync(join(root, "db-backup/l3-demo-0.1.0-m0.sql"));
  assert.ok(errors(root).some(message => message.includes("版本化 demo 备份存在")));
});

test("mixed deployment backup versions are rejected", t => {
  const { root } = fixture(t);
  write(root, "DEPLOY.md", `l3-demo-${VERSION}.sql\nl3-demo-9.9.9.sql\n`);
  assert.ok(errors(root).some(message => message.includes("DEPLOY.md 备份版本唯一")));
});

test("contract file drift from manifest expectation is rejected", t => {
  const { root, web } = fixture(t);
  write(web, "contracts/VERSION", "0.12.0-drift\n");
  assert.ok(errors(root).some(message => message.includes("契约戳必须与 manifest 预期值一致")));
});

test("contract documentation drift from manifest expectation is rejected", t => {
  const { root } = fixture(t);
  write(root, "COMMERCIAL-COMPATIBILITY.md", `version ${VERSION}\ncontract 0.12.0-drift\n`);
  assert.ok(errors(root).some(message => message.includes("COMMERCIAL-COMPATIBILITY.md 必须记录 manifest 预期契约戳")));
});

test("migration without rollback decision is rejected", t => {
  const { root } = fixture(t);
  rmSync(join(root, "db/migration/0.1.0-m1/ROLLBACK.md"));
  assert.ok(errors(root).some(message => message.includes("已声明回退方案")));
});

test("migration directory must be a release id", t => {
  const { root } = fixture(t);
  const path = join(root, "db/migration/0.1.0-m1");
  const target = join(root, "db/migration/draft");
  mkdirSync(target, { recursive: true });
  for (const file of ["README.md", "precheck.sql", "V1__change.sql", "verify.sql", "ROLLBACK.md"]) {
    writeFileSync(join(target, file), "migration\n");
  }
  rmSync(path, { recursive: true });
  assert.ok(errors(root).some(message => message.includes("迁移目录是目标 Release ID")));
});

test("manifest cannot omit upgrade assets", t => {
  const { root } = fixture(t);
  const path = join(root, "scripts/release-manifest.json");
  const manifest = JSON.parse(readFileSync(path, "utf8"));
  manifest.repositories[0].requiredArchiveFiles = manifest.repositories[0].requiredArchiveFiles
    .filter(file => file !== "UPGRADE.md");
  writeFileSync(path, `${JSON.stringify(manifest, null, 2)}\n`);
  assert.ok(errors(root).some(message => message.includes("manifest 已声明必需公开资产：UPGRADE.md")));
});
