# 契约与兼容性

> 基线：`0.1.0-m0`。本文是当前 wire 事实和操作纪律；首批 stable Java API/SPI 已冻结于 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md)，完整 HTTP 契约仍以 OpenAPI 真源为准。弃用时限和支持窗口尚未冻结。

## 1. OpenAPI 真源与只读镜像

- 真源：相邻前端仓 `../l3-web/contracts/`。
- 后端镜像：本仓 `contracts/`，只供后端校验/构建读取，**不手工编辑**。
- 契约版本戳与平台版本分开；不要用平台版本批量改写历史 `info.version`。
- 镜像同步说明见 [contracts/README.md](contracts/README.md)。

契约变更顺序：

```bash
# 在 ../l3-web 仓
node scripts/contract.mjs check
node scripts/contract.mjs lint
node scripts/contract.mjs gen
node scripts/sync-contracts.mjs write
node scripts/sync-contracts.mjs check

# 在 l3water 仓
node scripts/verify-contracts.mjs
```

生成类型也不手改。修改 wire 前先更新真源、样例和消费端，再同步镜像；同一个交付批次核对两仓。不得把凭据、真实客户数据或作者机器路径写入契约。

## 2. 响应不是单一信封

| 形态 | 当前例子 | 成功/失败判定 |
|---|---|---|
| `{code,msg,data}` | 六类工单 list/detail、部分 legacy 接口 | HTTP 200 内 `code=0` 成功，`code=1` 业务失败；`data` 可为 null |
| `{result,message}` | 部分 dispatch 动作、报警/系统兼容接口 | `result="success"` 成功，`result="fail"` 失败；不能只找 `code` |
| 裸对象/裸数组 | `/vdms/meta/forms`、表单详情及多个读接口 | 按端点约定判断；没有 `data` 包装 |
| 文本/二进制 | 少数直写文本接口、附件下载 | 按端点约定，不能强行 JSON 解析 |

即使 HTTP 200，也可能是业务失败；有些历史异常路径还可能与成功路径共用 200。前端现有分类器同时识别 `code`、`result` 和裸 JSON，见 `../l3-web/src/api/adapters/envelope.ts`。集成商不能用一个全局解包函数覆盖所有端点。

### 表单契约特例

- `GET /vdms/meta/forms`：裸字符串数组。
- `GET /vdms/meta/forms/{formId}`：裸对象；未知 formId 返回 HTTP 404。
- 顶层键顺序为 `formId,title,fields`；字段顺序即 YAML 顺序。
- 字段基础键为 `key,type,label`；`required=false`、空 hint/unit、未配置可选属性不出现在 JSON。
- 证据：[MetaFormController.java](system-service/src/main/java/com/l3water/system/web/MetaFormController.java)、[MetaFormControllerTest.java](system-service/src/test/java/com/l3water/system/web/MetaFormControllerTest.java)、真源 [system.openapi.yaml](../l3-web/contracts/system.openapi.yaml)。

### 工单契约特例

- 列表：`data={dataList,pageNo,pageSize,total,pages}`；详情：`data` 是行对象或 null。
- 行键保持数据库列标签原样，包括历史大小写；不要重命名、转小写或“顺手”改类型。
- 真源：[dispatch-work-query.openapi.yaml](../l3-web/contracts/dispatch-work-query.openapi.yaml)；实现：[WorkListController.java](dispatch-service/src/main/java/com/l3water/dispatch/web/WorkListController.java)。

## 3. 类型边界与错误语义

### typed core 与 legacy map 并存

- `l3-core-domain` 使用 JDK record/domain 类型，不依赖 Spring/Jackson；新接口遵循 R1，返回 record/DTO。
- `WorkOrderConnector` 为保持 `select t.*` 的历史全列响应暂留 `Map<String,Object>`。这是过渡兼容层，不能作为新公共接口的默认返回值。
- `FieldSchemaProvider` 返回 `FormSchema` / `FormField` record；HTTP 投影在控制器处转换为可选字段省略的 view。
- connector 的 map 键、值类型和空态都属于 wire；换成领域 DTO 前必须逐域确认前端消费和契约样例。

### 401 / 403 / 404

| 状态 | 当前含义 | 注意 |
|---|---|---|
| 401 | 受保护下游端点缺失、过期、伪造或已吊销 Bearer token | 认证在各服务执行，不在网关；响应 body 按真源端点核对 |
| 403 | 身份已认证，但写模块未授权、写路径未登记、身份缺失或授权存储故障 | `WriteAuthorizer` fail-closed；不要把 403 改成静默放行 |
| 404（网关） | `/vdms/**` 没有绑定微服务路由 | JSON `{code:1,msg:"NOT_FOUND...",data:null}`，无 legacy-war 回退 |
| 404（服务） | 例如不存在的 formId | 表单控制器返回空 body；不能假设与网关 404 同 envelope |

公开 GET/HEAD/OPTIONS 与登记的 POST 查询可以在认证后按写授权规则放行，但“读放行”不等于“匿名可访问”。BPM 内部流程动作没有暴露为浏览器网关路由；新增路由必须同时审查对象归属和授权。

证据：[JsonNotFoundHandler.java](api-gateway/src/main/java/com/l3water/gateway/JsonNotFoundHandler.java)、[GatewayApplicationTests.java](api-gateway/src/test/java/com/l3water/gateway/GatewayApplicationTests.java)、[WriteAuthorizer.java](l3-security/src/main/java/com/l3water/security/authz/WriteAuthorizer.java)、[WriteAuthorizerTest.java](l3-security/src/test/java/com/l3water/security/authz/WriteAuthorizerTest.java)。

## 4. 数据库变更：手工增量 SQL + 成对回退

当前没有统一的自动迁移引擎。数据库变更是手工、可审计的交付项：

1. 在独立非生产库/隔离事务中验证；先备份并记录版本、字符集和执行前状态。
2. 每个增量 SQL 明确对象、前置条件、锁/耗时风险、幂等性和数据影响。禁止连接生产库试跑。
3. 同一交付必须提供对应回退决策：低风险新增对象可附 `rollback.sql`；删列、改类型、回填、表拆分等高风险变更默认使用备份恢复或前向修复，并在 `ROLLBACK.md` 记录限制。回退必须恢复旧结构/旧定义，不能只写“删除新增字段”。
4. 回退脚本先说明限制：已丢失数据不能靠 DDL 恢复；破坏性变更需要单独数据备份/恢复方案。应用回退与数据库回退分别验证。
5. 在目标 MySQL 版本上顺序执行“增量 → 功能验证 → 回退 → 旧版功能验证”，记录实际输出。
6. 口令只走环境变量/忽略配置，不进 SQL 注释、命令行或日志。

BPM 启动器与 `FormBindingWriteService` 都不执行运行期 DDL。`l3_form_binding` 的建表 SQL 位于 `db/migration/0.1.0-m0/`；缺失时读取/写入失败并指向手工增量，不得由 GET 或保存接口隐式创建。

仓库配对示例：[V1__change.sql](db/migration/_TEMPLATE/V1__change.sql) 与 [ROLLBACK.md](db/migration/_TEMPLATE/ROLLBACK.md)。这说明配对格式，不表示所有历史 SQL 都已具备可逆回退。

## 5. 兼容与弃用规则

首批稳定对象、允许的兼容变更和最低回归集由 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md) 冻结。弃用时限、支持窗口和具体删除计划尚未冻结，不得对外宣称已经承诺。

对公开 HTTP、Java 接口和资源格式分别记录：

- 标记对象、替代物、首次弃用版本、影响端和迁移说明；在真源与源码同时标记。
- 先增加新行为并保留旧行为至少一个可验证发布周期；具体时长须在后续版本明确批准后才适用。
- 旧路径继续执行既有测试和合成兼容样例，不能仅保留编译符号而改变 wire。
- 删除前发布迁移指南、影响清单和回退说明；没有替代物或没有完成消费者迁移，不删除。
- YAML 资源格式增加版本/校验；未知键继续 fail-fast，不把静默忽略当兼容。
- **映射响应的键集合按"只增不改"处理**：`projection`/`detail.extraProjection` 的别名就是响应键，
  增键属加性变更（bump `version` 并在映射头注明），改键名或删键会静默改前端表头与行主键取值，
  按破坏性变更走迁移说明。键名取值以 `contracts/` 已公布的列名为准，不从库侧列名派生。
- 对 `EventConnector` 等尚未接线的 seed，不提前承诺弃用/支持周期；先补齐运行接线和契约测试。

## 6. 社区 / 企业 / 客户责任矩阵

| 项目 | 社区 reactor | enterprise 增量 | customer-overlay |
|---|---|---|---|
| 父 POM + 20 个子模块 | 构建/维护 | 同样包含 | 作为依赖消费 |
| `l3-commercial` / `mapping-console-service` | 不含 | 包含 | 仅在获授权部署使用 |
| 核心领域、网关、认证、业务服务 | 可见 | 可见 | 通过公开配置/显式接线扩展 |
| demo 映射/表单 YAML | 可见、可测试 | 同左 | 不复用为生产真源 |
| 客户真实 mapping / 生产 DDL / 数据 | 不包含 | 不默认包含 | 客户私有仓管理 |
| 自定义 provider / connector | 可基于接口实现 | 同左 | 独立模块、显式装配、独立验收 |
| 公共契约 | 后端只读镜像 | 同左 | 不得单方面改社区真源 |
| 兼容与安全验收 | 社区测试 | 社区 + 企业测试 | 客户环境补真实链路、权限和回退证据 |

## 7. 兼容性检查清单

- [ ] 真源、生成类型、后端镜像一致；未手改镜像或生成文件。
- [ ] 每个变更端点核对方法、路径、参数、HTTP 状态和 envelope，未把 200 当业务成功。
- [ ] 裸对象/数组、`code` 信封、`result` 信封分别测试；失败 body 未被错误解包。
- [ ] 401、403、404 负例均验证，且确认认证/授权发生在下游而非仅网关。
- [ ] 新 Java API 使用 record/DTO；历史 map 的大小写、列集合、值类型和 null/空态保持不变。
- [ ] 表单字段顺序、字符串码、多选逗号编码、switch `1/0`、可选属性省略均有测试。
- [ ] legacy 与 connector 两条工单路径做响应对比；外部映射加载失败保留 last-good。
- [ ] 客户覆盖不进入社区仓；没有凭据、客户数据、私有网络地址或作者绝对路径。
- [ ] 增量 SQL 与 rollback 配对，备份、前置条件、数据恢复限制和实际执行证据齐全。
- [ ] 如涉及弃用，明确标注“草案/已批准”，记录替代物和消费者迁移；未批准前不删除旧行为。
- [ ] Java API/SPI 变更对照 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md)，更新稳定清单、cookbook 和 MAP-01 回归证据。
- [ ] 编译/单测、类型检查、真实服务走查分别记录；纯逻辑通过不冒充运行接线或浏览器验收。
