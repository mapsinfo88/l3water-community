# 参与贡献 · l3water

## 先读

1. [README.md](README.md)：工程范围与快速开始。
2. [ARCHITECTURE.md](ARCHITECTURE.md)：当前架构边界与公开接口候选。
3. [DEPLOY.md](DEPLOY.md)：本地部署和真实链路验证。

## 开发前置

- JDK 17+，设置 `JAVA_HOME`。
- Maven 3.9+，加入 PATH，或设置 `MAVEN_HOME`。
- Node.js 22+（运行架构与契约校验脚本时需要）。
- MySQL 8（只有运行真实数据库链路时需要）。

```bash
mvn -Pcommunity -DskipTests package
node scripts/check-arch-rules.mjs
node scripts/verify-contracts.mjs
```

Windows 提交前门禁：

```powershell
scripts\ci-offline.bat -Offline
```

## 架构红线

| 规则 | 内容 |
|---|---|
| R1 | 新增接口禁止返回无类型 `Map<String,Object>`，使用 record/DTO。 |
| R2 | 禁止复制样板类；优先从共享 starter 继承。 |
| R3 | 新增 SQL 禁止散落在 Controller，只允许进入 `Jdbc*Query` / Connector / mapping。 |
| R4 | 前端禁止新增 legacy 物理列名硬编码，由前端 CI 校验。 |
| R5 | `act_*` 表引用只允许出现在 `l3-act` / BPM 适配边界。 |
| R6 | 不新增跨服务 `act_*` 联查。 |

基线只降不升。完成收编后才允许运行对应脚本的 `--update-baseline` 下调基线。

## 改动纪律

- 元数据以 `l3-metadata` 为单一真源，不散落到代码或数据库。
- 契约真源在 `../l3-web/contracts/`；本仓 `contracts/` 只由同步脚本写入，不手改。
- 真实数据库测试必须回滚或隔离，不连接生产库，不留脏数据。
- 密码、token、真实客户数据只走环境变量或忽略文件，日志中掩码。
- 文档当前口径需要纠正时可直接修正；历史记录只文末追加，不覆盖既有证据。
- 提交前运行离线 CI；契约改动需与前端镜像同步。

## 提交说明

格式：`type(scope): 一句话`。

`type` 使用 `feat` / `fix` / `refactor` / `chore` / `docs` / `style`。一个提交只做一件事；跨仓契约改动同批提交。
