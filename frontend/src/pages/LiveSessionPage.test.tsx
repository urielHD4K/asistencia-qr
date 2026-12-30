import { act, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import LiveSessionPage from './LiveSessionPage';

const START = new Date('2026-03-01T10:00:00Z').getTime();

const ticket = (n: number) => ({
  token: `tok${n}`,
  url: `https://app.example/r?t=tok${n}`,
  pngBase64: `png${n}`,
  expiresAt: new Date(START + 30_000).toISOString(),
  sessionEndsAt: new Date(START + 90_000).toISOString(),
  attendeeCount: n,
  blockedAttempts: 2,
});

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

function renderPage() {
  const qc = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={['/groups/g1/live/s1']}>
        <Routes>
          <Route path="/groups/:gid/live/:sid" element={<LiveSessionPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const flush = () => act(() => vi.advanceTimersByTimeAsync(0));

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'setInterval', 'clearInterval', 'Date'] });
  vi.setSystemTime(START);
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('LiveSessionPage', () => {
  it('renews the QR every 25 s and counts down to the session end', async () => {
    let calls = 0;
    const fetchMock = vi.fn(async () => json(ticket(++calls)));
    vi.stubGlobal('fetch', fetchMock);
    renderPage();
    await flush();

    expect(screen.getByAltText('Código QR de asistencia')).toHaveAttribute(
      'src',
      'data:image/png;base64,png1',
    );
    expect(screen.getByText('https://app.example/r?t=tok1')).toBeInTheDocument();
    expect(screen.getByTestId('countdown')).toHaveTextContent('01:30');
    expect(screen.getByTestId('blocked')).toHaveTextContent('2');

    await act(() => vi.advanceTimersByTimeAsync(5_000));
    expect(screen.getByTestId('countdown')).toHaveTextContent('01:25');
    expect(fetchMock).toHaveBeenCalledTimes(1);

    await act(() => vi.advanceTimersByTimeAsync(20_000));
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(screen.getByAltText('Código QR de asistencia')).toHaveAttribute(
      'src',
      'data:image/png;base64,png2',
    );
    expect(screen.getByTestId('attendees')).toHaveTextContent('2');
  });

  it('shows the ended state when the countdown reaches zero and stops polling', async () => {
    const fetchMock = vi.fn(async () => json(ticket(1)));
    vi.stubGlobal('fetch', fetchMock);
    renderPage();
    await flush();
    await act(() => vi.advanceTimersByTimeAsync(90_000));
    expect(screen.getByRole('heading', { name: 'La sesión terminó' })).toBeInTheDocument();
    const callsAtEnd = fetchMock.mock.calls.length;
    await act(() => vi.advanceTimersByTimeAsync(60_000));
    expect(fetchMock).toHaveBeenCalledTimes(callsAtEnd);
  });

  it('shows the ended state on 409 and stops polling', async () => {
    const fetchMock = vi.fn(async () =>
      json({ status: 409, code: 'CONFLICT', message: 'Sesión cerrada' }, 409),
    );
    vi.stubGlobal('fetch', fetchMock);
    renderPage();
    await flush();
    expect(screen.getByRole('heading', { name: 'La sesión terminó' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Volver al grupo' })).toHaveAttribute('href', '/groups/g1');
    await act(() => vi.advanceTimersByTimeAsync(60_000));
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
