 import { existsSync, readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const frontend = resolve(root, "..", "l3-web");
const files = [
  "README.md",
  "ARCHITECTURE.md",
  "EXTENDING.md",
  "CONTRACT-COMPATIBILITY.md",
  "MAPPING-COOKBOOK.md",
  "RELEASE-POLICY.md",
  "UPGRADE.md",
  "SUPPORT.md",
  "COMMERCIAL-COMPATIBILITY.md",
  "docs/INTEGRATOR-LICENSING-FAQ.md",
  "docs/adr/README.md",
  "docs/rfcs/README.md",
  "sbom/README.md",
  ".github/PULL_REQUEST_TEMPLATE.md",
  "examples/extensions/README.md",
  "examples/reference-mapping/README.md",
  "DEPLOY.md",
  "CONTRIBUTING.md",
  "SECURITY.md",
  "THIRD-PARTY-NOTICES.md",
  "contracts/README.md",
  "db-backup/README.md",
  "deploy/README.md",
  "docs/ports.md",
  "docs/INTEGRATOR-ACCEPTANCE.md",
  "docs/STABLE-API-SPI.md",
  "scripts/apply-migrations.mjs",
  "scripts/test-migrations.mjs",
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
  "db/migration/0.1.0-m1/ROLLBACK.md"
].map(file => ({ label: `l3water/${file}`, path: resolve(root, file) }));

files.push(
  ...["README.md", "CONTRIBUTING.md", "SECURITY.md", "THIRD-PARTY-NOTICES.md"].map(
    file => ({ label: `l3-web/${file}`, path: resolve(frontend, file) })
  )
);

const forbidden = [
  { pattern: /低代码×开源付费FDE|整合实施方案/, reason: "内部方案引用" },
  { pattern: new RegExp(`D:${String.fromCharCode(92)}tools|D:${String.fromCharCode(92)}l3-water|D:${String.fromCharCode(92)}l3${String.fromCharCode(92)}低代码|G:${String.fromCharCode(92)}l3`, "i"), reason: "作者机器路径" },
  { pattern: /0\.1\.0-SNAPSHOT|0\.0\.0-m0/, reason: "过期平台版本" },
  { pattern: /Node\.js 20\/22|Node 20 或 22/, reason: "过期 Node 门槛" },
  { pattern: /均无 remote|仓还没有公开远端/, reason: "过期远端状态" },
  { pattern: /可视化映射台与 mapping 引擎|框架与引擎开源；映射、全量 schema、算法、安装器闭源/, reason: "冲突商业口径" },
  { pattern: /当前源码仍在公开仓/, reason: "当前私有仓状态表述错误" },
  { pattern: /三仓 zip/, reason: "过期发布范围" }
];

const failures = [];
for (const file of files) {
  if (!existsSync(file.path)) {
    failures.push(`${file.label}: 文件不存在`);
    continue;
  }
  const lines = readFileSync(file.path, "utf8").split(/\r?\n/);
  const hits = [];
  let inFence = false;
  lines.forEach((line, index) => {
    if (/^\s*```/.test(line)) {
      inFence = !inFence;
      return;
    }
    for (const rule of forbidden) {
      if (rule.pattern.test(line)) hits.push(`${index + 1}: ${rule.reason}: ${line.trim()}`);
    }
    if (inFence) return;
    for (const match of line.matchAll(/\[[^\]]*\]\(([^)]+)\)/g)) {
      const raw = match[1].trim().replace(/^<|>$/g, "");
      const target = raw.split(/\s+/)[0];
      if (!target || /^(?:https?:|mailto:|#|\/)/i.test(target)) continue;
      const localPath = target.split(/[?#]/)[0];
      if (!localPath) continue;
      let decoded;
      try {
        decoded = decodeURIComponent(localPath);
      } catch {
        hits.push(`${index + 1}: 本地链接编码非法：${target}`);
        continue;
      }
      if (!existsSync(resolve(dirname(file.path), decoded))) {
        hits.push(`${index + 1}: 本地链接目标不存在：${target}`);
      }
    }
  });
  if (hits.length) failures.push(`${file.label}\n  ${hits.join("\n  ")}`);
  else console.log(`[OK] ${file.label}`);
}

if (failures.length) {
  console.error(`\n公开文档门禁失败：${failures.length} 个文件。`);
  console.error(failures.join("\n"));
  process.exit(1);
}
console.log(`\n公开文档门禁通过：${files.length} 个当前入口文件，0 命中。`);
