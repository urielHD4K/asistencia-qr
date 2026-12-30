import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { AuthError, authErrorMessage } from '../auth/adapter';
import { useAuth } from '../hooks/useAuth';

export default function LoginPage() {
  const { status, authMode, signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const isLocal = authMode === 'local';

  if (status === 'authenticated') return <Navigate to="/groups" replace />;

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await signIn(username, password);
      navigate('/groups', { replace: true });
    } catch (err) {
      if (err instanceof AuthError && err.code === 'USER_NOT_CONFIRMED') {
        navigate('/verify', { state: { email: username.trim() } });
        return;
      }
      setError(authErrorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  const notice = (location.state as { notice?: string } | null)?.notice;

  return (
    <section aria-labelledby="login-title">
      <h1 id="login-title">Iniciar sesión</h1>
      {isLocal && (
        <p role="note">
          <strong>Modo local:</strong> autenticación simulada para desarrollo, sin contraseña.
        </p>
      )}
      {notice && <p role="status">{notice}</p>}
      <form onSubmit={onSubmit} noValidate>
        {isLocal ? (
          <p>
            <label htmlFor="login-user">Usuario de prueba</label>
            <input
              id="login-user"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
              autoComplete="username"
            />
          </p>
        ) : (
          <>
            <p>
              <label htmlFor="login-email">Correo</label>
              <input
                id="login-email"
                type="email"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                required
                autoComplete="email"
              />
            </p>
            <p>
              <label htmlFor="login-password">Contraseña</label>
              <input
                id="login-password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                autoComplete="current-password"
              />
            </p>
          </>
        )}
        <div aria-live="assertive">{error && <p role="alert">{error}</p>}</div>
        <button type="submit" disabled={busy || !username.trim() || (!isLocal && !password)}>
          {busy ? 'Entrando…' : 'Entrar'}
        </button>
      </form>
      {!isLocal && (
        <p>
          ¿No tienes cuenta? <Link to="/signup">Regístrate</Link> ·{' '}
          <Link to="/verify">Verificar cuenta</Link>
        </p>
      )}
    </section>
  );
}
