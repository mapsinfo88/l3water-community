 import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, extname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

import { checkPublicAllowlist, loadPublicAllowlist } from "./check-public-allowlist.mjs";

const DEFAULT_ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const TEXT_EXTENSIONS = new Set([
  ".java", ".kt", ".kts", ".ts", ".tsx", ".vue", ".js", ".mjs", ".cjs",
  ".json", ".yaml", ".yml", ".xml", ".sql", ".md", ".txt", ".properties",
  ".sh", ".bat", ".ps1", ".py", ".csv"
]);
const RULES = [
  { id: "private-key", category: "credential-format", pattern: /-----BEGIN (?:RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----/ },
  { id: "github-token", category: "credential-format", pattern: /\b(?:gh[pousr]_[A-Za-z0-9]{36,255}|github_pat_[A-Za-z0-9_]{50,255})\b/ },
  { id: "aws-access-key", category: "credential-format", pattern: /\b(?:AKIA|ASIA)[A-Z0-9]{16}\b/ },
  { id: "slack-token", category: "credential-format", pattern: /\bxox[baprs]-[A-Za-z0-9-]{20,}\b/ },
  { id: "google-api-key", category: "credential-format", pattern: /\bAIza[0-9A-Za-z_-]{35}\b/ },
  { id: "stripe-live-key", category: "credential-format", pattern: /\b(?:sk|rk)_live_[A-Za-z0-9]{16,}\b/ },
  { id: "database-url-credential", category: "credential-format", pattern: /\b(?:jdbc:)?(?:mysql|postgres(?:ql)?|mongodb(?:\+srv)?|redis):\/\/[^\s/:@]+:[^\s/@]{8,}@/i },
  { id: "windows-absolute-path", category: "internal-path", pattern: /\b[A-Za-z]:[\\/][^\\/\s:"'`<>|?*]+[\\/]/ },
  { id: "unc-path", category: "internal-path", pattern: /(?<!\\)\\\\[A-Za-z0-9_.-]+\\[A-Za-z0-9_.-]+/ },
  { id: "escaped-unc-path", category: "internal-path", pattern: /\\\\\\\\[A-Za-z0-9_.-]+\\\\[A-Za-z0-9_.-]+/ },
  { id: "posix-home-path", category: "internal-path", pattern: /(?:\/home\/|\/Users\/|\/root\/)/i },
  { id: "private-workspace-marker", category: "internal-path", pattern: /\b(?:\.workbuddy|\.tools[\\/]private-mappings)\b/i }
];

function git(repoRoot, args) {
  return execFileSync("git", args, {
    cwd: repoRoot,
    encoding: "utf8",
    maxBuffer: 64 * 1024 * 1024,
    stdio: ["ignore", "pipe", "pipe"]
  });
}

function emptyCounts() {
  return { "credential-format": 0, "internal-path": 0 };
}

export function checkPublicContent(workspaceRoot = DEFAULT_ROOT, options = {}) {
  const root = resolve(workspaceRoot);
  const config = options.config ?? loadPublicAllowlist(root, options.manifestPath);
  const allowlist = checkPublicAllowlist(root, {
    ...options,
    config,
    repositories: options.repositories
  });
  const errors = [...allowlist.errors];
  const repositories = [];
  const totals = emptyCounts();

  for (const repo of allowlist.repositories) {
    const repoRoot = resolve(root, repo.sourcePath);
    const counts = emptyCounts();
    const details = [];
    let scannedFiles = 0;
    for (const file of repo.selected) {
      if (!TEXT_EXTENSIONS.has(extname(file).toLowerCase())) continue;
      const path = join(repoRoot, file);
      if (!existsSync(path)) {
        errors.push(`${repo.name}: selected file is missing from working tree`);
        continue;
      }
      const text = readFileSync(path, "utf8");
      scannedFiles += 1;
      for (const rule of RULES) {
        if (!rule.pattern.test(text)) continue;
        counts[rule.category] += 1;
        details.push({ file, rule: rule.id });
      }
    }
    for (const category of Object.keys(totals)) totals[category] += counts[category];
    repositories.push({
      name: repo.name,
      commit: repo.commit,
      selectedFiles: repo.selected.length,
      scannedFiles,
      counts,
      details
    });
  }

  return { errors, repositories, totals };
}

export function publicReport(result) {
  return {
    schemaVersion: 1,
    kind: "public-content-safety-report",
    generatedAt: new Date().toISOString(),
    status: result.errors.length === 0 && Object.values(result.totals).every(count => count === 0) ? "passed" : "failed",
    totals: result.totals,
    repositories: result.repositories.map(repo => ({
      name: repo.name,
      commit: repo.commit,
      selectedFiles: repo.selectedFiles,
      scannedFiles: repo.scannedFiles,
      counts: repo.counts
    })),
    errors: result.errors
  };
}

function main() {
  const args = process.argv.slice(2);
  let root = DEFAULT_ROOT;
  let manifestPath = "scripts/public-allowlist.json";
  let reportPath = "";
  const repositories = [];
  for (let index = 0; index < args.length; index += 1) {
    const flag = args[index];
    if (flag === "--root") root = resolve(args[++index] ?? "");
    else if (flag === "--manifest") manifestPath = args[++index] ?? "";
    else if (flag === "--repo") repositories.push(args[++index] ?? "");
    else if (flag === "--report") reportPath = args[++index] ?? "";
    else {
      console.error(`未知参数：${flag}`);
      process.exitCode = 2;
      return;
    }
  }

  try {
    const result = checkPublicContent(root, {
      manifestPath,
      repositories: repositories.length > 0 ? repositories : undefined
    });
    const report = publicReport(result);
    if (reportPath) {
      const output = resolve(root, reportPath);
      writeFileSync(output, `${JSON.stringify(report, null, 2)}\n`);
      console.log(`[PUBLIC-CONTENT] 报告：${output}`);
    }
    for (const error of result.errors) console.error(`[PUBLIC-CONTENT-RED] ${error}`);
    for (const repo of result.repositories) {
      console.log(`[PUBLIC-CONTENT] ${repo.name} @ ${repo.commit.slice(0, 7)}：扫描 ${repo.scannedFiles}/${repo.selectedFiles} 文件，credential-format=${repo.counts["credential-format"]}，internal-path=${repo.counts["internal-path"]}`);
    }
    console.log(`[PUBLIC-CONTENT] credential-format findings: ${result.totals["credential-format"]}`);
    console.log(`[PUBLIC-CONTENT] internal-path findings: ${result.totals["internal-path"]}`);
    if (report.status !== "passed") {
      console.error("公开内容安全门禁失败。");
      process.exitCode = 1;
      return;
    }
    console.log("公开内容安全门禁通过。");
  } catch (error) {
    console.error(`[PUBLIC-CONTENT-RED] ${error.message}`);
    process.exitCode = 1;
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();
