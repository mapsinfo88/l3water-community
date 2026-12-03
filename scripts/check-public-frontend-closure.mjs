 import { execFileSync } from "node:child_process";
import { readFileSync } from "node:fs";
import { dirname, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";

import {
  loadPublicAllowlist,
  matchesPublicPattern
} from "./check-public-allowlist.mjs";

const DEFAULT_ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const SOURCE_EXTENSIONS = [".ts", ".tsx", ".vue", ".js", ".mjs", ".cjs"];
const RESOLVE_EXTENSIONS = ["", ...SOURCE_EXTENSIONS, ".d.ts", ".json"];
const IMPORT_PATTERN = /(?:\b(?:import|export)\s+(?:[^"'();]*?\s+from\s*)?|\bimport\s*\(\s*|\brequire\s*\(\s*)["']((?:@\/|\.{1,2}\/)[^"']+)["']/g;
const GLOB_PATTERN = /\bimport\.meta\.glob\s*\(\s*(\[[\s\S]*?\]|["'][^"']+["'])(?:\s*,\s*\{([\s\S]*?)\})?\s*\)/g;

function expandBraces(pattern) {
  const start = pattern.indexOf("{");
  if (start < 0) return [pattern];
  const end = pattern.indexOf("}", start);
  if (end < 0) return [pattern];
  return pattern.slice(start + 1, end).split(",").flatMap(value =>
    expandBraces(pattern.slice(0, start) + value + pattern.slice(end + 1))
  );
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
      } else source += ".*";
    } else if (char === "*") source += "[^/]*";
    else if (char === "?") source += "[^/]";
    else source += char.replace(/[|\\{}()[\]^$+?.]/g, "\\$&");
  }
  return new RegExp(`${source}$`);
}

function matches(file, pattern) {
  return expandBraces(pattern).some(expanded => globRegex(expanded).test(file));
}

function literals(source) {
  return [...source.matchAll(/["']([^"']+)["']/g)].map(match => match[1]);
}

function normalizeGlob(repoRoot, file, pattern) {
  const normalized = pattern.replaceAll("\\", "/");
  if (normalized.startsWith("@/")) return `src/${normalized.slice(2)}`;
  if (normalized.startsWith("/")) return normalized.slice(1);
  return relative(repoRoot, resolve(repoRoot, dirname(file), normalized)).replaceAll("\\", "/");
}

function checkGlobs(repoRoot, file, content, tracked, selected, errors) {
  let references = 0;
  for (const call of content.matchAll(GLOB_PATTERN)) {
    references += 1;
    const patterns = literals(call[1]);
    const options = call[2] ?? "";
    const ignored = [
      ...patterns.filter(pattern => pattern.startsWith("!")).map(pattern => pattern.slice(1)),
      ...literals(/\bignore\s*:\s*(\[[\s\S]*?\])/.exec(options)?.[1] ?? "")
    ].map(pattern => normalizeGlob(repoRoot, file, pattern));
    for (const pattern of patterns.filter(pattern => !pattern.startsWith("!"))) {
      const normalized = normalizeGlob(repoRoot, file, pattern);
      for (const target of tracked) {
        if (!matches(target, normalized) || ignored.some(ignore => matches(target, ignore))) continue;
        if (!selected.has(target)) errors.push(`${file} 的 import.meta.glob 命中未纳入公开包的文件：${target}`);
      }
    }
  }
  return references;
}

function selectedPublicFiles(repoRoot, rules) {
  const tracked = execFileSync("git", ["ls-files", "-z", "--cached", "--others", "--exclude-standard"], {
    cwd: repoRoot,
    encoding: "utf8",
    maxBuffer: 64 * 1024 * 1024
  })
    .split("\0")
    .filter(Boolean);
  const publicFiles = tracked.filter(file =>
    rules.include.some(pattern => matchesPublicPattern(file, pattern))
    && !(rules.exclude ?? []).some(pattern => matchesPublicPattern(file, pattern))
  );
  return { tracked, publicFiles };
}

function resolveImport(repoRoot, file, specifier, selected) {
  const clean = specifier.replace(/[?#].*$/, "");
  const base = clean.startsWith("@/")
    ? resolve(repoRoot, "src", clean.slice(2))
    : resolve(repoRoot, dirname(file), clean);
  const candidates = RESOLVE_EXTENSIONS.flatMap(extension => [
    `${base}${extension}`,
    resolve(base, `index${extension}`)
  ]);
  const target = candidates.find(candidate =>
    selected.has(relative(repoRoot, candidate).replaceAll("\\", "/"))
  );
  return target ?? null;
}

export function checkPublicFrontendClosure(workspaceRoot = DEFAULT_ROOT, options = {}) {
  const root = resolve(workspaceRoot);
  const repoRoot = resolve(root, options.webPath ?? "../l3-web");
  const config = options.config ?? loadPublicAllowlist(root);
  const rules = config.repositories[options.repository ?? "l3-web"];
  if (!rules) return { errors: ["公开 allowlist 缺少 l3-web 规则"], scannedFiles: 0, imports: 0 };
  if (!options.config) {
    try {
      execFileSync("git", ["rev-parse", "--is-inside-work-tree"], {
        cwd: repoRoot,
        stdio: "ignore"
      });
    } catch {
      return { errors: [`l3-web 不是 git 仓：${repoRoot}`], scannedFiles: 0, imports: 0 };
    }
  }

  const { tracked, publicFiles } = selectedPublicFiles(repoRoot, rules);
  const selected = new Set(publicFiles);
  const files = publicFiles.filter(file =>
    SOURCE_EXTENSIONS.some(extension => file.endsWith(extension))
  );
  const errors = [];
  let imports = 0;
  for (const file of files) {
    const content = readFileSync(resolve(repoRoot, file), "utf8");
    imports += checkGlobs(repoRoot, file, content, tracked, selected, errors);
    for (const match of content.matchAll(IMPORT_PATTERN)) {
      imports += 1;
      const specifier = match[1];
      if (!resolveImport(repoRoot, file, specifier, selected)) {
        errors.push(`${file} 引用了未纳入公开包的文件：${specifier}`);
      }
    }
  }
  return { errors, scannedFiles: files.length, imports };
}

function main() {
  const args = process.argv.slice(2);
  let root = DEFAULT_ROOT;
  let webPath = "../l3-web";
  for (let index = 0; index < args.length; index += 1) {
    if (args[index] === "--root") root = resolve(args[++index] ?? "");
    else if (args[index] === "--web") webPath = args[++index] ?? "";
    else {
      console.error(`未知参数：${args[index]}`);
      process.exitCode = 2;
      return;
    }
  }
  let result;
  try {
    result = checkPublicFrontendClosure(root, { webPath });
  } catch (error) {
    console.error(`[FRONTEND-CLOSURE-RED] ${error.message}`);
    process.exitCode = 1;
    return;
  }
  for (const error of result.errors) console.error(`[FRONTEND-CLOSURE-RED] ${error}`);
  console.log(
    `[FRONTEND-CLOSURE] 扫描 ${result.scannedFiles} 个公开源码文件、${result.imports} 个本地引用，${result.errors.length} 个缺失。`
  );
  if (result.errors.length > 0) process.exitCode = 1;
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();
