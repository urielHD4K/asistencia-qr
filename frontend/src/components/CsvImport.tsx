import { useState, type FormEvent } from 'react';
import { CSV_TEMPLATE, useCsvImport, validateCsvFile } from '../hooks/useStudents';
import { ErrorMessage } from './ErrorMessage';

function downloadTemplate() {
  const blob = new Blob(['\uFEFF' + CSV_TEMPLATE], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'plantilla-alumnos.csv';
  a.click();
  URL.revokeObjectURL(url);
}

export function CsvImport({ gid }: { gid: string }) {
  const importer = useCsvImport(gid);
  const [file, setFile] = useState<File | null>(null);
  const [localError, setLocalError] = useState<string | null>(null);

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!file) return setLocalError('Selecciona un archivo CSV.');
    const invalid = validateCsvFile(file);
    if (invalid) return setLocalError(invalid);
    importer.mutate(file);
  };

  const result = importer.data;
  return (
    <section aria-labelledby="csv-title" className="card" style={{ marginTop: 'var(--space-4)' }}>
      <h2 id="csv-title">Importar alumnos desde CSV</h2>
      <p className="muted">
        Encabezado <code>matricula,nombre,correo</code>, UTF-8, máximo 500 filas y 1 MB.{' '}
        <button type="button" onClick={downloadTemplate}>
          Descargar plantilla
        </button>
      </p>
      <form onSubmit={submit}>
        <label htmlFor="csv-file">Archivo CSV</label>{' '}
        <input
          id="csv-file"
          type="file"
          accept=".csv,text/csv"
          onChange={(e) => {
            const f = e.target.files?.[0] ?? null;
            setFile(f);
            importer.reset();
            setLocalError(f ? validateCsvFile(f) : null);
          }}
        />{' '}
        <button type="submit" disabled={importer.isPending || !file || localError !== null}>
          {importer.isPending ? 'Importando…' : 'Importar'}
        </button>
      </form>
      {localError && (
        <p role="alert" style={{ color: 'var(--color-danger)' }}>
          {localError}
        </p>
      )}
      <ErrorMessage error={importer.error} />
      {result && (
        <div aria-label="Resumen de importación">
          <p>
            Inscritos: <strong>{result.enrolled}</strong> · Rechazados:{' '}
            <strong>{result.rejected}</strong>
          </p>
          {result.rejectedRows.length > 0 && (
            <table>
              <caption>Filas rechazadas</caption>
              <thead>
                <tr>
                  <th align="left">Línea</th>
                  <th align="left">Motivo</th>
                </tr>
              </thead>
              <tbody>
                {result.rejectedRows.map((r) => (
                  <tr key={r.line}>
                    <td>{r.line}</td>
                    <td>{r.reason}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </section>
  );
}
