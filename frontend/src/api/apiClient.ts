import { config as defaultConfig, type AuthMode } from '../config';
import type { ErrorCode, FieldError } from './types';

const API_PREFIX = '/api/v1';

const DEFAULT_MESSAGES: Record<ErrorCode, string> = {
  VALIDATION_ERROR: 'La petición contiene campos inválidos.',
  UNAUTHORIZED: 'Tu sesión expiró. Inicia sesión de nuevo.',
  NOT_FOUND: 'No se encontró el recurso solicitado.',
  CONFLICT: 'El recurso ya existe o está en conflicto.',
  DEVICE_ALREADY_USED: 'Este dispositivo ya registró asistencia de otra matrícula en esta sesión.',
  QR_EXPIRED: 'El código QR expiró. Escanea el código actual.',
  INVALID_CSV: 'El archivo CSV no es válido.',
  RATE_LIMITED: 'Demasiados intentos. Espera un minuto.',
  INTERNAL_ERROR: 'Ocurrió un error inesperado. Intenta más tarde.',
  NETWORK_ERROR: 'No se pudo conectar con el servidor. Revisa tu conexión.',
};

const KNOWN_CODES = new Set<string>(Object.keys(DEFAULT_MESSAGES));

export class ApiError extends Error {
  readonly status: number;
  readonly code: ErrorCode;
  readonly fieldErrors: FieldError[];
  readonly path?: string;

  constructor(opts: {
    status: number;
    code: ErrorCode;
    message?: string;
    fieldErrors?: FieldError[];
    path?: string;
  }) {
    super(opts.message || DEFAULT_MESSAGES[opts.code]);
    this.name = 'ApiError';
    this.status = opts.status;
    this.code = opts.code;
    this.fieldErrors = opts.fieldErrors ?? [];
    this.path = opts.path;
  }

  /** Message for a given field, if the backend reported one. */
  fieldMessage(field: string): string | undefined {
    return this.fieldErrors.find((f) => f.field === field)?.message;
  }
}

function codeFromStatus(status: number): ErrorCode {
  switch (status) {
    case 400:
      return 'VALIDATION_ERROR';
    case 401:
      return 'UNAUTHORIZED';
    case 404:
      return 'NOT_FOUND';
    case 409:
      return 'CONFLICT';
    case 410:
      return 'QR_EXPIRED';
    case 429:
      return 'RATE_LIMITED';
    default:
      return 'INTERNAL_ERROR';
  }
}

function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null;
}

/** Translates a non-2xx response body (standard error or anything else) into an ApiError. */
export function toApiError(status: number, body: unknown): ApiError {
  if (isRecord(body) && typeof body.code === 'string' && KNOWN_CODES.has(body.code)) {
    const fieldErrors = Array.isArray(body.fieldErrors)
      ? body.fieldErrors.filter(
          (f): f is FieldError =>
            isRecord(f) && typeof f.field === 'string' && typeof f.message === 'string',
        )
      : [];
    return new ApiError({
      status: typeof body.status === 'number' ? body.status : status,
      code: body.code as ErrorCode,
      message: typeof body.message === 'string' ? body.message : undefined,
      fieldErrors,
      path: typeof body.path === 'string' ? body.path : undefined,
    });
  }
  return new ApiError({ status, code: codeFromStatus(status) });
}

export interface ApiClientOptions {
  baseUrl: string;
  authMode: AuthMode;
  /** Returns the Cognito JWT (cognito mode) or the debug user id (local mode). */
  getCredential: () => Promise<string | null> | string | null;
  onUnauthorized?: () => void;
  fetchImpl?: typeof fetch;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  body?: unknown;
  query?: Record<string, string | number | undefined | null>;
  /** Skip auth headers (public endpoints). */
  anonymous?: boolean;
  signal?: AbortSignal;
}

export type ApiClient = <T>(path: string, options?: RequestOptions) => Promise<T>;

export const UNAUTHORIZED_EVENT = 'aqr:unauthorized';

export function createApiClient(opts: ApiClientOptions): ApiClient {
  const base = opts.baseUrl.replace(/\/+$/, '') + API_PREFIX;

  return async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
    const fetchFn = opts.fetchImpl ?? fetch;
    const url = new URL(base + path, window.location.origin);
    for (const [k, v] of Object.entries(options.query ?? {})) {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, String(v));
    }

    const headers: Record<string, string> = { Accept: 'application/json' };
    if (options.body !== undefined) headers['Content-Type'] = 'application/json';
    if (!options.anonymous) {
      const credential = await opts.getCredential();
      if (credential) {
        if (opts.authMode === 'cognito') headers.Authorization = `Bearer ${credential}`;
        else headers['X-Debug-User'] = credential;
      }
    }

    let response: Response;
    try {
      response = await fetchFn(url.toString(), {
        method: options.method ?? 'GET',
        headers,
        body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
        signal: options.signal,
      });
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') throw err;
      throw new ApiError({ status: 0, code: 'NETWORK_ERROR' });
    }

    if (response.status === 204) return undefined as T;

    const text = await response.text();
    let data: unknown = undefined;
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        data = undefined;
      }
    }

    if (!response.ok) {
      const error = toApiError(response.status, data);
      if (response.status === 401 && !options.anonymous) {
        opts.onUnauthorized?.();
        window.dispatchEvent(new CustomEvent(UNAUTHORIZED_EVENT));
      }
      throw error;
    }
    return data as T;
  };
}

export const LOCAL_USER_KEY = 'aqr.debugUser';

type CredentialProvider = () => Promise<string | null>;
let credentialProvider: CredentialProvider | null = null;

/** Called by AuthProvider so the default client reads the token from the auth context. */
export function setCredentialProvider(provider: CredentialProvider | null): void {
  credentialProvider = provider;
}

/** Default client wired to the environment configuration. */
export const apiClient: ApiClient = createApiClient({
  baseUrl: defaultConfig.apiUrl,
  authMode: defaultConfig.authMode,
  getCredential: () => (credentialProvider ? credentialProvider() : null),
});
