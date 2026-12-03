#!/usr/bin/env bash

set -u
cd "$(dirname "$0")/.." || exit 1
ROOT="$(pwd)"
LOG_DIR="$ROOT/logs"
PID_FILE="$LOG_DIR/pids.txt"

TIER="backend"
NO_BUILD=0
STOP=0
SHOW_PROFILE=0
ENV_FILE=""

BIND_ADDRESS="${L3_BIND_ADDRESS:-127.0.0.1}"

while [ $# -gt 0 ]; do
  case "$1" in
    backend|full) TIER="$1" ;;
    --no-build)   NO_BUILD=1 ;;
    --stop)       STOP=1 ;;
    --show-profile) SHOW_PROFILE=1 ;;
    --env)        shift; ENV_FILE="${1:-}" ;;
    *) echo "未知参数：$1"; exit 2 ;;
  esac
  shift
done

if [ "$STOP" -eq 1 ]; then
  if [ ! -f "$PID_FILE" ]; then
    echo "没有找到 logs/pids.txt，可能没有用本脚本启动过。"
    exit 0
  fi
  while IFS='|' read -r pid name; do
    [ -z "${pid:-}" ] && continue
    if kill -0 "$pid" 2>/dev/null; then
      echo "停止 $name (PID $pid)"
      kill "$pid" 2>/dev/null || true
    fi
  done < "$PID_FILE"
  sleep 1
  while IFS='|' read -r pid name; do
    [ -z "${pid:-}" ] && continue
    kill -0 "$pid" 2>/dev/null && kill -9 "$pid" 2>/dev/null || true
  done < "$PID_FILE"
  rm -f "$PID_FILE"
  echo "已停止全部由本脚本启动的进程。"
  exit 0
fi

PROFILE="community"
if [ "$SHOW_PROFILE" -eq 1 ]; then
  echo "构建 profile：$PROFILE"
  exit 0
fi

if [ -n "$ENV_FILE" ]; then
  if [ ! -f "$ENV_FILE" ]; then echo "找不到 $ENV_FILE"; exit 1; fi
  while IFS= read -r line; do
    t="$(printf '%s' "$line" | sed 's/^[[:space:]]*//; s/[[:space:]]*$//')"
    case "$t" in ""|\#*) continue ;; esac
    k="${t%%=*}"; v="${t#*=}"
    if [ -z "$(eval "printf '%s' \"\${$k:-}\"")" ]; then
      export "$k=$v"
    fi
  done < "$ENV_FILE"
  echo "已从 $ENV_FILE 注入环境变量（不覆盖已有值）"
fi

MVN_CMD="${MVN:-mvn}"
if ! command -v "$MVN_CMD" >/dev/null 2>&1; then
  echo "未找到 Maven 3.9+。请安装并加入 PATH，或设置 MAVEN_HOME/MVN。"
  exit 1
fi

if [ -z "${L3_JWT_SECRET:-}" ]; then
  echo "L3_JWT_SECRET 未设置。先跑 preflight 或指定 --env。"
  exit 1
fi

if [ "$TIER" = "full" ]; then
  SERVICES="auth-portal-service system-service monitor-service alarm-service \
leak-service routing-service bpm-adapter-service dispatch-service \
equip-service kpi-service gis-service file-service mobile-service"
  SERVICES="$SERVICES api-gateway"
else
  SERVICES="auth-portal-service dispatch-service api-gateway"
fi

if [ "$NO_BUILD" -eq 0 ]; then
  MISSING=""
  for s in $SERVICES; do
    if ! ls "$s"/target/*.jar >/dev/null 2>&1; then MISSING="$MISSING $s"; fi
  done
  if [ -n "$MISSING" ]; then
    echo "构建缺失的服务（首次会下载依赖，可能几分钟）：$MISSING"
    PL="$(printf '%s' "$MISSING" | tr ' ' ',' | sed 's/^,//; s/,$//')"
    if ! "$MVN_CMD" "-P$PROFILE" -DskipTests -pl "$PL" -am package; then
      echo "构建失败，先解决编译错误。"; exit 1
    fi
  else
    echo "所有服务已有 jar，跳过构建（要强制重建用 --no-build 的反面：删掉 target 后重跑）"
  fi
fi

mkdir -p "$LOG_DIR"
rm -f "$PID_FILE"

echo
echo "启动顺序：认证 → 业务 → 网关（网关最后，避免上游未就绪时 503）"
ORDERED="auth-portal-service"
if [ "$TIER" = "full" ]; then ORDERED="$ORDERED system-service"; fi
for s in $SERVICES; do
  case "$s" in auth-portal-service|system-service|api-gateway) ;; *) ORDERED="$ORDERED $s" ;; esac
done
ORDERED="$ORDERED api-gateway"

started=0
for s in $ORDERED; do
  jar="$(ls -1 "$s"/target/*.jar 2>/dev/null | grep -v -e sources -e javadoc | head -n 1)"
  if [ -z "$jar" ]; then
    echo "  跳过 $s（无 jar）"
    continue
  fi
  nohup java -jar "$jar" --server.address="$BIND_ADDRESS" > "$LOG_DIR/$s.log" 2>&1 &
  pid=$!
  echo "$pid|$s" >> "$PID_FILE"
  started=$((started + 1))
  printf '  启动 %-24s PID %s\n' "$s" "$pid"
  sleep 1.5
done

if [ "$started" -eq 0 ]; then
  echo "[启动失败] 一个服务都没起来：$ORDERED 都没有可用的 jar。" >&2
  echo "  先确认在仓库根目录运行，且构建产物存在（删掉 target 后重跑，或单独跑 mvn package）。" >&2
  exit 1
fi

echo
echo "全部已启动（监听 $BIND_ADDRESS）。等 20~40 秒让它们完成初始化，然后："
echo "  认证健康： curl http://127.0.0.1:8181/vdms/actuator/health"
echo "  网关链路： 见 DEPLOY.md §7.2 登录命令（8180 本身不提供 /actuator/health）"
echo "  看日志：   tail -f logs/auth-portal-service.log"
echo "  停止全部： bash scripts/run-local.sh --stop"
if [ "$TIER" = "backend" ]; then
  echo
  echo "说明：最小 demo 后端只起认证、派单、网关 3 个服务，前端需另起（l3-web 仓：pnpm i && pnpm dev）。"
  echo "      界面依赖的其它域接口会 404，这是预期的——最小集只保证登录 + 工单查询链路。"
fi
