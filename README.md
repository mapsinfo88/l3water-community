# l3water — L3 后端

Java 17 / Spring Boot 3.2 / Maven 多模块后端，提供网关、鉴权、业务微服务、共享领域组件、BPM 适配层和低代码映射引擎。

## 快速开始

| 目标 | 路径 | 前置 |
|---|---|---|
| 只看前端界面 | `../l3-web` 的 Prism Mock | Node 22+ / pnpm 9+ |
| 验证真实登录与工单链 | 本仓 + demo 备份 | JDK 17 / Maven 3.9+ / MySQL 8 |
| 完整内部开发 | `run-local -Tier full` | 同上，且企业模块齐全 |

```bash
bash scripts/preflight.sh backend
bash scripts/run-local.sh backend
```

Windows：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1 -Tier backend
powershell -ExecutionPolicy Bypass -File scripts\run-local.ps1 -Tier backend
```

完整部署、数据库恢复和验证命令见 [DEPLOY.md](DEPLOY.md)；集成商验收使用 [docs/INTEGRATOR-ACCEPTANCE.md](docs/INTEGRATOR-ACCEPTANCE.md)。

## 版本、升级与支持

- [RELEASE-POLICY.md](RELEASE-POLICY.md)：平台、契约、schema 与商业制品的版本边界和发布流程。
- [UPGRADE.md](UPGRADE.md)：备份、手工增量、验证、业务验收与回退限制。
- [SUPPORT.md](SUPPORT.md)：支持窗口、安全响应目标、问题报告和商业支持边界。
- [COMMERCIAL-COMPATIBILITY.md](COMMERCIAL-COMPATIBILITY.md)：核心/商业配对、授权诊断、联合回归与客户退出导出清单。
- [docs/INTEGRATOR-LICENSING-FAQ.md](docs/INTEGRATOR-LICENSING-FAQ.md)：BSL/AUG、项目制集成商授权、年度支持、LTS、FDE 与商标边界。
- [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) / [sbom/README.md](sbom/README.md)：第三方许可取证、SBOM 生成与漂移核验。

## 架构、契约与扩展

- [ARCHITECTURE.md](ARCHITECTURE.md)：20 个子模块 + 父 POM 的社区 reactor、依赖图、路由和接口接线状态；商业增量在独立私有仓维护。
- [CONTRACT-COMPATIBILITY.md](CONTRACT-COMPATIBILITY.md)：OpenAPI 真源/镜像、混合响应、错误语义与数据库回退纪律。
- [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md)：基于 MAP-01 实际调用链冻结的首批 Java API、SPI、映射格式和发布目录契约。
- [EXTENDING.md](EXTENDING.md)：当前可行的扩展路径与显式激活限制；没有 drop-in 插件发现。
- [MAPPING-COOKBOOK.md](MAPPING-COOKBOOK.md)：使用第二套虚构 schema 完成校验、预览、H2/隔离 MySQL 执行、激活、查询与回退。
- [examples/extensions/README.md](examples/extensions/README.md)：独立 Maven Java 示例；先安装社区制品，再运行 `mvn -f examples/extensions/pom.xml test`。

首批稳定 API/SPI 以 [docs/STABLE-API-SPI.md](docs/STABLE-API-SPI.md) 为准；示例编译通过不代表运行时自动发现，未列入稳定清单的接口也不代表生产稳定。

## 构建

```bash
# 公开社区基线：只包含社区模块
mvn -Pcommunity -DskipTests package
```

`run-local.sh` / `run-local.ps1` 固定使用 `community` profile：

```bash
bash scripts/run-local.sh --show-profile
```

```powershell
powershell -ExecutionPolicy Bypass -File scripts\run-local.ps1 -ShowProfile
```

提交前运行：

```powershell
scripts\ci-offline.bat -Offline
```

发布范围与文档门禁可单独复跑：

```bash
node scripts/check-public-docs.mjs
node scripts/check-version-consistency.mjs
node scripts/test-pack-release.mjs
node scripts/pack-release.mjs --candidate
```

## 工程边界

| 项 | 约定 |
|---|---|
| 社区 reactor | 20 个模块 + 父 POM |
| 企业增量 | `l3-commercial`、`mapping-console-service`；独立私有仓，不在本基线 |
| Java / Spring Boot | 17 / 3.2.12 |
| 注册中心 | 当前不引入，使用静态路由 |
| 契约真源 | `../l3-web/contracts/`，本仓 `contracts/` 为只读镜像 |
| 部署主线 | 本地直跑；Docker/Compose 暂缓，不是前置条件 |

## 模块

| 模块 | 用途 |
|---|---|
| `api-gateway` | 唯一 HTTP 入口与静态路由 |
| `auth-portal-service` | 登录、会话与 token |
| `monitor-service` | 监测与加氯面板 |
| `alarm-service` | 报警与待办 |
| `leak-service` | 测漏计划与任务 |
| `routing-service` | 巡检 |
| `bpm-adapter-service` | 自研流程引擎适配边界 |
| `dispatch-service` | 派单与工单 |
| `equip-service` | 设施设备 |
| `kpi-service` | 考核报表 |
| `gis-service` | GIS |
| `file-service` | 附件 |
| `system-service` | 系统管理 |
| `mobile-service` | 移动端接口；移动端客户端暂缓首发 |
| `l3-security` / `l3-sysconfig` | 安全与配置共享组件 |
| `l3-core-domain` / `l3-connector` / `l3-metadata` / `l3-act` | 领域、映射、元数据与流程适配 |
| `l3-commercial` / `mapping-console-service` | 企业授权与映射控制台，不在社区 reactor |

## 开源与商业边界

本项目采用 BSL 1.1，属于 **source-available（源码可见）**，不是 OSI 认证的开源许可。每个版本首次公开发布满 3 年后转为 Apache-2.0。

- 公开核心：网关、鉴权、业务服务、映射引擎、demo 映射、表单与 BPM 相关开源部分。
- 商业层：映射控制台、License 实现、算法/模型包、高级治理、LTS 与支持服务。
- 客户/FDE 私有：真实 mapping、完整生产 DDL、安装器、客户数据与验收记录。

本公开基线不包含企业源码；商业控制面与 FDE 交付线在独立私有仓维护。公开组件与商业制品的边界见 [COMMERCIAL-COMPATIBILITY.md](COMMERCIAL-COMPATIBILITY.md)。

## 目录

```text
l3water/
├── <模块>/                 Maven 模块
├── contracts/              后端契约镜像
├── db-backup/             版本化 demo 备份
├── db/migration/          手工增量 SQL 与模板
├── deploy/                 配置样例与部署资产
├── examples/               独立扩展示例与合成映射 fixture
├── docs/                   部署、验收与边界文档
└── scripts/                构建、启动、校验与打包脚本
```
