  
import { readFileSync, readdirSync, existsSync } from "node:fs";
import { join, resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const DEPLOY = dirname(fileURLToPath(import.meta.url));
const ROOT = resolve(DEPLOY, "..");
const COMPOSE = join(DEPLOY, "docker-compose.yml");
const ENV_EXAMPLE = join(DEPLOY, ".env.example");

const problems = [];
const notes = [];

 
 function scanServices() {
  const out = new Map();
  for (const entry of readdirSync(ROOT, { withFileTypes: true })) {
    if (!entry.isDirectory()) continue;
    const yml = join(ROOT, entry.name, "src", "main", "resources", "application.yml");
    if (!existsSync(yml)) continue;

    const text = readFileSync(yml, "utf8");
    const portMatch = text.match(/^\s*port:\s*(\d+)/m);
    const port = portMatch ? Number(portMatch[1]) : null;

    const vars = new Map();
    const re = /\$\{(L3_[A-Z0-9_]+)(?::([^}]*))?\}/g;
    let m;
    while ((m = re.exec(text)) !== null) {
      const name = m[1];
      const hasDefault = m[2] !== undefined;
       const prev = vars.get(name);
      vars.set(name, prev === undefined ? hasDefault : prev && hasDefault);
    }
    out.set(entry.name, { port, vars });
  }
  return out;
}

 
 function parseCompose() {
  const lines = readFileSync(COMPOSE, "utf8").split(/\r?\n/);
  const services = new Map();
  let inServices = false;
  let current = null;
  let section = null;

  for (const raw of lines) {
    const line = raw.replace(/\t/g, "  ");
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;

    if (/^services:\s*$/.test(line)) {
      inServices = true;
      continue;
    }
     if (/^[A-Za-z_][A-Za-z0-9_-]*:\s*$/.test(line)) {
      if (!/^services:/.test(line)) {
        inServices = false;
        current = null;
      }
      continue;
    }
    if (!inServices) continue;

     const svc = line.match(/^ {2}([A-Za-z0-9_-]+):\s*$/);
    if (svc) {
      current = { name: svc[1], env: new Set(), ports: [], expose: [], volumes: [], jar: null };
      section = null;
      services.set(svc[1], current);
      continue;
    }
    if (!current) continue;

    const sectionKey = line.match(/^ {4}([A-Za-z][A-Za-z0-9_-]*):/);
    if (sectionKey) section = sectionKey[1];

    const envKey = line.match(/^\s+(L3_[A-Z0-9_]+):/);
    if (envKey) current.env.add(envKey[1]);

    const portMap = line.match(/^\s+-\s+"?(?:(127\.0\.0\.1):)?(\d+):(\d+)"?\s*$/);
    if (portMap) current.ports.push({ host: Number(portMap[2]), container: Number(portMap[3]), loopback: !!portMap[1] });

    const exposed = line.match(/^\s+-\s+"?(\d+)"?\s*$/);
    if (exposed && section === "expose") {
      current.expose.push(Number(exposed[1]));
    }

    const volume = line.match(/^\s+-\s+mapping-data:\/opt\/l3\/mappings\s*$/);
    if (volume && section === "volumes") current.volumes.push("mapping-data");

    const jar = line.match(/^\s+JAR:\s*(\S+)\s*$/);
    if (jar) current.jar = jar[1];
  }
  return services;
}

 function parseEnvExample() {
  if (!existsSync(ENV_EXAMPLE)) return new Set();
  const set = new Set();
  for (const line of readFileSync(ENV_EXAMPLE, "utf8").split(/\r?\n/)) {
    const t = line.trim();
    if (!t || t.startsWith("#")) continue;
    const m = t.match(/^([A-Z][A-Z0-9_]*)=/);
    if (m) set.add(m[1]);
  }
  return set;
}

 
const services = scanServices();
const compose = parseCompose();
const envExample = parseEnvExample();

 const composeText = readFileSync(COMPOSE, "utf8");
for (const m of composeText.matchAll(/\$\{(L3_[A-Z0-9_]+)(:?[-?][^}]*)?\}/g)) {
  const name = m[1];
  if (!envExample.has(name) && !compose.has(name)) {
    problems.push(`compose 引用了 ${name}，但 .env.example 里没有定义`);
  }
}

 const MODULE_TO_SERVICE = {
  "api-gateway": "gateway",
  "auth-portal-service": "auth",
  "monitor-service": "monitor",
  "alarm-service": "alarm",
  "leak-service": "leak",
  "routing-service": "routing",
  "bpm-adapter-service": "bpm",
  "dispatch-service": "dispatch",
  "equip-service": "equip",
  "kpi-service": "kpi",
  "gis-service": "gis",
  "file-service": "file",
  "system-service": "system",
  "mobile-service": "mobile",
    "mapping-console-service": "mapping-console"
};

for (const [module, svcName] of Object.entries(MODULE_TO_SERVICE)) {
  const cfg = services.get(module);
  if (!cfg) {
    if (module === "mapping-console-service") continue;
    problems.push(`模块 ${module} 没有对应的 application.yml，无法校验`);
    continue;
  }
  const block = compose.get(svcName);
  if (!block) {
    problems.push(`模块 ${module} 在 compose 里没有对应服务（期望服务名 ${svcName}）`);
    continue;
  }

   if (cfg.port != null) {
    const published = block.ports.some(p => p.container === cfg.port);
    const internal = block.expose.includes(cfg.port);
    if (!published && !internal) {
      problems.push(
        `${module}：application.yml 端口 ${cfg.port}，但 compose 未映射或暴露该容器端口`
      );
    }
  }

   for (const [name, hasDefault] of cfg.vars) {
    if (hasDefault) continue;
    if (!block.env.has(name)) {
      problems.push(`${module}（compose:${svcName}）缺必需环境变量 ${name}（application.yml 未给默认值）`);
    }
  }

   const injected = [...cfg.vars.keys()].filter(n => block.env.has(n));
  notes.push(`${module} → ${svcName}：注入 ${injected.length}/${cfg.vars.size} 个变量，端口 ${cfg.port}`);
}

 for (const [name, block] of compose) {
  if (name === "nginx") continue;
  for (const port of block.ports) {
    if (!port.loopback) {
      problems.push(`compose:${name} 端口 ${port.host}:${port.container} 暴露到所有网卡，应改为 expose 或 127.0.0.1 绑定`);
    }
  }
}

const gateway = compose.get("gateway");
if (!gateway?.env.has("L3_MAPPING_CONSOLE_TARGET")) {
  problems.push("compose:gateway 缺 L3_MAPPING_CONSOLE_TARGET，容器内映射控制台路由会连到 127.0.0.1");
}
for (const name of ["dispatch"]) {
  if (!compose.get(name)?.volumes.includes("mapping-data")) {
    problems.push(`compose:${name} 未挂载 mapping-data:/opt/l3/mappings，映射消费目录未共享`);
  }
}
if (compose.has("mapping-console")) {
  for (const name of ["mapping-console", "dispatch"]) {
    if (!compose.get(name)?.volumes.includes("mapping-data")) {
      problems.push(`compose:${name} 未挂载 mapping-data:/opt/l3/mappings，发布与消费不会共享同一映射卷`);
    }
  }
}

 for (const [name, block] of compose) {
  if (!block.jar) continue;
  const module = block.jar.split("/")[0];
  if (!existsSync(join(ROOT, module, "pom.xml"))) {
    problems.push(`compose:${name} 的 JAR 指向不存在的模块 ${module}`);
  }
}

 const httpClients = [
  "auth-portal-service/src/main/java/com/l3water/authportal/bridge/SystemMenuClient.java",
  "auth-portal-service/src/main/java/com/l3water/authportal/bridge/BpmTaskClient.java",
  "equip-service/src/main/java/com/l3water/equip/bpm/BpmClient.java",
  "leak-service/src/main/java/com/l3water/leak/bpm/BpmClient.java",
  "dispatch-service/src/main/java/com/l3water/dispatch/bpm/BpmClient.java",
  "routing-service/src/main/java/com/l3water/routing/bpm/BpmClient.java"
];
for (const rel of httpClients) {
  const source = readFileSync(join(ROOT, rel), "utf8");
  if (!/setConnectTimeout\(\s*3000\s*\)/.test(source)
      || !/setReadTimeout\(\s*8000\s*\)/.test(source)) {
    problems.push(`${rel} 缺少 3s 连接 / 8s 读取超时`);
  }
}

 const envText = readFileSync(ENV_EXAMPLE, "utf8");
for (const name of ["L3_JWT_SECRET", "L3_DB_ROOT_PWD", "L3_DB_PWD"]) {
  const value = envText.match(new RegExp(`^${name}=(.*)$`, "m"))?.[1]?.trim();
  if (value) problems.push(`.env.example 的 ${name} 必须留空，不能提供可启动的口径`);
}

 
console.log("");
console.log("L3 部署资产静态校验（无需 Docker）");
console.log("─".repeat(72));
for (const n of notes) console.log("  · " + n);
console.log("─".repeat(72));

if (problems.length) {
  console.log(`发现 ${problems.length} 个问题：`);
  for (const p of problems) console.log("  ✗ " + p);
  console.log("");
  console.log("说明：这些都会让容器起不来或网关连不上，且不会在编译期暴露。");
  console.log("");
  process.exit(1);
}

console.log(`通过：${Object.keys(MODULE_TO_SERVICE).length} 个服务、端口与环境变量覆盖均一致。`);
console.log("");
process.exit(0);
