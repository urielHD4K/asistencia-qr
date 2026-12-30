import { useEffect } from 'react';
import { Button } from './Button';
import styles from './Snackbar.module.css';

interface Props {
  /** Mensaje; `null` o vacío oculta el snackbar. */
  message: string | null;
  onClose: () => void;
  actionLabel?: string;
  onAction?: () => void;
  /** Milisegundos hasta cerrarse solo. */
  duration?: number;
}

/** Snackbar M3: aviso breve en una región aria-live "polite". */
export function Snackbar({ message, onClose, actionLabel, onAction, duration = 5000 }: Props) {
  useEffect(() => {
    if (!message) return;
    const id = window.setTimeout(onClose, duration);
    return () => window.clearTimeout(id);
  }, [message, duration, onClose]);

  return (
    <div className={styles.region} role="status" aria-live="polite">
      {message && (
        <div className={styles.snackbar}>
          <span className={styles.text}>{message}</span>
          {actionLabel && (
            <Button
              variant="text"
              className={styles.action}
              onClick={() => {
                onAction?.();
                onClose();
              }}
            >
              {actionLabel}
            </Button>
          )}
          <Button variant="text" className={styles.action} onClick={onClose} aria-label="Cerrar aviso">
            Cerrar
          </Button>
        </div>
      )}
    </div>
  );
}
