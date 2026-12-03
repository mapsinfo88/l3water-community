#!/usr/bin/env bash

set -u
TIER="${1:-backend}"
fail=0
warn=0

ok()   { printf '  [OK]   %s\n' "$1"; }
bad()  { printf '  [FAIL] %s\n' "$1"; [ -n "${2:-}" ] && printf '         修复：%s\n' "$2"; fail=$((fail+1)); }
warnp(){ printf '  [WARN] %s\n' "$1"; [ -n "${2:-}" ] && printf '         建议：%s\n' "$2"; warn=$((warn+1)); }

echo
echo "L3 本地环境自检（层级：$TIER）"
echo "=============================================================="

if [ "$TIER" != "frontend" ]; then
  echo
  echo "Java"
  if ! command -v java >/dev/null 2>&1; then
    bad "未找到 java" "安装 JDK 17（https://adoptium.net/temurin/releases/?version=17），并加入 PATH"
  else
    ver_line="$(java -version 2>&1 | head -n 1)"
    major="$(printf '%s' "$ver_line" | sed -n 's/.*"\([0-9][0-9]*\).*/\1/p')"
    if [ -z "$major" ]; then
      warnp "无法解析 java 版本：$ver_line" "手动确认 java -version 输出 17+"
    elif [ "$major" -ge 17 ]; then
      ok "JDK $major（$ver_line）"
    else
      bad "JDK $major 过旧（需要 17+）" "装 JDK 17 并让 PATH 指向它"
    fi
  fi
fi

if [ "$TIER" != "frontend" ]; then
  echo
  echo "构建工具"
  if command -v mvn >/dev/null 2>&1; then
    ok "mvn 可用（可直接从源码构建）"
  elif ls api-gateway/target/*.jar >/dev/null 2>&1; then
    ok "无 mvn，但已存在构建产物（使用现成 jar）"
  else
    bad "既没有 mvn，也没有构建产物" "装 Maven 3.9+，或用发布包里预编译的 jar"
  fi
fi

if [ "$TIER" != "frontend" ]; then
  echo
  echo "数据库（最小后端必须有 MySQL）"
  if (exec 3<>/dev/tcp/127.0.0.1/3306) 2>/dev/null; then
    exec 3<&- 2>/dev/null || true
    ok "127.0.0.1:3306 可连接"
  else
    bad "127.0.0.1:3306 连不上" "启动 MySQL 8（或用远程库，改 L3_*_URL）；建库脚本见 deploy/db/example/"
  fi
fi

if [ "$TIER" != "frontend" ]; then
  echo
  echo "环境变量"
  secret="${L3_JWT_SECRET:-}"
  if [ -z "$secret" ]; then
    bad "L3_JWT_SECRET 未设置" '用 node -e "console.log(require(\"crypto\").randomBytes(48).toString(\"base64url\"))" 生成后 export'
  elif [ "${#secret}" -lt 32 ]; then
    bad "L3_JWT_SECRET 太短（${#secret} 字节）" "至少 32 字节；短密钥可被暴力破解"
  elif printf '%s' "$secret" | grep -Eq '^(change-me|l3water-local-dev-secret|dev-only-please-change)'; then
    bad "L3_JWT_SECRET 仍是已知样例值" "请生成新的随机密钥；样例值不允许用于联调或生产"
  else
    ok "L3_JWT_SECRET 已设置（${#secret} 字节）"
  fi

  if [ "$TIER" = "full" ]; then
    required_vars="L3_DB_URL L3_DB_USER L3_DB_PWD L3_PRODUCTDATA_DB_URL L3_PRODUCTDATA_DB_USER L3_PRODUCTDATA_PWD L3_GIS_DB_URL L3_GIS_DB_USER L3_SDE_PWD"
  else
    required_vars="L3_AUTH_DB_URL L3_AUTH_DB_USER L3_AUTH_DB_PWD L3_DISPATCH_DB_URL L3_DISPATCH_DB_USER L3_DISPATCH_DB_PWD L3_WORK_QUERY_ENGINE L3_WORK_QUERY_MAPPING L3_WORK_WRITE_MAPPING"
  fi
  for k in $required_vars; do
    if [ -z "$(eval "printf '%s' \"\${$k:-}\"")" ]; then
      bad "$k 未设置" "本地启动器要求通过受控环境提供；demo 配置见 DEPLOY.md §5"
    fi
  done
  if [ "$TIER" = "backend" ] && [ "${L3_WORK_QUERY_ENGINE:-}" != "connector" ]; then
    bad "L3_WORK_QUERY_ENGINE 必须为 connector" "公开 demo 使用已验收的 connector 映射链，见 DEPLOY.md §5"
  fi
fi

if [ "$TIER" != "frontend" ]; then
  echo
  echo "端口占用"
  if [ "$TIER" = "full" ]; then
    ports="8180 8181 8182 8183 8184 8185 8186 8187 8188 8189 8190 8191 8192 8193 8194"
  else
    ports="8180 8181 8187"
  fi
  busy=""
  for p in $ports; do
    if (exec 3<>/dev/tcp/127.0.0.1/"$p") 2>/dev/null; then
      exec 3<&- 2>/dev/null || true
      busy="$busy $p"
    fi
  done
  if [ -z "$busy" ]; then
    ok "所需端口空闲：$ports"
  else
    bad "端口被占用：$busy" "停掉占用进程，或改对应服务的 server.port"
  fi
fi

if [ "$TIER" = "frontend" ]; then
  echo
  echo "Node（前端预览需要）"
  if ! command -v node >/dev/null 2>&1; then
    bad "未找到 node" "安装 Node.js 22 LTS 或更高版本"
  else
    nv="$(node -v | tr -d 'v')"
    major="${nv%%.*}"
    if [ "$major" -ge 22 ]; then ok "Node $nv"; else bad "Node $nv 过旧（需要 22+）" "安装 Node.js 22 LTS 或更高版本"; fi
  fi
  if command -v pnpm >/dev/null 2>&1; then
    ok "pnpm 可用"
  else
    warnp "未找到 pnpm" "npm i -g pnpm"
  fi
fi

echo
echo "=============================================================="
if [ "$fail" -eq 0 ]; then
  printf '自检通过（%d 条建议）。接下来：bash scripts/run-local.sh %s\n' "$warn" "$TIER"
  exit 0
else
  printf '自检未通过：%d 项必须先解决，%d 项建议处理。\n' "$fail" "$warn"
  printf '处理完重跑本脚本。\n'
  exit 1
fi
