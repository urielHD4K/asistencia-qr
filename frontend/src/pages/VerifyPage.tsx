import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { authErrorMessage } from '../auth/adapter';
import { Banner } from '../components/ui/Banner';
import { Button } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { TextField } from '../components/ui/TextField';
import { useAuth } from '../hooks/useAuth';

export default function VerifyPage() {
  const { authMode, adapter } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState((location.state as { email?: string } | null)?.email ?? '');
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  if (authMode === 'local') return <Navigate to="/login" replace />;

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setInfo(null);
    if (!adapter?.confirmSignUp) return;
    setBusy(true);
    try {
      await adapter.confirmSignUp(email, code);
      navigate('/login', {
        replace: true,
        state: { notice: 'Cuenta verificada. Ya puedes iniciar sesión.' },
      });
    } catch (err) {
      setError(authErrorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  async function onResend() {
    setError(null);
    setInfo(null);
    if (!email.trim()) return setError('Ingresa tu correo para reenviar el código.');
    if (!adapter?.resendSignUpCode) return;
    try {
      await adapter.resendSignUpCode(email);
      setInfo('Si el correo está registrado, te enviamos un código nuevo.');
    } catch (err) {
      setError(authErrorMessage(err));
    }
  }

  return (
    <section aria-labelledby="verify-title" className="page page-narrow">
      <Card variant="elevated" className="stack">
        <h1 id="verify-title">Verificar cuenta</h1>
        <p className="muted">Ingresa el código que enviamos a tu correo.</p>
        <form onSubmit={onSubmit} noValidate className="stack">
          <TextField
            label="Correo"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
            autoComplete="email"
          />
          <TextField
            label="Código de verificación"
            inputMode="numeric"
            value={code}
            onChange={(e) => setCode(e.target.value)}
            required
            autoComplete="one-time-code"
          />
          <div aria-live="polite">{info && <Banner tone="success">{info}</Banner>}</div>
          <div aria-live="assertive">{error && <Banner tone="error">{error}</Banner>}</div>
          <div className="actions">
            <Button type="submit" disabled={busy || !email.trim() || !code.trim()}>
              Verificar
            </Button>
            <Button variant="outlined" onClick={onResend}>
              Reenviar código
            </Button>
          </div>
        </form>
        <p>
          <Link to="/login">Volver a iniciar sesión</Link>
        </p>
      </Card>
    </section>
  );
}
