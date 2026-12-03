 import { createHash } from "node:crypto";
import {
  existsSync,
  mkdirSync,
  readFileSync,
  writeFileSync
} from "node:fs";
import { dirname, join, resolve } from "node:path";
import { homedir } from "node:os";
import { fileURLToPath } from "node:url";

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const BACKEND_VERSION = "0.1.0-m0";
const FRONTEND_VERSION = "0.1.0-m0";

const LICENSE_ALIASES = new Map([
  ["apache license, version 2.0", "Apache-2.0"],
  ["the apache software license, version 2.0", "Apache-2.0"],
  ["the apache license, version 2.0", "Apache-2.0"],
  ["apache license 2.0", "Apache-2.0"],
  ["apache 2.0", "Apache-2.0"],
  ["apache-2.0", "Apache-2.0"],
  ["mit license", "MIT"],
  ["mit", "MIT"],
  ["bsd 2-clause license", "BSD-2-Clause"],
  ["bsd-2-clause", "BSD-2-Clause"],
  ["bsd 3-clause license", "BSD-3-Clause"],
  ["3-clause bsd license", "BSD-3-Clause"],
  ["bsd license 3", "BSD-3-Clause"],
  ["bsd-3-clause", "BSD-3-Clause"],
  ["isc license", "ISC"],
  ["isc", "ISC"],
  ["mozilla public license 2.0", "MPL-2.0"],
  ["mpl 2.0", "MPL-2.0"],
  ["mpl-2.0", "MPL-2.0"],
  ["eclipse public license 2.0", "EPL-2.0"],
  ["eclipse public license v2.0", "EPL-2.0"],
  ["epl 2.0", "EPL-2.0"],
  ["epl-2.0", "EPL-2.0"],
  ["eclipse public license 1.0", "EPL-1.0"],
  ["eclipse public license - v 1.0", "EPL-1.0"],
  ["epl 1.0", "EPL-1.0"],
  ["epl-1.0", "EPL-1.0"],
  ["eclipse distribution license - v 1.0", "EDL-1.0"],
  ["edl 1.0", "EDL-1.0"],
  ["edl-1.0", "EDL-1.0"],
  ["gnu lesser general public license", "LGPL-2.1-only"],
  ["gpl2 w/ cpe", "GPL-2.0-only WITH Classpath-exception-2.0"],
  ["bouncy castle licence", "MIT"],
  ["public domain, per creative commons cc0", "CC0-1.0"],
  ["cc0 1.0 universal", "CC0-1.0"],
  ["cc0-1.0", "CC0-1.0"],
  ["blue oak model license 1.0.0", "BlueOak-1.0.0"],
  ["blueoak-1.0.0", "BlueOak-1.0.0"],
  ["python license 2.0", "Python-2.0"],
  ["python-2.0", "Python-2.0"],
  ["creative commons attribution 4.0 international", "CC-BY-4.0"],
  ["cc-by-4.0", "CC-BY-4.0"],
  ["0bsd", "0BSD"],
  ["zlib license", "Zlib"],
  ["zlib", "Zlib"]
]);

function sha256(value) {
  return createHash("sha256").update(value).digest("hex");
}

function fileSha256(file) {
  return existsSync(file) ? sha256(readFileSync(file)) : null;
}

export function inputFingerprint(text) {
    return sha256(text.replace(/\r\n/g, "\n"));
}

function xmlField(xml, tag) {
  const source = xml.replace(/<!--[\s\S]*?-->/g, "");
  return new RegExp(`<${tag}\\b[^>]*>([\\s\\S]*?)<\\/${tag}\\s*>`).exec(source)?.[1]?.trim() ?? null;
}

function pomLicenses(xml) {
  const source = xml.replace(/<!--[\s\S]*?-->/g, "");
  const block = /<licenses\b[^>]*>([\s\S]*?)<\/licenses\s*>/.exec(source)?.[1];
  if (!block) return [];
  return [...block.matchAll(/<license\b[^>]*>([\s\S]*?)<\/license\s*>/g)].map(match => ({
    name: xmlField(match[1], "name"),
    url: xmlField(match[1], "url")
  }));
}

function pomParent(xml) {
  const block = /<parent\b[^>]*>([\s\S]*?)<\/parent\s*>/.exec(xml)?.[1];
  if (!block) return null;
  return {
    groupId: xmlField(block, "groupId"),
    artifactId: xmlField(block, "artifactId"),
    version: xmlField(block, "version")
  };
}

function normalizeLicense(value) {
  if (!value) return null;
  const trimmed = value.trim();
  const alias = LICENSE_ALIASES.get(trimmed.toLowerCase());
  if (alias) return alias;
  if (/^(?:\([^)]*\)|[A-Za-z0-9.-]+)(?:\s+(?:AND|OR|WITH)\s+.*)?$/.test(trimmed)) {
    if (/\b(?:AND|OR|WITH)\b/.test(trimmed) || /^[A-Za-z0-9][A-Za-z0-9.+-]*$/.test(trimmed)) {
      return trimmed;
    }
  }
  return null;
}

function mavenPomPath(repo, groupId, artifactId, version) {
  return join(repo, groupId.replaceAll(".", "/"), artifactId, version, `${artifactId}-${version}.pom`);
}

function resolveMavenLicense(repo, coordinate, visited = new Set()) {
  const key = `${coordinate.groupId}:${coordinate.artifactId}:${coordinate.version}`;
  if (visited.has(key)) return [];
  visited.add(key);
  const pom = mavenPomPath(repo, coordinate.groupId, coordinate.artifactId, coordinate.version);
  if (!existsSync(pom)) return [];
  const xml = readFileSync(pom, "utf8");
  const declared = pomLicenses(xml);
  if (declared.length > 0) return declared;
  const parent = pomParent(xml);
  if (!parent?.groupId || !parent.artifactId || !parent.version) return [];
  return resolveMavenLicense(repo, parent, visited);
}

function declaredLicenseComponent(declared) {
  if (!declared || declared.length === 0) {
    return { expression: "NOASSERTION", review: true, declared: [] };
  }
  const names = declared.map(item => item.name).filter(Boolean);
  const normalized = names.map(normalizeLicense).filter(Boolean);
  if (normalized.length !== names.length || normalized.length === 0) {
    return { expression: "NOASSERTION", review: true, declared };
  }
  return {
    expression: normalized.join(" OR "),
    review: false,
    declared
  };
}

export function parseBackendTree(text) {
  const components = new Map();
  let currentModule = null;
  for (const line of text.split(/\r?\n/)) {
    if (!line.trim()) continue;
    const root = /^([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):([^:\s]+)\s*$/.exec(line);
    if (root) {
      currentModule = `${root[1]}:${root[2]}`;
      continue;
    }
    const match = /([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):([^:\s]+):([^:\s]+)(?::([^:\s]+))?\s*$/.exec(line);
    if (!match) continue;
    const [, groupId, artifactId, type, versionOrClassifier, scopeOrVersion, classifiedScope] = match;
    const classifier = classifiedScope ? versionOrClassifier : null;
    const version = classifiedScope ? scopeOrVersion : versionOrClassifier;
    const scope = classifiedScope ?? scopeOrVersion;
    if (groupId === "com.l3water") continue;
    const key = `${groupId}:${artifactId}:${type}:${classifier ?? ""}:${version}`;
    const existing = components.get(key);
    if (existing) {
      existing.scopes.add(scope);
      if (currentModule) existing.modules.add(currentModule);
      continue;
    }
    components.set(key, {
      ecosystem: "maven",
      groupId,
      name: artifactId,
      type,
      classifier,
      version,
      scopes: new Set([scope]),
      modules: new Set(currentModule ? [currentModule] : [])
    });
  }
  return [...components.values()].map(component => ({
    ...component,
    scopes: [...component.scopes].sort(),
    modules: [...component.modules].sort()
  }));
}

function purlForMaven(component) {
  const qualifier = component.classifier ? `?classifier=${encodeURIComponent(component.classifier)}` : "";
  return `pkg:maven/${encodeURIComponent(component.groupId)}/${encodeURIComponent(component.name)}@${encodeURIComponent(component.version)}${qualifier}`;
}

function purlForNpm(name, version) {
  if (name.startsWith("@")) {
    const slash = name.indexOf("/");
    const scope = name.slice(0, slash);
    const unscoped = name.slice(slash + 1);
    return `pkg:npm/${encodeURIComponent(scope)}/${encodeURIComponent(unscoped)}@${encodeURIComponent(version)}`;
  }
  return `pkg:npm/${encodeURIComponent(name)}@${encodeURIComponent(version)}`;
}

function npmIdentity(name, version) {
  return `${name}@${version}`;
}

export function buildFrontendComponents(productionInventory, fullInventory) {
  const runtime = new Set();
  for (const packages of Object.values(productionInventory)) {
    for (const item of packages) {
      for (const version of item.versions ?? []) runtime.add(npmIdentity(item.name, version));
    }
  }
  const components = new Map();
  for (const [licenseKey, packages] of Object.entries(fullInventory)) {
    for (const item of packages) {
      for (const version of item.versions ?? []) {
        const key = npmIdentity(item.name, version);
        const existing = components.get(key);
        if (existing) {
          if (licenseKey !== existing.declaredLicense) existing.declaredLicenses.push(licenseKey);
          continue;
        }
        components.set(key, {
          ecosystem: "npm",
          name: item.name,
          version,
          declaredLicense: licenseKey,
          declaredLicenses: [licenseKey],
          author: item.author ?? null,
          homepage: item.homepage ?? null,
          description: item.description ?? null,
          scope: runtime.has(key) ? "runtime" : "development"
        });
      }
    }
  }
  return [...components.values()].sort((a, b) => a.name.localeCompare(b.name) || a.version.localeCompare(b.version));
}

function frontendLicense(component) {
  if (component.name === "bpmn-js") {
    return {
      expression: "MIT AND LicenseRef-bpmn-io-watermark-preservation",
      review: false,
      notice: "licenses/bpmn-js-18.31.1-LICENSE.txt"
    };
  }
  if (component.name === "speakingurl") {
    return {
      expression: "BSD-3-Clause",
      review: false,
      notice: "licenses/speakingurl-14.0.1-LICENSE.txt"
    };
  }
  if (component.declaredLicense === "Unknown" || component.declaredLicense === "BSD") {
    return { expression: "NOASSERTION", review: true, declared: component.declaredLicenses };
  }
  const expression = normalizeLicense(component.declaredLicense);
  return expression
    ? { expression, review: false, declared: component.declaredLicenses }
    : { expression: "NOASSERTION", review: true, declared: component.declaredLicenses };
}

function backendLicense(component, repo) {
  if (component.groupId === "mysql" && component.name === "mysql-connector-java") {
    return {
      expression: "GPL-2.0-only WITH Universal-FOSS-exception-1.0",
      review: false,
      notice: "licenses/mysql-connector-java-8.0.20-LICENSE.txt"
    };
  }
  const declared = resolveMavenLicense(repo, {
    groupId: component.groupId,
    artifactId: component.name,
    version: component.version
  });
  return declaredLicenseComponent(declared);
}

function mavenJarPath(repo, component) {
  const classifier = component.classifier ? `-${component.classifier}` : "";
  const extension = component.type === "bundle" ? "jar" : component.type;
  return join(
    repo,
    component.groupId.replaceAll(".", "/"),
    component.name,
    component.version,
    `${component.name}-${component.version}${classifier}.${extension}`
  );
}

function cdxLicense(license) {
  if (license.expression === "NOASSERTION") {
    return [{ license: { name: "NOASSERTION" } }];
  }
  if (/^[A-Za-z0-9][A-Za-z0-9.+-]*$/.test(license.expression)) {
    return [{ license: { id: license.expression } }];
  }
  return [{ expression: license.expression }];
}

function properties(entries) {
  return Object.entries(entries)
    .filter(([, value]) => value !== undefined && value !== null && value !== "")
    .map(([name, value]) => ({ name, value: String(value) }));
}

function buildBackendRecords(tree, repo) {
  return parseBackendTree(tree).map(component => {
    const jar = mavenJarPath(repo, component);
    const license = backendLicense(component, repo);
    const purl = purlForMaven(component);
    return {
      ecosystem: "maven",
      group: component.groupId,
      name: component.name,
      version: component.version,
      type: component.type,
      classifier: component.classifier,
      scope: component.scopes.some(scope => ["compile", "runtime"].includes(scope)) ? "required" : "optional",
      mavenScopes: component.scopes,
      sourceModules: component.modules,
      purl,
      sha256: fileSha256(jar),
      license
    };
  }).sort((a, b) => a.group.localeCompare(b.group) || a.name.localeCompare(b.name) || a.version.localeCompare(b.version));
}

export function buildFrontendRecords(productionInventory, fullInventory) {
  return buildFrontendComponents(productionInventory, fullInventory).map(component => {
    const purl = purlForNpm(component.name, component.version);
    return {
      ecosystem: "npm",
      group: component.name.startsWith("@") ? component.name.split("/")[0] : null,
      name: component.name,
      version: component.version,
      type: "library",
      scope: component.scope === "runtime" ? "required" : "optional",
      inventoryScope: component.scope,
      purl,
      sha256: null,
      license: frontendLicense(component),
      author: component.author,
      homepage: component.homepage,
      description: component.description
    };
  });
}

function cdxComponent(record) {
  const component = {
    type: record.type === "pom" ? "library" : "library",
    "bom-ref": record.purl,
    group: record.group ?? undefined,
    name: record.name,
    version: record.version,
    scope: record.scope,
    licenses: cdxLicense(record.license),
    properties: properties({
      "l3:ecosystem": record.ecosystem,
      "l3:mavenScopes": record.mavenScopes?.join(","),
      "l3:sourceModules": record.sourceModules?.join(","),
      "l3:inventoryScope": record.inventoryScope,
      "l3:declaredLicense": record.license.declared?.map(item => typeof item === "string" ? item : item.name).filter(Boolean).join(" AND "),
      "l3:licenseNotice": record.license.notice
    })
  };
  if (record.sha256) component.hashes = [{ alg: "SHA-256", content: record.sha256 }];
  const externalReferences = [];
  if (record.homepage) externalReferences.push({ type: "website", url: record.homepage });
  if (externalReferences.length > 0) component.externalReferences = externalReferences;
  if (record.author) component.author = record.author;
  if (record.description) component.description = record.description;
  return component;
}

function deterministicSerial(parts) {
  const hash = sha256(parts.join("\n"));
  const hex = hash.slice(0, 32);
  return `urn:uuid:${hex.slice(0, 8)}-${hex.slice(8, 12)}-5${hex.slice(13, 16)}-a${hex.slice(17, 20)}-${hex.slice(20, 32)}`;
}

export function buildCycloneDX({ name, version, records, inputFiles }) {
  const serial = deterministicSerial(records.map(record => `${record.purl}|${record.license.expression}|${record.sha256 ?? ""}`));
  return {
    $schema: "http://cyclonedx.org/schema/bom-1.5.schema.json",
    bomFormat: "CycloneDX",
    specVersion: "1.5",
    serialNumber: serial,
    version: 1,
    metadata: {
      component: {
        type: "application",
        "bom-ref": `${name}@${version}`,
        name,
        version
      },
      properties: properties({
        "l3:inputSha256": inputFiles.map(file => `${file.label}=${file.sha256}`).join(";")
      })
    },
    components: records.map(cdxComponent)
  };
}

function csvCell(value) {
  const text = Array.isArray(value) ? value.join(";") : String(value ?? "");
  return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
}

export function toCsv(records) {
  const header = [
    "ecosystem", "group", "name", "version", "scope", "maven_scopes",
    "inventory_scope", "license", "license_review", "sha256", "purl", "source_modules"
  ];
  const lines = [header.join(",")];
  for (const record of records) {
    lines.push([
      record.ecosystem,
      record.group,
      record.name,
      record.version,
      record.scope,
      record.mavenScopes,
      record.inventoryScope,
      record.license.expression,
      record.license.review ? "yes" : "no",
      record.sha256,
      record.purl,
      record.sourceModules
    ].map(csvCell).join(","));
  }
  return `${lines.join("\n")}\n`;
}

export function licenseSummary(records) {
  const counts = new Map();
  const review = [];
  for (const record of records) {
    counts.set(record.license.expression, (counts.get(record.license.expression) ?? 0) + 1);
    if (record.license.review) {
      review.push({
        ecosystem: record.ecosystem,
        name: record.name,
        version: record.version,
        declared: record.license.declared ?? null
      });
    }
  }
  return {
    total: records.length,
    licenses: Object.fromEntries([...counts.entries()].sort((a, b) => a[0].localeCompare(b[0]))),
    review: review.sort((a, b) => `${a.ecosystem}:${a.name}`.localeCompare(`${b.ecosystem}:${b.name}`))
  };
}

function writeOutputs(outputDir, prefix, name, version, records, inputFiles) {
  mkdirSync(outputDir, { recursive: true });
  const cdx = buildCycloneDX({ name, version, records, inputFiles });
  writeFileSync(join(outputDir, `${prefix}-sbom.cdx.json`), `${JSON.stringify(cdx, null, 2)}\n`);
  writeFileSync(join(outputDir, `${prefix}-sbom.csv`), toCsv(records));
  return cdx;
}

function compareOutputs(outputDir, prefix, name, version, records, inputFiles) {
  const cdx = `${JSON.stringify(buildCycloneDX({ name, version, records, inputFiles }), null, 2)}\n`;
  const csv = toCsv(records);
  const expected = [
    [join(outputDir, `${prefix}-sbom.cdx.json`), cdx],
    [join(outputDir, `${prefix}-sbom.csv`), csv]
  ];
  return expected.filter(([file, content]) => !existsSync(file) || readFileSync(file, "utf8") !== content);
}

function parseArgs(argv) {
  const options = {
    backendTree: join(ROOT, "sbom", "backend-dependency-tree.txt"),
    frontendProduction: join(ROOT, "sbom", "frontend-licenses.json"),
    frontendAll: join(ROOT, "sbom", "frontend-all-licenses.json"),
    frontendRoot: resolve(ROOT, "..", "l3-web"),
    mavenRepo: process.env.MAVEN_REPO_LOCAL ?? join(homedir(), ".m2", "repository"),
    outputDir: join(ROOT, "sbom"),
    write: false
  };
  for (let index = 0; index < argv.length; index += 1) {
    const flag = argv[index];
    if (flag === "--write") options.write = true;
    else if (flag === "--backend-tree") options.backendTree = resolve(argv[++index]);
    else if (flag === "--frontend-prod") options.frontendProduction = resolve(argv[++index]);
    else if (flag === "--frontend-all") options.frontendAll = resolve(argv[++index]);
    else if (flag === "--frontend-root") options.frontendRoot = resolve(argv[++index]);
    else if (flag === "--maven-repo") options.mavenRepo = resolve(argv[++index]);
    else if (flag === "--output-dir") options.outputDir = resolve(argv[++index]);
    else throw new Error(`未知参数：${flag}`);
  }
  return options;
}

function main() {
  const options = parseArgs(process.argv.slice(2));
  for (const file of [options.backendTree, options.frontendProduction, options.frontendAll]) {
    if (!existsSync(file)) throw new Error(`找不到 SBOM 输入：${file}`);
  }
  const backendTree = readFileSync(options.backendTree, "utf8");
  const frontendProduction = JSON.parse(readFileSync(options.frontendProduction, "utf8"));
  const frontendAll = JSON.parse(readFileSync(options.frontendAll, "utf8"));
  const backendRecords = buildBackendRecords(backendTree, options.mavenRepo);
  const frontendRecords = buildFrontendRecords(frontendProduction, frontendAll);
  const backendInputs = [
    { label: "backend-dependency-tree.txt", sha256: inputFingerprint(backendTree) }
  ];
  const lockfile = join(options.frontendRoot, "pnpm-lock.yaml");
  const frontendInputs = [
    { label: "pnpm-lock.yaml", sha256: fileSha256(lockfile) ?? "MISSING" }
  ];

  const outputs = [
    ["backend", "l3water", BACKEND_VERSION, backendRecords, backendInputs],
    ["frontend", "l3-web", FRONTEND_VERSION, frontendRecords, frontendInputs]
  ];
  const mismatches = [];
  for (const [prefix, name, version, records, inputs] of outputs) {
    if (options.write) {
      writeOutputs(options.outputDir, prefix, name, version, records, inputs);
      console.log(`[SBOM] 已生成 ${prefix}：${records.length} 个组件`);
    } else {
      mismatches.push(...compareOutputs(options.outputDir, prefix, name, version, records, inputs));
    }
  }
  const summary = {
    schemaVersion: 1,
    backend: licenseSummary(backendRecords),
    frontend: licenseSummary(frontendRecords)
  };
  const summaryPath = join(options.outputDir, "sbom-summary.json");
  if (options.write) {
    writeFileSync(summaryPath, `${JSON.stringify(summary, null, 2)}\n`);
    console.log(`[SBOM] 已生成 ${summaryPath}`);
  } else if (!existsSync(summaryPath) || readFileSync(summaryPath, "utf8") !== `${JSON.stringify(summary, null, 2)}\n`) {
    mismatches.push(summaryPath);
  }

  if (!options.write) {
    if (mismatches.length > 0) {
      console.error(`[SBOM] 清单与当前依赖不一致：${mismatches.length} 个文件`);
      for (const file of mismatches) console.error(`  ${file}`);
      process.exitCode = 1;
      return;
    }
    console.log(`[SBOM] 清单与当前依赖一致：backend=${backendRecords.length}，frontend=${frontendRecords.length}`);
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    main();
  } catch (error) {
    console.error(`[SBOM] ${error.stack}`);
    process.exitCode = 1;
  }
}
