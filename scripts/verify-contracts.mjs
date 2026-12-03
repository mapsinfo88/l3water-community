  import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { workspaceFile } from "./verify-env.mjs";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const dir = path.join(root, 'contracts');
 const truthDir = workspaceFile(path.join('l3-web', 'contracts'));

 const ORIGIN_VALUES = ['verified', 'proposed', 'corrected', 'new'];
const READ_WRITE_VALUES = ['read', 'write', 'navigation'];
const IDENTITY_VALUES = ['anonymous', 'session', 'unknown'];
const REQUIRED_OP_KEYS = ['x-l3-origin', 'x-l3-read-write', 'x-l3-identity'];

const errors = [];
const warnings = [];
const files = fs.readdirSync(dir).filter(f => f.endsWith('.yaml') || f.endsWith('.yml'));
const seenOperationIds = new Map();

 function operationsOf(txt) {
  const lines = txt.split(/\r?\n/);
  const ops = [];
  let cur = null;
  for (const l of lines) {
    const opStart = l.match(/^ {6}operationId:\s*(\S*)/);
    if (opStart) { cur = { operationId: opStart[1], keys: {} }; ops.push(cur); continue; }
    if (!cur) continue;
    const m = l.match(/^ {6}([A-Za-z_x][\w-]*):\s*(.*)$/);
    if (m) { cur.keys[m[1]] = m[2].trim(); continue; }
    if (/^ {0,5}\S/.test(l)) cur = null;    
  }
  return ops;
}

const unq = v => String(v ?? '').replace(/^"|"$/g, '').trim();

for (const f of files) {
  if (!f.endsWith('.openapi.yaml')) {
    errors.push(`${f}: 后缀必须是 *.openapi.yaml（前端扫描器只认该后缀）`);
    continue;
  }
  const hasTruth = fs.existsSync(path.join(truthDir, f));
  const say = hasTruth ? errors : warnings;

  const txt = fs.readFileSync(path.join(dir, f), 'utf8');
  if (!/^openapi:\s*3\.0/m.test(txt)) say.push(`${f}: 缺 openapi: 3.0.x 声明`);
  if (!/^paths:/m.test(txt)) say.push(`${f}: 缺 paths 字段`);

   const pathKeys = [...txt.matchAll(/^ {2}(\/[^:]+):/gm)].map(m => m[1]);
  const dup = pathKeys.filter((k, i) => pathKeys.indexOf(k) !== i);
  if (dup.length) say.push(`${f}: 重复 path 键 ${[...new Set(dup)].join(', ')}`);

  const ops = operationsOf(txt);
  if (ops.length === 0) say.push(`${f}: paths 下一个 operation 都没有（缺 operationId）`);
  for (const op of ops) {
    const id = unq(op.operationId);
    if (!id) { say.push(`${f}: 有一个 operation 的 operationId 为空`); continue; }
    const prev = seenOperationIds.get(id);
    if (prev) say.push(`${f}: operationId ${id} 与 ${prev} 重复`);
    else seenOperationIds.set(id, f);
    for (const key of REQUIRED_OP_KEYS) {
      const v = unq(op.keys[key]);
      if (!v) {
        say.push(`${f}: ${id} 缺 ${key}（每个接口都要写明来源、读写性、身份要求）`);
        continue;
      }
      const domain = key === 'x-l3-origin' ? ORIGIN_VALUES
        : key === 'x-l3-read-write' ? READ_WRITE_VALUES : IDENTITY_VALUES;
      if (!domain.includes(v)) {
        say.push(`${f}: ${id} 的 ${key}=${v} 不在取值域 ${domain.join('/')}`);
      }
    }
  }
}

const opTotal = seenOperationIds.size;
const warnFiles = new Set(warnings.map(w => w.split(':')[0]));
if (warnings.length) {
  console.log(`[CONTRACTS-WARN] 内部契约（真源无副本，前端门禁不覆盖）${warnings.length} 项元数据待补齐，`
    + `涉及 ${[...warnFiles].join(', ')} —— 记账见 docs/待拍板清单.md，不判红`);
  for (const w of warnings.slice(0, 8)) console.log('  ~ ' + w);
  if (warnings.length > 8) console.log(`  ~ …另有 ${warnings.length - 8} 项（同类）`);
}
if (errors.length) {
  console.error(`[CONTRACTS-RED] ${files.length} 个契约文件，${errors.length} 项不合规`);
  for (const e of errors.slice(0, 40)) console.error('  - ' + e);
  if (errors.length > 40) console.error(`  …另有 ${errors.length - 40} 项`);
} else {
  console.log(`[CONTRACTS-GREEN] ${files.length} 个契约文件结构校验通过`);
}
  console.log(`===== 契约校验：${files.length} 个文件 / ${opTotal} 个 operation / ${warnings.length} 项警告，`
  + `${errors.length === 0 ? files.length : 0} passed, ${errors.length} failed =====`);
process.exit(errors.length ? 1 : 0);
