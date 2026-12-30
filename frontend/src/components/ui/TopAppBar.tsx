import type { ReactNode } from 'react';
import styles from './TopAppBar.module.css';

interface Props {
  /** Contenido del título (por ejemplo, un enlace a la raíz). */
  title: ReactNode;
  leading?: ReactNode;
  trailing?: ReactNode;
}

/** Top app bar "small" de M3. Respeta el área segura superior (notch). */
export function TopAppBar({ title, leading, trailing }: Props) {
  return (
    <header className={styles.bar}>
      {leading}
      <div className={styles.title}>{title}</div>
      <div className={styles.trailing}>{trailing}</div>
    </header>
  );
}
