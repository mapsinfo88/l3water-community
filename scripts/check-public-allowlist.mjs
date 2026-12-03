 import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, isAbsolute, join, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const DEFAULT_ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");

function git(repoRoot, args) {
  return execFileSync("git", args, {
    cwd: repoRoot,
    encoding: "utf8",
    maxBuffer: 64 * 1024 * 1024
  });
}

function normalizePattern(pattern) {
  return pattern.replaceAll("\\", "/").replace(/^\.\//, "");
}

function globRegex(pattern) {
  let source = "^";
  for (let index = 0; index < pattern.length; index += 1) {
    const char = pattern[index];
    if (char === "*" && pattern[index + 1] === "*") {
      index += 1;
      if (pattern[index + 1] === "/") {
        index += 1;
        source += "(?:.*/)?";
      } else {
        source += ".*";
      }
    } else if (char === "*") {
      source += "[^/]*";
    } else if (char === "?") {
      source += "[^/]";
    } else {
      source += char.replace(/[|\\{}()[\]^$+?.]/g, "\\$&");
    }
  }
  return new RegExp(`${source}$`);
}

export function matchesPublicPattern(file, pattern) {
  const normalized = normalizePattern(pattern);
  return /[*?]/.test(normalized) ? globRegex(normalized).test(file) : file === normalized;
}

export function loadPublicAllowlist(root = DEFAULT_ROOT, file = "scripts/public-allowlist.json") {
  const path = isAbsolute(file) ? file : resolve(root, file);
  if (!existsSync(path)) throw new Error(`公开 allowlist 不存在：${path}`);
  let config;
  try {
    config = JSON.parse(readFileSync(path, "utf8"));
  } catch (error) {
    throw new Error(`公开 allowlist 不是合法 JSON：${error.message}`);
  }
  if (config?.schemaVersion !== 1 || !config.repositories || typeof config.repositories !== "object") {
    throw new Error("公开 allowlist 必须声明 schemaVersion=1 和 repositories");
  }
  for (const [name, rules] of Object.entries(config.repositories)) {
    if (!Array.isArray(rules.include) || rules.include.length === 0) {
      throw new Error(`${name} 必须声明非空 include`);
    }
    if (rules.exclude !== undefined && !Array.isArray(rules.exclude)) {
      throw new Error(`${name}.exclude 必须是数组`);
    }
    if (rules.optional !== undefined && typeof rules.optional !== "boolean") {
      throw new Error(`${name}.optional 必须是布尔值`);
    }
    for (const pattern of [...rules.include, ...(rules.exclude ?? [])]) {
      if (typeof pattern !== "string" || !pattern.trim()) {
        throw new Error(`${name} 含空模式`);
      }
      const normalized = normalizePattern(pattern);
      if (normalized.startsWith("/") || isAbsolute(normalized)
          || normalized.split("/").includes("..") || normalized.includes(":")) {
        throw new Error(`${name} 模式越界：${pattern}`);
      }
    }
  }
  return config;
}

export function selectPublicFiles(repoRoot, rules, ref = "HEAD") {
  const tracked = git(repoRoot, ["ls-tree", "-r", "--name-only", "-z", ref])
    .split("\0")
    .filter(Boolean);
  const selected = tracked.filter(file =>
    rules.include.some(pattern => matchesPublicPattern(file, pattern))
    && !(rules.exclude ?? []).some(pattern => matchesPublicPattern(file, pattern))
  );
  const selectedSet = new Set(selected);
  return {
    commit: git(repoRoot, ["rev-parse", ref]).trim(),
    selected,
    excludedTracked: tracked.filter(file => !selectedSet.has(file))
  };
}

export function publicGitPathspecs(rules) {
  const kind = pattern => /[*?]/.test(pattern) ? "glob" : "literal";
  const normalize = pattern => normalizePattern(pattern);
  return [
    ...rules.include.map(pattern => `:(${kind(pattern)})${normalize(pattern)}`),
    ...(rules.exclude ?? []).map(pattern => `:(exclude,${kind(pattern)})${normalize(pattern)}`)
  ];
}

export function checkPublicAllowlist(workspaceRoot = DEFAULT_ROOT, options = {}) {
  const root = resolve(workspaceRoot);
  const config = options.config ?? loadPublicAllowlist(root, options.manifestPath);
  const errors = [];
  const repositories = [];
  const skipped = [];
  const requested = options.repositories ?? Object.keys(config.repositories);
  for (const name of requested) {
    const rules = config.repositories[name];
    if (!rules) {
      errors.push(`allowlist 缺少仓：${name}`);
      continue;
    }
    const sourcePath = options.paths?.[name] ?? (name === "l3water" ? root : resolve(root, "..", name));
    const repoRoot = resolve(root, sourcePath);
    if (!existsSync(resolve(repoRoot, ".git"))) {
      if (rules.optional === true && options.repositories === undefined) {
        skipped.push({ name, sourcePath: relative(root, repoRoot).replaceAll("\\", "/"), reason: "optional-repository-absent" });
        continue;
      }
      errors.push(`${name} 不是 git 仓：${relative(root, repoRoot)}`);
      continue;
    }
    const result = selectPublicFiles(repoRoot, rules, options.ref ?? "HEAD");
    if (result.selected.length === 0) errors.push(`${name} allowlist 未选择任何文件`);
    if (options.strict === true && result.excludedTracked.length > 0) {
      errors.push(
        `${name} 存在不在公开 allowlist 的已跟踪文件 ${result.excludedTracked.length} 个：` +
        result.excludedTracked.slice(0, 10).join(", ")
      );
    }
    repositories.push({ name, sourcePath: relative(root, repoRoot).replaceAll("\\", "/"), ...result });
  }
  return { errors, repositories, skipped, strict: options.strict === true };
}

function main() {
  const args = process.argv.slice(2);
  let root = DEFAULT_ROOT;
  let manifestPath = "scripts/public-allowlist.json";
  let report;
  let strict = false;
  const repositories = [];
  for (let index = 0; index < args.length; index += 1) {
    const flag = args[index];
    if (flag === "--root") root = resolve(args[++index] ?? "");
    else if (flag === "--manifest") manifestPath = args[++index] ?? "";
    else if (flag === "--repo") repositories.push(args[++index] ?? "");
    else if (flag === "--report") report = args[++index] ?? "";
    else if (flag === "--strict") strict = true;
    else {
      console.error(`未知参数：${flag}`);
      process.exitCode = 2;
      return;
    }
  }
  try {
    const result = checkPublicAllowlist(root, {
      manifestPath,
      repositories: repositories.length > 0 ? repositories : undefined,
      strict
    });
    for (const error of result.errors) console.error(`[ALLOWLIST-RED] ${error}`);
    for (const repo of result.repositories) {
      console.log(`[OK] ${repo.name} @ ${repo.commit.slice(0, 7)}：公开 ${repo.selected.length} 文件，默认排除 ${repo.excludedTracked.length} 文件`);
    }
    for (const repo of result.skipped) {
      console.log(`[SKIP] ${repo.name}：可选仓不存在（${repo.reason}）`);
    }
    if (report) {
      const output = resolve(root, report);
      writeFileSync(output, `${JSON.stringify({
        generatedAt: new Date().toISOString(),
        ref: "HEAD",
        manifest: manifestPath,
        strict: result.strict,
        errors: result.errors,
        skipped: result.skipped,
        repositories: result.repositories
      }, null, 2)}\n`);
      console.log(`[ALLOWLIST] 报告：${output}`);
    }
    if (result.errors.length) {
      console.error(`公开 allowlist 门禁失败：${result.errors.length} 项。`);
      process.exitCode = 1;
      return;
    }
    console.log(`公开 allowlist 门禁通过：${result.repositories.length} 个仓，${result.skipped.length} 个可选仓跳过。`);
  } catch (error) {
    console.error(`[ALLOWLIST-RED] ${error.message}`);
    process.exitCode = 1;
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();
