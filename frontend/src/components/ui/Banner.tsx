import type { ReactNode } from 'react';
import { Icon, type IconName } from './Icon';
import styles from './Banner.module.css';

type Tone = 'error' | 'info' | 'warning' | 'success';

const ICONS: Record<Tone, IconName> = {
  error: 'error',
  info: 'info',
  warning: 'warning',
  success: 'checkCircle',
};

interface Props {
  tone?: Tone;
  /** Por defecto: `alert` para error, `status` para el resto; `note` para texto fijo. */
  role?: 'alert' | 'status' | 'note';
  children: ReactNode;
}

/** Mensaje en línea (error, aviso, éxito) con roles de color M3 y contraste AA. */
export function Banner({ tone = 'info', role, children }: Props) {
  return (
    <div className={`${styles.banner} ${styles[tone]}`} role={role ?? (tone === 'error' ? 'alert' : 'status')}>
      <Icon name={ICONS[tone]} size={20} />
      <div className={styles.text}>{children}</div>
    </div>
  );
}
