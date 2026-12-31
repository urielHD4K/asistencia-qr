// Genera public/og-image.png (1200x627) con texto UTF-8 correcto.
// Uso: npm i --no-save playwright qrcode && npm run og-image
// Los caracteres no ASCII van como escapes \u para no depender de la codificacion del archivo.
import { chromium } from 'playwright';
import QRCode from 'qrcode';
import { mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const OUT = resolve(dirname(fileURLToPath(import.meta.url)), '../public/og-image.png');
const SITE = 'https://djfle57ngcj9f.cloudfront.net';
const qr = await QRCode.toDataURL(SITE, {
  margin: 1,
  width: 300,
  color: { dark: '#1b1b21', light: '#ffffff' },
});
const html = `<!doctype html><html lang="es"><head><meta charset="utf-8"><style>
*{box-sizing:border-box;margin:0}
body{width:1200px;height:627px;font-family:Roboto,"Segoe UI",Arial,sans-serif;background:linear-gradient(135deg,#fbf8ff 0%,#dee0ff 100%);color:#1b1b21;display:flex;align-items:center;padding:0 80px;gap:40px}
.l{flex:1}
.badge{display:inline-block;background:#515b92;color:#fff;border-radius:999px;padding:8px 22px;font-size:24px;font-weight:500;margin-bottom:28px}
h1{font-size:96px;line-height:1.05;color:#394379;font-weight:700;letter-spacing:-2px}
.sub{font-size:32px;margin-top:20px;color:#1b1b21}
.stack{font-size:21px;margin-top:40px;color:#515b92;font-weight:500}
.card{background:#fff;border-radius:32px;padding:22px;box-shadow:0 12px 40px rgba(57,67,121,.28);text-align:center}
.card img{display:block;width:300px;height:300px}
.card p{font-size:22px;margin-top:12px;color:#394379;font-weight:500}
</style></head><body>
<div class="l"><div class="badge">Asistencia en clase</div><h1>AsistenciaQR</h1>
<div class="sub">Control de asistencia con QR rotativo</div>
<div class="stack">Java 21 \u00b7 Spring Boot \u00b7 AWS Lambda \u00b7 DynamoDB \u00b7 React</div></div>
<div class="card"><img src="${qr}" alt="QR"><p>Escan\u00e9alo para entrar</p></div>
</body></html>`;

const b = await chromium.launch();
const p = await b.newPage({ viewport: { width: 1200, height: 627 } });
await p.setContent(html);
await p.waitForTimeout(300);
const text = await p.evaluate(() => document.body.innerText);
if (/[\u00c3\u00c2]|\u00e2\u20ac/.test(text)) throw new Error(`Mojibake: ${text}`);
console.log(text.replace(/\n+/g, ' | '));
mkdirSync(dirname(OUT), { recursive: true });
await p.screenshot({ path: OUT });
await b.close();
