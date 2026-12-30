import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AppRoutes } from './App';
import { AuthProvider } from './auth/AuthContext';

function renderAt(path: string) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>,
  );
}

describe('AppRoutes', () => {
  it('renders the groups page inside the layout', () => {
    renderAt('/groups');
    expect(screen.getByRole('heading', { name: 'Mis grupos' })).toBeInTheDocument();
    expect(screen.getByText('AsistenciaQR')).toBeInTheDocument();
  });

  it('lazy-loads the public registration page', async () => {
    renderAt('/r?t=abc');
    expect(
      await screen.findByRole('heading', { name: 'Registro de asistencia' }),
    ).toBeInTheDocument();
  });
});
