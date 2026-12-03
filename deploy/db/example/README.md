# db/example — demo 示例库（公开边界）

## 它是什么，不是什么

**是**：demo 示例库的**骨架与种子来源**（阅读材料 + 工具），供想逐表看结构、
或要基于骨架裁剪自己库的人使用。

**不是**：209 表全量 schema。完整的 `db/01-schema.sql` + `02-seed.sql` + 安装器仍在私有仓，
按整合实施方案 §7.1「不给部署闭环」的边界保留——这是防复制六道防线中最有效的一道，
**本目录不破坏它**。

## ⚠️ 与部署主线的关系（先读这段）

部署的**主线是恢复 demo 备份**（`db-backup/l3-demo-<ver>.sql`，见根目录 `DEPLOY.md` §4）——
备份是"已验证可用的库快照"，本目录是"需要按对的方式执行的材料"。**三条路选一条，不要混用**：
备份恢复过的库再跑本目录的脚本，会报 `Table already exists`。

## 目录内容

| 文件 | 作用 | 状态 |
|---|---|---|
| `00-create-databases.sql` | 建 `sjspipe` / `productdata` / `sde` 三库 | ✅ 可直接用 |
| `generate-schema.mjs` | 从可访问的真库导出表结构（只结构、不导数据） | ✅ 工具就绪，未在本机执行 |
| `90-seed-demo.sql` | 重造种子：admin 账号、演示数据、`sys_token_revoke` 兜底 | ✅ 列名有代码依据；表名以 demo 命名调整为准（批 1 尺度止血后业务表用 `demo_*`） |
| `01/03/05-schema-*.sql` | 真库导出的结构 | ⏳ **需在有数据库访问权限的机器生成** |

## 三步走

```bash
# 1) 建库
mysql -uroot -p < 00-create-databases.sql

# 2) 从真库导出结构（口令走环境变量，不进命令行历史）
MYSQL_PWD=<pwd> node generate-schema.mjs --host 127.0.0.1 --user sjs --db sjspipe --out 01-schema-sjspipe.sql
MYSQL_PWD=<pwd> node generate-schema.mjs --db productdata --tables <现场表清单> --out 03-schema-productdata.sql
MYSQL_PWD=<pwd> node generate-schema.mjs --db sde --tables <现场表清单> --out 05-schema-sde.sql

# 3) 核对导出结果（人工看一遍表名与列），再执行 90 种子
node verify-example.mjs
```

导出脚本只调用 `mysqldump --no-data`，**不导任何业务数据**、不执行 DDL、不删文件。
演示数据全部重造，`90-seed-demo.sql` 里没有任何真实姓名、手机号或客户信息。

## 验证边界（必须说清）

- 本目录在 **2026-11-25 本机**产出时，机器上**没有 MySQL 客户端、数据库端口不可达**，
  因此**未实测**；导出后的 schema 需在目标环境核对。
- M3「陌生人 30 分钟跑通」的主线验证动作 = 恢复备份 + 照 `DEPLOY.md` 走一遍
  （实施计划 T4.x，需有库机器）；本目录不是 M3 的验收路径。

## 为什么这样设计

方案 §11.6 的教训：人工观察会误判，脚本不会。手写 57 张表的列定义必然与代码漂移，
且与「示例数据重造」的安全要求相冲突。因此只写**有确切来源**的部分（建库、鉴权前置表、admin 账号），
其余由导出脚本从真库生成，把「猜」从流程里排除。
