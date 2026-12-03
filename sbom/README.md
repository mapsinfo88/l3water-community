# SBOM 生成与核验

本目录保存 `0.1.0-m0` 候选源码的脱敏依赖清单。SBOM 用于追溯直接和传递依赖，不替代法务结论、发布批准或最终归档校验。

## 1. 文件

| 文件 | 用途 |
|---|---|
| `backend-dependency-tree.txt` | 社区 Maven reactor 的完整文本依赖树 |
| `backend-sbom.cdx.json` / `backend-sbom.csv` | 117 个后端 Maven 组件 |
| `frontend-sbom.cdx.json` / `frontend-sbom.csv` | 817 个前端 npm 组件，区分 runtime 与 development |
| `sbom-summary.json` | 许可表达式计数与待审项汇总 |
| `../scripts/generate-sbom.mjs` | 确定性生成、许可归一化和漂移检查 |
| `../scripts/test-generate-sbom.mjs` | 解析、分类、特殊许可、确定性和 CSV 转义回归 |

CycloneDX 使用 1.5 schema。后端组件带实际 jar 的 SHA-256；前端组件当前以 lockfile 哈希作为输入完整性证据，不虚构组件制品哈希。

## 2. 输入与输出

原始采集输入包含本机绝对路径，不提交：

- `sbom/backend-dependency-tree.json`：本地临时输入，忽略；
- `sbom/frontend-licenses.json`：运行期采集输入，忽略；
- `sbom/frontend-all-licenses.json`：全量采集输入，忽略。

只提交脱敏后的依赖树、CycloneDX、CSV 和汇总。生成器默认 Maven 仓库为 `~/.m2/repository`，可通过 `MAVEN_REPO_LOCAL` 或 `--maven-repo` 覆盖；公开清单不记录本机仓库路径。

## 3. 重新采集

在仓库根目录执行，必要时按本机环境设置 `MAVEN_REPO_LOCAL`：

```bash
TREE_OUT="${TMPDIR:-/tmp}/backend-dependency-tree.txt"
rm -f "$TREE_OUT"
mvn -B -Pcommunity \
  org.apache.maven.plugins:maven-dependency-plugin:3.6.1:tree \
  -DoutputType=text -DappendOutput=true \
  -DoutputFile="$TREE_OUT"

cd ../l3-web
pnpm install --frozen-lockfile
pnpm licenses list --prod --json > ../l3water/sbom/frontend-licenses.json
pnpm licenses list --json > ../l3water/sbom/frontend-all-licenses.json

cd ../l3water
node scripts/generate-sbom.mjs --backend-tree "$TREE_OUT" --write
node scripts/generate-sbom.mjs --backend-tree "$TREE_OUT"
node --test scripts/test-generate-sbom.mjs
```

`--write` 只更新公开输出；不带 `--write` 时逐字节比较公开输出，发现漂移即失败。CI 采集到 `$RUNNER_TEMP` 并用 `--backend-tree` 指过去，不改写已提交的依赖树，采集到的原始输入也不进入归档。

`appendOutput=true` 是把 21 个 reactor 模块的树拼成一份，因此采集前必须先删掉目标文件；直接在已有内容上追加会得到双份依赖树。输入指纹按 LF 归一，Windows 工作区的 CRLF 与 git blob、Linux runner 的 LF 得到同一哈希。

## 4. 许可归一化边界

- Maven 多许可声明按 `OR` 表达，不把可选择许可误写成必须同时满足。
- POM 未声明许可时递归读取父 POM；仍无依据时输出 `NOASSERTION` 并进入待审列表。
- MySQL Connector/J 使用 GPL-2.0-only WITH Universal-FOSS-exception-1.0，并附上游全文。
- `bpmn-js` 保留水印条款，`speakingurl` 使用 BSD-3-Clause，不因包元数据模糊而覆盖上游文本。
- 当前 `NOASSERTION` 为 0，但 Logback、Jakarta Annotation、MySQL Connector/J、H2 以及前端开发期 MPL/Python/CC-BY/BlueOak 组件仍需按实际分发方式完成法务审阅。

许可结论与分发动作见 [THIRD-PARTY-NOTICES.md](../THIRD-PARTY-NOTICES.md) 和 [集成商许可 FAQ](../docs/INTEGRATOR-LICENSING-FAQ.md)。
