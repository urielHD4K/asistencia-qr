import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError } from '../api/apiClient';
import type { AddStudentRequest, ClassSessionResponse, StudentResponse } from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { CsvImport } from '../components/CsvImport';
import { ErrorMessage } from '../components/ErrorMessage';
import { FormField } from '../components/FormField';
import { ReportDownload } from '../components/ReportDownload';
import { SessionHistory } from '../components/SessionHistory';
import { findOpenSession, useGroup, useStartSession } from '../hooks/useGroups';
import {
  useAddStudent,
  useAnonymizeStudent,
  useRemoveStudent,
  useStudents,
} from '../hooks/useStudents';

const collator = new Intl.Collator('es', { sensitivity: 'base' });

function StartSessionForm({ gid }: { gid: string }) {
  const navigate = useNavigate();
  const start = useStartSession(gid);
  const [open, setOpen] = useState(false);
  const [duration, setDuration] = useState('');
  const [threshold, setThreshold] = useState('');
  const [openSession, setOpenSession] = useState<ClassSessionResponse | null>(null);
  const apiErr = start.error instanceof ApiError ? start.error : undefined;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    setOpenSession(null);
    const body =
      duration || threshold
        ? {
            durationMinutes: duration ? Number(duration) : 5,
            lateThresholdMinutes: threshold ? Number(threshold) : 3,
          }
        : undefined;
    start.mutate(body, {
      onSuccess: (s) => navigate(`/groups/${gid}/live/${s.id}`),
      onError: (err) => {
        if (err instanceof ApiError && err.status === 409) {
          findOpenSession(gid)
            .then((s) => setOpenSession(s ?? null))
            .catch(() => undefined);
        }
      },
    });
  };

  if (!open) {
    return (
      <button type="button" onClick={() => setOpen(true)}>
        Iniciar clase
      </button>
    );
  }
  return (
    <form onSubmit={submit} className="card" aria-label="Iniciar clase" noValidate>
      <FormField
        label="Duración (minutos, opcional)"
        type="number"
        min={1}
        placeholder="5"
        value={duration}
        onChange={(e) => setDuration(e.target.value)}
        error={apiErr?.fieldMessage('durationMinutes')}
      />
      <FormField
        label="Umbral de retardo (minutos, opcional)"
        type="number"
        min={0}
        placeholder="3"
        value={threshold}
        onChange={(e) => setThreshold(e.target.value)}
        error={apiErr?.fieldMessage('lateThresholdMinutes')}
      />
      {apiErr?.status === 409 ? (
        <p role="alert" style={{ color: 'var(--color-danger)' }}>
          Ya hay una sesión abierta para este grupo.{' '}
          {openSession && (
            <Link to={`/groups/${gid}/live/${openSession.id}`}>Ir a la sesión abierta</Link>
          )}
        </p>
      ) : (
        !(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={start.error} />
      )}
      <div style={{ display: 'flex', gap: 'var(--space-2)' }}>
        <button type="submit" disabled={start.isPending}>
          Iniciar
        </button>
        <button type="button" onClick={() => setOpen(false)}>
          Cancelar
        </button>
      </div>
    </form>
  );
}

const EMPTY_STUDENT: AddStudentRequest = { matricula: '', name: '', email: '' };

function StudentsSection({ gid }: { gid: string }) {
  const students = useStudents(gid);
  const add = useAddStudent(gid);
  const remove = useRemoveStudent(gid);
  const anonymize = useAnonymizeStudent(gid);
  const [form, setForm] = useState<AddStudentRequest>(EMPTY_STUDENT);
  const [pending, setPending] = useState<{
    kind: 'remove' | 'anonymize';
    student: StudentResponse;
  } | null>(null);
  const [confirmText, setConfirmText] = useState('');
  const apiErr = add.error instanceof ApiError ? add.error : undefined;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    add.mutate(
      {
        matricula: form.matricula.trim().toUpperCase(),
        name: form.name.trim(),
        email: form.email.trim(),
      },
      { onSuccess: () => setForm(EMPTY_STUDENT) },
    );
  };

  const sorted = [...(students.data ?? [])].sort((a, b) => collator.compare(a.name, b.name));
  const action = pending?.kind === 'anonymize' ? anonymize : remove;
  const closeConfirm = () => {
    setPending(null);
    setConfirmText('');
    remove.reset();
    anonymize.reset();
  };

  return (
    <section aria-labelledby="students-title" className="card" style={{ marginTop: 'var(--space-4)' }}>
      <h2 id="students-title">Alumnos</h2>
      <form onSubmit={submit} aria-label="Agregar alumno" noValidate>
        <FormField
          label="Matrícula"
          value={form.matricula}
          onChange={(e) => setForm({ ...form, matricula: e.target.value })}
          error={apiErr?.fieldMessage('matricula')}
        />
        <FormField
          label="Nombre del alumno"
          value={form.name}
          onChange={(e) => setForm({ ...form, name: e.target.value })}
          error={apiErr?.fieldMessage('name')}
        />
        <FormField
          label="Correo"
          type="email"
          value={form.email}
          onChange={(e) => setForm({ ...form, email: e.target.value })}
          error={apiErr?.fieldMessage('email')}
        />
        {!(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={add.error} />}
        <button type="submit" disabled={add.isPending}>
          Agregar alumno
        </button>
      </form>

      <ConfirmDialog
        open={pending !== null}
        title={pending?.kind === 'anonymize' ? 'Eliminar datos del alumno' : 'Dar de baja'}
        confirmLabel={pending?.kind === 'anonymize' ? 'Eliminar datos' : 'Dar de baja'}
        busy={action.isPending || (pending?.kind === 'anonymize' && confirmText !== pending.student.matricula)}
        onCancel={closeConfirm}
        onConfirm={() => pending && action.mutate(pending.student.matricula, { onSuccess: closeConfirm })}
      >
        {pending?.kind === 'anonymize' ? (
          <>
            <p>
              Se anonimizarán de forma permanente el nombre y el correo de {pending.student.name} en
              todos tus grupos. Escribe la matrícula <strong>{pending.student.matricula}</strong>{' '}
              para confirmar.
            </p>
            <FormField
              label="Matrícula a confirmar"
              value={confirmText}
              onChange={(e) => setConfirmText(e.target.value.trim().toUpperCase())}
            />
          </>
        ) : (
          <p>{pending?.student.name} dejará de estar inscrito en este grupo.</p>
        )}
        <ErrorMessage error={action.error} />
      </ConfirmDialog>

      {students.isPending && <p className="muted">Cargando alumnos…</p>}
      <ErrorMessage error={students.error} />
      {students.data && sorted.length === 0 && <p className="muted">Sin alumnos inscritos.</p>}
      {sorted.length > 0 && (
        <table style={{ width: '100%', marginTop: 'var(--space-4)' }}>
          <thead>
            <tr>
              <th align="left">Matrícula</th>
              <th align="left">Nombre</th>
              <th align="left">Correo</th>
              <th align="left">Acciones</th>
            </tr>
          </thead>
          <tbody>
            {sorted.map((s) => (
              <tr key={s.matricula}>
                <td>{s.matricula}</td>
                <td>{s.name}</td>
                <td>{s.email}</td>
                <td>
                  <button type="button" onClick={() => setPending({ kind: 'remove', student: s })}>
                    Dar de baja
                  </button>{' '}
                  <button type="button" onClick={() => setPending({ kind: 'anonymize', student: s })}>
                    Eliminar datos
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  );
}

export default function GroupDetailPage() {
  const { gid = '' } = useParams();
  const group = useGroup(gid);

  return (
    <div>
      <p>
        <Link to="/groups">← Mis grupos</Link>
      </p>
      {group.isPending && <p className="muted">Cargando grupo…</p>}
      <ErrorMessage error={group.error} />
      {group.data && (
        <header>
          <h1>{group.data.name}</h1>
          <p className="muted">
            {group.data.subject} · {group.data.period}
          </p>
        </header>
      )}
      <div style={{ display: 'flex', gap: 'var(--space-2)', alignItems: 'flex-start' }}>
        <StartSessionForm gid={gid} />
        <Link to={`/groups/${gid}/dashboard`}>Dashboard</Link>
      </div>
      <StudentsSection gid={gid} />
      <CsvImport gid={gid} />
      <section id="sessions" aria-label="Historial de sesiones">
        <SessionHistory gid={gid} />
        <ReportDownload gid={gid} />
      </section>
    </div>
  );
}
