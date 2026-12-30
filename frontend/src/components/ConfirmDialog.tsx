import type { ReactNode } from 'react';

interface Props {
  open: boolean;
  title: string;
  children?: ReactNode;
  confirmLabel?: string;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/** Inline modal-style confirmation. Rendered only while open. */
export function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel = 'Confirmar',
  busy,
  onConfirm,
  onCancel,
}: Props) {
  if (!open) return null;
  return (
    <div
      role="alertdialog"
      aria-modal="true"
      aria-label={title}
      className="card"
      style={{ margin: 'var(--space-4) 0', borderColor: 'var(--color-danger)' }}
    >
      <h2 style={{ fontSize: '1.125rem', marginTop: 0 }}>{title}</h2>
      {children}
      <div style={{ display: 'flex', gap: 'var(--space-2)' }}>
        <button type="button" onClick={onConfirm} disabled={busy}>
          {confirmLabel}
        </button>
        <button type="button" onClick={onCancel} disabled={busy}>
          Cancelar
        </button>
      </div>
    </div>
  );
}
