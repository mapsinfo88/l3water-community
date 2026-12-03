# 0.1.0-m0：BPM 新表单绑定表

本增量把 `FormBindingWriteService` 过去在运行期自动执行的建表动作改为受审手工 SQL。适用于尚未创建 `l3_form_binding` 的数据库；已由旧版本自动创建且结构一致的数据库可仅执行 precheck/verify。

- 前置：已具备 BPM 基础表 `bpm_version_deploy_log` 和 `bpm_definition_version.ACTDEPLOYID`。
- 执行账号：具备目标 schema 的建表/查询权限、`CREATE ROUTINE` 和 `ALTER ROUTINE` 权限（precheck/verify 使用断言过程，并用 `DROP PROCEDURE` 清理本脚本旧过程）；口令只通过受控环境提供。
- 影响：新增一张绑定表，不修改业务数据，不回填 `bpm_eform_set`。
- 顺序：`precheck.sql` → `V1__l3-form-binding.sql` → `verify.sql`；precheck/verify 断言列、主键、唯一索引、版本查询索引和存储引擎，失败时以 `SIGNAL SQLSTATE '45000'` 终止，不能当作警告继续。
- 回退：见 `ROLLBACK.md`；有绑定数据时默认备份恢复或前向修复，不直接删表。
- 状态：已在本机隔离 MySQL 8.0.46 完成 precheck、V1、verify、真实 API/数据库闭环、空表回退和迁移前备份恢复验证；生产实例未执行本增量。

服务启动和读取/写入接口都不会自动执行本目录 SQL；启动器只读校验部署日志表、部署 ID 列和表单绑定表，缺失时停止启动并指向 `db/migration/0.1.0-m0/`，接口也不会隐式创建 schema。
