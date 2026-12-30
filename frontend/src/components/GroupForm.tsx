import { useState, type FormEvent } from 'react';
import { ApiError } from '../api/apiClient';
import type { GroupRequest } from '../api/types';
import { FormField } from './FormField';
import { ErrorMessage } from './ErrorMessage';

interface Props {
  initial?: GroupRequest;
  submitLabel: string;
  busy?: boolean;
  error?: unknown;
  onSubmit: (body: GroupRequest) => void;
  onCancel?: () => void;
}

export function GroupForm({ initial, submitLabel, busy, error, onSubmit, onCancel }: Props) {
  const [values, setValues] = useState<GroupRequest>(
    initial ?? { name: '', subject: '', period: '' },
  );
  const apiErr = error instanceof ApiError ? error : undefined;
  const set = (k: keyof GroupRequest) => (e: { target: { value: string } }) =>
    setValues((v) => ({ ...v, [k]: e.target.value }));
  const submit = (e: FormEvent) => {
    e.preventDefault();
    onSubmit({
      name: values.name.trim(),
      subject: values.subject.trim(),
      period: values.period.trim(),
    });
  };
  return (
    <form onSubmit={submit} noValidate>
      <FormField
        label="Nombre"
        value={values.name}
        onChange={set('name')}
        error={apiErr?.fieldMessage('name')}
      />
      <FormField
        label="Materia"
        value={values.subject}
        onChange={set('subject')}
        error={apiErr?.fieldMessage('subject')}
      />
      <FormField
        label="Periodo"
        placeholder="2026-1"
        value={values.period}
        onChange={set('period')}
        error={apiErr?.fieldMessage('period')}
      />
      {error != null && !(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={error} />}
      <div style={{ display: 'flex', gap: 'var(--space-2)' }}>
        <button type="submit" disabled={busy}>
          {submitLabel}
        </button>
        {onCancel && (
          <button type="button" onClick={onCancel}>
            Cancelar
          </button>
        )}
      </div>
    </form>
  );
}
