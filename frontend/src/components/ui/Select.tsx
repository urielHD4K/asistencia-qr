import { useId, type SelectHTMLAttributes } from 'react';
import { Icon } from './Icon';
import styles from './Select.module.css';

interface Props extends SelectHTMLAttributes<HTMLSelectElement> {
  /** Etiqueta visible. Sin etiqueta se renderiza compacto y debe llevar `aria-label`. */
  label?: string;
  error?: string;
  supportingText?: string;
}

/** Select nativo con aspecto M3 outlined (el menú nativo es el más usable en móvil). */
export function Select({ label, error, supportingText, className, id, children, ...rest }: Props) {
  const auto = useId();
  const selectId = id ?? auto;
  const helpId = `${selectId}-help`;
  const help = error ?? supportingText;
  const c = [styles.field, label ? styles.labelled : styles.compact, error && styles.hasError, className]
    .filter(Boolean)
    .join(' ');
  return (
    <div className={c}>
      <div className={styles.container}>
        <select
          {...rest}
          id={selectId}
          className={styles.select}
          aria-invalid={error ? true : undefined}
          aria-describedby={help ? helpId : undefined}
        >
          {children}
        </select>
        {label && (
          <label htmlFor={selectId} className={styles.label}>
            {label}
          </label>
        )}
        <Icon name="arrowDown" size={24} className={styles.arrow} />
      </div>
      {help && (
        <p id={helpId} className={styles.help}>
          {help}
        </p>
      )}
    </div>
  );
}
