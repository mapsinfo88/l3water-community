 
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";

export const DEFAULT_SKIP_DIRS = new Set([
  "node_modules",
  "target",
  "build",
  "dist",
  ".git",
  ".gradle",
  ".idea"
]);

 export function walk(dir, exts, out = [], skipDirs = DEFAULT_SKIP_DIRS) {
  let entries;
  try {
    entries = readdirSync(dir, { withFileTypes: true });
  } catch {
    return out;
  }
  for (const e of entries) {
    if (e.isDirectory()) {
      if (skipDirs.has(e.name)) continue;
      walk(join(dir, e.name), exts, out, skipDirs);
    } else if (e.isFile()) {
      for (const ext of exts) {
        if (e.name.endsWith(ext)) {
          out.push(join(dir, e.name));
          break;
        }
      }
    }
  }
  return out;
}

 export function stripComments(src) {
  let out = "";
  let i = 0;
  const n = src.length;
  let mode = "code";

  while (i < n) {
    const c = src[i];
    const c2 = src[i + 1];

    if (mode === "code") {
      if (c === "/" && c2 === "/") {
        mode = "line";
        i += 2;
        continue;
      }
      if (c === "/" && c2 === "*") {
        mode = "block";
        i += 2;
        continue;
      }
      if (c === '"' && c2 === '"' && src[i + 2] === '"') {
        mode = "textblock";
        out += '"""';
        i += 3;
        continue;
      }
      if (c === '"') {
        mode = "str";
        out += c;
        i++;
        continue;
      }
      if (c === "'") {
        mode = "char";
        out += c;
        i++;
        continue;
      }
      if (c === "`") {
        mode = "tmpl";
        out += c;
        i++;
        continue;
      }
      out += c;
      i++;
      continue;
    }

    if (mode === "line") {
      if (c === "\n") {
        mode = "code";
        out += c;
      }
      i++;
      continue;
    }

    if (mode === "block") {
      if (c === "*" && c2 === "/") {
        mode = "code";
        i += 2;
        continue;
      }
      if (c === "\n") out += c;
      i++;
      continue;
    }

    if (mode === "textblock") {
      if (c === '"' && c2 === '"' && src[i + 2] === '"') {
        mode = "code";
        out += '"""';
        i += 3;
        continue;
      }
      out += c;
      i++;
      continue;
    }

     if (c === "\\") {
      out += c + (c2 === undefined ? "" : c2);
      i += 2;
      continue;
    }
    if (
      (mode === "str" && c === '"') ||
      (mode === "char" && c === "'") ||
      (mode === "tmpl" && c === "`")
    ) {
      out += c;
      mode = "code";
      i++;
      continue;
    }
    out += c;
    i++;
  }
  return out;
}

 export function countMatches(files, regex) {
  let n = 0;
  for (const f of files) {
    let text;
    try {
      text = readFileSync(f, "utf8");
    } catch {
      continue;
    }
    const m = stripComments(text).match(regex);
    if (m) n += m.length;
  }
  return n;
}
