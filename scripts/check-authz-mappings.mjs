 import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
 const REPO = process.env.L3_WATER_ROOT ?? path.resolve(HERE, "..");
const RULES = path.join(REPO, "l3-security/src/main/java/com/l3water/security/authz/AuthzRules.java");

 const java = fs.readFileSync(RULES, "utf8");
const bodyOf = marker => {
  const start = java.indexOf(marker);
  if (start < 0) throw new Error(`AuthzRules 里找不到「${marker}」，脚本要跟着改`);
  const tail = java.indexOf("return Collections.unmodifiableMap(m);", start);
  return java.slice(start, tail < 0 ? start + 4000 : java.indexOf("\n    }", tail));
};
const rules = [...bodyOf("private static Map<String, String> prefixRules()").matchAll(/m\.put\("([^"]+)",\s*("[^"]+"|SKIP)\);/g)].map(
  m => ({ prefix: m[1], unit: m[2].replace(/^"|"$/g, "") })
);
if (rules.length < 20) throw new Error(`前缀规则只解析到 ${rules.length} 条，写法多半变了`);
const rpStart = java.indexOf("READ_POST_PATHS = Collections");
const readPost = new Set(
  [...java.slice(rpStart, java.indexOf("public static String normalize", rpStart)).matchAll(/"([^"]+)"/g)].map(m => m[1])
);
const unitOf = p => {
  let best = null;
  for (const r of rules)
    if (p === r.prefix || p.startsWith(r.prefix + "/"))
      if (!best || r.prefix.length > best.prefix.length) best = r;
  return best?.unit ?? null;
};
const normalize = raw => {
  let s = raw.trim();
  if (!s.startsWith("/")) s = "/" + s;
  if (s.startsWith("/vdms/")) s = s.slice(5);
  else if (s === "/vdms") s = "/";
  while (s.includes("//")) s = s.replace("//", "/");
  if (s.length > 1 && s.endsWith("/")) s = s.slice(0, -1);
  return s;
};

 const stripComments = src =>
  src.replace(/\/\*[\s\S]*?\*\//g, "").replace(/(^|[^:])\/\/[^\n]*/g, "$1");

 const pathsOf = argText => {
  const cut = argText.search(/\b(produces|consumes|headers|params)\s*=/);
  const head = cut < 0 ? argText : argText.slice(0, cut);
  return [...head.matchAll(/"([^"]*)"/g)].map(m => m[1]);
};
 const argsAfter = (src, at) => {
  let i = src.indexOf("(", at);
  if (i < 0 || i - at > 40) return "";  
  let depth = 0;
  for (let j = i; j < src.length; j++) {
    if (src[j] === "(") depth++;
    else if (src[j] === ")") {
      depth--;
      if (!depth) return src.slice(i + 1, j);
    }
  }
  return "";
};

const VERB = { PostMapping: "POST", PutMapping: "PUT", DeleteMapping: "DELETE" };
 const isMetaPath = p => (p.slice(p.lastIndexOf("/") + 1).startsWith("_"));
const found = [];
for (const entry of fs.readdirSync(REPO, { withFileTypes: true })) {
  if (!entry.isDirectory() || !entry.name.endsWith("-service")) continue;
  const root = path.join(REPO, entry.name, "src/main/java");
  if (!fs.existsSync(root)) continue;
  const stack = [root];
  while (stack.length) {
    const dir = stack.pop();
    for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
      const f = path.join(dir, e.name);
      if (e.isDirectory()) stack.push(f);
      else if (!e.name.endsWith(".java")) continue;
      else {
        const src = stripComments(fs.readFileSync(f, "utf8"));
        const clsDecl = src.search(/^\s*public\s+(?:final\s+|abstract\s+)?class\s/m);
        let cls = "";
        if (clsDecl > 0) {
          const header = src.slice(0, clsDecl);
          const hits = [...header.matchAll(/@RequestMapping\s*\(([^)]*)\)/g)];
          if (hits.length) cls = pathsOf(hits[hits.length - 1][1])[0] ?? "";
        }
        for (const [name, verb] of Object.entries(VERB)) {
          for (const m of src.matchAll(new RegExp("@" + name + "\\b", "g"))) {
            const ps = pathsOf(argsAfter(src, m.index));
            if (!ps.length) found.push({ svc: entry.name, verb, path: normalize(cls), file: f });
            else for (const p of ps) found.push({ svc: entry.name, verb, path: normalize(cls + p), file: f });
          }
        }
         for (const m of src.matchAll(/@RequestMapping\b/g)) {
          const arg = argsAfter(src, m.index);
          const verb = /RequestMethod\.(POST|PUT|DELETE)/.exec(arg)?.[1] ?? "ANY";
          for (const p of pathsOf(arg)) found.push({ svc: entry.name, verb, path: normalize(cls + p), file: f, bare: verb === "ANY" });
        }
      }
    }
  }
}

 const byKey = new Map();
for (const r of found) {
  if (r.verb === "POST" && readPost.has(r.path)) continue;  
  const key = `${r.verb} ${r.path}`;
  if (!byKey.has(key)) byKey.set(key, r);
}
const orphans = [];
const looseMeta = [];
const stats = new Map();
 const KNOWN_META = /^_routes(\.\w+)?$/;
const lastSeg = p => p.slice(p.lastIndexOf("/") + 1);
for (const [key, r] of byKey) {
  const meta = isMetaPath(r.path);
  const u = meta ? "META(免校验)" : unitOf(r.path);
  stats.set(u ?? "(未归属)", (stats.get(u ?? "(未归属)") ?? 0) + 1);
   if (meta && !KNOWN_META.test(lastSeg(r.path)) && lastSeg(r.path) !== "_selftest") looseMeta.push({ key, r });
  if (!u) orphans.push({ key, r });
}
console.log(`扫出非 GET 映射 ${byKey.size} 条（POST 即读白名单已排除）`);
console.log("归属分布：" + [...stats.entries()].sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k}=${v}`).join(" "));
if (looseMeta.length) {
  console.log(`\n下划线写口 ${looseMeta.length} 条不属于自省口命名（_routes*/_selftest），运行时会被免校验：`);
  for (const o of looseMeta) console.log(`  ${o.key}  ← ${o.r.svc}/${path.basename(o.r.file)}`);
  console.log("\n修法：业务写口末段别用下划线开头，否则等于给自己开了条不校验的路。");
  process.exit(1);
}
if (orphans.length) {
  console.log(`\n未归属写口 ${orphans.length} 条 —— 运行时会 fail-closed 直接 403：`);
  for (const o of orphans) console.log(`  ${o.key}  ← ${o.r.svc}/${path.basename(o.r.file)}`);
  console.log("\n修法：在 AuthzRules.prefixRules() 里给它所属服务的前缀补一条，并同步归属文档。");
  process.exit(1);
}
console.log("全覆盖：源码里每一条写口都能在规则表里找到归属单元。");
if (process.env.L3_AUTHZ_DUMP) {
   const byUnit = new Map();
  for (const [key, r] of byKey) {
    const u = isMetaPath(r.path) ? "META(免校验)" : unitOf(r.path) ?? "(未归属)";
    if (!byUnit.has(u)) byUnit.set(u, []);
    byUnit.get(u).push(`${key}${r.path.endsWith(".mvc") ? "\t<.mvc 老口径，多为 POST 传查询>" : ""}`);
  }
  for (const u of [...byUnit.keys()].sort())
    console.log(`\n[${u}] ${byUnit.get(u).length} 条\n  ` + byUnit.get(u).sort().join("\n  "));
}
