# 商业制品兼容与客户退出

> 状态：`0.1.0-m0` 公开 staging 草案。当前没有已发布的商业 jar/npm 包或私有制品仓；首批稳定 API/SPI 见 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md)，未列入项仍为候选。本文不构成商业 SLA、许可授予或合同承诺。

## 1. 当前兼容事实

| 层面 | 当前标识/状态 | 说明 |
|---|---|---|
| 社区核心 | `0.1.0-m0` 公开 staging 基线 | commit 见仓外 `community-source-manifest.json`；未创建公开 tag/Release |
| OpenAPI 契约戳 | `0.11.0-valveplan` | 真源在 `../l3-web/contracts/`；与平台版本分开管理 |
| demo schema | `demo-0.1.0-m0` | 12 表文本备份已在隔离 MySQL 8.0.46 恢复，并完成真实 HTTP 正负例验收；不等于生产迁移批准 |
| `l3-commercial` | 商业制品版本未分配 | 源码在独立私有仓；私有仓与私有 Maven 制品未落地 |
| `mapping-console-service` | 商业制品版本未分配 | 源码在独立私有仓；真实数据库与浏览器验收未完成 |
| 联合回归 | 企业离线 CI | 覆盖授权、映射存储/控制器、实例登记和消费侧 last-good；不等于生产兼容验收 |
| 稳定 API/SPI | 首批清单已冻结 | 仅覆盖 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md)；商业制品必须声明所依赖的清单版本，清单外项仍为候选 |

因此当前唯一可记录的组合是“公开社区 staging 基线 + 私有商业源码候选”，不能填写为已发布的兼容版本对。

## 2. 兼容声明格式

每个商业制品必须在发布前填写以下字段；缺一项即视为未声明兼容，不得进入正式发布包。

| 字段 | 要求 |
|---|---|
| 商业制品坐标与版本 | groupId/artifactId/version、制品校验值、私有仓来源 |
| 社区核心 | 精确 tag/commit，不只写 `latest` 或版本区间 |
| 契约戳 | OpenAPI 契约版本与生成类型版本 |
| 数据库/schema | 基线或增量 Release ID、前置结构、是否需数据回填 |
| API/SPI | 所依赖的公开接口与稳定清单版本；未冻结项显式标为候选 |
| 配置 | 必需键、默认值、废弃/重命名行为和 `l3.mapping.dir`、`l3.license.*` 等部署依赖 |
| 授权 | feature code、edition、实例上限、公钥轮换要求 |
| 联合回归 | 核心/商业版本对、命令、结果、跳过项和证据位置 |
| 回退对 | 上一兼容核心 tag 与商业制品版本；禁止单侧未知混合 |
| 支持窗口 | 社区支持政策与商业合同支持窗口分别记录 |

兼容判断由发布/平台维护者汇总，商业/FDE 负责人联合验证。没有机器可读兼容声明时，发布流程必须人工阻止不兼容组合，不能依赖运维记忆。

## 3. 当前行为与诊断

| 场景 | 当前实现行为 | 运行诊断/验收边界 |
|---|---|---|
| license 缺失、空、不可读、格式错误、签名错误、未生效或过期 | 授权装载链路返回 absent/malformed 或验签状态；`FeatureGate` 默认拒绝 | 映射控制台可启动，但业务端点返回 403；`GET /mapping/license` 需有效令牌，可查看 state、原因、到期、特性与实例数 |
| 授权公钥无法解析 | 返回 malformed，并记录部署配置错误 | 检查 `l3.license.pubkey`；不得误判为采购问题 |
| 实例数超过授权上限 | `LicenseStartup` 抛 `IllegalStateException`，Spring Boot 启动失败 | 检查 `/mapping/license` 的 active/max 与共享 mapping 目录；可计数时不得绕过限制 |
| 无法执行实例计数 | 未配置 mapping 目录或目录不可写时告警放行，`instancesEnforced=false` | 此时 maxInstances 未被强制执行；运维必须修复目录配置并重新验证，不能把告警放行当成硬限制已生效 |
| 私有制品缺失 | 当前没有自定义诊断层；Maven/Gradle 依赖解析失败 | 正式发布前补私有仓、坐标和可诊断错误；不得用社区源码代替私有制品 |
| 核心与商业版本不兼容 | 当前没有自动版本配对门禁 | 发布流程按第 2 节人工阻止；自动兼容检查仍是待实现项 |
| 离线环境 | Ed25519 验签在本地完成，不依赖远程停机或云回连 | 授权文件与公钥必须随受控部署配置提供；不得加入远程 kill switch |
| mapping 发布 CAS 冲突 | `MappingStore` 校验 expected version/hash；控制器返回 HTTP 409 | 重新读取 active 状态后再审批，不得强制覆盖 |
| mapping 加载失败 | 社区消费侧保留 last-good，不静默切换到坏版本 | `MappingReleaseReader`、`SwitchableWorkQuery` 已通过 MAP-01 的 H2/隔离 MySQL 与干净副本验收；商业控制台联合验收仍待完成 |
| mapping 回滚 | 社区 CLI 提交 `ROLLBACK` 指针并热切换；商业控制台另需双人审批与 expected version/hash | MAP-01 已验证版本 1→2→1；商业控制台真实消费者与业务查询联合验收仍待完成 |

证据入口位于私有仓，不随公开包分发：`LicenseVerifier`、`FeatureGate`、`LicenseConfig`、`LicenseStartup`、`MappingController`、`MappingStore`。

## 4. 联合回归要求

每个核心或商业制品变更至少覆盖：

1. 授权缺失、篡改、过期、未生效、公钥轮换、特性缺失与实例上限；
2. mapping 保存、校验、预览、双人审批发布、CAS 冲突和历史回滚；
3. 社区 connector 对 active/COMMITTED 的消费、坏版本拒绝与 last-good 保持；
4. 登录、工单查询和适用的写入授权；不以 Mock 成功替代真实后端；
5. 独立非生产 MySQL 的恢复、升级、回退与业务验证；
6. 核心/商业整体升级和整体回退，确认不存在未知混合状态。

现有测试路径包括 `LicenseVerifierTest`、`InstanceRegistryTest`、`MappingStoreTest`、`MappingControllerTest`、`SwitchableWorkQueryReleaseTest` 与 `ReferenceMappingClosureTest`。测试通过只证明当前源码行为，不证明私有制品可分发性、真实数据库兼容或合同有效性。

## 5. 客户配置、mapping、数据与 overlay 导出

当前没有自动导出命令。以下为交付前必须演练并写入合同的手工清单；停止支持后不得以删除数据或配置作为授权措施。

### 导出包内容

- 社区核心 tag/commit、商业制品坐标/版本、契约戳、schema/迁移 Release ID 与校验值；
- 部署配置的非秘密项、环境变量名、秘密值轮换/移交方式（秘密不写入导出包）；
- `l3.mapping.dir` 下的活动 `id.yaml`、`.versions/`、`.releases/`、`.outbox/` 与 `.audit/`；`.mapping.lock` 是运行锁，不纳入交付；
- 客户 overlay 源码、构建脚本、依赖锁定文件和对应 SBOM/NOTICE；
- 客户数据库的合同范围内结构、mapping 与数据备份，以及恢复和业务验证记录；
- license/公钥的交接说明只记录受控位置与轮换流程，不把私钥写入包。

### 导出与恢复步骤

1. 停止 mapping 写入和消费者切换，记录 active release、版本、hash、审计截止时间和备份标识。
2. 按客户合同范围导出；真实客户 mapping、数据和生产 DDL 留在客户私有环境，不进入社区仓。
3. 对文件逐一计算 SHA256，形成清单；核对 `.versions` manifest 与 `.releases` 记录。
4. 在隔离目录恢复 mapping 目录，使用目标兼容对启动消费者，验证 active/COMMITTED 和 last-good。
5. 在独立非生产数据库恢复数据，执行登录、工单、mapping 查询与回退验证。
6. 由客户/集成商双方签收导出清单、不可恢复项、秘密轮换和后续维护责任。

恢复失败时停止写入，保留现场并按上一兼容对回退；不得只回退核心或只回退商业制品后继续生产使用。

## 6. 合同/FAQ 待确认边界

- 已交付数据、mapping、配置和 overlay 的归属、格式、导出费用与保存期限；
- 停止支持、续费、暂停授权、公钥轮换和白标期间的服务边界；
- 商业制品再分发、源码托管、客户自行维护和第三方集成商的授权范围；
- 官方名称、Logo、背书和案例引用许可；代码许可不自动授予这些权利；
- 核心/商业升级窗口、通知义务、联合回归责任和回退费用。

上述事项必须由法务/商务确认后才能成为合同或公开 FAQ 条款。当前文档只定义技术执行边界，不替代合同。
