# l3water 端口表

端口用于本地直跑与部署校验。新增服务必须同时更新本表、对应模块的 `application.yml`、网关路由和 `deploy/check-deploy.mjs` 的显式清单。

| 服务 | 模块 | 端口 | 说明 |
|---|---|---:|---|
| 网关 | `api-gateway` | 8180 | 统一入口；不提供可直接判活的 `/actuator/health`，用登录或业务转发验证 |
| 认证 | `auth-portal-service` | 8181 | 登录、会话、token 与门户聚合 |
| 监测 | `monitor-service` | 8182 | 监测读取；加氯面板当前为只读 |
| 报警 | `alarm-service` | 8183 | 报警聚合、待办与设置 |
| 测漏 | `leak-service` | 8184 | 测漏计划与任务；完整后端需要，demo 最小链不需要 |
| 巡检 | `routing-service` | 8185 | 巡检任务 |
| 流程 | `bpm-adapter-service` | 8186 | 流程引擎适配边界 |
| 派单 | `dispatch-service` | 8187 | 调度与工单 |
| 设施 | `equip-service` | 8188 | 设备设施 |
| 考核 | `kpi-service` | 8189 | 指标与报表 |
| GIS | `gis-service` | 8190 | 地图与空间查询 |
| 文件 | `file-service` | 8191 | 附件上传与下载 |
| 系统 | `system-service` | 8192 | 部门、人员、角色与菜单；完整后端需要，demo 最小链不需要 |
| 移动接口 | `mobile-service` | 8193 | 移动端接口；移动端客户端暂缓首发 |
| 映射控制台 | `mapping-console-service` | 8194 | 商业 L2，独立私有仓；社区网关保留契约路由，未部署时预期 503 |

## 最小 demo 后端

公开 demo 只启动认证 8181、派单 8187 和网关 8180。系统 8192、测漏 8184 及其他服务属于完整后端，不是这条已验证 demo 链路的前置。`preflight` 的 backend 层级必须检查这三个端口。

## 健康检查

demo 最小链的 Servlet 服务 context-path 为 `/vdms`：

```bash
curl http://127.0.0.1:8181/vdms/actuator/health
curl http://127.0.0.1:8187/vdms/actuator/health
```

网关 8180 对未绑定微服务的路径返回结构化 404，这是路由逻辑生效的表现。验证网关请使用 `DEPLOY.md` §7.2 的登录链路。
