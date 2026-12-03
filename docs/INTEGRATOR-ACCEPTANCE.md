# 集成商验收清单

> 适用：开发者或集成商在非生产环境验证社区源码包。每项必须填写实际命令、输出、时间与证据位置；未执行项不得标记通过。
>
> 发布版本：`0.1.0-m0`
> 源码基线：`0.1.0-m0` 候选源码（尚未创建公开 tag/Release）
> demo 备份：`l3-demo-0.1.0-m0.sql`

## 0. 验收信息

| 项 | 填写 |
|---|---|
| 验收人 / 角色 | |
| 验收日期 | |
| 操作系统 / JDK / Maven / Node / pnpm | |
| MySQL 版本与字符集 | |
| 源码 commit / 下载包 SHA-256 | |
| 备份 SHA-256 | |
| 是否非生产环境 | |

## 1. 包与版本一致性

| # | 检查项 | 通过判据 | 结果 | 证据位置 |
|---|---|---|---|---|
| 1.1 | 首发组件版本 | 后端 POM、前端 `package.json`、发布 manifest 均为 `0.1.0-m0` | ☐ | |
| 1.2 | 备份版本 | 文件名与 `DEPLOY.md`、manifest 一致 | ☐ | |
| 1.3 | 包校验值 | 按 `RELEASE-MANIFEST.txt` 重算 SHA-256，全部一致 | ☐ | |
| 1.4 | 发布范围 | 包内只有 manifest 声明的资产；不含 `l3-commercial`、`mapping-console-service` 或移动端（除非 manifest 明确声明） | ☐ | |
| 1.5 | 占位资产 | 正式包无 `PLACEHOLDER` 备份 | ☐ | |
| 1.6 | 版本与迁移门禁 | `node scripts/check-version-consistency.mjs` 退出 0；平台、契约、备份、manifest 和迁移目录结构一致 | ☐ | |

## 2. 构建

| # | 检查项 | 命令 / 通过判据 | 结果 | 证据位置 |
|---|---|---|---|---|
| 2.1 | 环境自检 | `bash scripts/preflight.sh backend` 或 `powershell -ExecutionPolicy Bypass -File scripts/preflight.ps1 -Tier backend` 退出 0 | ☐ | |
| 2.2 | Node 门槛 | frontend preflight 必须拒绝 Node 20，并接受 Node 22+；backend preflight 不把 Node 作为前置 | ☐ | |
| 2.3 | 社区构建 | `mvn -Pcommunity -DskipTests package` 退出 0，且 reactor 不含商业模块 | ☐ | |
| 2.4 | 后端测试 | `scripts/ci-offline.bat -Offline` 或等价 Maven verify 退出 0 | ☐ | |
| 2.5 | 前端校验 | `pnpm ci:offline` 退出 0，跳过项单列，不计为通过 | ☐ | |
| 2.6 | 干净环境 | 不依赖作者目录、`.tools` 或本机私有 Maven 仓也能完成构建 | ☐ | |

## 3. 数据库恢复

| # | 检查项 | 通过判据 | 结果 | 证据位置 |
|---|---|---|---|---|
| 3.1 | 恢复前检查 | 目标库为空或已备份；字符集为 `utf8mb4`；未连接生产库 | ☐ | |
| 3.2 | 恢复命令 | 按 `DEPLOY.md` §4 执行，退出 0，无未处理错误 | ☐ | |
| 3.3 | 表与种子 | demo 表数量、主键和种子行数与备份声明一致 | ☐ | |
| 3.4 | 升级边界 | 如从旧版本升级，使用手工增量 SQL；已记录备份、执行结果与回退限制 | ☐ | |
| 3.5 | 升级演练 | 按 [../UPGRADE.md](../UPGRADE.md) 与本清单完成非生产备份、增量、验证和回退；未执行项不计通过 | ☐ | |
| 3.6 | 相邻版本增量 | 在独立非生产 MySQL 上按 m0→m1 顺序执行 precheck、增量、verify、台账和幂等复跑；明确破坏性变更不自动回退 | ☐ | |

## 4. 服务与真实链路

| # | 检查项 | 通过判据 | 结果 | 证据位置 |
|---|---|---|---|---|
| 4.1 | 最小服务 | 认证 8181、派单 8187、网关 8180 均启动 | ☐ | |
| 4.2 | 健康检查 | `curl http://127.0.0.1:8181/vdms/actuator/health` 与 `8187` 同路径返回 `status=UP` | ☐ | |
| 4.3 | 登录 | 按 `DEPLOY.md` §7.2 经网关登录成功，返回 token | ☐ | |
| 4.4 | 工单列表 | `L3_WORK_QUERY_ENGINE=connector` 下返回 `W-0001`、`W-0002` | ☐ | |
| 4.5 | 映射自证 | 第二套虚构 schema 在隔离 MySQL 上完成 `check/test`，覆盖校验、预览、查询、激活、回退和坏指针 last-good | ☐ | |
| 4.6 | 前端真实模式 | `VITE_API_MODE=legacy` 下完成登录与一条真实业务链，不以 Prism 结果代替 | ☐ | |

## 5. 安全负例

| # | 检查项 | 通过判据 | 结果 | 证据位置 |
|---|---|---|---|---|
| 5.1 | 未登录访问 | 受保护接口拒绝，未返回业务数据 | ☐ | |
| 5.2 | 过期 / 伪造 token | 认证失败，未写入业务数据 | ☐ | |
| 5.3 | 越权资源 | 访问他人附件或未授权 mapping 被拒绝 | ☐ | |
| 5.4 | License 边界 | 社区包不含授权实现；商业功能未因缺省放行 | ☐ | |
| 5.5 | 日志检查 | 日志无明文密码、完整 token、真实客户数据 | ☐ | |

## 6. 回退与问题记录

| # | 检查项 | 通过判据 | 结果 | 证据位置 |
|---|---|---|---|---|
| 6.1 | 应用回退 | 可切回上一 tag 的 jar，配置与数据库兼容性已说明 | ☐ | |
| 6.2 | 数据库回退 | 已备份；高风险变更明确为不自动回退，DBA 方案可执行；成对回退边界按 [../UPGRADE.md](../UPGRADE.md) 复核 | ☐ | |
| 6.3 | 问题模板 | 记录版本、环境、复现步骤、期望/实际结果、日志和脱敏证据 | ☐ | |

## 7. 架构与扩展复现

> 初始状态全部未勾选。执行人须记录实际命令、输出、版本与证据；示例编译通过不得替代运行接线验收。

| # | 检查项 | 通过判据 | 结果 | 证据位置 |
|---|---|---|---|---|
| 7.1 | reactor 边界 | `mvn -Pcommunity help:evaluate -Dexpression=project.modules -q -DforceStdout` 列出 20 个模块；根 POM 不含 enterprise profile 或商业模块 | ☐ | |
| 7.2 | 平台版本 | 父 POM 为 `0.1.0-m0`、Java 17、Boot 3.2.12、Cloud 2023.0.4 | ☐ | |
| 7.3 | 公共文档复核 | 对照 [../ARCHITECTURE.md](../ARCHITECTURE.md) 与 [../docs/STABLE-API-SPI.md](../docs/STABLE-API-SPI.md)，确认 seed、候选和已冻结 SPI 的边界 | ☐ | |
| 7.4 | Java 示例构建 | 先执行 `mvn -Pcommunity -DskipTests install`，再执行 `mvn -f examples/extensions/pom.xml test`，退出 0 | ☐ | |
| 7.5 | 元数据覆盖 | `YamlFieldSchemaProviderTest` 验证独立 classpath baseDir、索引、字段顺序与可选属性；未声称自动合并社区表单 | ☐ | |
| 7.6 | connector 边界 | `FakeWorkOrderConnectorTest` 通过；运行链路确认 dispatch 仍显式选择实现，未声称 fake 自动发现 | ☐ | |
| 7.7 | EventConnector 状态 | 确认当前仅 seed/未生产接线；如需切换，另有业务接线与回归证据 | ☐ | |
| 7.8 | 网关安全边界 | 直连网关不能替代下游认证；无 token 401、无写权限 403、未绑定路由 JSON 404 分别验证 | ☐ | |
| 7.9 | 前端纯逻辑 | 在 `../l3-web` 执行 `pnpm exec vitest run src/modules/lowcode/form-preview/__tests__/formSchema.test.ts` 与 `pnpm typecheck`；未标记为 SFC/浏览器验收 | ☐ | |
| 7.10 | 契约与回退 | 真源/镜像一致；混合 envelope、typed core/legacy map、增量 SQL 与成对 rollback 均按 [../CONTRACT-COMPATIBILITY.md](../CONTRACT-COMPATIBILITY.md) 复核 | ☐ | |
| 7.11 | 公开文档门禁 | `node scripts/check-public-docs.mjs` 退出 0；无作者绝对路径、私有地址、凭据或客户数据 | ☐ | |
| 7.12 | 首批稳定 API/SPI | 按 [../docs/STABLE-API-SPI.md](../docs/STABLE-API-SPI.md) 核对签名、空态、错误码、映射格式和发布目录；变更时同步清单与回归 | ☐ | |

## 验收结论

- [ ] 通过
- [ ] 有条件通过
- [ ] 不通过

未通过项 / 后续动作：

```text

```

验收人签字：

```text

```
