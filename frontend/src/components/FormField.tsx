import { useId, type InputHTMLAttributes } from 'react';

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  label: string;
  error?: string;
}

export function FormField({ label, error, ...input }: Props) {
  const id = useId();
  const errId = `${id}-err`;
  return (
    <div style={{ display: 'flex', flexDirection: 'column', marginBottom: 'var(--space-3)' }}>
      <label htmlFor={id}>{label}</label>
      <input
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errId : undefined}
        {...input}
      />
      {error && (
        <span id={errId} style={{ color: 'var(--color-danger)', fontSize: '0.875rem' }}>
          {error}
        </span>
      )}
    </div>
  );
}
