const LOCALE = 'es-MX';
const dateTimeFmt = new Intl.DateTimeFormat(LOCALE, { dateStyle: 'medium', timeStyle: 'short' });
const timeFmt = new Intl.DateTimeFormat(LOCALE, { hour: '2-digit', minute: '2-digit' });

/**
 * Parses an ISO-8601 instant. Fractions longer than milliseconds (e.g. `.123456789Z` from the
 * backend) are trimmed because some browsers return Invalid Date for them. Returns null if invalid.
 */
export function parseInstant(value: string | null | undefined): Date | null {
  if (!value) return null;
  const date = new Date(value.replace(/(\.\d{3})\d+/, '$1'));
  return Number.isNaN(date.getTime()) ? null : date;
}

/** "30 dic 2026, 3:25 p.m." or "—" when the value is missing or invalid. */
export function formatDateTime(value: string | null | undefined): string {
  const date = parseInstant(value);
  return date ? dateTimeFmt.format(date) : '—';
}

/** "3:25 p.m." or "—" when the value is missing or invalid. */
export function formatTime(value: string | null | undefined): string {
  const date = parseInstant(value);
  return date ? timeFmt.format(date) : '—';
}
