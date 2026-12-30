import { useCallback, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError } from '../api/apiClient';
import type { AddStudentRequest, ClassSessionResponse, StudentResponse } from '../api/types';
import { CsvImport } from '../components/CsvImport';
import { ErrorMessage } from '../components/ErrorMessage';
import { ReportDownload } from '../components/ReportDownload';
import { SessionHistory } from '../components/SessionHistory';
import { Banner } from '../components/ui/Banner';
import { Button, ButtonLink } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Dialog } from '../components/ui/Dialog';
import { List, ListItem } from '../components/ui/List';
import { Menu } from '../components/ui/Menu';
import { Loading } from '../components/ui/Progress';
import { Snackbar } from '../components/ui/Snackbar';
import { Table } from '../components/ui/Table';
import { TextField } from '../components/ui/TextField';
import { useIsCompact } from '../hooks/useIsCompact';
import { findOpenSession, useGroup, useStartSession } from '../hooks/useGroups';
import {
  useAddStudent,
  useAnonymizeStudent,
  useRemoveStudent,
  useStudents,
} from '../hooks/useStudents';
import styles from './GroupDetailPage.module.css';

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
      <Button icon="play" onClick={() => setOpen(true)}>
        Iniciar clase
      </Button>
    );
  }

  return (
    <Card as="form" variant="elevated" onSubmit={submit} aria-label="Iniciar clase" noValidate className={`stack ${styles.startForm}`}>
      <h2>Iniciar clase</h2>
      <div className="form-grid form-grid--2">
        <TextField
          label="Duración (minutos, opcional)"
          type="number"
          inputMode="numeric"
          min={1}
          placeholder="5"
          value={duration}
          onChange={(e) => setDuration(e.target.value)}
          error={apiErr?.fieldMessage('durationMinutes')}
        />
        <TextField
          label="Umbral de retardo (minutos, opcional)"
          type="number"
          inputMode="numeric"
          min={0}
          placeholder="3"
          value={threshold}
          onChange={(e) => setThreshold(e.target.value)}
          error={apiErr?.fieldMessage('lateThresholdMinutes')}
        />
      </div>
      {apiErr?.status === 409 ? (
        <Banner tone="error">
          Ya hay una sesión abierta para este grupo.{' '}
          {openSession && (
            <Link to={`/groups/${gid}/live/${openSession.id}`}>Ir a la sesión abierta</Link>
          )}
        </Banner>
      ) : (
        !(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={start.error} />
      )}
      <div className="actions actions--inline">
        <Button type="submit" icon="play" disabled={start.isPending}>
          Iniciar
        </Button>
        <Button variant="outlined" onClick={() => setOpen(false)}>
          Cancelar
        </Button>
      </div>
    </Card>
  );
}

const EMPTY_STUDENT: AddStudentRequest = { matricula: '', name: '', email: '' };

function StudentsSection({ gid }: { gid: string }) {
  const compact = useIsCompact();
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
  const [message, setMessage] = useState<string | null>(null);
  const closeMessage = useCallback(() => setMessage(null), []);
  const apiErr = add.error instanceof ApiError ? add.error : undefined;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    add.mutate(
      {
        matricula: form.matricula.trim().toUpperCase(),
        name: form.name.trim(),
        email: form.email.trim(),
      },
      {
        onSuccess: () => {
          setForm(EMPTY_STUDENT);
          setMessage('Alumno agregado.');
        },
      },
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
    <Card as="section" variant="elevated" aria-labelledby="students-title" className="stack">
      <h2 id="students-title">Alumnos</h2>
      <form onSubmit={submit} aria-label="Agregar alumno" noValidate className="stack">
        <div className="form-grid form-grid--2">
          <TextField
            label="Matrícula"
            autoCapitalize="characters"
            value={form.matricula}
            onChange={(e) => setForm({ ...form, matricula: e.target.value })}
            error={apiErr?.fieldMessage('matricula')}
          />
          <TextField
            label="Nombre del alumno"
            autoComplete="off"
            value={form.name}
            onChange={(e) => setForm({ ...form, name: e.target.value })}
            error={apiErr?.fieldMessage('name')}
          />
          <TextField
            label="Correo"
            type="email"
            autoComplete="off"
            value={form.email}
            onChange={(e) => setForm({ ...form, email: e.target.value })}
            error={apiErr?.fieldMessage('email')}
          />
        </div>
        {!(apiErr && apiErr.fieldErrors.length > 0) && <ErrorMessage error={add.error} />}
        <div className="actions actions--inline">
          <Button type="submit" variant="tonal" icon="personAdd" disabled={add.isPending}>
            Agregar alumno
          </Button>
        </div>
      </form>

      <Dialog
        open={pending !== null}
        title={pending?.kind === 'anonymize' ? 'Eliminar datos del alumno' : 'Dar de baja'}
        confirmLabel={pending?.kind === 'anonymize' ? 'Eliminar datos' : 'Dar de baja'}
        destructive
        busy={
          action.isPending ||
          (pending?.kind === 'anonymize' && confirmText !== pending.student.matricula)
        }
        onCancel={closeConfirm}
        onConfirm={() =>
          pending &&
          action.mutate(pending.student.matricula, {
            onSuccess: () => {
              setMessage(pending.kind === 'anonymize' ? 'Datos eliminados.' : 'Alumno dado de baja.');
              closeConfirm();
            },
          })
        }
      >
        {pending?.kind === 'anonymize' ? (
          <>
            <p>
              Se anonimizarán de forma permanente el nombre y el correo de {pending.student.name} en
              todos tus grupos. Escribe la matrícula <strong>{pending.student.matricula}</strong>{' '}
              para confirmar.
            </p>
            <TextField
              label="Matrícula a confirmar"
              autoComplete="off"
              value={confirmText}
              onChange={(e) => setConfirmText(e.target.value.trim().toUpperCase())}
            />
          </>
        ) : (
          <p>{pending?.student.name} dejará de estar inscrito en este grupo.</p>
        )}
        <ErrorMessage error={action.error} />
      </Dialog>

      {students.isPending && <Loading>Cargando alumnos…</Loading>}
      <ErrorMessage error={students.error} />
      {students.data && sorted.length === 0 && <p className="muted">Sin alumnos inscritos.</p>}
      {sorted.length > 0 && compact && (
        <List aria-label="Alumnos inscritos">
          {sorted.map((s) => (
            <ListItem
              key={s.matricula}
              dense
              headline={s.name}
              supporting={<>{s.matricula} · <span className="wrap-anywhere">{s.email}</span></>}
              trailing={
                <Menu
                  label={`Acciones de ${s.name}`}
                  actions={[
                    { label: 'Dar de baja', onSelect: () => setPending({ kind: 'remove', student: s }) },
                    {
                      label: 'Eliminar datos',
                      danger: true,
                      onSelect: () => setPending({ kind: 'anonymize', student: s }),
                    },
                  ]}
                />
              }
            />
          ))}
        </List>
      )}
      {sorted.length > 0 && !compact && (
        <Table stack aria-label="Alumnos inscritos">
          <thead>
            <tr>
              <th>Matrícula</th>
              <th>Nombre</th>
              <th>Correo</th>
              <th>Acciones</th>
            </tr>
          </thead>
          <tbody>
            {sorted.map((s) => (
              <tr key={s.matricula}>
                <td data-label="Matrícula">{s.matricula}</td>
                <td data-label="Nombre">{s.name}</td>
                <td data-label="Correo" className="wrap-anywhere">{s.email}</td>
                <td data-actions>
                  <div className="actions actions--inline">
                    <Button
                      variant="text"
                      onClick={() => setPending({ kind: 'remove', student: s })}
                    >
                      Dar de baja
                    </Button>
                    <Button
                      variant="text"
                      danger
                      onClick={() => setPending({ kind: 'anonymize', student: s })}
                    >
                      Eliminar datos
                    </Button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
      <Snackbar message={message} onClose={closeMessage} />
    </Card>
  );
}

export default function GroupDetailPage() {
  const { gid = '' } = useParams();
  const group = useGroup(gid);

  return (
    <div className="page">
      <div>
        <ButtonLink to="/groups" variant="text" icon="arrowBack">
          Mis grupos
        </ButtonLink>
      </div>
      {group.isPending && <Loading>Cargando grupo…</Loading>}
      <ErrorMessage error={group.error} />
      {group.data && (
        <header className="page-header">
          <h1 className="wrap-anywhere">{group.data.name}</h1>
          <p className="muted">
            {group.data.subject} · {group.data.period}
          </p>
        </header>
      )}
      <div className={styles.toolbar}>
        <StartSessionForm gid={gid} />
        <ButtonLink to={`/groups/${gid}/dashboard`} variant="tonal" icon="barChart">
          Dashboard
        </ButtonLink>
      </div>
      <StudentsSection gid={gid} />
      <div className={styles.twoCol}>
        <CsvImport gid={gid} />
        <ReportDownload gid={gid} />
      </div>
      <section id="sessions" aria-label="Historial de sesiones">
        <SessionHistory gid={gid} />
      </section>
    </div>
  );
}
