  import { spawnSync } from "node:child_process";
import path from "node:path";
import fs from "node:fs";

const DEFAULT_TABLES = [
   "sys_user", "sys_menu", "sys_privs_menu", "sys_group", "sys_group_member",
  "sys_role", "sys_role_member", "sys_dept", "sys_post", "sys_user_post",
  "sys_user_agent", "sys_user_agent_version", "sys_token_revoke", "sys_config",
  "sys_login_log", "sys_operation_log", "sys_login_attempt", "sys_online_session",
   "event", "event_report_ref", "event_audit", "attachment", "cutwaterreason",
   "work_leak", "work_equip", "work_illrunwater", "work_watersupply",
  "work_repair", "work_location", "work_flow_compensation",
  "leak_flow_compensation", "routing_flow_compensation",
   "act_ru_task", "act_ru_execution", "act_ru_identitylink", "act_ru_variable",
  "act_hi_procinst", "act_hi_taskinst", "act_hi_actinst", "act_hi_comment",
  "act_hi_identitylink", "act_re_procdef",
  "bpm_definition", "bpm_definition_version", "bpm_def_type",
  "bpm_definition_binding", "bpm_task_sign", "bpm_task_agentlog",
  "bpm_version_deploy_log", "bpm_eform_set",
   "task_timeout_lock", "task_timeout_ledger", "routing_xy", "gis_valve_plan"
];

function arg(name, fallback) {
  const i = process.argv.indexOf(`--${name}`);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : fallback;
}
function fail(msg) {
  console.error(`[ERROR] ${msg}`);
  process.exit(1);
}

const host = arg("host", "127.0.0.1");
const port = arg("port", "3306");
const user = arg("user", "root");
const db = arg("db", "sjspipe");
const out = arg("out", "01-schema-sjspipe.sql");
const tablesRaw = arg("tables", "");
const tables = tablesRaw ? tablesRaw.split(",").map((s) => s.trim()).filter(Boolean) : DEFAULT_TABLES;

if (!/^[A-Za-z0-9_]+\.sql$/.test(path.basename(out))) {
  fail("--out 必须是本目录下的 .sql 文件名（不接受路径）");
}
if (!process.env.MYSQL_PWD) {
  fail("请设置 MYSQL_PWD 环境变量（口令不要写在命令行）");
}

const dumpArgs = [
  `--host=${host}`, `--port=${port}`, `--user=${user}`,
  "--no-data=true", "--skip-add-drop-table", "--skip-comments",
  "--skip-set-charset", "--compact",
  db, ...tables
];
console.log(`[INFO] mysqldump --no-data ${db}，共 ${tables.length} 张表；口令来自 MYSQL_PWD`);
const r = spawnSync("mysqldump", dumpArgs, { encoding: "utf8", maxBuffer: 64 * 1024 * 1024 });
if (r.error) fail(`mysqldump 无法执行：${r.error.message}`);
if (r.status !== 0) fail(`mysqldump 退出码 ${r.status}：${(r.stderr || "").slice(0, 500)}`);

const body = r.stdout || "";
if (!/CREATE TABLE/i.test(body)) fail("导出结果里没有 CREATE TABLE，请检查库名/表名/权限");

const header = [
  "-- ============================================================================",
  `-- L3 demo 示例库结构 · ${db} · 由 generate-schema.mjs 从真实库导出`,
  `-- 生成时间：${new Date().toISOString()}`,
  `-- 表数：${tables.length}（只结构，无数据；业务数据请手动重造）`,
  "-- 边界：demo 最小集，不等于 209 表全量 schema（全量在私有仓）",
  "-- ============================================================================",
  "",
  `USE \`${db}\`;`,
  ""
].join("\n");

const target = path.join(process.cwd(), path.basename(out));
fs.writeFileSync(target, header + body, "utf8");
console.log(`[OK] 已写入 ${target}（${(header + body).length} 字节）`);
console.log("[提醒] 导出结果只含结构；请用脱敏后的重造数据填 90-seed-demo.sql");
