import { useMutation } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { ApiError, apiClient } from '../api/apiClient';
import type { CreateReportRequest, ReportResponse } from '../api/types';
import { ErrorMessage } from './ErrorMessage';
import { Button } from './ui/Button';
import { Collapsible } from './ui/Collapsible';
import { TextField } from './ui/TextField';
import styles from './ReportDownload.module.css';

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
    <Collapsible
      title="Reporte"
      as="form"
      onSubmit={submit}
      aria-label="Descargar reporte"
      noValidate
    >
      <fieldset className={styles.formats}>
        <legend className={styles.legend}>Formato</legend>
        {(['PDF', 'XLSX'] as const).map((f) => (
          <label key={f} className={styles.radio}>
            <input
              type="radio"
              name="report-format"
              value={f}
              checked={format === f}
              onChange={() => setFormat(f)}
            />
            <span>{f === 'PDF' ? 'PDF' : 'Excel (XLSX)'}</span>
          </label>
        ))}
      </fieldset>
      <div className="form-grid form-grid--2">
        <TextField
          label="Desde (opcional)"
          type="date"
          value={from}
          onChange={(e) => setFrom(e.target.value)}
          supportingText="Día, mes y año"
          error={apiErr?.fieldMessage('from')}
        />
        <TextField
          label="Hasta (opcional)"
          type="date"
          value={to}
          onChange={(e) => setTo(e.target.value)}
          supportingText="Día, mes y año"
          error={rangeError ?? apiErr?.fieldMessage('to')}
        />
      </div>
      {!(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={report.error} />}
      <div className="actions actions--inline">
        <Button type="submit" icon="download" disabled={report.isPending}>
          {report.isPending ? 'Generando…' : 'Generar reporte'}
        </Button>
      </div>
      {report.data && (
        <p>
          <a
            href={report.data.url}
            download={report.data.fileName}
            target="_blank"
            rel="noopener noreferrer"
            className="wrap-anywhere"
          >
            Descargar {report.data.fileName}
          </a>
        </p>
      )}
    </Collapsible>
  );
}
