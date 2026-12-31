#!/usr/bin/env node
// Fails when a tracked text file contains typical mojibake (UTF-8 text read as
// Windows-1252) or a UTF-8 BOM (allowed only in .ps1, needed by PowerShell 5.1).
// Patterns and labels are ASCII-only escapes so this file never matches itself.
// Works from any working directory: paths are resolved from the repo root.
import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const BINARY = /\.(png|jpe?g|gif|ico|webp|pdf|zip|jar|xlsx?|woff2?|ttf|eot|mp4|webm|gz|class)$/i;
const PATTERNS = [
  [/[\u00C2\u00C3][\u0080-\u00BF\u0152\u0153\u0160\u0161\u0178\u017D\u017E\u0192\u02C6\u02DC\u2013-\u203A\u20AC\u2122]/, 'UTF-8 decoded as Windows-1252 (U+00C2/U+00C3 + byte)'],
  [/\u00C3$/m, 'U+00C3 at end of line'],
  [/\u00E2(?:\u20AC|\u2013|\u2020|\u201D|\u0153)/, 'symbol mojibake (U+00E2 + U+20AC...)'],
  [/\u00F0\u0178/, 'emoji mojibake (U+00F0 U+0178)'],
  [/\uFFFD/, 'replacement character U+FFFD'],
];
const files = execFileSync('git', ['-C', root, 'ls-files', '-z', '--full-name'], { encoding: 'utf8' })
  .split('\0')
  .filter((f) => f && !BINARY.test(f));
let bad = 0;
for (const f of files) {
  let buf;
  try {
    buf = readFileSync(resolve(root, f));
  } catch {
    continue; // deleted in working tree
  }
  if (buf.includes(0)) continue; // binary
  if (buf[0] === 0xef && buf[1] === 0xbb && buf[2] === 0xbf && !/\.ps1$/i.test(f)) {
    console.error(`${f}:1: UTF-8 BOM not allowed`);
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
  console.error(`\ncheck-encoding: ${bad} problem(s).`);
  process.exit(1);
}
console.log(`check-encoding: ${files.length} tracked files, no problems.`);
