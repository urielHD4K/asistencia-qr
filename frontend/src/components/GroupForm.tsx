import { useState, type FormEvent } from 'react';
import { ApiError } from '../api/apiClient';
import type { GroupRequest } from '../api/types';
import { TextField } from './ui/TextField';
import { Button } from './ui/Button';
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
    <form onSubmit={submit} noValidate className="stack">
      <div className="form-grid form-grid--2">
        <TextField
          label="Nombre"
          value={values.name}
          onChange={set('name')}
          error={apiErr?.fieldMessage('name')}
        />
        <TextField
          label="Materia"
          value={values.subject}
          onChange={set('subject')}
          error={apiErr?.fieldMessage('subject')}
        />
        <TextField
          label="Periodo"
          placeholder="2026-1"
          value={values.period}
          onChange={set('period')}
          error={apiErr?.fieldMessage('period')}
        />
      </div>
      {error != null && !(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={error} />}
      <div className="actions actions--inline">
        <Button type="submit" disabled={busy}>
          {submitLabel}
        </Button>
        {onCancel && (
          <Button variant="outlined" onClick={onCancel}>
            Cancelar
          </Button>
        )}
      </div>
    </form>
  );
}
