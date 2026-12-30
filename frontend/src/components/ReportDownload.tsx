import { useMutation } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { ApiError, apiClient } from '../api/apiClient';
import type { CreateReportRequest, ReportResponse } from '../api/types';
import { ErrorMessage } from './ErrorMessage';
import { FormField } from './FormField';

export function ReportDownload({ gid }: { gid: string }) {
  const [format, setFormat] = useState<CreateReportRequest['format']>('PDF');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [rangeError, setRangeError] = useState<string | undefined>();
  const report = useMutation({
    mutationFn: (body: CreateReportRequest) =>
      apiClient<ReportResponse>(`/groups/${encodeURIComponent(gid)}/reports`, {
        method: 'POST',
        body,
      }),
    onSuccess: (r) => {
      window.open(r.url, '_blank', 'noopener');
    },
  });
  const apiErr = report.error instanceof ApiError ? report.error : undefined;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (from && to && from > to) {
      setRangeError('La fecha inicial debe ser anterior o igual a la final.');
      return;
    }
    setRangeError(undefined);
    report.mutate({ format, from: from || undefined, to: to || undefined });
  };

  return (
    <form onSubmit={submit} className="card" aria-label="Descargar reporte" noValidate style={{ marginTop: 'var(--space-4)' }}>
      <h2>Reporte</h2>
      <fieldset>
        <legend>Formato</legend>
        {(['PDF', 'XLSX'] as const).map((f) => (
          <label key={f} style={{ marginRight: 'var(--space-2)' }}>
            <input
              type="radio"
              name="report-format"
              value={f}
              checked={format === f}
              onChange={() => setFormat(f)}
            />{' '}
            {f === 'PDF' ? 'PDF' : 'Excel (XLSX)'}
          </label>
        ))}
      </fieldset>
      <FormField
        label="Desde (opcional)"
        type="date"
        value={from}
        onChange={(e) => setFrom(e.target.value)}
        error={apiErr?.fieldMessage('from')}
      />
      <FormField
        label="Hasta (opcional)"
        type="date"
        value={to}
        onChange={(e) => setTo(e.target.value)}
        error={rangeError ?? apiErr?.fieldMessage('to')}
      />
      {!(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={report.error} />}
      <button type="submit" disabled={report.isPending}>
        {report.isPending ? 'Generando…' : 'Generar reporte'}
      </button>
      {report.data && (
        <p>
          <a href={report.data.url} download={report.data.fileName} target="_blank" rel="noopener noreferrer">
            Descargar {report.data.fileName}
          </a>
        </p>
      )}
    </form>
  );
}
