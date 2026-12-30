import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useMutation } from '@tanstack/react-query';
import { ApiError, apiClient } from '../api/apiClient';
import type { QrTicket } from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { ErrorMessage } from '../components/ErrorMessage';

export const QR_REFRESH_MS = 25_000;

function formatRemaining(ms: number): string {
  const total = Math.max(0, Math.ceil(ms / 1000));
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const pad = (n: number) => String(n).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`;
}

/** Fetches the QR ticket on mount and every 25 s while the tab is visible and the session is open. */
function useLiveQr(gid: string, sid: string) {
  const [ticket, setTicket] = useState<QrTicket | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [ended, setEnded] = useState(false);
  const endedRef = useRef(false);
  const timerRef = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);

  const markEnded = useCallback(() => {
    endedRef.current = true;
    clearTimeout(timerRef.current);
    setEnded(true);
  }, []);

  useEffect(() => {
    let cancelled = false;
    const controller = new AbortController();

    const schedule = () => {
      clearTimeout(timerRef.current);
      if (!cancelled && !endedRef.current && document.visibilityState !== 'hidden') {
        timerRef.current = setTimeout(load, QR_REFRESH_MS);
      }
    };

    async function load() {
      try {
        const t = await apiClient<QrTicket>(
          `/groups/${encodeURIComponent(gid)}/sessions/${encodeURIComponent(sid)}/qr`,
          { signal: controller.signal },
        );
        if (cancelled) return;
        setTicket(t);
        setError(null);
      } catch (err) {
        if (cancelled) return;
        if (err instanceof ApiError && err.status === 409) {
          markEnded();
          return;
        }
        setError(err);
      }
      schedule();
    }

    const onVisibility = () => {
      if (document.visibilityState === 'hidden') clearTimeout(timerRef.current);
      else if (!endedRef.current) void load();
    };

    void load();
    document.addEventListener('visibilitychange', onVisibility);
    return () => {
      cancelled = true;
      clearTimeout(timerRef.current);
      controller.abort();
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, [gid, sid, markEnded]);

  return { ticket, error, ended, markEnded };
}

export default function LiveSessionPage() {
  const { gid = '', sid = '' } = useParams();
  const navigate = useNavigate();
  const { ticket, error, ended, markEnded } = useLiveQr(gid, sid);
  const [now, setNow] = useState(() => Date.now());
  const [confirming, setConfirming] = useState(false);
  const qrRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (ended) return;
    const id = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(id);
  }, [ended]);

  const remainingMs = ticket ? new Date(ticket.sessionEndsAt).getTime() - now : null;

  useEffect(() => {
    if (remainingMs !== null && remainingMs <= 0) markEnded();
  }, [remainingMs, markEnded]);

  const close = useMutation({
    mutationFn: () =>
      apiClient<unknown>(
        `/groups/${encodeURIComponent(gid)}/sessions/${encodeURIComponent(sid)}/close`,
        { method: 'POST' },
      ),
    onSuccess: () => navigate(`/groups/${gid}`),
  });

  const toggleFullscreen = () => {
    if (document.fullscreenElement) void document.exitFullscreen?.();
    else void qrRef.current?.requestFullscreen?.();
  };

  if (ended) {
    return (
      <section aria-label="Sesión en vivo">
        <h1>La sesión terminó</h1>
        <p>Ya no se aceptan registros de asistencia para esta sesión.</p>
        <Link to={`/groups/${gid}`}>Volver al grupo</Link>
      </section>
    );
  }

  return (
    <section aria-label="Sesión en vivo">
      <h1>Sesión en vivo</h1>
      <ErrorMessage error={error} />
      {!ticket ? (
        !error && <p className="muted">Cargando código QR…</p>
      ) : (
        <>
          <div
            ref={qrRef}
            style={{ textAlign: 'center', background: '#fff', padding: 'var(--space-4)' }}
          >
            <img
              src={`data:image/png;base64,${ticket.pngBase64}`}
              alt="Código QR de asistencia"
              style={{ width: 'min(80vh, 90vw)', maxWidth: '100%', imageRendering: 'pixelated' }}
            />
            <p style={{ wordBreak: 'break-all' }}>{ticket.url}</p>
          </div>
          <button type="button" onClick={toggleFullscreen}>
            Pantalla completa
          </button>
          <p>
            Tiempo restante: <strong data-testid="countdown">{formatRemaining(remainingMs ?? 0)}</strong>
          </p>
          <p>
            Asistentes registrados: <strong data-testid="attendees">{ticket.attendeeCount}</strong>
          </p>
          <p>
            Intentos bloqueados: <strong data-testid="blocked">{ticket.blockedAttempts}</strong>
            <br />
            <span className="muted">
              Registros rechazados porque el dispositivo ya había registrado a otra matrícula en esta
              sesión.
            </span>
          </p>
        </>
      )}
      <button type="button" onClick={() => setConfirming(true)} disabled={close.isPending}>
        Cerrar sesión de clase
      </button>
      <ConfirmDialog
        open={confirming}
        title="¿Cerrar la sesión de clase?"
        confirmLabel="Cerrar sesión"
        busy={close.isPending}
        onCancel={() => setConfirming(false)}
        onConfirm={() => close.mutate()}
      >
        <p>El código QR dejará de aceptar registros de inmediato.</p>
        <ErrorMessage error={close.error} />
      </ConfirmDialog>
    </section>
  );
}
