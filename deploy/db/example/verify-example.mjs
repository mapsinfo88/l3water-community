  import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const read = (f) => (fs.existsSync(path.join(here, f)) ? fs.readFileSync(path.join(here, f), "utf8") : null);

const required = ["00-create-databases.sql", "generate-schema.mjs", "90-seed-demo.sql", "README.md"];
const problems = [];
for (const f of required) {
  if (read(f) === null) problems.push(`缺少文件：${f}`);
}

const ddl = read("00-create-databases.sql") || "";
for (const db of ["sjspipe", "productdata", "sde"]) {
  if (!new RegExp(`CREATE\\s+DATABASE\\s+IF\\s+NOT\\s+EXISTS\\s+${db}`, "i").test(ddl)) {
    problems.push(`00 建库脚本缺少 ${db}`);
  }
}

const seed = read("90-seed-demo.sql") || "";
if (!/CREATE\s+TABLE\s+IF\s+NOT\s+EXISTS\s+sys_token_revoke/i.test(seed)) {
  problems.push("90 种子缺少 sys_token_revoke 硬前置");
}
if (!/INSERT\s+INTO\s+sys_user/i.test(seed)) problems.push("90 种子缺少 admin 账号");
if (/1[3-9]\d{9}/.test(seed) || /\d{17}[\dXx]/.test(seed)) {
  problems.push("90 种子疑似含真实手机号或身份证号 — 必须重造");
}

for (const f of ["01-schema-sjspipe.sql", "03-schema-productdata.sql", "05-schema-sde.sql"]) {
  const body = read(f);
  if (body === null) {
    console.log(`[INFO] ${f} 尚未生成（需在真库环境跑 generate-schema.mjs）`);
  } else {
    const n = (body.match(/CREATE\s+TABLE/gi) || []).length;
    console.log(`[INFO] ${f} 已生成，含 ${n} 张表`);
    if (n === 0) problems.push(`${f} 里没有 CREATE TABLE`);
  }
}

if (problems.length) {
  console.error("[FAIL] db/example 骨架自检未通过：");
  for (const p of problems) console.error(`  - ${p}`);
  process.exit(1);
}
console.log("[OK] db/example 骨架完整（4 个必备文件 + 三库 + 鉴权前置 + 重造种子）");
console.log("[提醒] 静态自检不等于容器实测；M3 仍需在有 Docker 的机器上验收。");
