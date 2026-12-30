import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { AuthError, authErrorMessage } from '../auth/adapter';
import { Banner } from '../components/ui/Banner';
import { Button } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { TextField } from '../components/ui/TextField';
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
    <section aria-labelledby="login-title" className="page page-narrow">
      <Card variant="elevated" className="stack">
        <h1 id="login-title">Iniciar sesión</h1>
        {isLocal && (
          <Banner tone="info" role="note">
            <strong>Modo local:</strong> autenticación simulada para desarrollo, sin contraseña.
          </Banner>
        )}
        {notice && <Banner tone="success">{notice}</Banner>}
        <form onSubmit={onSubmit} noValidate className="stack">
          {isLocal ? (
            <TextField
              label="Usuario de prueba"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
              autoComplete="username"
            />
          ) : (
            <>
              <TextField
                label="Correo"
                type="email"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                required
                autoComplete="email"
              />
              <TextField
                label="Contraseña"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                autoComplete="current-password"
              />
            </>
          )}
          <div aria-live="assertive">{error && <Banner tone="error">{error}</Banner>}</div>
          <Button
            type="submit"
            fullWidth
            disabled={busy || !username.trim() || (!isLocal && !password)}
          >
            {busy ? 'Entrando…' : 'Entrar'}
          </Button>
        </form>
        {!isLocal && (
          <p className="muted">
            ¿No tienes cuenta? <Link to="/signup">Regístrate</Link> ·{' '}
            <Link to="/verify">Verificar cuenta</Link>
          </p>
        )}
      </Card>
    </section>
  );
}
