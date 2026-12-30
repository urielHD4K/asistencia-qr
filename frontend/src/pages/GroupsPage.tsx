import { useState } from 'react';
import { Link } from 'react-router-dom';
import type { GroupResponse } from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { ErrorMessage } from '../components/ErrorMessage';
import { GroupForm } from '../components/GroupForm';
import { useDeleteGroup, useGroups, useSaveGroup } from '../hooks/useGroups';

export const LOW_ATTENDANCE = 80;

export function AttendanceBadge({ value }: { value?: number | null }) {
  if (value === null || value === undefined) {
    return <span className="muted">Sin sesiones registradas</span>;
  }
  const low = value < LOW_ATTENDANCE;
  return (
    <span
      data-low={low || undefined}
      style={low ? { color: 'var(--color-danger)', fontWeight: 600 } : undefined}
      title={low ? 'Asistencia menor a 80 %' : undefined}
    >
      {value.toFixed(1)} %{low && ' ⚠'}
    </span>
  );
}

export default function GroupsPage() {
  const groups = useGroups();
  const save = useSaveGroup();
  const del = useDeleteGroup();
  const [mode, setMode] = useState<'none' | 'create' | GroupResponse>('none');
  const [toDelete, setToDelete] = useState<GroupResponse | null>(null);

  const closeForm = () => {
    setMode('none');
    save.reset();
  };

  return (
    <div>
      <h1>Mis grupos</h1>
      {mode === 'none' && (
        <button type="button" onClick={() => setMode('create')}>
          Nuevo grupo
        </button>
      )}
      {mode !== 'none' && (
        <section className="card" aria-label={mode === 'create' ? 'Nuevo grupo' : 'Editar grupo'}>
          <h2>{mode === 'create' ? 'Nuevo grupo' : 'Editar grupo'}</h2>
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
                { onSuccess: closeForm },
              )
            }
          />
        </section>
      )}

      <ConfirmDialog
        open={toDelete !== null}
        title="Eliminar grupo"
        confirmLabel="Eliminar"
        busy={del.isPending}
        onCancel={() => setToDelete(null)}
        onConfirm={() => toDelete && del.mutate(toDelete.id, { onSuccess: () => setToDelete(null) })}
      >
        <p>
          Se eliminará «{toDelete?.name}» junto con sus inscripciones, sesiones y registros de
          asistencia. Esta acción no se puede deshacer.
        </p>
        <ErrorMessage error={del.error} />
      </ConfirmDialog>

      {groups.isPending && <p className="muted">Cargando grupos…</p>}
      <ErrorMessage error={groups.error} />
      {groups.data && groups.data.length === 0 && (
        <p className="muted">Aún no tienes grupos. Crea el primero.</p>
      )}
      {groups.data && groups.data.length > 0 && (
        <table style={{ width: '100%', marginTop: 'var(--space-4)' }}>
          <thead>
            <tr>
              <th align="left">Nombre</th>
              <th align="left">Materia</th>
              <th align="left">Periodo</th>
              <th align="left">Asistencia</th>
              <th align="left">Acciones</th>
            </tr>
          </thead>
          <tbody>
            {groups.data.map((g) => (
              <tr key={g.id}>
                <td>
                  <Link to={`/groups/${g.id}`}>{g.name}</Link>
                </td>
                <td>{g.subject}</td>
                <td>{g.period}</td>
                <td>
                  <AttendanceBadge value={g.attendancePercentage} />
                </td>
                <td>
                  <button type="button" onClick={() => setMode(g)}>
                    Editar
                  </button>{' '}
                  <button type="button" onClick={() => setToDelete(g)}>
                    Eliminar
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  );
}
