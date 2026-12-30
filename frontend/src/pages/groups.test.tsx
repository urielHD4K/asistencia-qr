import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import GroupsPage from './GroupsPage';
import GroupDetailPage from './GroupDetailPage';

type Handler = (url: string, init: RequestInit) => Response | undefined;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });

function mockFetch(handler: Handler) {
  const fn = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = typeof input === 'string' ? input : input.toString();
    return handler(url, init) ?? new Response('not mocked', { status: 500 });
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}

function renderAt(path: string) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/groups" element={<GroupsPage />} />
          <Route path="/groups/:gid" element={<GroupDetailPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('GroupsPage', () => {
  it('lists groups with attendance percentage, highlighting low values', async () => {
    mockFetch((url, init) => {
      if (url.endsWith('/groups') && (init.method ?? 'GET') === 'GET') {
        return json([
          { id: 'g1', name: 'Redes', subject: 'Redes I', period: '2026-1', attendancePercentage: 92.5 },
          { id: 'g2', name: 'Bases', subject: 'BD', period: '2026-1', attendancePercentage: 60 },
          { id: 'g3', name: 'Nuevo', subject: 'IA', period: '2026-2', attendancePercentage: null },
        ]);
      }
    });
    renderAt('/groups');

    const row1 = (await screen.findByRole('link', { name: 'Redes' })).closest('li')!;
    expect(within(row1).getByText(/Redes I/)).toBeInTheDocument();
    expect(within(row1).getByText(/92\.5 %/)).not.toHaveAttribute('data-low');

    const row2 = screen.getByRole('link', { name: 'Bases' }).closest('li')!;
    expect(within(row2).getByText(/60\.0 %/)).toHaveAttribute('data-low', 'true');

    const row3 = screen.getByRole('link', { name: 'Nuevo' }).closest('li')!;
    expect(within(row3).getByText('Sin sesiones registradas')).toBeInTheDocument();
  });

  it('shows backend field errors when creating a group fails validation', async () => {
    mockFetch((url, init) => {
      if (!url.endsWith('/groups')) return undefined;
      if (init.method === 'POST') {
        return json(
          {
            status: 400,
            code: 'VALIDATION_ERROR',
            message: 'Datos inválidos',
            fieldErrors: [{ field: 'period', message: 'Formato esperado AAAA-N' }],
          },
          400,
        );
      }
      return json([]);
    });
    renderAt('/groups');

    fireEvent.click(await screen.findByRole('button', { name: 'Nuevo grupo' }));
    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Redes' } });
    fireEvent.change(screen.getByLabelText('Materia'), { target: { value: 'Redes I' } });
    fireEvent.change(screen.getByLabelText('Periodo'), { target: { value: 'x' } });
    fireEvent.click(screen.getByRole('button', { name: 'Crear grupo' }));

    expect(await screen.findByText('Formato esperado AAAA-N')).toBeInTheDocument();
    expect(screen.getByLabelText('Periodo')).toHaveAttribute('aria-invalid', 'true');
  });
});

describe('GroupDetailPage CSV import', () => {
  it('uploads the file and shows the summary with rejected rows', async () => {
    const fetchMock = mockFetch((url, init) => {
      const method = init.method ?? 'GET';
      if (url === 'https://s3.example/upload') return new Response(null, { status: 200 });
      if (url.endsWith('/groups/g1') && method === 'GET') {
        return json({ id: 'g1', name: 'Redes', subject: 'Redes I', period: '2026-1' });
      }
      if (url.endsWith('/groups/g1/students')) return json([]);
      if (url.endsWith('/groups/g1/imports') && method === 'POST') {
        return json({ uploadId: 'u1', uploadUrl: 'https://s3.example/upload', maxBytes: 1048576 });
      }
      if (url.endsWith('/groups/g1/imports/u1/process') && method === 'POST') {
        return json({
          enrolled: 2,
          rejected: 1,
          rejectedRows: [{ line: 3, reason: 'Correo inválido' }],
        });
      }
    });
    renderAt('/groups/g1');

    const file = new File(['matricula,nombre,correo\n'], 'alumnos.csv', { type: 'text/csv' });
    fireEvent.change(await screen.findByLabelText('Elegir archivo CSV'), { target: { files: [file] } });
    fireEvent.click(screen.getByRole('button', { name: 'Importar' }));

    const summary = await screen.findByLabelText('Resumen de importación');
    const rejected = within(summary).getByRole('table');
    expect(within(rejected).getByText('3')).toBeInTheDocument();
    expect(within(rejected).getByText('Correo inválido')).toBeInTheDocument();

    await waitFor(() => {
      const put = fetchMock.mock.calls.find(([u]) => u === 'https://s3.example/upload');
      expect(put?.[1]).toMatchObject({ method: 'PUT', headers: { 'Content-Type': 'text/csv' } });
    });
  });

  it('rejects non-csv files on the client', async () => {
    mockFetch((url) => {
      if (url.endsWith('/groups/g1')) return json({ id: 'g1', name: 'Redes', subject: 'R', period: '2026-1' });
      if (url.endsWith('/students')) return json([]);
    });
    renderAt('/groups/g1');
    const file = new File(['x'], 'alumnos.txt', { type: 'text/plain' });
    fireEvent.change(await screen.findByLabelText('Elegir archivo CSV'), { target: { files: [file] } });
    expect(await screen.findByText('El archivo debe tener extensión .csv.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Importar' })).toBeDisabled();
  });
});
