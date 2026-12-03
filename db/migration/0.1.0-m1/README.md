# 0.1.0-m1：数据库迁移版本台账

本增量在已应用 `0.1.0-m0` 的数据库上新增 `l3_schema_version`，为后续受审迁移提供版本、脚本和校验值台账。它只变更结构，不修改业务数据，也不回填 `bpm_eform_set`。

- 前置：目标 schema 已存在 `l3_form_binding`，且其列、主键、唯一索引、版本查询索引和 InnoDB 引擎与 `0.1.0-m0` 一致。
- 冲突策略：`l3_schema_version` 已存在时 precheck 必须停止；不得使用 `CREATE TABLE IF NOT EXISTS` 掩盖同名表或视图。
- 执行账号：具备目标 schema 的查询/建表权限、`CREATE ROUTINE` 和 `ALTER ROUTINE` 权限；口令只通过受控环境提供。
- 顺序：`precheck.sql` → `V1__l3-schema-version.sql` → `verify.sql`；任一断言失败时以 `SIGNAL SQLSTATE '45000'` 终止。
- 台账记录：V1 只创建结构，不自动写入台账行。受控执行器应在 verify 成功后，按脚本原始字节计算 SHA-256 并记录；应用启动不得自动执行迁移。
- 回退：见 `ROLLBACK.md`。表为空且完成评审时可删表；已有台账记录时默认保留并前向修复。
- 状态：已在本机绑定 `127.0.0.1` 的隔离 MySQL 8.0.46 完成 m0→m1、升级前备份、台账记录、幂等复跑和真实 checksum 冲突负例；生产实例未执行本增量。

## 表结构

| 列 | 类型 | 约束 | 含义 |
|---|---|---|---|
| `VERSION` | `VARCHAR(64)` | `NOT NULL` | 平台发布 ID，例如 `0.1.0-m1` |
| `SCRIPT` | `VARCHAR(255)` | `NOT NULL` | 迁移脚本相对路径 |
| `CHECKSUM` | `CHAR(64)` | `NOT NULL` | 脚本 SHA-256 的小写十六进制值 |
| `APPLIED_AT` | `DATETIME` | `NOT NULL` | 脚本执行完成时间，使用数据库会话时区 |

主键为 `(VERSION, SCRIPT)`，允许同一发布版本包含多个有序迁移脚本；`APPLIED_AT` 建有普通索引。执行器必须按版本和脚本顺序处理，已执行脚本的校验值不一致时停止，不得静默跳过或覆盖。

## 受控执行器

`scripts/apply-migrations.mjs` 提供显式的 `status`、`apply --dry-run` 和 `apply --to <release-id>`。口令只从 `MYSQL_PWD` 读取，目标 schema 必须同时提供 `--db` 和完全一致的 `--confirm-db`；服务启动不会调用该脚本。

执行器按发布版本和 `V<n>` 顺序运行 precheck、增量、verify，并在 verify 成功后记录脚本相对路径和 SHA-256。无台账但 post-state verify 已通过时，执行器按既有结构跳过 DDL；因此单独应用 m0 后仍可继续升级 m1，并在 m1 建台账后补记 m0/m1。已有台账且校验值一致的脚本只重新 verify；checksum 冲突、台账不完整、未知脚本或空台账都会在 V1 之前停止，不覆盖已有记录。MySQL DDL 可能隐式提交，失败后仍须按本目录回退决策处理现场。
