import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useMutation } from '@tanstack/react-query';
import { ApiError, apiClient } from '../api/apiClient';
import type { QrTicket } from '../api/types';
import { ErrorMessage } from '../components/ErrorMessage';
import { Button, ButtonLink } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Dialog } from '../components/ui/Dialog';
import { Loading } from '../components/ui/Progress';
import styles from './LiveSessionPage.module.css';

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
      <section aria-label="Sesión en vivo" className="page page-narrow">
        <Card variant="elevated" className="stack">
          <h1>La sesión terminó</h1>
          <p>Ya no se aceptan registros de asistencia para esta sesión.</p>
          <div className="actions actions--inline">
            <ButtonLink to={`/groups/${gid}`} icon="arrowBack">
              Volver al grupo
            </ButtonLink>
          </div>
        </Card>
      </section>
    );
  }

  return (
    <section aria-label="Sesión en vivo" className="page">
      <h1>Sesión en vivo</h1>
      <ErrorMessage error={error} />
      {!ticket ? (
        !error && <Loading>Cargando código QR…</Loading>
      ) : (
        <div className={styles.layout}>
          {/* El QR siempre va sobre fondo blanco (aun en modo oscuro) para que escanee bien. */}
          <div ref={qrRef} className={styles.qrFrame}>
            <img
              src={`data:image/png;base64,${ticket.pngBase64}`}
              alt="Código QR de asistencia"
              className={styles.qr}
            />
            <p className={styles.url}>{ticket.url}</p>
          </div>

          <div className={styles.side}>
            <Card variant="elevated" className={styles.timer}>
              <span className="md-label-large muted">Tiempo restante</span>
              <strong data-testid="countdown" className={styles.countdown}>
                {formatRemaining(remainingMs ?? 0)}
              </strong>
            </Card>
            <div className={styles.metrics}>
              <Card variant="filled" className={styles.metric}>
                <span className="md-label-large muted">Asistentes registrados</span>
                <strong data-testid="attendees" className={styles.number}>
                  {ticket.attendeeCount}
                </strong>
              </Card>
              <Card variant="filled" className={styles.metric}>
                <span className="md-label-large muted">Intentos bloqueados</span>
                <strong data-testid="blocked" className={styles.number}>
                  {ticket.blockedAttempts}
                </strong>
              </Card>
            </div>
            <p className="muted md-body-small">
              Intentos bloqueados: registros rechazados porque el dispositivo ya había registrado a
              otra matrícula en esta sesión.
            </p>
            <div className="actions">
              <Button variant="tonal" icon="fullscreen" onClick={toggleFullscreen}>
                Pantalla completa
              </Button>
              <Button
                variant="outlined"
                danger
                onClick={() => setConfirming(true)}
                disabled={close.isPending}
              >
                Cerrar sesión de clase
              </Button>
            </div>
          </div>
        </div>
      )}
      {!ticket && (
        <div className="actions actions--inline">
          <Button
            variant="outlined"
            danger
            onClick={() => setConfirming(true)}
            disabled={close.isPending}
          >
            Cerrar sesión de clase
          </Button>
        </div>
      )}
      <Dialog
        open={confirming}
        title="¿Cerrar la sesión de clase?"
        confirmLabel="Cerrar sesión"
        destructive
        busy={close.isPending}
        onCancel={() => setConfirming(false)}
        onConfirm={() => close.mutate()}
      >
        <p>El código QR dejará de aceptar registros de inmediato.</p>
        <ErrorMessage error={close.error} />
      </Dialog>
    </section>
  );
}
