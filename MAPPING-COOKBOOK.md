# 映射开发 Cookbook

本教程使用 `examples/reference-mapping/` 中的第二套全虚构 schema，完成：

`校验 → 预览 → 执行测试 → 激活 → 查询 → 回退`

不需要商业映射控制台、作者私有文件、生产数据库或真实客户 mapping。随包自动测试使用 H2 内存库；需要 MySQL 时可按本文在独立测试库复跑。

## 1. 前置与目录

- JDK 17+
- Maven 3.9+
- Node 22+（运行夹具检查和发布 CLI）
- 可选：MySQL 8，仅用于独立测试库

```bash
node scripts/reference-mapping.mjs check
node scripts/reference-mapping.mjs test
```

`test` 等价于运行 `ReferenceMappingClosureTest`。该测试直接使用生产映射加载器、校验器、预览器、JDBC 连接器和 `SwitchableWorkQuery`，不是另写一套模拟 SQL 引擎。

## 2. 建立虚构 schema

参考结构位于 `examples/reference-mapping/schema.sql`，种子数据位于 `seed.sql`。H2 测试以 MySQL 模式执行；独立 MySQL 测试库可使用相同脚本。

使用 MySQL 时只连接自己创建的隔离库，并按环境变量注入凭据。手动恢复可执行：

```bash
mysql "$L3_TEST_DB_ARGS" < examples/reference-mapping/schema.sql
mysql "$L3_TEST_DB_ARGS" < examples/reference-mapping/seed.sql
```

自动测试也可直接切换到真实 MySQL：

```bash
L3_REFERENCE_DB_URL='jdbc:mysql://127.0.0.1:13316/l3_reference?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia%2FShanghai&characterEncoding=UTF-8' \
L3_REFERENCE_DB_USER='l3_reference' \
L3_REFERENCE_DB_PWD="$L3_REFERENCE_DB_PWD" \
node scripts/reference-mapping.mjs test
```

夹具的 `assigned_at` 是不带时区的 `DATETIME` 墙钟时间，示例按 `Asia/Shanghai` 编写；测试连接的 `serverTimezone` 应与夹具口径一致。测试只会在目标库创建或替换 `orchard_task`、`orchard_member` 两张夹具表，不会关闭 MySQL 服务。不要把连接串、账号或口令写进 mapping 文件。`source.datasource` 只是逻辑名称，不是 JDBC URL。

## 3. 编写 mapping

当前格式版本为 `1.0`。最小可执行工单映射包含：

- `source`：逻辑数据源和主表；
- `domains`：六域共用的域变量，两侧各三个——库侧 `table`/`pk`/`addr`（库里实际叫什么），
  契约侧 `pkKey`/`addrKey`/`limitKey`（响应键要叫什么）；
- `projection` / `derived`：列投影和 SQL 派生列；
- `filters` / `orderBy` / `pagination` / `count`：列表查询；
- `detail`：按主键查询详情。

**域变量在别名位同样生效**：`{ column: "t.${pk}", alias: "${pkKey}" }` 会按域渲染成
`t.Demo_Leak_ID Leak_ID`。六域的契约主键列名互不相同，别名与列名一样按域不同，
所以 `MappingValidator` 把别名一并纳入 `DOMAIN_VAR_MISSING` 检查——少填一个域变量在校验阶段
就报 ERROR，而不是把 `${pkKey}` 原样拼进 SQL 变成执行期的非法标识符。

某列在库里不存在、但响应键必须恒定时（六域响应键集合要一致），用 `{ column: "NULL", alias: "…" }`
兜住键名，前端渲染「—」而不是"这一列不存在"。参考 `mappings/demo-work-order.yaml` 的
`limitKey` 与 `detail.extraProjection` 里的 `Process_ID`。

字段名、类型和绑定顺序必须与 `SqlMapping` 一致。未知键、重复键、错误容器类型和损坏 YAML 会被拒绝。可先运行：

```bash
node scripts/reference-mapping.mjs check
```

负例位于 `invalid/`。自动测试断言它们都产生 `LOAD_FAILED`。

## 4. 预览

预览不执行 SQL，只展示最终语句和绑定参数。自动测试对 list/count/detail 分别断言：

- SQL 已替换 `orchard_task`、`task_key` 等域变量；
- 占位符数量与绑定参数一致；
- 详情使用主键等值条件。

需要人工查看时，可在自己的 Java 测试中调用：

```java
var query = WorkListQuery.of(null, null, null, null, null, 1, 20);
var preview = MappingPreview.workList(mapping, "demo_leak", query);
System.out.println(preview.sql());
System.out.println(preview.args());
```

## 5. 执行测试

```bash
node scripts/reference-mapping.mjs test
```

通过标准：

- `mapping-v1.yaml` / `mapping-v2.yaml` 静态校验无错误；
- 三条 fixture 数据逐字段匹配 `expected-v1.json` / `expected-v2.json`；
- 分页、状态筛选、关键词筛选和时间筛选正确；
- 空状态、空接单人、空备注和空关联姓名保持 `null`；
- 六域都能经过真实激活路径查询同一 fixture 表。

## 6. 发布目录与激活

社区版不提供映射控制台。发布目录约定为：

```text
<mapping-dir>/
├── <mapping-id>.yaml                  # 直接文件模式使用的路径；发布模式不直接读取
└── .releases/
    └── <mapping-id>/
        ├── release-1.yaml             # 不可变载荷
        ├── release-2.yaml
        └── active.json                # 唯一权威指针
```

`active.json` 必须恰好包含九个字段：`mappingId`、`version`、`sha256`、`releaseId`、`action`、`publishedAt`、`publishedBy`、`expectedActiveVersion`、`state`。`state` 只能是 `COMMITTED`，`action` 只能是 `PUBLISH` 或 `ROLLBACK`。

发布版本 1：

```bash
node scripts/reference-mapping.mjs publish \
  --dir /tmp/l3-mapping \
  --file examples/reference-mapping/mapping-v1.yaml \
  --id orchard-work-order --version 1 --release release-1 \
  --published-by local-operator --expected-active-version 0
```

发布版本 2：

```bash
node scripts/reference-mapping.mjs publish \
  --dir /tmp/l3-mapping \
  --file examples/reference-mapping/mapping-v2.yaml \
  --id orchard-work-order --version 2 --release release-2 \
  --published-by local-operator --expected-active-version 1
```

服务侧配置：

```properties
l3.work.query.engine=connector
l3.work.query.mapping=file:/tmp/l3-mapping/orchard-work-order.yaml
l3.mapping.dir=/tmp/l3-mapping
```

`SwitchableWorkQuery` 每 5 秒检查指针，也可在测试中调用 `refresh()`。新载荷必须先通过 SHA-256、内部 id/version、静态校验和六域编译检查，再以单个运行期引用原子切换。启动时没有有效指针会失败关闭；运行期加载失败则保留上一份 last-good 映射。

## 7. 查询与回退

通过现有派单服务查询接口验证业务结果。版本 1 的 `priority_band` 为 `BASE`，版本 2 按分数返回 `HIGH`/`LOW`。

回退到已存在的不可变载荷：

```bash
node scripts/reference-mapping.mjs rollback \
  --dir /tmp/l3-mapping \
  --id orchard-work-order --version 1 --release release-1 \
  --published-by local-operator --expected-active-version 2
```

回退后重新查询，结果应恢复为 `expected-v1.json`。如果指针损坏、载荷哈希不匹配或映射编译失败，服务返回固定错误码 `MAPPING_RELEASE_LOAD_FAILED`，同时继续使用上一份已验证映射。

## 8. 边界

- CLI 只写发布文件，不替代服务端校验，也不提供商业控制台的审批流程。
- 新 mapping 未通过验证不得修改生产指向；本教程只使用隔离目录。
- SQL 执行失败不属于发布加载失败，不会自动回退已激活版本。
- 真实客户 mapping、完整生产 DDL、凭据和验收记录不得进入公开仓。
- 随包的 `demo-*` 映射按一条尺度口径写：**来源侧全虚构，别名侧按公开契约**。表名、来源列、
  关联是"客户库里实际长什么样"，属结构知识，demo 里一律虚构；SQL 别名是响应键，取自本仓
  已公开的契约（`contracts/dispatch-work-query.openapi.yaml`），把库里的叫法对准契约的叫法
  正是映射的存在理由。可执行口径见 `DemoMappingsTest#demo不含真实结构` 的 `SYNTHETIC_SOURCE`
  （逐列核对来源位）；全仓黑名单见 `scripts/check-no-real-schema.mjs`。
