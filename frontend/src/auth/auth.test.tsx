import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { vi } from 'vitest';
import { AppRoutes } from '../App';
import { LOCAL_USER_KEY } from '../api/apiClient';
import { AuthError, type AuthAdapter } from './adapter';
import { AuthProvider } from './AuthContext';
import { localAdapter } from './localAdapter';
import { isValidPassword, passwordIssues } from './passwordPolicy';

function fakeCognito(overrides: Partial<AuthAdapter> = {}): AuthAdapter {
  return {
    currentUser: vi.fn(async () => null),
    signIn: vi.fn(async () => {
      throw new AuthError('INVALID_CREDENTIALS');
    }),
    signOut: vi.fn(async () => undefined),
    getToken: vi.fn(async () => null),
    signUp: vi.fn(async () => undefined),
    confirmSignUp: vi.fn(async () => undefined),
    resendSignUpCode: vi.fn(async () => undefined),
    ...overrides,
  };
}

function renderApp(path: string, adapter: AuthAdapter, authMode: 'local' | 'cognito') {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <AuthProvider adapter={adapter} authMode={authMode}>
        <MemoryRouter initialEntries={[path]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>,
  );
}

describe('password policy', () => {
  it('accepts a password with 8+ chars, upper, lower and digit', () => {
    expect(isValidPassword('Abcdefg1')).toBe(true);
  });
  it.each([
    ['Abc1', 'Al menos 8 caracteres'],
    ['abcdefg1', 'Una letra mayúscula'],
    ['ABCDEFG1', 'Una letra minúscula'],
    ['Abcdefgh', 'Un dígito'],
  ])('rejects %s', (pwd, issue) => {
    expect(isValidPassword(pwd)).toBe(false);
    expect(passwordIssues(pwd)).toContain(issue);
  });
});

describe('authentication flow', () => {
  it('shows a generic message on bad credentials', async () => {
    renderApp('/login', fakeCognito(), 'cognito');
    fireEvent.change(await screen.findByLabelText('Correo'), {
      target: { value: 'nadie@example.com' },
    });
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'Wrong123' } });
    fireEvent.click(screen.getByRole('button', { name: 'Entrar' }));
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Correo o contraseña incorrectos.');
    expect(alert.textContent).not.toMatch(/no existe|no registrado/i);
  });

  it('blocks sign-up with a weak password', async () => {
    const adapter = fakeCognito();
    renderApp('/signup', adapter, 'cognito');
    fireEvent.change(await screen.findByLabelText('Nombre'), { target: { value: 'Ana' } });
    fireEvent.change(screen.getByLabelText('Correo'), { target: { value: 'ana@example.com' } });
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'abc' } });
    fireEvent.click(screen.getByRole('button', { name: 'Crear cuenta' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('no cumple la política');
    expect(adapter.signUp).not.toHaveBeenCalled();
    expect(screen.getByRole('link', { name: 'aviso de privacidad' })).toBeInTheDocument();
  });

  it('redirects protected routes to /login when signed out', async () => {
    renderApp('/groups', localAdapter, 'local');
    expect(await screen.findByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument();
    expect(screen.getByText(/Modo local/)).toBeInTheDocument();
  });

  it('local login stores the debug user and goes to /groups; logout clears it', async () => {
    renderApp('/login', localAdapter, 'local');
    fireEvent.change(await screen.findByLabelText('Usuario de prueba'), {
      target: { value: 'prof-1' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByRole('heading', { name: 'Mis grupos' })).toBeInTheDocument();
    expect(localStorage.getItem(LOCAL_USER_KEY)).toBe('prof-1');

    fireEvent.click(screen.getByRole('button', { name: 'Cerrar sesión' }));
    expect(await screen.findByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument();
    expect(localStorage.getItem(LOCAL_USER_KEY)).toBeNull();
  });

  it('signs out when the API reports 401', async () => {
    const adapter = fakeCognito({ currentUser: vi.fn(async () => ({ username: 'a@b.com' })) });
    renderApp('/groups', adapter, 'cognito');
    expect(await screen.findByRole('heading', { name: 'Mis grupos' })).toBeInTheDocument();
    window.dispatchEvent(new CustomEvent('aqr:unauthorized'));
    await waitFor(() => expect(adapter.signOut).toHaveBeenCalled());
    expect(await screen.findByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument();
  });
});
