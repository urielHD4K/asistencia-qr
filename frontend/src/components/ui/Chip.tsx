import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { Icon, type IconName } from './Icon';
import styles from './Chip.module.css';

export type ChipTone = 'neutral' | 'present' | 'late' | 'absent' | 'excused' | 'error';

interface Common {
  icon?: IconName;
  children: ReactNode;
  className?: string;
}

interface StatusProps extends Common {
  variant: 'status';
  tone?: ChipTone;
}
interface ActionProps extends Common, Omit<ButtonHTMLAttributes<HTMLButtonElement>, 'children'> {
  variant: 'assist' | 'filter';
  selected?: boolean;
}

/**
 * Chip M3. `status` es informativo (span, color por estado de asistencia);
 * `assist` y `filter` son botones (filter con aria-pressed).
 */
export function Chip(props: StatusProps | ActionProps) {
  if (props.variant === 'status') {
    const { tone = 'neutral', icon, children, className } = props;
    return (
      <span className={[styles.chip, styles.status, styles[tone], className].filter(Boolean).join(' ')}>
        {icon && <Icon name={icon} size={18} />}
        {children}
      </span>
    );
  }
  const { variant, icon, children, className, selected, type = 'button', ...rest } = props;
  return (
    <button
      type={type}
      aria-pressed={variant === 'filter' ? !!selected : undefined}
      className={[styles.chip, styles.action, selected && styles.selected, className, 'md-state']
        .filter(Boolean)
        .join(' ')}
      {...rest}
    >
      {selected && variant === 'filter' ? <Icon name="check" size={18} /> : icon && <Icon name={icon} size={18} />}
      {children}
    </button>
  );
}
