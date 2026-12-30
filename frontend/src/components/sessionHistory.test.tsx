import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { ReportDownload } from './ReportDownload';
import { SessionHistory } from './SessionHistory';

type Handler = (url: URL, init: RequestInit) => Response | undefined;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

function mockFetch(handler: Handler) {
  const fn = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = new URL(typeof input === 'string' ? input : input.toString());
    return handler(url, init) ?? new Response('not mocked', { status: 500 });
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}

function wrap(ui: ReactNode) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  );
}

const session = (id: string, status: 'OPEN' | 'CLOSED' = 'CLOSED') => ({
  id,
  startedAt: '2026-03-02T15:00:00Z',
  endsAt: '2026-03-02T15:05:00Z',
  durationMinutes: 5,
  lateThresholdMinutes: 3,
  status,
  closedAt: null,
  blockedAttempts: 2,
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('SessionHistory', () => {
  it('paginates with nextCursor and links open sessions to the live view', async () => {
    const fetchFn = mockFetch((url) => {
      if (url.pathname.endsWith('/groups/g1/sessions')) {
        return url.searchParams.get('cursor') === 'c2'
          ? json({ items: [session('s2')], nextCursor: null })
          : json({ items: [session('s1', 'OPEN')], nextCursor: 'c2' });
      }
    });
    wrap(<SessionHistory gid="g1" />);
    const live = await screen.findByRole('link', { name: /ver QR en vivo/ });
    expect(live).toHaveAttribute('href', '/groups/g1/live/s1');
    expect(screen.getByText('Intentos bloqueados: 2')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }));
    expect(await screen.findByText('Cerrada')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cargar más' })).not.toBeInTheDocument();
    const urls = fetchFn.mock.calls.map((c) => String(c[0]));
    expect(urls.some((u) => u.includes('cursor=c2'))).toBe(true);
  });

  it('corrects a status with PUT and refetches the attendance', async () => {
    let status = 'AUSENTE';
    let manual = false;
    const fetchFn = mockFetch((url, init) => {
      const p = url.pathname;
      if (p.endsWith('/groups/g1/sessions')) return json({ items: [session('s1')], nextCursor: null });
      if (p.endsWith('/sessions/s1/attendance')) {
        return json({
          sessionStatus: 'CLOSED',
          blockedAttempts: 0,
          entries: [{ matricula: 'A001', name: 'Ana', status, recordedAt: null, manual }],
        });
      }
      if (p.endsWith('/sessions/s1/attendance/A001') && init.method === 'PUT') {
        status = 'JUSTIFICADO';
        manual = true;
        return new Response(null, { status: 204 });
      }
    });
    wrap(<SessionHistory gid="g1" />);
    fireEvent.click(await screen.findByRole('button', { name: 'Ver asistencia' }));
    const select = await screen.findByRole('combobox', { name: 'Corregir estado de A001' });
    fireEvent.change(select, { target: { value: 'JUSTIFICADO' } });
    expect(await screen.findByText('(corrección manual)')).toBeInTheDocument();
    const put = fetchFn.mock.calls.find((c) => c[1]?.method === 'PUT')!;
    expect(String(put[0])).toContain('/api/v1/groups/g1/sessions/s1/attendance/A001');
    expect(JSON.parse(String(put[1]!.body))).toEqual({ status: 'JUSTIFICADO' });
  });

  it('shows Pendiente for unregistered students of an open session and correction errors', async () => {
    mockFetch((url, init) => {
      const p = url.pathname;
      if (p.endsWith('/groups/g1/sessions')) return json({ items: [session('s1', 'OPEN')], nextCursor: null });
      if (init.method === 'PUT') {
        return json({ status: 400, code: 'VALIDATION_ERROR', message: 'Estado inválido' }, 400);
      }
      if (p.endsWith('/sessions/s1/attendance')) {
        return json({
          sessionStatus: 'OPEN',
          blockedAttempts: 0,
          entries: [{ matricula: 'A001', name: 'Ana', status: 'AUSENTE', recordedAt: null, manual: false }],
        });
      }
    });
    wrap(<SessionHistory gid="g1" />);
    fireEvent.click(await screen.findByRole('button', { name: 'Ver asistencia' }));
    const select = await screen.findByRole('combobox', { name: 'Corregir estado de A001' });
    expect(screen.getAllByText('Pendiente').length).toBeGreaterThan(0);
    fireEvent.change(select, { target: { value: 'PRESENTE' } });
    expect(await screen.findByText('Estado inválido')).toBeInTheDocument();
  });
});

describe('ReportDownload', () => {
  it('posts the report request and opens the returned URL', async () => {
    const open = vi.spyOn(window, 'open').mockImplementation(() => null);
    const fetchFn = mockFetch((url, init) => {
      if (url.pathname.endsWith('/groups/g1/reports') && init.method === 'POST') {
        return json({ url: 'https://s3.example/r.xlsx', expiresAt: '2026-03-02T15:15:00Z', fileName: 'r.xlsx' });
      }
    });
    wrap(<ReportDownload gid="g1" />);
    fireEvent.click(screen.getByLabelText('Excel (XLSX)'));
    fireEvent.change(screen.getByLabelText('Desde (opcional)'), { target: { value: '2026-03-01' } });
    fireEvent.click(screen.getByRole('button', { name: 'Generar reporte' }));
    const link = await screen.findByRole('link', { name: 'Descargar r.xlsx' });
    expect(link).toHaveAttribute('href', 'https://s3.example/r.xlsx');
    expect(open).toHaveBeenCalledWith('https://s3.example/r.xlsx', '_blank', 'noopener');
    expect(JSON.parse(String(fetchFn.mock.calls[0]![1]!.body))).toEqual({ format: 'XLSX', from: '2026-03-01' });
  });

  it('rejects from > to on the client and shows backend 400 errors', async () => {
    const fetchFn = mockFetch(() =>
      json({ status: 400, code: 'VALIDATION_ERROR', message: 'Rango inválido' }, 400),
    );
    wrap(<ReportDownload gid="g1" />);
    fireEvent.change(screen.getByLabelText('Desde (opcional)'), { target: { value: '2026-03-05' } });
    fireEvent.change(screen.getByLabelText('Hasta (opcional)'), { target: { value: '2026-03-01' } });
    fireEvent.click(screen.getByRole('button', { name: 'Generar reporte' }));
    expect(await screen.findByText(/fecha inicial debe ser anterior/)).toBeInTheDocument();
    expect(fetchFn).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText('Hasta (opcional)'), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Generar reporte' }));
    expect(await screen.findByText('Rango inválido')).toBeInTheDocument();
    await waitFor(() => expect(fetchFn).toHaveBeenCalledTimes(1));
  });
});
