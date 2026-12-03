# l3water 架构与扩展边界

> 基线：`0.1.0-m0`。本文描述当前源码，不是未来能力承诺。
>
> **首批 stable API / public SPI 已按 MAP-01 实际调用链冻结**，见 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md)。未列入该清单的接口仍只是候选；冻结不等于自动发现、生产稳定或商业 SLA。

## 1. 构建形态

- 坐标：`com.l3water:l3water:0.1.0-m0`，`packaging=pom`。
- Java 17（`maven.compiler.release=17`），Spring Boot `3.2.12`，Spring Cloud `2023.0.4`。
- 父 POM 导入 Spring Cloud BOM，并管理编译器 UTF-8 与 release 17。
- 真源：[pom.xml](pom.xml)。各模块直接声明依赖；下表不把传递依赖算作直接边。

### 社区 reactor：恰好 20 个模块 + 父 POM

| 模块 | 本地直接依赖 | 其他直接依赖（scope） |
|---|---|---|
| `l3-security` | 无 | JUnit（test） |
| `l3-sysconfig` | 无 | Boot core、SLF4J API、JUnit（test） |
| `l3-core-domain` | 无 | JUnit（test） |
| `l3-connector` | `l3-core-domain` | SnakeYAML、JUnit、AssertJ（后两者 test） |
| `l3-metadata` | 无 | SnakeYAML、JUnit（test） |
| `l3-act` | 无 | Spring JDBC、JUnit、AssertJ（test）、MySQL 驱动（test） |
| `api-gateway` | `l3-sysconfig` | Cloud Gateway starter、Boot test（test） |
| `auth-portal-service` | `l3-security`, `l3-sysconfig` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `monitor-service` | `l3-security`, `l3-sysconfig` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `alarm-service` | `l3-security`, `l3-sysconfig` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `leak-service` | `l3-security`, `l3-sysconfig`, `l3-act` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `routing-service` | `l3-security`, `l3-sysconfig`, `l3-act` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `bpm-adapter-service` | `l3-security`, `l3-sysconfig`, `l3-metadata`, `l3-act` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `dispatch-service` | `l3-security`, `l3-sysconfig`, `l3-connector` | Boot web/actuator/validation/jdbc/test、H2（test）、MySQL（runtime）、POI 3.16 |
| `equip-service` | `l3-security`, `l3-sysconfig`, `l3-act` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `kpi-service` | `l3-security`, `l3-sysconfig` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `gis-service` | `l3-security`, `l3-sysconfig` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `file-service` | `l3-security`, `l3-sysconfig` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `system-service` | `l3-security`, `l3-sysconfig`, `l3-metadata` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |
| `mobile-service` | `l3-security`, `l3-sysconfig` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |

本地边可归纳为：`l3-connector → l3-core-domain`；`l3-security`、`l3-sysconfig` 被各应用直接引用；`l3-act` 被 leak/routing/bpm-adapter/equip 引用；`l3-metadata` 被 bpm-adapter/system 引用；`l3-connector` 被 dispatch 引用。业务 Servlet 应用之间没有本地模块依赖，不构成 Maven 服务调用图。

### 商业增量（独立私有仓）

公开社区基线只包含 20 个社区模块，根 POM 不定义 `enterprise` profile。以下模块在私有仓维护，不进入本仓 reactor 或公开归档：

| 私有模块 | 本地直接依赖 | 其他直接依赖 |
|---|---|---|
| `l3-commercial` | 无 | Jackson Databind、JUnit、AssertJ（后两者 test） |
| `mapping-console-service` | `l3-connector`, `l3-security`, `l3-commercial` | Boot web/actuator/validation/jdbc/test；MySQL（runtime） |

`l3-commercial` 提供离线授权文件签发/校验；映射控制台提供映射读取、静态校验与 SQL 预览，不执行业务 SQL。社区网关保留 `/vdms/mapping/**` 契约路由；未部署私有下游时预期返回 503。

## 2. 分层与变更归属

| 分类 | 当前落点 | 允许的变更 | 不能据此宣称 |
|---|---|---|---|
| stable-core（稳定核心候选） | `l3-core-domain` 的 JDK record/domain 类型 | 社区维护者演进领域模型，并核对 wire 投影 | 首批稳定清单未覆盖的领域类型已冻结 |
| public-SPI（公共接口） | `l3-connector` 的 `WorkOrderConnector`、dispatch 的 `WorkQueryPort` | 按 [稳定清单](docs/STABLE-API-SPI.md) 实现并显式接线 | 自动发现、自动装配或清单外 SPI 的兼容承诺 |
| public-SPI-candidate（公共接口候选） | `l3-metadata`、`l3-security` 的其余接口 | 实现接口并用显式 Java 配置或现有运行开关接入 | 自动发现、自动装配、跨版本兼容承诺 |
| variable-layer（可变层） | `l3-connector` 的 YAML 映射与 SQL 编译；`l3-metadata` 的表单 YAML | 客户字段、物理表列与展示属性通过配置变化 | 任意 Java 逻辑都能配置化 |
| customer-overlay（客户覆盖约定） | 独立客户 Maven 模块：自有 Java、classpath 资源、显式装配 | 在客户仓管理实现、合成元数据与验收测试 | 官方已有 customer-overlay scaffold 或 drop-in 插件格式 |

客户真实 mapping、生产 DDL、客户数据不属于公共示例。映射与表单资源要进入客户自己的构建/部署产物；不要把私有覆盖文件回写到社区模块。

## 3. 公共接口候选、冻结状态与证据

每个接口同时列出源码和测试路径。测试证明的范围有限；只有 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md) 明确列出的对象属于首批稳定 API/SPI。

| 接口 | 当前实现与运行状态 | 源码 | 相关测试 |
|---|---|---|---|
| `FieldSchemaProvider` | `YamlFieldSchemaProvider`；`system-service` 显式创建 bean，供 `/meta/forms/**` 使用。**implemented / wired candidate** | [接口](l3-metadata/src/main/java/com/l3water/metadata/form/FieldSchemaProvider.java)、[YAML 实现](l3-metadata/src/main/java/com/l3water/metadata/form/YamlFieldSchemaProvider.java)、[装配](system-service/src/main/java/com/l3water/system/web/MetaConfig.java)、[控制器](system-service/src/main/java/com/l3water/system/web/MetaFormController.java) | [Provider 测试](l3-metadata/src/test/java/com/l3water/metadata/form/FormSchemaProviderTest.java)、[控制器测试](system-service/src/test/java/com/l3water/system/web/MetaFormControllerTest.java) |
| `WorkOrderConnector` | `JdbcWorkOrderConnector`；dispatch 设置 `l3.work.query.engine=connector` 时切换。**首批稳定 SPI；dispatch 直接 new JDBC 实现，没有 plugin loader** | [接口](l3-connector/src/main/java/com/l3water/connector/WorkOrderConnector.java)、[JDBC 实现](l3-connector/src/main/java/com/l3water/connector/jdbc/JdbcWorkOrderConnector.java)、[切换装配](dispatch-service/src/main/java/com/l3water/dispatch/workquery/SwitchableWorkQuery.java) | [发布/切换测试](dispatch-service/src/test/java/com/l3water/dispatch/workquery/SwitchableWorkQueryReleaseTest.java)、[MAP-01 ClosureTest](dispatch-service/src/test/java/com/l3water/dispatch/workquery/ReferenceMappingClosureTest.java) |
| `WorkQueryPort` | `SwitchableWorkQuery` 实现；**首批稳定 SPI，冻结 list/detail 与 `Filters`/`Page` 形状** | [接口](dispatch-service/src/main/java/com/l3water/dispatch/workquery/WorkQueryPort.java)、[切换实现](dispatch-service/src/main/java/com/l3water/dispatch/workquery/SwitchableWorkQuery.java) | [MAP-01 ClosureTest](dispatch-service/src/test/java/com/l3water/dispatch/workquery/ReferenceMappingClosureTest.java) |
| `EventConnector` | `JdbcEventConnector` 与接口存在；当前业务调用方仍走原事件查询。**seed，未生产接线** | [接口](l3-connector/src/main/java/com/l3water/connector/EventConnector.java)、[JDBC 实现](l3-connector/src/main/java/com/l3water/connector/jdbc/JdbcEventConnector.java) | [事件映射表达力测试](l3-connector/src/test/java/com/l3water/connector/mapping/EventMappingExpressivenessTest.java)；没有 EventConnector 运行接线测试 |
| `RevocationStore` | `DbTokenRevocationStore` 等 JDBC 实现；auth-portal 与业务服务按 JWT 校验链使用，查询异常 fail-closed。**implemented / wired candidate** | [接口](l3-security/src/main/java/com/l3water/security/jwt/RevocationStore.java)、[认证实现](auth-portal-service/src/main/java/com/l3water/authportal/auth/DbTokenRevocationStore.java) | [JWT 吊销测试](auth-portal-service/src/test/java/com/l3water/authportal/auth/JwtServiceTest.java) |
| `ModuleAccessStore` | `JdbcModuleAccessStore`；各服务 `AuthzConfig` 显式绑定数据源，缺失数据源时使用抛错的 unavailable 实现。**implemented / wired candidate** | [接口](l3-security/src/main/java/com/l3water/security/authz/ModuleAccessStore.java)、[JDBC 实现](l3-security/src/main/java/com/l3water/security/authz/JdbcModuleAccessStore.java)、[写授权](l3-security/src/main/java/com/l3water/security/authz/WriteAuthorizer.java)、[系统装配](system-service/src/main/java/com/l3water/system/config/AuthzConfig.java) | [判定与 fail-closed 测试](l3-security/src/test/java/com/l3water/security/authz/WriteAuthorizerTest.java) |

`OrgProvider`、`AuthProvider`、`NotifySink`、`WorkflowHook`、`AlgorithmProvider`、`ReportProvider` **当前均不存在**。没有 Java 接口、实现、服务注册文件、通用 SPI 容器或插件目录扫描器。不要按这些名字编写依赖代码。

## 4. 运行链路与安全事实

### 网关是 transport，不是 auth enforcement

- 网关端口 `8180`，基于 Spring Cloud Gateway，只做静态路由、CORS、traceId、超时与未绑定路径 JSON 404。
- 它不校验 Bearer token，也不执行 `ModuleAccessStore` 写授权。**不能因为请求经过网关就认定已鉴权。**
- JWT 校验、token 吊销和写授权在各下游服务边界执行。`WriteAuthorizer` 对读方法/登记的 POST 查询放行，对未登记写路径、无身份、未授权或存储故障拒绝。
- 网关不剥离 `/vdms` 前缀；Servlet 服务 context-path 为 `/vdms`。没有默认路由，也没有 legacy-war 回退。
- 证据：[网关配置](api-gateway/src/main/resources/application.yml)、[trace 过滤器](api-gateway/src/main/java/com/l3water/gateway/TraceIdFilter.java)、[404 处理](api-gateway/src/main/java/com/l3water/gateway/JsonNotFoundHandler.java)、[网关测试](api-gateway/src/test/java/com/l3water/gateway/GatewayApplicationTests.java)、[端口表](docs/ports.md)。

### 当前静态路由

| 目标端口 | 路由 ID | `/vdms` 下前缀 |
|---:|---|---|
| 8181 | auth-portal | `auth/**`, `login/**` |
| 8182 | monitor | `device/**`, `devicepara/**`, `area/**`, `areaRelate/**`, `monnitor/**`, `bigUser/**` |
| 8184 | leak | `leak/**` |
| 8188 | equip | `equip/**` |
| 8185 | routing | `routing/**` |
| 8187 | dispatch | `event/**`, `alarmInfo/**`, `dispatchReport/**`, `workLeak/**`, `workEquip/**`, `workRepair/**`, `workIllRunWater/**`, `workLocation/**`, `workWaterSupply/**`, `dispatch/**` |
| 8191 | file | `question/**`, `attachment/**` |
| 8192 | system | `alarmSetting/**`, `system/**`, `meta/**` |
| 8183 | alarm | `alarm/**` |
| 8190 | gis | `gis/**` |
| 8189 | kpi | `kpi/**` |
| 8193 | mobile | `mobile/**` |
| 8194 | mapping-console | `mapping/**`；社区无下游，预期 503 |
| 8186 | bpm-design | `bpm/design/**` |
| 8186 | bpm-runtime | `bpm/runtime/**` |

网关自身没有可直接判活的 `/actuator/health`；Servlet 服务使用 `/vdms/actuator/health`。端口和健康事实以 [docs/ports.md](docs/ports.md) 为准。

## 5. 契约与响应事实

- OpenAPI 真源在相邻前端仓 `../l3-web/contracts/`；本仓 `contracts/` 是只读镜像，不手改。
- 不存在全平台统一响应：既有 `{code:0|1,msg,data}`、`{result:"success"|"fail",message}`，也有裸对象/裸数组；HTTP 200 不自动代表业务成功。
- 表单清单 `/vdms/meta/forms` 返回裸数组；表单详情 `/vdms/meta/forms/{formId}` 返回裸对象，未知 formId 是 404，可选属性省略。
- 六类工单 list/detail 使用 `{code,msg,data}`；行值仍是历史物理列键的 legacy map，详情查无为 `code:0,data:null`。
- 缺失/过期/伪造/吊销 token 的下游语义是 401；已认证但无写模块权限是 403；网关未绑定路由是 JSON 404。具体 body 必须逐端点看真源，不能只按 HTTP 状态推断。
- 类型化 core 与 legacy map 目前并存：新领域模型应返回 record/DTO；工单 connector 为保持全列 wire 暂留 `Map<String,Object>`，不能把它当作新 API 的推荐样式。

完整规则见 [CONTRACT-COMPATIBILITY.md](CONTRACT-COMPATIBILITY.md)，接线步骤见 [EXTENDING.md](EXTENDING.md)。
