import styles from './Progress.module.css';

interface LinearProps {
  /** 0-100. Si falta, es indeterminado. */
  value?: number;
  'aria-label': string;
  className?: string;
}

export function LinearProgress({ value, className, ...rest }: LinearProps) {
  const determinate = value !== undefined;
  return (
    <div
      role="progressbar"
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={determinate ? Math.round(value) : undefined}
      className={[styles.linear, !determinate && styles.indeterminate, className].filter(Boolean).join(' ')}
      {...rest}
    >
      <div className={styles.bar} style={determinate ? { width: `${Math.min(100, Math.max(0, value))}%` } : undefined} />
    </div>
  );
}

export function CircularProgress({ size = 24, ...rest }: { size?: number; 'aria-label': string }) {
  return (
    <svg
      role="progressbar"
      viewBox="0 0 48 48"
      width={size}
      height={size}
      className={styles.circular}
      {...rest}
    >
      <circle cx="24" cy="24" r="18" fill="none" strokeWidth="5" strokeLinecap="round" className={styles.arc} />
    </svg>
  );
}

/** Estado de carga: progreso circular + texto visible (el texto también lo lee el lector de pantalla). */
export function Loading({ children }: { children: string }) {
  return (
    <p className={styles.loading}>
      <CircularProgress aria-label="Cargando" />
      <span>{children}</span>
    </p>
  );
}
