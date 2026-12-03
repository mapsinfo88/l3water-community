 import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const MIGRATION_ROOT = join(ROOT, "db", "migration");
const VERSION_PATTERN = /^\d+\.\d+\.\d+(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?$/;
const DB_PATTERN = /^[A-Za-z0-9_]+$/;
const CHECKSUM_PATTERN = /^[a-f0-9]{64}$/;

function compareIdentifier(left, right) {
  const numericLeft = /^\d+$/.test(left);
  const numericRight = /^\d+$/.test(right);
  if (numericLeft && numericRight) return Number(left) - Number(right);
  if (numericLeft !== numericRight) return numericLeft ? -1 : 1;
  const leftParts = left.match(/\d+|\D+/g) ?? [];
  const rightParts = right.match(/\d+|\D+/g) ?? [];
  const length = Math.max(leftParts.length, rightParts.length);
  for (let index = 0; index < length; index += 1) {
    if (leftParts[index] === undefined) return -1;
    if (rightParts[index] === undefined) return 1;
    const a = leftParts[index];
    const b = rightParts[index];
    if (/^\d+$/.test(a) && /^\d+$/.test(b)) {
      const difference = Number(a) - Number(b);
      if (difference !== 0) return difference;
    } else if (a !== b) {
      return a < b ? -1 : 1;
    }
  }
  return 0;
}

export function compareVersions(left, right) {
  const parse = value => {
    const match = /^(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*))?$/.exec(value);
    if (!match) throw new Error(`非法版本号：${value}`);
    return { core: match.slice(1, 4).map(Number), pre: match[4]?.split(".") ?? null };
  };
  const a = parse(left);
  const b = parse(right);
  for (let index = 0; index < 3; index += 1) {
    if (a.core[index] !== b.core[index]) return a.core[index] - b.core[index];
  }
  if (!a.pre && b.pre) return 1;
  if (a.pre && !b.pre) return -1;
  if (!a.pre && !b.pre) return 0;
  const length = Math.max(a.pre.length, b.pre.length);
  for (let index = 0; index < length; index += 1) {
    if (a.pre[index] === undefined) return -1;
    if (b.pre[index] === undefined) return 1;
    const difference = compareIdentifier(a.pre[index], b.pre[index]);
    if (difference !== 0) return difference;
  }
  return 0;
}

export function sha256File(file) {
  return createHash("sha256").update(readFileSync(file)).digest("hex");
}

export function discoverReleases(root = MIGRATION_ROOT) {
  return readdirSync(root, { withFileTypes: true })
    .filter(entry => entry.isDirectory() && VERSION_PATTERN.test(entry.name))
    .map(entry => {
      const directory = join(root, entry.name);
      const scripts = readdirSync(directory)
        .map(file => /^V(\d+)__([A-Za-z0-9._-]+)\.sql$/.exec(file))
        .filter(Boolean)
        .map(match => ({
          file: match[0],
          relative: `${entry.name}/${match[0]}`,
          path: join(directory, match[0]),
          order: Number(match[1]),
          sha256: sha256File(join(directory, match[0]))
        }))
        .sort((left, right) => left.order - right.order || left.file.localeCompare(right.file));
      return {
        version: entry.name,
        directory,
        precheck: join(directory, "precheck.sql"),
        verify: join(directory, "verify.sql"),
        scripts
      };
    })
    .sort((left, right) => compareVersions(left.version, right.version));
}

export function planRelease(release, records) {
  const byScript = new Map();
  for (const record of records) {
    if (record.VERSION !== release.version) continue;
    if (byScript.has(record.SCRIPT)) throw new Error(`台账脚本重复：${release.version}/${record.SCRIPT}`);
    byScript.set(record.SCRIPT, record);
  }
  const known = new Set(release.scripts.map(script => script.relative));
  for (const script of byScript.keys()) {
    if (!known.has(script)) throw new Error(`台账包含未知脚本：${release.version}/${script}`);
  }
  const missing = [];
  for (const script of release.scripts) {
    const record = byScript.get(script.relative);
    if (!record) {
      missing.push(script.relative);
      continue;
    }
    if (!CHECKSUM_PATTERN.test(record.CHECKSUM ?? "") || record.CHECKSUM !== script.sha256) {
      throw new Error(`checksum 冲突：${release.version}/${script.file}，台账值与脚本文件不一致；已停止，未执行或覆盖任何脚本`);
    }
  }
  if (missing.length === 0) return { action: "skip", release };
  if (missing.length === release.scripts.length) return { action: "apply", release };
  throw new Error(`台账不完整：${release.version} 缺少 ${missing.join(", ")}；已停止，需人工核对`);
}

export function executeRelease({ release, records, runSqlFile, insertLedger, probeExisting = false }) {
  const plan = planRelease(release, records);
  if (plan.action === "skip") {
    runSqlFile(release.verify, `${release.version} verify`);
    return plan;
  }
  if (probeExisting) {
    try {
      runSqlFile(release.verify, `${release.version} verify-existing`);
      return { action: "skip-existing", release };
    } catch {
     }
  }
  runSqlFile(release.precheck, `${release.version} precheck`);
  for (const script of release.scripts) runSqlFile(script.path, `${release.version}/${script.file}`);
  runSqlFile(release.verify, `${release.version} verify`);
  for (const script of release.scripts) {
    insertLedger({ version: release.version, script: script.relative, checksum: script.sha256 });
  }
  return plan;
}

export function parseArgs(argv) {
  const [command, ...tokens] = argv;
  if (!["status", "apply"].includes(command)) throw new Error("命令必须是 status 或 apply");
  const options = { command, dryRun: false };
  const allowed = new Set(["db", "confirm-db", "to", "host", "port", "user", "mysql", "dry-run"]);
  for (let index = 0; index < tokens.length; index += 1) {
    const token = tokens[index];
    if (token === "--password") throw new Error("禁止通过命令行传入口令；请使用 MYSQL_PWD 环境变量");
    if (!token.startsWith("--")) throw new Error(`未知参数：${token}`);
    const name = token.slice(2);
    if (!allowed.has(name)) throw new Error(`未知参数：${token}`);
    if (name === "dry-run") {
      options.dryRun = true;
      continue;
    }
    const value = tokens[++index];
    if (!value || value.startsWith("--")) throw new Error(`缺少 --${name} 的值`);
    options[name] = value;
  }
  for (const name of ["db", "confirm-db", "user"]) {
    if (!options[name]) throw new Error(`缺少 --${name}`);
  }
  if (options.db !== options["confirm-db"]) throw new Error("--db 与 --confirm-db 必须完全一致");
  if (!DB_PATTERN.test(options.db)) throw new Error("--db 只允许字母、数字和下划线");
  if (options.command === "apply" && !options.to) throw new Error("apply 必须提供 --to");
  options.host ??= "127.0.0.1";
  options.port ??= "3306";
  if (!/^\d+$/.test(options.port) || Number(options.port) < 1 || Number(options.port) > 65535) {
    throw new Error("--port 必须是 1~65535");
  }
  options.mysql ??= process.env.L3_MYSQL_HOME ? join(process.env.L3_MYSQL_HOME, "bin", process.platform === "win32" ? "mysql.exe" : "mysql") : "mysql";
  return options;
}

function mysql(options, args, input) {
  const result = spawnSync(options.mysql, [
    "--protocol=TCP",
    `--host=${options.host}`,
    `--port=${options.port}`,
    `--user=${options.user}`,
    "--default-character-set=utf8mb4",
    "--batch",
    "--raw",
    "--skip-column-names",
    ...args,
    options.db
  ], {
    env: process.env,
    input,
    encoding: "utf8",
    maxBuffer: 16 * 1024 * 1024,
    windowsHide: true
  });
  if (result.status !== 0) {
    throw new Error(`MySQL 命令失败：${(result.stderr || result.stdout || "unknown").trim()}`);
  }
  return result.stdout.trim();
}

function query(options, sql) {
  return mysql(options, ["-e", sql]);
}

function runSqlFile(options, file, label) {
  if (!existsSync(file)) throw new Error(`迁移文件不存在：${file}`);
  mysql(options, [], readFileSync(file, "utf8"));
  console.log(`[migration] ${label} OK`);
}

function readLedger(options) {
  const exists = query(options, "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='l3_schema_version';") === "1";
  if (!exists) return { exists: false, records: [] };
  const output = query(options, "SELECT VERSION, SCRIPT, CHECKSUM FROM l3_schema_version ORDER BY VERSION, SCRIPT;");
  const records = output ? output.split(/\r?\n/).map(line => {
    const [VERSION, SCRIPT, CHECKSUM] = line.split("\t");
    return { VERSION, SCRIPT, CHECKSUM };
  }) : [];
  return { exists: true, records };
}

function insertLedger(options, entry) {
  if (!readLedger(options).exists) return;
  const existing = query(options, `SELECT CHECKSUM FROM l3_schema_version WHERE VERSION='${entry.version}' AND SCRIPT='${entry.script}';`);
  if (existing) {
    if (existing !== entry.checksum) throw new Error(`checksum 冲突：${entry.version}/${entry.script}；台账未覆盖`);
    return;
  }
  query(options, `INSERT INTO l3_schema_version (VERSION, SCRIPT, CHECKSUM, APPLIED_AT) VALUES ('${entry.version}', '${entry.script}', '${entry.checksum}', NOW());`);
  console.log(`[migration] ledger ${entry.version}/${entry.script} recorded`);
}

function selectedReleases(releases, target) {
  if (!target) return releases;
  if (!releases.some(release => release.version === target)) throw new Error(`目标迁移版本不存在：${target}`);
  return releases.filter(release => compareVersions(release.version, target) <= 0);
}

function status(options, releases) {
  const ledger = readLedger(options);
  const rows = releases.map(release => {
    try {
      return { version: release.version, ...planRelease(release, ledger.records) };
    } catch (error) {
      return { version: release.version, action: "blocked", reason: error.message };
    }
  });
  return { database: options.db, ledgerExists: ledger.exists, releases: rows.map(({ release, ...row }) => row) };
}

function apply(options, releases) {
  const ledger = readLedger(options);
  if (ledger.exists && ledger.records.length === 0) throw new Error("l3_schema_version 已存在但为空；停止自动迁移，需人工核对");
  const processed = [];
  const actions = [];
  for (const release of releases) {
    const currentLedger = readLedger(options);
    const plan = planRelease(release, currentLedger.records);
    if (options.dryRun) {
      actions.push({ version: release.version, action: plan.action, scripts: release.scripts.map(script => script.relative) });
      continue;
    }
    const result = executeRelease({
      release,
      records: currentLedger.records,
      runSqlFile: (file, label) => runSqlFile(options, file, label),
      insertLedger: entry => insertLedger(options, entry),
      probeExisting: true
    });
    processed.push(release);
    for (const item of processed) {
      for (const script of item.scripts) insertLedger(options, { version: item.version, script: script.relative, checksum: script.sha256 });
    }
    actions.push({ version: release.version, action: result.action, scripts: release.scripts.map(script => script.relative) });
  }
  return { database: options.db, dryRun: options.dryRun, actions, ledger: readLedger(options).records };
}

function usage() {
  console.log(`L3 migration CLI

Commands:
  status --db <schema> --confirm-db <schema> --user <user> [--host <host>] [--port <port>] [--mysql <path>]
  apply  --db <schema> --confirm-db <schema> --user <user> --to <release-id> [--dry-run]
          [--host <host>] [--port <port>] [--mysql <path>]

Credentials are read only from MYSQL_PWD. The CLI never accepts a password argument.
Already recorded scripts are verified and skipped; checksum conflicts stop before execution.`);
}

function main() {
  try {
    const options = parseArgs(process.argv.slice(2));
    if (!process.env.MYSQL_PWD) throw new Error("必须通过 MYSQL_PWD 环境变量提供口令");
    const releases = discoverReleases();
    for (const release of releases) {
      if (release.scripts.length === 0) throw new Error(`迁移目录没有 V<n>__change.sql：${release.version}`);
      if (!existsSync(release.precheck) || !existsSync(release.verify)) throw new Error(`迁移目录缺少 precheck/verify：${release.version}`);
    }
    const selected = selectedReleases(releases, options.to);
    const current = query(options, "SELECT DATABASE();");
    if (current !== options.db) throw new Error(`当前 schema 为 ${current || "空"}，与 --db 不一致`);
    const result = options.command === "status" ? status(options, selected) : apply(options, selected);
    console.log(JSON.stringify(result, null, 2));
  } catch (error) {
    console.error(`[migration] ${error.message}`);
    process.exitCode = 1;
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) main();
