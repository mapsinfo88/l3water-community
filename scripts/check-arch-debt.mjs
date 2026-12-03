  
import { readFileSync, writeFileSync, existsSync } from "node:fs";
import { basename, join, resolve } from "node:path";
import { countMatches, stripComments, walk } from "./lib-scan.mjs";

const ROOT = resolve(import.meta.dirname, "..");
const BASELINE_FILE = join(import.meta.dirname, "arch-debt-baseline.json");

const BOILERPLATE = [
  "CodeEnvelope.java",
  "SecurityConfig.java",
  "BearerAuthFilter.java",
  "WebConfig.java",
  "AuthzConfig.java",
  "DbRevocationStore.java",
  "BusinessExceptionHandler.java"
];

 const GAPS = [
  "DataSourceConnector",
  "EventConnector",
  "WorkflowHook",
  "FieldSchemaProvider",
  "AlgorithmProvider",
  "ReportProvider",
  "l3-metadata"
];

 function needsTranscode(file) {
  let buf;
  try {
    buf = readFileSync(file);
  } catch {
    return false;
  }
  let hasHigh = false;
  for (const b of buf) {
    if (b > 127) {
      hasHigh = true;
      break;
    }
  }
  if (!hasHigh) return false;
  try {
    new TextDecoder("utf-8", { fatal: true }).decode(buf);
    return false;
  } catch {
    return true;
  }
}

function measure() {
  const javaFiles = walk(ROOT, [".java"]);
  const pom = readFileSync(join(ROOT, "pom.xml"), "utf8");

  const sqlCallSites = countMatches(
    javaFiles,
    /\.(queryForList|queryForMap|queryForObject|query|update|batchUpdate|execute)\(/g
  );

  const untypedMaps = countMatches(javaFiles, /Map<String,\s*Object>|List<Map<String/g);

  const boilerplate = {};
  let boilerplateCopies = 0;
  for (const name of BOILERPLATE) {
    const hits = javaFiles.filter(f => basename(f) === name).length;
    boilerplate[name] = hits;
    boilerplateCopies += hits;
  }

  const modules = (pom.match(/<module>/g) || []).length;

  const gapFilled = {};
  let gapsFilledCount = 0;
  for (const g of GAPS) {
    const hits = countMatches(javaFiles, new RegExp(g, "g"));
    gapFilled[g] = hits;
    if (hits > 0) gapsFilledCount++;
  }

  let gbkFiles = 0;
  for (const f of javaFiles) {
    if (needsTranscode(f)) gbkFiles++;
  }

  return {
    measuredAt: new Date().toISOString().slice(0, 10),
    sqlCallSites,
    untypedMaps,
    javaFiles: javaFiles.length,
    boilerplateCopies,
    boilerplate,
    modules,
    gapsFilled: gapsFilledCount,
    gapFilled,
    gbkFiles
  };
}

const WARN_PCT = 20;
const REVISE_PCT = 40;

 const LOWER_IS_BETTER = new Set(["untypedMaps", "boilerplateCopies", "gbkFiles"]);

const LABELS = {
  sqlCallSites: "SQL 调用点",
  untypedMaps: "无类型 Map",
  boilerplateCopies: "样板副本合计",
  modules: "Maven 模块数",
  gbkFiles: "非 UTF-8 源文件"
};

function pct(now, base) {
  if (base === 0) return now === 0 ? 0 : Infinity;
  return ((now - base) / base) * 100;
}

function fmtPct(p) {
  if (!isFinite(p)) return "∞";
  return `${p >= 0 ? "+" : ""}${p.toFixed(1)}%`;
}

 function verdict(p, key) {
  const a = Math.abs(p);
  if (a > REVISE_PCT) return { mark: "重算", level: 2 };
  if (a > WARN_PCT) return { mark: "回看", level: 1 };
  if (LOWER_IS_BETTER.has(key) && p > 0) return { mark: "注意", level: 0 };
  return { mark: "OK", level: 0 };
}

const args = process.argv.slice(2);
const now = measure();

if (args.includes("--update-baseline")) {
  writeFileSync(BASELINE_FILE, JSON.stringify(now, null, 2) + "\n", "utf8");
  console.log(`基线已更新: ${BASELINE_FILE}`);
  console.log(JSON.stringify(now, null, 2));
  process.exit(0);
}

if (!existsSync(BASELINE_FILE)) {
  writeFileSync(BASELINE_FILE, JSON.stringify(now, null, 2) + "\n", "utf8");
  console.log(`未找到基线，已用当前值生成: ${BASELINE_FILE}`);
  process.exit(0);
}

const base = JSON.parse(readFileSync(BASELINE_FILE, "utf8"));
const rows = [];
let worst = 0;

for (const key of ["sqlCallSites", "untypedMaps", "boilerplateCopies", "modules", "gbkFiles"]) {
  const p = pct(now[key], base[key]);
  const v = verdict(p, key);
  worst = Math.max(worst, v.level);
  rows.push({
    key,
    label: LABELS[key] || key,
    base: base[key],
    now: now[key],
    delta: now[key] - base[key],
    pct: p,
    mark: v.mark
  });
}

if (args.includes("--json")) {
  console.log(
    JSON.stringify(
      { baselineDate: base.measuredAt, measuredAt: now.measuredAt, gapsFilled: now.gapsFilled, rows },
      null,
      2
    )
  );
  process.exit(worst);
}

const pad = (s, n) => String(s).padEnd(n, " ");
console.log("");
console.log("L3 架构债仪表盘  " + now.measuredAt + "  基线 " + base.measuredAt);
console.log("─".repeat(70));
console.log(pad("指标", 20) + pad("基线", 10) + pad("当前", 10) + pad("变化", 14) + "判定");
console.log("─".repeat(70));
for (const r of rows) {
  const delta = (r.delta >= 0 ? "+" : "") + r.delta;
  console.log(
    pad(r.label, 20) + pad(r.base, 10) + pad(r.now, 10) + pad(`${delta} (${fmtPct(r.pct)})`, 14) + r.mark
  );
}
console.log("─".repeat(70));
console.log(
  `方案缺口: ${now.gapsFilled}/${GAPS.length} 项已开始建设` +
    (now.gapsFilled > 0 ? "  ← 方案对应章节变便宜，不需重做" : "")
);
if (now.gapsFilled > 0) {
  for (const [k, v] of Object.entries(now.gapFilled)) {
    if (v > 0) console.log(`  · ${k}: 命中 ${v} 处`);
  }
}
console.log("");

if (worst === 0) {
  const noted = rows.filter(r => r.mark === "注意");
  if (noted.length) {
    console.log(
      "结论：全部在警戒线内，方案结论不变。" +
        `其中 ${noted.map(r => r.label).join("、")} 方向不利但幅度 <20%，仅需留意。`
    );
  } else {
    console.log("结论：全部在警戒线内，方案结论不变，只需更新数字。");
  }
} else if (worst === 1) {
  const hit = rows.filter(r => r.mark === "回看").map(r => `${r.label} ${fmtPct(r.pct)}`);
  console.log(`结论：${hit.join("、")} 漂移超 20%，回看方案对应章节并微调工作量估计。`);
} else {
  const hit = rows.filter(r => r.mark === "重算").map(r => `${r.label} ${fmtPct(r.pct)}`);
  console.log(`结论：${hit.join("、")} 漂移超 40%，该章节需要重算（架构决策本身一般仍成立）。`);
}
console.log("");

process.exit(worst);
