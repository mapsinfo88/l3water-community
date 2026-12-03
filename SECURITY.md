# 安全策略 · L3 平台

## 报告漏洞

**不要**在公开 issue 里报告安全漏洞。请发邮件到 `contract@mapsinfo.net`，
标题格式 `[SECURITY] <模块> - <一句话>`，并附：

- 影响范围（哪个服务 / 哪个端点 / 哪个版本）
- 复现步骤（最小可复现）
- 已验证的影响（能否越权 / 读他人数据 / 写库）
- 建议修复（可选）

我们会在 2 个工作日内确认收到，修复后再公开细节。

## 支持版本

安全修复范围以 [SUPPORT.md](SUPPORT.md) 的版本表为准。当前 `0.1.0-m0` 是本地候选版本，仅覆盖阻塞安装、启动或安全的问题；尚不存在已发布的稳定 minor 或上一个 minor。社区响应目标不构成商业 SLA。

## 已知必须在开源前清零的技术债

公开发布前必须重新核验以下安全项，并以当前测试和部署证据为准：

- 示例口令迁移：demo 可使用 `{plain}` 标记并在首次登录后升级；生产库必须清零
- JWT 校验：签名、有效期、issuer、audience 与 jti 吊销都必须生效
- 附件访问：校验归属与授权，禁止路径穿越
- 异常处理：不得向客户端回显数据库结构或内部堆栈

## 部署安全基线

- 不要暴露 8181~8194 业务端口到公网，只经网关 8180；
- 8186（bpm-adapter）部署时必须确认只绑定预期接口，避免绕过网关；
- `.env` / 数据库口令 / JWT 密钥不得提交到 git；
- demo 示例库（`deploy/db/example/`）只有重造数据，不含真实个人信息；
- MySQL Connector/J 8.0.20 为 GPLv2 + FOSS Exception，分发时须随附声明，见 `THIRD-PARTY-NOTICES.md`。

## 安全设计取舍（不要"顺手改掉"）

- `DbRevocationStore` 查不到吊销状态时 `return true`（fail-closed）：缺表时全站 401 是正确的安全行为，
  不要让"登录失败"变成"放行"。排查顺序见 `deploy/README.md` §3.1。
- `l3-security` 的写路径鉴权是显式名单：新写接口必须登记 `AuthzRules`，
  否则一律 403（`check-authz-rules.mjs` 会拦）。
- 商标与 BSL 条款：`LICENSE` / `THIRD-PARTY-NOTICES.md` 未定稿前，不对外宣称"源码不公开"。
