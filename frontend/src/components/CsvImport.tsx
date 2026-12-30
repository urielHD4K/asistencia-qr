import { useId, useState, type DragEvent, type FormEvent } from 'react';
import { CSV_TEMPLATE, useCsvImport, validateCsvFile } from '../hooks/useStudents';
import { ErrorMessage } from './ErrorMessage';
import { Banner } from './ui/Banner';
import { Button } from './ui/Button';
import { Collapsible } from './ui/Collapsible';
import { Icon } from './ui/Icon';
import { Table } from './ui/Table';
import styles from './CsvImport.module.css';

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
  const [dragging, setDragging] = useState(false);
  const nameId = useId();

  const choose = (f: File | null) => {
    setFile(f);
    importer.reset();
    setLocalError(f ? validateCsvFile(f) : null);
  };

  const onDrop = (e: DragEvent) => {
    e.preventDefault();
    setDragging(false);
    choose(e.dataTransfer.files[0] ?? null);
  };

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!file) return setLocalError('Selecciona un archivo CSV.');
    const invalid = validateCsvFile(file);
    if (invalid) return setLocalError(invalid);
    importer.mutate(file);
  };

  const result = importer.data;

  return (
    <Collapsible title="Importar alumnos desde CSV" aria-label="Importar alumnos desde CSV">
      <p className="muted">
        Encabezado <code>matricula,nombre,correo</code>, UTF-8, máximo 500 filas y 1 MB.
      </p>
      <div className="actions actions--inline">
        <Button variant="text" icon="download" onClick={downloadTemplate}>
          Descargar plantilla
        </Button>
      </div>
      <form onSubmit={submit} className="stack">
        <div
          className={dragging ? `${styles.file} ${styles.dragging}` : styles.file}
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={onDrop}
        >
          {/* El input real queda oculto visualmente pero enfocable; el label es el botón. */}
          <input
            id="csv-file"
            type="file"
            accept=".csv,text/csv"
            className={`visually-hidden ${styles.input}`}
            aria-describedby={nameId}
            onChange={(e) => choose(e.target.files?.[0] ?? null)}
          />
          <label htmlFor="csv-file" className={styles.pick}>
            <Icon name="upload" size={18} />
            Elegir archivo CSV
          </label>
          <span id={nameId} className={styles.fileName} aria-live="polite">
            {file ? file.name : 'Ningún archivo seleccionado'}
          </span>
          <span className={styles.hint}>o arrástralo aquí</span>
        </div>
        <div className="actions actions--inline">
          <Button
            type="submit"
            icon="upload"
            disabled={importer.isPending || !file || localError !== null}
          >
            {importer.isPending ? 'Importando…' : 'Importar'}
          </Button>
        </div>
      </form>
      {localError && <Banner tone="error">{localError}</Banner>}
      <ErrorMessage error={importer.error} />
      {result && (
        <div aria-label="Resumen de importación" className="stack">
          <p>
            Inscritos: <strong>{result.enrolled}</strong> · Rechazados:{' '}
            <strong>{result.rejected}</strong>
          </p>
          {result.rejectedRows.length > 0 && (
            <Table stack>
              <caption>Filas rechazadas</caption>
              <thead>
                <tr>
                  <th>Línea</th>
                  <th>Motivo</th>
                </tr>
              </thead>
              <tbody>
                {result.rejectedRows.map((r) => (
                  <tr key={r.line}>
                    <td data-label="Línea">{r.line}</td>
                    <td data-label="Motivo">{r.reason}</td>
                  </tr>
                ))}
              </tbody>
            </Table>
          )}
        </div>
      )}
    </Collapsible>
  );
}
