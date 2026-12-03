 import { existsSync, readFileSync, readdirSync } from "node:fs";
import { dirname, isAbsolute, join, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const DEFAULT_ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const VERSION_PATTERN = /^\d+\.\d+\.\d+(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?$/;
export const REQUIRED_PUBLIC_ASSETS = [
  "LICENSE",
  "CODE_OF_CONDUCT.md",
  "CONTRIBUTING.md",
  "SECURITY.md",
  "THIRD-PARTY-NOTICES.md",
  "RELEASE-POLICY.md",
  "UPGRADE.md",
  "SUPPORT.md",
  "COMMERCIAL-COMPATIBILITY.md",
  "contracts/VERSION",
  "docs/INTEGRATOR-LICENSING-FAQ.md",
  "docs/adr/README.md",
  "docs/rfcs/README.md",
  "docs/STABLE-API-SPI.md",
  "sbom/README.md",
  "sbom/backend-dependency-tree.txt",
  "sbom/backend-sbom.cdx.json",
  "sbom/backend-sbom.csv",
  "sbom/frontend-sbom.cdx.json",
  "sbom/frontend-sbom.csv",
  "sbom/sbom-summary.json",
  "licenses/mysql-connector-java-8.0.20-LICENSE.txt",
  "licenses/slf4j-api-2.0.16-LICENSE.txt",
  "licenses/bouncycastle-1.78-LICENSE.txt",
  "licenses/bpmn-js-18.31.1-LICENSE.txt",
  "licenses/speakingurl-14.0.1-LICENSE.txt",
  ".github/ISSUE_TEMPLATE/bug_report.yml",
  ".github/ISSUE_TEMPLATE/feature_request.yml",
  ".github/ISSUE_TEMPLATE/config.yml",
  ".github/PULL_REQUEST_TEMPLATE.md",
  ".github/CODEOWNERS",
  ".github/workflows/community-ci.yml",
  "scripts/generate-sbom.mjs",
  "scripts/test-generate-sbom.mjs",
  "db/migration/_TEMPLATE/README.md",
  "db/migration/_TEMPLATE/precheck.sql",
  "db/migration/_TEMPLATE/V1__change.sql",
  "db/migration/_TEMPLATE/verify.sql",
  "db/migration/_TEMPLATE/ROLLBACK.md",
  "db/migration/0.1.0-m0/README.md",
  "db/migration/0.1.0-m0/precheck.sql",
  "db/migration/0.1.0-m0/V1__l3-form-binding.sql",
  "db/migration/0.1.0-m0/verify.sql",
  "db/migration/0.1.0-m0/ROLLBACK.md",
  "db/migration/0.1.0-m1/README.md",
  "db/migration/0.1.0-m1/precheck.sql",
  "db/migration/0.1.0-m1/V1__l3-schema-version.sql",
  "db/migration/0.1.0-m1/verify.sql",
  "db/migration/0.1.0-m1/ROLLBACK.md",
  "scripts/apply-migrations.mjs",
  "scripts/test-migrations.mjs",
  "scripts/check-version-consistency.mjs",
  "scripts/test-version-consistency.mjs",
  "scripts/check-public-docs.mjs",
  "scripts/check-public-content.mjs",
  "scripts/test-public-content.mjs",
  "scripts/public-allowlist.json",
  "scripts/check-public-allowlist.mjs",
  "scripts/test-public-allowlist.mjs",
  "scripts/check-public-frontend-closure.mjs",
  "scripts/test-public-frontend-closure.mjs",
  "scripts/test-pack-release.mjs",
  "scripts/pack-release.mjs",
  "scripts/ci-offline.ps1",
  "scripts/ci-offline.bat"
];

function label(root, file) {
  const path = isAbsolute(file) ? file : join(root, file);
  return relative(root, path).replaceAll("\\", "/");
}

function directProjectVersion(xml) {
  const source = xml.replace(/<!--[\s\S]*?-->/g, "");
  const project = /<project\b[^>]*>([\s\S]*?)<\/project\s*>/.exec(source);
  if (!project) return null;
  const content = project[1];
  const tags = content.matchAll(/<\s*(\/?)\s*([A-Za-z_][\w:.-]*)\b[^>]*>/g);
  let depth = 0;
  for (const tag of tags) {
    if (tag[1]) {
      depth -= 1;
      continue;
    }
    const selfClosing = /\/\s*>$/.test(tag[0]);
    if (depth === 0 && tag[2] === "version") {
      if (selfClosing) return null;
      return content.slice(tag.index + tag[0].length).match(/^([^<]*)/)?.[1]?.trim() || null;
    }
    if (!selfClosing) depth += 1;
  }
  return null;
}

function effectivePomVersion(xml) {
  const direct = directProjectVersion(xml);
  if (direct) return direct;
  const source = xml.replace(/<!--[\s\S]*?-->/g, "");
  const parent = /<parent\b[^>]*>([\s\S]*?)<\/parent\s*>/.exec(source)?.[1];
  return parent ? directProjectVersion(`<project>${parent}</project>`) : null;
}

export function checkVersionConsistency(root = DEFAULT_ROOT, manifestPath = "scripts/release-manifest.json") {
  root = resolve(root);
  const resolvedManifest = isAbsolute(manifestPath) ? manifestPath : resolve(root, manifestPath);
  const errors = [];
  const checks = [];
  const check = (condition, message) => {
    if (condition) checks.push(message);
    else errors.push(message);
  };
  const read = file => {
    const path = isAbsolute(file) ? file : join(root, file);
    return existsSync(path) ? readFileSync(path, "utf8") : null;
  };

  let manifest;
  try {
    manifest = JSON.parse(read(resolvedManifest) ?? "");
  } catch (error) {
    errors.push(`发布 manifest 不是合法 JSON：${label(root, resolvedManifest)}（${error.message}）`);
    return { errors, checks, release: null };
  }

  const release = manifest.release;
  const version = release?.id;
  check(VERSION_PATTERN.test(version ?? ""), `发布 ID 是合法 SemVer/预发布版本：${version ?? "缺失"}`);
  if (!VERSION_PATTERN.test(version ?? "")) return { errors, checks, release };

  check(release.tag === `v${version}`, `manifest tag 必须为 v${version}，实际：${release.tag ?? "缺失"}`);
  check(release.pomVersion === version, `manifest.pomVersion 必须为 ${version}`);
  check(release.frontendVersion === version, `manifest.frontendVersion 必须为 ${version}`);
  check(release.schemaVersion === `demo-${version}`, `manifest.schemaVersion 必须为 demo-${version}`);

  const pomText = read("pom.xml");
  const pomVersion = effectivePomVersion(pomText ?? "");
  check(pomVersion === version, `根 POM 版本必须为 ${version}，实际：${pomVersion ?? "缺失"}`);

  const modules = [...(pomText ?? "").matchAll(/<module>([^<]+)<\/module>/g)].map(match => match[1].trim());
  check(modules.length > 0, "根 POM 必须声明 Maven 模块");
  for (const module of new Set([...modules, "examples/extensions"])) {
    const modulePom = read(join(module, "pom.xml"));
    if (modulePom === null) {
      errors.push(`缺少模块 POM：${module}/pom.xml`);
      continue;
    }
    const moduleVersion = effectivePomVersion(modulePom);
    check(moduleVersion === version, `${module}/pom.xml 版本必须为 ${version}，实际：${moduleVersion ?? "缺失"}`);
  }

  const frontendRepo = (manifest.repositories ?? []).find(repo => repo.name === "l3-web");
  check(Boolean(frontendRepo), "manifest 必须声明 l3-web 仓");
  if (frontendRepo?.path) {
    let frontendPackage;
    try {
      frontendPackage = JSON.parse(read(join(frontendRepo.path, "package.json")) ?? "");
    } catch (error) {
      errors.push(`前端 package.json 不是合法 JSON：${frontendRepo.path}（${error.message}）`);
    }
    check(
      frontendPackage?.version === version,
      `前端 package.json 版本必须为 ${version}，实际：${frontendPackage?.version ?? "缺失"}`
    );
  } else {
    errors.push("l3-web 仓声明缺少 path");
  }

  const contractVersion = release.contractVersionPath ? read(release.contractVersionPath)?.trim() : null;
  const expectedContractVersion = release.expectedContractVersion?.trim() ?? null;
  check(Boolean(contractVersion), "契约版本文件存在且非空");
  check(
    VERSION_PATTERN.test(contractVersion ?? ""),
    `契约戳是合法版本：${contractVersion ?? "缺失"}`
  );
  check(
    Boolean(expectedContractVersion) && VERSION_PATTERN.test(expectedContractVersion),
    `manifest.expectedContractVersion 是合法版本：${expectedContractVersion ?? "缺失"}`
  );
  check(
    contractVersion === expectedContractVersion,
    `契约戳必须与 manifest 预期值一致：${expectedContractVersion ?? "缺失"}，实际：${contractVersion ?? "缺失"}`
  );
  for (const file of ["RELEASE-POLICY.md", "COMMERCIAL-COMPATIBILITY.md"]) {
    check(
      read(file)?.includes(expectedContractVersion ?? "") === true && Boolean(expectedContractVersion),
      `${file} 必须记录 manifest 预期契约戳 ${expectedContractVersion ?? "缺失"}`
    );
  }

  if (frontendRepo?.path) {
    const truthRoot = resolve(root, frontendRepo.path, "contracts");
    const mirrorRoot = resolve(root, "contracts");
    const feOnly = new Set([
      "bpm-design.openapi.yaml",
      "l3-legacy.openapi.yaml",
      "legacy-inventory.yaml",
      "consumption.yaml"
    ]);
    const mirrored = existsSync(truthRoot)
      ? readdirSync(truthRoot).filter(file => file.endsWith(".yaml") && !feOnly.has(file))
      : [];
    check(mirrored.length > 0, "契约真源包含可镜像的 OpenAPI YAML");
    const normalize = text => text?.replace(/\r\n/g, "\n");
    for (const file of [...mirrored, "VERSION"]) {
      const truth = existsSync(join(truthRoot, file)) ? read(join(frontendRepo.path, "contracts", file)) : null;
      const mirror = read(join("contracts", file));
      check(
        truth !== null && mirror !== null && normalize(truth) === normalize(mirror),
        `契约镜像与真源一致：contracts/${file}`
      );
    }
  }

  const backupName = `l3-demo-${version}.sql`;
  const deployText = read("DEPLOY.md");
  const deployVersions = [
    ...new Set([...(deployText ?? "").matchAll(/l3-demo-([0-9A-Za-z.\-]+)\.sql/g)].map(match => match[1]))
  ];
  check(
    deployVersions.length === 1 && deployVersions[0] === version,
    `DEPLOY.md 备份版本唯一且为 ${version}，实际：${deployVersions.join(", ") || "无"}`
  );
  check(Boolean(read(join("db-backup", backupName))), `版本化 demo 备份存在：db-backup/${backupName}`);
  check(
    read("scripts/gen-demo-backup.mjs")?.includes(backupName) === true,
    `scripts/gen-demo-backup.mjs 必须生成 ${backupName}`
  );

  for (const file of ["RELEASE-POLICY.md", "SUPPORT.md", "UPGRADE.md", "docs/INTEGRATOR-ACCEPTANCE.md", "docs/STABLE-API-SPI.md"]) {
    check(read(file)?.includes(version) === true, `${file} 必须记录当前平台版本 ${version}`);
  }

  const backendRepo = (manifest.repositories ?? []).find(repo => repo.name === "l3water");
  const requiredAssets = backendRepo?.requiredArchiveFiles ?? [];
  for (const file of REQUIRED_PUBLIC_ASSETS) {
    check(requiredAssets.includes(file), `manifest 已声明必需公开资产：${file}`);
    check(Boolean(read(file)), `必需公开资产存在：${file}`);
  }

  const templateFiles = [
    "README.md",
    "precheck.sql",
    "V1__change.sql",
    "verify.sql",
    "ROLLBACK.md"
  ];
  for (const file of templateFiles) {
    check(
      Boolean(read(join("db/migration/_TEMPLATE", file))?.trim()),
      `迁移模板存在且非空：db/migration/_TEMPLATE/${file}`
    );
  }

  const migrationRoot = join(root, "db/migration");
  if (existsSync(migrationRoot)) {
    for (const entry of readdirSync(migrationRoot, { withFileTypes: true })) {
      if (!entry.isDirectory() || entry.name.startsWith("_")) continue;
      const migration = `db/migration/${entry.name}`;
      check(VERSION_PATTERN.test(entry.name), `迁移目录是目标 Release ID：${migration}`);
      for (const file of ["README.md", "precheck.sql", "verify.sql"]) {
        check(Boolean(read(join(migration, file))?.trim()), `${migration}/${file} 必须存在且非空`);
      }
      const files = existsSync(join(root, migration))
        ? readdirSync(join(root, migration)).filter(file => file.endsWith(".sql"))
        : [];
      check(
        files.some(file => /^V\d+__.+\.sql$/.test(file)),
        `${migration} 至少需要一个有序 V<n>__change.sql`
      );
      check(
        Boolean(read(join(migration, "rollback.sql"))) || Boolean(read(join(migration, "ROLLBACK.md"))),
        `${migration} 已声明回退方案 rollback.sql 或 ROLLBACK.md`
      );
      for (const file of ["precheck.sql", "verify.sql"]) {
        const sql = read(join(migration, file)) ?? "";
        check(
          /SIGNAL\s+SQLSTATE\s+['"]45000['"]/i.test(sql) && /\bCALL\s+`/i.test(sql),
          `${migration}/${file} 必须通过存储过程断言并在失败时 SIGNAL 45000`
        );
      }
      for (const file of files) {
        const sql = read(join(migration, file)) ?? "";
        check(
          !/CREATE\s+TABLE\s+IF\s+NOT\s+EXISTS/i.test(sql),
          `${migration}/${file} 不得用 CREATE TABLE IF NOT EXISTS 掩盖结构冲突`
        );
        check(
          !/\b(?:DROP\s+DATABASE|TRUNCATE\s+TABLE)\b/i.test(sql),
          `${migration}/${file} 不得包含删库或清表语句`
        );
      }
    }
  }

  return { errors, checks, release };
}

function main() {
  const args = process.argv.slice(2);
  let root = DEFAULT_ROOT;
  let manifestPath = "scripts/release-manifest.json";
  for (let index = 0; index < args.length; index += 1) {
    const flag = args[index];
    if (flag === "--root") root = resolve(args[++index] ?? "");
    else if (flag === "--manifest") manifestPath = args[++index] ?? "";
    else {
      console.error(`未知参数：${flag}`);
      process.exitCode = 2;
      return;
    }
  }

  const result = checkVersionConsistency(root, manifestPath);
  for (const message of result.checks) console.log(`[OK] ${message}`);
  for (const message of result.errors) console.error(`[VERSION-RED] ${message}`);
  if (result.errors.length) {
    console.error(`\n版本与迁移一致性门禁失败：${result.errors.length} 项。`);
    process.exitCode = 1;
    return;
  }
  console.log(`\n版本与迁移一致性门禁通过：${result.release.id}，${result.checks.length} 项检查。`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();
