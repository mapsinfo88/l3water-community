# 单机全栈部署（Docker Compose，可选扩展）

> **当前口径（2026-11-26）**：Docker 暂缓，不是开发者/集成商交付的前置条件。主路径是源码构建 + 本地进程部署，见 [`../DEPLOY.md`](../DEPLOY.md)。
>
> 本文只保留 Compose 资产说明。静态校验已通过，运行时未验证；不得把本文当作“一条命令已跑通”的证据。

---

## 1. 资产清单

| 文件 | 作用 |
|---|---|
| `docker-compose.yml` | 17 个服务：mysql + 15 个 Spring Boot 服务 + nginx |
| `Dockerfile.service` | 通用服务镜像模板（一个 Dockerfile 服务全部模块，靠 `build.args.JAR` 区分） |
| `nginx/default.conf` | 前端静态直出 + `/vdms/**` 反代到网关（同源，网关 CORS 关闭） |
| `.env.example` | compose 的唯一变量真源（复制为 `.env`） |
| `check-deploy.mjs` | 静态校验：端口一致性 + 必需环境变量覆盖度（不需要 Docker） |

---

## 2. 已知前置（不满足则起不来）

| 前置 | 现状 | 如何满足 |
|---|---|---|
| **各模块 jar** | 部分已构建 | `mvn -o -DskipTests package`（在仓库根） |
| **`db/example/` 建库脚本** | ✅ 已交付 | 建库、种子与校验脚本位于 `db/example/`；完整 demo 恢复仍以 `db-backup/` 为准，两条路线互斥 |
| **基础镜像** | 视机器而定 | 联网机器 `docker pull eclipse-temurin:17-jre mysql:8.0 nginx:1.27-alpine`；专网用 `docker save`/`load` |
| **前端产物** | 需拷贝 | 在 `l3-web` 跑 `pnpm build`，把 `dist/` 内容放到 `deploy/static/portal/` |

> 也就是说：**现在还不能"一条命令起全栈"**，卡在数据库基线。这一步做完 M2 判据才成立
> （"空库 + 示例数据一条命令跑通完整闭环"）。

---

## 3. 启动步骤（前置齐全后）

```bash
cp deploy/.env.example deploy/.env      # 填口令
mvn -o -DskipTests package              # 产出各模块 jar
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
```

访问：

- 前端入口：<http://localhost:8080/>（自动跳 `/vdms/static/portal/index.html`）
- 网关直连：<http://localhost:8180>
- 健康检查：<http://localhost:8080/healthz>（透传网关 actuator）

停止 / 清库：

```bash
docker compose -f deploy/docker-compose.yml down          # 停容器，保数据
docker compose -f deploy/docker-compose.yml down -v       # 连数据卷一起删
```

---

## 3.1 运行期鉴权前置：`sys_token_revoke` 必须存在（实测踩到）

2026-11-24 做 HTTP 层 A/B 时踩到：**数据库可用但缺 `sys_token_revoke` 表时，任何请求都返回 401**，
而且响应体只有 `{"code":1,"msg":"未登录或会话已失效"}`——从日志看不出真正原因是缺表。

根因在内核代码：`DbRevocationStore.isRevoked` 的异常分支是 `return true`（fail-closed）。
这是**正确的安全取舍**（查不到吊销状态就当已吊销），但会把"缺表"伪装成"登录失效"。

排查顺序：

```sql
-- 1) 先确认表在不在
select count(*) from information_schema.tables
 where table_schema='sjspipe' and table_name='sys_token_revoke';
```

2) 缺表就执行 `scripts/sql/sys-token-revoke.sql`。**空表不影响鉴权**：查不到 jti 即视为未吊销。

## 4. 提交前校验（不需要 Docker）
```bash
node deploy/check-deploy.mjs
```

它检查两类"起不来但编译期不报"的问题：

1. **必需环境变量缺失**：某服务 `application.yml` 里 `${L3_XXX}` 没有默认值，而 compose 没注入
   → 容器启动即失败（Spring 占位符解析不出来）。
2. **端口不一致**：compose 暴露的容器端口 ≠ `application.yml` 的 `server.port`
   → 容器起来了但网关连不上，表现为 502/404，排查很费时。

当前结果：**15 个服务端口与环境变量覆盖均一致**。

它**不能**替代的检查（必须真机跑）：

- 数据库 schema/种子是否真的可用；
- 服务是否真能连上 mysql（网络、账号、时区）；
- 网关路由是否真的通（起一遍 curl 一遍）。

---

## 5. 关键设计取舍

**不引入注册中心。** 网关的 `L3_*_TARGET` 直接指向 compose 服务名，静态路由表不变。
理由：11 条静态路由够用，引入注册中心会把运维门槛抬上去，正好挡住小客户
（内网客户没有容器平台运维能力，出事无人排障）。

**不做 K8s。** 同上。

**单 MySQL 实例、三个 schema。** `sjspipe`（业务主库）/`productdata`（SCADA 与报警）/
`sde`（GIS 图层）。老系统本来就是三库，容器化不改变这个事实——强行合并等于重做数据层。

**同源部署，网关 CORS 关闭。** nginx 把 `/vdms/**` 反代到网关，前后端同源，
所以 `L3_GATEWAY_CORS_ORIGINS=none`。这也消除了生产上最常见的跨域配置错误。

**一个 Dockerfile 服务全部模块。** 15 个服务只差 `build.args.JAR`，复制 15 份 Dockerfile
会让"改一处忘其余"变成常态。

**镜像里不跑 maven 构建（不做多阶段构建）。** 专网现场没有外网，把 maven 构建塞进镜像
意味着每次构建都要重新拉依赖。本机 `.m2` 已就绪，构建在宿主机做更符合现实。

---

## 6. 离线包（专网交付）

水务客户多在专网，没有镜像仓库。交付形态：

```bash
# 联网机器上准备
docker pull eclipse-temurin:17-jre mysql:8.0 nginx:1.27-alpine
docker save -o images.tar eclipse-temurin:17-jre mysql:8.0 nginx:1.27-alpine
# 连同各模块 jar、deploy/、db/example/ 一起打包

# 现场机器上导入
docker load -i images.tar
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
```

离线包的完整结构与校验清单属 FDE 工具链（L4），不在公开仓。
