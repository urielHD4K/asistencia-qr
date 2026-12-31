// Capturas y comprobación de desbordamiento horizontal con la API simulada (page.route).
// Requiere el dev server con VITE_API_URL=http://api.test y Playwright (no es dependencia del proyecto):
//   npm i --no-save playwright qrcode && npx playwright install chromium
//   $env:VITE_API_URL='http://api.test'; npm run dev      (otra terminal)
//   node scripts/capture-screenshots.mjs
import { mkdirSync } from 'node:fs';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright';
import QRCode from 'qrcode';

const BASE = process.env.BASE_URL ?? 'http://localhost:5173';
const API = 'http://api.test';
const OUT = resolve(dirname(fileURLToPath(import.meta.url)), '../../docs/images');
mkdirSync(OUT, { recursive: true });

// --- Datos simulados -------------------------------------------------------------------------
const now = Date.now();
const iso = (ms) => new Date(ms).toISOString();
const groups = [
  { id: 'g1', name: 'Programación Web', subject: 'Desarrollo de aplicaciones', period: '2026-1', createdAt: iso(now), attendancePercentage: 80.6 },
  { id: 'g2', name: 'Bases de Datos Avanzadas para Ingeniería de Software', subject: 'Bases de datos', period: '2026-1', createdAt: iso(now), attendancePercentage: 68.4 },
  { id: 'g3', name: 'Redes', subject: 'Redes de computadoras', period: '2026-1', createdAt: iso(now), attendancePercentage: null },
];
const students = [
  ['A001', 'Ana López Hernández', 'ana.lopez@universidad.example.edu.mx'],
  ['B002', 'Beto Ramírez', 'beto@example.com'],
  ['C003', 'Carla Fernanda Domínguez-Villanueva', 'carla.dominguez.villanueva@estudiantes.example.edu.mx'],
  ['D004', 'Diego Martínez', 'diego@example.com'],
  ['E005', 'Elena Torres', 'elena@example.com'],
  ['F006', 'Fernando Ruiz', 'fer@example.com'],
].map(([matricula, name, email]) => ({ matricula, name, email, enrolledAt: iso(now) }));
// [presente, retardo, ausente, justificado] por alumno, suman 12 sesiones cerradas.
// Porcentaje = (presente + retardo + justificado) / sesiones, como define la API.
const counts = [[9, 1, 1, 1], [5, 1, 5, 1], [8, 1, 2, 1], [10, 1, 1, 0], [7, 1, 3, 1], [9, 0, 2, 1]];
const pct = ([p, l, , j]) => Math.round(((p + l + j) / 12) * 1000) / 10;
const dashboard = {
  groupPercentage: Math.round((counts.reduce((s, c) => s + pct(c), 0) / counts.length) * 10) / 10,
  closedSessions: 12,
  students: students.map((s, i) => ({
    matricula: s.matricula,
    name: s.name,
    present: counts[i][0],
    late: counts[i][1],
    absent: counts[i][2],
    excused: counts[i][3],
    sessions: 12,
    percentage: pct(counts[i]),
  })),
};
const sessions = {
  items: [
    { id: 's1', startedAt: iso(now - 690000), endsAt: iso(now + 3.5 * 60000), durationMinutes: 15, lateThresholdMinutes: 3, status: 'OPEN', closedAt: null, blockedAttempts: 2 },
    { id: 's2', startedAt: iso(now - 86400000), endsAt: iso(now - 86400000 + 300000), durationMinutes: 5, lateThresholdMinutes: 3, status: 'CLOSED', closedAt: iso(now - 86000000), blockedAttempts: 0 },
  ],
  nextCursor: null,
};
const attendance = {
  sessionStatus: 'CLOSED',
  entries: students.slice(0, 4).map((s, i) => ({
    matricula: s.matricula,
    name: s.name,
    status: ['PRESENTE', 'RETARDO', 'AUSENTE', 'JUSTIFICADO'][i],
    recordedAt: i < 2 ? iso(now - 86000000) : null,
    manual: i === 3,
  })),
};
const QR_URL = 'https://djfle57ngcj9f.cloudfront.net/r?t=eyJ2IjoxLCJzaWQiOiIwMUpIOUEwQjFDMkQzRTRGNUc2SDdKOEs5TSIsImV4cCI6MTc2NzIyNTYwMH0.c2lnbmF0dXJhLWRlLWVqZW1wbG8';
const qrPng = await QRCode.toBuffer(QR_URL, { type: 'png', width: 360, margin: 2, errorCorrectionLevel: 'M' });
const qr = {
  token: 'eyJ2IjoxLCJzaWQiOiIwMUpIOUEwQjFDMkQzRTRGNUc2SDdKOEs5TSIsImV4cCI6MTc2NzIyNTYwMH0.c2lnbmF0dXJhLWRlLWVqZW1wbG8',
  url: QR_URL,
  pngBase64: qrPng.toString('base64'),
  expiresAt: iso(now + 30000),
  sessionEndsAt: iso(now + 3.5 * 60000),
  attendeeCount: 18,
  blockedAttempts: 2,
};

const cors = {
  'access-control-allow-origin': '*',
  'access-control-allow-headers': '*',
  'access-control-allow-methods': 'GET,POST,PUT,DELETE,OPTIONS',
};
async function mockApi(page) {
  await page.route(`${API}/**`, async (route) => {
    const req = route.request();
    if (req.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: cors });
    const url = new URL(req.url());
    const p = url.pathname.replace(/^\/api\/v1/, '');
    const json = (body, status = 200) =>
      route.fulfill({ status, headers: { ...cors, 'content-type': 'application/json' }, body: JSON.stringify(body) });
    if (p === '/public/sessions') return json({ groupName: 'Programación Web', endsAt: iso(Date.now() + 3.5 * 60000) });
    if (p === '/public/attendance')
      return json({ studentName: 'Ana López Hernández', matricula: 'A001', status: 'PRESENTE', recordedAt: iso(Date.now()) });
    if (p === '/groups') return json(groups);
    if (/^\/groups\/[^/]+$/.test(p)) return json(groups[0]);
    if (p.endsWith('/students')) return json(students);
    if (p.endsWith('/dashboard')) return json(dashboard);
    if (p.endsWith('/qr')) return json({ ...qr, expiresAt: iso(Date.now() + 30000), sessionEndsAt: iso(Date.now() + 3.5 * 60000) });
    if (/\/sessions$/.test(p)) return json(sessions);
    if (/^\/groups\/[^/]+\/sessions\/[^/]+\/attendance$/.test(p)) return json(attendance);
    return json({ message: 'no mock' }, 404);
  });
}

// --- Escenas ---------------------------------------------------------------------------------
const scenes = [
  { name: 'login', path: '/login', auth: false },
  { name: 'groups', path: '/groups', auth: true },
  { name: 'group-detail', path: '/groups/g1', auth: true, full: true, expand: true },
  { name: 'live', path: '/groups/g1/live/s1', auth: true },
  { name: 'dashboard', path: '/groups/g1/dashboard', auth: true, full: true },
  { name: 'register', path: '/r?t=tok1', auth: false },
  { name: 'register-done', path: '/r?t=tok1', auth: false, submit: true },
  { name: 'privacy', path: '/privacidad', auth: false, full: true },
];
const viewports = [
  { tag: 'mobile', width: 360, height: 800, mobile: true },
  { tag: 'desktop', width: 1280, height: 800, mobile: false },
];

const browser = await chromium.launch();
const results = [];
process.on('exit', () => console.log('fin'));
for (const vp of viewports) {
  for (const scheme of ['light', 'dark']) {
    const ctx = await browser.newContext({
      viewport: { width: vp.width, height: vp.height },
      deviceScaleFactor: vp.mobile ? 2 : 1,
      isMobile: vp.mobile,
      hasTouch: vp.mobile,
      colorScheme: scheme,
    });
    for (const sc of scenes) {
      if (scheme === 'dark' && !['groups', 'live', 'register-done'].includes(sc.name)) continue;
      const page = await ctx.newPage();
      await mockApi(page);
      if (sc.auth) await page.addInitScript(() => localStorage.setItem('aqr.debugUser', 'profe'));
      await page.goto(BASE + sc.path, { waitUntil: 'load' });
      await page.waitForTimeout(1500);
      if (sc.submit) {
        await page.getByLabel('Matrícula').fill('a001');
        await page.getByRole('button', { name: 'Registrar asistencia' }).click();
        await page.getByText('¡Asistencia registrada!').waitFor();
      }
      if (sc.expand) {
        await page.getByRole('button', { name: 'Ver asistencia' }).first().click();
        await page.getByRole('table', { name: 'Asistencia de la sesión' }).waitFor();
      }
      await page.waitForTimeout(400);
      const overflow = await page.evaluate(() => {
        const w = window.innerWidth;
        const bad = [];
        for (const el of document.querySelectorAll('body *')) {
          const r = el.getBoundingClientRect();
          if (r.width > 0 && (r.right > w + 1 || r.left < -1)) {
            let clipped = false;
            for (let a = el.parentElement; a && a !== document.body; a = a.parentElement) {
              const ox = getComputedStyle(a).overflowX;
              if (ox !== 'visible') {
                clipped = true;
                break;
              }
            }
            if (!clipped) bad.push(`${el.tagName.toLowerCase()}.${String(el.className).split(' ')[0]} right=${Math.round(r.right)}`);
          }
        }
        return {
          scrollWidth: document.documentElement.scrollWidth,
          innerWidth: w,
          ok: document.documentElement.scrollWidth <= w,
          bad: bad.slice(0, 5),
        };
      });
      const audit = await page.evaluate(() => {
        const out = [];
        const vis = (el) => {
          const r = el.getBoundingClientRect();
          const s = getComputedStyle(el);
          return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none';
        };
        for (const el of document.querySelectorAll('button, a[href], input:not([type=radio]):not([type=file]), select')) {
          if (!vis(el)) continue;
          const r = el.getBoundingClientRect();
          const inText = el.tagName === 'A' && el.closest('p, li, span') && !el.closest('nav, header');
          const label = (el.getAttribute('aria-label') || el.textContent || el.id || '').trim().slice(0, 30);
          if (!inText && Math.min(r.height, 9999) < 47.5 && !el.closest('[class*=skip]')) out.push('touch ' + el.tagName.toLowerCase() + ' "' + label + '" h=' + Math.round(r.height));
          if ((el.tagName === 'INPUT' || el.tagName === 'SELECT') && parseFloat(getComputedStyle(el).fontSize) < 16) out.push('font<16 ' + el.tagName + ' ' + label);
        }
        return out;
      });      const file = `${sc.name}-${vp.tag}${scheme === 'dark' ? '-dark' : ''}.png`;
      console.log('shot', sc.name, vp.tag, scheme);
      await page.screenshot({ path: resolve(OUT, file), fullPage: !!sc.full });
      results.push({ file, ...overflow, audit: vp.mobile ? audit : [] });
      await page.close();
    }
    await ctx.close();
  }
}
await browser.close();
for (const r of results) {
  console.log(`${r.ok ? 'OK  ' : 'FAIL'} ${r.file}  scrollWidth=${r.scrollWidth} innerWidth=${r.innerWidth} ${r.bad.length ? JSON.stringify(r.bad) : ''}`);
}
for (const r of results) for (const a of r.audit) console.log('AUDIT ' + r.file + ': ' + a);
if (results.some((r) => !r.ok)) process.exitCode = 1;
