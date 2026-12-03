# contracts/ — 后端契约镜像

OpenAPI 契约真源位于相邻前端仓 `../l3-web/contracts/`。本目录只保存后端构建、校验和联调所需的镜像，不提供独立写路径。

## 同步与校验

在前端仓执行：

```bash
node scripts/sync-contracts.mjs write
node scripts/sync-contracts.mjs check
```

- `write`：以前端真源覆盖后端镜像；真源不存在的后端契约只报告，不删除。
- `check`：比较两侧文件，漂移即退出非零，已接入前端离线 CI。

后端单独校验镜像结构：

```bash
node scripts/verify-contracts.mjs
```

## 版本

- 整套契约版本戳：`contracts/VERSION`，由前端真源维护。
- 单份 OpenAPI 的 `info.version` 保留其域批次号。
- 契约版本与平台发布版本分开管理；不得用平台版本批量改写契约历史。

## 修改流程

1. 在前端仓修改 `*.openapi.yaml`、消费清单或样例。
2. 运行 `node scripts/contract.mjs check`。
3. 运行 `node scripts/sync-contracts.mjs write` 更新本镜像。
4. 在两仓分别运行对应门禁，同批提交。

禁止手改本目录镜像，也禁止把作者机器路径、内部方案或真实客户数据写入契约。
