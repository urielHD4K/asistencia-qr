import type { ReactNode, TableHTMLAttributes } from 'react';
import styles from './Table.module.css';

interface Props extends TableHTMLAttributes<HTMLTableElement> {
  children: ReactNode;
  /**
   * En compacto (< 600 px) cada fila pasa a ser una tarjeta: las celdas se apilan y muestran su
   * encabezado desde `data-label`. Sin `stack`, la tabla hace scroll horizontal dentro de su contenedor.
   */
  stack?: boolean;
}

/** Tabla M3 dentro de un contenedor con scroll horizontal propio (nunca desborda la página). */
export function Table({ stack, className, children, ...rest }: Props) {
  return (
    <div className={styles.scroll}>
      <table className={[styles.table, stack && styles.stack, className].filter(Boolean).join(' ')} {...rest}>
        {children}
      </table>
    </div>
  );
}
