import { useCallback, useState } from 'react';
import { Link } from 'react-router-dom';
import type { GroupResponse } from '../api/types';
import { ErrorMessage } from '../components/ErrorMessage';
import { GroupForm } from '../components/GroupForm';
import { Button } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Chip } from '../components/ui/Chip';
import { Dialog } from '../components/ui/Dialog';
import { Loading } from '../components/ui/Progress';
import { Snackbar } from '../components/ui/Snackbar';
import { useDeleteGroup, useGroups, useSaveGroup } from '../hooks/useGroups';
import styles from './GroupsPage.module.css';

export const LOW_ATTENDANCE = 80;

export function AttendanceBadge({ value }: { value?: number | null }) {
  if (value === null || value === undefined) {
    return <span className="muted">Sin sesiones registradas</span>;
  }
  const low = value < LOW_ATTENDANCE;
  return (
    <span
      data-low={low || undefined}
      className={low ? styles.percentLow : styles.percent}
      title={low ? 'Asistencia menor a 80 %' : undefined}
    >
      {value.toFixed(1)} %
    </span>
  );
}

export default function GroupsPage() {
  const groups = useGroups();
  const save = useSaveGroup();
  const del = useDeleteGroup();
  const [mode, setMode] = useState<'none' | 'create' | GroupResponse>('none');
  const [toDelete, setToDelete] = useState<GroupResponse | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const closeMessage = useCallback(() => setMessage(null), []);

  const closeForm = () => {
    setMode('none');
    save.reset();
  };

  return (
    <div className="page">
      <div className={`row row-between ${styles.header}`}>
        <h1>Mis grupos</h1>
        {mode === 'none' && (
          <Button icon="add" onClick={() => setMode('create')}>
            Nuevo grupo
          </Button>
        )}
      </div>

      {mode !== 'none' && (
        <Card
          as="section"
          variant="elevated"
          aria-label={mode === 'create' ? 'Nuevo grupo' : 'Editar grupo'}
        >
          <h2 className="card-title">{mode === 'create' ? 'Nuevo grupo' : 'Editar grupo'}</h2>
          <GroupForm
            key={mode === 'create' ? 'new' : mode.id}
            initial={mode === 'create' ? undefined : mode}
            submitLabel={mode === 'create' ? 'Crear grupo' : 'Guardar cambios'}
            busy={save.isPending}
            error={save.error}
            onCancel={closeForm}
            onSubmit={(body) =>
              save.mutate(
                { id: mode === 'create' ? undefined : mode.id, body },
                {
                  onSuccess: () => {
                    closeForm();
                    setMessage('Grupo guardado.');
                  },
                },
              )
            }
          />
        </Card>
      )}

      <Dialog
        open={toDelete !== null}
        title="Eliminar grupo"
        confirmLabel="Eliminar"
        destructive
        busy={del.isPending}
        onCancel={() => setToDelete(null)}
        onConfirm={() =>
          toDelete &&
          del.mutate(toDelete.id, {
            onSuccess: () => {
              setToDelete(null);
              setMessage('Grupo eliminado.');
            },
          })
        }
      >
        <p>
          Se eliminará «{toDelete?.name}» junto con sus inscripciones, sesiones y registros de
          asistencia. Esta acción no se puede deshacer.
        </p>
        <ErrorMessage error={del.error} />
      </Dialog>

      {groups.isPending && <Loading>Cargando grupos…</Loading>}
      <ErrorMessage error={groups.error} />
      {groups.data && groups.data.length === 0 && (
        <p className="muted">Aún no tienes grupos. Crea el primero.</p>
      )}

      {groups.data && groups.data.length > 0 && (
        <ul className={styles.grid} aria-label="Grupos">
          {groups.data.map((g) => {
            const low = g.attendancePercentage != null && g.attendancePercentage < LOW_ATTENDANCE;
            return (
              <Card as="li" key={g.id} variant="elevated" className={styles.group}>
                <div className={styles.top}>
                  <div className={styles.titles}>
                    <h2 className={styles.name}>
                      <Link to={`/groups/${g.id}`} className={styles.link}>
                        {g.name}
                      </Link>
                    </h2>
                    <p className="muted wrap-anywhere">
                      {g.subject} · <span className={styles.period}>{g.period}</span>
                    </p>
                  </div>
                  {low && (
                    <Chip variant="status" tone="error" icon="warning">
                      En riesgo
                    </Chip>
                  )}
                </div>
                <div className={styles.metric}>
                  <span className="md-label-medium muted">Asistencia</span>
                  <AttendanceBadge value={g.attendancePercentage} />
                </div>
                <div className={`actions actions--inline ${styles.actions}`}>
                  <Button variant="text" icon="edit" onClick={() => setMode(g)}>
                    Editar
                  </Button>
                  <Button variant="text" danger icon="delete" onClick={() => setToDelete(g)}>
                    Eliminar
                  </Button>
                </div>
              </Card>
            );
          })}
        </ul>
      )}
      <Snackbar message={message} onClose={closeMessage} />
    </div>
  );
}
