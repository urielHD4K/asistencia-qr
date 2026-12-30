import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import DashboardPage from './DashboardPage';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });

function mockFetch(handler: (url: string) => Response | undefined) {
  const fn = vi.fn(async (input: RequestInfo | URL) => {
    const url = typeof input === 'string' ? input : input.toString();
    return handler(url) ?? new Response('not mocked', { status: 500 });
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}

function renderPage() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={['/groups/g1/dashboard']}>
        <Routes>
          <Route path="/groups/:gid/dashboard" element={<DashboardPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const student = (matricula: string, name: string, percentage: number | null) => ({
  matricula,
  name,
  present: 8,
  late: 1,
  absent: 1,
  excused: 0,
  sessions: 10,
  percentage,
});

afterEach(() => vi.unstubAllGlobals());

describe('DashboardPage', () => {
  it('shows group summary and highlights students below 80 %', async () => {
    mockFetch(() =>
      json({
        groupPercentage: 75,
        closedSessions: 10,
        students: [student('A001', 'Ana', 90), student('B002', 'Beto', 60)],
      }),
    );
    renderPage();
    const beto = (await screen.findByText('Beto')).closest('tr')!;
    expect(beto).toHaveAttribute('data-low');
    expect(beto).toHaveTextContent('Menor a 80 %');
    const ana = screen.getByText('Ana').closest('tr')!;
    expect(ana).not.toHaveAttribute('data-low');
    expect(screen.getByText('Asistencia del grupo').closest('p')).toHaveTextContent('75.0 %');
    expect(screen.getByText('Sesiones cerradas').closest('p')).toHaveTextContent('10');
  });

  it('renders Spanish accents correctly (no mojibake)', async () => {
    mockFetch(() => json({ groupPercentage: null, closedSessions: 0, students: [student('A001', 'Ana', 90)] }));
    renderPage();
    await screen.findByText('Ana');
    expect(screen.getAllByText('Matrícula').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Día, mes y año')).toHaveLength(2);
    expect(document.body.textContent).not.toMatch(/\u00C3|\u00E2\u20AC/);
  });
  it('shows message when there are no sessions', async () => {
    mockFetch(() => json({ groupPercentage: null, closedSessions: 0, students: [] }));
    renderPage();
    expect(await screen.findByText('Sin sesiones registradas')).toBeInTheDocument();
  });

  it('validates from <= to client side and shows server 400', async () => {
    const fetchFn = mockFetch((url) => {
      if (url.includes('from=2026-01-01')) {
        return json(
          { status: 400, code: 'VALIDATION_ERROR', message: 'Rango inválido del servidor' },
          400,
        );
      }
      return json({ groupPercentage: null, closedSessions: 0, students: [] });
    });
    const { container } = renderPage();
    await screen.findByText('Sin sesiones registradas');
    const [from, to] = Array.from(container.querySelectorAll('input[type="date"]')) as [
      Element,
      Element,
    ];
    fireEvent.change(from, { target: { value: '2026-02-10' } });
    fireEvent.change(to, { target: { value: '2026-02-01' } });
    fireEvent.click(screen.getByRole('button', { name: 'Filtrar' }));
    expect(screen.getByRole('alert')).toHaveTextContent('anterior o igual');
    expect(fetchFn).toHaveBeenCalledTimes(1);

    fireEvent.change(from, { target: { value: '2026-01-01' } });
    fireEvent.click(screen.getByRole('button', { name: 'Filtrar' }));
    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent('Rango inválido del servidor'),
    );
  });
});
