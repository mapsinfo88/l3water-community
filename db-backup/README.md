# db-backup — demo 数据备份（release 三件套之一）

> 交付三件套：**源码 zip + 本目录备份 + DEPLOY.md**。备份与源码**成对发布**：
> 版本写在文件名里（`l3-demo-<版本>.sql`），且必须与 `DEPLOY.md` 开头声明的版本一致——
> 错配会出现"字段不存在"，使用前先对版本。

## 当前状态

**已生成并完成隔离验收（2026-11-30）**：`l3-demo-0.1.0-m0.sql` 由 `scripts/gen-demo-backup.mjs`
纯文本生成，包含 12 张表、1 个演示账号、3 条事件、2 张测漏工单和 1 条附件记录，全部为虚构数据。
列清单以 `mappings/demo-*.yaml` 为链路真源，不复制真实客户结构。

已在绑定 `127.0.0.1` 的隔离 MySQL 8.0.46 上逐字恢复本备份，并完成登录、会话、两张工单、
令牌吊销、附件读取/新增/删除及缺失参数负例验收。该结果只证明 demo 与对应源码候选版本可用，
不构成生产迁移、真实客户 schema 或公开发布批准。

## 内容边界（开源尺度，见 docs/开源尺度与商业保护 §3.2）

| 给 | 不给 |
|---|---|
| 10~15 张核心表的**数据**（用户、菜单权限、事件、工单、字典） | 其余 40+ 张表 |
| `CREATE TABLE` **仅主键**，无外键、无业务索引 | 完整索引设计、外键约束、分区策略 |
| 表名 `demo_*` 前缀（虚构，避免泄露真实命名习惯） | 客户真实表名/列名 |
| `admin` 一个账号（初始口令见 DEPLOY.md §7.2） | 任何真实人员的姓名/手机号/身份信息 |
| 少量字典与示例工单（全部虚构） | 任何客户真实业务数据 |
| —— | 视图 / 存储过程 / 函数 / 触发器（一律不含，生成时剥离 `DEFINER`） |

**为什么连索引都不给**：索引设计反映真实查询模式——"在 `Event_Time + Is_Submit` 上建复合索引"
等于告诉对方"客户最常按这两个字段查"。这是业务理解，属资产。

## 重新生成（维护者）

```bash
cd l3water
node scripts/gen-demo-backup.mjs      # 输出 db-backup/l3-demo-0.1.0-m0.sql
node scripts/pack-release.mjs         # 按 manifest 打包（默认后端 + 前端 + 本备份）
node scripts/test-pack-release.mjs    # 发布范围与负例测试
```

改表/列时必须同步两处：`mappings/demo-*.yaml`（链路真源）与 `scripts/gen-demo-backup.mjs`
的列清单——**改了一处没改另一处，恢复后会报“字段不存在”**；修改后必须重新执行恢复和 HTTP 验收。

真实结构的只读导出（供对照，私有不出包）：
`.tools/private-mappings/schema/prod-structure.sql`（云生产库 11 表，SHOW CREATE TABLE）。

## 恢复（使用者侧）

见根目录 `DEPLOY.md` §4——恢复前三条 `SET`、一条命令、三条自检。
**与 `deploy/db/example/` 的建库脚本互斥**：备份恢复过的库不要再跑建库脚本。
