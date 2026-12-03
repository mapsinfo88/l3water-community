import assert from "node:assert/strict";
import test from "node:test";

import {
  buildCycloneDX,
  buildFrontendRecords,
  inputFingerprint,
  parseBackendTree,
  toCsv
} from "./generate-sbom.mjs";

test("input fingerprint ignores platform line endings", () => {
  const lf = "com.l3water:l3water:pom:0.1.0-m0\n\\- org.example:lib:jar:1.0.0:compile\n";
  assert.equal(inputFingerprint(lf.replaceAll("\n", "\r\n")), inputFingerprint(lf));
  assert.match(inputFingerprint(lf), /^[0-9a-f]{64}$/);
});

test("backend tree parser handles classifiers, scopes, and internal modules", () => {
  const tree = [
    "com.l3water:l3water:pom:0.1.0-m0",
    "com.l3water:l3-core:jar:0.1.0-m0",
    "+- org.example:plain:jar:1.2.3:compile",
    "|  \\- org.example:plain:jar:1.2.3:runtime",
    "\\- io.netty:netty-native:jar:linux-x86_64:4.1.115.Final:compile"
  ].join("\n");

  assert.deepEqual(parseBackendTree(tree), [
    {
      ecosystem: "maven",
      groupId: "org.example",
      name: "plain",
      type: "jar",
      classifier: null,
      version: "1.2.3",
      scopes: ["compile", "runtime"],
      modules: ["com.l3water:l3-core"]
    },
    {
      ecosystem: "maven",
      groupId: "io.netty",
      name: "netty-native",
      type: "jar",
      classifier: "linux-x86_64",
      version: "4.1.115.Final",
      scopes: ["compile"],
      modules: ["com.l3water:l3-core"]
    }
  ]);
});

test("frontend inventory separates runtime from development versions", () => {
  const production = {
    MIT: [{ name: "runtime-lib", versions: ["1.0.0"] }]
  };
  const full = {
    MIT: [
      { name: "runtime-lib", versions: ["1.0.0", "2.0.0"] },
      { name: "build-lib", versions: ["3.0.0"] }
    ]
  };
  const records = buildFrontendRecords(production, full);
  assert.deepEqual(records.map(record => [record.name, record.version, record.scope]), [
    ["build-lib", "3.0.0", "optional"],
    ["runtime-lib", "1.0.0", "required"],
    ["runtime-lib", "2.0.0", "optional"]
  ]);
});

test("frontend license overrides preserve special notice terms", () => {
  const records = buildFrontendRecords(
    { Unknown: [{ name: "bpmn-js", versions: ["18.31.1"] }] },
    {
      Unknown: [{ name: "bpmn-js", versions: ["18.31.1"] }],
      BSD: [{ name: "speakingurl", versions: ["14.0.1"] }]
    }
  );
  const bpmn = records.find(record => record.name === "bpmn-js");
  const speakingurl = records.find(record => record.name === "speakingurl");
  assert.equal(bpmn.license.expression, "MIT AND LicenseRef-bpmn-io-watermark-preservation");
  assert.equal(bpmn.license.notice, "licenses/bpmn-js-18.31.1-LICENSE.txt");
  assert.equal(speakingurl.license.expression, "BSD-3-Clause");
  assert.equal(speakingurl.license.notice, "licenses/speakingurl-14.0.1-LICENSE.txt");
});

test("CycloneDX output is deterministic and excludes local paths", () => {
  const records = buildFrontendRecords(
    { MIT: [{ name: "runtime-lib", versions: ["1.0.0"] }] },
    {
      MIT: [{
        name: "runtime-lib",
        versions: ["1.0.0"],
        paths: ["C:\\private\\node_modules\\runtime-lib"]
      }]
    }
  );
  const input = [{ label: "lockfile", sha256: "a".repeat(64) }];
  const first = buildCycloneDX({ name: "l3-web", version: "0.1.0-m0", records, inputFiles: input });
  const second = buildCycloneDX({ name: "l3-web", version: "0.1.0-m0", records, inputFiles: input });
  assert.deepEqual(first, second);
  assert.doesNotMatch(JSON.stringify(first), /C:\\|G:\\|\/Users\//);
});

test("CSV escapes commas, quotes, and newlines", () => {
  const csv = toCsv([{
    ecosystem: "npm",
    group: null,
    name: "example,\"quoted\"\nline",
    version: "1.0.0",
    scope: "required",
    mavenScopes: null,
    inventoryScope: "runtime",
    license: { expression: "MIT", review: false },
    sha256: null,
    purl: "pkg:npm/example@1.0.0",
    sourceModules: null
  }]);
  assert.match(csv, /^ecosystem,group,name,version,scope,maven_scopes,inventory_scope,license,license_review,sha256,purl,source_modules\n/);
  assert.ok(csv.includes('"example,""quoted""\nline"'));
  assert.ok(csv.includes('npm,,"example,""quoted""\nline",1.0.0,required,,runtime,MIT,no,,pkg:npm/example@1.0.0,\n'));
});
