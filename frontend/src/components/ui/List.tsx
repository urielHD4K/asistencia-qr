import type { HTMLAttributes, ReactNode } from 'react';
import { Icon, type IconName } from './Icon';
import styles from './List.module.css';

export function List({ className, children, ...rest }: HTMLAttributes<HTMLUListElement>) {
  return (
    <ul className={[styles.list, className].filter(Boolean).join(' ')} {...rest}>
      {children}
    </ul>
  );
}

interface ItemProps {
  headline: ReactNode;
  supporting?: ReactNode;
  icon?: IconName;
  trailing?: ReactNode;
  /** Variante densa de dos líneas: el elemento final (p. ej. un menú) nunca pasa a otra fila. */
  dense?: boolean;
  /** Contenido extra bajo el texto (por ejemplo, una tabla expandida). */
  children?: ReactNode;
}

/** Elemento de lista M3 (una o dos líneas, icono inicial y acciones finales). */
export function ListItem({ headline, supporting, icon, trailing, dense, children }: ItemProps) {
  return (
    <li className={dense ? `${styles.item} ${styles.dense}` : styles.item}>
      <div className={styles.row}>
        {icon && (
          <span className={styles.leading}>
            <Icon name={icon} size={24} />
          </span>
        )}
        <div className={styles.text}>
          <div className={styles.headline}>{headline}</div>
          {supporting && <div className={styles.supporting}>{supporting}</div>}
        </div>
        {trailing && <div className={styles.trailing}>{trailing}</div>}
      </div>
      {children && <div className={styles.extra}>{children}</div>}
    </li>
  );
}
