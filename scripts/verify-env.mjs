 import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));

 export const repoRoot = path.resolve(here, "..");

 export const workspaceRoot = path.resolve(repoRoot, "..");

 export const toolsDir = process.env.L3_TOOLS_DIR ?? path.join(repoRoot, ".tools");

 export function repoFile(rel) {
  return path.join(repoRoot, rel);
}

 export function workspaceFile(rel) {
  return path.join(workspaceRoot, rel);
}

function describe(candidates) {
  return candidates.map(c => c ?? "(未设)").join(" | ");
}

 function firstExisting(candidates) {
  return candidates.filter(Boolean).find(c => fs.existsSync(c)) ?? null;
}

function requiredEnv(name) {
  const value = process.env[name];
  if (!value) throw new Error(`${name} 未设置；请通过受控环境提供，不使用凭据文件`);
  return value;
}

 export function loginBody() {
  if (process.env.L3_LOGIN_BODY) return process.env.L3_LOGIN_BODY;
  const username = requiredEnv("L3_LOGIN_USER");
  const userpwd = requiredEnv("L3_LOGIN_PWD");
  return `username=${encodeURIComponent(username)}&userpwd=${encodeURIComponent(userpwd)}`;
}

 export function loginBodyOr(fallback = "") {
  return process.env.L3_LOGIN_BODY || (process.env.L3_LOGIN_USER && process.env.L3_LOGIN_PWD
    ? loginBody()
    : fallback);
}

 export function account(role) {
  const name = `L3_ACCOUNT_${role.replace(/[^A-Za-z0-9]/g, "_").toUpperCase()}`;
  const raw = requiredEnv(name);
  const colon = raw.indexOf(":");
  if (colon <= 0 || colon === raw.length - 1) {
    throw new Error(`${name} 格式必须为 username:password；值未打印`);
  }
  return { username: raw.slice(0, colon), userpwd: raw.slice(colon + 1) };
}

export function accountBody(role) {
  const a = account(role);
  return `username=${encodeURIComponent(a.username)}&userpwd=${encodeURIComponent(a.userpwd)}`;
}

 export function jwtSecret() {
  const secret = process.env.L3_JWT_SECRET;
  if (!secret || secret.length < 32) {
    throw new Error("L3_JWT_SECRET 未设置或少于 32 字节；请注入与目标服务一致的随机密钥");
  }
  if (secret.startsWith("l3water-local-dev-secret") || secret.startsWith("change-me")
      || secret.startsWith("dev-only-please-change")) {
    throw new Error("L3_JWT_SECRET 仍是已知样例值；请生成新的随机密钥");
  }
  return secret;
}

 export function dbPwd() {
  return requiredEnv("L3_DB_PWD");
}

 export function productdataPwd() {
  return requiredEnv("L3_PRODUCTDATA_PWD");
}

 export function sdePwd() {
  return requiredEnv("L3_SDE_PWD");
}

 export function mysqlBin() {
  const candidates = [
    process.env.L3_MYSQL_BIN ?? process.env.L3_MYSQL,
    workspaceFile("l3/mysql/bin/mysql.exe")
  ];
  const found = firstExisting(candidates);
  if (found) return found;
  throw new Error(
    `找不到 mysql.exe（找过：${describe(candidates)}）。起库见工作区说明，或设 L3_MYSQL_BIN。`
  );
}

 export function uploadDir() {
  return path.join(toolsDir, "fileUpload");
}

 export const gatewayUrl =
  process.env.L3_GATEWAY_BASE ?? process.env.L3_GATEWAY ?? "http://localhost:8180";

 export function serviceBase(domain, port) {
  const envName = `L3_${domain.toUpperCase()}_BASE`;
  return process.env[envName] ?? `http://localhost:${port}`;
}

 export async function loginToken(base = gatewayUrl) {
  const res = await fetch(`${base}/vdms/auth/login/doLogin`, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: loginBody()
  });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    throw new Error(`登录返回不是 JSON（网关没起？HTTP ${res.status}）`);
  }
  const token = json?.data?.token;
  if (!token) {
    throw new Error(`登录没拿到 token：HTTP ${res.status} code=${json?.code} msg=${json?.msg ?? ""}`);
  }
  return token;
}
