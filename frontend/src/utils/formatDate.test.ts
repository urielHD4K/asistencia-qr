import { describe, expect, it } from 'vitest';
import { formatDateTime, formatTime, parseInstant } from './formatDate';

describe('formatDate', () => {
  it('parses instants with nanosecond fractions by trimming to milliseconds', () => {
    const d = parseInstant('2026-12-30T21:25:03.123456789Z');
    expect(d?.toISOString()).toBe('2026-12-30T21:25:03.123Z');
  });

  it('parses instants without fraction and with microseconds', () => {
    expect(parseInstant('2026-12-30T21:25:03Z')?.toISOString()).toBe('2026-12-30T21:25:03.000Z');
    expect(parseInstant('2026-12-30T21:25:03.5Z')?.getUTCMilliseconds()).toBe(500);
    expect(parseInstant('2026-12-30T21:25:03.123456Z')?.getUTCMilliseconds()).toBe(123);
  });

  it('formats a nanosecond value without "Invalid Date"', () => {
    expect(formatTime('2026-12-30T21:25:03.123456789Z')).toMatch(/\d{1,2}:\d{2}/);
    expect(formatDateTime('2026-12-30T21:25:03.123456789Z')).toMatch(/2026/);
  });

  it('returns a dash for missing or invalid values', () => {
    for (const v of [undefined, null, '', 'no-es-fecha']) {
      expect(formatTime(v)).toBe('—');
      expect(formatDateTime(v)).toBe('—');
    }
  });
});
