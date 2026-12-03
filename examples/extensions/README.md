# Java 扩展示例

这是一个独立 Maven 项目，**不在 l3water 的 20 个子模块 + 父 POM 社区 reactor 内**。它用合成数据演示：

- 实现 `FieldSchemaProvider`；
- 实现 `WorkOrderConnector` fake；
- 用 classpath YAML 元数据覆盖 fixture 和 `YamlFieldSchemaProvider`。

基线是 `0.1.0-m0`。`WorkOrderConnector` 已列入首批稳定 SPI，但本示例的 fake、装配方式和整个示例工程不是生产稳定组件，也没有自动发现或部署承诺。

## 运行

先具备 JDK 17 和 Maven 3.9+。在 `l3water` 根目录构建/安装所需社区制品：

```bash
mvn -Pcommunity -DskipTests install
```

然后运行：

```bash
mvn -f examples/extensions/pom.xml test
```

依赖已就绪后可离线运行：

```bash
mvn -o -f examples/extensions/pom.xml test
```

测试不需要 MySQL、Spring 容器、网关或浏览器。

## 文件

| 路径 | 用途 |
|---|---|
| `src/main/java/com/l3water/examples/extensions/ExampleFieldSchemaProvider.java` | 普通 Java provider |
| `src/main/java/com/l3water/examples/extensions/FakeWorkOrderConnector.java` | 返回合成工单的 fake，不执行 SQL |
| `src/test/java/com/l3water/examples/extensions/ExampleFieldSchemaProviderTest.java` | provider 顺序、查找和未知 ID 测试 |
| `src/test/java/com/l3water/examples/extensions/FakeWorkOrderConnectorTest.java` | fake list/count/detail 测试 |
| `src/test/resources/customer/form-schema/` | 独立 baseDir 的 YAML fixture |
| `src/test/java/com/l3water/examples/extensions/YamlFieldSchemaProviderTest.java` | fixture 加载、字段顺序和可选属性测试 |

## 运行接线限制

**编译通过不代表运行时会自动发现这些实现。** 当前没有 ServiceLoader、`META-INF/services`、插件描述符或外部 jar 扫描器：

- `ExampleFieldSchemaProvider` 要由客户 Spring 配置显式创建；若替换 system 默认 provider，必须显式处理原 bean，避免重复注入。
- `FakeWorkOrderConnector` 只用于单元测试。dispatch 当前直接创建 `JdbcWorkOrderConnector`，选择 fake 需要修改应用接线并写运行测试。
- `YamlFieldSchemaProvider("customer/form-schema")` 只读取该 baseDir 自己的 `index.txt`，不会自动合并社区 12 张表单。合并策略要在客户 provider 中显式实现。
- fixture 只含合成字段，不是客户 mapping 或生产 schema。

真实扩展约定和验收步骤见 [../../EXTENDING.md](../../EXTENDING.md)，接口状态见 [../../ARCHITECTURE.md](../../ARCHITECTURE.md)。
