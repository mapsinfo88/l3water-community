# 扩展 l3water

> 基线：`0.1.0-m0`。这里描述**今天能复现的路径**，不是生产稳定插件契约。首批稳定 API/SPI 仅限 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md) 列出的 MAP-01 调用链；其他接口仍是候选。

## 先读边界

- [ARCHITECTURE.md](ARCHITECTURE.md)：模块、依赖、路由与安全事实。
- [CONTRACT-COMPATIBILITY.md](CONTRACT-COMPATIBILITY.md)：wire 形状、错误语义和数据库变更纪律。
- 网关只转发，不代替下游做认证/授权；扩展不得把鉴权假设藏在网关。
- 新 Java 接口返回 record/DTO，不新增无类型 `Map<String,Object>`；已有工单 map 是兼容遗留，不是模仿模板。
- 真实客户 mapping、生产 DDL、客户数据留在客户仓，不进公共示例。

## 1. 扩展路径与激活限制

| 目标 | 当前可行路径 | 如何激活 | 当前限制 |
|---|---|---|---|
| 调整领域模型 | 在 `l3-core-domain` 增加/演进 record，并核对所有 wire 投影 | 重新构建依赖模块 | 是社区核心变更，不是客户热插拔；首批稳定清单未覆盖的领域类型仍无兼容承诺 |
| 客户工单表/列映射 | 客户仓维护 YAML，使用 `l3-connector` 校验、编译 | dispatch 设置 `L3_WORK_QUERY_ENGINE=connector` 和 `L3_WORK_QUERY_MAPPING=file:...`；外部发布目录另设 `L3_MAPPING_DIR` | 默认仍是 `legacy`；只覆盖已有映射语法，不加载任意 Java 插件 |
| 表单定义 | 客户模块提供 `form-schema/index.txt` 和逐表单 YAML，使用 `YamlFieldSchemaProvider` | 显式创建 provider bean；如替换 system 默认 bean，需要显式覆盖/移除原装配并验证唯一注入 | 不扫描目录、不自动合并多个 provider；未知键报错 |
| 自定义 `FieldSchemaProvider` | 实现接口，在客户 Spring 配置中显式装配 | 改客户应用配置或社区服务接线 | 直接再加一个同名类型 bean 可能造成注入歧义；编译通过不等于运行时已选择 |
| 自定义 `WorkOrderConnector` | 实现[首批稳定 SPI](docs/STABLE-API-SPI.md)，在客户应用/派单接线处显式选择 | 必须修改选择/创建逻辑，例如 dispatch 的 connector 工厂 | 当前 `SwitchableWorkQuery` 直接 `new JdbcWorkOrderConnector`，没有选择器、ServiceLoader 或 plugin loader |
| 自定义 token 吊销存储 | 实现 `RevocationStore` | 修改对应服务构造/配置，保留 fail-closed | 当前是各服务显式 JDBC 装配；不能靠加 jar 自动替换 |
| 自定义模块授权存储 | 实现 `ModuleAccessStore` | 修改对应 `AuthzConfig`，异常必须拒绝 | 当前显式构造 JDBC store；不能绕过存储故障 fail-closed |
| 事件连接器 | 可基于 `EventConnector` / `JdbcEventConnector` 做试验 | 需要新增业务接线和回归测试 | **seed，未生产接线**；不能宣称支持事件链切换 |
| 组织/认证/通知/流程/算法/报表 SPI | 无现成路径 | 不适用 | `OrgProvider`、`AuthProvider`、`NotifySink`、`WorkflowHook`、`AlgorithmProvider`、`ReportProvider` 均不存在 |

### 没有 drop-in plugin discovery

当前没有 `META-INF/services` 注册约定、插件描述符、外部 jar 扫描器或通用生命周期管理。示例中的实现只作为普通 Java 类编译和测试。放进去一个 jar、写一个实现类或创建资源目录，都不会让运行服务自动发现它。

## 2. customer-overlay 约定（不是 scaffold）

建议客户使用**独立 Maven 模块/独立仓库**，不要复制社区模块：

```text
customer-overlay/
├── pom.xml
├── src/main/java/<客户包>/...
├── src/main/resources/customer/form-schema/
│   ├── index.txt
│   └── <formId>.yaml
└── src/test/java/<客户包>/...
```

约定如下：

1. 客户 POM 以 `com.l3water:l3water:0.1.0-m0` 为父，只声明实际使用的社区 artifact；版本与平台一起升级。
2. Java 实现放客户包，测试与合成 fixture 同仓；不在社区 `l3-*` 包内放客户类。
3. 表单资源使用独立 baseDir（例如 `customer/form-schema`），在客户配置中显式 `new YamlFieldSchemaProvider("customer/form-schema")`。它会读取**该目录自己的** `index.txt`，不会自动叠加社区 12 张表单；需要合并时在客户 provider 中显式实现并测试顺序、重名和缺失行为。
4. 工单映射文件由客户构建/部署流程复制到运行目录；路径错误应启动失败，不能静默回退 demo。
5. 自定义 connector/store 必须由客户应用配置显式选择；涉及社区服务时提交明确的接线改动和测试，而不是依赖 bean 名字偶然获胜。
6. 覆盖层必须验证 401/403/404、响应键/类型、字段顺序、未配置属性省略和回退路径。
7. 生产上线前仍需独立验收；示例测试不证明真实数据库、浏览器或运行接线。

仓库中的 [examples/extensions](examples/extensions/) 是最小 Java 示例，**不是**可直接用于生产的客户 overlay 生成器。

## 3. 可复现命令

以下命令均从 `l3water` 根目录执行。Maven 3.9+ 与 JDK 17 需预先可用；离线构建还需要相应依赖已在本地 Maven 仓。

### 构建/安装示例所需社区制品

```bash
mvn -Pcommunity -DskipTests install
```

随后测试独立示例（它不在 20 个子模块的社区 reactor 内）：

```bash
mvn -f examples/extensions/pom.xml test
```

已有依赖后可离线重跑：

```bash
mvn -o -f examples/extensions/pom.xml test
```

### 元数据与连接器定向测试

```bash
mvn -Pcommunity -pl l3-metadata -am -Dtest=FormSchemaProviderTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -Pcommunity -pl l3-connector -am -Dtest=DemoMappingsTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -Pcommunity -pl dispatch-service -am -Dtest=SwitchableWorkQueryReleaseTest -Dsurefire.failIfNoSpecifiedTests=false test
```

### 参考映射 fixture

```bash
node scripts/reference-mapping.mjs check
node scripts/reference-mapping.mjs test --offline
```

第二条会调用 Maven；使用 H2，不连接生产库。fixture 的发布/回退 CLI 参数见该脚本 `help` 或 [examples/reference-mapping/README.md](examples/reference-mapping/README.md)。CLI 只管理发布文件，服务仍负责校验、编译和 last-good 保留。

### 前端纯逻辑示例

从相邻 `../l3-web` 仓执行：

```bash
pnpm exec vitest run src/modules/lowcode/form-preview/__tests__/formSchema.test.ts
pnpm typecheck
```

这只是 Node 环境纯 TypeScript 测试和全项目类型检查，**不是 SFC、浏览器或真实后端覆盖**。

## 4. 推荐验收顺序

1. 先跑接口/映射纯逻辑测试，再验证客户应用确实注入了预期实现。
2. 用合成数据验证列表计数、详情空态、字段顺序、字符串归一、多选逗号编码与 switch `1/0`。
3. 启动下游服务，分别验证无 token（401）、已认证无写权限（403）、未绑定路由/不存在表单（404）。
4. 对 connector 切换验证旧实现和映射实现响应兼容；对映射发布失败验证保留 last-good。
5. 数据库按 [CONTRACT-COMPATIBILITY.md](CONTRACT-COMPATIBILITY.md) 的增量/成对回退流程执行，最后把实际命令与证据填入 [docs/INTEGRATOR-ACCEPTANCE.md](docs/INTEGRATOR-ACCEPTANCE.md)。
