         import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
 const REPO = process.env.L3_WATER_ROOT ?? path.resolve(HERE, "..");
 const WEB = process.env.L3_WEB_ROOT ?? path.resolve(REPO, "..", "l3-web");

function loadYaml() {
    const req = createRequire(import.meta.url);
  const candidates = [
    process.env.L3_WEB_ROOT && path.join(process.env.L3_WEB_ROOT, "node_modules/js-yaml"),
    path.join(WEB, "node_modules/js-yaml"),
    "js-yaml"
  ].filter(Boolean);
  for (const c of candidates) {
    try {
      return req(c);
    } catch {
     }
  }
  throw new Error(
    "找不到 js-yaml：请确认同级存在 l3-web/node_modules/js-yaml，或设置 L3_WEB_ROOT"
  );
}
const yaml = loadYaml();
const CONTRACTS = path.join(REPO, "contracts");
const RULES_JAVA = path.join(
  REPO,
  "l3-security/src/main/java/com/l3water/security/authz/AuthzRules.java"
);
const STORE_JAVA = path.join(
  REPO,
  "l3-security/src/main/java/com/l3water/security/authz/JdbcModuleAccessStore.java"
);
const NBS_JAVA = path.join(
  REPO,
  "system-service/src/main/java/com/l3water/system/nbs/JdbcNbsStore.java"
);

const problems = [];
const note = m => problems.push(m);

 const EXPECTED_AUTH_DS = {
  "alarm-service": "alarmAuthDataSource",  
  "bpm-adapter-service": "bpmDataSource",
  "dispatch-service": "dispatchDataSource",
  "equip-service": "equipDataSource",
  "file-service": "fileDataSource",  
  "gis-service": "gisAuthDataSource",  
  "kpi-service": "kpiDataSource",
  "leak-service": "leakDataSource",
  "mobile-service": "kpiDataSource",  
  "monitor-service": "monitorAuthDataSource",  
  "routing-service": "routingDataSource",
  "system-service": "systemDataSource"
};

 const METHODS = ["get", "post", "put", "delete", "patch", "options", "head"];
const READ_METHODS = new Set(["GET", "HEAD", "OPTIONS", "TRACE"]);
const svc = p => (p.startsWith("/vdms") ? p.slice(5) : p);

const writes = new Set();
const readNonGet = new Set();
for (const f of fs.readdirSync(CONTRACTS).filter(x => x.endsWith(".yaml")).sort()) {
  const doc = yaml.load(fs.readFileSync(path.join(CONTRACTS, f), "utf8"));
  for (const [p, item] of Object.entries(doc?.paths ?? {})) {
    for (const m of METHODS) {
      const op = item?.[m];
      if (!op) continue;
      const rw = op["x-l3-read-write"];
      if (!rw) {
        note(`契约 ${f} ${m.toUpperCase()} ${p} 缺 x-l3-read-write，规则表无法判定`);
        continue;
      }
      if (rw === "write") writes.add(svc(p));
      else if (!READ_METHODS.has(m.toUpperCase())) readNonGet.add(svc(p));
    }
  }
}

 const java = fs.readFileSync(RULES_JAVA, "utf8");

const prefixStart = java.indexOf("private static Map<String, String> prefixRules()");
const prefixBlock = java.slice(
  prefixStart,
  java.indexOf("\n    }", java.indexOf("return Collections.unmodifiableMap(m);", prefixStart))
);
const prefixRules = [...prefixBlock.matchAll(/m\.put\("([^"]+)",\s*("[^"]+"|SKIP)\);/g)].map(
  m => ({ prefix: m[1], unit: m[2].replace(/^"|"$/g, "") })
);
if (!prefixRules.length) note("规则表里一条前缀都没解析到，多半是写法变了，脚本要跟着改");

const rpStart = java.indexOf("READ_POST_PATHS = Collections");
const readPostBlock = java.slice(rpStart, java.indexOf("public static String normalize", rpStart));
 const readPost = new Set([...readPostBlock.matchAll(/"([^"]+)"/g)].map(m => m[1]));

const unitStart = java.indexOf("private static Map<String, Set<String>> unitNames()");
const unitBlock = java.slice(unitStart, java.indexOf("private static Map<String, String> prefixRules()", unitStart));
const units = new Map();
for (const m of unitBlock.matchAll(/m\.put\(("([^"]+)"|SKIP),\s*names\(([^)]*)\)\)/g)) {
  const key = m[2] ?? m[1].replace(/^"|"$/g, "");
  const arr = (m[3] ?? "")
    .split(",")
    .map(s => s.trim().replace(/^"|"$/g, ""))
    .filter(Boolean);
  units.set(key, arr);
}

 function unitOf(p) {
  let best = null;
  for (const r of prefixRules)
    if (p === r.prefix || p.startsWith(r.prefix + "/"))
      if (!best || r.prefix.length > best.prefix.length) best = r;
  return best?.unit ?? null;
}
const orphanWrites = [...writes].filter(w => !unitOf(w)).sort();
if (orphanWrites.length)
  note(
    `${orphanWrites.length} 条写路径不在规则表里（运行时会 fail-closed 直接 403）：\n    ` +
      orphanWrites.join("\n    ")
  );

 const missingReadPost = [...readNonGet].filter(p => !readPost.has(p)).sort();
if (missingReadPost.length)
  note(
    `${missingReadPost.length} 条非 GET 的读不在 READ_POST_PATHS（首屏会被当写拦）：\n    ` +
      missingReadPost.join("\n    ")
  );
const staleReadPost = [...readPost].filter(p => !readNonGet.has(p)).sort();
if (staleReadPost.length)
  note(
    `${staleReadPost.length} 条 READ_POST_PATHS 已对不上契约（该删）：\n    ` +
      staleReadPost.join("\n    ")
  );

 for (const r of prefixRules)
  if (r.unit !== "SKIP" && !units.has(r.unit))
    note(`前缀 ${r.prefix} 指向单元 ${r.unit}，但 UNIT_TOP_NAMES 里没有它`);

 const store = fs.readFileSync(STORE_JAVA, "utf8");
const nbs = fs.readFileSync(NBS_JAVA, "utf8");
const GROUP_FRAGMENTS = [
  "MEMBERTYPE = 'U' AND MEMBERID = ?",
  "MEMBERTYPE = 'R' AND MEMBERID IN",
  "SELECT ROLEID FROM sys_role_member WHERE USERID = ?",
  "SELECT DISTINCT p.DEPTID FROM sys_user_post up JOIN sys_post p ON p.ID = up.POSTID",
  "MEMBERTYPE = 'D' AND MEMBERID IN (",
  "MEMBERTYPE = 'G' AND MEMBERID IN ("
];
for (const frag of GROUP_FRAGMENTS) {
  if (!store.includes(frag)) note(`JdbcModuleAccessStore 缺片段：${frag}`);
  if (!nbs.includes(frag)) note(`JdbcNbsStore 里没有片段 ${frag}，对照基准已变，脚本要跟着改`);
}

  const svcDirs = fs
  .readdirSync(REPO, { withFileTypes: true })
  .filter(d => d.isDirectory() && d.name.endsWith("-service"))
  .map(d => d.name)
  .sort();
const FILTER_MARKERS = ["WriteAuthorizer authorizer", "denyReason(", "SC_FORBIDDEN"];
const wired = [];
for (const dir of svcDirs) {
  const pkgRoot = path.join(REPO, dir, "src/main/java/com/l3water");
  if (!fs.existsSync(pkgRoot)) continue;
  const pkg = fs.readdirSync(pkgRoot).find(p => fs.existsSync(path.join(pkgRoot, p, "web/BearerAuthFilter.java")));
  if (!pkg) continue;  
  const base = path.join(pkgRoot, pkg);
  const filterSrc = fs.readFileSync(path.join(base, "web/BearerAuthFilter.java"), "utf8");
  for (const marker of FILTER_MARKERS)
    if (!filterSrc.includes(marker))
      note(`${dir} 的 BearerAuthFilter 缺「${marker}」，写鉴权没接上（过滤器不再判定=该服务写操作全放行）`);
  const cfgPath = path.join(base, "config/AuthzConfig.java");
  if (!fs.existsSync(cfgPath)) {
    note(`${dir} 缺 config/AuthzConfig.java：过滤器构造要注 WriteAuthorizer，缺 bean 会启动失败`);
    continue;
  }
  const cfg = fs.readFileSync(cfgPath, "utf8");
  for (const marker of ["public WriteAuthorizer writeAuthorizer(", "new JdbcModuleAccessStore(", "ModuleAccessStore.unavailable("])
    if (!cfg.includes(marker)) note(`${dir}/AuthzConfig.java 缺「${marker}」`);
  const qualifier = cfg.match(/@Qualifier\("([^"]+)"\)/)?.[1];
  if (!qualifier) {
    note(`${dir}/AuthzConfig.java 没有 @Qualifier，多数据源服务会按类型注到业务库（查不到 sys_privs_menu）`);
    continue;
  }
   const cfgDir = path.join(base, "config");
  const dsBeans = new Set();
  for (const f of fs.readdirSync(cfgDir).filter(x => x.endsWith(".java"))) {
    for (const m of fs.readFileSync(path.join(cfgDir, f), "utf8").matchAll(/public DataSource (\w+)\(/g))
      dsBeans.add(m[1]);
  }
  if (!dsBeans.has(qualifier))
    note(`${dir}/AuthzConfig.java 注的 @Qualifier("${qualifier}") 不是本服务的 DataSource bean（有：${[...dsBeans].join(", ")}）`);
  const expect = EXPECTED_AUTH_DS[dir];
  if (expect === undefined) note(`${dir} 不在预期表里：新增服务要连这张数据源对照表一起补`);
  else if (qualifier !== expect)
    note(`${dir}/AuthzConfig.java 注的是 ${qualifier}，但组授权表在 sjspipe，预期 ${expect}`);
  wired.push(`${dir}→${qualifier}`);
}
if (wired.length !== 12)
  note(`接入写鉴权的服务 ${wired.length} 个，预期 12 个（13 个业务服务去掉免鉴权的 auth-portal）`);

 console.log(
  `契约：写 ${writes.size} 条路径 / 非 GET 的读 ${readNonGet.size} 条\n` +
    `规则表：前缀 ${prefixRules.length} 条 / 单元 ${units.size} 个 / POST 即读 ${readPost.size} 条\n` +
    `装配：${wired.length} 个服务接入写鉴权（${wired.join("，")}）`
);
if (problems.length) {
  console.log(`\n不一致 ${problems.length} 处：`);
  problems.forEach((p, i) => console.log(`  ${i + 1}. ${p}`));
  process.exit(1);
}
console.log("一致：每条写都有归属、每条 POST 查询都放行、组展开口径未分叉、12 个服务都注对了库。");
