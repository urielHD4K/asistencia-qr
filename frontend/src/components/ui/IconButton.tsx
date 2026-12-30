import type { ButtonHTMLAttributes } from 'react';
import { Icon, type IconName } from './Icon';
import styles from './IconButton.module.css';

interface Props extends Omit<ButtonHTMLAttributes<HTMLButtonElement>, 'aria-label'> {
  icon: IconName;
  /** Obligatorio: el botón solo tiene icono. */
  'aria-label': string;
  variant?: 'standard' | 'filled' | 'tonal';
  danger?: boolean;
}

export function IconButton({
  icon,
  variant = 'standard',
  danger,
  className,
  type = 'button',
  ...rest
}: Props) {
  const c = [styles.iconButton, styles[variant], danger && styles.danger, 'md-state', className]
    .filter(Boolean)
    .join(' ');
  return (
    <button type={type} className={c} {...rest}>
      <Icon name={icon} size={24} />
    </button>
  );
}
