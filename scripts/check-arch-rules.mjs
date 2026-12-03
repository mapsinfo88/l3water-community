  
import { readFileSync, writeFileSync, existsSync } from "node:fs";
import { join, resolve, basename } from "node:path";
import { countMatches, walk } from "./lib-scan.mjs";

const ROOT = resolve(import.meta.dirname, "..");
const BASELINE_FILE = join(import.meta.dirname, "arch-rules-baseline.json");

 const BOILERPLATE = [
  "CodeEnvelope.java",
  "SecurityConfig.java",
  "BearerAuthFilter.java",
  "WebConfig.java",
  "AuthzConfig.java",
  "DbRevocationStore.java",
  "BusinessExceptionHandler.java",
];

 const LEGACY_COLUMNS = [
  "Event_ID",
  "Is_Reg",
  "Event_Des",
  "User_Telphone",
  "Create_Time",
  "Leak_Plan_ID",
  "Task_Status",
  "Is_Submit",
  "v_scada",
];

const UNTYPED_MAP = /Map<String,\s*Object>|List<Map<String/g;

 const ACT_TABLE = /act_[a-z]{2,}/g;
 const ACT_ADAPTER_PATH = /[\\/](?:l3-act[\\/]src[\\/]main|bpmadapter[\\/]act)[\\/]/;

 const R6_EXEMPT = [/[\\/]connector[\\/]legacy[\\/]LegacyBpmTrace\.java$/];

function measure() {
  const javaFiles = walk(ROOT, [".java"]);
  const controllers = javaFiles.filter(f => basename(f).endsWith("Controller.java"));

  const r1 = countMatches(controllers, UNTYPED_MAP);

  const r2 = {};
  let r2Total = 0;
  for (const name of BOILERPLATE) {
    const n = javaFiles.filter(f => basename(f) === name).length;
    r2[name] = n;
    r2Total += n;
  }

  const legacyRe = new RegExp(LEGACY_COLUMNS.join("|"), "g");
  const r3 = countMatches(controllers, legacyRe);

   const adapterPath = /[\\/]bpm-adapter-service[\\/]/;
  const outsideBpmAdapter = javaFiles.filter(
    f => !adapterPath.test(f) && !ACT_ADAPTER_PATH.test(f) && !R6_EXEMPT.some(re => re.test(f))
  );
  const inBpmAdapter = javaFiles.filter(f => adapterPath.test(f) && !ACT_ADAPTER_PATH.test(f));
  const r5 = countMatches(inBpmAdapter, ACT_TABLE);
   const r6 = countMatches(outsideBpmAdapter, ACT_TABLE);

  return {
    measuredAt: new Date().toISOString().slice(0, 10),
    controllers: controllers.length,
    r1_untypedMapInController: r1,
    r2_boilerplateTotal: r2Total,
    r2_boilerplate: r2,
    r3_legacyColumnInController: r3,
    r5_actRefsInBpmAdapter: r5,
    r6_actRefsCrossService: r6,
  };
}

const RULES = [
  {
    id: "R1",
    name: "新增接口禁止返回无类型 Map",
    key: "r1_untypedMapInController",
    hint: "新接口请定义 record/DTO；存量 648 处按域逐步还",
  },
  {
    id: "R2",
    name: "禁止复制样板类",
    key: "r2_boilerplateTotal",
    hint: "新模块从 l3-core-starter 继承，不要再复制第 14 份 CodeEnvelope",
  },
  {
    id: "R3",
    name: "新增 SQL 禁止散落在 Controller",
    key: "r3_legacyColumnInController",
    hint: "SQL 只允许在 Jdbc*Query / Connector / mapping 里；Controller 只做 wire 编排",
  },
  {
    id: "R5",
    name: "act_* 只允许出现在适配层",
    key: "r5_actRefsInBpmAdapter",
    hint: "bpm-adapter 内的 act_* 必须为 0：走 com.l3water.bpmadapter.act（方案 §11.10）",
  },
  {
    id: "R6",
    name: "跨服务 act_* 联查不新增",
    key: "r6_actRefsCrossService",
    hint: "其它服务读 act_* 属已知欠账（跨域联查）；新增请走 bpm-adapter 接口，不要直连引擎表",
  },
];

const args = process.argv.slice(2);
const now = measure();

if (args.includes("--update-baseline")) {
  if (existsSync(BASELINE_FILE)) {
    const old = JSON.parse(readFileSync(BASELINE_FILE, "utf8"));
     const problems = [];
    for (const r of RULES) {
      if (now[r.key] > old[r.key]) {
        problems.push(`  ${r.id} ${old[r.key]} → ${now[r.key]}（上调被拒绝）`);
      }
    }
    if (problems.length) {
      console.error("拒绝更新基线：以下指标比旧基线更高，红线不允许放宽。");
      console.error(problems.join("\n"));
      console.error("请先修掉新增违例，再更新基线。");
      process.exit(1);
    }
  }
  writeFileSync(BASELINE_FILE, JSON.stringify(now, null, 2) + "\n", "utf8");
  console.log(`红线基线已更新（只降不升）: ${BASELINE_FILE}`);
  process.exit(0);
}

if (!existsSync(BASELINE_FILE)) {
  writeFileSync(BASELINE_FILE, JSON.stringify(now, null, 2) + "\n", "utf8");
  console.log(`未找到基线，已用当前值生成: ${BASELINE_FILE}`);
  process.exit(0);
}

const base = JSON.parse(readFileSync(BASELINE_FILE, "utf8"));
const results = RULES.map(r => {
  const b = base[r.key];
  const n = now[r.key];
  return { ...r, base: b, now: n, delta: n - b, pass: n <= b };
});

if (args.includes("--json")) {
  console.log(JSON.stringify({ baselineDate: base.measuredAt, measuredAt: now.measuredAt, results }, null, 2));
  process.exit(results.every(r => r.pass) ? 0 : 1);
}

const pad = (s, n) => String(s).padEnd(n, " ");
console.log("");
console.log("L3 架构三红线校验  " + now.measuredAt + "  基线 " + base.measuredAt);
console.log("─".repeat(74));
console.log(pad("规则", 34) + pad("基线", 9) + pad("当前", 9) + "结果");
console.log("─".repeat(74));
for (const r of results) {
  const delta = r.delta === 0 ? "±0" : r.delta > 0 ? `+${r.delta}` : `${r.delta}`;
  console.log(
    pad(`${r.id} ${r.name}`, 34) +
      pad(r.base, 9) +
      pad(`${r.now} (${delta})`, 9) +
      (r.pass ? "PASS" : "FAIL")
  );
  if (!r.pass) console.log("     ↳ " + r.hint);
}
console.log("─".repeat(74));

const failed = results.filter(r => !r.pass);
if (failed.length === 0) {
  console.log(`全部通过。Controller ${now.controllers} 个，架构债未增长。`);
  console.log("");
  process.exit(0);
}
console.log(`${failed.length} 条红线被突破 —— 新代码正在按老模式写作，架构债在增长。`);
console.log("修法：把新增的无类型 Map 换成 record；样板类改为从 starter 继承；");
console.log("      SQL 移到 Jdbc*Query 或 connector。修完再提交。");
console.log("");
process.exit(1);
