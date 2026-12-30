import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AppRoutes } from './App';
import { AuthProvider } from './auth/AuthContext';
import { localAdapter } from './auth/localAdapter';
import { LOCAL_USER_KEY } from './api/apiClient';

function renderAt(path: string) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response('[]', { status: 200 })),
  );
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <AuthProvider adapter={localAdapter} authMode="local">
        <MemoryRouter initialEntries={[path]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>,
  );
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('AppRoutes', () => {
  it('renders the groups page inside the layout when signed in', async () => {
    localStorage.setItem(LOCAL_USER_KEY, 'prof-1');
    renderAt('/groups');
    expect(await screen.findByRole('heading', { name: 'Mis grupos' })).toBeInTheDocument();
    expect(screen.getByText('AsistenciaQR')).toBeInTheDocument();
  });

  it('lazy-loads the public registration page', async () => {
    renderAt('/r?t=abc');
    expect(
      await screen.findByRole('heading', { name: 'Registro de asistencia' }),
    ).toBeInTheDocument();
  });
});
