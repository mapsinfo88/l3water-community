 import { writeFileSync, mkdirSync } from "node:fs";
import { join } from "node:path";

  const ROOT = new URL("..", import.meta.url).pathname.replace(/^\/([A-Z]:)/, "$1");
const OUT = join(ROOT, "db-backup", "l3-demo-0.1.0-m0.sql");
const DB = process.env.L3_DEMO_DB_NAME || "sjspipe";
if (!/^[A-Za-z0-9_]+$/.test(DB)) {
  throw new Error("L3_DEMO_DB_NAME 只能包含字母、数字和下划线");
}
mkdirSync(join(ROOT, "db-backup"), { recursive: true });

const L = [];
L.push(`-- L3 demo 数据备份 · l3-demo-0.1.0-m0`);
L.push(`-- 与源码版本成对发布（见 DEPLOY.md 开头声明）；表名/列名与 mappings/demo-*.yaml 一致。`);
L.push(`-- 边界：仅 12 张核心表、仅主键索引、数据全虚构——真实结构与业务数据是私有资产，`);
L.push(`--       本备份不携带（见 docs/开源尺度与商业保护-2026-11-25.md §3.2）。`);
L.push(`-- 恢复前设置与自检见 DEPLOY.md §4。`);
L.push(``);

 for (const db of [DB]) {
  L.push(`CREATE DATABASE IF NOT EXISTS \`${db}\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`);
}
L.push(`USE \`${DB}\`;`);
L.push(``);

 function table(name, cols, pk) {
  L.push(`DROP TABLE IF EXISTS \`${name}\`;`);
  L.push(`CREATE TABLE \`${name}\` (`);
  L.push(cols.map(c => `  ${c}`).join(",\n") + ",\n" + `  PRIMARY KEY (${pk})`);
  L.push(`) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='${name}（demo 虚构数据）';`);
  L.push(``);
}

const V = s => `'${String(s).replace(/'/g, "''")}'`;

 table("sys_user", [
  "`ID` VARCHAR(64) NOT NULL COMMENT '主键'",
  "`USERNAME` VARCHAR(64) NOT NULL COMMENT '登录名'",
  "`REALNAME` VARCHAR(64) DEFAULT NULL COMMENT '姓名（姓名本身是演示值，非真实人员）'",
  "`PASSWORD` VARCHAR(128) NOT NULL COMMENT '{plain} 前缀=存量明文，首登自动升 PBKDF2'",
  "`STATUS` CHAR(1) DEFAULT '1' COMMENT '1=启用'",
  "`PWD_UPDATED_AT` DATETIME DEFAULT NULL COMMENT '口令更新时间（到期检查用）'"
], "`ID`");

table("sys_token_revoke", [
  "`jti` VARCHAR(64) NOT NULL COMMENT 'JWT id'",
  "`revoked_at` BIGINT NOT NULL COMMENT '吊销时间戳'",
  "`expires_at` BIGINT NOT NULL COMMENT '过期时间戳'"
], "`jti`");

L.push(`-- 演示管理员：{plain}Demo@2026 首登成功后自动升级为 pbkdf2 串并写回（既定安全行为）。`);
L.push(`INSERT INTO sys_user (ID, USERNAME, REALNAME, PASSWORD, STATUS, PWD_UPDATED_AT)`);
L.push(`VALUES ('demo-admin-0001', 'admin', '演示管理员', '{plain}Demo@2026', '1', NOW());`);
L.push(``);

 table("demo_event", [
  "`Demo_ID` VARCHAR(64) NOT NULL",
  "`Demo_Source` VARCHAR(64) DEFAULT NULL",
  "`Demo_Des` VARCHAR(500) DEFAULT NULL",
  "`Demo_Addr` VARCHAR(255) DEFAULT NULL",
  "`Demo_Level` VARCHAR(16) DEFAULT NULL",
  "`Demo_Reg_Time` DATETIME DEFAULT NULL",
  "`Demo_Is_Reg` INT DEFAULT NULL COMMENT '1=已立案 2=已派单 0=待立案 -1=不予立案'",
  "`Demo_Addr_X` DECIMAL(12,8) DEFAULT NULL",
  "`Demo_Addr_Y` DECIMAL(12,8) DEFAULT NULL",
  "`Demo_Batch` VARCHAR(64) DEFAULT NULL",
  "`Demo_Create_Time` DATETIME DEFAULT NULL",
  "`Demo_User_Tel` VARCHAR(32) DEFAULT NULL",
  "`Demo_Video` VARCHAR(255) DEFAULT NULL",
  "`Demo_Image` VARCHAR(255) DEFAULT NULL",
  "`Demo_Reason` VARCHAR(255) DEFAULT NULL",
  "`Demo_Limit_Time` DATETIME DEFAULT NULL",
  "`Demo_Send_Time` DATETIME DEFAULT NULL"
], "`Demo_ID`");

table("demo_event_ref", [
  "`Demo_Ref_ID` VARCHAR(64) NOT NULL COMMENT '事件主键引用'",
  "`Demo_User_ID` VARCHAR(64) DEFAULT NULL COMMENT '报案人（sys_user.ID）'"
], "`Demo_Ref_ID`");

L.push(`-- 三条演示事件：覆盖三种状态（排序分支演示用），时间刻意同毫秒不同主键。`);
L.push(`INSERT INTO demo_event (Demo_ID, Demo_Source, Demo_Des, Demo_Addr, Demo_Level, Demo_Reg_Time, Demo_Is_Reg, Demo_Addr_X, Demo_Addr_Y, Demo_Create_Time, Demo_User_Tel, Demo_Send_Time) VALUES`);
L.push(`('E-0001', 'SRC-A', ${V("demo 管网压力异常上报（演示数据）")}, ${V("demo 市解放路 1 号")}, '1', '2026-11-20 09:00:00', 1, 116.397128, 39.916527, '2026-11-20 08:30:00', '13800000000', '2026-11-20 10:00:00'),`);
L.push(`('E-0002', 'SRC-B', ${V("demo 表井冒水（演示数据）")}, ${V("demo 市建设路 2 号")}, '2', '2026-11-21 09:00:00', 0, 116.398000, 39.917000, '2026-11-21 08:30:00', '13800000001', NULL),`);
L.push(`('E-0003', 'SRC-A', ${V("demo 消防栓漏水（演示数据）")}, ${V("demo 市人民路 3 号")}, '1', '2026-11-22 09:00:00', 2, 116.399000, 39.918000, '2026-11-22 08:30:00', '13800000002', '2026-11-22 11:00:00');`);
L.push(`INSERT INTO demo_event_ref (Demo_Ref_ID, Demo_User_ID) VALUES ('E-0001', 'demo-admin-0001');`);
L.push(``);

  const workCols = (pk, addr) => [
  `\`${pk}\` VARCHAR(64) NOT NULL`,
  "`Demo_Addr` VARCHAR(255) DEFAULT NULL".replace("Demo_Addr", addr === "Demo_Addr" ? "Demo_Addr" : addr),
  "`Demo_State` VARCHAR(16) DEFAULT NULL COMMENT '1=待处理 2=处理中 3=已完成 -1=退单'",
  "`Demo_Send_Time` DATETIME DEFAULT NULL",
  "`Demo_Code` VARCHAR(64) DEFAULT NULL COMMENT '工单单号'",
  "`Demo_Operator` VARCHAR(64) DEFAULT NULL COMMENT '接单人（sys_user.ID）'",
  "`Demo_Batch` VARCHAR(64) DEFAULT NULL",
  "`Demo_Name` VARCHAR(128) DEFAULT NULL",
  "`Demo_Create_Time` DATETIME DEFAULT NULL",
  "`Demo_Finish_Time` DATETIME DEFAULT NULL"
];
const workDomains = [
  ["demo_work_leak", "Demo_Leak_ID", "Demo_Addr"],
  ["demo_work_equip", "Demo_Form_ID", "Demo_Addr"],
  ["demo_work_repair", "Demo_Repair_ID", "Demo_Addr"],
  ["demo_work_water", "Demo_Water_ID", "Demo_Addr"],
  ["demo_work_locate", "Demo_Loc_ID", "Demo_Loc_Addr"],
  ["demo_work_supply", "Demo_Supply_ID", "Demo_Addr"]
];
for (const [t, pk, addr] of workDomains) table(t, workCols(pk, addr), `\`${pk}\``);

L.push(`-- 测漏域两条演示工单（覆盖状态与接单人子查询）。`);
L.push(`INSERT INTO demo_work_leak (Demo_Leak_ID, Demo_Addr, Demo_State, Demo_Send_Time, Demo_Code, Demo_Operator, Demo_Batch, Demo_Name, Demo_Create_Time) VALUES`);
L.push(`('W-0001', ${V("demo 市解放路 1 号")}, '2', '2026-11-20 10:00:00', 'DOC-2026-001', 'demo-admin-0001', 'B-0001', ${V("demo 测漏工单一")}, '2026-11-20 09:30:00'),`);
L.push(`('W-0002', ${V("demo 市人民路 3 号")}, '3', '2026-11-22 11:00:00', 'DOC-2026-002', 'demo-admin-0001', 'B-0002', ${V("demo 测漏工单二")}, '2026-11-22 09:30:00');`);
L.push(``);

  table("attachment", [
  "`Id` VARCHAR(64) NOT NULL",
  "`Batch_Num` VARCHAR(64) DEFAULT NULL",
  "`File_Name` VARCHAR(255) DEFAULT NULL",
  "`File_Suffixes` VARCHAR(16) DEFAULT NULL",
  "`Path` VARCHAR(255) DEFAULT NULL",
  "`From_User` VARCHAR(64) DEFAULT NULL",
  "`Create_Time` DATETIME DEFAULT NULL"
], "`Id`");

table("demo_cut_reason", [
  "`Demo_Cut_ID` VARCHAR(64) NOT NULL",
  "`Demo_Cut_Reason` VARCHAR(255) DEFAULT NULL"
], "`Demo_Cut_ID`");

L.push(`INSERT INTO attachment (Id, Batch_Num, File_Name, File_Suffixes, Path, From_User, Create_Time)`);
L.push(`VALUES ('A-0001', 'B-0001', ${V("demo 现场照片.jpg")}, 'jpg', ${V("/demo/attach/A-0001.jpg")}, 'demo-admin-0001', '2026-11-20 10:05:00');`);
L.push(``);

L.push(`-- 恢复后自检（DEPLOY.md §4.3）：`);
L.push(`--   SELECT COUNT(*) FROM sys_user;        -- 1（admin）`);
L.push(`--   SELECT COUNT(*) FROM demo_event;      -- 3`);
L.push(`--   SELECT COUNT(*) FROM demo_work_leak;  -- 2`);
L.push(``);

writeFileSync(OUT, L.join("\n") + "\n");
console.log(`[T4.1] demo 备份已生成：${OUT}`);
console.log(`[T4.1] 12 张表（2 系统自建原名 + 9 业务 demo_* + 1 运行时 attachment 契约）、纯主键索引、种子全虚构。`);
console.log(`[T4.1] 注意：本生成器只生成 SQL；真实恢复结果以 C4 独立验收证据为准。`);
