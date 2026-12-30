import { useId, type InputHTMLAttributes } from 'react';
import { Icon } from './Icon';
import styles from './TextField.module.css';

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  label: string;
  /** Mensaje de error; activa el estado de error (aria-invalid). */
  error?: string;
  /** Texto de apoyo bajo el campo. */
  supportingText?: string;
}

/** Campo de texto M3 "outlined" con etiqueta flotante. Fuente de 16 px para que iOS no haga zoom. */
export function TextField({ label, error, supportingText, className, id, ...input }: Props) {
  const auto = useId();
  const fieldId = id ?? auto;
  const helpId = `${fieldId}-help`;
  const help = error ?? supportingText;
  const c = [styles.field, error && styles.hasError, input.disabled && styles.disabled, className]
    .filter(Boolean)
    .join(' ');
  return (
    <div className={c}>
      <div className={styles.container}>
        <input
          placeholder=" "
          {...input}
          id={fieldId}
          className={styles.input}
          aria-invalid={error ? true : undefined}
          aria-describedby={[input['aria-describedby'], help ? helpId : undefined].filter(Boolean).join(' ') || undefined}
        />
        <label htmlFor={fieldId} className={styles.label}>
          {label}
        </label>
      </div>
      {help && (
        <p id={helpId} className={styles.help}>
          {error && <Icon name="error" size={16} />}
          <span>{help}</span>
        </p>
      )}
    </div>
  );
}
