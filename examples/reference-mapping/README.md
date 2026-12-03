# 参考映射：orchard-work-order

这是一套完全虚构的第二套 schema，用于演示不依赖商业映射控制台的开发闭环。表名、列名、人员和业务数据均与随包 demo 不同。

## 文件

| 文件 | 用途 |
|---|---|
| `schema.sql` | 两张虚构表的结构，可在 H2 MySQL 模式或独立 MySQL 测试库执行 |
| `seed.sql` | 三条任务和两条人员记录，覆盖空值、整数、时间戳和关联查询 |
| `mapping-v1.yaml` | 版本 1：`priority_band` 固定为 `BASE` |
| `mapping-v2.yaml` | 版本 2：按 `priority_score` 计算 `HIGH`/`LOW` |
| `expected-v1.json` / `expected-v2.json` | 未过滤列表的逐字段预期结果 |
| `invalid/` | 未知字段、类型错误和损坏 YAML 负例 |

六域映射键使用 L3 既有的 `demo_*` 领域标识，物理表和列则全部使用 `orchard_*` / `task_*` 等虚构名称。这样六域共享同一张同构 fixture 表，仍然经过真实的 `SwitchableWorkQuery` 激活路径。

## 运行

```bash
node scripts/reference-mapping.mjs check
node scripts/reference-mapping.mjs test
```

自动测试默认使用 H2 内存库；设置 `L3_REFERENCE_DB_URL`、`L3_REFERENCE_DB_USER`、`L3_REFERENCE_DB_PWD` 后，同一测试会连接指定的真实 MySQL 隔离库。两种模式都覆盖静态校验、SQL 预览、真实 JDBC 执行、分页/筛选/空值、六域激活、版本切换、回退和损坏指针下的 last-good 保持。

完整步骤、发布目录约定和手工发布/回退命令见 [MAPPING-COOKBOOK.md](../../MAPPING-COOKBOOK.md)。
