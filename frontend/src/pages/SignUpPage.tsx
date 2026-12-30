import { useState, type FormEvent } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { authErrorMessage } from '../auth/adapter';
import { isValidPassword, PASSWORD_RULES } from '../auth/passwordPolicy';
import { useAuth } from '../hooks/useAuth';

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function SignUpPage() {
  const { authMode, adapter } = useAuth();
  const navigate = useNavigate();
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  if (authMode === 'local') return <Navigate to="/login" replace />;

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (name.trim().length < 2) return setError('Ingresa tu nombre.');
    if (!EMAIL_RE.test(email.trim())) return setError('Ingresa un correo válido.');
    if (!isValidPassword(password)) return setError('La contraseña no cumple la política.');
    if (!adapter?.signUp) return setError('El registro no está disponible.');
    setBusy(true);
    try {
      await adapter.signUp(name, email, password);
      navigate('/verify', { state: { email: email.trim() } });
    } catch (err) {
      setError(authErrorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="signup-title">
      <h1 id="signup-title">Crear cuenta de profesor</h1>
      <form onSubmit={onSubmit} noValidate>
        <p>
          <label htmlFor="signup-name">Nombre</label>
          <input
            id="signup-name"
            value={name}
            onChange={(e) => setName(e.target.value)}
            required
            autoComplete="name"
          />
        </p>
        <p>
          <label htmlFor="signup-email">Correo</label>
          <input
            id="signup-email"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
            autoComplete="email"
          />
        </p>
        <p>
          <label htmlFor="signup-password">Contraseña</label>
          <input
            id="signup-password"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
            autoComplete="new-password"
            aria-describedby="password-rules"
          />
        </p>
        <ul id="password-rules" aria-label="Política de contraseña">
          {PASSWORD_RULES.map((r) => {
            const ok = r.test(password);
            return (
              <li key={r.id} data-ok={ok}>
                {ok ? '✓' : '•'} {r.label}
                <span className="visually-hidden">{ok ? ' (cumplido)' : ' (pendiente)'}</span>
              </li>
            );
          })}
        </ul>
        <p>
          Al registrarte aceptas el <Link to="/privacidad">aviso de privacidad</Link>.
        </p>
        <div aria-live="assertive">{error && <p role="alert">{error}</p>}</div>
        <button type="submit" disabled={busy}>
          {busy ? 'Creando…' : 'Crear cuenta'}
        </button>
      </form>
      <p>
        ¿Ya tienes cuenta? <Link to="/login">Inicia sesión</Link>
      </p>
    </section>
  );
}
