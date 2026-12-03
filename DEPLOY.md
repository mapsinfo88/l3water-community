# L3 部署文档（本地直跑，不用 Docker）

> 面向开发者与集成商：交付源码、构建说明、配置与本地进程部署步骤。Docker 暂缓，不是本文前置条件。
> 本文档对应 **l3-demo-0.1.0-m0** 源码与备份版本。用错版本的备份会出现"字段不存在"，
> 版本对应关系见 `db-backup/README.md`。
> 版本口径：平台发布 ID、后端 POM、前端 `package.json`、源码 tag 与 demo 备份统一为 `0.1.0-m0`（tag 为 `v0.1.0-m0`）；OpenAPI 契约版本单独维护，不用平台版本替代。
> 三条数据路线选一条，不要混用（§0.3）；隔离验收结果不等于生产迁移或公开发布批准。

---

## 0. 先搞清楚三件事

### 0.1 你想得到什么

| 目标 | 走哪条路 | 目标耗时（待真库走查） |
|---|---|---|
| 只想看看界面长什么样 | §0.2 体验路径（前端 + mock，无需数据库） | ~5 分钟 |
| 跑通真实登录 + 测漏业务链 | 全文主线（§1~§7，最小 3 服务） | ~30 分钟 |
| 部署全部服务 | 同主线，`run-local -Tier full` | ~60 分钟 |

> 当前已完成前端 Mock 走查、源码构建，以及隔离 MySQL 8.0.46 上的 demo 备份恢复和登录→会话→工单→附件→吊销真实 HTTP 链路；MAP-01 与相邻版本增量也已分别完成隔离验收。上述结果不构成生产迁移或公开发布批准。

### 0.2 体验路径（只想看界面的人，到这里就够了）

```bash
# 前置：Node 22+ 与 pnpm 9+（以 l3-web/package.json 为准）
npm i -g pnpm          # 若已有 pnpm 跳过
cd l3-web
pnpm install
pnpm mock:prism        # 终端 1：契约 mock（数据是样例，不是真的）
pnpm dev               # 终端 2：开发服务器
```

浏览器打开终端 2 输出的地址即可。**mock 下的数据是契约样例**——它能让你看界面与交互，
不能证明后端可用。要跑真实业务，回到主线。

### 0.3 三条数据路线，互斥

| 你的情况 | 路线 | 命令位置 |
|---|---|---|
| 只想快速看效果 | **A. 恢复 demo 备份** | §4 |
| 新部署、空库 | B. 建空库 → 起服务 | §4 旁路 |
| 客户已有老库在跑 | C. 什么都不建，只配连接串 | §5 |

**不要混用**：备份恢复过的库再跑建库脚本，会报 `Table already exists`——这不是环境坏了，
是路线重叠了。

---

## 1. 环境要求

| 组件 | 版本 | 检查命令 | 不满足时 |
|---|---|---|---|
| JDK | **17+**（11/8 不行） | `java -version` | 装 https://adoptium.net/temurin/releases/?version=17 |
| Maven | **3.9+（必需）** | `mvn -v` | 装 https://maven.apache.org/download.cgi；解压后把 `bin` 加入 PATH。**发布包只含源码，不含预编译 jar，必须自己构建** |
| MySQL | **8.0**（utf8mb4）+ mysql 命令行客户端 | 见 §4 | 装 MySQL 8 Community（客户端随安装包提供）；记好 root 口令 |
| Node | **22+** + pnpm 9+（仅前端需要） | `node -v; pnpm -v` | 装 Node 22 LTS；`npm i -g pnpm` |

> **MySQL 驱动说明**：本项目发布包只含源码与依赖坐标，**不随包附带 MySQL Connector/J 驱动 jar**。构建时 Maven 会自动从 Maven Central 解析 `mysql:mysql-connector-java:8.0.20`；相关 GPL 许可义务（含不得援引 Universal FOSS Exception 的边界说明）由再分发方自行承接，详见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) §4。若你的构建环境无法访问 Maven Central，请按你们组织的依赖镜像流程自行获取该驱动。

**JDK17 与 JAVA_HOME 一起设置**（最常见坑：装了 17 但 `JAVA_HOME` 还指向 8，`mvn` 会用 8 编译报错）：

```powershell
# Windows
$env:JAVA_HOME = "<JDK17安装目录>"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
```
```bash
# Linux / macOS
export JAVA_HOME=/usr/lib/jvm/jdk-17
export PATH="$JAVA_HOME/bin:$PATH"
```

**端口占用**（本主线需要）：8180 网关 / 8181 认证 / 8187 派单。
全栈另需：8182 监控、8183 报警、8184 测漏、8185 巡检、8186 流程、8188 设施、8189 考核、
8190 GIS、8191 文件、8192 系统、8193 移动、8194 映射台。

**省事的办法**：直接跑自检脚本，缺什么它会告诉你：

```powershell
# Windows（PowerShell）
powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1 -Tier backend
```
```bash
# Linux / macOS
bash scripts/preflight.sh backend
```

自检全绿再往下走；有 FAIL 先按它给的"修复"提示处理。

---

## 2. 获取源码

**获取方式**：发布后从 Release 页下载源码包；有权限的协作者也可从私有仓克隆。当前仓库尚未公开。

```bash
# 方式 A：解压 release 包（推荐给使用者）
unzip l3water-src-0.1.0-m0.zip -d l3water
unzip l3-web-src-0.1.0-m0.zip   -d l3-web
```

```bash
# 方式 B：从内部/私有仓克隆（给有权限的人）
git clone <内部仓库地址> l3water
git clone <内部仓库地址> l3-web
```

目录结构：

```
l3water/            后端 Maven 多模块（api-gateway + 14 个服务 + 6 个共享库）
  scripts/          preflight / run-local / pack-release / 各类校验
  deploy/           环境变量样例、建库脚本、compose（可选）
  db-backup/        demo 数据备份（release 包内已含）
l3-web/             前端（Vue 3 + vite）
```

---

## 3. 构建

```bash
cd l3water
# 公开社区基线：只包含社区模块
mvn -Pcommunity -DskipTests package
```

- **产物**：每个模块 `target/<模块>-0.1.0-m0.jar`（含内嵌 Tomcat，可直接 `java -jar`）
- **首次**会联网下载依赖（几分钟）。国内网络慢时在 `~/.m2/settings.xml` 配镜像（阿里云等）
- **成功标志**：最后出现 `BUILD SUCCESS`；社区为 20 个模块 + 父 POM，共 21 个 reactor 条目
- **已验证**：从 `git archive HEAD` 解压的社区源码包执行上述离线 package 命令通过；这不等同于数据库 restore 或服务启动验收
- **失败排查**：
  - `invalid target release: 17` → `JAVA_HOME` 还指向 JDK8，按 §1 重设
  - `Could not resolve dependencies` → 网络/镜像问题，重试或换镜像
  - 公开包报“子模块目录不存在” → 确认使用 `-Pcommunity`；本基线不包含 enterprise profile 或商业模块
  - 单个模块编译错 → 先跑 `scripts\ci-offline.ps1`（本仓 CI，会明确指出哪个红线/测试红）

`run-local` 固定使用 `community` profile。可用 `bash scripts/run-local.sh --show-profile` 或 `powershell -ExecutionPolicy Bypass -File scripts/run-local.ps1 -ShowProfile` 查看判定，不启动服务。

前端构建（要连后端跑完整页面时）：

```bash
cd l3-web
pnpm install
pnpm dev          # 开发模式，代理指向 8180（见 l3-web/vite.config 的 proxy）
# 或生产构建：pnpm build → dist/ 静态文件交给 nginx
```

---

## 4. 准备数据库（路线 A：恢复 demo 备份，推荐）

### 4.1 恢复前设置（不是可选项，跳过会在半路报错）

先进入 mysql 客户端（**在同一个会话里**执行下面的 SET，再退出——`SET SESSION` 只对当前会话生效，
所以恢复命令要么在本会话内 `source`，要么用下面的 `--init-command` 方式）：

```bash
mysql -u root -p
```
```sql
SET GLOBAL max_allowed_packet = 268435456;   -- 大 INSERT 会被截断
SET SESSION sql_mode = '';                    -- 备份含零日期 '0000-00-00'，严格模式会拒
SET SESSION foreign_key_checks = 0;           -- 表顺序问题
```

或者不交互、一条命令带过去（两种写法等价，选一种）：

```bash
mysql -u root -p --default-character-set=utf8mb4 \
  --init-command="SET SESSION sql_mode=''; SET SESSION foreign_key_checks=0" \
  < db-backup/l3-demo-0.1.0-m0.sql
```

（`SET GLOBAL` 需要 root 或 SUPER 权限，且对后续新连接生效；`--init-command` 只覆盖会话级两项。）

### 4.2 恢复

```bash
mysql -u root -p --default-character-set=utf8mb4 < db-backup/l3-demo-0.1.0-m0.sql
```

**已隔离验收**：本备份已在绑定 `127.0.0.1` 的非生产 MySQL 8.0.46 上恢复，确认 12 张表、
1 个演示账号、3 条事件、`W-0001`/`W-0002` 两张工单和 1 条附件记录。恢复后已执行 §7 的
真实 HTTP 正反例；不要将 demo 备份恢复到业务库。

### 4.3 恢复后自检（三条，缺一条就别往下走）

```sql
SHOW DATABASES LIKE 'sjspipe';                       -- ① 库在
SELECT COUNT(*) FROM sjspipe.sys_user;               -- ② 至少有 admin 一个账号
SELECT COUNT(*) FROM sjspipe.demo_event;             -- ③ demo 业务表有数据
```

**[T4.1 已确认]**：③ 的表名 `demo_event` 与备份实际内容一致（12 张表清单见
`scripts/gen-demo-backup.mjs` 顶部注释；业务表 `demo_*` 与映射严格一致，登录表保留 `sys_user` 原名）。

**启动日志里会出现、但不算故障的三行**：demo 备份的 12 张表不含 `sys_config`，
auth-portal 与 dispatch 各打一行 `SQLSyntaxErrorException`（`l3-sysconfig` 读不到就回落 yml 默认值），
api-gateway 打一行 `No suitable driver`（网关侧那次数据源访问没带 MySQL 驱动）。三条自检过了、
`/vdms/actuator/health` 返回 `UP`，就说明部署是好的，别因为这几行重做一遍。

### 4.4 旁路：路线 B（空库建表）

不想要 demo 数据、只想拿建库骨架：

```bash
mysql -u root -p < deploy/db/example/00-create-databases.sql
# 表结构由 deploy/db/example/generate-schema.mjs 从真库导出（见该目录 README）
```

注意：路线 B 需要你自行准备表结构文件；路线 A 的备份里已含全部所需。

---

## 5. 配置

最小后端需要的环境变量（Windows PowerShell 写法；Linux 用 export）：

```powershell
# 必填：JWT 签名密钥，至少 32 字节；不要使用文档或历史脚本中的样例值
$bytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:L3_JWT_SECRET = [Convert]::ToBase64String($bytes)

# demo 只需要一个隔离数据库；账号口令从受控环境注入
$env:L3_AUTH_DB_URL = "jdbc:mysql://127.0.0.1:3306/sjspipe?useUnicode=true&characterEncoding=UTF-8&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai"
$env:L3_AUTH_DB_USER = "<demo-db-user>"
$env:L3_AUTH_DB_PWD = $env:L3_DEMO_DB_PWD
$env:L3_DISPATCH_DB_URL = $env:L3_AUTH_DB_URL
$env:L3_DISPATCH_DB_USER = $env:L3_AUTH_DB_USER
$env:L3_DISPATCH_DB_PWD = $env:L3_DEMO_DB_PWD
$env:L3_WORK_QUERY_ENGINE = "connector"
$env:L3_WORK_QUERY_MAPPING = "mappings/demo-work-order.yaml"
$env:L3_WORK_WRITE_MAPPING = "mappings/demo-work-order.yaml"
```

`L3_DEMO_DB_PWD` 必须由受控环境预先提供，不要写进仓库、命令参数或日志。demo 不需要 `productdata`、`sde` 或报警库；未设置 `L3_ALARM_DB_URL` 时 dispatch 不装配报警数据源。

也可以把环境变量写进权限受控的 `local.env`，启动时由 `-EnvFile local.env` 注入。完整变量清单见
`deploy/.env.example`；不要提交该文件。

**运行期鉴权前置**：目标库必须存在 `sjspipe.sys_token_revoke`。缺表时吊销查询按 fail-closed 处理，所有需要令牌的请求都会返回 401；空表不影响登录。缺表时由 DBA 执行 `scripts/sql/sys-token-revoke.sql`，不要通过关闭吊销检查绕过。

```bash
# Linux / macOS 等价写法
export L3_JWT_SECRET="$(node -e "console.log(require('crypto').randomBytes(48).toString('base64url'))")"
export L3_AUTH_DB_URL="jdbc:mysql://127.0.0.1:3306/sjspipe?useUnicode=true&characterEncoding=UTF-8&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai"
export L3_AUTH_DB_USER='<demo-db-user>'
export L3_AUTH_DB_PWD="$L3_DEMO_DB_PWD"
export L3_DISPATCH_DB_URL="$L3_AUTH_DB_URL"
export L3_DISPATCH_DB_USER="$L3_AUTH_DB_USER"
export L3_DISPATCH_DB_PWD="$L3_DEMO_DB_PWD"
export L3_WORK_QUERY_ENGINE='connector'
export L3_WORK_QUERY_MAPPING='mappings/demo-work-order.yaml'
export L3_WORK_WRITE_MAPPING='mappings/demo-work-order.yaml'
```

**可选**：

| 变量 | 用途 | 不配会怎样 |
|---|---|---|
| `L3_MAPPING_DIR` | 客户现场覆盖映射目录 | 只用随包 demo 映射（够跑 demo） |
| `L3_LICENSE_FILE` / `L3_LICENSE_PUBKEY` | 商业授权（映射台 8194） | **映射台全部 403**，其余服务不受影响；诊断见 `GET /vdms/mapping/license` |

**路线 C（客户存量库）**：不建库、不恢复，只把认证和派单数据源指向客户库，
映射由 FDE 现场配置进 `L3_MAPPING_DIR`。**迁移前必须先备份客户库**。

### 5.1 商业映射控制台（集成商可选，非 Docker）

> 状态：控制台真实 HTTP 写链已通过；mapping-console → dispatch → 非生产 MySQL 的完整消费链仍待联调。
> 社区源码包不含该服务；使用完整企业仓构建：`mvn -DskipTests -pl mapping-console-service -am package`。

1. 准备一个只允许 mapping-console 与 dispatch 服务账号写入的目录，例如 `/opt/l3/mapping-data`。
2. 两个服务配置同一个 `L3_MAPPING_DIR`；dispatch 同时设置：
   ```bash
   export L3_WORK_QUERY_ENGINE=connector
   # file: 路径只用于确定 mapping id；权威内容来自 .releases/<id>/active.json 与不可变载荷
   export L3_WORK_QUERY_MAPPING=file:/opt/l3/mapping-data/work-order.yaml
   ```
3. 映射控制台配置 `L3_LICENSE_FILE` 与 `L3_LICENSE_PUBKEY`；JWT secret 必须与认证服务一致。
4. DBA 在目标库执行 `scripts/sql/mapping-console-permissions.sql`，给提交人分配“映射编辑”，给审批人分配“映射审批/发布/回滚”。审批人必须与提交人不同。
5. 操作顺序：保存草稿 → 第二人审批发布 → 等待 dispatch 最多约 5 秒轮询 → 在控制台核对消费者 releaseId/hash → 需要时回滚到已发布版本。
6. 回滚只允许存在 COMMITTED 发布记录的版本；从未发布的草稿不能回滚。`active.json` 必须是九字段且 `state=COMMITTED`，`PREPARED` 不是生效版本。

---

## 6. 启动

demo 主线只需要认证、派单和网关三个服务。先确认 §5 的环境变量已注入，再在 `l3water` 目录执行：

```bash
# Linux / macOS
java -jar auth-portal-service/target/auth-portal-service-0.1.0-m0.jar --server.address=127.0.0.1 &
java -jar dispatch-service/target/dispatch-service-0.1.0-m0.jar --server.address=127.0.0.1 &
java -jar api-gateway/target/api-gateway-0.1.0-m0.jar --server.address=127.0.0.1 &
```
```powershell
# Windows：用 Start-Process（`&` 在 PS 里不是后台运行）
Start-Process java -ArgumentList '-jar','auth-portal-service/target/auth-portal-service-0.1.0-m0.jar','--server.address=127.0.0.1'
Start-Process java -ArgumentList '-jar','dispatch-service/target/dispatch-service-0.1.0-m0.jar','--server.address=127.0.0.1'
Start-Process java -ArgumentList '-jar','api-gateway/target/api-gateway-0.1.0-m0.jar','--server.address=127.0.0.1'
```

- 端口：认证 `8181`、派单 `8187`、网关 `8180`；context-path 均为 `/vdms`。
- **`--server.address` 不要省**：Spring Boot 不传时绑 `0.0.0.0`（含 IPv6 通配），
  而 §7.2 的 demo 口令就写在本文档里，局域网同网段的人可以直接拿它登录。
  `run-local.sh` / `run-local.ps1` 已默认收敛到 `127.0.0.1`（要放开用
  `L3_BIND_ADDRESS=0.0.0.0` / `-BindAddress 0.0.0.0`），手工敲上面三条命令时同理。
  确实要对外提供服务，先改掉 demo 口令并处理好防火墙。
- 日志由启动终端或重定向文件保存；停止时结束这三个进程。
- `scripts/run-local.ps1 -Tier backend` / `scripts/run-local.sh backend` 是上面三服务命令的等价便捷入口，固定使用 `community` profile；`-Tier full` 才是完整后端路径。
- 社区源码包先按 §3 用 `-Pcommunity` 构建。服务启动只校验结构，不会执行 `db/migration/` 增量。

---

## 7. 验证

集成商交付验收使用 [docs/INTEGRATOR-ACCEPTANCE.md](docs/INTEGRATOR-ACCEPTANCE.md)，逐项填写命令、输出和证据位置。

### 7.1 服务活着（查各服务自己的健康端点，不是网关）

每个服务有独立 context-path `/vdms`，健康端点在各服务端口上：

```bash
curl http://127.0.0.1:8181/vdms/actuator/health   # 认证
curl http://127.0.0.1:8187/vdms/actuator/health   # 派单
# 期望：{"status":"UP",...}
```

> **注意**：网关 8180 的 `/actuator/health` 不返回 UP——网关对未绑定微服务的路径返回
> 结构化 404（`{"code":1,"msg":"NOT_FOUND: no microservice is bound to ..."}`），这是路由逻辑
> 生效的表现，不是故障。判断网关活没活，看它能不能转发（§7.2 登录就是一次转发验证）。

### 7.2 登录（贯穿网关 → 认证服务的真实链路）

```bash
curl -s -X POST http://127.0.0.1:8180/vdms/auth/login/doLogin \
  -H "Content-Type: application/x-www-form-urlencoded" \
  --data-urlencode "username=admin" \
  --data-urlencode "userpwd=Demo@2026"
```

返回体 `data.token` 为非空字符串即成功——这同时验证了网关转发、认证服务、数据库三环。
**首次登录后口令自动从 `{plain}` 升级为 pbkdf2 并写回**——既定安全行为，不是异常。

`AuthController.doLogin` 收的是 `@RequestParam`（表单字段），不是 JSON body。
按 `application/json` 发会得到 `{"code":1,"msg":"登录失败,用户名密码有误!"}` 且 HTTP 仍是 200——
那是字段没绑上，不是口令错，也不是链路故障；前端登录同样走表单字段
（l3-web `src/api/user.ts` 注明“不是 JSON”），所以页面上能登录、改用 JSON 发 curl 却失败，
只能是编码不对。

### 7.3 映射引擎：从 demo 数据看到工单列表

映射引擎已接入 dispatch 工单列表（见 §9）。切到 `connector` 引擎即可用 demo 备份真跑：

```bash
# 起 dispatch 时加三个变量（demo 环境）
L3_WORK_QUERY_ENGINE=connector
L3_WORK_QUERY_MAPPING=mappings/demo-work-order.yaml
L3_WORK_WRITE_MAPPING=mappings/demo-work-order.yaml

# 登录拿 token 后查测漏任务单（六域之一；其余 workEquip/workRepair/... 同理）
curl -H "Authorization: Bearer <token>" \
  "http://127.0.0.1:8180/vdms/workLeak/listPage?pageNo=1&pageSize=10"
```

期望：返回 `demo_work_leak` 的 2 条演示工单（`W-0001`/`W-0002`）；详情使用 `GET /vdms/workLeak/detail?id=W-0001`。客户现场则把
`L3_WORK_QUERY_MAPPING` 指向真实映射文件（`file:` 前缀），引擎代码一行不改。

这一步验的是接口层。浏览器任务工作台在 demo 数据下的表现与列名口径有关，见 §9 第二条，
不要用页面截图代替这里的返回体。

不连库也能自证映射正确性：

```bash
cd l3water
mvn -o -pl l3-connector test -Dtest=DemoMappingsTest
```

### 7.4 尺度门禁在工作（给维护者）

```bash
node scripts/check-no-real-schema.mjs
# [尺度门禁] 通过：N 个文件，未发现真实客户库结构
```

---

## 8. 故障排查（九个高频坑）

| 现象 | 原因 | 处理 |
|---|---|---|
| 中文变 `???` | 客户端字符集不是 utf8mb4 | 恢复命令加 `--default-character-set=utf8mb4` |
| `Packet too large` / 恢复中断 | `max_allowed_packet` 太小 | §4.1 的 `SET GLOBAL`，重连后重试 |
| `Incorrect datetime value: '0000-00-00'` | 严格 `sql_mode` | §4.1 的 `SET SESSION sql_mode=''` |
| `The user specified as a definer does not exist` | 视图/触发器带原账号 | 备份生成时已剥离 DEFINER；仍出现则确认用的是发布备份 |
| `GTID_PURGED can only be set when GTID_EXECUTED is empty` | 目标库有 GTID 历史 | 让出包方用 `--set-gtid-purged=OFF` 重出（已含在流程里） |
| 恢复到一半 `Duplicate entry` | 目标库非空 | **破坏性操作**：先确认目标只是隔离 demo 库且没有要保留的数据，再单独重建配置的 demo 数据库；不要对 `productdata`、`sde` 或任何生产库执行批量删除 |
| 登录报时区偏移 8 小时 | JDBC URL 没写时区 | URL 加 `serverTimezone=Asia/Shanghai`（§5 样例已含） |
| 登录 HTTP 200 但 `code=1`、`msg=登录失败,用户名密码有误!` | 用 `application/json` 发登录，而 `doLogin` 只收表单字段 | 按 §7.2 用 `application/x-www-form-urlencoded`；不是口令错 |
| 浏览器登录 403 `Invalid CORS request`，同一请求 curl 却 200 | 反代改写了 `Host`，浏览器 `Origin` 与后端看到的 `Host` 不再同源 | 反代保留原始 Host（`deploy/nginx/default.conf` 已写 `proxy_set_header Host $host`）；自建代理漏掉这行是最常见原因 |

**映射台 403 专区**（8194）：`GET /vdms/mapping/license` 永远可访问（只要登录），
返回的 `state/message` 会告诉你缺什么：ABSENT=没配授权、EXPIRED=过期、
BAD_SIGNATURE=公钥不匹配或文件被改。公开兼容边界见 `COMMERCIAL-COMPATIBILITY.md`；私有控制台部署细节不进入社区包。

**仍解决不了**：带上 `logs/<服务>.log` 最后 50 行提 issue；日志里没有对应记录的，
先确认请求真的到达了该服务（网关转发关系见 §1 端口表）。

---

## 9. 已知边界（诚实清单）

- **demo 已在隔离 MySQL 8.0.46 上验收**：12 表恢复、登录、会话、`W-0001`/`W-0002`、
  附件正反例和令牌吊销均已通过；结果不覆盖生产迁移、其他服务或真实客户 schema。
- **demo 映射用别名把库侧列名对准契约列名**：`mappings/demo-work-order.yaml` 仍保留
  `select t.*`（排查时看得见源列），通配之后按域补契约别名——主键 `Leak_ID`/`RepairForm_ID`/
  `Repair_ID`/`RiunWateForm_ID`/`Location_ID`/`CutWater_ID`，以及 `Code`/`Task_State`/
  `Send_Time`、三个地址键 `Leak_addr`/`Addr`/`Location_Addr`、派生的 `OperatorName`
  （别名值取自公开契约 `contracts/dispatch-work-query.openapi.yaml` 与 `l3-web` 的列定义）。
  前端任务工作台按老库列名取值，所以这些别名是浏览器里工单页可用的前提。
  **唯一的例外是"要求完成时间"那一列**：demo 六表没有列语义对应的字段，映射用
  `NULL as <limitKey>` 兜住键名，页面渲染「—」。这是**数据边界**（demo 备份没这列），
  不是键名缺陷——要出真值就改 demo 备份表结构，或在客户映射里把它指向真列，两侧都不用改 Java。
  目前这一层的证据是编译层与单测（`WorkOrderMappingTest#契约别名六域齐全` 断言六域别名齐全、
  编译产物里不残留 `${`）；带这套映射的浏览器工单页复验尚未跑完，见本节末「工单页浏览器复验」。
- **映射载体的尺度口径**：来源侧（表名、来源列、关联）在 demo 映射里全虚构，别名侧按公开契约。
  结构知识才是护城河，响应键名是本仓已公开的契约列名；把库里的叫法对准契约的叫法正是映射的存在理由。
  可执行口径见 `l3-connector` 的 `DemoMappingsTest#demo不含真实结构`
  （`SYNTHETIC_SOURCE` 逐列核对来源位）与 `MAPPING-COOKBOOK.md`。
- **`db/migration/` 的 0.1.0-m0/m1 与 `run-local.sh full` 面向既有旧库**：迁移脚本的 precheck
  要求 `bpm_version_deploy_log`（full 档的 bpm-adapter 还要求 `bpm_definition_version.ACTDEPLOYID`、
  `l3_form_binding`），demo 备份的 12 张表都不含这些旧表，所以在空库和 demo 库上执行
  `apply-migrations --to 0.1.0-m0/m1` 都会被拒（`ERROR 1644 … 缺少 bpm_version_deploy_log`）。
  这不是部署失败：社区体验按 §4 路线 A 恢复 demo 备份建库即可，`dry-run` 与 `status` 仍可用；
  增量迁移与 full 档属既有系统升级路径，需要旧库做底座。
- **映射引擎已接入 dispatch 工单列表**（`SwitchableWorkQuery`，通过 `L3_WORK_QUERY_ENGINE` 切换）：
  - `legacy`（默认）→ 老实现直查真实表，适合客户现场
  - `connector` → 走 YAML 映射；开源环境配 `L3_WORK_QUERY_ENGINE=connector`（默认映射
    `mappings/demo-work-order.yaml`）即可用 demo 备份里的 `demo_work_*` 数据取到列表接口响应
    （页面表现见本节第二条）
  - 客户现场用真实映射：`L3_WORK_QUERY_MAPPING=file:/opt/l3/mappings/work-order.yaml`
- **`leak`/`system` 等服务的业务表不在 demo 备份内**（`leaktask`/`sys_menu` 等）——
  这些菜单会报"表不存在"，属预期；demo 链路走的是上面的工单列表（映射引擎）。
- **映射发布当前是单机受控共享目录实现**：mapping-console 与 dispatch 必须访问同一 `L3_MAPPING_DIR`；跨主机 DB 注册表、消费者确认 SLA 与 Docker 多实例均暂缓。Windows 下映射根只能允许服务账号写入。
- **映射台（8194）不在开源 release 内**：它是商业 L2（`-Penterprise` 模块）。
  开源用户能看到 demo 映射文件、能跑映射引擎测试，但看不到"改映射看效果"的界面。
- `demo-*` 映射是**结构演示**，业务语义虚构；真实客户映射由 FDE 现场配置，不在发布包里。
- 版本错配（源码 ≠ 备份）会出现"字段不存在"——两者必须成对使用。
- **工单页浏览器复验**：本节第二条的别名口径随第 3 版候选一起重打包，隔离环境上的浏览器
  工单列表/详情复验在复验收（C6-REACCEPT）里跑；跑完前不要把工单页写成"已验收"。
