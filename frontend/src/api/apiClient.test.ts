import { ApiError, createApiClient, toApiError, UNAUTHORIZED_EVENT } from './apiClient';

type Call = { url: string; init: RequestInit };

function fakeFetch(status: number, body?: unknown) {
  const calls: Call[] = [];
  const impl = (async (url: string, init: RequestInit) => {
    calls.push({ url, init });
    const text = body === undefined ? '' : typeof body === 'string' ? body : JSON.stringify(body);
    return new Response(status === 204 ? null : text, { status });
  }) as unknown as typeof fetch;
  return { calls, impl };
}

const headersOf = (c: Call) => c.init.headers as Record<string, string>;

describe('apiClient', () => {
  it('prefixes base URL with /api/v1 and sends X-Debug-User in local mode', async () => {
    const { calls, impl } = fakeFetch(200, [{ id: '1' }]);
    const client = createApiClient({
      baseUrl: 'http://localhost:8080/',
      authMode: 'local',
      getCredential: () => 'teacher-1',
      fetchImpl: impl,
    });
    const data = await client<{ id: string }[]>('/groups', {
      query: { cursor: 'x', to: undefined },
    });
    expect(data).toEqual([{ id: '1' }]);
    expect(calls[0]!.url).toBe('http://localhost:8080/api/v1/groups?cursor=x');
    expect(headersOf(calls[0]!)['X-Debug-User']).toBe('teacher-1');
    expect(headersOf(calls[0]!).Authorization).toBeUndefined();
  });

  it('sends Bearer token in cognito mode and JSON body', async () => {
    const { calls, impl } = fakeFetch(201, { id: 'g' });
    const client = createApiClient({
      baseUrl: 'https://api.example.com',
      authMode: 'cognito',
      getCredential: async () => 'jwt.token.sig',
      fetchImpl: impl,
    });
    await client('/groups', { method: 'POST', body: { name: 'A' } });
    const h = headersOf(calls[0]!);
    expect(h.Authorization).toBe('Bearer jwt.token.sig');
    expect(h['X-Debug-User']).toBeUndefined();
    expect(h['Content-Type']).toBe('application/json');
    expect(calls[0]!.init.body).toBe('{"name":"A"}');
  });

  it('omits auth headers for anonymous requests', async () => {
    const { calls, impl } = fakeFetch(200, {});
    const client = createApiClient({
      baseUrl: 'http://x',
      authMode: 'cognito',
      getCredential: () => 'jwt',
      fetchImpl: impl,
    });
    await client('/public/sessions', { anonymous: true, query: { token: 't' } });
    expect(headersOf(calls[0]!).Authorization).toBeUndefined();
  });

  it('returns undefined on 204', async () => {
    const { impl } = fakeFetch(204);
    const client = createApiClient({
      baseUrl: 'http://x',
      authMode: 'local',
      getCredential: () => 'u',
      fetchImpl: impl,
    });
    await expect(client('/groups/1', { method: 'DELETE' })).resolves.toBeUndefined();
  });

  it('translates the standard error body into a typed ApiError', async () => {
    const { impl } = fakeFetch(400, {
      timestamp: '2026-12-29T15:04:05Z',
      status: 400,
      error: 'Bad Request',
      code: 'VALIDATION_ERROR',
      message: 'La petición contiene campos inválidos',
      path: '/api/v1/groups',
      fieldErrors: [{ field: 'period', message: 'Debe tener formato AAAA-N' }],
    });
    const client = createApiClient({
      baseUrl: 'http://x',
      authMode: 'local',
      getCredential: () => 'u',
      fetchImpl: impl,
    });
    const err = await client('/groups').catch((e: unknown) => e);
    expect(err).toBeInstanceOf(ApiError);
    const apiErr = err as ApiError;
    expect(apiErr.status).toBe(400);
    expect(apiErr.code).toBe('VALIDATION_ERROR');
    expect(apiErr.message).toBe('La petición contiene campos inválidos');
    expect(apiErr.fieldMessage('period')).toBe('Debe tener formato AAAA-N');
  });

  it('keeps specific codes like DEVICE_ALREADY_USED', () => {
    const err = toApiError(409, { status: 409, code: 'DEVICE_ALREADY_USED', message: 'x' });
    expect(err.code).toBe('DEVICE_ALREADY_USED');
  });

  it('falls back to a status-derived code for non-standard bodies', () => {
    const err = toApiError(429, '<html>');
    expect(err.code).toBe('RATE_LIMITED');
    expect(err.message).toBe('Demasiados intentos. Espera un minuto.');
    expect(toApiError(502, undefined).code).toBe('INTERNAL_ERROR');
  });

  it('maps network failures to NETWORK_ERROR', async () => {
    const client = createApiClient({
      baseUrl: 'http://x',
      authMode: 'local',
      getCredential: () => 'u',
      fetchImpl: (async () => {
        throw new TypeError('Failed to fetch');
      }) as unknown as typeof fetch,
    });
    const err = (await client('/groups').catch((e: unknown) => e)) as ApiError;
    expect(err.code).toBe('NETWORK_ERROR');
    expect(err.status).toBe(0);
  });

  it('invokes onUnauthorized and dispatches the event on 401', async () => {
    const { impl } = fakeFetch(401, { status: 401, code: 'UNAUTHORIZED', message: 'No' });
    const onUnauthorized = vi.fn();
    const listener = vi.fn();
    window.addEventListener(UNAUTHORIZED_EVENT, listener);
    const client = createApiClient({
      baseUrl: 'http://x',
      authMode: 'cognito',
      getCredential: () => 'jwt',
      onUnauthorized,
      fetchImpl: impl,
    });
    await expect(client('/groups')).rejects.toMatchObject({ code: 'UNAUTHORIZED' });
    expect(onUnauthorized).toHaveBeenCalledOnce();
    expect(listener).toHaveBeenCalledOnce();
    window.removeEventListener(UNAUTHORIZED_EVENT, listener);
  });
});
