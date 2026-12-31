import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import RegisterPage from './RegisterPage';
import {
  DEVICE_ID_KEY,
  getDeviceId,
  LAST_MATRICULA_KEY,
  uuidV4FromRandomValues,
} from './register/deviceId';

const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const SESSION = {
  groupName: 'Programación Web',
  endsAt: new Date(Date.now() + 50 * 60000).toISOString(),
};

function mockFetch(
  post: () => Response | Promise<Response>,
  get: () => Response = () => json(SESSION),
) {
  const fn = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = String(input);
    if (url.includes('/public/sessions')) return get();
    if (url.includes('/public/attendance') && init.method === 'POST') return post();
    return new Response('not mocked', { status: 500 });
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}

function renderAt(path = '/r?t=tok123') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/r" element={<RegisterPage />} />
        <Route path="/privacidad" element={<p>privacidad</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

async function submit(matricula = 'a12345') {
  const input = await screen.findByLabelText('Matrícula');
  fireEvent.change(input, { target: { value: matricula } });
  fireEvent.click(screen.getByRole('button', { name: 'Registrar asistencia' }));
}

beforeEach(() => localStorage.clear());
afterEach(() => vi.unstubAllGlobals());

describe('deviceId (6.10)', () => {
  it('generates a v4 id, stores it and reuses it', () => {
    const first = getDeviceId();
    expect(first.persisted).toBe(true);
    expect(first.deviceId).toMatch(UUID_V4);
    expect(localStorage.getItem(DEVICE_ID_KEY)).toBe(first.deviceId);
    expect(getDeviceId().deviceId).toBe(first.deviceId);
  });

  it('fallback generator produces valid v4 ids', () => {
    for (let i = 0; i < 50; i++) expect(uuidV4FromRandomValues()).toMatch(UUID_V4);
  });

  it('keeps an in-memory id when localStorage throws', () => {
    const spy = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('denied');
    });
    try {
      const a = getDeviceId();
      expect(a.persisted).toBe(false);
      expect(getDeviceId().deviceId).toBe(a.deviceId);
    } finally {
      spy.mockRestore();
    }
  });
});

describe('RegisterPage', () => {
  it('hides the remaining-time line when endsAt is missing or invalid', async () => {
    for (const body of [{ groupName: 'Programación Web' }, { groupName: 'Programación Web', endsAt: 'no-es-fecha' }]) {
      mockFetch(() => json({}), () => json(body));
      const { unmount } = renderAt();
      await screen.findByRole('heading', { name: 'Programación Web' });
      expect(document.body).not.toHaveTextContent(/NaN|minuto/);
      unmount();
    }
  });
  it('shows invalid link without token', () => {
    mockFetch(() => json({}));
    renderAt('/r');
    expect(screen.getByRole('alert')).toHaveTextContent('El enlace no es válido');
    expect(screen.getByRole('link', { name: 'Aviso de privacidad' })).toHaveAttribute(
      'href',
      '/privacidad',
    );
  });

  it('shows expired message when the session lookup returns 410', async () => {
    mockFetch(
      () => json({}),
      () => json({ code: 'QR_EXPIRED', status: 410 }, 410),
    );
    renderAt();
    expect(await screen.findByRole('alert')).toHaveTextContent('El código QR venció');
  });

  it('sends token, matricula and deviceId and shows confirmation (6.11)', async () => {
    const fetchFn = mockFetch(() =>
      json(
        {
          studentName: 'Ana López',
          matricula: 'A12345',
          status: 'RETARDO',
          recordedAt: '2026-01-10T15:05:00.123456789Z',
        },
        201,
      ),
    );
    renderAt();
    expect(await screen.findByText('Programación Web')).toBeInTheDocument();
    await submit();
    expect(await screen.findByText('Ana López')).toBeInTheDocument();
    expect(screen.getByText('RETARDO')).toBeInTheDocument();
    expect(screen.getByRole('status')).not.toHaveTextContent(/Invalid Date/);
    expect(screen.getByRole('status')).toHaveTextContent(/\d{1,2}:\d{2}/);
    const post = fetchFn.mock.calls.find(([, init]) => init?.method === 'POST')!;
    expect(JSON.parse(String(post[1]!.body))).toEqual({
      token: 'tok123',
      matricula: 'A12345',
      deviceId: localStorage.getItem(DEVICE_ID_KEY),
    });
    expect(localStorage.getItem(LAST_MATRICULA_KEY)).toBe('A12345');
  });

  it('prefills the last matricula and validates format locally', async () => {
    localStorage.setItem(LAST_MATRICULA_KEY, 'B9999');
    const fetchFn = mockFetch(() => json({}, 201));
    renderAt();
    expect(await screen.findByLabelText('Matrícula')).toHaveValue('B9999');
    await submit('ab');
    expect(screen.getByText(/de 4 a 20 letras o números/)).toBeInTheDocument();
    expect(fetchFn.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false);
  });

  it.each([
    [404, 'NOT_FOUND', 'Tu matrícula no está inscrita en este grupo'],
    [409, 'CONFLICT', 'Ya registraste tu asistencia en esta clase'],
    [409, 'DEVICE_ALREADY_USED', 'Este dispositivo ya registró otra matrícula en esta clase'],
    [410, 'QR_EXPIRED', 'El código QR venció'],
    [429, 'RATE_LIMITED', 'Demasiados intentos, espera un minuto'],
  ])('shows message for %i %s', async (status, code, text) => {
    mockFetch(() => json({ status, code, message: 'backend' }, status));
    renderAt();
    await screen.findByText('Programación Web');
    await submit();
    expect(await screen.findByRole('alert')).toHaveTextContent(text);
  });

  it('shows a network error message', async () => {
    mockFetch(() => Promise.reject(new TypeError('Failed to fetch')));
    renderAt();
    await screen.findByText('Programación Web');
    await submit();
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('No se pudo conectar'));
  });
});
