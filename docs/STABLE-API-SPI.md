# 首批稳定 API / SPI 清单

> 冻结基线：`0.1.0-m0` 候选源码。本清单只覆盖 MAP-01 真实调用链和完成该闭环必需的映射文件契约；它不表示已经创建公开 Release，也不把未接线的 seed、内部实现或商业控制面自动纳入稳定范围。

## 1. 稳定范围

| 类型 | 稳定对象 | 契约 | 主要证据 |
|---|---|---|---|
| Java API | `WorkListQuery` | record 七个分量、`of(...)`、`statusList()`、`operatorList()`；状态白名单为 `1`~`5` 与 `-1` | `l3-connector/src/main/java/com/l3water/connector/WorkListQuery.java`；`ReferenceMappingClosureTest` |
| Java SPI | `WorkOrderConnector` | `list(domain, query)`、`count(domain, query)`、`detail(domain, id)`；详情查无返回 `null`，行键保持映射别名 | `l3-connector/src/main/java/com/l3water/connector/WorkOrderConnector.java`；`JdbcWorkOrderConnector` 与 MAP-01 真实 JDBC 执行 |
| Java SPI | `WorkQueryPort` | `list(WorkDomain, Filters, pageNo, pageSize)`、`detail(WorkDomain, id)`；`Page` 固定为 `dataList,pageNo,pageSize,total,pages` | `dispatch-service/src/main/java/com/l3water/dispatch/workquery/WorkQueryPort.java`；`ReferenceMappingClosureTest` |
| Java API | `SwitchableWorkQuery` | 四参数/五参数构造、`engine()`、`health()`、`refresh()`、`close()`，并实现 `WorkQueryPort` | `dispatch-service/src/main/java/com/l3water/dispatch/workquery/SwitchableWorkQuery.java`；MAP-01 激活、切换、回退和 last-good 测试 |
| Java API | `SwitchableWorkQuery.MappingHealth` | `engine,mappingLocation,releaseId,sha256,loadedAt,loadError,consumerHealthError`；加载失败码为 `MAPPING_RELEASE_LOAD_FAILED` | 同上；损坏指针负例 |
| Java API | `YamlMappingLoader` | `load(String)`、`loadByLocation(String)`、`loadFromFile(Path)`、`loadFromClasspath(String)`；未知键与重复键失败 | `l3-connector/src/main/java/com/l3water/connector/mapping/YamlMappingLoader.java`；有效/无效夹具 |
| Java API | `MappingValidator` | `validateText(String)`、`validate(SqlMapping)`；`Report`、`Issue`、`Severity` 的公开形状；解析失败返回 `LOAD_FAILED` | `l3-connector/src/main/java/com/l3water/connector/mapping/MappingValidator.java`；三类非法 YAML |
| Java API | `MappingPreview` | `workList(...)`、`workCount(...)`、`detail(...)`；`Result` 提供 `sql()`、`args()`、`warnings()`、`argsMatchPlaceholders()` | `l3-connector/src/main/java/com/l3water/connector/mapping/MappingPreview.java`；MAP-01 预览断言 |
| Java API | `MappingReleaseReader` / `MappingRelease` | `readActive(...)`、`readVerifiedYaml(...)`、`verify(...)`；发布元数据 record 的七个分量 | `l3-connector/src/main/java/com/l3water/connector/mapping/MappingReleaseReader.java`；MAP-01 真实发布目录 |
| 资源格式 | mapping YAML `schemaVersion: "1.0"` | 根键限定为 `schemaVersion,kind,id,version,updatedAt,source,domains,projection,derived,filters,orderBy,pagination,count,detail,columns,valueMaps,lists,queries,writes,note`；MAP-01 使用 `source`、`domains`、`projection`、`derived`、`filters`、`orderBy`、`pagination`、`count`、`detail` 的既有语义；未知键失败，不静默忽略 | `examples/reference-mapping/mapping-v1.yaml`、`mapping-v2.yaml`；`MAPPING-COOKBOOK.md` |
| 发布目录 | `.releases/<mapping-id>/` | 不可变 `<releaseId>.yaml`；`active.json` 必须恰好包含 `mappingId,version,sha256,releaseId,action,publishedAt,publishedBy,expectedActiveVersion,state`，且 `state=COMMITTED` | `examples/reference-mapping/README.md`；`ReferenceMappingClosureTest` |
| 操作 CLI | `scripts/reference-mapping.mjs` | `check`、`test`、`publish`、`rollback` 的参数、退出码、原子指针替换和 `expectedActiveVersion` 冲突拒绝 | `scripts/reference-mapping.mjs`；H2/MySQL 干净副本复跑 |

## 2. 运行期配置契约

以下配置属于 MAP-01 运行链路的稳定操作面：

- `L3_WORK_QUERY_ENGINE=connector`：启用映射查询引擎。
- `L3_WORK_QUERY_MAPPING`：classpath 映射或 `file:` 映射位置。
- `L3_WORK_WRITE_MAPPING`：写链映射位置；社区 demo 与查询映射成对配置。
- `L3_MAPPING_DIR`：外部发布目录根；与 `file:` 映射位置一起启用不可变发布和热切换。
- `L3_AUTH_DB_URL/USER/PWD`、`L3_DISPATCH_DB_URL/USER/PWD`、`L3_JWT_SECRET`：demo 最小服务链的受控环境变量；值不得写入仓库或日志。

配置缺失时不得静默改用真实客户库或跳过鉴权。外部指针存在但损坏时，启动失败；运行期刷新失败时保留上一份已编译映射，并通过健康快照报告固定错误码。

## 3. 兼容规则

1. 清单内公开 record/方法签名、返回形状、空态、错误码和文件格式在补丁版中不得静默改变。
2. 新增可选能力可以向后兼容地加入；新增 YAML 键必须同步加载器、校验器、cookbook 和正反例测试。
3. 删除、重命名、改类型、改变分页/排序/空值语义或改变发布指针字段属于破坏性变更，必须提升主版本，或在 `0.x` 候选阶段明确发布破坏性说明和迁移路径。
4. `Map<String,Object>` 的行键、大小写、值类型和 `null` 是既有 wire 契约；在完成消费者迁移前不得替换为领域 DTO。
5. 未列入本清单的类，包括 `JdbcWorkOrderConnector`、Spring 组件、内部编译器和健康文件布局，可按内部实现演进；调用方不得依赖其构造器、字段顺序或文件布局。
6. 任何清单变更必须同时更新本文件、`CONTRACT-COMPATIBILITY.md`、cookbook 和对应测试。只有编译成功不足以证明兼容。

## 4. 非稳定范围

- 商业映射控制台、授权、私有制品和 FDE overlay。
- 尚未接线的 `EventConnector` 或其他 seed 能力。
- 数据库内部索引、存储过程和真实客户 schema。
- 网关完整路由表、全部业务 HTTP 端点和其他服务 API；这些继续由 OpenAPI 真源和后续 ARC-01 契约盘点管理。
- 健康文件 `.consumers/*.json` 的内部字段和调度频率；它用于排障，不是跨进程集成 API。

## 5. 最低回归集

修改清单内任一对象时，至少执行：

```bash
node scripts/reference-mapping.mjs check
node scripts/reference-mapping.mjs test
node --test scripts/test-migrations.mjs
```

涉及发布目录、激活或回退时，还必须在隔离 MySQL 上设置 `L3_REFERENCE_DB_URL/USER/PWD` 复跑同一 ClosureTest。H2、Mock 或源码构建不能替代该真实数据库验收。
