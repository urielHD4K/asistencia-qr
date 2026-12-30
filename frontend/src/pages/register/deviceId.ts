/** Device identifier for the one-student-per-device rule (ADR 0010). */
export const DEVICE_ID_KEY = 'aqr.deviceId';
export const LAST_MATRICULA_KEY = 'aqr.lastMatricula';

const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

/** UUID v4 built from crypto.getRandomValues, for browsers without randomUUID (non-secure contexts). */
export function uuidV4FromRandomValues(): string {
  const b = crypto.getRandomValues(new Uint8Array(16));
  b[6] = (b[6]! & 0x0f) | 0x40;
  b[8] = (b[8]! & 0x3f) | 0x80;
  const h = Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

export function newUuidV4(): string {
  return typeof crypto.randomUUID === 'function' ? crypto.randomUUID() : uuidV4FromRandomValues();
}

export interface DeviceIdResult {
  deviceId: string;
  /** false when localStorage is unavailable and the id lives only in memory. */
  persisted: boolean;
}

let memoryId: string | null = null;

export function getDeviceId(): DeviceIdResult {
  try {
    const stored = localStorage.getItem(DEVICE_ID_KEY);
    if (stored && UUID_V4.test(stored)) return { deviceId: stored, persisted: true };
    const id = newUuidV4();
    localStorage.setItem(DEVICE_ID_KEY, id);
    return { deviceId: id, persisted: true };
  } catch {
    memoryId ??= newUuidV4();
    return { deviceId: memoryId, persisted: false };
  }
}

export function readLastMatricula(): string {
  try {
    return localStorage.getItem(LAST_MATRICULA_KEY) ?? '';
  } catch {
    return '';
  }
}

export function saveLastMatricula(matricula: string): void {
  try {
    localStorage.setItem(LAST_MATRICULA_KEY, matricula);
  } catch {
    // Storage unavailable: nothing to remember.
  }
}
