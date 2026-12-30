// Genera src/styles/theme.css (esquema de color Material Design 3) a partir de un color semilla.
// Uso: npm run theme. La librería es solo devDependency; el CSS generado se commitea.
import { writeFileSync, mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  Blend,
  Hct,
  MaterialDynamicColors as M,
  SchemeTonalSpot,
  argbFromHex,
  hexFromArgb,
} from '@material/material-color-utilities';

const SEED = '#3F51B5';

// Roles M3 de la guía "How the system works" (kebab-case => DynamicColor).
const ROLES = {
  primary: M.primary,
  'on-primary': M.onPrimary,
  'primary-container': M.primaryContainer,
  'on-primary-container': M.onPrimaryContainer,
  secondary: M.secondary,
  'on-secondary': M.onSecondary,
  'secondary-container': M.secondaryContainer,
  'on-secondary-container': M.onSecondaryContainer,
  tertiary: M.tertiary,
  'on-tertiary': M.onTertiary,
  'tertiary-container': M.tertiaryContainer,
  'on-tertiary-container': M.onTertiaryContainer,
  error: M.error,
  'on-error': M.onError,
  'error-container': M.errorContainer,
  'on-error-container': M.onErrorContainer,
  background: M.background,
  'on-background': M.onBackground,
  surface: M.surface,
  'on-surface': M.onSurface,
  'surface-variant': M.surfaceVariant,
  'on-surface-variant': M.onSurfaceVariant,
  'surface-dim': M.surfaceDim,
  'surface-bright': M.surfaceBright,
  'surface-container-lowest': M.surfaceContainerLowest,
  'surface-container-low': M.surfaceContainerLow,
  'surface-container': M.surfaceContainer,
  'surface-container-high': M.surfaceContainerHigh,
  'surface-container-highest': M.surfaceContainerHighest,
  outline: M.outline,
  'outline-variant': M.outlineVariant,
  'inverse-surface': M.inverseSurface,
  'inverse-on-surface': M.inverseOnSurface,
  'inverse-primary': M.inversePrimary,
  scrim: M.scrim,
  shadow: M.shadow,
  'surface-tint': M.surfaceTint,
};

// Colores personalizados M3 ("custom colors"): se armonizan con la semilla y se
// expanden a color / on-color / container / on-container con la misma lógica de tonos.
const STATUS_SOURCES = {
  present: '#2E7D32', // verde
  late: '#B26A00', // ámbar
};

const seed = argbFromHex(SEED);

function scheme(isDark, source = seed) {
  return new SchemeTonalSpot(Hct.fromInt(source), isDark, 0);
}

function block(isDark) {
  const s = scheme(isDark);
  const lines = Object.entries(ROLES).map(
    ([name, role]) => `  --md-sys-color-${name}: ${hexFromArgb(role.getArgb(s))};`,
  );
  for (const [name, hex] of Object.entries(STATUS_SOURCES)) {
    const c = scheme(isDark, Blend.harmonize(argbFromHex(hex), seed));
    lines.push(
      `  --md-ext-color-${name}: ${hexFromArgb(M.primary.getArgb(c))};`,
      `  --md-ext-color-on-${name}: ${hexFromArgb(M.onPrimary.getArgb(c))};`,
      `  --md-ext-color-${name}-container: ${hexFromArgb(M.primaryContainer.getArgb(c))};`,
      `  --md-ext-color-on-${name}-container: ${hexFromArgb(M.onPrimaryContainer.getArgb(c))};`,
    );
  }
  lines.push(`  color-scheme: ${isDark ? 'dark' : 'light'};`);
  return lines.join('\n');
}

const css = `/* GENERADO por scripts/generate-theme.mjs (semilla ${SEED}). No editar a mano: npm run theme. */
:root {
${block(false)}
}

@media (prefers-color-scheme: dark) {
  :root {
${block(true)
  .split('\n')
  .map((l) => '  ' + l)
  .join('\n')}
  }
}
`;

const out = resolve(dirname(fileURLToPath(import.meta.url)), '../src/styles/theme.css');
mkdirSync(dirname(out), { recursive: true });
writeFileSync(out, css);
console.log(`theme.css escrito en ${out}`);
