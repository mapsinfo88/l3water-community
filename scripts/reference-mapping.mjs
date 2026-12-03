 import {
  existsSync,
  mkdirSync,
  readFileSync,
  renameSync,
  rmSync,
  writeFileSync
} from "node:fs";
import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { dirname, join, resolve } from "node:path";

const root = resolve(import.meta.dirname, "..");
const fixture = join(root, "examples", "reference-mapping");
const args = process.argv.slice(2);
const command = args.shift();

function usage() {
  console.log(`L3 reference mapping CLI

Commands:
  check
    Validate the shipped fixture files and expected JSON.
  test [--offline]
    Run the real validate/preview/execute/activate/rollback closure test.
    Uses H2 by default; set L3_REFERENCE_DB_URL/USER/PWD for an isolated MySQL database.
  publish --dir <mapping-dir> --file <mapping.yaml> --id <id> --version <n> --release <release-id> [--published-by <name>] [--expected-active-version <n>]
    Copy an immutable payload and atomically replace active.json.
  rollback --dir <mapping-dir> --id <id> --version <n> --release <release-id> [--published-by <name>] [--expected-active-version <n>]
    Point active.json at an existing immutable payload with action ROLLBACK.

The CLI manages release files only. The service still validates and compiles the
mapping before activation, and keeps the last-good runtime when loading fails.`);
}

function fail(message) {
  console.error(`[reference-mapping] ${message}`);
  process.exit(1);
}

function option(name, required = true) {
  const index = args.indexOf(`--${name}`);
  const value = index === -1 ? undefined : args[index + 1];
  if (required && (!value || value.startsWith("--"))) {
    fail(`缺少 --${name}`);
  }
  return value;
}

function safeId(value, label) {
  if (!/^[A-Za-z0-9_-]{1,64}$/.test(value)) {
    fail(`${label} 只允许字母、数字、下划线和连字符，长度 1~64`);
  }
  return value;
}

function positiveInt(value, label) {
  const number = Number(value);
  if (!Number.isInteger(number) || number <= 0) {
    fail(`${label} 必须为正整数`);
  }
  return number;
}

function nonNegativeInt(value, label) {
  const number = Number(value);
  if (!Number.isInteger(number) || number < 0) {
    fail(`${label} 必须为非负整数`);
  }
  return number;
}

function sha256(text) {
  return createHash("sha256").update(text).digest("hex");
}

const POINTER_KEYS = [
  "mappingId",
  "version",
  "sha256",
  "releaseId",
  "action",
  "publishedAt",
  "publishedBy",
  "expectedActiveVersion",
  "state"
].sort();

function pointerPath(mappingDir, id) {
  return join(mappingDir, ".releases", id, "active.json");
}

function currentVersion(mappingDir, id) {
  const pointer = pointerPath(mappingDir, id);
  if (!existsSync(pointer)) return 0;
  let parsed;
  try {
    parsed = JSON.parse(readFileSync(pointer, "utf8"));
  } catch {
    fail(`活动指针已损坏，拒绝覆盖：${pointer}`);
  }
  const keys = parsed && typeof parsed === "object" && !Array.isArray(parsed)
    ? Object.keys(parsed).sort()
    : [];
  if (JSON.stringify(keys) !== JSON.stringify(POINTER_KEYS)
      || parsed.mappingId !== id
      || !Number.isInteger(parsed.version) || parsed.version < 0
      || typeof parsed.sha256 !== "string" || !/^[a-f0-9]{64}$/.test(parsed.sha256)
      || typeof parsed.releaseId !== "string" || !/^[A-Za-z0-9_-]{1,64}$/.test(parsed.releaseId)
      || !["PUBLISH", "ROLLBACK"].includes(parsed.action)
      || typeof parsed.publishedAt !== "string" || Number.isNaN(Date.parse(parsed.publishedAt))
      || typeof parsed.publishedBy !== "string" || !parsed.publishedBy.trim()
      || !Number.isInteger(parsed.expectedActiveVersion) || parsed.expectedActiveVersion < 0
      || parsed.state !== "COMMITTED") {
    fail(`活动指针结构非法，拒绝覆盖：${pointer}`);
  }
  return parsed.version;
}

function atomicWrite(file, text) {
  mkdirSync(dirname(file), { recursive: true });
  const temp = `${file}.${process.pid}.tmp`;
  writeFileSync(temp, text, "utf8");
  try {
    renameSync(temp, file);
  } finally {
    rmSync(temp, { force: true });
  }
}

function writePointer(mappingDir, id, version, releaseId, action, publishedBy, expected) {
  const payload = join(mappingDir, ".releases", id, `${releaseId}.yaml`);
  if (!existsSync(payload)) {
    fail(`回退载荷不存在：${payload}`);
  }
  const activeVersion = currentVersion(mappingDir, id);
  if (expected !== undefined && expected !== activeVersion) {
    fail(`expectedActiveVersion=${expected} 与当前 ${activeVersion} 不一致`);
  }
  const pointer = {
    mappingId: id,
    version,
    sha256: sha256(readFileSync(payload, "utf8")),
    releaseId,
    action,
    publishedAt: new Date().toISOString(),
    publishedBy,
    expectedActiveVersion: activeVersion,
    state: "COMMITTED"
  };
  atomicWrite(pointerPath(mappingDir, id), `${JSON.stringify(pointer, null, 2)}\n`);
  console.log(`[reference-mapping] ${action} ${id}@${releaseId} version=${version}`);
}

function check() {
  const required = [
    "README.md",
    "schema.sql",
    "seed.sql",
    "mapping-v1.yaml",
    "mapping-v2.yaml",
    "expected-v1.json",
    "expected-v2.json",
    "invalid/unknown-field.yaml",
    "invalid/type-error.yaml",
    "invalid/corrupt.yaml"
  ];
  for (const file of required) {
    if (!existsSync(join(fixture, file))) fail(`缺少夹具文件 ${file}`);
  }
  for (const version of [1, 2]) {
    const expected = JSON.parse(readFileSync(join(fixture, `expected-v${version}.json`), "utf8"));
    if (expected.mappingId !== "orchard-work-order" || expected.version !== version
        || expected.dataList?.length !== 3 || expected.total !== 3) {
      fail(`expected-v${version}.json 与夹具声明不一致`);
    }
  }
  console.log("[reference-mapping] 夹具结构检查通过");
}

function test() {
  const mavenHome = process.env.MAVEN_HOME;
  const mvn = process.env.MVN
    || (mavenHome ? join(mavenHome, "bin", process.platform === "win32" ? "mvn.cmd" : "mvn") : null)
    || (process.platform === "win32" ? "mvn.cmd" : "mvn");
  const mvnArgs = [
    "-Pcommunity",
    "-pl", "dispatch-service",
    "-am",
    "-Dtest=ReferenceMappingClosureTest",
    "-Dsurefire.failIfNoSpecifiedTests=false",
    "test"
  ];
  if (args.includes("--offline")) mvnArgs.unshift("-o");
  const result = process.platform === "win32"
    ? spawnSync(`"${mvn}" ${mvnArgs.join(" ")}`, [],
        { cwd: root, stdio: "inherit", shell: true })
    : spawnSync(mvn, mvnArgs, { cwd: root, stdio: "inherit" });
  if (result.error) fail(`无法启动 Maven：${result.error.message}`);
  process.exit(result.status ?? 1);
}

if (!command || command === "help" || command === "--help") {
  usage();
  process.exit(0);
}

if (command === "check") {
  check();
  process.exit(0);
}
if (command === "test") {
  test();
}

if (command === "publish" || command === "rollback") {
  const mappingDir = resolve(option("dir"));
  const id = safeId(option("id"), "mapping id");
  const version = positiveInt(option("version"), "version");
  const releaseId = safeId(option("release"), "release id");
  const publishedBy = option("published-by", false)
    || process.env.L3_MAPPING_PUBLISHER
    || "reference-cli";
  const expectedRaw = option("expected-active-version", false);
  const expected = expectedRaw === undefined
    ? undefined
    : nonNegativeInt(expectedRaw, "expectedActiveVersion");

  if (command === "publish") {
    const source = resolve(option("file"));
    if (!existsSync(source)) fail(`映射文件不存在：${source}`);
    const payload = join(mappingDir, ".releases", id, `${releaseId}.yaml`);
    const yaml = readFileSync(source, "utf8");
    if (existsSync(payload) && readFileSync(payload, "utf8") !== yaml) {
      fail(`不可变载荷已存在且内容不同：${payload}`);
    }
    mkdirSync(dirname(payload), { recursive: true });
    if (!existsSync(payload)) writeFileSync(payload, yaml, "utf8");
    writePointer(mappingDir, id, version, releaseId, "PUBLISH", publishedBy, expected);
  } else {
    writePointer(mappingDir, id, version, releaseId, "ROLLBACK", publishedBy, expected);
  }
  process.exit(0);
}

fail(`未知命令：${command}`);
