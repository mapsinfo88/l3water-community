import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { spawnSync } from "node:child_process";
import {
  copyFileSync,
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  rmSync,
  writeFileSync
} from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

import { REQUIRED_PUBLIC_ASSETS } from "./check-version-consistency.mjs";
import { loadPublicAllowlist, selectPublicFiles } from "./check-public-allowlist.mjs";

const sourceRoot = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const requiredPublicAssets = [
  "ARCHITECTURE.md",
  "EXTENDING.md",
  "CONTRACT-COMPATIBILITY.md",
  "MAPPING-COOKBOOK.md",
  ...REQUIRED_PUBLIC_ASSETS,
  "examples/extensions/README.md",
  "examples/extensions/pom.xml",
  "examples/extensions/src/main/java/com/l3water/examples/extensions/ExampleFieldSchemaProvider.java",
  "examples/extensions/src/main/java/com/l3water/examples/extensions/FakeWorkOrderConnector.java",
  "examples/extensions/src/test/java/com/l3water/examples/extensions/ExampleFieldSchemaProviderTest.java",
  "examples/extensions/src/test/java/com/l3water/examples/extensions/FakeWorkOrderConnectorTest.java",
  "examples/extensions/src/test/java/com/l3water/examples/extensions/YamlFieldSchemaProviderTest.java",
  "examples/extensions/src/test/resources/customer/form-schema/index.txt",
  "examples/extensions/src/test/resources/customer/form-schema/example_form.yaml",
  "dispatch-service/src/test/java/com/l3water/dispatch/workquery/ReferenceMappingClosureTest.java",
  "examples/reference-mapping/README.md",
  "examples/reference-mapping/schema.sql",
  "examples/reference-mapping/seed.sql",
  "examples/reference-mapping/mapping-v1.yaml",
  "examples/reference-mapping/mapping-v2.yaml",
  "examples/reference-mapping/expected-v1.json",
  "examples/reference-mapping/expected-v2.json",
  "examples/reference-mapping/invalid/unknown-field.yaml",
  "examples/reference-mapping/invalid/type-error.yaml",
  "examples/reference-mapping/invalid/corrupt.yaml",
  "scripts/reference-mapping.mjs",
  "scripts/test-reference-mapping.mjs"
];

const requiredFrontendAssets = [
  "LICENSE",
  "LICENSE-pure-admin.txt",
  "THIRD-PARTY-NOTICES.md",
  "licenses/bpmn-js-18.31.1-LICENSE.txt",
  "licenses/speakingurl-14.0.1-LICENSE.txt",
  "src/modules/lowcode/form-preview/formSchema.ts",
  "src/modules/lowcode/form-preview/__tests__/formSchema.test.ts"
];

const privateEvidenceFiles = [
  "AGENTS.md",
  "CHANGELOG.md",
  "contracts/CHANGELOG.md",
  "docs/UPGRADE-REHEARSAL.md",
  "docs/UPGRADE-SIGNOFF-AND-PRODUCTION-APPROVAL.md",
  "docs/api-inventory/alarm-real-samples.json",
  "docs/api-inventory/monitor-real-samples.json",
  "docs/开源边界与商业分层.md",
  "docs/开源闭源资产清单-2026-11-25.md",
  "docs/开源交付总案-源码备份文档-2026-11-25.md",
  "scripts/check-no-real-schema.mjs",
  "scripts/check-release-history.mjs",
  "scripts/env.bat",
  "scripts/env.sh",
  "scripts/release-history-attachment-evidence.json",
  "scripts/release-history-baseline.json",
  "scripts/run-l3-services.bat",
  "scripts/run-l3-svc.sh",
  "scripts/start-basic.bat",
  "scripts/start-web.bat",
  "scripts/stop-all.bat",
  "scripts/test-release-history.mjs"
];

function write(file, content) {
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, content);
}

function git(cwd, args) {
  const result = spawnSync("git", args, { cwd, encoding: "utf8" });
  assert.equal(result.status, 0, `${args.join(" ")}\n${result.stderr}`);
  return result.stdout;
}

function initRepo(root, files) {
  mkdirSync(root, { recursive: true });
  for (const [name, content] of Object.entries(files)) {
    write(join(root, name), content);
  }
  git(root, ["init", "-b", "main"]);
  git(root, ["config", "user.name", "release-test"]);
  git(root, ["config", "user.email", "release-test@example.invalid"]);
  git(root, ["add", "."]);
  git(root, ["commit", "-m", "fixture"]);
}

function fixture(t, options = {}) {
  const base = mkdtempSync(join(tmpdir(), "l3-release-test-"));
  t.after(() => rmSync(base, { recursive: true, force: true }));
  const root = join(base, "l3water");
  const web = join(base, "l3-web");
  const mobile = join(base, "l3-mobile");
  const scriptDir = join(root, "scripts");
  mkdirSync(scriptDir, { recursive: true });
  copyFileSync(
    join(sourceRoot, "scripts", "release-manifest.json"),
    join(scriptDir, "release-manifest.json")
  );

  const backendFiles = {
    "DEPLOY.md": "# deploy\n\nl3-demo-0.1.0-m0.sql\n",
    "pom.xml": options.approved
      ? "<project><modules><module>l3-core</module></modules><version>0.1.0-m0</version></project>\n"
      : "<project><version>0.1.0-m0</version></project>\n",
    "README.md": "backend\n",
    "CONTRIBUTING.md": "fixture\n",
    "SECURITY.md": "fixture\n",
    "THIRD-PARTY-NOTICES.md": "fixture\n",
    ".gitignore": "dist/\n",
    "CODE_OF_CONDUCT.md": "fixture\n",
    "contracts/README.md": "fixture\n",
    "contracts/VERSION": "0.11.0-valveplan\n",
    "contracts/demo.openapi.yaml": "openapi: 3.0.0\n",
    "db-backup/README.md": "fixture\n",
    "deploy/README.md": "fixture\n",
    "scripts/gen-demo-backup.mjs": "const backup = 'db-backup/l3-demo-0.1.0-m0.sql';\n",
    "scripts/ci-offline.ps1": "fixture\n",
    "scripts/ci-offline.bat": "fixture\n",
    ...Object.fromEntries(privateEvidenceFiles.map(file => [file, "private fixture\n"])),
    ...Object.fromEntries(requiredPublicAssets.map(file => [file, "fixture\n"])),
    "docs/INTEGRATOR-ACCEPTANCE.md": "platform 0.1.0-m0\n",
    "docs/STABLE-API-SPI.md": "platform 0.1.0-m0\n",
    "docs/ports.md": "fixture\n",
    "RELEASE-POLICY.md": "platform 0.1.0-m0\ncontract 0.11.0-valveplan\n",
    "SUPPORT.md": "platform 0.1.0-m0\n",
    "UPGRADE.md": "platform 0.1.0-m0\n",
    "COMMERCIAL-COMPATIBILITY.md": "platform 0.1.0-m0\ncontract 0.11.0-valveplan\n"
  };
  backendFiles["contracts/VERSION"] = "0.11.0-valveplan\n";
  if (options.approved) {
    backendFiles["l3-core/pom.xml"] = "<project><parent><version>0.1.0-m0</version></parent><artifactId>l3-core</artifactId><version>0.1.0-m0</version></project>\n";
    backendFiles["examples/extensions/pom.xml"] = "<project><parent><version>0.1.0-m0</version></parent><artifactId>l3-extension-example</artifactId><version>0.1.0-m0</version></project>\n";
  }
  for (const release of ["0.1.0-m0", "0.1.0-m1"]) {
    for (const file of ["precheck.sql", "verify.sql"]) {
      backendFiles[`db/migration/${release}/${file}`] =
        "CREATE PROCEDURE `fixture_assert`() BEGIN SIGNAL SQLSTATE '45000'; END; CALL `fixture_assert`();\n";
    }
  }
  backendFiles["db/migration/0.1.0-m0/V1__l3-form-binding.sql"] = "CREATE TABLE `fixture` (`ID` VARCHAR(64));\n";
  backendFiles["db/migration/0.1.0-m1/V1__l3-schema-version.sql"] = "CREATE TABLE `fixture_version` (`VERSION` VARCHAR(64));\n";
  if (options.missingPublicAsset) {
    delete backendFiles[options.missingPublicAsset];
  }
  if (options.missingPublicAsset !== "scripts/check-version-consistency.mjs") {
    backendFiles["scripts/check-version-consistency.mjs"] = readFileSync(
      join(sourceRoot, "scripts", "check-version-consistency.mjs"),
      "utf8"
    );
  }
  if (options.missingPublicAsset !== "scripts/check-public-allowlist.mjs") {
    backendFiles["scripts/check-public-allowlist.mjs"] = readFileSync(
      join(sourceRoot, "scripts", "check-public-allowlist.mjs"),
      "utf8"
    );
  }
  if (options.missingPublicAsset !== "scripts/public-allowlist.json") {
    backendFiles["scripts/public-allowlist.json"] = readFileSync(
      join(sourceRoot, "scripts", "public-allowlist.json"),
      "utf8"
    );
  }
  if (options.missingPublicAsset !== "scripts/check-public-frontend-closure.mjs") {
    backendFiles["scripts/check-public-frontend-closure.mjs"] = readFileSync(
      join(sourceRoot, "scripts", "check-public-frontend-closure.mjs"),
      "utf8"
    );
  }
  if (options.missingPublicAsset !== "scripts/check-public-docs.mjs") {
    backendFiles["scripts/check-public-docs.mjs"] = readFileSync(
      join(sourceRoot, "scripts", "check-public-docs.mjs"),
      "utf8"
    );
  }
  if (options.missingPublicAsset !== "scripts/check-public-content.mjs") {
    backendFiles["scripts/check-public-content.mjs"] = readFileSync(
      join(sourceRoot, "scripts", "check-public-content.mjs"),
      "utf8"
    );
  }
  if (options.missingPublicAsset !== "scripts/pack-release.mjs") {
    backendFiles["scripts/pack-release.mjs"] = readFileSync(
      join(sourceRoot, "scripts", "pack-release.mjs"),
      "utf8"
    );
  }
  if (!options.leakyCommercial) {
    backendFiles[".gitattributes"] =
      "l3-commercial/ export-ignore\nmapping-console-service/ export-ignore\n";
  }
  if (options.backup !== false) {
    backendFiles["db-backup/l3-demo-0.1.0-m0.sql"] = "-- demo backup\n";
  }
  if (options.leakyCommercial) {
    backendFiles["l3-commercial/Secret.java"] = "class Secret {}\n";
  }
  initRepo(root, backendFiles);
  const webFiles = {
    "package.json": JSON.stringify({ name: "l3-web", version: "0.1.0-m0" }),
    "README.md": "frontend\n",
    "CONTRIBUTING.md": "fixture\n",
    "AGENTS.md": "fixture\n",
    "CHANGELOG.md": "private fixture\n",
    "contracts/CHANGELOG.md": "private fixture\n",
    "SECURITY.md": "fixture\n",
    "THIRD-PARTY-NOTICES.md": "fixture\n",
    "scripts/contract.mjs": options.brokenContract
      ? "console.error('fixture contract failure'); process.exit(1);\n"
      : "process.exit(0);\n",
    "contracts/VERSION": "0.11.0-valveplan\n",
    "contracts/demo.openapi.yaml": "openapi: 3.0.0\n",
    ...Object.fromEntries(requiredFrontendAssets.map(file => [file, "fixture\n"]))
  };
  if (options.missingFrontendAsset) {
    delete webFiles[options.missingFrontendAsset];
  }
  if (options.brokenFrontendClosure) {
    webFiles["src/router.ts"] = 'import Page from "@/modules/lowcode/mapping/index.vue";\n';
    webFiles["src/modules/lowcode/mapping/index.vue"] = "<template><div /></template>\n";
  }
  initRepo(web, webFiles);
  initRepo(mobile, { "README.md": "mobile\n" });
  if (options.approved) {
    const manifestPath = join(scriptDir, "release-manifest.json");
    const manifest = JSON.parse(readFileSync(manifestPath, "utf8"));
    for (const repo of manifest.repositories) repo.validationStatus = "approved";
    for (const asset of manifest.assets) asset.validationStatus = "approved";
    writeFileSync(manifestPath, `${JSON.stringify(manifest, null, 2)}\n`);
    git(root, ["add", "scripts/release-manifest.json"]);
    git(root, ["commit", "-m", "validate formal fixture"]);
    const approval = {
      approved: true,
      releaseId: manifest.release.id,
      approvers: ["release-owner", "qa-owner"],
      evidence: [{ reference: "fixture://verification", sha256: "a".repeat(64) }],
      repositories: [
        { name: "l3water", commit: git(root, ["rev-parse", "HEAD"]).trim() },
        { name: "l3-web", commit: git(web, ["rev-parse", "HEAD"]).trim() }
      ],
      manifestSha256: digestManifest(manifest)
    };
    writeFileSync(join(base, "release-approval.json"), `${JSON.stringify(approval, null, 2)}\n`);
    git(root, ["tag", manifest.release.tag]);
    git(web, ["tag", manifest.release.tag]);
  }
  return { root, web, mobile };
}

function runPack(root, extraArgs = []) {
  return spawnSync(process.execPath, ["scripts/pack-release.mjs", ...extraArgs], {
    cwd: root,
    encoding: "utf8"
  });
}

function outputJson(root) {
  return JSON.parse(readFileSync(join(root, "dist", "RELEASE-MANIFEST.json"), "utf8"));
}

function digestManifest(manifest) {
  return createHash("sha256").update(JSON.stringify(manifest)).digest("hex");
}

function refreshApproval(root) {
  const manifest = JSON.parse(readFileSync(join(root, "scripts", "release-manifest.json"), "utf8"));
  const approvalPath = join(dirname(root), "release-approval.json");
  const approval = JSON.parse(readFileSync(approvalPath, "utf8"));
  approval.manifestSha256 = digestManifest(manifest);
  writeFileSync(approvalPath, `${JSON.stringify(approval, null, 2)}\n`);
}

function zipEntries(file) {
  const data = readFileSync(file);
  const end = data.lastIndexOf(Buffer.from([0x50, 0x4b, 0x05, 0x06]));
  assert.notEqual(end, -1, "zip 缺少中央目录结束记录");
  const count = data.readUInt16LE(end + 10);
  let offset = data.readUInt32LE(end + 16);
  const entries = [];
  for (let index = 0; index < count; index += 1) {
    assert.equal(data.readUInt32LE(offset), 0x02014b50, "zip 中央目录条目无效");
    const nameLength = data.readUInt16LE(offset + 28);
    const extraLength = data.readUInt16LE(offset + 30);
    const commentLength = data.readUInt16LE(offset + 32);
    entries.push(data.toString("utf8", offset + 46, offset + 46 + nameLength));
    offset += 46 + nameLength + extraLength + commentLength;
  }
  return entries.filter(name => !name.endsWith("/"));
}

test("default package excludes mobile and ignores a dirty mobile repo", t => {
  const { root, mobile } = fixture(t);
  write(join(mobile, "README.md"), "mobile dirty\n");
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 0, result.stderr);
  assert.ok(existsSync(join(root, "dist", "l3water-src-0.1.0-m0.zip")));
  assert.ok(existsSync(join(root, "dist", "l3-web-src-0.1.0-m0.zip")));
  assert.ok(!existsSync(join(root, "dist", "l3-mobile-src-0.1.0-m0.zip")));
  assert.deepEqual(outputJson(root).repositories.map(repo => repo.name), [
    "l3water",
    "l3-web"
  ]);
  assert.match(
    readFileSync(join(root, "dist", "RELEASE-MANIFEST.txt"), "utf8"),
    /移动端未纳入/
  );
});

test("explicit mobile inclusion is manifest-driven and recorded", t => {
  const { root } = fixture(t);
  const result = runPack(root, ["--include-mobile", "--candidate"]);
  assert.equal(result.status, 0, result.stderr);
  assert.ok(existsSync(join(root, "dist", "l3-mobile-src-0.1.0-m0.zip")));
  assert.deepEqual(outputJson(root).repositories.map(repo => repo.name), [
    "l3water",
    "l3-web",
    "l3-mobile"
  ]);
});

test("version mismatch fails before packaging", t => {
  const { root } = fixture(t);
  const result = runPack(root, ["--version", "9.9.9"]);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /与 manifest 的 0\.1\.0-m0 不一致/);
  assert.ok(!existsSync(join(root, "dist", "RELEASE-MANIFEST.json")));
});

test("allowlist excludes commercial modules even without export-ignore", t => {
  const { root } = fixture(t, { leakyCommercial: true });
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 0, result.stderr);
  const entries = zipEntries(join(root, "dist", "l3water-src-0.1.0-m0.zip"));
  assert.ok(!entries.includes("l3-commercial/Secret.java"));
  assert.ok(entries.includes("README.md"));
});

test("private governance evidence and internal environment files never enter public archives", t => {
  const { root } = fixture(t);
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 0, result.stderr);
  const backendEntries = zipEntries(join(root, "dist", "l3water-src-0.1.0-m0.zip"));
  const webEntries = zipEntries(join(root, "dist", "l3-web-src-0.1.0-m0.zip"));
  for (const file of privateEvidenceFiles) {
    assert.ok(!backendEntries.includes(file), `private backend file leaked: ${file}`);
  }
  assert.ok(!webEntries.includes("AGENTS.md"), "private frontend instructions leaked");
  assert.ok(!webEntries.includes("CHANGELOG.md"), "private frontend changelog leaked");
  assert.ok(!webEntries.includes("contracts/CHANGELOG.md"), "private contract changelog leaked");
  assert.ok(backendEntries.includes("scripts/check-public-allowlist.mjs"));
  assert.ok(backendEntries.includes("scripts/ci-offline.ps1"));
});

test("public allowlist tooling cannot be omitted", t => {
  const { root } = fixture(t, { missingPublicAsset: "scripts/test-public-allowlist.mjs" });
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /归档缺少必需公开资产/);
  assert.ok(result.stderr.includes("scripts/test-public-allowlist.mjs"));
});

test("required public architecture and mapping assets cannot be omitted", t => {
  const { root } = fixture(t, { missingPublicAsset: "examples/reference-mapping/schema.sql" });
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /归档缺少必需公开资产/);
  assert.match(result.stderr, /examples\/reference-mapping\/schema\.sql/);
});

test("required upgrade and support assets cannot be omitted", t => {
  const { root } = fixture(t, { missingPublicAsset: "UPGRADE.md" });
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /归档缺少必需公开资产/);
  assert.match(result.stderr, /UPGRADE\.md/);
});

test("required release tooling cannot be omitted", t => {
  const { root } = fixture(t, { missingPublicAsset: "scripts/test-pack-release.mjs" });
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /归档缺少必需公开资产/);
  assert.ok(result.stderr.includes("scripts/test-pack-release.mjs"));
});

test("required frontend extension assets cannot be omitted", t => {
  const missing = "src/modules/lowcode/form-preview/__tests__/formSchema.test.ts";
  const { root } = fixture(t, { missingFrontendAsset: missing });
  const result = runPack(root, ["--candidate"]);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /归档缺少必需公开资产/);
  assert.ok(result.stderr.includes(missing), result.stderr);
});

test("placeholder assets are restricted to candidate packaging", t => {
  const { root } = fixture(t, { backup: false });
  const candidate = runPack(root, ["--candidate", "--placeholder"]);
  assert.equal(candidate.status, 0, candidate.stderr);
  const manifest = outputJson(root);
  assert.equal(manifest.packageKind, "candidate");
  assert.equal(manifest.assets[0].status, "placeholder-not-for-release");
  assert.match(
    readFileSync(join(root, "dist", "db-backup", "l3-demo-0.1.0-m0.sql"), "utf8"),
    /PLACEHOLDER/
  );
});

test("formal packaging rejects missing release approval", t => {
  const { root } = fixture(t);
  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包缺少发布批准/);
  assert.ok(!existsSync(join(root, "dist", "RELEASE-MANIFEST.json")));
});

test("formal packaging rejects blank approval evidence", t => {
  const { root } = fixture(t, { approved: true });
  const approvalPath = join(dirname(root), "release-approval.json");
  const approval = JSON.parse(readFileSync(approvalPath, "utf8"));
  approval.evidence = [{ reference: "  ", sha256: "a".repeat(64) }];
  writeFileSync(approvalPath, `${JSON.stringify(approval, null, 2)}\n`);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包缺少发布批准/);
});

test("formal packaging rejects unapproved included repositories and assets", t => {
  const { root } = fixture(t, { approved: true });
  const manifestPath = join(root, "scripts", "release-manifest.json");
  const manifest = JSON.parse(readFileSync(manifestPath, "utf8"));
  manifest.repositories.find(repo => repo.name === "l3-web").validationStatus = "pending";
  writeFileSync(manifestPath, `${JSON.stringify(manifest, null, 2)}\n`);
  git(root, ["add", "scripts/release-manifest.json"]);
  git(root, ["commit", "-m", "leave frontend pending"]);
  refreshApproval(root);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包仍含未批准验证状态/);
  assert.match(result.stderr, /l3-web: pending/);
});

test("formal packaging enforces the complete version gate", t => {
  const { root } = fixture(t, { approved: true });
  const pomPath = join(root, "pom.xml");
  writeFileSync(pomPath, "<project><modules><module>l3-core</module></modules><version>9.9.9</version></project>\n");
  git(root, ["add", "pom.xml"]);
  git(root, ["commit", "-m", "break version fixture"]);
  refreshApproval(root);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包未通过完整版本门禁/);
  assert.match(result.stderr, /根 POM 版本必须为 0\.1\.0-m0/);
});

test("formal packaging rejects contract lint or generated type drift", t => {
  const { root } = fixture(t, { approved: true, brokenContract: true });
  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包未通过契约 lint\/生成一致性/);
  assert.match(result.stderr, /fixture contract failure/);
});

test("formal packaging rejects dependencies on excluded frontend files", t => {
  const { root } = fixture(t, { approved: true, brokenFrontendClosure: true });
  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包未通过 check-public-frontend-closure\.mjs/);
  assert.match(result.stderr, /modules\/lowcode\/mapping\/index\.vue/);
});

test("approved and fully validated formal packaging succeeds", t => {
  const { root } = fixture(t, { approved: true });
  const result = runPack(root);
  assert.equal(result.status, 0, result.stderr);
  const manifest = outputJson(root);
  assert.equal(manifest.packageKind, "formal");
  assert.deepEqual(manifest.releaseApproval, {
    approved: true,
    releaseId: "0.1.0-m0",
    approvers: ["release-owner", "qa-owner"],
    evidence: [{ reference: "fixture://verification", sha256: "a".repeat(64) }],
    repositories: [
      { name: "l3water", commit: git(root, ["rev-parse", "HEAD"]).trim() },
      { name: "l3-web", commit: git(join(dirname(root), "l3-web"), ["rev-parse", "HEAD"]).trim() }
    ],
    manifestSha256: digestManifest(JSON.parse(readFileSync(join(root, "scripts", "release-manifest.json"), "utf8")))
  });
  assert.ok(existsSync(join(root, "dist", "l3water-src-0.1.0-m0.zip")));
  assert.ok(existsSync(join(root, "dist", "l3-web-src-0.1.0-m0.zip")));
  const webRoot = join(dirname(root), "l3-web");
  const selected = selectPublicFiles(
    webRoot,
    loadPublicAllowlist(root).repositories["l3-web"]
  ).selected.sort();
  assert.deepEqual(zipEntries(join(root, "dist", "l3-web-src-0.1.0-m0.zip")), selected);
});

test("formal packaging rejects missing approvers", t => {
  const { root } = fixture(t, { approved: true });
  const approvalPath = join(dirname(root), "release-approval.json");
  const approval = JSON.parse(readFileSync(approvalPath, "utf8"));
  delete approval.approvers;
  writeFileSync(approvalPath, `${JSON.stringify(approval, null, 2)}\n`);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包缺少发布批准或批准无效/);
});

test("formal packaging rejects malformed approvers when provided", t => {
  const { root } = fixture(t, { approved: true });
  const approvalPath = join(dirname(root), "release-approval.json");
  const approval = JSON.parse(readFileSync(approvalPath, "utf8"));
  approval.approvers = [];
  writeFileSync(approvalPath, `${JSON.stringify(approval, null, 2)}\n`);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /正式包缺少发布批准或批准无效/);
});

test("formal packaging rejects a stale manifest approval digest", t => {
  const { root } = fixture(t, { approved: true });
  const manifestPath = join(root, "scripts", "release-manifest.json");
  const manifest = JSON.parse(readFileSync(manifestPath, "utf8"));
  manifest.assets[0].purpose = "changed after approval";
  writeFileSync(manifestPath, `${JSON.stringify(manifest, null, 2)}\n`);
  git(root, ["add", "scripts/release-manifest.json"]);
  git(root, ["commit", "-m", "change approved scope"]);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /批准无效/);
});

test("formal packaging requires the tag to resolve to the archived commit", t => {
  const { root } = fixture(t, { approved: true });
  git(root, ["commit", "--allow-empty", "-m", "move head without tag"]);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /tag v0\.1\.0-m0 指向/);
});

test("formal packaging rejects approval bound to a different repository commit", t => {
  const { root } = fixture(t, { approved: true });
  git(root, ["commit", "--allow-empty", "-m", "move head and tag"]);
  git(root, ["tag", "-f", "v0.1.0-m0"]);

  const result = runPack(root);
  assert.equal(result.status, 1);
  assert.match(result.stderr, /发布批准未绑定实际仓库 commit/);
});
