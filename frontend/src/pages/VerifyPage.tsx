import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { authErrorMessage } from '../auth/adapter';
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
    <section aria-labelledby="verify-title">
      <h1 id="verify-title">Verificar cuenta</h1>
      <p>Ingresa el código que enviamos a tu correo.</p>
      <form onSubmit={onSubmit} noValidate>
        <p>
          <label htmlFor="verify-email">Correo</label>
          <input
            id="verify-email"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
            autoComplete="email"
          />
        </p>
        <p>
          <label htmlFor="verify-code">Código de verificación</label>
          <input
            id="verify-code"
            inputMode="numeric"
            value={code}
            onChange={(e) => setCode(e.target.value)}
            required
            autoComplete="one-time-code"
          />
        </p>
        <div aria-live="polite">{info && <p role="status">{info}</p>}</div>
        <div aria-live="assertive">{error && <p role="alert">{error}</p>}</div>
        <button type="submit" disabled={busy || !email.trim() || !code.trim()}>
          Verificar
        </button>{' '}
        <button type="button" onClick={onResend}>
          Reenviar código
        </button>
      </form>
      <p>
        <Link to="/login">Volver a iniciar sesión</Link>
      </p>
    </section>
  );
}
