import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ApiError, apiClient } from '../api/apiClient';
import type { AttendanceRegisteredResponse, PublicSessionInfo } from '../api/types';
import { getDeviceId, readLastMatricula, saveLastMatricula } from './register/deviceId';
import styles from './register/RegisterPage.module.css';

const MATRICULA_RE = /^[A-Z0-9]{4,20}$/;
const EXPIRED_MESSAGE = 'El código QR venció. Escanea el código actual en el salón.';

/** Spanish message for a failed attendance registration. */
function registerErrorMessage(err: unknown): string {
  if (!(err instanceof ApiError)) return 'Ocurrió un error inesperado. Intenta de nuevo.';
  switch (err.code) {
    case 'NOT_FOUND':
      return 'Tu matrícula no está inscrita en este grupo.';
    case 'CONFLICT':
      return 'Ya registraste tu asistencia en esta clase.';
    case 'DEVICE_ALREADY_USED':
      return 'Este dispositivo ya registró otra matrícula en esta clase.';
    case 'QR_EXPIRED':
      return EXPIRED_MESSAGE;
    case 'RATE_LIMITED':
      return 'Demasiados intentos, espera un minuto.';
    case 'NETWORK_ERROR':
      return 'No se pudo conectar con el servidor. Revisa tu conexión e intenta de nuevo.';
    case 'VALIDATION_ERROR':
      return err.fieldMessage('matricula') ?? 'La matrícula no es válida.';
    default:
      return 'Ocurrió un error inesperado. Intenta de nuevo.';
  }
}

function remainingText(endsAt: string, now: number): string {
  const minutes = Math.ceil((new Date(endsAt).getTime() - now) / 60000);
  if (minutes <= 0) return 'La clase está por terminar';
  return minutes === 1 ? 'Queda 1 minuto de clase' : `Quedan ${minutes} minutos de clase`;
}

type SessionState =
  | { kind: 'loading' }
  | { kind: 'ready'; info: PublicSessionInfo }
  | { kind: 'error'; message: string; fatal: boolean };

/** Public attendance page opened from the QR (lazy-loaded, separate bundle, no Amplify). */
export default function RegisterPage() {
  const [params] = useSearchParams();
  const token = params.get('t')?.trim() ?? '';
  const [device] = useState(getDeviceId);
  const [session, setSession] = useState<SessionState>({ kind: 'loading' });
  const [now, setNow] = useState(() => Date.now());
  const [matricula, setMatricula] = useState(readLastMatricula);
  const [inputError, setInputError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<AttendanceRegisteredResponse | null>(null);

  useEffect(() => {
    if (!token) return;
    const ctrl = new AbortController();
    apiClient<PublicSessionInfo>('/public/sessions', {
      query: { token },
      anonymous: true,
      signal: ctrl.signal,
    })
      .then((info) => setSession({ kind: 'ready', info }))
      .catch((err: unknown) => {
        if (ctrl.signal.aborted) return;
        if (err instanceof ApiError && err.code === 'QR_EXPIRED') {
          setSession({ kind: 'error', message: EXPIRED_MESSAGE, fatal: true });
        } else if (err instanceof ApiError && (err.status === 400 || err.status === 404)) {
          setSession({ kind: 'error', message: 'El enlace no es válido.', fatal: true });
        } else {
          setSession({ kind: 'error', message: registerErrorMessage(err), fatal: false });
        }
      });
    return () => ctrl.abort();
  }, [token]);

  useEffect(() => {
    const id = window.setInterval(() => setNow(Date.now()), 30000);
    return () => window.clearInterval(id);
  }, []);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const value = matricula.trim().toUpperCase();
    if (!MATRICULA_RE.test(value)) {
      setInputError('La matrícula debe tener de 4 a 20 letras o números.');
      return;
    }
    setInputError(null);
    setSubmitError(null);
    setSubmitting(true);
    try {
      const res = await apiClient<AttendanceRegisteredResponse>('/public/attendance', {
        method: 'POST',
        anonymous: true,
        body: { token, matricula: value, deviceId: device.deviceId },
      });
      saveLastMatricula(value);
      setResult(res);
    } catch (err) {
      setSubmitError(registerErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  let content;
  if (!token) {
    content = (
      <p className={styles.error} role="alert">
        El enlace no es válido. Escanea el código QR que muestra tu profesor.
      </p>
    );
  } else if (result) {
    const late = result.status === 'RETARDO';
    content = (
      <section className={late ? styles.confirmLate : styles.confirm} role="status">
        <p className={styles.check} aria-hidden="true">
          ✓
        </p>
        <h2>¡Asistencia registrada!</h2>
        <p className={styles.name}>{result.studentName}</p>
        <p className={styles.status}>{late ? 'RETARDO' : 'PRESENTE'}</p>
        <p>
          {new Date(result.recordedAt).toLocaleTimeString('es-MX', {
            hour: '2-digit',
            minute: '2-digit',
          })}
        </p>
      </section>
    );
  } else if (session.kind === 'loading') {
    content = <p>Cargando…</p>;
  } else if (session.kind === 'error' && session.fatal) {
    content = (
      <p className={styles.error} role="alert">
        {session.message}
      </p>
    );
  } else {
    content = (
      <>
        {session.kind === 'ready' ? (
          <div className={styles.group}>
            <h2>{session.info.groupName}</h2>
            <p>{remainingText(session.info.endsAt, now)}</p>
          </div>
        ) : (
          <p className={styles.error} role="alert">
            {session.message}
          </p>
        )}
        <form onSubmit={onSubmit} noValidate className={styles.form}>
          <label htmlFor="matricula">Matrícula</label>
          <input
            id="matricula"
            name="matricula"
            className={styles.input}
            value={matricula}
            onChange={(e) => setMatricula(e.target.value.toUpperCase().replace(/\s/g, ''))}
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            maxLength={20}
            aria-invalid={inputError ? true : undefined}
            aria-describedby={inputError ? 'matricula-error' : undefined}
          />
          {inputError && (
            <p id="matricula-error" className={styles.fieldError}>
              {inputError}
            </p>
          )}
          <button type="submit" className={styles.button} disabled={submitting}>
            {submitting ? 'Registrando…' : 'Registrar asistencia'}
          </button>
        </form>
        {submitError && (
          <p className={styles.error} role="alert">
            {submitError}
          </p>
        )}
      </>
    );
  }

  return (
    <main className={styles.page}>
      <h1 className={styles.title}>Registro de asistencia</h1>
      {!device.persisted && (
        <p className={styles.warning}>
          Tu navegador no permite guardar datos (¿modo privado?). Usa un navegador normal para
          registrar tu asistencia sin problemas.
        </p>
      )}
      {content}
      <footer className={styles.footer}>
        <Link to="/privacidad">Aviso de privacidad</Link>
      </footer>
    </main>
  );
}
