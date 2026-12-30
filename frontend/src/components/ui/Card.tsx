import type { HTMLAttributes } from 'react';
import styles from './Card.module.css';

interface Props extends HTMLAttributes<HTMLElement> {
  noValidate?: boolean;
  variant?: 'elevated' | 'filled' | 'outlined';
  as?: 'div' | 'section' | 'article' | 'li' | 'form';
  /** Sin relleno interno (para tablas/listas que llegan al borde). */
  flush?: boolean;
}

export function Card({
  variant = 'filled',
  as: Tag = 'div',
  flush,
  className,
  children,
  ...rest
}: Props) {
  const c = [styles.card, styles[variant], flush && styles.flush, className]
    .filter(Boolean)
    .join(' ');
  return (
    <Tag className={c} {...(rest as object)}>
      {children}
    </Tag>
  );
}
