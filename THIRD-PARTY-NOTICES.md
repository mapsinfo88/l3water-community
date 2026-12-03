# 后端第三方依赖许可声明（l3water）

> 更新日期：2026-12-02。范围：`0.1.0-m0` 社区 reactor 的 117 个第三方 Maven 坐标，其中 85 个编译/运行期必需、32 个可选或测试期依赖。完整机器可读清单见 [SBOM 说明](sbom/README.md)、[CycloneDX](sbom/backend-sbom.cdx.json) 与 [CSV](sbom/backend-sbom.csv)。

本声明记录依赖许可事实和随发行包需要保留的材料，不构成法务意见。项目自有代码采用 [BSL 1.1](LICENSE)；第三方组件仍按其各自许可使用，BSL 不覆盖、替换或放宽第三方条款。

## 1. 取证方法与当前结果

- 坐标来自社区 Maven reactor 的完整依赖树，不只扫描直接依赖。
- 许可字段来自依赖 POM 及其父 POM；jar 校验值来自实际构建使用的 Maven 制品。
- MySQL Connector/J、slf4j-api 与 Bouncy Castle 另附上游许可文本，避免只依赖 POM 字段。
- 当前 117 个坐标均有许可表达式，`NOASSERTION` 为 0；这不等于法务已经批准分发。
- 前端 817 个 npm 组件见 [l3-web 第三方声明](../l3-web/THIRD-PARTY-NOTICES.md) 和发布包内的前端 SBOM。

## 2. 许可分布

| 许可表达式 | 数量 |
|---|---:|
| Apache-2.0 | 93 |
| BSD-3-Clause | 3 |
| CC0-1.0 | 1 |
| CC0-1.0 OR BSD-2-Clause | 1 |
| EDL-1.0 | 2 |
| EPL-1.0 OR LGPL-2.1-only | 2 |
| EPL-2.0 | 6 |
| EPL-2.0 OR GPL-2.0-only WITH Classpath-exception-2.0 | 1 |
| GPL-2.0-only WITH Universal-FOSS-exception-1.0 | 1 |
| MIT | 5 |
| MIT-0 | 1 |
| MPL-2.0 OR EPL-1.0 | 1 |

## 3. 需要特别保留的组件

| 组件 | 版本 | 许可表达式 | 当前处理 |
|---|---|---|---|
| `mysql:mysql-connector-java` | 8.0.20 | GPL-2.0-only WITH Universal-FOSS-exception-1.0 | 附 [上游许可全文](licenses/mysql-connector-java-8.0.20-LICENSE.txt)；保持驱动不变，不把驱动源码并入本项目源码；**例外不适用本项目（见 §4），仅以 Maven 坐标声明，不随任何包/镜像交付驱动二进制** |
| `ch.qos.logback:logback-classic` / `logback-core` | 1.4.14 | EPL-1.0 OR LGPL-2.1-only | 按可选许可履行对应通知、源码和修改声明义务；不得表述为“无 copyleft” |
| `jakarta.annotation:jakarta.annotation-api` | 2.1.1 | EPL-2.0 OR GPL-2.0-only WITH Classpath-exception-2.0 | 保留上游声明；Classpath Exception 的适用范围由法务按实际分发方式确认 |
| `com.h2database:h2` | 2.2.224 | MPL-2.0 OR EPL-1.0 | 当前为可选/测试依赖；若随产品分发，仍需保留许可并履行适用义务 |
| `jakarta.activation-api` / `jakarta.xml.bind-api` | 2.1.3 / 4.0.2 | EDL-1.0 | 当前为可选依赖；随包时保留上游许可文本 |
| `org.slf4j:slf4j-api` | 2.0.16 | MIT | 已从制品内 `META-INF/LICENSE` 取证并附 [许可文本](licenses/slf4j-api-2.0.16-LICENSE.txt) |
| `org.bouncycastle:bcprov-jdk18on` 等 Bouncy Castle 组件 | 1.78 | MIT | POM 使用 “Bouncy Castle Licence” 名称；已附 [上游许可文本](licenses/bouncycastle-1.78-LICENSE.txt) |

## 4. MySQL Connector/J 专项边界

上游文本将 MySQL Connector/J 8.0 发布为 GPLv2，并同时适用 Universal FOSS Exception 1.0。**该例外不适用于本项目**：例外的适用前提是对端软件采用 OSI 认可和/或 FSF 认定为自由的许可，而本项目采用 [BSL 1.1](LICENSE)（其文本明示不是开源许可），不满足该前提，且例外文本自身排除对非 "Other FOSS" 软件的效力。该结论已由权利方法务书面确认（LEGAL-20261201-01，2026-12-01，选项 A）。

由此确定本项目当前的分发边界：

- **允许**：公开"源码 + 依赖坐标"形态（`0.1.0-m0` 发行包即此形态，不含任何 `.jar`/`.war`）；随包保留驱动上游许可全文；说明 MySQL 8 为运行前置，驱动由集成方构建时自行从 Maven Central 获取。
- **禁止**：把驱动 jar 随源码包或镜像交付；提供内嵌驱动的发行版；把内嵌驱动的 fat jar 或容器镜像作为 Release 附件分发；在任何物料中宣称"本项目与驱动的组合可自由商用"。
- 各版本 Change Date 之后自有代码转为 Apache-2.0 的版本，才可能满足例外前提，且仍须满足"完整对应源码"等条件；在此之前不得暗示"开源即无 GPL 义务"。

修改驱动、链接其他 Oracle 组件或改变分发方式的，必须重新评估本节结论。

## 5. 发布检查状态

- [x] 后端直接与传递依赖已纳入 SBOM。
- [x] MySQL、slf4j、Bouncy Castle 许可文本已随公开源码保存。
- [x] SBOM 生成器具备漂移检查和回归测试。
- [x] 法务/商务出具可公开发布的书面结论（LEGAL-20261201-01，2026-12-01 签署；为有条件发布，签署后修改版本待签署人复核）。
- [ ] 最终候选包的 SBOM、NOTICE、组件矩阵和归档清单完成会签。
- [ ] 人类发布批准人签署最终 Release 证据。

集成商的许可、转售、支持与 FDE 边界见 [集成商许可 FAQ](docs/INTEGRATOR-LICENSING-FAQ.md)。该 FAQ 在法务确认前同样不是合同或法律意见。
