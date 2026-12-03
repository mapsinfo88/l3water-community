 import { execFileSync, spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import {
  copyFileSync,
  existsSync,
  mkdirSync,
  readFileSync,
  rmSync,
  writeFileSync
} from "node:fs";
import { dirname, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";

import { checkVersionConsistency } from "./check-version-consistency.mjs";
import { checkPublicContent } from "./check-public-content.mjs";
import {
  checkPublicAllowlist,
  loadPublicAllowlist,
  matchesPublicPattern,
  publicGitPathspecs,
  selectPublicFiles
} from "./check-public-allowlist.mjs";

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const DIST = resolve(ROOT, "dist");
const args = process.argv.slice(2);

function fail(message) {
  console.error(`[pack] 门禁失败：${message}`);
  process.exit(1);
}

function hasFlag(name) {
  return args.includes(`--${name}`);
}

function arg(name, fallback = "") {
  const index = args.indexOf(`--${name}`);
  const value = index === -1 ? undefined : args[index + 1];
  return value && !value.startsWith("--") ? value : fallback;
}

function git(cwd, gitArgs, options = {}) {
  return execFileSync("git", gitArgs, {
    cwd,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
    ...options
  });
}

function sha256Text(text) {
  return createHash("sha256").update(text).digest("hex");
}

function sha256(file) {
  return sha256Text(readFileSync(file));
}

function manifestDigest(value) {
  return sha256Text(JSON.stringify(value));
}

function zipEntryNames(file) {
  const data = readFileSync(file);
  const end = data.lastIndexOf(Buffer.from([0x50, 0x4b, 0x05, 0x06]));
  if (end < 0 || end + 22 > data.length) fail(`ZIP 缺少有效的中央目录：${file}`);
  const count = data.readUInt16LE(end + 10);
  let offset = data.readUInt32LE(end + 16);
  const names = [];
  for (let index = 0; index < count; index += 1) {
    if (offset + 46 > data.length || data.readUInt32LE(offset) !== 0x02014b50) {
      fail(`ZIP 中央目录条目无效：${file}`);
    }
    const nameLength = data.readUInt16LE(offset + 28);
    const extraLength = data.readUInt16LE(offset + 30);
    const commentLength = data.readUInt16LE(offset + 32);
    const start = offset + 46;
    if (start + nameLength > data.length) fail(`ZIP 条目名不完整：${file}`);
    names.push(data.toString("utf8", start, start + nameLength));
    offset = start + nameLength + extraLength + commentLength;
  }
  return names.filter(name => !name.endsWith("/")).sort();
}

function expand(value, releaseId) {
  return value.replaceAll("${release.id}", releaseId);
}

const manifestPath = resolve(ROOT, arg("manifest", "scripts/release-manifest.json"));
if (!existsSync(manifestPath)) fail(`找不到发布 manifest：${manifestPath}`);

let manifest;
try {
  manifest = JSON.parse(readFileSync(manifestPath, "utf8"));
} catch (error) {
  fail(`发布 manifest 不是合法 JSON：${error.message}`);
}

const release = manifest.release;
if (!release?.id || !release?.tag) fail("manifest 缺少 release.id 或 release.tag");
if (release.tag !== `v${release.id}`) {
  fail(`tag ${release.tag} 与发布 ID ${release.id} 不一致`);
}
if (!Array.isArray(manifest.repositories) || manifest.repositories.length === 0) {
  fail("manifest.repositories 必须是非空数组");
}
if (!Array.isArray(manifest.assets)) fail("manifest.assets 必须是数组");

const versionArg = arg("version").trim();
if (versionArg && versionArg !== release.id) {
  fail(`--version ${versionArg} 与 manifest 的 ${release.id} 不一致`);
}
const version = release.id;
const includeMobile = hasFlag("include-mobile");
const placeholder = hasFlag("placeholder");
const candidate = hasFlag("candidate") || placeholder;
const packageKind = candidate ? "candidate" : "formal";

const includedRepositories = manifest.repositories.filter(repo =>
  repo.includeByDefault === true || (includeMobile && repo.includeWith === "mobile")
);
const repositories = includedRepositories;
const frontendRepo = repositories.find(repo => repo.name === "l3-web");
let releaseApproval = null;

if (!candidate) {
  const approvalPath = resolve(ROOT, arg("approval", "../release-approval.json"));
  if (!existsSync(approvalPath)) fail(`正式包缺少发布批准：找不到仓外批准文件 ${approvalPath}`);
  try {
    releaseApproval = JSON.parse(readFileSync(approvalPath, "utf8"));
  } catch (error) {
    fail(`正式包缺少发布批准：批准文件不是合法 JSON：${error.message}`);
  }
  const validStrings = value => Array.isArray(value) && value.length > 0
    && value.every(item => typeof item === "string" && item.trim().length > 0);
  const approversOk = validStrings(releaseApproval?.approvers);
  const validEvidence = Array.isArray(releaseApproval?.evidence) && releaseApproval.evidence.length > 0
    && releaseApproval.evidence.every(item => item && typeof item.reference === "string"
      && item.reference.trim().length > 0 && /^[0-9a-f]{64}$/.test(item.sha256 ?? ""));
  if (releaseApproval?.approved !== true
      || releaseApproval.releaseId !== version
      || !approversOk
      || !validEvidence
      || !/^[0-9a-f]{64}$/.test(releaseApproval.manifestSha256 ?? "")
      || releaseApproval.manifestSha256 !== manifestDigest(manifest)) {
    fail("正式包缺少发布批准或批准无效：releaseApproval 必须绑定 releaseId、manifest 摘要、非空批准人、证据校验值和仓库 commit");
  }
  const versionGate = checkVersionConsistency(ROOT, manifestPath);
  if (versionGate.errors.length > 0) {
    fail(`正式包未通过完整版本门禁：\n  ${versionGate.errors.join("\n  ")}`);
  }
  const allowlistGate = checkPublicAllowlist(ROOT, {
    repositories: includedRepositories.map(repo => repo.name),
    paths: Object.fromEntries(includedRepositories.map(repo => [repo.name, repo.path]))
  });
  if (allowlistGate.errors.length > 0) {
    fail(`正式包未通过公开 allowlist：\n  ${allowlistGate.errors.join("\n  ")}`);
  }
  for (const script of [
    "check-public-docs.mjs",
    "check-public-frontend-closure.mjs"
  ]) {
    const result = spawnSync(process.execPath, [resolve(ROOT, "scripts", script)], {
      cwd: ROOT,
      encoding: "utf8",
      maxBuffer: 16 * 1024 * 1024
    });
    if (result.status !== 0) {
      fail(`正式包未通过 ${script}：\n${result.stderr || result.stdout || "脚本执行失败"}`);
    }
  }
  const contractGate = spawnSync(
    process.execPath,
    [resolve(resolve(ROOT, frontendRepo.path), "scripts", "contract.mjs"), "check"],
    {
      cwd: resolve(ROOT, frontendRepo.path),
      encoding: "utf8",
      maxBuffer: 16 * 1024 * 1024
    }
  );
  if (contractGate.status !== 0) {
    fail(`正式包未通过契约 lint/生成一致性：\n${contractGate.stderr || contractGate.stdout || "脚本执行失败"}`);
  }
  const unapproved = [
    ...includedRepositories,
    ...manifest.assets
  ].filter(item => item.validationStatus !== "approved");
  if (unapproved.length > 0) {
    fail(`正式包仍含未批准验证状态：\n  ${unapproved.map(item => `${item.name}: ${item.validationStatus ?? "未声明"}`).join("\n  ")}`);
  }
}

for (const optional of manifest.repositories.filter(repo => repo.includeWith === "mobile")) {
  if (optional.required && !repositories.includes(optional)) {
    fail(`必需仓 ${optional.name} 未纳入发布范围`);
  }
}

const deployText = readFileSync(resolve(ROOT, "DEPLOY.md"), "utf8");
const deployVersions = [
  ...new Set(
    [...deployText.matchAll(/l3-demo-([0-9A-Za-z.\-]+)\.sql/g)].map(match => match[1])
  )
];
if (deployVersions.length !== 1 || deployVersions[0] !== version) {
  fail(`DEPLOY.md 的备份版本必须唯一且为 ${version}，实际：${deployVersions.join(", ") || "无"}`);
}

const pomText = readFileSync(resolve(ROOT, "pom.xml"), "utf8");
const pomVersion = /<version>([^<]+)<\/version>/.exec(pomText)?.[1]?.trim();
if (pomVersion !== release.pomVersion || release.pomVersion !== version) {
  fail(`POM 版本 ${pomVersion} 与 manifest 的 ${release.pomVersion} / ${version} 不一致`);
}

if (frontendRepo) {
  const frontendRoot = resolve(ROOT, frontendRepo.path);
  const pkg = JSON.parse(readFileSync(resolve(frontendRoot, "package.json"), "utf8"));
  if (pkg.version !== release.frontendVersion || release.frontendVersion !== version) {
    fail(`前端 package.json 版本 ${pkg.version} 与 manifest 的 ${release.frontendVersion} / ${version} 不一致`);
  }
}

if (!release.contractVersionPath) fail("manifest 缺少 contractVersionPath");
const contractVersionPath = resolve(ROOT, release.contractVersionPath);
if (!existsSync(contractVersionPath)) fail(`找不到契约版本文件：${contractVersionPath}`);
const contractVersion = readFileSync(contractVersionPath, "utf8").trim();
if (!contractVersion) fail("契约版本文件为空");

console.log(`[pack] 版本：${version}（manifest：${relative(ROOT, manifestPath)}）`);
console.log(`[pack] 包类型：${packageKind}`);

const repoRecords = [];
const publicAllowlist = loadPublicAllowlist(ROOT);
const contentGate = checkPublicContent(ROOT, {
  repositories: includedRepositories.map(repo => repo.name),
  paths: Object.fromEntries(includedRepositories.map(repo => [repo.name, repo.path]))
});
if (contentGate.errors.length > 0 || Object.values(contentGate.totals).some(count => count > 0)) {
  fail(`公开内容安全门禁失败：credential-format=${contentGate.totals["credential-format"]}，internal-path=${contentGate.totals["internal-path"]}，errors=${contentGate.errors.length}`);
}
for (const repo of repositories) {
  const repoRoot = resolve(ROOT, repo.path);
  if (!existsSync(resolve(repoRoot, ".git"))) fail(`${repo.name} 不是 git 仓：${repoRoot}`);
  const rules = publicAllowlist.repositories[repo.name];
  if (!rules) fail(`${repo.name} 缺少公开 allowlist 规则`);
  const dirty = git(repoRoot, ["status", "--short"]).trim();
  if (dirty) {
    fail(`${repo.name} 工作区有未提交变更——zip 来自已提交 commit，必须先提交或 stash：\n${dirty}`);
  }
  const selection = selectPublicFiles(repoRoot, rules);
  const commit = selection.commit;
  const selected = selection.selected.sort();
  const pathspecs = publicGitPathspecs({
    include: rules.include.filter(pattern =>
      selected.some(file => matchesPublicPattern(file, pattern))
    ),
    exclude: rules.exclude
  });
  if (!candidate) {
    let taggedCommit;
    try {
      taggedCommit = git(repoRoot, ["rev-parse", `${release.tag}^{commit}`]).trim();
    } catch {
      fail(`${repo.name} 不存在可解析的正式 tag ${release.tag}`);
    }
    if (taggedCommit !== commit) {
      fail(`${repo.name} 的 tag ${release.tag} 指向 ${taggedCommit}，与归档 commit ${commit} 不一致`);
    }
  }
  const archiveBuffer = git(repoRoot, ["archive", "--format=tar", commit, "--", ...pathspecs], {
    encoding: null,
    maxBuffer: 128 * 1024 * 1024
  });
  const archivedList = execFileSync("tar", ["-tf", "-"], {
    input: archiveBuffer,
    encoding: "utf8",
    maxBuffer: 64 * 1024 * 1024
  })
    .split("\n")
    .filter(file => file && !file.endsWith("/"))
    .sort();
  if (archivedList.join("\n") !== selected.join("\n")) {
    const missing = selected.filter(file => !archivedList.includes(file));
    const extra = archivedList.filter(file => !selected.includes(file));
    fail(
      `${repo.name} 归档未按公开 allowlist 收敛` +
        `（缺失 ${missing.length}，额外 ${extra.length}）`
    );
  }
  const forbidden = repo.forbiddenArchivePrefixes ?? [];
  const leaked = archivedList.filter(file =>
    forbidden.some(prefix => file.startsWith(prefix))
  );
  if (leaked.length) {
    fail(`${repo.name} 归档含禁止模块：\n  ${leaked.slice(0, 10).join("\n  ")}`);
  }
  const missingRequired = (repo.requiredArchiveFiles ?? []).filter(
    file => !archivedList.includes(file)
  );
  if (missingRequired.length) {
    fail(`${repo.name} 归档缺少必需公开资产：\n  ${missingRequired.join("\n  ")}`);
  }
  repoRecords.push({
    ...repo,
    root: repoRoot,
    commit,
    pathspecs,
    archivedList,
    fileCount: archivedList.length
  });
  console.log(
    `[pack] ${repo.name} 工作区干净 @ ${commit.slice(0, 7)}；归档 ${archivedList.length} 文件，禁止前缀 0 命中`
  );
}

if (!candidate) {
  const approvedRepositories = releaseApproval.repositories;
  const actualRepositories = repoRecords.map(repo => ({ name: repo.name, commit: repo.commit }));
  if (!Array.isArray(approvedRepositories)
      || approvedRepositories.length !== actualRepositories.length
      || actualRepositories.some(actual => !approvedRepositories.some(approved =>
        approved?.name === actual.name && approved?.commit === actual.commit))) {
    fail(`正式包发布批准未绑定实际仓库 commit：${JSON.stringify(actualRepositories)}`);
  }
}

rmSync(DIST, { recursive: true, force: true });
mkdirSync(DIST, { recursive: true });

const textManifest = [
  "L3 开源 release 清单",
  `版本：${version}`,
  `源码 tag：${release.tag}`,
  `包类型：${packageKind}`,
  `生成时间：${new Date().toISOString()}`,
  `范围 manifest：${relative(ROOT, manifestPath)}`,
  "",
  "版本兼容：",
  `  · 平台 / POM / 前端：${version}`,
  `  · OpenAPI 契约戳：${contractVersion}（独立维护）`,
  `  · demo schema：${release.schemaVersion ?? "未声明"}`,
  "",
  "本次实际包含的仓："
];

const jsonManifest = {
  releaseId: version,
  tag: release.tag,
  packageKind,
  releaseApproval: candidate ? null : releaseApproval,
  generatedAt: new Date().toISOString(),
  scopeManifest: relative(ROOT, manifestPath),
  compatibility: {
    platform: version,
    pom: pomVersion,
    frontend: release.frontendVersion,
    contract: contractVersion,
    schema: release.schemaVersion ?? null
  },
  repositories: [],
  assets: []
};

for (const repo of repoRecords) {
  const out = resolve(DIST, `${repo.name}-src-${version}.zip`);
  git(repo.root, [
    "archive",
    "--format=zip",
    "--output",
    out,
    repo.commit,
    "--",
    ...repo.pathspecs
  ]);
  const zipNames = zipEntryNames(out);
  if (zipNames.join("\n") !== repo.archivedList.join("\n")) {
    fail(`${repo.name} 的 ZIP 实际条目与已验证 TAR 不一致`);
  }
  const hash = sha256(out);
  const archiveName = `${repo.name}-src-${version}.zip`;
  textManifest.push(`  · ${repo.name} @ ${repo.commit}`);
  textManifest.push(`    ${hash}  ${archiveName}`);
  textManifest.push(`    用途：${repo.purpose ?? "未声明"}`);
  textManifest.push(`    验证状态：${repo.validationStatus ?? "未声明"}`);
  jsonManifest.repositories.push({
    name: repo.name,
    sourcePath: repo.path,
    commit: repo.commit,
    archive: archiveName,
    sha256: hash,
    purpose: repo.purpose ?? null,
    validationStatus: repo.validationStatus ?? null
  });
  console.log(`[pack] 已打包 ${archiveName}`);
}

textManifest.push("", "本次实际包含的资产：");
for (const asset of manifest.assets) {
  const source = resolve(ROOT, expand(asset.source, version));
  const target = expand(asset.target, version);
  const destination = resolve(DIST, target);
  let status = "ready";
  let hash;

  if (existsSync(source)) {
    mkdirSync(dirname(destination), { recursive: true });
    copyFileSync(source, destination);
    hash = sha256(destination);
  } else if (placeholder && asset.allowPlaceholder) {
    mkdirSync(dirname(destination), { recursive: true });
    writeFileSync(
      destination,
      [
        "-- PLACEHOLDER: this is not a usable database backup.",
        `-- Release: ${version}`,
        "-- Replace it with the reviewed demo backup and rerun packaging.",
        "-- Candidate packaging only; formal release is blocked."
      ].join("\n")
    );
    hash = sha256(destination);
    status = "placeholder-not-for-release";
  } else {
    fail(`找不到资产 ${asset.source}；彩排使用 --placeholder，正式包禁止占位资产`);
  }

  textManifest.push(`  · ${asset.name} [${status}]`);
  textManifest.push(`    ${hash}  ${target}`);
  textManifest.push(`    用途：${asset.purpose ?? "未声明"}`);
  textManifest.push(`    验证状态：${asset.validationStatus ?? "未声明"}`);
  jsonManifest.assets.push({
    name: asset.name,
    target,
    sha256: hash,
    status,
    purpose: asset.purpose ?? null,
    validationStatus: asset.validationStatus ?? null
  });
  console.log(`[pack] 资产 ${target} [${status}]`);
}

textManifest.push(
  "",
  "边界声明：",
  `  · 商业源码、真实 mapping、客户数据、完整生产 DDL 与内部方案不随本包分发`,
  `  · 本次仓范围完全由 manifest 声明；移动端${repositories.some(repo => repo.name === "l3-mobile") ? "已显式纳入" : "未纳入"}`,
  `  · demo 备份只含公开演示数据，不是生产安装器`,
  `  · 候选包与正式包使用同一组装逻辑；正式包禁止 placeholder`,
  ""
);

writeFileSync(resolve(DIST, "RELEASE-MANIFEST.txt"), textManifest.join("\n"));
writeFileSync(
  resolve(DIST, "RELEASE-MANIFEST.json"),
  `${JSON.stringify(jsonManifest, null, 2)}\n`
);
console.log(`\n[pack] 完成：${DIST}`);
console.log(
  `[pack] 清单：RELEASE-MANIFEST.txt / RELEASE-MANIFEST.json（${packageKind}${placeholder ? "，含占位资产" : ""}）`
);
