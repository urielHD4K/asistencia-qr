import type { AnchorHTMLAttributes, ButtonHTMLAttributes, ReactNode } from 'react';
import { Link, type LinkProps } from 'react-router-dom';
import { Icon, type IconName } from './Icon';
import styles from './Button.module.css';

export type ButtonVariant = 'filled' | 'tonal' | 'outlined' | 'text' | 'elevated';

interface Common {
  variant?: ButtonVariant;
  /** Icono inicial (Material Symbols inline). */
  icon?: IconName;
  /** Usa los roles de error (acciones destructivas). */
  danger?: boolean;
  fullWidth?: boolean;
}

function cls({ variant = 'filled', danger, fullWidth, icon }: Common, extra?: string) {
  return [
    styles.button,
    styles[variant],
    danger && styles.danger,
    fullWidth && styles.full,
    icon && styles.withIcon,
    'md-state',
    extra,
  ]
    .filter(Boolean)
    .join(' ');
}

export function Button({
  variant,
  icon,
  danger,
  fullWidth,
  className,
  children,
  type = 'button',
  ...rest
}: Common & ButtonHTMLAttributes<HTMLButtonElement> & { children?: ReactNode }) {
  return (
    <button type={type} className={cls({ variant, icon, danger, fullWidth }, className)} {...rest}>
      {icon && <Icon name={icon} size={18} />}
      {children}
    </button>
  );
}

/** Enlace interno con aspecto de botón. */
export function ButtonLink({
  variant,
  icon,
  danger,
  fullWidth,
  className,
  children,
  ...rest
}: Common & LinkProps & Omit<AnchorHTMLAttributes<HTMLAnchorElement>, keyof LinkProps>) {
  return (
    <Link className={cls({ variant, icon, danger, fullWidth }, className)} {...rest}>
      {icon && <Icon name={icon} size={18} />}
      {children}
    </Link>
  );
}
