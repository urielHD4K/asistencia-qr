#!/usr/bin/env node
// Fails when a tracked text file contains typical mojibake (UTF-8 text read as
// Windows-1252) or a UTF-8 BOM (allowed only in .ps1, needed by PowerShell 5.1).
// Patterns are written as escapes so this file does not match itself.
import { execSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const PATTERNS = [
  [/[\u00C2\u00C3][\u0080-\u00BF\u0152\u0153\u0160\u0161\u0178\u017D\u017E\u0192\u02C6\u02DC\u2013-\u203A\u20AC\u2122]/, 'UTF-8 mal decodificado (Ã/Â + byte)'],
  [/\u00C3$/m, 'Ã al final de línea'],
  [/\u00E2(?:\u20AC|\u2013|\u2020|\u201D|\u0153)/, 'mojibake de símbolos (â€, â–, …)'],
  [/\u00F0\u0178/, 'mojibake de emoji (ðŸ)'],
  [/\uFFFD/, 'carácter de reemplazo U+FFFD'],
];
const files = execSync('git ls-files -z', { cwd: root, encoding: 'utf8' }).split('\0').filter(Boolean);
let bad = 0;
for (const f of files) {
  let buf;
  try {
    buf = readFileSync(resolve(root, f));
  } catch {
    continue; // deleted in working tree
  }
  if (buf.includes(0)) continue; // binary
  if (buf[0] === 0xef && buf[1] === 0xbb && buf[2] === 0xbf && !f.endsWith('.ps1')) {
    console.error(`${f}:1: BOM UTF-8 no permitido`);
    bad++;
  }
  buf.toString('utf8').split('\n').forEach((line, i) => {
    for (const [re, why] of PATTERNS) {
      if (re.test(line)) {
        console.error(`${f}:${i + 1}: ${why}: ${line.trim().slice(0, 100)}`);
        bad++;
        break;
      }
    }
  });
}
if (bad) {
  console.error(`\ncheck-encoding: ${bad} problema(s).`);
  process.exit(1);
}
console.log(`check-encoding: ${files.length} archivos rastreados, sin problemas.`);